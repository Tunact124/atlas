package com.atlas.memory;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.Set;

public final class AggressiveUnloader {

    private AggressiveUnloader() {}

    public static void onChunkUnload(ChunkPos pos, PoiManager poiManager) {
         
        poiManager.flush(pos);  
        
        int rx = pos.getRegionX();
        int rz = pos.getRegionZ();
        
    }

    public static void periodicSweep(ServerLevel level) {
         
    }
}
