package com.atlas.generation.background;

import net.minecraft.server.MinecraftServer;
import java.util.concurrent.atomic.AtomicLong;

public final class TpsMonitor {

    private final AtomicLong lastTickTimeMs = new AtomicLong(0);
    private final AtomicLong smoothedMspt = new AtomicLong(50);  

    public void recordTick(MinecraftServer server, long tickDurationMs) {
        lastTickTimeMs.set(System.currentTimeMillis());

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
