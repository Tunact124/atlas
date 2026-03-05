package com.atlas.scheduler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PIDThrottleControllerTest {

    @Test
    void lowMsptAllowsFullBackground() {
        PIDThrottleController pid = new PIDThrottleController(0.4, 0.1, 0.05);
        // 20ms MSPT = massive headroom (setpoint 45ms)
        int budget = pid.update(20.0);
        assertTrue(budget > 0, "Low MSPT should allow background tasks, got " + budget);
    }

    @Test
    void highMsptReducesBackgroundToZero() {
        PIDThrottleController pid = new PIDThrottleController(0.4, 0.1, 0.05);
        // Simulate persistent overload: MSPT well above setpoint
        for (int i = 0; i < 20; i++) {
            pid.update(55.0);
        }
        assertEquals(0, pid.getAllowedBackgroundTasks(),
                "Persistent high MSPT should suppress background tasks");
        assertFalse(pid.isBackgroundAllowed());
    }

    @Test
    void integralClampPreventsWindup() {
        PIDThrottleController pid = new PIDThrottleController(0.4, 0.1, 0.05);
        // Massive sustained headroom
        for (int i = 0; i < 100; i++) {
            pid.update(5.0);
        }
        double integral = pid.getIntegral();
        assertTrue(integral <= 20.0, "Integral should be clamped at 20, got " + integral);
    }

    @Test
    void integralClampNegative() {
        PIDThrottleController pid = new PIDThrottleController(0.4, 0.1, 0.05);
        // Massive sustained overload
        for (int i = 0; i < 100; i++) {
            pid.update(100.0);
        }
        double integral = pid.getIntegral();
        assertTrue(integral >= -20.0, "Integral should be clamped at -20, got " + integral);
    }

    @Test
    void resetClearsState() {
        PIDThrottleController pid = new PIDThrottleController(0.4, 0.1, 0.05);
        pid.update(55.0);
        pid.reset();

        assertEquals(0.0, pid.getIntegral());
        assertEquals(0.0, pid.getLastError());
    }

    @Test
    void outputNeverNegative() {
        PIDThrottleController pid = new PIDThrottleController(0.4, 0.1, 0.05);
        for (int i = 0; i < 50; i++) {
            int budget = pid.update(80.0);
            assertTrue(budget >= 0, "Budget must never be negative, got " + budget);
        }
    }

    @Test
    void recoveryAfterOverload() {
        PIDThrottleController pid = new PIDThrottleController(0.4, 0.1, 0.05);
        // Overload phase
        for (int i = 0; i < 10; i++) {
            pid.update(55.0);
        }
        int overloadBudget = pid.getAllowedBackgroundTasks();

        // Recovery phase
        for (int i = 0; i < 20; i++) {
            pid.update(20.0);
        }
        int recoveredBudget = pid.getAllowedBackgroundTasks();

        assertTrue(recoveredBudget > overloadBudget,
                "Budget should recover after MSPT drops. Overload=" + overloadBudget
                        + ", Recovered=" + recoveredBudget);
    }
}
