package com.atlas.api;

import net.minecraft.world.level.ChunkPos;

import java.util.concurrent.CompletableFuture;

public interface AtlasBatchAPI {

    void beginBatchGeneration();

    CompletableFuture<Void> generateArea(ChunkPos center, int radiusChunks);

    void endBatchGeneration();
}
