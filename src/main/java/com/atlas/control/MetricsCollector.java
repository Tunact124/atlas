package com.atlas.control;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class MetricsCollector {

    private volatile double currentTPS = 20.0;
    private volatile double currentMSPT = 50.0;
    private volatile double heapUsagePercent = 0.0;
    private final AtomicLong offHeapAllocatedBytes = new AtomicLong(0);
    private final AtomicLong generationQueueDepth = new AtomicLong(0);
    private final AtomicLong ioQueueDepth = new AtomicLong(0);

    private final AtomicLong hotChunkCount = new AtomicLong(0);
    private final AtomicLong warmChunkCount = new AtomicLong(0);
    private final AtomicLong coldChunkCount = new AtomicLong(0);

    private volatile double generationThroughput = 0.0;
    private final AtomicLong chunksGeneratedTotal = new AtomicLong(0);
    private volatile long lastThroughputCheckNanos = System.nanoTime();
    private volatile long lastThroughputChunks = 0;

    private final ConcurrentHashMap<String, Long> statusDurationNanos = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> statusCompletionCounts = new ConcurrentHashMap<>();

    public void recordTick(long tickDurationNanos) {
        currentMSPT = tickDurationNanos / 1_000_000.0;
        currentTPS = Math.min(20.0, 1_000.0 / currentMSPT);
    }

    public void recordHeapUsage() {
        Runtime rt = Runtime.getRuntime();
        long used = rt.totalMemory() - rt.freeMemory();
        long max = rt.maxMemory();
        heapUsagePercent = (double) used / max * 100.0;
    }

    public void recordOffHeapBytes(long bytes) {
        offHeapAllocatedBytes.set(bytes);
    }

    public void recordGenerationQueueDepth(long depth) {
        generationQueueDepth.set(depth);
    }

    public void recordIOQueueDepth(long depth) {
        ioQueueDepth.set(depth);
    }

    public void recordChunkGenerated(String statusName, long durationNanos) {
        chunksGeneratedTotal.incrementAndGet();
        statusDurationNanos.merge(statusName, durationNanos, Long::sum);
        statusCompletionCounts.merge(statusName, 1L, Long::sum);
    }

    public void updateThroughput() {
        long now = System.nanoTime();
        long elapsed = now - lastThroughputCheckNanos;
        if (elapsed <= 0) return;

        long currentTotal = chunksGeneratedTotal.get();
        long deltaChunks = currentTotal - lastThroughputChunks;
        generationThroughput = (deltaChunks * 1_000_000_000.0) / elapsed;

        lastThroughputCheckNanos = now;
        lastThroughputChunks = currentTotal;
    }

    public double getCurrentTPS() {
        return currentTPS;
    }

    public double getCurrentMSPT() {
        return currentMSPT;
    }

    public double getHeapUsagePercent() {
        return heapUsagePercent;
    }

    public long getOffHeapAllocatedBytes() {
        return offHeapAllocatedBytes.get();
    }

    public long getGenerationQueueDepth() {
        return generationQueueDepth.get();
    }

    public long getIOQueueDepth() {
        return ioQueueDepth.get();
    }

    public double getGenerationThroughput() {
        return generationThroughput;
    }

    public long getTotalChunksGenerated() {
        return chunksGeneratedTotal.get();
    }

    public Map<String, Double> getAverageStatusDurations() {
        ConcurrentHashMap<String, Double> result = new ConcurrentHashMap<>();
        for (var entry : statusDurationNanos.entrySet()) {
            long count = statusCompletionCounts.getOrDefault(entry.getKey(), 1L);
            result.put(entry.getKey(), entry.getValue() / (double) count / 1_000_000.0);
        }
        return result;
    }

    public void recordHocsTierCounts(long hot, long warm, long cold) {
        hotChunkCount.set(hot);
        warmChunkCount.set(warm);
        coldChunkCount.set(cold);
    }

    public long getHotChunkCount() {
        return hotChunkCount.get();
    }

    public long getWarmChunkCount() {
        return warmChunkCount.get();
    }

    public long getColdChunkCount() {
        return coldChunkCount.get();
    }
}
