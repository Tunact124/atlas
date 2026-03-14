package com.atlas.generation.surface;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicLong;

public final class InterpolatedHeightmap {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/HeightmapInterp");

    private static final int CHUNK_SIZE = 16;
    private static final int GRID_STEP = 4;
    private static final int GRID_CORNERS = (CHUNK_SIZE / GRID_STEP) + 1;  

    private static final int VERIFICATION_THRESHOLD = 3;

    private static final double SPOT_CHECK_RATE = 0.05;

    private final FastSurfaceFinder surfaceFinder;
    private final AtomicLong interpolatedCols = new AtomicLong(0);
    private final AtomicLong exactCols = new AtomicLong(0);
    private final AtomicLong spotCheckCorrections = new AtomicLong(0);

    public InterpolatedHeightmap(FastSurfaceFinder surfaceFinder) {
        this.surfaceFinder = surfaceFinder;
    }

    public int[] computeHeightmap(int chunkX, int chunkZ, DensityFunction3D densityFn) {
        int baseX = chunkX * CHUNK_SIZE;
        int baseZ = chunkZ * CHUNK_SIZE;

        int[][] cornerHeights = new int[GRID_CORNERS][GRID_CORNERS];
        for (int gz = 0; gz < GRID_CORNERS; gz++) {
            for (int gx = 0; gx < GRID_CORNERS; gx++) {
                int worldX = baseX + gx * GRID_STEP;
                int worldZ = baseZ + gz * GRID_STEP;
                cornerHeights[gz][gx] = surfaceFinder.findSurface(worldX, worldZ,
                        y -> densityFn.sample(worldX, y, worldZ));
                exactCols.incrementAndGet();
            }
        }

        int[] heightmap = new int[CHUNK_SIZE * CHUNK_SIZE];

        for (int localZ = 0; localZ < CHUNK_SIZE; localZ++) {
            for (int localX = 0; localX < CHUNK_SIZE; localX++) {
                int cellX = localX / GRID_STEP;  
                int cellZ = localZ / GRID_STEP;

                int cx0 = Math.min(cellX, GRID_CORNERS - 2);
                int cz0 = Math.min(cellZ, GRID_CORNERS - 2);
                int cx1 = cx0 + 1;
                int cz1 = cz0 + 1;

                float tx = (localX - cx0 * GRID_STEP) / (float) GRID_STEP;
                float tz = (localZ - cz0 * GRID_STEP) / (float) GRID_STEP;

                float h00 = cornerHeights[cz0][cx0];
                float h10 = cornerHeights[cz0][cx1];
                float h01 = cornerHeights[cz1][cx0];
                float h11 = cornerHeights[cz1][cx1];

                int interpolated = Math.round(
                        h00 * (1 - tx) * (1 - tz) +
                        h10 * tx * (1 - tz) +
                        h01 * (1 - tx) * tz +
                        h11 * tx * tz
                );

                boolean isCorner = (localX % GRID_STEP == 0) && (localZ % GRID_STEP == 0);
                if (!isCorner && shouldSpotCheck(localX, localZ)) {
                    int worldX = baseX + localX;
                    int worldZ = baseZ + localZ;
                    int exact = surfaceFinder.findSurface(worldX, worldZ,
                            y -> densityFn.sample(worldX, y, worldZ));

                    if (Math.abs(exact - interpolated) > VERIFICATION_THRESHOLD) {
                        interpolated = exact;
                        spotCheckCorrections.incrementAndGet();
                    }
                    exactCols.incrementAndGet();
                }

                heightmap[localZ * CHUNK_SIZE + localX] = interpolated;
                interpolatedCols.incrementAndGet();
            }
        }

        return heightmap;
    }

    private static boolean shouldSpotCheck(int x, int z) {
         
        return ((x * 31 + z * 17) & 0x1F) == 0;
    }

    public long interpolatedCols() { return interpolatedCols.get(); }
    public long exactCols() { return exactCols.get(); }
    public long spotCheckCorrections() { return spotCheckCorrections.get(); }

    public double interpolationRate() {
        long total = interpolatedCols.get();
        long exact = exactCols.get();
        return total == 0 ? 0 : 1.0 - (double) exact / total;
    }

    @FunctionalInterface
    public interface DensityFunction3D {
        double sample(int worldX, int worldY, int worldZ);
    }
}
