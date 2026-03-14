package com.atlas.scheduler.wavefront;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;

public final class WavefrontScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Wavefront");

    private static final int MAX_RINGS = 64;

    private final ExecutorService executor;
    private final AtomicLong totalWavesScheduled = new AtomicLong(0);
    private final AtomicLong totalChunksScheduled = new AtomicLong(0);
    private final AtomicLong totalWavesCompleted = new AtomicLong(0);

    public WavefrontScheduler(ExecutorService executor) {
        this.executor = executor;
    }

    public Wave scheduleFromCenter(int centerX, int centerZ, int radius,
                                   int statusOrdinal,
                                   BiConsumer<Integer, Integer> work) {
        if (radius < 0 || radius > MAX_RINGS) {
            throw new IllegalArgumentException("Wavefront radius out of range: " + radius);
        }

        Wave previousWave = null;

        for (int ring = 0; ring <= radius; ring++) {
            int[][] positions = WavefrontBuilder.computeRingPositions(centerX, centerZ, ring);
            Wave wave = new Wave(ring, statusOrdinal, positions, previousWave, work, this);
            previousWave = wave;
        }

        if (previousWave != null) {
            Wave root = previousWave;
            while (root.dependency() != null) {
                root = root.dependency();
            }
            root.schedule(executor);
        }

        return previousWave;
    }

    public void scheduleWaveChain(Wave rootWave) {
        rootWave.schedule(executor);
    }

    void recordWaveScheduled(int chunkCount) {
        totalWavesScheduled.incrementAndGet();
        totalChunksScheduled.addAndGet(chunkCount);
    }

    void recordWaveCompleted() {
        totalWavesCompleted.incrementAndGet();
    }

    public long totalWavesScheduled() { return totalWavesScheduled.get(); }
    public long totalChunksScheduled() { return totalChunksScheduled.get(); }
    public long totalWavesCompleted() { return totalWavesCompleted.get(); }

    public static final class Wave {
        private final int ring;
        private final int statusOrdinal;
        private final int[][] positions;
        private final Wave dependency;
        private final Wave nextWave;
        private final BiConsumer<Integer, Integer> work;
        private final WavefrontScheduler scheduler;

        private final AtomicInteger completed = new AtomicInteger(0);
        private volatile boolean scheduled = false;
        private volatile boolean done = false;
        private volatile long startTimeNanos;
        private volatile long endTimeNanos;

        Wave(int ring, int statusOrdinal, int[][] positions,
             Wave previousWave, BiConsumer<Integer, Integer> work,
             WavefrontScheduler scheduler) {
            this.ring = ring;
            this.statusOrdinal = statusOrdinal;
            this.positions = positions;
            this.dependency = previousWave;
            this.work = work;
            this.scheduler = scheduler;

            this.nextWave = null;
            if (previousWave != null) {
                 
                previousWave.setNextWave(this);
            }
        }

        private Wave nextWaveRef;

        private void setNextWave(Wave next) {
            this.nextWaveRef = next;
        }

        void schedule(ExecutorService executor) {
            if (scheduled) return;
            scheduled = true;
            startTimeNanos = System.nanoTime();

            int chunkCount = positions.length;
            scheduler.recordWaveScheduled(chunkCount);

            LOGGER.debug("Scheduling wave ring={} with {} chunks (status={})",
                    ring, chunkCount, statusOrdinal);

            for (int[] pos : positions) {
                executor.submit(() -> {
                    try {
                        work.accept(pos[0], pos[1]);
                    } catch (Throwable t) {
                        LOGGER.error("Wave ring={} chunk ({},{}) failed",
                                ring, pos[0], pos[1], t);
                    } finally {
                        onChunkComplete(executor);
                    }
                });
            }
        }

        private void onChunkComplete(ExecutorService executor) {
            int count = completed.incrementAndGet();
            if (count == positions.length) {
                 
                done = true;
                endTimeNanos = System.nanoTime();
                scheduler.recordWaveCompleted();

                LOGGER.debug("Wave ring={} completed ({} chunks in {}ms)",
                        ring, positions.length,
                        (endTimeNanos - startTimeNanos) / 1_000_000.0);

                if (nextWaveRef != null) {
                    nextWaveRef.schedule(executor);
                }
            }
        }

        public int ring() { return ring; }
        public int statusOrdinal() { return statusOrdinal; }
        public int chunkCount() { return positions.length; }
        public boolean isDone() { return done; }
        public boolean isScheduled() { return scheduled; }
        public Wave dependency() { return dependency; }

        public double elapsedMs() {
            if (!done) return -1;
            return (endTimeNanos - startTimeNanos) / 1_000_000.0;
        }

        public int completedCount() { return completed.get(); }
    }
}
