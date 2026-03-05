package com.atlas.generation.noise;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BulkPerlinNoiseTest {

    private static final long TEST_SEED = 12345L;
    private static final double NOISE_TOLERANCE = 1.0;

    @Test
    void sampleBulkProducesValuesInExpectedRange() {
        BulkPerlinNoise noise = new BulkPerlinNoise(TEST_SEED);
        int count = 1000;
        double[] output = new double[count];
        double[] x = new double[count];
        double[] y = new double[count];
        double[] z = new double[count];

        for (int i = 0; i < count; i++) {
            x[i] = i * 0.1;
            y[i] = i * 0.05;
            z[i] = i * 0.08;
        }

        noise.sampleBulk(output, x, y, z, count);

        for (int i = 0; i < count; i++) {
            // Perlin noise output should be in [-1, 1] range
            assertTrue(output[i] >= -NOISE_TOLERANCE && output[i] <= NOISE_TOLERANCE,
                    "Noise value " + output[i] + " at index " + i + " out of range");
        }
    }

    @Test
    void sampleBulkIsDeterministic() {
        BulkPerlinNoise noise = new BulkPerlinNoise(TEST_SEED);
        int count = 100;
        double[] output1 = new double[count];
        double[] output2 = new double[count];
        double[] x = new double[count];
        double[] y = new double[count];
        double[] z = new double[count];

        for (int i = 0; i < count; i++) {
            x[i] = i * 0.3;
            y[i] = i * 0.2;
            z[i] = i * 0.1;
        }

        noise.sampleBulk(output1, x, y, z, count);
        noise.sampleBulk(output2, x, y, z, count);

        assertArrayEquals(output1, output2);
    }

    @Test
    void sampleOctavesFusedProducesMoreDetailThanSingleOctave() {
        BulkPerlinNoise noise = new BulkPerlinNoise(TEST_SEED);
        int count = 100;
        double[] singleOctave = new double[count];
        double[] multiOctave = new double[count];
        double[] x = new double[count];
        double[] y = new double[count];
        double[] z = new double[count];

        for (int i = 0; i < count; i++) {
            x[i] = i * 0.05;
            y[i] = 0.0;
            z[i] = 0.0;
        }

        noise.sampleBulk(singleOctave, x, y, z, count);
        noise.sampleOctavesFused(multiOctave, x, y, z, count, 4, 2.0, 0.5);

        // Multi-octave should differ from single-octave due to higher frequencies
        boolean anyDifference = false;
        for (int i = 0; i < count; i++) {
            if (Math.abs(singleOctave[i] - multiOctave[i]) > 0.001) {
                anyDifference = true;
                break;
            }
        }
        assertTrue(anyDifference, "Multi-octave noise should differ from single-octave");
    }

    @Test
    void differentSeedsProduceDifferentNoise() {
        BulkPerlinNoise noise1 = new BulkPerlinNoise(1L);
        BulkPerlinNoise noise2 = new BulkPerlinNoise(9999L);
        int count = 50;
        double[] out1 = new double[count];
        double[] out2 = new double[count];
        double[] x = new double[count];
        double[] y = new double[count];
        double[] z = new double[count];

        for (int i = 0; i < count; i++) {
            x[i] = i * 0.7;
            y[i] = i * 0.3;
            z[i] = i * 0.5;
        }

        noise1.sampleBulk(out1, x, y, z, count);
        noise2.sampleBulk(out2, x, y, z, count);

        boolean anyDifference = false;
        for (int i = 0; i < count; i++) {
            if (Math.abs(out1[i] - out2[i]) > 0.0001) {
                anyDifference = true;
                break;
            }
        }
        assertTrue(anyDifference, "Different seeds should produce different noise");
    }

    @Test
    void totalSamplesCountIsAccurate() {
        BulkPerlinNoise noise = new BulkPerlinNoise(TEST_SEED);
        assertEquals(0, noise.totalSamples());

        double[] out = new double[50];
        double[] coords = new double[50];
        noise.sampleBulk(out, coords, coords, coords, 50);
        assertEquals(50, noise.totalSamples());

        noise.sampleOctavesFused(out, coords, coords, coords, 50, 4, 2.0, 0.5);
        assertEquals(50 + 200, noise.totalSamples()); // 50 single + 50*4 octaves
    }
}
