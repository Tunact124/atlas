package com.atlas.generation.noise;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NoiseSlabTest {

    @Test
    void bakeAndSampleReturnConsistentValues() {
        NoiseSlab slab = new NoiseSlab(0, 0, 0, 16, 16, 16);
        slab.bake((x, y, z) -> x + y * 100.0 + z * 10000.0);

        assertEquals(0.0, slab.sample(0, 0, 0));
        assertEquals(5.0 + 3.0 * 100.0 + 7.0 * 10000.0, slab.sample(5, 3, 7));
        assertEquals(15.0 + 15.0 * 100.0 + 15.0 * 10000.0, slab.sample(15, 15, 15));
    }

    @Test
    void bakeFromArraysCopiesDataCorrectly() {
        NoiseSlab slab = new NoiseSlab(0, 0, 0, 4, 4, 4);
        double[] data = new double[64];
        for (int i = 0; i < 64; i++) data[i] = i * 1.5;

        slab.bakeFromArrays(data);

        // Verify first and last
        assertEquals(0.0, slab.sample(0, 0, 0));
        assertEquals(63 * 1.5, slab.sample(3, 3, 3));
    }

    @Test
    void bakeFromArraysRejectsMismatchedLength() {
        NoiseSlab slab = new NoiseSlab(0, 0, 0, 4, 4, 4);
        double[] tooShort = new double[32];

        assertThrows(IllegalArgumentException.class, () -> slab.bakeFromArrays(tooShort));
    }

    @Test
    void containsReturnsCorrectBounds() {
        NoiseSlab slab = new NoiseSlab(10, -64, 20, 16, 384, 16);

        assertTrue(slab.contains(10, -64, 20));
        assertTrue(slab.contains(25, 319, 35));
        assertFalse(slab.contains(9, 0, 20));
        assertFalse(slab.contains(10, 320, 20));
        assertFalse(slab.contains(26, 0, 20));
    }

    @Test
    void forRegionCreatesCorrectDimensions() {
        NoiseSlab slab = NoiseSlab.forRegion(0, 0);

        assertEquals(0, slab.originX());
        assertEquals(-64, slab.originY());
        assertEquals(0, slab.originZ());
        assertEquals(128, slab.sizeX());
        assertEquals(384, slab.sizeY());
        assertEquals(128, slab.sizeZ());
        assertEquals(128 * 384 * 128, slab.totalSamples());
    }

    @Test
    void clearZerosAllValues() {
        NoiseSlab slab = new NoiseSlab(0, 0, 0, 4, 4, 4);
        slab.bake((x, y, z) -> 42.0);
        assertEquals(42.0, slab.sample(0, 0, 0));

        slab.clear();
        assertEquals(0.0, slab.sample(0, 0, 0));
        assertEquals(0.0, slab.sample(3, 3, 3));
    }
}
