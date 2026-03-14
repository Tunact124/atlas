package com.atlas.gpu;

import java.util.concurrent.CompletableFuture;
import net.minecraft.world.level.ChunkPos;

public interface AtlasGpuBackend {

    CompletableFuture<float[]> evaluateNoise(NoiseParams params, ChunkPos pos);

    CompletableFuture<byte[]> propagateLight(LightData data, ChunkPos pos);

    void shutdown();

    record NoiseParams(int octaves, float frequency, float amplitude, long seed) {}
    
    record LightData(byte[] sectionData, byte[] boundaryOverlap) {}
}
