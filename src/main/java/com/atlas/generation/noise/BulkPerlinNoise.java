package com.atlas.generation.noise;

import java.util.concurrent.atomic.AtomicLong;

public final class BulkPerlinNoise {

    private static final int PERMUTATION_SIZE = 512;
    private static final int PERMUTATION_MASK = 255;

    private final int[] permutation;
    private final AtomicLong totalSamples = new AtomicLong(0);

    public BulkPerlinNoise(long seed) {
        this.permutation = buildPermutation(seed);
    }

    public void sampleBulk(double[] output, double[] xCoords, double[] yCoords,
                           double[] zCoords, int count) {
        final int[] perm = this.permutation;

        for (int i = 0; i < count; i++) {
            double x = xCoords[i];
            double y = yCoords[i];
            double z = zCoords[i];

            int xi = fastFloor(x);
            int yi = fastFloor(y);
            int zi = fastFloor(z);
            double xf = x - xi;
            double yf = y - yi;
            double zf = z - zi;

            double u = fade(xf);
            double v = fade(yf);
            double w = fade(zf);

            int a =  perm[xi & PERMUTATION_MASK] + yi;
            int aa = perm[a  & PERMUTATION_MASK] + zi;
            int ab = perm[(a + 1) & PERMUTATION_MASK] + zi;
            int b =  perm[(xi + 1) & PERMUTATION_MASK] + yi;
            int ba = perm[b  & PERMUTATION_MASK] + zi;
            int bb = perm[(b + 1) & PERMUTATION_MASK] + zi;

            output[i] = lerp(w,
                lerp(v,
                    lerp(u, grad(perm[aa & PERMUTATION_MASK], xf, yf, zf),
                            grad(perm[ba & PERMUTATION_MASK], xf - 1, yf, zf)),
                    lerp(u, grad(perm[ab & PERMUTATION_MASK], xf, yf - 1, zf),
                            grad(perm[bb & PERMUTATION_MASK], xf - 1, yf - 1, zf))),
                lerp(v,
                    lerp(u, grad(perm[(aa + 1) & PERMUTATION_MASK], xf, yf, zf - 1),
                            grad(perm[(ba + 1) & PERMUTATION_MASK], xf - 1, yf, zf - 1)),
                    lerp(u, grad(perm[(ab + 1) & PERMUTATION_MASK], xf, yf - 1, zf - 1),
                            grad(perm[(bb + 1) & PERMUTATION_MASK], xf - 1, yf - 1, zf - 1)))
            );
        }

        totalSamples.addAndGet(count);
    }

    public void sampleOctavesFused(double[] output, double[] xCoords, double[] yCoords,
                                   double[] zCoords, int count,
                                   int octaves, double lacunarity, double persistence) {
        final int[] perm = this.permutation;

        double[] frequencies = new double[octaves];
        double[] amplitudes = new double[octaves];
        frequencies[0] = 1.0;
        amplitudes[0] = 1.0;
        for (int o = 1; o < octaves; o++) {
            frequencies[o] = frequencies[o - 1] * lacunarity;
            amplitudes[o] = amplitudes[o - 1] * persistence;
        }

        for (int i = 0; i < count; i++) {
            double px = xCoords[i];
            double py = yCoords[i];
            double pz = zCoords[i];
            double total = 0.0;

            for (int o = 0; o < octaves; o++) {
                double fx = px * frequencies[o];
                double fy = py * frequencies[o];
                double fz = pz * frequencies[o];

                int xi = fastFloor(fx);
                int yi = fastFloor(fy);
                int zi = fastFloor(fz);
                double xf = fx - xi;
                double yf = fy - yi;
                double zf = fz - zi;

                double u = fade(xf);
                double v = fade(yf);
                double w = fade(zf);

                int a =  perm[xi & PERMUTATION_MASK] + yi;
                int aa = perm[a  & PERMUTATION_MASK] + zi;
                int ab = perm[(a + 1) & PERMUTATION_MASK] + zi;
                int b =  perm[(xi + 1) & PERMUTATION_MASK] + yi;
                int ba = perm[b  & PERMUTATION_MASK] + zi;
                int bb = perm[(b + 1) & PERMUTATION_MASK] + zi;

                double noise = lerp(w,
                    lerp(v,
                        lerp(u, grad(perm[aa & PERMUTATION_MASK], xf, yf, zf),
                                grad(perm[ba & PERMUTATION_MASK], xf - 1, yf, zf)),
                        lerp(u, grad(perm[ab & PERMUTATION_MASK], xf, yf - 1, zf),
                                grad(perm[bb & PERMUTATION_MASK], xf - 1, yf - 1, zf))),
                    lerp(v,
                        lerp(u, grad(perm[(aa + 1) & PERMUTATION_MASK], xf, yf, zf - 1),
                                grad(perm[(ba + 1) & PERMUTATION_MASK], xf - 1, yf, zf - 1)),
                        lerp(u, grad(perm[(ab + 1) & PERMUTATION_MASK], xf, yf - 1, zf - 1),
                                grad(perm[(bb + 1) & PERMUTATION_MASK], xf - 1, yf - 1, zf - 1)))
                );

                total += amplitudes[o] * noise;
            }

            output[i] = total;
        }

        totalSamples.addAndGet((long) count * octaves);
    }

    private static double fade(double t) {
         
        return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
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

    private static int fastFloor(double value) {
        int i = (int) value;
        return value < i ? i - 1 : i;
    }

    private static int[] buildPermutation(long seed) {
        int[] perm = new int[PERMUTATION_SIZE];
         
        for (int i = 0; i < 256; i++) {
            perm[i] = i;
        }
         
        java.util.Random rng = new java.util.Random(seed);
        for (int i = 255; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int tmp = perm[i];
            perm[i] = perm[j];
            perm[j] = tmp;
        }
         
        System.arraycopy(perm, 0, perm, 256, 256);
        return perm;
    }

    public long totalSamples() { return totalSamples.get(); }
}
