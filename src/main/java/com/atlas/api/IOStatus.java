package com.atlas.api;

public record IOStatus(int pendingWrites, long estimatedFlushMs) {

    public static IOStatus idle() {
        return new IOStatus(0, 0L);
    }
}
