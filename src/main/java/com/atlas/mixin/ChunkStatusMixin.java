package com.atlas.mixin;

import com.atlas.config.AtlasConfig;
import com.atlas.core.IngeniumSafetySystem;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkStatus.class)
public abstract class ChunkStatusMixin {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Mixin/ChunkStatus");

    @Inject(method = "<init>", at = @At("TAIL"))
    private void ingenium_onStatusRegistered(CallbackInfo ci) {
        if (!AtlasConfig.isEnabled())
            return;

        IngeniumSafetySystem.guard("ChunkStatusMixin:init", () -> {
            ChunkStatus self = (ChunkStatus) (Object) this;
            if (LOGGER != null) {
                LOGGER.debug("[ATLAS] ChunkStatus registered: {}", self.toString());
            } else {
                System.out.println("[ATLAS-PRE-INIT] ChunkStatus registered: " + self.toString());
            }
        });
    }
}
