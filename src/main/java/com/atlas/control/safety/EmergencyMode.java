package com.atlas.control.safety;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Central coordinator for catastrophic load failures.
 * Disables Atlas optimizations entirely if multiple core subsystems crash.
 */
public final class EmergencyMode {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas-Emergency");
    private static final int SYSTEMIC_FAILURE_THRESHOLD = 2; // Open circuits needed to trigger Emergency

    private static final Set<String> failedSubsystems = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean emergencyModeActive = new AtomicBoolean(false);

    private EmergencyMode() {
        throw new AssertionError("Utility class");
    }

    public static void notifySubsystemFailure(final String subsystemName) {
        failedSubsystems.add(subsystemName);
        if (failedSubsystems.size() >= SYSTEMIC_FAILURE_THRESHOLD) {
            activate();
        }
    }

    public static void activate() {
        if (emergencyModeActive.compareAndSet(false, true)) {
            LOGGER.error("[ATLAS] CRITICAL SYSTEMIC FAILURE DETECTED.");
            LOGGER.error("[ATLAS] Emergency Mode ACTIVATED. All optimizations disabled.");
            LOGGER.error("[ATLAS] Falling back to Vanilla chunk loading and vanilla pipelines.");
            // Fabric mixins dynamically check `EmergencyMode.isActive()` and abort custom logic.
        }
    }

    public static void deactivate() {
        if (emergencyModeActive.compareAndSet(true, false)) {
            failedSubsystems.clear();
            LOGGER.info("[ATLAS] Emergency Mode DEACTIVATED gracefully by operator.");
        }
    }

    public static boolean isActive() {
        return emergencyModeActive.get();
    }
}
