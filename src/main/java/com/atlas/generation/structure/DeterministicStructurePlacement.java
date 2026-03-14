package com.atlas.generation.structure;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.StampedLock;

public final class DeterministicStructurePlacement {

    private final long worldSeed;
    private final AtlasStructureRegistry placements;

    private static final int CACHE_MASK = 0x3FFF;  
    private final long[] cacheKeys = new long[CACHE_MASK + 1];
    private final StructureStartInfo[] cacheValues = new StructureStartInfo[CACHE_MASK + 1];
    private final StampedLock[] cacheLocks;

    public DeterministicStructurePlacement(long worldSeed, AtlasStructureRegistry placements) {
        this.worldSeed = worldSeed;
        this.placements = placements;
        this.cacheLocks = new StampedLock[16];
        for (int i = 0; i < cacheLocks.length; i++) {
            cacheLocks[i] = new StampedLock();
        }
    }

    public record StructureStartInfo(
        StructureType<?> type,
        int startChunkX, 
        int startChunkZ,
        long structureSeed
    ) {}

    public @Nullable StructureStartInfo getStructureStart(int chunkX, int chunkZ) {
        long key = ChunkPos.asLong(chunkX, chunkZ);
        int index = (int) (hash(key) & CACHE_MASK);
        StampedLock lock = cacheLocks[(index >>> 10) & 15];  

        long stamp = lock.tryOptimisticRead();
        long cachedKey = cacheKeys[index];
        StructureStartInfo cachedValue = cacheValues[index];

        if (lock.validate(stamp) && cachedKey == key && cachedValue != null) {
             
            return cachedValue == EmptyStructureStartInfo.INSTANCE ? null : cachedValue;
        }

        StructureStartInfo computed = computeStart(chunkX, chunkZ);
        
        stamp = lock.writeLock();
        try {
            cacheKeys[index] = key;
            cacheValues[index] = computed == null ? EmptyStructureStartInfo.INSTANCE : computed;
        } finally {
            lock.unlockWrite(stamp);
        }

        return computed;
    }

    private @Nullable StructureStartInfo computeStart(int chunkX, int chunkZ) {
         
        for (AtlasStructureRegistry.Entry placement : placements.getAll()) {
            if (placement.isStartChunk(worldSeed, chunkX, chunkZ)) {
                long structureSeed = placement.getStructureSeed(worldSeed, chunkX, chunkZ);
                return new StructureStartInfo(placement.type(), chunkX, chunkZ, structureSeed);
            }
        }
        return null; 
    }

    public List<StructureStartInfo> getStructureReferences(int chunkX, int chunkZ) {
        List<StructureStartInfo> refs = new ArrayList<>();
         
        int maxRadius = 8; 
        
        for (int dx = -maxRadius; dx <= maxRadius; dx++) {
            for (int dz = -maxRadius; dz <= maxRadius; dz++) {
                StructureStartInfo start = getStructureStart(chunkX + dx, chunkZ + dz);
                if (start != null && placements.canReach(start.type(), chunkX + dx, chunkZ + dz, chunkX, chunkZ)) {
                    refs.add(start);
                }
            }
        }
        return refs;
    }

    private static long hash(long key) {
        key ^= (key >>> 33);
        key *= 0xff51afd7ed558ccdL;
        key ^= (key >>> 33);
        key *= 0xc4ceb9fe1a85ec53L;
        key ^= (key >>> 33);
        return key;
    }

    private static final class EmptyStructureStartInfo {
        static final StructureStartInfo INSTANCE = new StructureStartInfo(null, 0, 0, 0L);
    }
}
