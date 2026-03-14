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

        writer.submit(0, 0, new byte[]{1});
        writer.submit(1, 0, new byte[]{2});

        assertEquals(0, flushed.size());  

        writer.flushAll();

        assertEquals(2, flushed.size());
        assertEquals(2, writer.totalWritesFlushed());
        assertEquals(1, writer.totalBatchesFlushed());
    }

    @Test
    void autoFlushWhenThresholdReached() {
        List<BatchedRegionWriter.PendingWrite> flushed = new ArrayList<>();
        BatchedRegionWriter writer = new BatchedRegionWriter(
                (key, writes) -> flushed.addAll(writes), 3);  

        writer.submit(0, 0, new byte[]{1});
        writer.submit(1, 0, new byte[]{2});
        assertEquals(0, flushed.size());

        writer.submit(2, 0, new byte[]{3});  
        assertEquals(3, flushed.size());
    }

    @Test
    void writesAreSortedByLinearIndex() {
        List<BatchedRegionWriter.PendingWrite> flushed = new ArrayList<>();
        BatchedRegionWriter writer = new BatchedRegionWriter(
                (key, writes) -> flushed.addAll(writes));

        writer.submit(5, 3, new byte[]{3});  
        writer.submit(0, 0, new byte[]{1});  
        writer.submit(2, 1, new byte[]{2});  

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

        writer.submit(0, 0, new byte[]{1});
         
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

        Thread.sleep(50);

        int count = writer.flushStale(10_000_000L);  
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
        writer.submit(32, 0, new byte[]{2});  

        assertEquals(2, writer.pendingRegionCount());

        writer.flushAll();
        assertEquals(0, writer.pendingRegionCount());
    }
}
