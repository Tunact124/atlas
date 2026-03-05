package com.atlas.control;

import com.atlas.config.AtlasConfig;
import com.atlas.io.compression.CompressionMode;
import com.atlas.memory.HOCSArenaManager;
import com.atlas.scheduler.AtlasThreadPoolManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PolicyEngine {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Policy");

    private final TPSController tpsController;
    private final MetricsCollector metrics;
    private final AtlasThreadPoolManager poolManager;
    private final HOCSArenaManager hocsManager;

    private volatile CompressionMode preferredCompression = CompressionMode.ZSTD;
    private int tickCounter = 0;

    public PolicyEngine(TPSController tpsController, MetricsCollector metrics,
                        AtlasThreadPoolManager poolManager, HOCSArenaManager hocsManager) {
        this.tpsController = tpsController;
        this.metrics = metrics;
        this.poolManager = poolManager;
        this.hocsManager = hocsManager;
    }

    public void evaluate() {
        tickCounter++;
        AtlasConfig config = AtlasConfig.get();
        if (tickCounter % config.policyIntervalTicks != 0) return;

        double budget = tpsController.computeBudgetMultiplier(metrics.getCurrentTPS());

        adjustThreadPool(budget);
        adjustHOCSTiers(budget, config);
        adjustCompression(budget);
        checkEmergencyConditions(config);
    }

    private void adjustThreadPool(double budget) {
        int targetThreads = (int) Math.round(poolManager.baseThreadCount() * budget);
        targetThreads = Math.max(1, targetThreads);
        poolManager.setGenerationThreadCount(targetThreads);
    }

    private void adjustHOCSTiers(double budget, AtlasConfig config) {
        double heapUsage = metrics.getHeapUsagePercent();

        if (heapUsage > 85.0) {
            hocsManager.shrinkHotRadius(1);
        } else if (heapUsage < 60.0 && budget > 1.2) {
            hocsManager.expandHotRadius(1);
        }
    }

    private void adjustCompression(double budget) {
        if (budget < 0.5) {
            preferredCompression = CompressionMode.LZ4;
        } else if (budget > 1.5) {
            preferredCompression = CompressionMode.ZSTD_DICT;
        } else {
            preferredCompression = CompressionMode.ZSTD;
        }
    }

    private void checkEmergencyConditions(AtlasConfig config) {
        double heapUsage = metrics.getHeapUsagePercent();
        double targetThreshold = config.emergencyHeapThreshold * 100.0;

        if (heapUsage > targetThreshold) {
            LOGGER.warn("[LEGITIMATE FIRE] EMERGENCY: heap usage {}% exceeds threshold {}%",
                    String.format("%.1f", heapUsage), String.format("%.1f", targetThreshold));
            hocsManager.emergencyDemoteAll();
        }
    }

    public CompressionMode getPreferredCompression() {
        return preferredCompression;
    }

    public double getCurrentBudget() {
        return tpsController.computeBudgetMultiplier(metrics.getCurrentTPS());
    }
}
