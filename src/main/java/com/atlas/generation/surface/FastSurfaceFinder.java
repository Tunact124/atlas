package com.atlas.generation.surface;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.ToDoubleFunction;

public final class FastSurfaceFinder {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/FastSurface");

    private static final int WORLD_MIN_Y = -64;
    private static final int WORLD_MAX_Y = 320;
    private static final int WORLD_HEIGHT = WORLD_MAX_Y - WORLD_MIN_Y;  

    private static final int VERIFY_RADIUS = 8;

    private static final double DENSITY_SOLID_THRESHOLD = 0.0;

    private final AtomicLong binarySearchCalls = new AtomicLong(0);
    private final AtomicLong totalSamples = new AtomicLong(0);
    private final AtomicLong verifyCorrections = new AtomicLong(0);

    public int findSurface(int x, int z, ToDoubleFunction<Integer> densityAt) {
        binarySearchCalls.incrementAndGet();

        double topDensity = densityAt.applyAsDouble(WORLD_MAX_Y);
        totalSamples.incrementAndGet();
        if (topDensity > DENSITY_SOLID_THRESHOLD) {
            return WORLD_MAX_Y;
        }

        double bottomDensity = densityAt.applyAsDouble(WORLD_MIN_Y);
        totalSamples.incrementAndGet();
        if (bottomDensity <= DENSITY_SOLID_THRESHOLD) {
            return WORLD_MIN_Y;
        }

        int low = WORLD_MIN_Y;
        int high = WORLD_MAX_Y;
        int samples = 2;  

        while (high - low > 1) {
            int mid = (low + high) >> 1;  
            double density = densityAt.applyAsDouble(mid);
            samples++;

            if (density > DENSITY_SOLID_THRESHOLD) {
                low = mid;
            } else {
                high = mid;
            }
        }

        totalSamples.addAndGet(samples);

        int verified = verifyResult(low, densityAt);
        if (verified != low) {
            verifyCorrections.incrementAndGet();
        }

        return verified;
    }

    private int verifyResult(int approximate, ToDoubleFunction<Integer> densityAt) {
        int checkTop = Math.min(WORLD_MAX_Y, approximate + VERIFY_RADIUS);
        int checkBottom = Math.max(WORLD_MIN_Y, approximate - VERIFY_RADIUS);

        int highestSolid = approximate;
        for (int y = checkTop; y >= checkBottom; y--) {
            double density = densityAt.applyAsDouble(y);
            if (density > DENSITY_SOLID_THRESHOLD) {
                highestSolid = Math.max(highestSolid, y);
                break;  
            }
        }
        return highestSolid;
    }

    public long binarySearchCalls() { return binarySearchCalls.get(); }
    public long totalSamples() { return totalSamples.get(); }
    public long verifyCorrections() { return verifyCorrections.get(); }

    public double averageSamplesPerColumn() {
        long calls = binarySearchCalls.get();
        return calls == 0 ? 0 : (double) totalSamples.get() / calls;
    }
}
