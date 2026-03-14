package com.atlas.scheduler;

import com.atlas.config.AtlasConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AdaptiveThrottleController {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/AdaptiveThrottle");
    private static final int MAX_BACKGROUND_TASKS = 64;

    private volatile double kp;
    private volatile double ki;
    private volatile double kd;
    
    private double prevError = 0;
    private double prevPrevError = 0;
    private final double targetMspt;

    private boolean tuning = true;
    private double tuningAmplitude = 0;
    private int tuningPeriod = 0;

    private volatile int allowedBackgroundTasks = MAX_BACKGROUND_TASKS;

    public AdaptiveThrottleController(AtlasConfig config) {
        this.targetMspt = 45.0;  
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
         
        double error = targetMspt - currentMspt;

        double baseOutput;
        if (tuning) {
            baseOutput = autoTune(error);
        } else {
             
            baseOutput = kp * (error - prevError)
                       + ki * error
                       + kd * (error - 2 * prevError + prevPrevError);
            
            baseOutput = Math.max(-1.0, Math.min(1.0, baseOutput));
        }

        prevPrevError = prevError;
        prevError = error;

        int adjustment = (int) Math.round(baseOutput * 8.0);  
        
        allowedBackgroundTasks = Math.clamp(allowedBackgroundTasks + adjustment, 0, MAX_BACKGROUND_TASKS);

        return allowedBackgroundTasks;
    }

    private double autoTune(double error) {
         
        double relayOutput = error > 0 ? 1.0 : -1.0;

        if (prevError * error < 0) { 
            tuningPeriod++;
            tuningAmplitude = Math.max(tuningAmplitude, Math.abs(error));

            if (tuningPeriod >= 6) {  
                 
                double ku = 4.0 * 1.0 / (Math.PI * Math.max(0.1, tuningAmplitude));
                double tu = tuningPeriod / 3.0;  

                kp = 0.6 * ku;
                ki = 2 * kp / tu;
                kd = kp * tu / 8;

                tuning = false;
                LOGGER.info("Dynamic PID Tuning Complete: Kp={}, Ki={}, Kd={}", String.format("%.3f", kp), String.format("%.3f", ki), String.format("%.3f", kd));
            }
        } else {
              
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
