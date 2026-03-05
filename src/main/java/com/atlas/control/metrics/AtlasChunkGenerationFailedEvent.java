package com.atlas.control.metrics;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.StackTrace;

/**
 * Emitted when Atlas chunk generation is explicitly failed by the sandbox timeout
 * or internal state machine unrecoverable error.
 */
@Label("Atlas Chunk Generation Failed")
@Description("Diagnostic event indicating a chunk failed to generate completely")
@Category({"Atlas", "Scheduler", "Diagnostics"})
@StackTrace(false)
public class AtlasChunkGenerationFailedEvent extends Event {

    @Label("Chunk X")
    public final int chunkX;

    @Label("Chunk Z")
    public final int chunkZ;

    @Label("Failed Status")
    @Description("The status enum name where the chunk failed")
    public final String failedStatus;

    @Label("Error Message")
    public final String errorMessage;

    @Label("Retry Count")
    @Description("Number of times generation was retried before final failure")
    public final int retryCount;

    public AtlasChunkGenerationFailedEvent(final int chunkX, final int chunkZ, final String failedStatus, final String errorMessage, final int retryCount) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.failedStatus = failedStatus;
        this.errorMessage = errorMessage;
        this.retryCount = retryCount;
    }
}
