package com.atlas.control;

public final class TPSController {

    private static final double TARGET_TPS = 20.0;
    private static final double INTEGRAL_CLAMP = 20.0;

    private final double kp;
    private final double ki;
    private final double kd;

    private double integral = 0;
    private double lastError = 0;

    public TPSController(double kp, double ki, double kd) {
        this.kp = kp;
        this.ki = ki;
        this.kd = kd;
    }

    public double computeBudgetMultiplier(double currentTPS) {
        double error = TARGET_TPS - currentTPS;
        integral = Math.clamp(integral + error, -INTEGRAL_CLAMP, INTEGRAL_CLAMP);
        double derivative = error - lastError;
        lastError = error;

        double output = kp * error + ki * integral + kd * derivative;
        double multiplier = 1.0 - (output * 0.05);
        return Math.clamp(multiplier, 0.0, 2.0);
    }

    public void reset() {
        integral = 0;
        lastError = 0;
    }

    public double getLastError() {
        return lastError;
    }

    public double getIntegral() {
        return integral;
    }
}
