package com.atlas.generation.structure;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.Arrays;
import java.util.concurrent.locks.ReentrantLock;

public final class SectoredStructureLock {

    private static final int SECTOR_SHIFT = 4;  
    private static final int SECTOR_MASK = 15;
    private static final int SECTOR_COUNT = 256;  

    private final ReentrantLock[] sectorLocks = new ReentrantLock[SECTOR_COUNT];

    public SectoredStructureLock() {
        for (int i = 0; i < SECTOR_COUNT; i++) {
             
            sectorLocks[i] = new ReentrantLock();
        }
    }

    private int sectorIndex(int chunkX, int chunkZ) {
        int sx = (chunkX >> SECTOR_SHIFT) & SECTOR_MASK;
        int sz = (chunkZ >> SECTOR_SHIFT) & SECTOR_MASK;
        return sx + (sz << 4);
    }

    public SectorLockHandle lockForStructure(BoundingBox box) {
         
        int minChunkX = box.minX() >> 4;
        int maxChunkX = box.maxX() >> 4;
        int minChunkZ = box.minZ() >> 4;
        int maxChunkZ = box.maxZ() >> 4;

        int maxSectors = (maxChunkX - minChunkX + 1) * (maxChunkZ - minChunkZ + 1);

        int[] sectors = new int[Math.min(maxSectors, SECTOR_COUNT)];
        int count = 0;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                int sector = sectorIndex(cx, cz);
                 
                if (!contains(sectors, count, sector)) {
                    sectors[count++] = sector;
                }
            }
        }

        if (count < sectors.length) {
            sectors = Arrays.copyOf(sectors, count);
        }

        if (sectors.length > 1) {
            Arrays.sort(sectors);
        }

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

    public final class SectorLockHandle implements AutoCloseable {
        private final int[] sectors;

        SectorLockHandle(int[] sectors) {
            this.sectors = sectors;
        }

        @Override
        public void close() {
             
            for (int i = sectors.length - 1; i >= 0; i--) {
                sectorLocks[sectors[i]].unlock();
            }
        }
    }
}
