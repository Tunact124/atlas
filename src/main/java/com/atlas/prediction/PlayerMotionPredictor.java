package com.atlas.prediction;

import net.minecraft.world.phys.Vec3;

/**
 * Tracks and predicts player motion using an Alpha-Beta-Gamma filter (simplified Kalman).
 * Determines movement vectors for predictive chunk generation and handles direction hysteresis.
 */
public final class PlayerMotionPredictor {
    
    // Threshold where an angle change invalidates previous predictions (approx 45 degrees)
    private static final double CANCEL_THRESHOLD_DOT = Math.cos(Math.toRadians(45.0));
    private static final int HYSTERESIS_WINDOW_TICKS = 10;
    
    private double x, z;
    private double vx, vz;
    private double ax, az;
    
    private double lastPredictedVx, lastPredictedVz;
    private int hysteresisCounter = 0;

    public PlayerMotionPredictor(final Vec3 initialPos) {
        this.x = initialPos.x;
        this.z = initialPos.z;
    }

    /**
     * Updates the kinematic state. Call this every server tick with the player's new position.
     */
    public void update(final Vec3 measuredPos, final int elapsedTicks) {
        if (elapsedTicks <= 0) return;
        
        final double dt = elapsedTicks;
        final double dx = measuredPos.x - this.x;
        final double dz = measuredPos.z - this.z;
        
        // Reject teleportation or extreme rubberbanding / dimension transfers
        if ((dx * dx + dz * dz) > 10000.0) {
            reset(measuredPos);
            return;
        }

        // Alpha-Beta-Gamma constants tuned for Minecraft movement data
        final double alpha = 0.6;
        final double beta = 0.4;
        final double gamma = 0.1;

        this.x += dx * alpha;
        this.z += dz * alpha;
        
        final double newVx = this.vx + (dx * beta) / dt;
        final double newVz = this.vz + (dz * beta) / dt;
        
        this.ax += ((newVx - this.vx) * gamma) / dt;
        this.az += ((newVz - this.vz) * gamma) / dt;
        
        this.vx = newVx;
        this.vz = newVz;
        
        updateHysteresis();
    }
    
    private void updateHysteresis() {
         final double speedSq = vx * vx + vz * vz;
         final double lastSpeedSq = lastPredictedVx * lastPredictedVx + lastPredictedVz * lastPredictedVz;
         
         // Only evaluate angle shifts if the player is actually moving
         if (speedSq > 0.01 && lastSpeedSq > 0.01) {
             final double dot = (vx * lastPredictedVx + vz * lastPredictedVz) / Math.sqrt(speedSq * lastSpeedSq);
             if (dot < CANCEL_THRESHOLD_DOT) {
                 this.hysteresisCounter++;
             } else {
                 this.hysteresisCounter = Math.max(0, this.hysteresisCounter - 1);
             }
         }
    }

    public boolean shouldCancelObsoletePredictions() {
        return this.hysteresisCounter >= HYSTERESIS_WINDOW_TICKS;
    }

    public void markPredictionBatchIssued() {
        this.lastPredictedVx = this.vx;
        this.lastPredictedVz = this.vz;
        this.hysteresisCounter = 0;
    }

    public void reset(final Vec3 newPos) {
        this.x = newPos.x;
        this.z = newPos.z;
        this.vx = this.vz = this.ax = this.az = 0;
        this.hysteresisCounter = 0;
    }

    public MotionState project(final int ticksAhead) {
        final double dt = ticksAhead;
        final double px = x + vx * dt + 0.5 * ax * dt * dt;
        final double pz = z + vz * dt + 0.5 * az * dt * dt;
        return new MotionState(px, pz, vx + ax * dt, vz + az * dt);
    }
    
    public record MotionState(double px, double pz, double vx, double vz) {}
}
