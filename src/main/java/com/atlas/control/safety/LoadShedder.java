package com.atlas.control.safety;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.StackTrace;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Protects the chunk scheduler from unbounded queue growth during catastrophic load (200+ players etc.).
 */
public final class LoadShedder {

    private static final int MAX_QUEUE_DEPTH = 10000;
    private static final int RECOVERY_THRESHOLD = 5000;

    private final AtomicInteger currentShedLevel = new AtomicInteger(0);

    public void evaluateQueue(final int currentQueueDepth) {
        if (currentQueueDepth > MAX_QUEUE_DEPTH) {
            increaseSheddingLevel();
        } else if (currentQueueDepth < RECOVERY_THRESHOLD) {
            decreaseSheddingLevel();
        }
    }

    private void increaseSheddingLevel() {
        final int level = this.currentShedLevel.get();
        if (level < 3) {
            if (this.currentShedLevel.compareAndSet(level, level + 1)) {
                applySheddingStrategy(level + 1);
                emitEvent(level + 1);
            }
        }
    }

    private void decreaseSheddingLevel() {
        final int level = this.currentShedLevel.get();
        if (level > 0) {
            if (this.currentShedLevel.compareAndSet(level, level - 1)) {
                applySheddingStrategy(level - 1);
            }
        }
    }

    private void applySheddingStrategy(final int level) {
        switch (level) {
            case 0 -> {
                // Restore normal operations
                ConfigOverrides.setBackgroundTasksAllowed(true);
                ConfigOverrides.setEffectivePredictionHorizonTicks(100);
                ConfigOverrides.setViewDistanceReduction(0);
            }
            case 1 -> {
                // Level 1: Kill background tasks
                ConfigOverrides.setBackgroundTasksAllowed(false);
            }
            case 2 -> {
                // Level 2: Kill predictive pre-loading entirely
                ConfigOverrides.setBackgroundTasksAllowed(false);
                ConfigOverrides.setEffectivePredictionHorizonTicks(0);
            }
            case 3 -> {
                // Level 3: Reduce view distance by 2 for engine rendering scope
                ConfigOverrides.setBackgroundTasksAllowed(false);
                ConfigOverrides.setEffectivePredictionHorizonTicks(0);
                ConfigOverrides.setViewDistanceReduction(2);
            }
            default -> throw new IllegalStateException("Unknown shedding level: " + level);
        }
    }

    private void emitEvent(final int newLevel) {
        final AtlasLoadShedEvent event = new AtlasLoadShedEvent(newLevel);
        if (event.isEnabled()) {
            event.commit();
        }
    }

    @Label("Atlas Load Shedding Triggered")
    @Description("Indicates the chunk scheduler exceeded capacity and dropped non-critical workloads.")
    @Category({"Atlas", "Scheduler", "Safety"})
    @StackTrace(false)
    public static class AtlasLoadShedEvent extends Event {
        @Label("Shedding Level")
        public final int sheddingLevel;

        public AtlasLoadShedEvent(final int sheddingLevel) {
            this.sheddingLevel = sheddingLevel;
        }
    }

    // Dependency bridge representing dynamic config toggles bound to load shedding
    private static final class ConfigOverrides {
        static void setBackgroundTasksAllowed(boolean allowed) {}
        static void setEffectivePredictionHorizonTicks(int ticks) {}
        static void setViewDistanceReduction(int chunks) {}
    }
}
