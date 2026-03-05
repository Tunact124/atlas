package com.atlas.generation.structure;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.Arrays;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Sectored Structure Lock replaces global structure placement locks.
 *
 * Divides the world into an implicit grid of 16x16 chunk sectors.
 * Each sector has its own lock. A structure placement only locks the specific
 * sector(s) it touches (usually just 1).
 *
 * This reduces contention by 256x compared to a dimension-wide lock, enabling
 * massively parallel structure generation in distant regions.
 *
 * Deadlock prevention: When a structure spans multiple sectors, the necessary
 * locks are acquired in strictly ordered numerical index order.
 */
public final class SectoredStructureLock {

    private static final int SECTOR_SHIFT = 4; // 16 chunks per sector
    private static final int SECTOR_MASK = 15;
    private static final int SECTOR_COUNT = 256; // 16x16 grid of locks

    private final ReentrantLock[] sectorLocks = new ReentrantLock[SECTOR_COUNT];

    public SectoredStructureLock() {
        for (int i = 0; i < SECTOR_COUNT; i++) {
            // Note: Virtual thread ready, ReentrantLock does not pin carriers
            sectorLocks[i] = new ReentrantLock();
        }
    }

    /**
     * Computes the sector index for a given chunk coordinate.
     * The index wraps around a 16x16 grid (0 to 255).
     */
    private int sectorIndex(int chunkX, int chunkZ) {
        int sx = (chunkX >> SECTOR_SHIFT) & SECTOR_MASK;
        int sz = (chunkZ >> SECTOR_SHIFT) & SECTOR_MASK;
        return sx + (sz << 4);
    }

    /**
     * Lock only the sectors intersected by the structure's bounding box.
     *
     * Returns an AutoCloseable handle that releases the locks when closed.
     */
    public SectorLockHandle lockForStructure(BoundingBox box) {
        // Convert block coordinates to chunk coordinates
        int minChunkX = box.minX() >> 4;
        int maxChunkX = box.maxX() >> 4;
        int minChunkZ = box.minZ() >> 4;
        int maxChunkZ = box.maxZ() >> 4;

        // Count worst case max sectors
        int maxSectors = (maxChunkX - minChunkX + 1) * (maxChunkZ - minChunkZ + 1);

        // Typical structure only spans 1 or 2 sectors. Max span is almost always < 9.
        int[] sectors = new int[Math.min(maxSectors, SECTOR_COUNT)];
        int count = 0;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                int sector = sectorIndex(cx, cz);
                // Simple deduplication since structures rarely span >4 sectors
                if (!contains(sectors, count, sector)) {
                    sectors[count++] = sector;
                }
            }
        }

        // Trim to exact size
        if (count < sectors.length) {
            sectors = Arrays.copyOf(sectors, count);
        }

        // CRITICAL DEADLOCK PREVENTION: Sort sectors by index.
        // If thread A needs [1, 5] and thread B needs [5, 1], sorting ensures
        // they both lock 1 then 5, avoiding a deadly embrace.
        if (sectors.length > 1) {
            Arrays.sort(sectors);
        }

        // Acquire locks in order
        for (int sector : sectors) {
            sectorLocks[sector].lock();
        }

        return new SectorLockHandle(sectors);
    }

    private static boolean contains(int[] array, int length, int value) {
        for (int i = 0; i < length; i++) {
            if (array[i] == value) return true;
        }
        return false;
    }

    /**
     * A handle representing the acquired sector locks.
     * Closing this handle releases all acquired locks in reverse order.
     */
    public final class SectorLockHandle implements AutoCloseable {
        private final int[] sectors;

        SectorLockHandle(int[] sectors) {
            this.sectors = sectors;
        }

        @Override
        public void close() {
            // Release in reverse acquisition order just as best practice
            for (int i = sectors.length - 1; i >= 0; i--) {
                sectorLocks[sectors[i]].unlock();
            }
        }
    }
}
