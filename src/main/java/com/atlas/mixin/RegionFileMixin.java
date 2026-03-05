package com.atlas.mixin;

import com.atlas.config.AtlasConfig;
import com.atlas.core.IngeniumSafetySystem;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * RegionFileStorage hooks to redirect blocking I/O to the ATLAS async pipeline.
 * For alpha, it just verifies that the hook is active.
 */
@Mixin(RegionFileStorage.class)
public abstract class RegionFileMixin {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Mixin/RegionFile");
    private static boolean logged = false;

    // WHY: Hooking RegionFileStorage initialization to verify ATLAS I/O
    // interception
    // is correctly wired before enabling async reads and write-behind buffering.
    @Inject(method = "<init>", at = @At("TAIL"))
    private void ingenium_onRegionFileInit(CallbackInfo ci) {
        if (!AtlasConfig.isEnabled())
            return;

        IngeniumSafetySystem.guard("RegionFileMixin:init", () -> {
            if (!logged) {
                LOGGER.info("[ATLAS] RegionFileStorage initialized — async I/O hook active");
                logged = true;
            }
        });
    }
}
