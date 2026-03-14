package com.atlas.control;

import com.atlas.control.gp.GaussianProcessRegressor;
import java.util.Arrays;

public final class PidAutoTuner {

    private static final double MAX_KP = 2.0;
    private static final double MAX_KI = 0.5;
    private static final double MAX_KD = 1.0;
    
    private static final double EMERGENCY_MSPT_THRESHOLD = 80.0;
    private static final int EMERGENCY_COOLDOWN_TICKS = 6000;  

    private final GaussianProcessRegressor gp = new GaussianProcessRegressor();
    private final PidGains currentGains = new PidGains(0.5, 0.05, 0.1);  
    
    private int cooldownTicks = 0;
    private int consecutiveHighMspt = 0;

    public PidGains tune(final double recentMsptVariance, final double currentMeanMspt) {
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            return this.currentGains;
        }

        if (currentMeanMspt > EMERGENCY_MSPT_THRESHOLD) {
            this.consecutiveHighMspt++;
            if (this.consecutiveHighMspt > 5) {  
                triggerEmergencyRevert();
                return this.currentGains;
            }
        } else {
            this.consecutiveHighMspt = 0;
        }

        this.gp.addObservation(new double[]{currentGains.kp, currentGains.ki, currentGains.kd}, -recentMsptVariance);

        double bestEi = Double.NEGATIVE_INFINITY;
        double[] bestCandidate = new double[]{this.currentGains.kp, this.currentGains.ki, this.currentGains.kd};

        for (double p = 0.1; p <= MAX_KP; p += 0.2) {
            for (double i = 0.01; i <= MAX_KI; i += 0.05) {
                for (double d = 0.0; d <= MAX_KD; d += 0.1) {
                    final double[] candidate = new double[]{p, i, d};
                    final double ei = this.gp.expectedImprovement(candidate);
                    if (ei > bestEi) {
                        bestEi = ei;
                        System.arraycopy(candidate, 0, bestCandidate, 0, 3);
                    }
                }
            }
        }

        this.currentGains.kp = bestCandidate[0];
        this.currentGains.ki = bestCandidate[1];
        this.currentGains.kd = bestCandidate[2];
        return this.currentGains;
    }

    private void triggerEmergencyRevert() {
        System.err.println("[Atlas PID] Emergency Revert triggered. MSPT critical. Reverting to safe defaults.");
        this.currentGains.kp = 0.5;
        this.currentGains.ki = 0.05;
        this.currentGains.kd = 0.1;
        this.cooldownTicks = EMERGENCY_COOLDOWN_TICKS;
    }

    public static final class PidGains {
        public double kp, ki, kd;
        public PidGains(double kp, double ki, double kd) {
            this.kp = kp; this.ki = ki; this.kd = kd;
        }
    }
}
