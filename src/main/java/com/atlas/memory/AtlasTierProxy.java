package com.atlas.memory;

import com.atlas.core.IngeniumSafetySystem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.nio.ByteBuffer;

public final class AtlasTierProxy {

    private volatile TierBinding binding;

    public AtlasTierProxy(TierBinding binding) {
        this.binding = binding;
    }

    public static AtlasTierProxy ofHot(LevelChunkSection section) {
        return new AtlasTierProxy(new TierBinding.Hot(section));
    }

    public static AtlasTierProxy ofWarm(ByteBuffer segment, int paletteSize) {
        return new AtlasTierProxy(new TierBinding.Warm(segment, paletteSize));
    }

    public TierBinding getBinding() {
        return binding;
    }

    public Tier getCurrentTier() {
        return binding.tier();
    }

    public void transitionTo(TierBinding newBinding) {
        this.binding = newBinding;
    }

    public BlockState getBlockState(int x, int y, int z) {
        TierBinding b = binding;
        return switch (b) {
            case TierBinding.Hot hot -> hot.heapSection().getBlockState(x, y, z);
            case TierBinding.Warm warm -> decodeFromWarmSegment(warm.segment(), warm.paletteSize(), x, y, z);
            case TierBinding.Cold cold -> {
                yield Blocks.AIR.defaultBlockState();
            }
            case TierBinding.Archived archived -> Blocks.AIR.defaultBlockState();
        };
    }

    public boolean hasOnlyAir() {
        TierBinding b = binding;
        return switch (b) {
            case TierBinding.Hot hot -> hot.heapSection().hasOnlyAir();
            case TierBinding.Warm warm -> warm.paletteSize() <= 1 && readFirstPaletteBlockId(warm) == Block.getId(Blocks.AIR.defaultBlockState());
            case TierBinding.Cold cold -> false;
            case TierBinding.Archived archived -> false;
        };
    }

    private static BlockState decodeFromWarmSegment(ByteBuffer seg, int paletteSize, int x, int y, int z) {
        try {
            int blockIndex = SoASectionLayout.blockIndex(x, y, z);
            int paletteId = SoASectionLayout.readPackedIndex(seg, paletteSize, blockIndex);
            int blockStateId = SoASectionLayout.readPaletteEntry(seg, paletteId);
            return Block.stateById(blockStateId);
        } catch (Throwable t) {
            IngeniumSafetySystem.reportFailure("AtlasTierProxy:decodeWarm", t);
            return Blocks.AIR.defaultBlockState();
        }
    }

    private static int readFirstPaletteBlockId(TierBinding.Warm warm) {
        try {
            return SoASectionLayout.readPaletteEntry(warm.segment(), 0);
        } catch (Throwable t) {
            return -1;
        }
    }
}
