package com.atlas.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Centralized failure boundary for the Ingenium ecosystem.
 * Escapes mixin and subsystem exceptions to avoid server crashes.
 */
public final class IngeniumSafetySystem {

    private static final Logger LOGGER = LoggerFactory.getLogger("Ingenium/Safety");

    private IngeniumSafetySystem() {
    }

    public static void guard(String context, Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            reportFailure(context, t);
        }
    }

    public static <T> T guardWithFallback(String context, java.util.function.Supplier<T> action, T fallback) {
        try {
            return action.get();
        } catch (Throwable t) {
            reportFailure(context, t);
            return fallback;
        }
    }

    public static void reportFailure(String context, Throwable cause) {
        LOGGER.error("[INGENIUM SAFETY] Failure in {}: {}", context, cause.getMessage(), cause);
        LOGGER.error("[INGENIUM SAFETY] Falling back to vanilla behavior.");
    }
}
