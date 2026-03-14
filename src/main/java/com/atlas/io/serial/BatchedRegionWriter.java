package com.atlas.io.serial;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

public final class BatchedRegionWriter {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/BatchedWriter");

    private static final int CHUNKS_PER_REGION = 32;
    private static final int DEFAULT_FLUSH_THRESHOLD = 32;

    public record PendingWrite(int localChunkX, int localChunkZ, byte[] compressedData, long enqueuedNanos) {
         
        int linearIndex() {
            return localChunkX + localChunkZ * CHUNKS_PER_REGION;
        }
    }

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

        if (queue.size() >= flushThreshold) {
            flushRegion(regionKey);
        }
    }

    public void flushRegion(long regionKey) {
        ConcurrentLinkedQueue<PendingWrite> queue = pendingByRegion.remove(regionKey);
        if (queue == null || queue.isEmpty()) return;

        List<PendingWrite> batch = new ArrayList<>();
        PendingWrite w;
        while ((w = queue.poll()) != null) {
            batch.add(w);
        }

        batch.sort(Comparator.comparingInt(PendingWrite::linearIndex));

        flushCallback.flush(regionKey, batch);
        totalWritesFlushed.addAndGet(batch.size());
        totalBatchesFlushed.incrementAndGet();

        LOGGER.debug("Flushed {} chunks to region ({}, {}) in sorted order",
                batch.size(), decodeRegionX(regionKey), decodeRegionZ(regionKey));
    }

    public void flushAll() {
        int regionCount = pendingByRegion.size();
        if (regionCount == 0) return;

        LOGGER.info("Flushing {} regions with pending writes", regionCount);
         
        List<Long> keys = new ArrayList<>(pendingByRegion.keySet());
        for (long key : keys) {
            flushRegion(key);
        }
    }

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

    private static long encodeRegionKey(int regionX, int regionZ) {
        return ((long) regionX << 32) | (regionZ & 0xFFFFFFFFL);
    }

    private static int decodeRegionX(long key) { return (int) (key >> 32); }
    private static int decodeRegionZ(long key) { return (int) key; }

    public long totalWritesEnqueued() { return totalWritesEnqueued.get(); }
    public long totalWritesFlushed() { return totalWritesFlushed.get(); }
    public long totalBatchesFlushed() { return totalBatchesFlushed.get(); }
    public int pendingRegionCount() { return pendingByRegion.size(); }
}
