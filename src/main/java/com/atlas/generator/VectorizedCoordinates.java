package com.atlas.generator;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorSpecies;

/**
 * SIMD-aligned coordinate storage for vectorized noise evaluation.
 *
 * Uses plain float arrays instead of MemorySegment — works with
 * FloatVector.fromArray() and avoids --enable-preview requirement.
 */
public final class VectorizedCoordinates {

    public static final VectorSpecies<Float> SPECIES = FloatVector.SPECIES_PREFERRED;

    private final float[] xCoords;
    private final float[] yCoords;
    private final float[] zCoords;
    private final int count;

    public VectorizedCoordinates(int count) {
        int aligned = alignUp(count, SPECIES.length());
        this.xCoords = new float[aligned];
        this.yCoords = new float[aligned];
        this.zCoords = new float[aligned];
        this.count = aligned;
    }

    public void setPosition(int index, float x, float y, float z) {
        xCoords[index] = x;
        yCoords[index] = y;
        zCoords[index] = z;
    }

    public float[] xCoords() {
        return xCoords;
    }

    public float[] yCoords() {
        return yCoords;
    }

    public float[] zCoords() {
        return zCoords;
    }

    public int count() {
        return count;
    }

    public int laneCount() {
        return SPECIES.length();
    }

    private static int alignUp(int value, int alignment) {
        return (value + alignment - 1) & ~(alignment - 1);
    }
}
