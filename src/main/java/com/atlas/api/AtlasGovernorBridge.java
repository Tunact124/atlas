package com.atlas.api;

public interface AtlasGovernorBridge {

    QueueStatus getQueueStatus();

    void setBackgroundGenerationAllowed(boolean allowed);

    IOStatus getIOStatus();

    int getPidBackgroundBudget();

    int[] getHocsTierDistribution();

    double getGeneratorThroughput();
}
