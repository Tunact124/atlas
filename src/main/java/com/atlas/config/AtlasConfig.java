package com.atlas.config;

import java.util.concurrent.atomic.AtomicReference;

/**
 * The central configuration registry for ATLAS.
 * Fields are explicitly annotated to dictate their reloadability safely via the FileWatcher.
 */
public final class AtlasConfig {

    private static final AtomicReference<AtlasConfig> INSTANCE = new AtomicReference<>(new AtlasConfig());

    public static AtlasConfig get() {
        return INSTANCE.get();
    }

    public static void init() {}

    public int resolvedThreadCount() {
        return Math.max(1, Runtime.getRuntime().availableProcessors() - 2);
    }

    public static AtlasConfig defaults() {
        return get();
    }

    public static boolean isEnabled() {
        return true;
    }

    public static void swap(final AtlasConfig newConfig) {
        INSTANCE.set(newConfig);
    }

    // --- Control Plane & PID ---
    @ReloadCategory(ReloadCategory.Type.HOT)
    public double pidGainP = 0.5;
    @ReloadCategory(ReloadCategory.Type.HOT)
    public double pidGainI = 0.05;
    @ReloadCategory(ReloadCategory.Type.HOT)
    public double pidGainD = 0.1;
    
    // Legacy aliases for PID
    public double pidKp = 0.5;
    public double pidKi = 0.05;
    public double pidKd = 0.1;

    public double msptPauseBackground = 45.0;
    public double msptPauseNormal = 50.0;
    public int policyIntervalTicks = 20;

    // --- Memory & Safety ---
    public int offHeapBudgetMb = 2048;
    public double emergencyHeapThreshold = 0.95;
    public double memoryPressureCriticalThreshold = 0.90;
    public double memoryPressureHighThreshold = 0.80;
    
    // --- Prediction & Locality ---
    @ReloadCategory(ReloadCategory.Type.WARM)
    public int maxLocalQueueDepth = 64;

    @ReloadCategory(ReloadCategory.Type.HOT)
    public boolean enableHysteresisPrediction = true;
    public int predictionTicksAhead = 20;
    public int hotRadius = 2;
    public int warmRadius = 4;
    public int predictionPreloadRadius = 2;

    // --- IO & Architecture ---
    @ReloadCategory(ReloadCategory.Type.COLD)
    public boolean useAarfFormat = true;
    
    @ReloadCategory(ReloadCategory.Type.COLD)
    public boolean enableNumaPinning = true;

    @ReloadCategory(ReloadCategory.Type.COLD)
    public boolean enableNetworkCompression = true;
    
    public boolean enabled = true;
    public int flushThreshold = 256;
    public int writeQueueLimit = 1000;
    public String asyncBackend = "VULKAN";
    public int ioThreads = 4;

    // --- Generation & Rendering ---
    public boolean vaporEnabled = true;
    public boolean enableBackgroundGeneration = true;
    public int backgroundGenTpsThreshold = 18;
    public int lightLockTimeoutMs = 1000;
    public boolean enableParallelLighting = true;
    public boolean enableParallelTerrain = true;
    public boolean enableJigsawCulling = true;
    public boolean enableStructurePalette = true;
    public boolean directPaletteWrites = true;

    private AtlasConfig() {}
    
    // For parsing
    public AtlasConfig(double p, double i, double d, int qDepth, boolean pred, boolean aarf, boolean numa, boolean netComp) {
        this.pidGainP = p; this.pidGainI = i; this.pidGainD = d;
        this.maxLocalQueueDepth = qDepth;
        this.enableHysteresisPrediction = pred;
        this.useAarfFormat = aarf;
        this.enableNumaPinning = numa;
        this.enableNetworkCompression = netComp;
    }
}
