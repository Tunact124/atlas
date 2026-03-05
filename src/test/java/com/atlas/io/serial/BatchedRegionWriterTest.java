package com.atlas.io.serial;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class BatchedRegionWriterTest {

    @Test
    void submitAndFlushSingleRegion() {
        List<BatchedRegionWriter.PendingWrite> flushed = new ArrayList<>();
        BatchedRegionWriter writer = new BatchedRegionWriter(
                (key, writes) -> flushed.addAll(writes));

        // Chunks (0,0) and (1,0) are in region (0,0)
        writer.submit(0, 0, new byte[]{1});
        writer.submit(1, 0, new byte[]{2});

        assertEquals(0, flushed.size()); // not flushed yet

        writer.flushAll();

        assertEquals(2, flushed.size());
        assertEquals(2, writer.totalWritesFlushed());
        assertEquals(1, writer.totalBatchesFlushed());
    }

    @Test
    void autoFlushWhenThresholdReached() {
        List<BatchedRegionWriter.PendingWrite> flushed = new ArrayList<>();
        BatchedRegionWriter writer = new BatchedRegionWriter(
                (key, writes) -> flushed.addAll(writes), 3); // threshold = 3

        writer.submit(0, 0, new byte[]{1});
        writer.submit(1, 0, new byte[]{2});
        assertEquals(0, flushed.size());

        writer.submit(2, 0, new byte[]{3}); // triggers auto-flush
        assertEquals(3, flushed.size());
    }

    @Test
    void writesAreSortedByLinearIndex() {
        List<BatchedRegionWriter.PendingWrite> flushed = new ArrayList<>();
        BatchedRegionWriter writer = new BatchedRegionWriter(
                (key, writes) -> flushed.addAll(writes));

        // Submit out of order within the same region
        writer.submit(5, 3, new byte[]{3}); // linear: 5 + 3*32 = 101
        writer.submit(0, 0, new byte[]{1}); // linear: 0
        writer.submit(2, 1, new byte[]{2}); // linear: 2 + 1*32 = 34

        writer.flushAll();

        assertEquals(3, flushed.size());
        assertTrue(flushed.get(0).linearIndex() < flushed.get(1).linearIndex());
        assertTrue(flushed.get(1).linearIndex() < flushed.get(2).linearIndex());
    }

    @Test
    void differentRegionsFlushSeparately() {
        List<Long> flushedRegions = new ArrayList<>();
        BatchedRegionWriter writer = new BatchedRegionWriter(
                (key, writes) -> flushedRegions.add(key));

        // Region (0,0): chunk (0,0)
        writer.submit(0, 0, new byte[]{1});
        // Region (1,0): chunk (32,0)
        writer.submit(32, 0, new byte[]{2});

        writer.flushAll();

        assertEquals(2, flushedRegions.size());
        assertNotEquals(flushedRegions.get(0), flushedRegions.get(1));
    }

    @Test
    void flushStaleFlushesOldBatches() throws Exception {
        List<BatchedRegionWriter.PendingWrite> flushed = new ArrayList<>();
        BatchedRegionWriter writer = new BatchedRegionWriter(
                (key, writes) -> flushed.addAll(writes));

        writer.submit(0, 0, new byte[]{1});

        // Wait a bit to make the write "stale"
        Thread.sleep(50);

        int count = writer.flushStale(10_000_000L); // 10ms threshold
        assertTrue(count > 0);
        assertEquals(1, flushed.size());
    }

    @Test
    void concurrentSubmitsDoNotLoseWrites() throws Exception {
        List<BatchedRegionWriter.PendingWrite> flushed = java.util.Collections.synchronizedList(new ArrayList<>());
        BatchedRegionWriter writer = new BatchedRegionWriter(
                (key, writes) -> flushed.addAll(writes));

        int threadCount = 8;
        int writesPerThread = 100;
        CountDownLatch latch = new CountDownLatch(threadCount);
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);

        for (int t = 0; t < threadCount; t++) {
            int startChunk = t * writesPerThread;
            pool.execute(() -> {
                try {
                    for (int i = 0; i < writesPerThread; i++) {
                        // All in region (0,0) since chunks 0-799 are in region 0
                        writer.submit(startChunk + i, 0, new byte[]{(byte) i});
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(10, TimeUnit.SECONDS);
        writer.flushAll();
        pool.shutdownNow();

        assertEquals(threadCount * writesPerThread, flushed.size());
        assertEquals(threadCount * writesPerThread, writer.totalWritesFlushed());
    }

    @Test
    void pendingRegionCountTracksCorrectly() {
        BatchedRegionWriter writer = new BatchedRegionWriter((key, writes) -> {});

        assertEquals(0, writer.pendingRegionCount());

        writer.submit(0, 0, new byte[]{1});
        writer.submit(32, 0, new byte[]{2}); // different region

        assertEquals(2, writer.pendingRegionCount());

        writer.flushAll();
        assertEquals(0, writer.pendingRegionCount());
    }
}
