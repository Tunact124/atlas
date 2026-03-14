package com.atlas.generation.structure;

import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Collections;
import java.util.List;

public class AtlasStructureRegistry {

    public List<Entry> getAll() {
        return Collections.emptyList();  
    }

    public boolean canReach(StructureType<?> type, int startX, int startZ, int targetX, int targetZ) {
         
        return true; 
    }

    public interface Entry {
        StructureType<?> type();
        
        boolean isStartChunk(long seed, int chunkX, int chunkZ);
        
        long getStructureSeed(long worldSeed, int chunkX, int chunkZ);
    }
}
