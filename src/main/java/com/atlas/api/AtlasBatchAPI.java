package com.atlas.api;

import net.minecraft.world.level.ChunkPos;

import java.util.concurrent.CompletableFuture;

/**
 * Pre-generation tools (Chunky, etc.) call this to signal bulk generation.
 * When active, all requests are tagged BACKGROUND and I/O switches to
 * bulk-write mode.
 * When no tool calls this API, zero overhead.
 */
public interface AtlasBatchAPI {

    /**
     * Signals ATLAS that bulk generation is starting.
     * ATLAS will enlarge write buffers, reduce flush frequency,
     * and tag all requests from this caller as BACKGROUND priority.
     */
    void beginBatchGeneration();

    /**
     * Queue an area for generation. Non-blocking.
     *
     * @param center       center chunk position
     * @param radiusChunks radius in chunks around the center
     * @return future that completes when the area is generated and saved
     */
    CompletableFuture<Void> generateArea(ChunkPos center, int radiusChunks);

    /**
     * Signals batch is complete. ATLAS flushes remaining buffers
     * and returns to normal operation.
     */
    void endBatchGeneration();
}
