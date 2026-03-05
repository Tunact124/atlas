package com.atlas.scheduler.wavefront;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class WavefrontSchedulerTest {

    @Test
    void ringZeroHasOneChunk() {
        int[][] positions = WavefrontBuilder.computeRingPositions(0, 0, 0);
        assertEquals(1, positions.length);
        assertEquals(0, positions[0][0]);
        assertEquals(0, positions[0][1]);
    }

    @Test
    void ringOneHasEightChunks() {
        int[][] positions = WavefrontBuilder.computeRingPositions(0, 0, 1);
        assertEquals(8, positions.length);
    }

    @Test
    void ringNHas8NChunks() {
        for (int n = 1; n <= 10; n++) {
            int[][] positions = WavefrontBuilder.computeRingPositions(0, 0, n);
            assertEquals(8 * n, positions.length, "Ring " + n + " should have " + (8 * n) + " chunks");
        }
    }

    @Test
    void totalChunksFormula() {
        // Total through ring R = (2R+1)²
        assertEquals(1, WavefrontBuilder.totalChunksInRadius(0));
        assertEquals(9, WavefrontBuilder.totalChunksInRadius(1));
        assertEquals(25, WavefrontBuilder.totalChunksInRadius(2));
        assertEquals(49, WavefrontBuilder.totalChunksInRadius(3));
    }

    @Test
    void negativeRingThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> WavefrontBuilder.computeRingPositions(0, 0, -1));
    }

    @Test
    void negativeCenterHandled() {
        int[][] positions = WavefrontBuilder.computeRingPositions(-100, -200, 1);
        assertEquals(8, positions.length);
        // All positions should be around (-100, -200)
        for (int[] pos : positions) {
            assertTrue(Math.abs(pos[0] + 100) <= 1);
            assertTrue(Math.abs(pos[1] + 200) <= 1);
        }
    }

    @Test
    void wavefrontExecutesAllChunks() throws InterruptedException {
        var executor = Executors.newFixedThreadPool(4);
        var scheduler = new WavefrontScheduler(executor);
        AtomicInteger totalExecuted = new AtomicInteger(0);

        int radius = 3;
        int expected = WavefrontBuilder.totalChunksInRadius(radius);

        CountDownLatch latch = new CountDownLatch(expected);

        scheduler.scheduleFromCenter(0, 0, radius, 0, (x, z) -> {
            totalExecuted.incrementAndGet();
            latch.countDown();
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS),
                "All chunks should complete within 5 seconds");
        assertEquals(expected, totalExecuted.get());

        executor.shutdown();
    }

    @Test
    void wavesExecuteInOrder() throws InterruptedException {
        var executor = Executors.newSingleThreadExecutor();
        var scheduler = new WavefrontScheduler(executor);
        AtomicInteger lastRingSeen = new AtomicInteger(-1);
        AtomicInteger orderViolations = new AtomicInteger(0);

        int radius = 4;
        int expected = WavefrontBuilder.totalChunksInRadius(radius);
        CountDownLatch latch = new CountDownLatch(expected);

        // With single thread, waves must execute sequentially ring-by-ring
        scheduler.scheduleFromCenter(0, 0, radius, 0, (x, z) -> {
            // Compute which ring this chunk belongs to
            int ring = Math.max(Math.abs(x), Math.abs(z));
            int last = lastRingSeen.get();
            if (ring < last) {
                orderViolations.incrementAndGet();
            }
            lastRingSeen.set(ring);
            latch.countDown();
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertEquals(0, orderViolations.get(),
                "Wavefronts must execute in ring order");

        executor.shutdown();
    }

    @Test
    void metricsTrack() throws InterruptedException {
        var executor = Executors.newFixedThreadPool(2);
        var scheduler = new WavefrontScheduler(executor);
        int radius = 2;
        int expected = WavefrontBuilder.totalChunksInRadius(radius);
        CountDownLatch latch = new CountDownLatch(expected);

        scheduler.scheduleFromCenter(0, 0, radius, 0, (x, z) -> latch.countDown());
        assertTrue(latch.await(5, TimeUnit.SECONDS));

        // Wait a bit for metrics to settle
        Thread.sleep(100);
        assertTrue(scheduler.totalChunksScheduled() >= expected);
        assertTrue(scheduler.totalWavesScheduled() >= radius + 1);

        executor.shutdown();
    }
}
