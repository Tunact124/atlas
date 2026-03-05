package com.atlas.scheduler;

import com.atlas.config.AtlasConfig;
import com.atlas.control.PlayerMovementPredictor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Predictive chunk prefetcher per spec §3.4.
 *
 * Uses constant-velocity extrapolation with exponential confidence decay
 * to predict which chunks a player will need. Submits prefetch tasks at
 * BACKGROUND priority (or higher for special events like portals/teleports).
 *
 * Runs once per second per player.
 */
public final class PredictivePrefetcher {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Prefetch");

    private static final int TICKS_PER_SECOND = 20;
    private static final double CONFIDENCE_DECAY_RATE = 0.3;
    private static final double MINIMUM_CONFIDENCE = 0.2;
    private static final int DEFAULT_HORIZON_SECONDS = 5;
    private static final int ELYTRA_HORIZON_SECONDS = 10;

    private final ChunkGenerationScheduler scheduler;

    public PredictivePrefetcher(ChunkGenerationScheduler scheduler) {
        this.scheduler = scheduler;
    }

    /**
     * Predict and prefetch chunks for a player. Call once per second.
     *
     * @param player       the server player
     * @param predictor    the Kalman filter movement predictor for this player
     * @param isFlying     whether the player is elytra-flying
     */
    public void prefetchForPlayer(ServerPlayer player, PlayerMovementPredictor predictor,
                                  boolean isFlying) {
        if (!AtlasConfig.get().enableBackgroundGeneration) return;

        double posX = player.getX();
        double posZ = player.getZ();
        double velX = predictor.getVelocityX();
        double velZ = predictor.getVelocityZ();

        int horizon = isFlying ? ELYTRA_HORIZON_SECONDS : DEFAULT_HORIZON_SECONDS;

        List<PrefetchTarget> targets = new ArrayList<>();

        for (int t = 1; t <= horizon; t++) {
            double confidence = Math.exp(-CONFIDENCE_DECAY_RATE * t);
            if (confidence < MINIMUM_CONFIDENCE) break;

            double predX = posX + velX * t * TICKS_PER_SECOND;
            double predZ = posZ + velZ * t * TICKS_PER_SECOND;

            int chunkX = (int) Math.floor(predX) >> 4;
            int chunkZ = (int) Math.floor(predZ) >> 4;

            targets.add(new PrefetchTarget(new ChunkPos(chunkX, chunkZ), confidence));
        }

        int submitted = 0;
        for (PrefetchTarget target : targets) {
            scheduler.submit(target.pos(), null, ChunkPriority.BACKGROUND, () -> {
                // Prefetch work: ensure chunk is at FULL status.
                // Actual generation hooks connect via mixins.
            });
            submitted++;
        }

        if (submitted > 0) {
            LOGGER.debug("Prefetched {} chunks for player {} (flying={})",
                    submitted, player.getName().getString(), isFlying);
        }
    }

    /**
     * Prefetch for a teleport destination at CRITICAL priority.
     */
    public void prefetchTeleportDestination(double destX, double destZ, int radius) {
        int centerCX = (int) Math.floor(destX) >> 4;
        int centerCZ = (int) Math.floor(destZ) >> 4;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                ChunkPos pos = new ChunkPos(centerCX + dx, centerCZ + dz);
                scheduler.submit(pos, null, ChunkPriority.CRITICAL, () -> {});
            }
        }

        LOGGER.debug("Prefetched teleport destination ({}, {}) radius={}", centerCX, centerCZ, radius);
    }

    /**
     * Prefetch for a portal transition at NORMAL priority.
     */
    public void prefetchPortalDestination(double destX, double destZ) {
        int centerCX = (int) Math.floor(destX) >> 4;
        int centerCZ = (int) Math.floor(destZ) >> 4;
        int radius = AtlasConfig.get().predictionPreloadRadius;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ChunkPos pos = new ChunkPos(centerCX + dx, centerCZ + dz);
                scheduler.submit(pos, null, ChunkPriority.NORMAL, () -> {});
            }
        }

        LOGGER.debug("Prefetched portal destination ({}, {}) radius={}", centerCX, centerCZ, radius);
    }

    private record PrefetchTarget(ChunkPos pos, double confidence) {}
}
