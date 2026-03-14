package com.atlas.generation.light;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

import java.util.Arrays;

public final class WavefrontLightEngine {

    private final long[][] wavefronts = new long[16][];
    private final int[] wavefrontSizes = new int[16];

    private static final int INITIAL_WAVEFRONT_CAPACITY = 4096;

    public WavefrontLightEngine() {
        for (int i = 0; i < 16; i++) {
            wavefronts[i] = new long[INITIAL_WAVEFRONT_CAPACITY];
        }
    }

    public void propagate(LightLayer layer, ChunkAccess chunk) {
        int minBuildHeight = chunk.getMinBuildHeight();
        int maxBuildHeight = chunk.getMaxBuildHeight() - 1;

        Arrays.fill(wavefrontSizes, 0);

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                 
                for (int y = maxBuildHeight; y >= minBuildHeight; y--) {
                    pos.set(x, y, z);
                    BlockState state = chunk.getBlockState(pos);
                    
                    if (layer == LightLayer.BLOCK) {
                        int emission = state.getLightEmission();
                        if (emission > 0) {
                             
                            addToWavefront(emission, packPos(x, y, z));
                        }
                    } else if (layer == LightLayer.SKY) {
                        if (!state.isSolidRender(chunk, pos)) {
                             
                            addToWavefront(15, packPos(x, y, z));
                        }
                    }
                }
            }
        }

        for (int level = 15; level >= 1; level--) {
            int size = wavefrontSizes[level];
            long[] front = wavefronts[level];

            for (int i = 0; i < size; i++) {
                long packed = front[i];
                int x = unpackX(packed);
                int y = unpackY(packed);
                int z = unpackZ(packed);

                propagateToNeighbor(x + 1, y, z, level, chunk, minBuildHeight, maxBuildHeight, pos);
                propagateToNeighbor(x - 1, y, z, level, chunk, minBuildHeight, maxBuildHeight, pos);
                propagateToNeighbor(x, y + 1, z, level, chunk, minBuildHeight, maxBuildHeight, pos);
                propagateToNeighbor(x, y - 1, z, level, chunk, minBuildHeight, maxBuildHeight, pos);
                propagateToNeighbor(x, y, z + 1, level, chunk, minBuildHeight, maxBuildHeight, pos);
                propagateToNeighbor(x, y, z - 1, level, chunk, minBuildHeight, maxBuildHeight, pos);
            }

            wavefrontSizes[level] = 0; 
        }
    }

    private void propagateToNeighbor(int nx, int ny, int nz, int sourceLevel, ChunkAccess chunk, int minY, int maxY, BlockPos.MutableBlockPos mutablePos) {
        if (nx < 0 || nx > 15 || nz < 0 || nz > 15 || ny < minY || ny > maxY) {
            return;  
        }

        mutablePos.set(nx, ny, nz);
        
        int opacity = chunk.getBlockState(mutablePos).getLightBlock(chunk, mutablePos);
        int newLevel = sourceLevel - Math.max(1, opacity);
        
        if (newLevel <= 0) return;

        addToWavefront(newLevel, packPos(nx, ny, nz));
    }

    private void addToWavefront(int level, long packedPos) {
        if (level <= 0 || level > 15) return;
        
        int idx = wavefrontSizes[level]++;
        long[] front = wavefronts[level];
        
        if (idx == front.length) {
             
            long[] newFront = new long[front.length * 2];
            System.arraycopy(front, 0, newFront, 0, front.length);
            wavefronts[level] = newFront;
            front = newFront;
        }
        
        front[idx] = packedPos;
    }

    private static long packPos(int x, int y, int z) {
        return ((long) x << 32) | ((long) (y & 0xFFF) << 20) | (z & 0xFFFFF);
    }

    private static int unpackX(long packed) {
        return (int) (packed >>> 32);
    }

    private static int unpackY(long packed) {
        return (int) ((packed >>> 20) & 0xFFF);
    }

    private static int unpackZ(long packed) {
        return (int) (packed & 0xFFFFF);
    }
}
