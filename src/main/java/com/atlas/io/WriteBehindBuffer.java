package com.atlas.io;

import com.atlas.api.IOStatus;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Batches chunk writes by region file coordinates. Instead of writing each
 * chunk individually (excessive seeking), chunks are grouped by their parent
 * region and flushed as a batch.
 *
 * Flush triggers:
 * - Batch reaches the batch size threshold (32 default, 128 in batch mode)
 * - Oldest unflushed chunk exceeds the age threshold (5s default, 30s in batch
 * mode)
 * - Server shutdown (immediate flush)
 *
 * Backpressure: if total pending writes exceed writeQueueLimit, the scheduler
 * is signaled to throttle generation.
 */
public final class WriteBehindBuffer {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/WriteBuffer");

    private static final int DEFAULT_BATCH_SIZE = 32;
    private static final int BATCH_MODE_BATCH_SIZE = 128;
    private static final long DEFAULT_MAX_AGE_MS = 5_000L;
    private static final long BATCH_MODE_MAX_AGE_MS = 30_000L;

    /**
     * Pending writes grouped by region coordinate. Key = regionX << 32 | regionZ.
     */
    private final ConcurrentHashMap<Long, RegionBatch> batches = new ConcurrentHashMap<>();
    private final AtomicInteger totalPendingWrites = new AtomicInteger(0);

    private final int writeQueueLimit;
    private volatile int batchSizeThreshold;
    private volatile long maxAgeMs;
    private volatile BackpressureCallback backpressureCallback;

    @FunctionalInterface
    public interface FlushCallback {
        void flush(long regionKey, List<PendingChunkWrite> writes);
    }

    @FunctionalInterface
    public interface BackpressureCallback {
        void onBackpressure(boolean shouldThrottle);
    }

    private final FlushCallback flushCallback;

    public WriteBehindBuffer(int writeQueueLimit, FlushCallback flushCallback) {
        this.writeQueueLimit = writeQueueLimit;
        this.flushCallback = flushCallback;
        this.batchSizeThreshold = DEFAULT_BATCH_SIZE;
        this.maxAgeMs = DEFAULT_MAX_AGE_MS;
    }

    /** Enqueue a chunk write. Returns false if at capacity (backpressure). */
    public boolean enqueue(ChunkPos pos, byte[] serializedData) {
        if (totalPendingWrites.get() >= writeQueueLimit) {
            notifyBackpressure(true);
            return false;
        }

        long regionKey = toRegionKey(pos);
        PendingChunkWrite write = new PendingChunkWrite(pos, serializedData, System.currentTimeMillis());

        RegionBatch batch = batches.computeIfAbsent(regionKey, k -> new RegionBatch());
        batch.add(write);
        totalPendingWrites.incrementAndGet();

        // Check if this batch should flush immediately
        if (batch.size() >= batchSizeThreshold) {
            flushBatch(regionKey);
        }

        return true;
    }

    /** Called periodically (once per tick) to flush stale batches. */
    public void tick() {
        long now = System.currentTimeMillis();
        long threshold = maxAgeMs;

        batches.forEach((regionKey, batch) -> {
            if (batch.oldestWriteMs() > 0 && (now - batch.oldestWriteMs()) >= threshold) {
                flushBatch(regionKey);
            }
        });

        // Release backpressure if we're under the limit
        if (totalPendingWrites.get() < writeQueueLimit) {
            notifyBackpressure(false);
        }
    }

    /** Flush all pending writes. Called during server shutdown. */
    public void flushAll() {
        LOGGER.info("Flushing all pending writes: {} chunks across {} regions",
                totalPendingWrites.get(), batches.size());
        batches.keySet().forEach(this::flushBatch);
    }

    private void flushBatch(long regionKey) {
        RegionBatch batch = batches.remove(regionKey);
        if (batch == null)
            return;

        List<PendingChunkWrite> writes = batch.drain();
        if (writes.isEmpty())
            return;

        totalPendingWrites.addAndGet(-writes.size());
        flushCallback.flush(regionKey, writes);
    }

    public void setBatchMode(boolean active) {
        if (active) {
            batchSizeThreshold = BATCH_MODE_BATCH_SIZE;
            maxAgeMs = BATCH_MODE_MAX_AGE_MS;
            LOGGER.info("I/O switched to batch mode: batchSize={}, maxAge={}s",
                    BATCH_MODE_BATCH_SIZE, BATCH_MODE_MAX_AGE_MS / 1000);
        } else {
            batchSizeThreshold = DEFAULT_BATCH_SIZE;
            maxAgeMs = DEFAULT_MAX_AGE_MS;
            LOGGER.info("I/O returned to normal mode: batchSize={}, maxAge={}s",
                    DEFAULT_BATCH_SIZE, DEFAULT_MAX_AGE_MS / 1000);
        }
    }

    public void setBackpressureCallback(BackpressureCallback callback) {
        this.backpressureCallback = callback;
    }

    public IOStatus getStatus() {
        int pending = totalPendingWrites.get();
        // Rough estimate: ~2ms per chunk write on spinning disk
        long estimatedMs = pending * 2L;
        return new IOStatus(pending, estimatedMs);
    }

    public int getPendingCount() {
        return totalPendingWrites.get();
    }

    private void notifyBackpressure(boolean shouldThrottle) {
        BackpressureCallback cb = backpressureCallback;
        if (cb != null)
            cb.onBackpressure(shouldThrottle);
    }

    /** Region key: upper 32 bits = regionX, lower 32 bits = regionZ */
    private static long toRegionKey(ChunkPos pos) {
        int regionX = pos.getRegionX();
        int regionZ = pos.getRegionZ();
        return ((long) regionX << 32) | (regionZ & 0xFFFFFFFFL);
    }

    // --- Inner types ---

    public record PendingChunkWrite(ChunkPos pos, byte[] data, long enqueuedMs) {
    }

    private static final class RegionBatch {
        private final ReentrantLock lock = new ReentrantLock();
        private final List<PendingChunkWrite> writes = new ArrayList<>();
        private long oldestWriteMs = 0;

        void add(PendingChunkWrite write) {
            lock.lock();
            try {
                writes.add(write);
                if (oldestWriteMs == 0) {
                    oldestWriteMs = write.enqueuedMs();
                }
            } finally {
                lock.unlock();
            }
        }

        List<PendingChunkWrite> drain() {
            lock.lock();
            try {
                List<PendingChunkWrite> drained = new ArrayList<>(writes);
                writes.clear();
                oldestWriteMs = 0;
                return drained;
            } finally {
                lock.unlock();
            }
        }

        int size() {
            return writes.size();
        }

        long oldestWriteMs() {
            return oldestWriteMs;
        }
    }
}
