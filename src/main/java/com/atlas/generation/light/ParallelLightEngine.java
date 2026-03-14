package com.atlas.generation.light;

import com.atlas.config.AtlasConfig;
import com.atlas.core.AtlasMod;
import com.atlas.scheduler.ChunkPriority;
import net.minecraft.world.level.chunk.ChunkAccess;

import java.util.concurrent.CompletableFuture;

public final class ParallelLightEngine {

    private ParallelLightEngine() {
    }

    private static final WavefrontLightEngine WAVEFRONT_ENGINE = new WavefrontLightEngine();
    
    public static CompletableFuture<Void> lightChunkAsync(ChunkAccess chunk, Runnable vanillaLightTask) {
        if (!AtlasConfig.get().enableParallelLighting) {
            vanillaLightTask.run();
            return CompletableFuture.completedFuture(null);
        }

        CompletableFuture<Void> optFuture = new CompletableFuture<>();

        AtlasMod.getInstance().getPoolManager().submitGeneration(() -> {
            boolean locked = false;
            try {
                 
                locked = LightLockManager.acquire3x3ReadLocks(chunk.getPos());
                if (locked) {
                    vanillaLightTask.run();
                } else {
                    AtlasMod.LOGGER.warn("Light Engine lock timeout for chunk: {}", chunk.getPos());
                }
            } catch (Exception e) {
                AtlasMod.LOGGER.error("Lighting calculation failed for chunk: {}", chunk.getPos(), e);
            } finally {
                if (locked) {
                    LightLockManager.release3x3ReadLocks(chunk.getPos());
                }
                optFuture.complete(null);
            }
        });

        return optFuture;
    }
}
