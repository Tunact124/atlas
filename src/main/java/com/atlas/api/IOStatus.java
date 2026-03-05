package com.atlas.api;

/**
 * Snapshot of ATLAS I/O pipeline state.
 *
 * @param pendingWrites    chunks queued but not yet written to disk
 * @param estimatedFlushMs estimated time to flush all pending writes at current
 *                         throughput
 */
public record IOStatus(int pendingWrites, long estimatedFlushMs) {

    public static IOStatus idle() {
        return new IOStatus(0, 0L);
    }
}
