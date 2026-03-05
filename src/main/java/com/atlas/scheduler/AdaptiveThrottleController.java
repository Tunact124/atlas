package com.atlas.scheduler;

import com.atlas.config.AtlasConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Adaptive PID controller that governs background chunk generation throughput.
 * Uses Relay feedback auto-tuning (Åström–Hägglund method) to find optimal gains automatically.
 */
public final class AdaptiveThrottleController {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/AdaptiveThrottle");
    private static final int MAX_BACKGROUND_TASKS = 64;

    private volatile double kp;
    private volatile double ki;
    private volatile double kd;
    
    private double prevError = 0;
    private double prevPrevError = 0;
    private final double targetMspt;

    // Auto-tuning state
    private boolean tuning = true;
    private double tuningAmplitude = 0;
    private int tuningPeriod = 0;

    private volatile int allowedBackgroundTasks = MAX_BACKGROUND_TASKS;

    public AdaptiveThrottleController(AtlasConfig config) {
        this.targetMspt = 45.0; // 45ms target leaves 5ms headroom before 50ms tick limit
        this.kp = config.pidKp; 
        this.ki = config.pidKi; 
        this.kd = config.pidKd;
    }

    public AdaptiveThrottleController(double targetMspt) {
        this.targetMspt = targetMspt;
        this.kp = 0.5;
        this.ki = 0.01;
        this.kd = 0.1;
    }

    public int update(double currentMspt) {
        // Positive error = we have headroom
        // Negative error = we are overloaded
        double error = targetMspt - currentMspt;

        double baseOutput;
        if (tuning) {
            baseOutput = autoTune(error);
        } else {
            // Velocity-form PID — prevents integral windup completely
            baseOutput = kp * (error - prevError)
                       + ki * error
                       + kd * (error - 2 * prevError + prevPrevError);
            
            // Anti-windup clamp between -1.0 (throttle hard) and +1.0 (accelerate hard)
            baseOutput = Math.max(-1.0, Math.min(1.0, baseOutput));
        }

        prevPrevError = prevError;
        prevError = error;

        // Apply controller delta to the allowed task budget
        // Adding (baseOutput * scalingFactor) to the current budget
        int adjustment = (int) Math.round(baseOutput * 8.0); // Allow max swing of 8 chunks per tick
        
        allowedBackgroundTasks = Math.clamp(allowedBackgroundTasks + adjustment, 0, MAX_BACKGROUND_TASKS);

        return allowedBackgroundTasks;
    }

    private double autoTune(double error) {
        // Relay feedback auto-tuning (Åström–Hägglund method)
        double relayOutput = error > 0 ? 1.0 : -1.0;

        // Detect oscillation (sign change = half period)
        if (prevError * error < 0) { 
            tuningPeriod++;
            tuningAmplitude = Math.max(tuningAmplitude, Math.abs(error));

            if (tuningPeriod >= 6) { // 3 full oscillations
                // Calculate ultimate gain and ultimate period
                double ku = 4.0 * 1.0 / (Math.PI * Math.max(0.1, tuningAmplitude));
                double tu = tuningPeriod / 3.0; // proxy for ticks per oscillation

                // Ziegler-Nichols PID tuning parameters
                kp = 0.6 * ku;
                ki = 2 * kp / tu;
                kd = kp * tu / 8;

                tuning = false;
                LOGGER.info("Dynamic PID Tuning Complete: Kp={}, Ki={}, Kd={}", String.format("%.3f", kp), String.format("%.3f", ki), String.format("%.3f", kd));
            }
        } else {
             // Track amplitude peak during the half wave
             tuningAmplitude = Math.max(tuningAmplitude, Math.abs(error));
        }

        return relayOutput;
    }

    public int getAllowedBackgroundTasks() {
        return allowedBackgroundTasks;
    }

    public boolean isTuning() {
        return tuning;
    }
}
