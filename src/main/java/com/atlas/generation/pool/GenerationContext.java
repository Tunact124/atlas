package com.atlas.generation.pool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class GenerationContext {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/GenPool");

    private static final int SECTION_SIZE = 16;
    private static final int SECTION_COUNT = 24;    
    private static final int WORLD_HEIGHT = SECTION_SIZE * SECTION_COUNT;  

    static final int BLOCK_BUFFER_SIZE = SECTION_SIZE * SECTION_SIZE * WORLD_HEIGHT;        
    static final int DENSITY_BUFFER_SIZE = SECTION_SIZE * SECTION_SIZE * WORLD_HEIGHT;       
    static final int HEIGHTMAP_BUFFER_SIZE = SECTION_SIZE * SECTION_SIZE;                     
    static final int BIOME_BUFFER_SIZE = 4 * 4 * (WORLD_HEIGHT / 4);                        
    static final int NOISE_COLUMN_SIZE = 5 * 5 * (WORLD_HEIGHT / 4 + 1);                    

    private final int[] blockPalette = new int[BLOCK_BUFFER_SIZE];
    private final double[] densityBuffer = new double[DENSITY_BUFFER_SIZE];
    private final int[] heightmapBuffer = new int[HEIGHTMAP_BUFFER_SIZE];
    private final int[] biomeBuffer = new int[BIOME_BUFFER_SIZE];
    private final double[] noiseColumnCache = new double[NOISE_COLUMN_SIZE];

    private int blockDirtyMark = 0;
    private int densityDirtyMark = 0;
    private int biomeDirtyMark = 0;
    private int noiseDirtyMark = 0;

    private long reuseCount = 0;

    public void reset() {
        if (blockDirtyMark > 0) {
            Arrays.fill(blockPalette, 0, blockDirtyMark, 0);
            blockDirtyMark = 0;
        }
        if (densityDirtyMark > 0) {
            Arrays.fill(densityBuffer, 0, densityDirtyMark, 0.0);
            densityDirtyMark = 0;
        }
        if (biomeDirtyMark > 0) {
            Arrays.fill(biomeBuffer, 0, biomeDirtyMark, 0);
            biomeDirtyMark = 0;
        }
        if (noiseDirtyMark > 0) {
            Arrays.fill(noiseColumnCache, 0, noiseDirtyMark, 0.0);
            noiseDirtyMark = 0;
        }
         
        reuseCount++;
    }

    public int[] blockPalette() { return blockPalette; }

    public void markBlocksDirty(int upToIndex) {
        blockDirtyMark = Math.max(blockDirtyMark, upToIndex);
    }

    public double[] densityBuffer() { return densityBuffer; }

    public void markDensityDirty(int upToIndex) {
        densityDirtyMark = Math.max(densityDirtyMark, upToIndex);
    }

    public int[] heightmapBuffer() { return heightmapBuffer; }

    public int[] biomeBuffer() { return biomeBuffer; }

    public void markBiomesDirty(int upToIndex) {
        biomeDirtyMark = Math.max(biomeDirtyMark, upToIndex);
    }

    public double[] noiseColumnCache() { return noiseColumnCache; }

    public void markNoiseDirty(int upToIndex) {
        noiseDirtyMark = Math.max(noiseDirtyMark, upToIndex);
    }

    public long reuseCount() { return reuseCount; }

    public long memoryFootprint() {
        return (long) BLOCK_BUFFER_SIZE * Integer.BYTES
                + (long) DENSITY_BUFFER_SIZE * Double.BYTES
                + (long) HEIGHTMAP_BUFFER_SIZE * Integer.BYTES
                + (long) BIOME_BUFFER_SIZE * Integer.BYTES
                + (long) NOISE_COLUMN_SIZE * Double.BYTES;
    }
}
