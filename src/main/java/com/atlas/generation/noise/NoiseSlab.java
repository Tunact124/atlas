package com.atlas.generation.noise;

import java.util.Arrays;

/**
 * Flat, contiguous 3D noise buffer for a region of blocks.
 *
 * Layout: X-major strides for maximal cache locality during column iteration.
 * The entire slab is a single double[] — zero object allocation per sample.
 */
public final class NoiseSlab {

    private static final int DEFAULT_SIZE_XZ = 128; // 8×8 chunks of 16 blocks
    private static final int DEFAULT_SIZE_Y = 384;  // Full world height

    private final double[] densityField;
    private final int originX, originY, originZ;
    private final int sizeX, sizeY, sizeZ;
    private final int strideY;
    private final int strideZ;

    public NoiseSlab(int originX, int originY, int originZ,
                     int sizeX, int sizeY, int sizeZ) {
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.strideY = sizeX;
        this.strideZ = sizeX * sizeY;
        this.densityField = new double[sizeX * sizeY * sizeZ];
    }

    /**
     * Create a slab covering an 8×8 chunk region (128×384×128 blocks).
     *
     * @param regionX region X (chunk >> 3)
     * @param regionZ region Z (chunk >> 3)
     */
    public static NoiseSlab forRegion(int regionX, int regionZ) {
        int worldX = regionX * DEFAULT_SIZE_XZ;
        int worldZ = regionZ * DEFAULT_SIZE_XZ;
        return new NoiseSlab(worldX, -64, worldZ,
                DEFAULT_SIZE_XZ, DEFAULT_SIZE_Y, DEFAULT_SIZE_XZ);
    }

    /**
     * Zero-allocation density lookup by world coordinate.
     * No boxing, no objects created.
     */
    public double sample(int worldX, int worldY, int worldZ) {
        int lx = worldX - originX;
        int ly = worldY - originY;
        int lz = worldZ - originZ;
        return densityField[lx + ly * strideY + lz * strideZ];
    }

    /**
     * Bulk-fill the entire slab using a noise function applied over the coordinate grid.
     * This is the hot path — tight loop over a flat double[], enabling JIT auto-vectorization.
     *
     * @param sampler function that maps (x, y, z) to density value
     */
    public void bake(NoiseSampler sampler) {
        int idx = 0;
        for (int z = 0; z < sizeZ; z++) {
            int wz = originZ + z;
            for (int y = 0; y < sizeY; y++) {
                int wy = originY + y;
                for (int x = 0; x < sizeX; x++) {
                    densityField[idx++] = sampler.sample(originX + x, wy, wz);
                }
            }
        }
    }

    /**
     * Bulk-fill using pre-computed coordinate arrays and an output array.
     * Enables BulkPerlinNoise integration where all coordinates are batched.
     */
    public void bakeFromArrays(double[] outputDensity) {
        if (outputDensity.length != densityField.length) {
            throw new IllegalArgumentException(
                    "Output array length " + outputDensity.length +
                    " does not match slab size " + densityField.length);
        }
        System.arraycopy(outputDensity, 0, densityField, 0, densityField.length);
    }

    public void clear() {
        Arrays.fill(densityField, 0.0);
    }

    // ---- Accessors ----

    public double[] rawDensity() { return densityField; }
    public int originX() { return originX; }
    public int originY() { return originY; }
    public int originZ() { return originZ; }
    public int sizeX() { return sizeX; }
    public int sizeY() { return sizeY; }
    public int sizeZ() { return sizeZ; }
    public int totalSamples() { return densityField.length; }

    /**
     * Check if a world coordinate falls within this slab's bounds.
     */
    public boolean contains(int worldX, int worldY, int worldZ) {
        int lx = worldX - originX;
        int ly = worldY - originY;
        int lz = worldZ - originZ;
        return lx >= 0 && lx < sizeX &&
               ly >= 0 && ly < sizeY &&
               lz >= 0 && lz < sizeZ;
    }

    @FunctionalInterface
    public interface NoiseSampler {
        double sample(int x, int y, int z);
    }
}
