package com.atlas.network;

import net.minecraft.world.level.ChunkPos;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Arrays;

/**
 * Tracks the last-sent block states for a specific player's loaded chunks.
 * Enables delta-compression for ClientboundSectionBlocksUpdatePacket.
 */
public final class SentChunkStateTracker {

    private final Long2ObjectMap<int[]> sentStates = new Long2ObjectOpenHashMap<>();

    // Section sizes: 16x16x16 = 4096 blocks
    private static final int SECTION_VOLUME = 4096;
    
    /**
     * Records the state of a chunk section that was sent to the client.
     */
    public void recordSectionState(final ChunkPos pos, final int sectionY, final int[] states) {
        if (states.length != SECTION_VOLUME) {
            throw new IllegalArgumentException("Invalid section state size: " + states.length);
        }
        final long key = asKey(pos, sectionY);
        this.sentStates.put(key, Arrays.copyOf(states, SECTION_VOLUME));
    }

    /**
     * Computes a delta diff array: [localIndex (12 bits) | newBlockStateId (20 bits)] packed into ints.
     * Returns null if no previous state exists.
     */
    public int[] computeDelta(final ChunkPos pos, final int sectionY, final int[] newStates) {
        final long key = asKey(pos, sectionY);
        final int[] oldStates = this.sentStates.get(key);
        
        if (oldStates == null) return null; // No baseline known
        
        if (newStates.length != SECTION_VOLUME) {
            throw new IllegalArgumentException("Invalid section state size: " + newStates.length);
        }

        int diffCount = 0;
        final int[] diffs = new int[SECTION_VOLUME];
        
        for (int i = 0; i < SECTION_VOLUME; i++) {
            if (oldStates[i] != newStates[i]) {
                final int stateId = newStates[i] & 0xFFFFF;
                diffs[diffCount++] = (i << 20) | stateId;
            }
        }
        
        return Arrays.copyOf(diffs, diffCount);
    }

    public void untrackChunk(final ChunkPos pos) {
        for (int y = -10; y < 30; y++) { // Assuming typical extended world height bounds
            this.sentStates.remove(asKey(pos, y));
        }
    }

    private static long asKey(final ChunkPos pos, final int sectionY) {
        return (pos.toLong() & 0xFFFFFFFFFFFFFF00L) | (sectionY & 0xFF);
    }
}
