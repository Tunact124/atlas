package com.atlas.generation.noise;

import java.util.Arrays;

public final class NoiseSlab {

    private static final int DEFAULT_SIZE_XZ = 128;  
    private static final int DEFAULT_SIZE_Y = 384;   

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

    public static NoiseSlab forRegion(int regionX, int regionZ) {
        int worldX = regionX * DEFAULT_SIZE_XZ;
        int worldZ = regionZ * DEFAULT_SIZE_XZ;
        return new NoiseSlab(worldX, -64, worldZ,
                DEFAULT_SIZE_XZ, DEFAULT_SIZE_Y, DEFAULT_SIZE_XZ);
    }

    public double sample(int worldX, int worldY, int worldZ) {
        int lx = worldX - originX;
        int ly = worldY - originY;
        int lz = worldZ - originZ;
        return densityField[lx + ly * strideY + lz * strideZ];
    }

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

    public double[] rawDensity() { return densityField; }
    public int originX() { return originX; }
    public int originY() { return originY; }
    public int originZ() { return originZ; }
    public int sizeX() { return sizeX; }
    public int sizeY() { return sizeY; }
    public int sizeZ() { return sizeZ; }
    public int totalSamples() { return densityField.length; }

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
