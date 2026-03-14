package com.atlas.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ViewFrustumPrioritizer {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/ViewFrustum");

    private static final double DEFAULT_FOV_HALF = Math.toRadians(35.0);

    private static final int MAX_FRUSTUM_RANGE = 32;

    private static final int CENTER_BOOST = 100;

    private static final int EDGE_BOOST = 30;

    private static final int BEHIND_PENALTY = -20;

    public static int computePriority(double playerX, double playerZ, float playerYaw,
                                       int chunkX, int chunkZ) {
         
        double chunkCenterX = chunkX * 16.0 + 8.0;
        double chunkCenterZ = chunkZ * 16.0 + 8.0;

        double dx = chunkCenterX - playerX;
        double dz = chunkCenterZ - playerZ;
        double distance = Math.sqrt(dx * dx + dz * dz);

        if (distance < 16.0) {
             
            return CENTER_BOOST;
        }

        if (distance > MAX_FRUSTUM_RANGE * 16.0) {
             
            return 0;
        }

        double lookAngle = Math.toRadians(-playerYaw + 90.0);
        double lookX = Math.cos(lookAngle);
        double lookZ = Math.sin(lookAngle);

        double chunkAngle = Math.atan2(dz, dx);
        double lookRadians = Math.atan2(lookZ, lookX);
        double angleDiff = Math.abs(normalizeAngle(chunkAngle - lookRadians));

        if (angleDiff < DEFAULT_FOV_HALF) {
             
            double t = angleDiff / DEFAULT_FOV_HALF;
            int boost = (int) (CENTER_BOOST * (1.0 - t) + EDGE_BOOST * t);

            double distanceFactor = 1.0 - (distance / (MAX_FRUSTUM_RANGE * 16.0));
            return (int) (boost * distanceFactor);
        } else if (angleDiff > Math.PI * 0.75) {
             
            return BEHIND_PENALTY;
        }

        return 0;
    }

    private static double normalizeAngle(double angle) {
        while (angle > Math.PI) angle -= 2 * Math.PI;
        while (angle < -Math.PI) angle += 2 * Math.PI;
        return angle;
    }
}
