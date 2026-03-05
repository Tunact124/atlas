package com.atlas.mixin.generation;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.atlas.config.AtlasConfig;
import com.atlas.core.IngeniumSafetySystem;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {

    // Bypasses the standard setBlockState abstractions during noise generation.
    @WrapOperation(method = "fillFromNoise", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"), require = 0)
    private BlockState ingenium_directPaletteInjection(
            LevelChunkSection section,
            int localX, int localY, int localZ,
            BlockState blockState,
            boolean lock,
            Operation<BlockState> original) {
        if (!AtlasConfig.isEnabled()) {
            return original.call(section, localX, localY, localZ, blockState, lock);
        }

        try {
            section.nonEmptyBlockCount += 1;

            if (!blockState.getFluidState().isEmpty()) {
                section.tickingFluidCount += 1;
            }

            if (blockState.isRandomlyTicking()) {
                section.tickingBlockCount += 1;
            }

            section.states.getAndSetUnchecked(localX, localY, localZ, blockState);

            return blockState;
        } catch (Throwable t) {
            IngeniumSafetySystem.reportFailure("NoiseChunkGeneratorMixin:ingenium_directPaletteInjection", t);
            return original.call(section, localX, localY, localZ, blockState, lock);
        }
    }
}
