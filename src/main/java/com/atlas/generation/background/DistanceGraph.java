package com.atlas.generation.background;

import net.minecraft.world.level.ChunkPos;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;

/**
 * Stores chunk priority distances graph similar to vanilla ticket level system,
 * but customized for pregeneration logic tracking.
 */
public final class DistanceGraph {

    private final ConcurrentHashMap<Long, Integer> chunkDistances = new ConcurrentHashMap<>();

    public void updateDistance(ChunkPos pos, int level) {
        if (level > 33) {
            chunkDistances.remove(pos.toLong());
        } else {
            chunkDistances.put(pos.toLong(), level);
        }
    }

    public int getDistance(ChunkPos pos) {
        return chunkDistances.getOrDefault(pos.toLong(), 34); // 34 is equivalent to vanilla non-ticking
    }

    public Set<Long> getTrackedChunks() {
        return chunkDistances.keySet();
    }
}
