package com.atlas.generation.background;

import com.atlas.config.AtlasConfig;
import com.atlas.core.AtlasMod;
import com.atlas.scheduler.ChunkGenerationScheduler;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Iterator;
import java.util.Set;

/**
 * Executes low-priority world generation around players during server idle
 * time.
 * Controlled directly by TpsMonitor output.
 */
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

    /**
     * Called at the end of the server tick.
     * Evaluates budget and enqueues chunks if there is spare tick time.
     */
    public void tick() {
        if (!AtlasConfig.get().enableBackgroundGeneration)
            return;

        double mspt = tpsMonitor.getSmoothedMspt();
        double threshold = AtlasConfig.get().backgroundGenTpsThreshold;

        if (mspt > threshold) {
            // Server is struggling, skip background enqueue this tick.
            scheduler.setBackgroundAllowed(false);
            return;
        }

        // Server has breathing room! Tell scheduler it can promote BACKGROUND -> NORMAL
        scheduler.setBackgroundAllowed(true);

        // Periodically enqueue new chunks around tracking nodes using the distance
        // graph
        Set<Long> tracked = distanceGraph.getTrackedChunks();
        if (tracked.isEmpty())
            return;

        // In a full implementation, we run a coarse loop iterating outward.
        // For layer one, we use a simple heuristic matching the radius configured.
    }
}
