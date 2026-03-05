package com.atlas.scheduler;

import net.minecraft.world.level.ChunkPos;

public final class PriorityClassifier {

    private static final int CRITICAL_RADIUS = 3;
    private static final int HIGH_RADIUS = 8;

    private PriorityClassifier() {
    }

    public static ChunkPriority classify(ChunkPos chunkPos, ChunkPos playerChunkPos,
                                         int simulationDistance, int viewDistance) {
        int dx = Math.abs(chunkPos.x - playerChunkPos.x);
        int dz = Math.abs(chunkPos.z - playerChunkPos.z);
        int chebyshev = Math.max(dx, dz);

        if (chebyshev <= CRITICAL_RADIUS) {
            return ChunkPriority.CRITICAL;
        }
        if (chebyshev <= HIGH_RADIUS) {
            return ChunkPriority.HIGH;
        }
        if (chebyshev <= simulationDistance) {
            return ChunkPriority.NORMAL;
        }
        if (chebyshev <= viewDistance) {
            return ChunkPriority.BACKGROUND;
        }
        return ChunkPriority.IDLE;
    }

    public static ChunkPriority classifyForPredicted(int distanceFromPredicted) {
        if (distanceFromPredicted <= CRITICAL_RADIUS) {
            return ChunkPriority.HIGH;
        }
        return ChunkPriority.NORMAL;
    }
}
