package com.atlas.mixin.generation;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.atlas.config.AtlasConfig;
import com.atlas.core.IngeniumSafetySystem;

@Mixin(LevelChunkSection.class)
public abstract class LevelChunkSectionMixin {

    private static final int ATLAS_SLICE_SIZE = 4;

    @Shadow
    private PalettedContainerRO<Holder<Biome>> biomes;

    // Axis order micro-optimization and swapUnsafe injection for Biomes
    @Inject(method = "fillBiomesFromNoise", at = @At("HEAD"), cancellable = true)
    private void ingenium_populateBiomes(BiomeResolver resolver, Climate.Sampler sampler, int x, int y, int z,
            CallbackInfo ci) {
        if (!AtlasConfig.isEnabled()) {
            return;
        }

        try {
            PalettedContainer<Holder<Biome>> writableContainer = biomes.recreate();

            for (int posY = 0; posY < ATLAS_SLICE_SIZE; ++posY) {
                for (int posZ = 0; posZ < ATLAS_SLICE_SIZE; ++posZ) {
                    for (int posX = 0; posX < ATLAS_SLICE_SIZE; ++posX) {
                        writableContainer.getAndSetUnchecked(
                                posX, posY, posZ,
                                resolver.getNoiseBiome(x + posX, y + posY, z + posZ, sampler));
                    }
                }
            }

            this.biomes = writableContainer;
            ci.cancel();
        } catch (Throwable t) {
            IngeniumSafetySystem.reportFailure("LevelChunkSectionMixin:ingenium_populateBiomes", t);
        }
    }
}
