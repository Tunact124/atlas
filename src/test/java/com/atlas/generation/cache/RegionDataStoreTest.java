package com.atlas.generation.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RegionDataStoreTest {

    @Test
    void heightmapReadWriteConsistency() {
        RegionDataStore store = new RegionDataStore(0, 0);

        store.setWorldSurfaceHeight(10, 20, 73);
        store.setOceanFloorHeight(10, 20, 42);
        store.setMotionBlockingHeight(10, 20, 100);

        assertEquals(73, store.getWorldSurfaceHeight(10, 20));
        assertEquals(42, store.getOceanFloorHeight(10, 20));
        assertEquals(100, store.getMotionBlockingHeight(10, 20));
    }

    @Test
    void biomeIdReadWriteConsistency() {
        RegionDataStore store = new RegionDataStore(0, 0);

        store.setBiomeId(5, 10, 15, 42);
        assertEquals(42, store.getBiomeId(5, 10, 15));
    }

    @Test
    void densityReadWriteConsistency() {
        RegionDataStore store = new RegionDataStore(0, 0);

        store.setDensity(3, 7, 11, -0.625);
        assertEquals(-0.625, store.getDensity(3, 7, 11));
    }

    @Test
    void structureBoundingBoxAddAndCount() {
        RegionDataStore store = new RegionDataStore(0, 0);
        assertEquals(0, store.structureCount());

        store.addStructureBBox(0, 0, 0, 100, 64, 100);
        store.addStructureBBox(200, 0, 200, 300, 128, 300);
        assertEquals(2, store.structureCount());
    }

    @Test
    void statusBitTracking() {
        RegionDataStore store = new RegionDataStore(0, 0);

        assertFalse(store.hasStatus(3, 5, 2));
        store.markStatus(3, 5, 2);
        assertTrue(store.hasStatus(3, 5, 2));
        // Other bits remain unset
        assertFalse(store.hasStatus(3, 5, 3));
    }

    @Test
    void stripVolumetricKeepsHeightmaps() {
        RegionDataStore store = new RegionDataStore(0, 0);

        store.setWorldSurfaceHeight(0, 0, 64);
        store.setDensity(0, 0, 0, 1.0);
        store.setBiomeId(0, 0, 0, 5);
        store.addStructureBBox(0, 0, 0, 10, 10, 10);

        store.stripVolumetric();

        // Heightmaps preserved
        assertEquals(64, store.getWorldSurfaceHeight(0, 0));
        // Volumetric data zeroed
        assertEquals(0.0, store.getDensity(0, 0, 0));
        assertEquals(0, store.getBiomeId(0, 0, 0));
        assertEquals(0, store.structureCount());
    }

    @Test
    void copyWorldSurfaceIsIndependentCopy() {
        RegionDataStore store = new RegionDataStore(0, 0);
        store.setWorldSurfaceHeight(5, 5, 99);

        int[] copy = store.copyWorldSurface();
        assertEquals(99, copy[5 + 5 * RegionDataStore.REGION_BLOCKS]);

        // Mutating the copy does not affect the store
        copy[5 + 5 * RegionDataStore.REGION_BLOCKS] = 0;
        assertEquals(99, store.getWorldSurfaceHeight(5, 5));
    }

    @Test
    void densityOffsetComputesCorrectly() {
        RegionDataStore store = new RegionDataStore(0, 0);

        // Local chunk (0,0) → quarter-res offset 0
        assertEquals(0, store.getDensityOffset(0, 0));
        // Local chunk (1,0) → quarter-res offset 4 (1 chunk = 4 quarter-blocks)
        assertEquals(4, store.getDensityOffset(1, 0));
        // Local chunk (0,1) → offset increases by a full quarter-res row
        assertEquals(4 * 32, store.getDensityOffset(0, 1));
    }
}
