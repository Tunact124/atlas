package com.atlas.tick;

import com.atlas.config.AtlasConfig;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Classifies chunks into tick tiers based on Chebyshev distance to nearest player.
 *
 * Distance ranges (configurable via AtlasConfig):
 *   FULL:    0 to simulationDistance (default: server sim distance)
 *   REDUCED: simulationDistance+1 to reducedTickRadius
 *   MINIMAL: reducedTickRadius+1 to noTickRadius
 *   NONE:    beyond noTickRadius, up to viewDistance
 */
public final class TickTierClassifier {

    /** Default reduced tick radius — between simulation distance and view distance. */
    private static final int DEFAULT_REDUCED_RADIUS = 10;
    private static final int DEFAULT_NO_TICK_RADIUS = 16;

    private volatile int fullTickRadius;
    private volatile int reducedTickRadius;
    private volatile int noTickRadius;

    public TickTierClassifier(int simulationDistance) {
        this.fullTickRadius = simulationDistance;
        this.reducedTickRadius = Math.max(simulationDistance + 2, DEFAULT_REDUCED_RADIUS);
        this.noTickRadius = Math.max(reducedTickRadius + 4, DEFAULT_NO_TICK_RADIUS);
    }

    /**
     * Classify a chunk based on its distance to the nearest player.
     *
     * @param chunkPos the chunk to classify
     * @param players  all online players (for distance calculation)
     * @return the appropriate TickTier
     */
    public TickTier classify(ChunkPos chunkPos, List<ServerPlayer> players) {
        if (players.isEmpty()) return TickTier.NONE;

        int minDistance = Integer.MAX_VALUE;
        for (ServerPlayer player : players) {
            int playerCX = player.blockPosition().getX() >> 4;
            int playerCZ = player.blockPosition().getZ() >> 4;
            int dist = Math.max(
                    Math.abs(chunkPos.x - playerCX),
                    Math.abs(chunkPos.z - playerCZ)
            );
            if (dist < minDistance) {
                minDistance = dist;
            }
        }

        return classifyByDistance(minDistance);
    }

    /** Classify directly from a precomputed Chebyshev distance. */
    public TickTier classifyByDistance(int chebyshevDistance) {
        if (chebyshevDistance <= fullTickRadius) return TickTier.FULL;
        if (chebyshevDistance <= reducedTickRadius) return TickTier.REDUCED;
        if (chebyshevDistance <= noTickRadius) return TickTier.MINIMAL;
        return TickTier.NONE;
    }

    public void setFullTickRadius(int radius) {
        this.fullTickRadius = radius;
    }

    public void setReducedTickRadius(int radius) {
        this.reducedTickRadius = radius;
    }

    public void setNoTickRadius(int radius) {
        this.noTickRadius = radius;
    }

    public int getFullTickRadius() {
        return fullTickRadius;
    }

    public int getReducedTickRadius() {
        return reducedTickRadius;
    }

    public int getNoTickRadius() {
        return noTickRadius;
    }
}
