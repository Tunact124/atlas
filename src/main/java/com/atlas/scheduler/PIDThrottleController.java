package com.atlas.scheduler;

import com.atlas.config.AtlasConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PIDThrottleController {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/PIDThrottle");

    private static final double DEFAULT_SETPOINT_MS = 45.0;
    private static final double INTEGRAL_CLAMP_MIN = -20.0;
    private static final double INTEGRAL_CLAMP_MAX = 20.0;
    private static final int MAX_BACKGROUND_TASKS = 64;

    private final double setpointMs;
    private final double kp;
    private final double ki;
    private final double kd;

    private double integral = 0.0;
    private double lastError = 0.0;
    private volatile int allowedBackgroundTasks = MAX_BACKGROUND_TASKS;

    public PIDThrottleController(AtlasConfig config) {
        this.setpointMs = DEFAULT_SETPOINT_MS;
        this.kp = config.pidKp;
        this.ki = config.pidKi;
        this.kd = config.pidKd;
    }

    public PIDThrottleController(double kp, double ki, double kd) {
        this.setpointMs = DEFAULT_SETPOINT_MS;
        this.kp = kp;
        this.ki = ki;
        this.kd = kd;
    }

    public int update(double currentMspt) {
         
        double error = setpointMs - currentMspt;

        integral = Math.clamp(integral + error, INTEGRAL_CLAMP_MIN, INTEGRAL_CLAMP_MAX);
        double derivative = error - lastError;
        lastError = error;

        double output = kp * error + ki * integral + kd * derivative;
        int budget = (int) Math.clamp(output, 0, MAX_BACKGROUND_TASKS);

        allowedBackgroundTasks = budget;
        return budget;
    }

    public int getAllowedBackgroundTasks() {
        return allowedBackgroundTasks;
    }

    public boolean isBackgroundAllowed() {
        return allowedBackgroundTasks > 0;
    }

    public void reset() {
        integral = 0.0;
        lastError = 0.0;
        allowedBackgroundTasks = MAX_BACKGROUND_TASKS;
    }

    public double getIntegral() {
        return integral;
    }

    public double getLastError() {
        return lastError;
    }

    public double getSetpointMs() {
        return setpointMs;
    }
}
