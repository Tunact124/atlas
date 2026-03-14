package com.atlas.generation.structure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;

public final class SpatialStructureIndex {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/StructureIndex");

    private static final int MAX_STRUCTURE_TYPES = 128;

    private final ConcurrentSkipListMap<Long, StructurePlacement>[] grids;
    private final AtomicLong lockFreeRejections = new AtomicLong(0);
    private final AtomicLong casInsertions = new AtomicLong(0);
    private final AtomicLong casCollisions = new AtomicLong(0);

    @SuppressWarnings("unchecked")
    public SpatialStructureIndex() {
        this.grids = new ConcurrentSkipListMap[MAX_STRUCTURE_TYPES];
        for (int i = 0; i < MAX_STRUCTURE_TYPES; i++) {
            this.grids[i] = new ConcurrentSkipListMap<>();
        }
    }

    public boolean canPlace(int structureTypeOrdinal, int chunkX, int chunkZ, int spacing) {
        if (structureTypeOrdinal < 0 || structureTypeOrdinal >= MAX_STRUCTURE_TYPES) {
            return false;
        }

        long zoneKey = computeZoneKey(chunkX, chunkZ, spacing);

        if (grids[structureTypeOrdinal].containsKey(zoneKey)) {
            lockFreeRejections.incrementAndGet();
            return false;
        }

        return !hasNearbyPlacement(structureTypeOrdinal, zoneKey, spacing);
    }

    public boolean tryPlace(int structureTypeOrdinal, int chunkX, int chunkZ,
                            int spacing, StructurePlacement placement) {
        if (structureTypeOrdinal < 0 || structureTypeOrdinal >= MAX_STRUCTURE_TYPES) {
            throw new IllegalArgumentException(
                    "Structure type ordinal out of range: " + structureTypeOrdinal);
        }

        long zoneKey = computeZoneKey(chunkX, chunkZ, spacing);
        StructurePlacement existing = grids[structureTypeOrdinal].putIfAbsent(zoneKey, placement);

        if (existing == null) {
            casInsertions.incrementAndGet();
            return true;
        }

        casCollisions.incrementAndGet();
        LOGGER.debug("CAS collision for structure type {} at zone {}",
                structureTypeOrdinal, Long.toHexString(zoneKey));
        return false;
    }

    public boolean remove(int structureTypeOrdinal, int chunkX, int chunkZ, int spacing) {
        if (structureTypeOrdinal < 0 || structureTypeOrdinal >= MAX_STRUCTURE_TYPES) return false;
        long zoneKey = computeZoneKey(chunkX, chunkZ, spacing);
        return grids[structureTypeOrdinal].remove(zoneKey) != null;
    }

    public void clearType(int structureTypeOrdinal) {
        if (structureTypeOrdinal >= 0 && structureTypeOrdinal < MAX_STRUCTURE_TYPES) {
            grids[structureTypeOrdinal].clear();
        }
    }

    public void clearAll() {
        for (int i = 0; i < MAX_STRUCTURE_TYPES; i++) {
            grids[i].clear();
        }
    }

    static long computeZoneKey(int chunkX, int chunkZ, int spacing) {
        int zoneX = Math.floorDiv(chunkX, spacing);
        int zoneZ = Math.floorDiv(chunkZ, spacing);
        return ((long) zoneX << 32) | (zoneZ & 0xFFFFFFFFL);
    }

    private boolean hasNearbyPlacement(int typeOrdinal, long centerZoneKey, int spacing) {
        int centerZoneX = (int) (centerZoneKey >> 32);
        int centerZoneZ = (int) centerZoneKey;

        ConcurrentSkipListMap<Long, StructurePlacement> grid = grids[typeOrdinal];

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                long neighborKey = ((long) (centerZoneX + dx) << 32) |
                        ((centerZoneZ + dz) & 0xFFFFFFFFL);
                if (grid.containsKey(neighborKey)) {
                    return true;
                }
            }
        }
        return false;
    }

    public long lockFreeRejections() { return lockFreeRejections.get(); }
    public long casInsertions() { return casInsertions.get(); }
    public long casCollisions() { return casCollisions.get(); }

    public int placementCount(int structureTypeOrdinal) {
        if (structureTypeOrdinal < 0 || structureTypeOrdinal >= MAX_STRUCTURE_TYPES) return 0;
        return grids[structureTypeOrdinal].size();
    }

    public int totalPlacements() {
        int total = 0;
        for (int i = 0; i < MAX_STRUCTURE_TYPES; i++) {
            total += grids[i].size();
        }
        return total;
    }

    public record StructurePlacement(
            int chunkX,
            int chunkZ,
            long placementTimeNanos,
            int structureTypeOrdinal
    ) {
        public static StructurePlacement of(int chunkX, int chunkZ, int typeOrdinal) {
            return new StructurePlacement(chunkX, chunkZ, System.nanoTime(), typeOrdinal);
        }
    }
}
