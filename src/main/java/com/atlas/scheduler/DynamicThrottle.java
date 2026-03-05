package com.atlas.scheduler;

import com.atlas.config.AtlasConfig;

public final class DynamicThrottle {

    private static final long NANOS_PER_MS = 1_000_000L;

    private volatile long lastTickDurationNanos;

    public void recordTickDuration(long nanos) {
        this.lastTickDurationNanos = nanos;
    }

    public boolean shouldAcceptTask(ChunkPriority priority) {
        long mspt = lastTickDurationNanos;
        AtlasConfig config = AtlasConfig.get();
        long pauseBg = (long) (config.msptPauseBackground * NANOS_PER_MS);
        long pauseNormal = (long) (config.msptPauseNormal * NANOS_PER_MS);
        long idleThreshold = 30L * NANOS_PER_MS;

        return switch (priority) {
            case CRITICAL -> true;
            case HIGH -> true;
            case NORMAL -> mspt < pauseNormal;
            case BACKGROUND -> mspt < pauseBg;
            case IDLE -> mspt < idleThreshold;
        };
    }

    public long getLastTickDurationNanos() {
        return lastTickDurationNanos;
    }

    public double getLastTickDurationMs() {
        return lastTickDurationNanos / (double) NANOS_PER_MS;
    }
}
