package com.atlas.mixin;

import com.atlas.config.AtlasConfig;
import com.atlas.core.AtlasMod;
import com.atlas.core.IngeniumSafetySystem;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Mixin/MinecraftServer");

    // WHY: Captures tick timing to feed the PID controller and dynamic throttle,
    // enabling ATLAS to adapt generation throughput based on server load.
    @Inject(method = "tickServer", at = @At("TAIL"))
    private void ingenium_afterTick(CallbackInfo ci) {
        if (!AtlasConfig.isEnabled()) return;

        IngeniumSafetySystem.guard("MinecraftServerMixin:afterTick", () -> {
            if (AtlasMod.isInitialized()) {
                MinecraftServer self = (MinecraftServer) (Object) this;
                long[] times = self.getTickTimesNanos();
                long tickNanos = 0;
                for (long time : times) tickNanos += time;
                if (times.length > 0) tickNanos /= times.length;
                AtlasMod.getInstance().getScheduler().getThrottle().recordTickDuration(tickNanos);
            }
        });
    }
}
