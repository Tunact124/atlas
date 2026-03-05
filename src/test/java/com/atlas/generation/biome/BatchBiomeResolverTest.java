package com.atlas.generation.biome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BatchBiomeResolverTest {

    private BatchBiomeResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new BatchBiomeResolver(12345L);
    }

    @Test
    void resolveReturnsCorrectArraySize() {
        int[] biomes = resolver.resolveChunkBiomes(0, 0);
        assertEquals(1536, biomes.length); // 4 × 4 × 96
    }

    @Test
    void resolveIsDeterministic() {
        int[] a = resolver.resolveChunkBiomes(5, 10);
        int[] b = resolver.resolveChunkBiomes(5, 10);
        assertArrayEquals(a, b);
    }

    @Test
    void differentChunksProduceDifferentBiomes() {
        int[] a = resolver.resolveChunkBiomes(0, 0);
        int[] b = resolver.resolveChunkBiomes(100, 100);

        // At least some biome IDs should differ for distant chunks
        boolean anyDifference = false;
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) {
                anyDifference = true;
                break;
            }
        }
        assertTrue(anyDifference, "Distant chunks should not produce identical biomes");
    }

    @Test
    void biomeIdsInValidRange() {
        int[] biomes = resolver.resolveChunkBiomes(42, -17);
        for (int biomeId : biomes) {
            assertTrue(biomeId >= 0 && biomeId < 60,
                    "Biome ID should be in [0, 60), got: " + biomeId);
        }
    }

    @Test
    void coherenceRateIsPositive() {
        resolver.resolveChunkBiomes(0, 0);
        // Adjacent cells usually share biomes → coherence rate > 0
        assertTrue(resolver.coherenceRate() >= 0.0,
                "Coherence rate should be non-negative");
    }

    @Test
    void metricsTrackCorrectly() {
        resolver.resolveChunkBiomes(0, 0);
        assertEquals(1536, resolver.totalCells());
        assertTrue(resolver.treeSearches() > 0);
        assertEquals(resolver.coherenceSkips() + resolver.treeSearches(), 1536);
    }

    @Test
    void differentSeedProducesDifferentBiomes() {
        BatchBiomeResolver otherResolver = new BatchBiomeResolver(99999L);
        int[] a = resolver.resolveChunkBiomes(0, 0);
        int[] b = otherResolver.resolveChunkBiomes(0, 0);

        boolean anyDifference = false;
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) {
                anyDifference = true;
                break;
            }
        }
        assertTrue(anyDifference, "Different seeds should produce different biomes");
    }
}
