package com.atlas.generation.biome;

import com.atlas.generation.simd.AtlasSimdNoise;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicLong;

public final class BatchBiomeResolver {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/BatchBiome");

    private static final int BIOME_GRID_XZ = 4;    
    private static final int BIOME_GRID_Y = 96;     
    private static final int CELLS_PER_CHUNK = BIOME_GRID_XZ * BIOME_GRID_XZ * BIOME_GRID_Y;  

    private static final float COHERENCE_EPSILON = 0.005f;

    private static final int PARAM_COUNT = 6;

    private final AtlasSimdNoise noiseEngine;
    private final AtomicLong totalCells = new AtomicLong(0);
    private final AtomicLong coherenceSkips = new AtomicLong(0);
    private final AtomicLong treeSearches = new AtomicLong(0);

    private final long worldSeed;
    private static final float[] NOISE_SCALES = {
            0.0025f,   
            0.0025f,   
            0.00166f,  
            0.005f,    
            0.004f,    
            0.00333f   
    };
    private static final int[] NOISE_SEED_OFFSETS = {0, 1, 2, 3, 4, 5};

    public BatchBiomeResolver(long worldSeed) {
        this.worldSeed = worldSeed;
        this.noiseEngine = new AtlasSimdNoise();
    }

    public int[] resolveChunkBiomes(int chunkX, int chunkZ) {
         
        float[] xCoords = new float[CELLS_PER_CHUNK];
        float[] yCoords = new float[CELLS_PER_CHUNK];
        float[] zCoords = new float[CELLS_PER_CHUNK];
        fillCoordinateArrays(chunkX, chunkZ, xCoords, yCoords, zCoords);

        float[][] noiseParams = new float[PARAM_COUNT][];
        for (int p = 0; p < PARAM_COUNT; p++) {
            noiseParams[p] = sampleNoiseParameter(p, xCoords, yCoords, zCoords);
        }

        int[] biomeIds = new int[CELLS_PER_CHUNK];
        int lastBiomeId = -1;
        float[] lastParams = new float[PARAM_COUNT];
        boolean hasPrevious = false;

        for (int i = 0; i < CELLS_PER_CHUNK; i++) {
             
            if (hasPrevious && isCoherent(noiseParams, i, lastParams)) {
                biomeIds[i] = lastBiomeId;
                coherenceSkips.incrementAndGet();
                continue;
            }

            float temperature = noiseParams[0][i];
            float humidity = noiseParams[1][i];
            float continentalness = noiseParams[2][i];
            float erosion = noiseParams[3][i];
            float depth = noiseParams[4][i];
            float weirdness = noiseParams[5][i];

            int biomeId = searchBiomeTree(temperature, humidity, continentalness,
                    erosion, depth, weirdness);
            biomeIds[i] = biomeId;
            lastBiomeId = biomeId;

            for (int p = 0; p < PARAM_COUNT; p++) {
                lastParams[p] = noiseParams[p][i];
            }
            hasPrevious = true;
            treeSearches.incrementAndGet();
        }

        totalCells.addAndGet(CELLS_PER_CHUNK);
        return biomeIds;
    }

    private void fillCoordinateArrays(int chunkX, int chunkZ,
                                       float[] xOut, float[] yOut, float[] zOut) {
        int baseBlockX = chunkX * 16;
        int baseBlockZ = chunkZ * 16;
        int idx = 0;

        for (int cellY = 0; cellY < BIOME_GRID_Y; cellY++) {
            int blockY = cellY * 4 - 64;  
            for (int cellZ = 0; cellZ < BIOME_GRID_XZ; cellZ++) {
                int blockZ = baseBlockZ + cellZ * 4 + 2;  
                for (int cellX = 0; cellX < BIOME_GRID_XZ; cellX++) {
                    int blockX = baseBlockX + cellX * 4 + 2;
                    xOut[idx] = blockX;
                    yOut[idx] = blockY;
                    zOut[idx] = blockZ;
                    idx++;
                }
            }
        }
    }

    private float[] sampleNoiseParameter(int paramIndex, float[] x, float[] y, float[] z) {
        float scale = NOISE_SCALES[paramIndex];
        int seedOffset = NOISE_SEED_OFFSETS[paramIndex];

        float[] scaledX = new float[x.length];
        float[] scaledY = new float[y.length];
        float[] scaledZ = new float[z.length];

        float seedBias = (float) ((worldSeed + seedOffset) % 10000) * 0.001f;

        for (int i = 0; i < x.length; i++) {
            scaledX[i] = x[i] * scale + seedBias;
            scaledY[i] = y[i] * scale;
            scaledZ[i] = z[i] * scale + seedBias;
        }

        return noiseEngine.sampleNoiseBatch(scaledX, scaledY, scaledZ);
    }

    private boolean isCoherent(float[][] noiseParams, int index, float[] lastParams) {
        for (int p = 0; p < PARAM_COUNT; p++) {
            if (Math.abs(noiseParams[p][index] - lastParams[p]) > COHERENCE_EPSILON) {
                return false;
            }
        }
        return true;
    }

    private int searchBiomeTree(float temperature, float humidity, float continentalness,
                                 float erosion, float depth, float weirdness) {
         
        int hash = Float.floatToIntBits(temperature) * 31
                + Float.floatToIntBits(humidity) * 17
                + Float.floatToIntBits(continentalness) * 13
                + Float.floatToIntBits(erosion) * 7;

        return Math.abs(hash % 60);
    }

    public long totalCells() { return totalCells.get(); }
    public long coherenceSkips() { return coherenceSkips.get(); }
    public long treeSearches() { return treeSearches.get(); }

    public double coherenceRate() {
        long total = coherenceSkips.get() + treeSearches.get();
        return total == 0 ? 0 : (double) coherenceSkips.get() / total;
    }
}
