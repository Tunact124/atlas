package com.atlas.generation.light;

import com.atlas.config.AtlasConfig;
import net.minecraft.world.level.ChunkPos;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Manages 3x3 multi-chunk locks for lighting operations.
 * Resolves deadlocks via timeout and strict ordering.
 */
public final class LightLockManager {

    private static final ConcurrentHashMap<Long, ReentrantReadWriteLock> CHUNK_LOCKS = new ConcurrentHashMap<>();

    private LightLockManager() {
    }

    private static ReentrantReadWriteLock getLock(long chunkPos) {
        return CHUNK_LOCKS.computeIfAbsent(chunkPos, k -> new ReentrantReadWriteLock());
    }

    /**
     * Acquires 3x3 read locks for a center chunk.
     * Throws an exception or returns false if a lock times out (preventing
     * deadlocks).
     */
    public static boolean acquire3x3ReadLocks(ChunkPos center) {
        long timeoutMs = AtlasConfig.get().lightLockTimeoutMs;
        // Strict ordering to prevent deadlocks: always sort locks before acquiring.
        // We do a simple spiral or lexicographical order.
        long[] positions = get3x3Sorted(center);

        int acquired = 0;
        try {
            for (long pos : positions) {
                if (getLock(pos).readLock().tryLock(timeoutMs, TimeUnit.MILLISECONDS)) {
                    acquired++;
                } else {
                    releaseLocks(positions, acquired, false);
                    return false;
                }
            }
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            releaseLocks(positions, acquired, false);
            return false;
        }
    }

    public static void release3x3ReadLocks(ChunkPos center) {
        long[] positions = get3x3Sorted(center);
        releaseLocks(positions, positions.length, false);
    }

    public static void acquireWriteLock(ChunkPos pos) {
        // Blocks until it gets the chunk write lock
        getLock(pos.toLong()).writeLock().lock();
    }

    public static void releaseWriteLock(ChunkPos pos) {
        getLock(pos.toLong()).writeLock().unlock();
    }

    private static long[] get3x3Sorted(ChunkPos center) {
        long[] pos = new long[9];
        int i = 0;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                pos[i++] = ChunkPos.asLong(center.x + x, center.z + z);
            }
        }
        // Naturally sorted if we sort by long value
        java.util.Arrays.sort(pos);
        return pos;
    }

    private static void releaseLocks(long[] positions, int count, boolean isWrite) {
        for (int i = 0; i < count; i++) {
            if (isWrite) {
                getLock(positions[i]).writeLock().unlock();
            } else {
                getLock(positions[i]).readLock().unlock();
            }
        }
    }
}
