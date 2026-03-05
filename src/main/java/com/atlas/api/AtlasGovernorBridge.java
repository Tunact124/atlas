package com.atlas.api;

/**
 * Bridge for Ingenium (the Governor). Allows TPS-aware throttling
 * of background generation and queue monitoring.
 */
public interface AtlasGovernorBridge {

    /** Current generation queue depths by priority */
    QueueStatus getQueueStatus();

    /** Pause/resume background generation based on TPS budget */
    void setBackgroundGenerationAllowed(boolean allowed);

    /** Current I/O queue depth and estimated flush latency */
    IOStatus getIOStatus();

    /** Current PID controller output: allowed background tasks per tick */
    int getPidBackgroundBudget();

    /** HOCS tier distribution: [hot, warm, cold] counts */
    int[] getHocsTierDistribution();

    /** Rolling generator throughput in chunks/second */
    double getGeneratorThroughput();
}
