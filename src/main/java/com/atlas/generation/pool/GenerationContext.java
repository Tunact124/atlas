package com.atlas.generation.pool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-local pooled generation context.
 *
 * Each generation worker thread gets a pre-allocated set of buffers
 * that are REUSED across chunk generations — zero allocation per chunk.
 *
 * Buffers:
 *   - blockPalette:   16×16×384 = 98304 block state palette indices
 *   - densityBuffer:  16×16×384 = 98304 density samples
 *   - heightmapBuffer: 16×16 = 256 surface heights
 *   - biomeBuffer:    4×4×96 = 1536 biome IDs
 *   - noiseColumnCache: 5×5×97 = 2425 noise interpolation values
 *
 * The dirty-tracking system avoids clearing unused portions:
 *   only the range [0, dirtyMark) is cleared on reset.
 *
 * Expected: 20-30% reduction in GC pressure, smoother frame times.
 */
public final class GenerationContext {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/GenPool");

    // Minecraft world dimensions
    private static final int SECTION_SIZE = 16;
    private static final int SECTION_COUNT = 24;   // -64 to 320 = 384 blocks = 24 sections
    private static final int WORLD_HEIGHT = SECTION_SIZE * SECTION_COUNT; // 384

    // Buffer sizes derived from Minecraft's actual dimensions
    static final int BLOCK_BUFFER_SIZE = SECTION_SIZE * SECTION_SIZE * WORLD_HEIGHT;       // 98304
    static final int DENSITY_BUFFER_SIZE = SECTION_SIZE * SECTION_SIZE * WORLD_HEIGHT;      // 98304
    static final int HEIGHTMAP_BUFFER_SIZE = SECTION_SIZE * SECTION_SIZE;                    // 256
    static final int BIOME_BUFFER_SIZE = 4 * 4 * (WORLD_HEIGHT / 4);                       // 1536
    static final int NOISE_COLUMN_SIZE = 5 * 5 * (WORLD_HEIGHT / 4 + 1);                   // 2425

    // Pre-allocated buffers — reused per generation
    private final int[] blockPalette = new int[BLOCK_BUFFER_SIZE];
    private final double[] densityBuffer = new double[DENSITY_BUFFER_SIZE];
    private final int[] heightmapBuffer = new int[HEIGHTMAP_BUFFER_SIZE];
    private final int[] biomeBuffer = new int[BIOME_BUFFER_SIZE];
    private final double[] noiseColumnCache = new double[NOISE_COLUMN_SIZE];

    // Dirty tracking: only clear what was actually used
    private int blockDirtyMark = 0;
    private int densityDirtyMark = 0;
    private int biomeDirtyMark = 0;
    private int noiseDirtyMark = 0;

    // Per-context reuse counter
    private long reuseCount = 0;

    /**
     * Reset buffers for a new chunk generation.
     * Only clears the range that was actually dirtied.
     */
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
        // Heightmap is always fully written per chunk — no need to clear
        reuseCount++;
    }

    // ---- Buffer accessors with dirty tracking ----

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

    /**
     * Approximate memory footprint of this context in bytes.
     */
    public long memoryFootprint() {
        return (long) BLOCK_BUFFER_SIZE * Integer.BYTES
                + (long) DENSITY_BUFFER_SIZE * Double.BYTES
                + (long) HEIGHTMAP_BUFFER_SIZE * Integer.BYTES
                + (long) BIOME_BUFFER_SIZE * Integer.BYTES
                + (long) NOISE_COLUMN_SIZE * Double.BYTES;
    }
}
