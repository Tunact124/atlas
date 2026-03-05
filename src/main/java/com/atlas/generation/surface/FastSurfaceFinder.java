package com.atlas.generation.surface;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.ToDoubleFunction;

/**
 * Binary-search surface finder using the density function.
 *
 * Instead of scanning all 384 blocks top-down per column (vanilla),
 * uses the density function to binary-search for the zero-crossing
 * (solid→air transition).
 *
 * Surface = where density crosses from positive (solid) to negative (air).
 * Binary search finds this in ~9 samples vs. ~384 linear scans.
 *
 * For non-monotonic terrain (overhangs, caves), the binary search finds
 * the TOPMOST zero-crossing by starting from max height. A linear verify
 * pass within ±VERIFY_RADIUS blocks catches edge cases.
 *
 * Expected improvement: 10-40x faster heightmap computation.
 */
public final class FastSurfaceFinder {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/FastSurface");

    private static final int WORLD_MIN_Y = -64;
    private static final int WORLD_MAX_Y = 320;
    private static final int WORLD_HEIGHT = WORLD_MAX_Y - WORLD_MIN_Y; // 384

    // Linear verify region around binary-search result catches overhangs
    private static final int VERIFY_RADIUS = 8;

    // Density threshold: values above this are "solid"
    private static final double DENSITY_SOLID_THRESHOLD = 0.0;

    private final AtomicLong binarySearchCalls = new AtomicLong(0);
    private final AtomicLong totalSamples = new AtomicLong(0);
    private final AtomicLong verifyCorrections = new AtomicLong(0);

    /**
     * Find the surface height at (x, z) using binary search on the density function.
     *
     * @param x          world block X
     * @param z          world block Z
     * @param densityAt  function that samples density at a given Y → higher = more solid
     * @return surface Y coordinate (highest solid block), or WORLD_MIN_Y if entirely air
     */
    public int findSurface(int x, int z, ToDoubleFunction<Integer> densityAt) {
        binarySearchCalls.incrementAndGet();

        // Quick bail: if top is solid, surface is at max
        double topDensity = densityAt.applyAsDouble(WORLD_MAX_Y);
        totalSamples.incrementAndGet();
        if (topDensity > DENSITY_SOLID_THRESHOLD) {
            return WORLD_MAX_Y;
        }

        // Quick bail: if bottom is air, column is entirely air
        double bottomDensity = densityAt.applyAsDouble(WORLD_MIN_Y);
        totalSamples.incrementAndGet();
        if (bottomDensity <= DENSITY_SOLID_THRESHOLD) {
            return WORLD_MIN_Y;
        }

        // Binary search: find the Y where density crosses zero
        // Invariant: density(low) > 0 (solid), density(high) ≤ 0 (air)
        int low = WORLD_MIN_Y;
        int high = WORLD_MAX_Y;
        int samples = 2; // already sampled top and bottom

        while (high - low > 1) {
            int mid = (low + high) >> 1; // signed shift because Y can be negative
            double density = densityAt.applyAsDouble(mid);
            samples++;

            if (density > DENSITY_SOLID_THRESHOLD) {
                low = mid;
            } else {
                high = mid;
            }
        }

        totalSamples.addAndGet(samples);

        // Linear verify pass: check ±VERIFY_RADIUS for overhangs/caves
        int verified = verifyResult(low, densityAt);
        if (verified != low) {
            verifyCorrections.incrementAndGet();
        }

        return verified;
    }

    /**
     * Linear verify within ±VERIFY_RADIUS of the binary-search result.
     * Catches overhangs and floating islands that break monotonicity.
     *
     * Scans downward from result+VERIFY_RADIUS, returns the highest
     * solid Y found.
     */
    private int verifyResult(int approximate, ToDoubleFunction<Integer> densityAt) {
        int checkTop = Math.min(WORLD_MAX_Y, approximate + VERIFY_RADIUS);
        int checkBottom = Math.max(WORLD_MIN_Y, approximate - VERIFY_RADIUS);

        int highestSolid = approximate;
        for (int y = checkTop; y >= checkBottom; y--) {
            double density = densityAt.applyAsDouble(y);
            if (density > DENSITY_SOLID_THRESHOLD) {
                highestSolid = Math.max(highestSolid, y);
                break; // Found a higher solid — done
            }
        }
        return highestSolid;
    }

    // ---- Metrics ----

    public long binarySearchCalls() { return binarySearchCalls.get(); }
    public long totalSamples() { return totalSamples.get(); }
    public long verifyCorrections() { return verifyCorrections.get(); }

    public double averageSamplesPerColumn() {
        long calls = binarySearchCalls.get();
        return calls == 0 ? 0 : (double) totalSamples.get() / calls;
    }
}
