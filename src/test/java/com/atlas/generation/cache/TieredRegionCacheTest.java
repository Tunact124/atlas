package com.atlas.generation.cache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TieredRegionCacheTest {

    private TieredRegionCache cache;

    @BeforeEach
    void setUp() {
        cache = new TieredRegionCache(4); // small L2 for testing
    }

    @Test
    void acquireReturnsFreshStoreOnColdMiss() {
        RegionDataStore store = cache.acquireForGeneration(0, 0);

        assertNotNull(store);
        assertEquals(0, store.regionX());
        assertEquals(0, store.regionZ());
        assertEquals(1, cache.misses());
    }

    @Test
    void acquireSameRegionReturnsL1Hit() {
        RegionDataStore first = cache.acquireForGeneration(0, 0);
        RegionDataStore second = cache.acquireForGeneration(0, 0);

        assertSame(first, second);
        assertEquals(1, cache.l1Hits());
    }

    @Test
    void completeGenerationDemotesToL2() {
        cache.acquireForGeneration(0, 0);
        cache.completeGeneration(0, 0);

        // Re-acquiring should hit L2
        RegionDataStore fromL2 = cache.acquireForGeneration(0, 0);
        assertNotNull(fromL2);
        assertEquals(1, cache.l2Hits());
    }

    @Test
    void l2EvictsToL3WhenFull() {
        // Fill L2 beyond capacity (4)
        for (int i = 0; i < 6; i++) {
            cache.acquireForGeneration(i, 0);
            cache.completeGeneration(i, 0);
        }

        // Earliest entries should have been evicted to L3
        assertTrue(cache.l3Size() > 0);
    }

    @Test
    void lookupHeightmapFromL1() {
        RegionDataStore store = cache.acquireForGeneration(5, 5);
        store.setWorldSurfaceHeight(0, 0, 77);

        int[] heightmap = cache.lookupHeightmap(5, 5);
        assertNotNull(heightmap);
        assertEquals(77, heightmap[0]);
    }

    @Test
    void lookupHeightmapFromL3AfterFullDemotion() {
        // Acquire and complete
        RegionDataStore store = cache.acquireForGeneration(10, 10);
        store.setWorldSurfaceHeight(0, 0, 42);
        cache.completeGeneration(10, 10);

        // Force L2 eviction by filling L2
        for (int i = 0; i < 5; i++) {
            cache.acquireForGeneration(100 + i, 0);
            cache.completeGeneration(100 + i, 0);
        }

        // L3 lookup should return the heightmap
        int[] heightmap = cache.lookupHeightmap(10, 10);
        assertNotNull(heightmap);
        assertEquals(42, heightmap[0]);
    }

    @Test
    void evictDistantRemovesL3Entries() {
        // Populate L3 with distant entries
        for (int i = 0; i < 10; i++) {
            cache.acquireForGeneration(i * 100, 0);
            cache.completeGeneration(i * 100, 0);
        }
        // Force to L3
        for (int i = 0; i < 10; i++) {
            cache.acquireForGeneration(2000 + i, 0);
            cache.completeGeneration(2000 + i, 0);
        }

        int before = cache.l3Size();
        int evicted = cache.evictDistant(0, 0, 5);

        assertTrue(evicted > 0 || before == 0, "Should evict distant L3 entries");
    }
}
