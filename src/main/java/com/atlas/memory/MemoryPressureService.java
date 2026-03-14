package com.atlas.memory;

import com.atlas.config.AtlasConfig;
import java.util.concurrent.atomic.AtomicReference;

public final class MemoryPressureService {

    private static final AtomicReference<MemoryPressureLevel> currentLevel = new AtomicReference<>(
            MemoryPressureLevel.NORMAL);
    private static long lastCheckMs = 0;

    private MemoryPressureService() {
    }

    public static void tick() {
        long now = System.currentTimeMillis();
        if (now - lastCheckMs < 1000)
            return;  
        lastCheckMs = now;

        Runtime runtime = Runtime.getRuntime();
        long max = runtime.maxMemory();
        long used = runtime.totalMemory() - runtime.freeMemory();

        double usage = (double) used / max;

        AtlasConfig config = AtlasConfig.get();
        if (usage > config.memoryPressureCriticalThreshold) {
            currentLevel.set(MemoryPressureLevel.CRITICAL);
        } else if (usage > config.memoryPressureHighThreshold) {
            currentLevel.set(MemoryPressureLevel.HIGH);
        } else {
            currentLevel.set(MemoryPressureLevel.NORMAL);
        }
    }

    public static MemoryPressureLevel getPressure() {
        return currentLevel.get();
    }
}
