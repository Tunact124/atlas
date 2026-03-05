package com.atlas.memory;

import net.minecraft.world.level.chunk.LevelChunkSection;

import java.nio.ByteBuffer;

public sealed interface TierBinding {

    Tier tier();

    record Hot(LevelChunkSection heapSection) implements TierBinding {
        @Override
        public Tier tier() {
            return Tier.HOT;
        }
    }

    record Warm(ByteBuffer segment, int paletteSize) implements TierBinding {
        @Override
        public Tier tier() {
            return Tier.WARM;
        }
    }

    record Cold(byte[] compressedData, int originalSize, byte compressionTag) implements TierBinding {
        @Override
        public Tier tier() {
            return Tier.COLD;
        }
    }

    record Archived() implements TierBinding {
        @Override
        public Tier tier() {
            return Tier.ARCHIVED;
        }
    }
}
