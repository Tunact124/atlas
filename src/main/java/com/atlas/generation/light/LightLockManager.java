package com.atlas.generation.light;

import com.atlas.config.AtlasConfig;
import net.minecraft.world.level.ChunkPos;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public final class LightLockManager {

    private static final ConcurrentHashMap<Long, ReentrantReadWriteLock> CHUNK_LOCKS = new ConcurrentHashMap<>();

    private LightLockManager() {
    }

    private static ReentrantReadWriteLock getLock(long chunkPos) {
        return CHUNK_LOCKS.computeIfAbsent(chunkPos, k -> new ReentrantReadWriteLock());
    }

    public static boolean acquire3x3ReadLocks(ChunkPos center) {
        long timeoutMs = AtlasConfig.get().lightLockTimeoutMs;
         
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
