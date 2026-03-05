package com.atlas.generation.surface;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FastSurfaceFinderTest {

    private FastSurfaceFinder finder;

    @BeforeEach
    void setUp() {
        finder = new FastSurfaceFinder();
    }

    @Test
    void flatTerrainFindsExactSurface() {
        // Density > 0 below y=64, ≤ 0 above → surface at 64
        int surface = finder.findSurface(0, 0, y -> y <= 64 ? 1.0 : -1.0);
        assertEquals(64, surface);
    }

    @Test
    void seaLevelTerrain() {
        // Surface at y=63 (sea level)
        int surface = finder.findSurface(0, 0, y -> y <= 63 ? 1.0 : -1.0);
        assertEquals(63, surface);
    }

    @Test
    void entirelyAirReturnsMinY() {
        // All air → density ≤ 0 everywhere
        int surface = finder.findSurface(0, 0, y -> -1.0);
        assertEquals(-64, surface);
    }

    @Test
    void entirelySolidReturnsMaxY() {
        // All solid → density > 0 everywhere
        int surface = finder.findSurface(0, 0, y -> 1.0);
        assertEquals(320, surface);
    }

    @Test
    void deepUndergroundSurface() {
        // Surface very low at y=-50
        int surface = finder.findSurface(0, 0, y -> y <= -50 ? 1.0 : -1.0);
        assertEquals(-50, surface);
    }

    @Test
    void highMountainSurface() {
        // Surface at y=200
        int surface = finder.findSurface(0, 0, y -> y <= 200 ? 1.0 : -1.0);
        assertEquals(200, surface);
    }

    @Test
    void averageSamplesIsLogarithmic() {
        // For 384-block range, binary search needs ~9 samples
        finder.findSurface(0, 0, y -> y <= 100 ? 1.0 : -1.0);
        double avg = finder.averageSamplesPerColumn();
        assertTrue(avg < 30, "Should need far fewer than 384 samples, got: " + avg);
    }

    @Test
    void metricsTrack() {
        finder.findSurface(0, 0, y -> y <= 64 ? 1.0 : -1.0);
        finder.findSurface(5, 5, y -> y <= 100 ? 1.0 : -1.0);
        assertEquals(2, finder.binarySearchCalls());
        assertTrue(finder.totalSamples() > 0);
    }
}
