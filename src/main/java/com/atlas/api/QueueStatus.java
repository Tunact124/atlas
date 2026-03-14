package com.atlas.api;

public record QueueStatus(int criticalDepth, int normalDepth, int backgroundDepth) {

    public int totalDepth() {
        return criticalDepth + normalDepth + backgroundDepth;
    }

    public static QueueStatus empty() {
        return new QueueStatus(0, 0, 0);
    }
}
