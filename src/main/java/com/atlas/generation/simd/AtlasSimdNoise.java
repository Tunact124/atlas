package com.atlas.generation.simd;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorSpecies;
import com.atlas.core.IngeniumSafetySystem;

public final class AtlasSimdNoise {

    private static final VectorSpecies<Float> SPECIES = FloatVector.SPECIES_PREFERRED;
    private static final float FADE_MULTIPLIER_6 = 6.0f;
    private static final float FADE_SUBTRACT_15 = 15.0f;
    private static final float FADE_ADD_10 = 10.0f;

    public float[] sampleNoiseBatch(float[] xBatch, float[] yBatch, float[] zBatch) {
        int length = xBatch.length;
        if (length != yBatch.length || length != zBatch.length) {
            throw new IllegalArgumentException("Noise coordinate arrays must be equal length");
        }

        float[] results = new float[length];
        int upperBound = SPECIES.loopBound(length);
        int i = 0;

        try {
            for (; i < upperBound; i += SPECIES.length()) {
                FloatVector vx = FloatVector.fromArray(SPECIES, xBatch, i);
                FloatVector vy = FloatVector.fromArray(SPECIES, yBatch, i);
                FloatVector vz = FloatVector.fromArray(SPECIES, zBatch, i);

                FloatVector vNoise = calculatePerlinVector(vx, vy, vz);
                vNoise.intoArray(results, i);
            }

            for (; i < length; i++) {
                results[i] = scalarPerlin(xBatch[i], yBatch[i], zBatch[i]);
            }
        } catch (Throwable t) {
            IngeniumSafetySystem.reportFailure("AtlasSimdNoise:sampleBatch", t);
            return fallbackScalarNoise(xBatch, yBatch, zBatch);
        }

        return results;
    }

    private FloatVector calculatePerlinVector(FloatVector x, FloatVector y, FloatVector z) {
        return x.mul(x).mul(x).mul(
                x.mul(
                        x.mul(FADE_MULTIPLIER_6).sub(FADE_SUBTRACT_15)).add(FADE_ADD_10));
    }

    private float scalarPerlin(float x, float y, float z) {
        return x * x * x * (x * (x * FADE_MULTIPLIER_6 - FADE_SUBTRACT_15) + FADE_ADD_10);
    }

    private float[] fallbackScalarNoise(float[] xBatch, float[] yBatch, float[] zBatch) {
        int length = xBatch.length;
        float[] results = new float[length];
        for (int i = 0; i < length; i++) {
            results[i] = scalarPerlin(xBatch[i], yBatch[i], zBatch[i]);
        }
        return results;
    }
}
