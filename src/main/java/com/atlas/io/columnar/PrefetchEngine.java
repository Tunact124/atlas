package com.atlas.io.columnar;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Predictive prefetch engine based on player trajectory.
 *
 * Tracks player movement vector and predicts which chunks will be
 * needed 1-5 seconds in the future. Submits I/O requests sorted
 * by predicted access time:
 *   - Nearest-future chunks → HIGHEST priority
 *   - Furthest-future chunks → LOWEST priority (background fill)
 *
 * Uses exponential confidence decay — predictions further in time
 * are less reliable, so their priority is reduced proportionally.
 *
 * Integrates with DeltaChunkStorage: prefetch can trigger regeneration
 * instead of disk I/O for unmodified chunks.
 *
 * Expected improvement: near-zero chunk pop-in during steady movement.
 */
public final class PrefetchEngine {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Prefetch");

    private static final int TICKS_PER_SECOND = 20;
    private static final double CONFIDENCE_DECAY_RATE = 0.3;
    private static final double MIN_CONFIDENCE = 0.15;
    private static final int BLOCKS_PER_CHUNK = 16;

    // Velocity smoothing (EMA)
    private static final double VELOCITY_ALPHA = 0.2;

    private double smoothedVelX;
    private double smoothedVelZ;
    private double lastX, lastZ;
    private boolean initialized;

    private final AtomicLong prefetchesSubmitted = new AtomicLong(0);
    private final AtomicLong prefetchHits = new AtomicLong(0);

    /**
     * Update player position and compute smoothed velocity.
     * Call every tick from the server thread.
     */
    public void updatePosition(double playerX, double playerZ) {
        if (!initialized) {
            lastX = playerX;
            lastZ = playerZ;
            initialized = true;
            return;
        }

        double rawVelX = playerX - lastX;
        double rawVelZ = playerZ - lastZ;
        smoothedVelX = VELOCITY_ALPHA * rawVelX + (1.0 - VELOCITY_ALPHA) * smoothedVelX;
        smoothedVelZ = VELOCITY_ALPHA * rawVelZ + (1.0 - VELOCITY_ALPHA) * smoothedVelZ;
        lastX = playerX;
        lastZ = playerZ;
    }

    /**
     * Predict which chunks will be needed in the next N ticks.
     * Returns a sorted list from highest to lowest priority.
     *
     * @param playerX      current player X
     * @param playerZ      current player Z
     * @param horizonTicks how far ahead to predict (in ticks)
     * @return sorted prefetch targets (highest priority first)
     */
    public List<PrefetchTarget> predictNeeded(double playerX, double playerZ, int horizonTicks) {
        double speed = Math.sqrt(smoothedVelX * smoothedVelX + smoothedVelZ * smoothedVelZ);
        if (speed < 0.01) {
            // Player is stationary — no prefetch needed
            return List.of();
        }

        List<PrefetchTarget> targets = new ArrayList<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();

        int horizonSeconds = Math.max(1, horizonTicks / TICKS_PER_SECOND);

        for (int t = 1; t <= horizonSeconds; t++) {
            double confidence = Math.exp(-CONFIDENCE_DECAY_RATE * t);
            if (confidence < MIN_CONFIDENCE) break;

            double futureX = playerX + smoothedVelX * t * TICKS_PER_SECOND;
            double futureZ = playerZ + smoothedVelZ * t * TICKS_PER_SECOND;

            int chunkX = (int) Math.floor(futureX) >> 4;
            int chunkZ = (int) Math.floor(futureZ) >> 4;

            // Fan out: predict center + neighbors at future position
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int cx = chunkX + dx;
                    int cz = chunkZ + dz;
                    long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);

                    if (!seen.add(key)) continue;

                    // Center gets full confidence, neighbors get 70%
                    double localConfidence = (dx == 0 && dz == 0)
                            ? confidence : confidence * 0.7;

                    targets.add(new PrefetchTarget(cx, cz, localConfidence, t));
                }
            }
        }

        // Sort by confidence descending → highest priority first
        targets.sort(Comparator.comparingDouble(PrefetchTarget::confidence).reversed());
        prefetchesSubmitted.addAndGet(targets.size());
        return targets;
    }

    /**
     * Record that a prefetched chunk was actually used (for hit rate tracking).
     */
    public void recordHit() {
        prefetchHits.incrementAndGet();
    }

    /**
     * Reset tracking state (e.g., player teleported).
     */
    public void reset() {
        smoothedVelX = 0;
        smoothedVelZ = 0;
        initialized = false;
    }

    // ---- Metrics ----

    public long prefetchesSubmitted() { return prefetchesSubmitted.get(); }
    public long prefetchHits() { return prefetchHits.get(); }

    public double hitRate() {
        long submitted = prefetchesSubmitted.get();
        return submitted == 0 ? 0 : (double) prefetchHits.get() / submitted;
    }

    public double currentSpeed() {
        return Math.sqrt(smoothedVelX * smoothedVelX + smoothedVelZ * smoothedVelZ);
    }

    /**
     * Prefetch target with predicted access time and confidence.
     */
    public record PrefetchTarget(int chunkX, int chunkZ, double confidence, int predictedSecond) {
        public int priority() {
            // Map confidence [0, 1] → priority [0, 100]
            return (int) (confidence * 100);
        }
    }
}
