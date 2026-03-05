package com.atlas.mixin;

import com.atlas.config.AtlasConfig;
import com.atlas.core.AtlasMod;
import com.atlas.scheduler.dag.ChunkGenStatus;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Hooks ChunkMap to capture internal generation scheduling events.
 * This redirects ALL prerequisite and neighbor generation requests
 * through ATLAS's DAG scheduler.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Mixin/ChunkMap");

    // WHY: ChunkMap is responsible for scheduling all internal prerequisite and neighbor
    // chunk generation ranges via getChunkRangeFuture. We must intercept these calls so
    // the DAG scheduler can fulfill the internal DAG dependency nodes it builds.
    @WrapOperation(
        method = "getChunkRangeFuture",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkHolder;scheduleChunkGenerationTask(Lnet/minecraft/world/level/chunk/status/ChunkStatus;Lnet/minecraft/server/level/ChunkMap;)Ljava/util/concurrent/CompletableFuture;"
        )
    )
    private CompletableFuture<ChunkResult<ChunkAccess>> ingenium_wrapRangeFutureScheduler(
            ChunkHolder chunkHolder, 
            ChunkStatus chunkStatus, 
            ChunkMap chunkMap,
            Operation<CompletableFuture<ChunkResult<ChunkAccess>>> original) {
        
        if (!AtlasConfig.isEnabled()) {
            return original.call(chunkHolder, chunkStatus, chunkMap);
        }

        String statusName = chunkStatus.getName().replace("minecraft:", "").toUpperCase(Locale.ROOT);
        ChunkGenStatus dagStatus;
        try {
            dagStatus = ChunkGenStatus.valueOf(statusName);
        } catch (IllegalArgumentException e) {
            return original.call(chunkHolder, chunkStatus, chunkMap);
        }

        int priority = 3; // BACKGROUND priority for prerequisite neighbor range requests

        return AtlasMod.getInstance().getScheduler().getDagScheduler().requestChunk(
            chunkHolder.getPos().x,
            chunkHolder.getPos().z,
            dagStatus,
            priority,
            () -> original.call(chunkHolder, chunkStatus, chunkMap)
        );
    }
}
