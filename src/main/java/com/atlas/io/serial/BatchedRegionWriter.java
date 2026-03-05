package com.atlas.io.serial;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Batches compressed chunk writes by region file, then flushes them in a single
 * file-open/multi-seek/file-close cycle.
 *
 * Writes within a batch are sorted by local chunk index to minimize disk seek
 * distance on spinning media — and to maximize sequential write throughput on SSDs.
 *
 * This sits between DirectChunkSerializer (which produces the bytes) and the
 * actual disk I/O layer (WriteBehindBuffer / ARFRegionFile).
 */
public final class BatchedRegionWriter {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/BatchedWriter");

    private static final int CHUNKS_PER_REGION = 32;
    private static final int DEFAULT_FLUSH_THRESHOLD = 32;

    /**
     * A single pending chunk write, pre-compressed and ready for disk.
     */
    public record PendingWrite(int localChunkX, int localChunkZ, byte[] compressedData, long enqueuedNanos) {
        /**
         * Linear index for sort-by-offset optimization.
         */
        int linearIndex() {
            return localChunkX + localChunkZ * CHUNKS_PER_REGION;
        }
    }

    /**
     * Callback invoked when a batch of writes is ready to flush to a region file.
     * The implementor handles actual file I/O.
     */
    @FunctionalInterface
    public interface RegionFlushCallback {
        void flush(long regionKey, List<PendingWrite> writes);
    }

    private final ConcurrentHashMap<Long, ConcurrentLinkedQueue<PendingWrite>> pendingByRegion =
            new ConcurrentHashMap<>();
    private final RegionFlushCallback flushCallback;
    private final int flushThreshold;

    private final AtomicLong totalWritesEnqueued = new AtomicLong();
    private final AtomicLong totalWritesFlushed = new AtomicLong();
    private final AtomicLong totalBatchesFlushed = new AtomicLong();

    public BatchedRegionWriter(RegionFlushCallback flushCallback) {
        this(flushCallback, DEFAULT_FLUSH_THRESHOLD);
    }

    public BatchedRegionWriter(RegionFlushCallback flushCallback, int flushThreshold) {
        this.flushCallback = flushCallback;
        this.flushThreshold = flushThreshold;
    }

    /**
     * Enqueue a compressed chunk write. Flushes automatically when region batch is full.
     *
     * @param chunkX          world chunk X
     * @param chunkZ          world chunk Z
     * @param compressedData  already-compressed chunk bytes
     */
    public void submit(int chunkX, int chunkZ, byte[] compressedData) {
        int regionX = chunkX >> 5;
        int regionZ = chunkZ >> 5;
        long regionKey = encodeRegionKey(regionX, regionZ);

        int localX = chunkX & 31;
        int localZ = chunkZ & 31;

        PendingWrite write = new PendingWrite(localX, localZ, compressedData, System.nanoTime());

        ConcurrentLinkedQueue<PendingWrite> queue =
                pendingByRegion.computeIfAbsent(regionKey, k -> new ConcurrentLinkedQueue<>());
        queue.add(write);
        totalWritesEnqueued.incrementAndGet();

        // Auto-flush when batch reaches threshold
        if (queue.size() >= flushThreshold) {
            flushRegion(regionKey);
        }
    }

    /**
     * Flush all pending writes for a specific region.
     * Writes sorted by linear chunk index to minimize seek distance.
     */
    public void flushRegion(long regionKey) {
        ConcurrentLinkedQueue<PendingWrite> queue = pendingByRegion.remove(regionKey);
        if (queue == null || queue.isEmpty()) return;

        List<PendingWrite> batch = new ArrayList<>();
        PendingWrite w;
        while ((w = queue.poll()) != null) {
            batch.add(w);
        }

        // Sort by linear offset to minimize seek distance
        batch.sort(Comparator.comparingInt(PendingWrite::linearIndex));

        flushCallback.flush(regionKey, batch);
        totalWritesFlushed.addAndGet(batch.size());
        totalBatchesFlushed.incrementAndGet();

        LOGGER.debug("Flushed {} chunks to region ({}, {}) in sorted order",
                batch.size(), decodeRegionX(regionKey), decodeRegionZ(regionKey));
    }

    /**
     * Flush all pending regions. Called during server shutdown.
     */
    public void flushAll() {
        int regionCount = pendingByRegion.size();
        if (regionCount == 0) return;

        LOGGER.info("Flushing {} regions with pending writes", regionCount);
        // Snapshot keys to avoid ConcurrentModificationException
        List<Long> keys = new ArrayList<>(pendingByRegion.keySet());
        for (long key : keys) {
            flushRegion(key);
        }
    }

    /**
     * Flush any region batches that have been waiting longer than the given timeout.
     *
     * @param maxAgeNanos maximum age before forced flush
     * @return number of regions flushed
     */
    public int flushStale(long maxAgeNanos) {
        long now = System.nanoTime();
        int flushed = 0;

        for (var entry : pendingByRegion.entrySet()) {
            ConcurrentLinkedQueue<PendingWrite> queue = entry.getValue();
            PendingWrite oldest = queue.peek();
            if (oldest != null && (now - oldest.enqueuedNanos()) > maxAgeNanos) {
                flushRegion(entry.getKey());
                flushed++;
            }
        }

        return flushed;
    }

    // ═══════════════════════════════════════════
    //  Key encoding
    // ═══════════════════════════════════════════

    private static long encodeRegionKey(int regionX, int regionZ) {
        return ((long) regionX << 32) | (regionZ & 0xFFFFFFFFL);
    }

    private static int decodeRegionX(long key) { return (int) (key >> 32); }
    private static int decodeRegionZ(long key) { return (int) key; }

    // ═══════════════════════════════════════════
    //  Metrics
    // ═══════════════════════════════════════════

    public long totalWritesEnqueued() { return totalWritesEnqueued.get(); }
    public long totalWritesFlushed() { return totalWritesFlushed.get(); }
    public long totalBatchesFlushed() { return totalBatchesFlushed.get(); }
    public int pendingRegionCount() { return pendingByRegion.size(); }
}
