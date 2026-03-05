package com.atlas.mixin;

import com.atlas.config.AtlasConfig;
import com.atlas.core.AtlasMod;
import com.atlas.core.IngeniumSafetySystem;
import com.atlas.scheduler.dag.ChunkGenStatus;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.server.level.ChunkResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;

@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Mixin/ServerChunkCache");

    // WHY: We intercept Vanilla's core generation task submission into the thread pool.
    // This allows ATLAS's ChunkDAGScheduler to control the exact execution order, resolving spatial
    // dependencies concurrently, while keeping Vanilla in control of the CompletableFuture result tracking.
    @WrapOperation(
        method = "getChunkFutureMainThread",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkHolder;scheduleChunkGenerationTask(Lnet/minecraft/world/level/chunk/status/ChunkStatus;Lnet/minecraft/server/level/ChunkMap;)Ljava/util/concurrent/CompletableFuture;"
        )
    )
    private CompletableFuture<ChunkResult<ChunkAccess>> ingenium_wrapMainThreadScheduler(
            ChunkHolder chunkHolder, 
            ChunkStatus chunkStatus, 
            ChunkMap chunkMap,
            Operation<CompletableFuture<ChunkResult<ChunkAccess>>> original) {
        
        if (!AtlasConfig.isEnabled()) {
            return original.call(chunkHolder, chunkStatus, chunkMap);
        }

        // Map vanilla status to DAG status
        String statusName = chunkStatus.getName().replace("minecraft:", "").toUpperCase(Locale.ROOT);
        ChunkGenStatus dagStatus;
        try {
            dagStatus = ChunkGenStatus.valueOf(statusName);
        } catch (IllegalArgumentException e) {
            // Modded status fallback
            return original.call(chunkHolder, chunkStatus, chunkMap);
        }

        int priority = 2; // Default NORMAL

        // Wrap Vanilla's async generation operation inside our DAG node wrapper.
        // requestChunk adds it to the DAG graph and returns our outer CompletableFuture tracking it.
        return AtlasMod.getInstance().getScheduler().getDagScheduler().requestChunk(
            chunkHolder.getPos().x,
            chunkHolder.getPos().z,
            dagStatus,
            priority,
            () -> original.call(chunkHolder, chunkStatus, chunkMap)
        );
    }
}
