package com.atlas.generation.background;

import net.minecraft.server.MinecraftServer;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Tracks server MSPT (Milliseconds Per Tick).
 * Used by the Governor Bridge to throttle background tasks if the server is
 * struggling.
 */
public final class TpsMonitor {

    private final AtomicLong lastTickTimeMs = new AtomicLong(0);
    private final AtomicLong smoothedMspt = new AtomicLong(50); // Starts at 50ms (20 TPS)

    public void recordTick(MinecraftServer server, long tickDurationMs) {
        lastTickTimeMs.set(System.currentTimeMillis());

        // Simple exponential moving average for smoothing out tick duration spikes
        long currentSmoothed = smoothedMspt.get();
        long newSmoothed = (currentSmoothed * 4 + tickDurationMs) / 5;
        smoothedMspt.set(newSmoothed);
    }

    public double getSmoothedMspt() {
        return smoothedMspt.get();
    }

    public boolean isServerSaturated(double thresholdMspt) {
        return getSmoothedMspt() > thresholdMspt;
    }
}
