package com.atlas.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.atlas.config.AtlasConfig;
import com.atlas.core.IngeniumSafetySystem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;

@Mixin(ClientboundLevelChunkWithLightPacket.class)
public abstract class ChunkPacketCompressorMixin {

    @Inject(method = "write", at = @At("HEAD"), cancellable = true)
    private void ingenium_compressChunkData(final FriendlyByteBuf buffer, final CallbackInfo ci) {
        if (!AtlasConfig.get().enableNetworkCompression) return;

        try {
             
        } catch (final Exception e) {
            IngeniumSafetySystem.reportFailure("Chunk compression failure in Mixin", e);
        }
    }
}
