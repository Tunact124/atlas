package com.atlas.control.metrics;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;

/**
 * Emitted by the PID Auto-Tuner when it applies a Bayesian optimized adjustment to the gains.
 */
@Label("Atlas PID Tuning Adjustment")
@Name("com.atlas.PIDTuningAdjustment")
@Description("Records the Gaussian Process updates to PID throttle gains based on Expected Improvement")
@Category({"Atlas", "Control Plane"})
@StackTrace(false)
public class AtlasPIDTuningAdjustmentEvent extends Event {

    @Label("Old Kp")
    public final double oldKp;

    @Label("Old Ki")
    public final double oldKi;

    @Label("Old Kd")
    public final double oldKd;

    @Label("New Kp")
    public final double newKp;

    @Label("New Ki")
    public final double newKi;

    @Label("New Kd")
    public final double newKd;
    
    @Label("Expected Improvement")
    @Description("The EI score evaluated by the Gaussian Process for the new gains")
    public final double expectedImprovement;

    public AtlasPIDTuningAdjustmentEvent(
            final double oldKp, final double oldKi, final double oldKd, 
            final double newKp, final double newKi, final double newKd, 
            final double expectedImprovement) {
        this.oldKp = oldKp; this.oldKi = oldKi; this.oldKd = oldKd;
        this.newKp = newKp; this.newKi = newKi; this.newKd = newKd;
        this.expectedImprovement = expectedImprovement;
    }
}
