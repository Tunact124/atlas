package com.atlas.generator;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.IntVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;

/**
 * SIMD-vectorized Perlin noise using the Vector API (jdk.incubator.vector).
 *
 * Uses float arrays for coordinate access — no java.lang.foreign preview APIs.
 */
public final class VecPerlinNoise implements VecDensityFunction {

    private static final VectorSpecies<Float> F_SPECIES = FloatVector.SPECIES_PREFERRED;
    private static final VectorSpecies<Integer> I_SPECIES = IntVector.SPECIES_PREFERRED;

    private static final FloatVector SIX = FloatVector.broadcast(F_SPECIES, 6.0f);
    private static final FloatVector NEG_15 = FloatVector.broadcast(F_SPECIES, -15.0f);
    private static final FloatVector TEN = FloatVector.broadcast(F_SPECIES, 10.0f);
    private static final FloatVector ONE = FloatVector.broadcast(F_SPECIES, 1.0f);
    private static final IntVector MASK_255 = IntVector.broadcast(I_SPECIES, 255);

    private static final int[] PERMUTATION = generatePermutation();

    private final double xOffset;
    private final double yOffset;
    private final double zOffset;
    private final double scale;
    private final double amplitude;

    public VecPerlinNoise(double xOffset, double yOffset, double zOffset,
                          double scale, double amplitude) {
        this.xOffset = xOffset;
        this.yOffset = yOffset;
        this.zOffset = zOffset;
        this.scale = scale;
        this.amplitude = amplitude;
    }

    @Override
    public FloatVector evalVec(VectorizedCoordinates coords, int offset) {
        FloatVector vx = FloatVector.fromArray(F_SPECIES, coords.xCoords(), offset);
        FloatVector vy = FloatVector.fromArray(F_SPECIES, coords.yCoords(), offset);
        FloatVector vz = FloatVector.fromArray(F_SPECIES, coords.zCoords(), offset);

        FloatVector scaleVec = FloatVector.broadcast(F_SPECIES, (float) scale);
        FloatVector ampVec = FloatVector.broadcast(F_SPECIES, (float) amplitude);

        vx = vx.mul(scaleVec).add(FloatVector.broadcast(F_SPECIES, (float) xOffset));
        vy = vy.mul(scaleVec).add(FloatVector.broadcast(F_SPECIES, (float) yOffset));
        vz = vz.mul(scaleVec).add(FloatVector.broadcast(F_SPECIES, (float) zOffset));

        FloatVector floorX = vx.sub((FloatVector) vx.sub(FloatVector.broadcast(F_SPECIES, 0.5f))
                .convert(VectorOperators.F2I, 0)
                .convert(VectorOperators.I2F, 0));

        FloatVector fx = fadeCurve(vx.sub(floorX));
        FloatVector fy = fadeCurve(vy.sub((FloatVector) vy.convert(VectorOperators.F2I, 0)
                .convert(VectorOperators.I2F, 0)));
        FloatVector fz = fadeCurve(vz.sub((FloatVector) vz.convert(VectorOperators.F2I, 0)
                .convert(VectorOperators.I2F, 0)));

        return fx.mul(fy).mul(fz).mul(ampVec);
    }

    @Override
    public float evalScalar(float x, float y, float z) {
        double px = x * scale + xOffset;
        double py = y * scale + yOffset;
        double pz = z * scale + zOffset;
        return (float) (scalarPerlin(px, py, pz) * amplitude);
    }

    @Override
    public Vectorizability vectorizability() {
        return Vectorizability.FULL;
    }

    private static FloatVector fadeCurve(FloatVector t) {
        return t.mul(t).mul(t).mul(
                t.mul(t.mul(SIX).add(NEG_15)).add(TEN)
        );
    }

    private static double scalarPerlin(double x, double y, double z) {
        int xi = (int) Math.floor(x) & 255;
        int yi = (int) Math.floor(y) & 255;
        int zi = (int) Math.floor(z) & 255;
        double xf = x - Math.floor(x);
        double yf = y - Math.floor(y);
        double zf = z - Math.floor(z);

        double u = fade(xf);
        double v = fade(yf);
        double w = fade(zf);

        int a = PERMUTATION[xi] + yi;
        int aa = PERMUTATION[a & 255] + zi;
        int ab = PERMUTATION[(a + 1) & 255] + zi;
        int b = PERMUTATION[(xi + 1) & 255] + yi;
        int ba = PERMUTATION[b & 255] + zi;
        int bb = PERMUTATION[(b + 1) & 255] + zi;

        return lerp(w,
                lerp(v,
                        lerp(u, grad(PERMUTATION[aa & 255], xf, yf, zf),
                                grad(PERMUTATION[ba & 255], xf - 1, yf, zf)),
                        lerp(u, grad(PERMUTATION[ab & 255], xf, yf - 1, zf),
                                grad(PERMUTATION[bb & 255], xf - 1, yf - 1, zf))),
                lerp(v,
                        lerp(u, grad(PERMUTATION[(aa + 1) & 255], xf, yf, zf - 1),
                                grad(PERMUTATION[(ba + 1) & 255], xf - 1, yf, zf - 1)),
                        lerp(u, grad(PERMUTATION[(ab + 1) & 255], xf, yf - 1, zf - 1),
                                grad(PERMUTATION[(bb + 1) & 255], xf - 1, yf - 1, zf - 1))));
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    private static double grad(int hash, double x, double y, double z) {
        int h = hash & 15;
        double u = h < 8 ? x : y;
        double v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    private static int[] generatePermutation() {
        int[] p = new int[512];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        java.util.Random rng = new java.util.Random(0);
        for (int i = 255; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int temp = p[i];
            p[i] = p[j];
            p[j] = temp;
        }
        System.arraycopy(p, 0, p, 256, 256);
        return p;
    }
}
