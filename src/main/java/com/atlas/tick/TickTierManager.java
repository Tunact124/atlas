package com.atlas.tick;

import com.atlas.io.WriteBehindBuffer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages TickTier assignments and transitions for all loaded chunks.
 *
 * Critical safety: when a chunk transitions to NONE, it is immediately
 * queued for save via WriteBehindBuffer to prevent data loss on crash.
 */
public final class TickTierManager {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/TickTier");

    private final TickTierClassifier classifier;
    private final CatchUpTickExecutor catchUpExecutor;
    private final WriteBehindBuffer writeBehindBuffer;

    /** Current tier per chunk. Key = ChunkPos.toLong(). */
    private final ConcurrentHashMap<Long, TickTier> chunkTiers = new ConcurrentHashMap<>();

    /**
     * Callback for serializing dirty chunk data when transitioning to NONE.
     * The manager doesn't handle serialization itself — that's the caller's job.
     */
    @FunctionalInterface
    public interface DirtySaveCallback {
        /** Serialize the chunk and return its byte data for queueing. Returns null if chunk is clean. */
        byte[] serializeChunk(ChunkPos pos);
    }

    private volatile DirtySaveCallback dirtySaveCallback;

    public TickTierManager(TickTierClassifier classifier,
                           CatchUpTickExecutor catchUpExecutor,
                           WriteBehindBuffer writeBehindBuffer) {
        this.classifier = classifier;
        this.catchUpExecutor = catchUpExecutor;
        this.writeBehindBuffer = writeBehindBuffer;
    }

    public void setDirtySaveCallback(DirtySaveCallback callback) {
        this.dirtySaveCallback = callback;
    }

    /**
     * Re-evaluate tick tiers for all tracked chunks based on current player positions.
     * Call once per tick (or less frequently for performance).
     */
    public void updateTiers(List<ServerPlayer> players) {
        chunkTiers.forEach((packedPos, currentTier) -> {
            ChunkPos pos = new ChunkPos(packedPos);
            TickTier newTier = classifier.classify(pos, players);

            if (newTier == currentTier) return;

            TickTier oldTier = chunkTiers.put(packedPos, newTier);
            if (oldTier == null) oldTier = TickTier.NONE;

            handleTransition(pos, packedPos, oldTier, newTier);
        });
    }

    /** Register a chunk for tier tracking. */
    public void trackChunk(ChunkPos pos) {
        chunkTiers.putIfAbsent(pos.toLong(), TickTier.FULL);
    }

    /** Unregister a chunk from tier tracking. */
    public void untrackChunk(ChunkPos pos) {
        long key = pos.toLong();
        chunkTiers.remove(key);
        catchUpExecutor.cancel(key);
    }

    /** Get the current tier for a chunk. */
    public TickTier getTier(ChunkPos pos) {
        return chunkTiers.getOrDefault(pos.toLong(), TickTier.NONE);
    }

    /** Whether a chunk should tick this server tick. */
    public boolean shouldTick(ChunkPos pos, long serverTick) {
        return getTier(pos).shouldTick(serverTick);
    }

    public int trackedChunkCount() {
        return chunkTiers.size();
    }

    /** Count chunks per tier for metrics. Returns [full, reduced, minimal, none]. */
    public int[] getTierDistribution() {
        int[] counts = new int[4];
        chunkTiers.values().forEach(tier -> counts[tier.ordinal()]++);
        return counts;
    }

    private void handleTransition(ChunkPos pos, long packedPos, TickTier oldTier, TickTier newTier) {
        // Promotion: start catch-up ticks
        if (newTier.isHigherThan(oldTier)) {
            catchUpExecutor.onPromotion(packedPos, oldTier, newTier);
            LOGGER.debug("Chunk {} promoted: {} → {}", pos, oldTier, newTier);
        }

        // Demotion to NONE: immediately queue dirty save to prevent crash data loss
        if (newTier == TickTier.NONE && oldTier != TickTier.NONE) {
            queueDirtySave(pos);
            LOGGER.debug("Chunk {} demoted to NONE — dirty save queued", pos);
        }
    }

    /**
     * Immediately serialize and enqueue the chunk for writing when transitioning
     * to NONE. This is the critical safety mechanism — if the server crashes while
     * a chunk is in NONE but was modified, the 500ms write-behind window could
     * lose data. By flushing on transition, the at-risk window is eliminated.
     */
    private void queueDirtySave(ChunkPos pos) {
        DirtySaveCallback callback = this.dirtySaveCallback;
        if (callback == null) return;

        byte[] data = callback.serializeChunk(pos);
        if (data == null) return; // chunk was clean, no save needed

        if (!writeBehindBuffer.enqueue(pos, data)) {
            LOGGER.warn("Failed to queue dirty save for chunk {} (backpressure)", pos);
        }
    }
}
