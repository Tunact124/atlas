package com.atlas.scheduler;

import com.atlas.api.AtlasBatchAPI;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages batch generation sessions. When active, all requests from the
 * batch caller are tagged BACKGROUND and the I/O layer is notified to
 * use bulk-write settings.
 *
 * When no external tool has called beginBatchGeneration(), this class
 * does nothing. Zero overhead.
 */
public final class BatchModeManager implements AtlasBatchAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/BatchMode");

    private final ChunkGenerationScheduler scheduler;
    private final AtomicBoolean active = new AtomicBoolean(false);
    private final AtomicInteger pendingAreas = new AtomicInteger(0);

    /** Notified when batch mode starts/stops so I/O can adjust thresholds */
    @FunctionalInterface
    public interface BatchModeListener {
        void onBatchModeChanged(boolean active);
    }

    private volatile BatchModeListener listener;

    public BatchModeManager(ChunkGenerationScheduler scheduler) {
        this.scheduler = scheduler;
    }

    public void setListener(BatchModeListener listener) {
        this.listener = listener;
    }

    @Override
    public void beginBatchGeneration() {
        if (!active.compareAndSet(false, true)) {
            LOGGER.warn("beginBatchGeneration() called while already in batch mode — ignored");
            return;
        }
        LOGGER.info("Batch generation started");
        notifyListener(true);
    }

    @Override
    public CompletableFuture<Void> generateArea(ChunkPos center, int radiusChunks) {
        if (radiusChunks < 0) {
            throw new IllegalArgumentException("radiusChunks must be non-negative, got " + radiusChunks);
        }

        int totalChunks = (2 * radiusChunks + 1) * (2 * radiusChunks + 1);
        pendingAreas.incrementAndGet();
        LOGGER.info("Queuing area generation: center={}, radius={}, chunks={}",
                center, radiusChunks, totalChunks);

        CompletableFuture<Void> future = new CompletableFuture<>();

        // Submit individual chunk tasks at BACKGROUND priority
        AtomicInteger remaining = new AtomicInteger(totalChunks);

        for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                ChunkPos chunkPos = new ChunkPos(center.x + dx, center.z + dz);
                scheduler.submit(chunkPos, null, ChunkPriority.BACKGROUND, () -> {
                    // Actual generation work will be filled in when mixins
                    // connect this to the vanilla chunk pipeline
                    if (remaining.decrementAndGet() == 0) {
                        pendingAreas.decrementAndGet();
                        future.complete(null);
                    }
                });
            }
        }

        return future;
    }

    @Override
    public void endBatchGeneration() {
        if (!active.compareAndSet(true, false)) {
            LOGGER.warn("endBatchGeneration() called while not in batch mode — ignored");
            return;
        }
        LOGGER.info("Batch generation ended. Remaining pending areas: {}", pendingAreas.get());
        notifyListener(false);
    }

    public boolean isActive() {
        return active.get();
    }

    public int getPendingAreas() {
        return pendingAreas.get();
    }

    private void notifyListener(boolean batchActive) {
        BatchModeListener l = listener;
        if (l != null)
            l.onBatchModeChanged(batchActive);
    }
}
