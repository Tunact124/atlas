package com.atlas.generation.structure;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.StampedLock;

/**
 * Computes structure placement mathematically to decouple phase dependencies.
 * Zero chunk-data dependencies, fully deterministic, safe for massive parallelization.
 */
public final class DeterministicStructurePlacement {

    private final long worldSeed;
    private final AtlasStructureRegistry placements;

    // Fixed-size, striped lock-free-ish ring cache mapping (ChunkPos long -> StructureStartInfo)
    // Avoids unbound growth of ConcurrentHashMap over the lifetime of a server.
    private static final int CACHE_MASK = 0x3FFF; // 16384 elements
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

    /**
     * Pure function wrapper: Retreives or calculates structure starts for a given ChunkPos.
     */
    public @Nullable StructureStartInfo getStructureStart(int chunkX, int chunkZ) {
        long key = ChunkPos.asLong(chunkX, chunkZ);
        int index = (int) (hash(key) & CACHE_MASK);
        StampedLock lock = cacheLocks[(index >>> 10) & 15]; // Route to 1 of 16 striped locks

        // Optimistic read
        long stamp = lock.tryOptimisticRead();
        long cachedKey = cacheKeys[index];
        StructureStartInfo cachedValue = cacheValues[index];

        if (lock.validate(stamp) && cachedKey == key && cachedValue != null) {
            // Null object pattern via dummy singleton if the chunk definitively has NO structure
            return cachedValue == EmptyStructureStartInfo.INSTANCE ? null : cachedValue;
        }

        // Cache miss or invalidated read, fall back to calculation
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
        // Evaluate noise RNG statically without requiring the actual chunk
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
        // Max radius for vanilla structures (e.g., strongholds/villages bounding boxes)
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

    // Fast avalanche hash for long to distribute lower bits evenly into the CACHE_MASK
    private static long hash(long key) {
        key ^= (key >>> 33);
        key *= 0xff51afd7ed558ccdL;
        key ^= (key >>> 33);
        key *= 0xc4ceb9fe1a85ec53L;
        key ^= (key >>> 33);
        return key;
    }

    // Dummy sentinel to represent "we already calculated this and it's empty" in the shared cache
    private static final class EmptyStructureStartInfo {
        static final StructureStartInfo INSTANCE = new StructureStartInfo(null, 0, 0, 0L);
    }
}
