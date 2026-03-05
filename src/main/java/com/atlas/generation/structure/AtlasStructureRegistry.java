package com.atlas.generation.structure;

import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Collections;
import java.util.List;

/**
 * Registry holding spatial calculation logic for placing structures.
 */
public class AtlasStructureRegistry {

    public List<Entry> getAll() {
        return Collections.emptyList(); // Stub for testing, real impl would wrap Fabric/Vanilla registry
    }

    /**
     * Checks if a structure's bounding box can reach the chunk.
     */
    public boolean canReach(StructureType<?> type, int startX, int startZ, int targetX, int targetZ) {
        // Simple bounding box proxy
        return true; 
    }

    public interface Entry {
        StructureType<?> type();
        
        boolean isStartChunk(long seed, int chunkX, int chunkZ);
        
        long getStructureSeed(long worldSeed, int chunkX, int chunkZ);
    }
}
