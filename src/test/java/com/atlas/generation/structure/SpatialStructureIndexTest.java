package com.atlas.generation.structure;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SpatialStructureIndexTest {

    private SpatialStructureIndex index;

    @BeforeEach
    void setUp() {
        index = new SpatialStructureIndex();
    }

    @Test
    void emptyIndexAllowsPlacement() {
        assertTrue(index.canPlace(0, 0, 0, 32));
    }

    @Test
    void canPlaceReturnsFalseAfterPlacement() {
        int typeOrd = 1;
        int spacing = 32;
        var placement = SpatialStructureIndex.StructurePlacement.of(10, 10, typeOrd);
        assertTrue(index.tryPlace(typeOrd, 10, 10, spacing, placement));

        // Same zone → should be rejected (lock-free)
        assertFalse(index.canPlace(typeOrd, 10, 10, spacing));
    }

    @Test
    void differentTypesDoNotContend() {
        int spacing = 32;
        var p1 = SpatialStructureIndex.StructurePlacement.of(0, 0, 0);
        var p2 = SpatialStructureIndex.StructurePlacement.of(0, 0, 1);

        assertTrue(index.tryPlace(0, 0, 0, spacing, p1));
        // Different type → should be independent
        assertTrue(index.canPlace(1, 0, 0, spacing));
        assertTrue(index.tryPlace(1, 0, 0, spacing, p2));
    }

    @Test
    void adjacentZonesBlockPlacement() {
        int typeOrd = 2;
        int spacing = 8;
        var placement = SpatialStructureIndex.StructurePlacement.of(0, 0, typeOrd);
        assertTrue(index.tryPlace(typeOrd, 0, 0, spacing, placement));

        // Adjacent zone should be blocked by separation check
        assertFalse(index.canPlace(typeOrd, spacing, 0, spacing));
    }

    @Test
    void distantZonesAllowPlacement() {
        int typeOrd = 3;
        int spacing = 8;
        var placement = SpatialStructureIndex.StructurePlacement.of(0, 0, typeOrd);
        assertTrue(index.tryPlace(typeOrd, 0, 0, spacing, placement));

        // Far enough away → should be allowed
        assertTrue(index.canPlace(typeOrd, spacing * 3, spacing * 3, spacing));
    }

    @Test
    void doubleInsertReturnsFalse() {
        int typeOrd = 0;
        int spacing = 32;
        var p1 = SpatialStructureIndex.StructurePlacement.of(5, 5, typeOrd);
        var p2 = SpatialStructureIndex.StructurePlacement.of(5, 5, typeOrd);

        assertTrue(index.tryPlace(typeOrd, 5, 5, spacing, p1));
        assertFalse(index.tryPlace(typeOrd, 5, 5, spacing, p2)); // CAS collision
    }

    @Test
    void removeAllowsReplacement() {
        int typeOrd = 0;
        int spacing = 32;
        var p1 = SpatialStructureIndex.StructurePlacement.of(5, 5, typeOrd);

        assertTrue(index.tryPlace(typeOrd, 5, 5, spacing, p1));
        assertTrue(index.remove(typeOrd, 5, 5, spacing));
        assertTrue(index.canPlace(typeOrd, 5, 5, spacing));
    }

    @Test
    void clearAllResetsIndex() {
        int spacing = 16;
        for (int i = 0; i < 10; i++) {
            index.tryPlace(0, i * spacing, 0, spacing,
                    SpatialStructureIndex.StructurePlacement.of(i * spacing, 0, 0));
        }
        assertTrue(index.totalPlacements() > 0);
        index.clearAll();
        assertEquals(0, index.totalPlacements());
    }

    @Test
    void zoneKeyDeterministic() {
        long a = SpatialStructureIndex.computeZoneKey(10, 20, 32);
        long b = SpatialStructureIndex.computeZoneKey(10, 20, 32);
        assertEquals(a, b);
    }

    @Test
    void zoneKeyDifferentForDifferentSpacings() {
        long a = SpatialStructureIndex.computeZoneKey(33, 33, 32);
        long b = SpatialStructureIndex.computeZoneKey(33, 33, 16);
        assertNotEquals(a, b);
    }

    @Test
    void metricsTrackCorrectly() {
        int spacing = 32;
        var placement = SpatialStructureIndex.StructurePlacement.of(0, 0, 0);
        index.tryPlace(0, 0, 0, spacing, placement);
        index.canPlace(0, 0, 0, spacing); // should be lock-free rejection
        index.tryPlace(0, 0, 0, spacing, placement); // CAS collision

        assertEquals(1, index.casInsertions());
        assertTrue(index.lockFreeRejections() > 0);
        assertEquals(1, index.casCollisions());
    }
}
