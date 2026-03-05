package com.atlas.prediction;

import net.minecraft.world.level.ChunkPos;
import java.util.ArrayList;
import java.util.List;

/**
 * Computes an asymmetric viewing ellipse projecting along the velocity vector.
 */
public final class PredictionBubble {

    private PredictionBubble() {
        throw new AssertionError("Utility class");
    }

    public static List<ChunkPos> calculateEllipseChunks(
            final PlayerMotionPredictor.MotionState state, 
            final int viewDistance) {
            
        final List<ChunkPos> predictedChunks = new ArrayList<>();
        final double speed = Math.sqrt(state.vx() * state.vx() + state.vz() * state.vz());
        
        if (speed < 0.1) {
            return predictedChunks; // Fallback to vanilla radius loading if stationary
        }

        // Project an ellipse based on the velocity vector.
        // Major axis length = 1.5x view distance natively forward
        final double semiMajorX = (viewDistance * 1.5) * 16.0;
        final double semiMinorZ = (viewDistance * 0.5) * 16.0;
        
        final double dirX = state.vx() / speed;
        final double dirZ = state.vz() / speed;
        
        // Offset the center so the player sits at the rear focus of the ellipse
        final double centerX = state.px() + dirX * (semiMajorX * 0.5);
        final double centerZ = state.pz() + dirZ * (semiMajorX * 0.5);

        // Grid scan bound to the AABB of the ellipse
        final int minCx = (int) Math.floor((centerX - semiMajorX) / 16.0);
        final int maxCx = (int) Math.ceil((centerX + semiMajorX) / 16.0);
        final int minCz = (int) Math.floor((centerZ - semiMajorX) / 16.0);
        final int maxCz = (int) Math.ceil((centerZ + semiMajorX) / 16.0);

        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                final double worldX = cx * 16.0 + 8.0;
                final double worldZ = cz * 16.0 + 8.0;
                
                final double tx = worldX - centerX;
                final double tz = worldZ - centerZ;
                
                // Inverse rotation relative to direction
                final double rx = tx * dirX + tz * dirZ;
                final double rz = -tx * dirZ + tz * dirX;
                
                // Ellipse inclusion equation
                final double normalizedDistSq = (rx * rx) / (semiMajorX * semiMajorX) + 
                                                (rz * rz) / (semiMinorZ * semiMinorZ);
                
                if (normalizedDistSq <= 1.0) {
                    predictedChunks.add(new ChunkPos(cx, cz));
                }
            }
        }
        
        return predictedChunks;
    }
}
