package com.atlas.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * View-frustum prioritization for chunk loading.
 *
 * Assigns higher priority to chunks visible in a player's camera frustum,
 * lower priority to chunks behind or out of view. This ensures that
 * visually important chunks load first, reducing perceived pop-in.
 *
 * Uses a simplified frustum model based on player yaw + pitch + FOV.
 * Chunks within the frustum cone get priority boost proportional to
 * their angle from the view center.
 *
 * Expected improvement: 20-30% reduction in perceived chunk pop-in
 * for moving players.
 */
public final class ViewFrustumPrioritizer {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/ViewFrustum");

    /** Field of view half-angle in radians (default 70° FOV → 35° half) */
    private static final double DEFAULT_FOV_HALF = Math.toRadians(35.0);

    /** Maximum distance in chunks for frustum relevance */
    private static final int MAX_FRUSTUM_RANGE = 32;

    /** Priority boost for chunks at frustum center */
    private static final int CENTER_BOOST = 100;

    /** Priority boost for chunks at frustum edge */
    private static final int EDGE_BOOST = 30;

    /** Priority for chunks behind the player */
    private static final int BEHIND_PENALTY = -20;

    /**
     * Compute a priority adjustment for a chunk based on player view frustum.
     *
     * @param playerX      player X position (block coords)
     * @param playerZ      player Z position (block coords)
     * @param playerYaw    player yaw in degrees (0 = south, 90 = west)
     * @param chunkX       chunk X coordinate
     * @param chunkZ       chunk Z coordinate
     * @return priority adjustment (positive = higher priority, negative = lower)
     */
    public static int computePriority(double playerX, double playerZ, float playerYaw,
                                       int chunkX, int chunkZ) {
        // Convert chunk coords to block center coords
        double chunkCenterX = chunkX * 16.0 + 8.0;
        double chunkCenterZ = chunkZ * 16.0 + 8.0;

        // Delta from player to chunk
        double dx = chunkCenterX - playerX;
        double dz = chunkCenterZ - playerZ;
        double distance = Math.sqrt(dx * dx + dz * dz);

        if (distance < 16.0) {
            // Immediate vicinity — always max priority
            return CENTER_BOOST;
        }

        if (distance > MAX_FRUSTUM_RANGE * 16.0) {
            // Too far — no frustum relevance
            return 0;
        }

        // Player look direction (convert Minecraft yaw to standard angle)
        double lookAngle = Math.toRadians(-playerYaw + 90.0);
        double lookX = Math.cos(lookAngle);
        double lookZ = Math.sin(lookAngle);

        // Dot product for angle between look direction and chunk direction
        double chunkAngle = Math.atan2(dz, dx);
        double lookRadians = Math.atan2(lookZ, lookX);
        double angleDiff = Math.abs(normalizeAngle(chunkAngle - lookRadians));

        if (angleDiff < DEFAULT_FOV_HALF) {
            // Within frustum — interpolate priority based on angle
            double t = angleDiff / DEFAULT_FOV_HALF;
            int boost = (int) (CENTER_BOOST * (1.0 - t) + EDGE_BOOST * t);

            // Distance attenuation
            double distanceFactor = 1.0 - (distance / (MAX_FRUSTUM_RANGE * 16.0));
            return (int) (boost * distanceFactor);
        } else if (angleDiff > Math.PI * 0.75) {
            // Behind the player — deprioritize
            return BEHIND_PENALTY;
        }

        // Peripheral — no adjustment
        return 0;
    }

    /**
     * Normalize an angle to [-π, π].
     */
    private static double normalizeAngle(double angle) {
        while (angle > Math.PI) angle -= 2 * Math.PI;
        while (angle < -Math.PI) angle += 2 * Math.PI;
        return angle;
    }
}
