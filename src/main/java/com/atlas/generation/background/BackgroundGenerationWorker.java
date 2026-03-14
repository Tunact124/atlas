package com.atlas.generation.background;

import com.atlas.config.AtlasConfig;
import com.atlas.core.AtlasMod;
import com.atlas.scheduler.ChunkGenerationScheduler;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Iterator;
import java.util.Set;

public final class BackgroundGenerationWorker {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/BackgroundGen");

    private final TpsMonitor tpsMonitor;
    private final ChunkGenerationScheduler scheduler;
    private final DistanceGraph distanceGraph;

    public BackgroundGenerationWorker(TpsMonitor tpsMonitor, ChunkGenerationScheduler scheduler,
            DistanceGraph distanceGraph) {
        this.tpsMonitor = tpsMonitor;
        this.scheduler = scheduler;
        this.distanceGraph = distanceGraph;
    }

    public void tick() {
        if (!AtlasConfig.get().enableBackgroundGeneration)
            return;

        double mspt = tpsMonitor.getSmoothedMspt();
        double threshold = AtlasConfig.get().backgroundGenTpsThreshold;

        if (mspt > threshold) {
             
            scheduler.setBackgroundAllowed(false);
            return;
        }

        scheduler.setBackgroundAllowed(true);

        Set<Long> tracked = distanceGraph.getTrackedChunks();
        if (tracked.isEmpty())
            return;

    }
}
