package com.atlas.gpu;

import java.util.concurrent.CompletableFuture;
import net.minecraft.world.level.ChunkPos;

/**
 * Standardized interface abstracting hardware-accelerated batch operations.
 * Hides Vulkan, OpenCL, or CPU-fallback executions behind asynchronous futures.
 */
public interface AtlasGpuBackend {

    /**
     * Dispatches a noise generation kernel to the GPU.
     */
    CompletableFuture<float[]> evaluateNoise(NoiseParams params, ChunkPos pos);

    /**
     * Dispatches a light propagation BFS kernel to the GPU.
     */
    CompletableFuture<byte[]> propagateLight(LightData data, ChunkPos pos);

    /**
     * Releases hardware resources linked to this backend context.
     */
    void shutdown();

    record NoiseParams(int octaves, float frequency, float amplitude, long seed) {}
    
    // Abstract representation of section light data
    record LightData(byte[] sectionData, byte[] boundaryOverlap) {}
}
