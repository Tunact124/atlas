package com.atlas.bridge;

import com.atlas.api.IOStatus;
import com.atlas.api.QueueStatus;
import com.atlas.control.MetricsCollector;
import com.atlas.scheduler.ChunkGenerationScheduler;
import com.atlas.scheduler.AdaptiveThrottleController;

import java.util.Map;

/**
 * Production implementation of the Governor bridge.
 * Exposes all internal ATLAS metrics for AXON policy decisions.
 */
public final class AtlasGovernorBridgeImpl implements com.atlas.api.AtlasGovernorBridge {

    private final ChunkGenerationScheduler scheduler;
    private final MetricsCollector metrics;

    public AtlasGovernorBridgeImpl(ChunkGenerationScheduler scheduler, MetricsCollector metrics) {
        this.scheduler = scheduler;
        this.metrics = metrics;
    }

    @Override
    public QueueStatus getQueueStatus() {
        return scheduler.getQueueStatus();
    }

    @Override
    public void setBackgroundGenerationAllowed(boolean allowed) {
        scheduler.setBackgroundAllowed(allowed);
    }

    @Override
    public IOStatus getIOStatus() {
        return new IOStatus((int) metrics.getIOQueueDepth(), 0);
    }

    @Override
    public int getPidBackgroundBudget() {
        AdaptiveThrottleController pid = scheduler.getPidController();
        return pid.getAllowedBackgroundTasks();
    }

    @Override
    public int[] getHocsTierDistribution() {
        // Delegate to metrics which tracks hot/warm/cold counts
        long hotCount = metrics.getHotChunkCount();
        long warmCount = metrics.getWarmChunkCount();
        long coldCount = metrics.getColdChunkCount();
        return new int[]{(int) hotCount, (int) warmCount, (int) coldCount};
    }

    @Override
    public double getGeneratorThroughput() {
        return metrics.getGenerationThroughput();
    }

    public int getGenerationQueueDepth() {
        return scheduler.getQueueStatus().totalDepth();
    }

    public long getOffHeapBytesAllocated() {
        return metrics.getOffHeapAllocatedBytes();
    }

    public Map<String, Double> getAverageStatusDurations() {
        return metrics.getAverageStatusDurations();
    }
}
