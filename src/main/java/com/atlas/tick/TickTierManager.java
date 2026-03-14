package com.atlas.tick;

import com.atlas.io.WriteBehindBuffer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public final class TickTierManager {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/TickTier");

    private final TickTierClassifier classifier;
    private final CatchUpTickExecutor catchUpExecutor;
    private final WriteBehindBuffer writeBehindBuffer;

    private final ConcurrentHashMap<Long, TickTier> chunkTiers = new ConcurrentHashMap<>();

    @FunctionalInterface
    public interface DirtySaveCallback {
         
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

    public void trackChunk(ChunkPos pos) {
        chunkTiers.putIfAbsent(pos.toLong(), TickTier.FULL);
    }

    public void untrackChunk(ChunkPos pos) {
        long key = pos.toLong();
        chunkTiers.remove(key);
        catchUpExecutor.cancel(key);
    }

    public TickTier getTier(ChunkPos pos) {
        return chunkTiers.getOrDefault(pos.toLong(), TickTier.NONE);
    }

    public boolean shouldTick(ChunkPos pos, long serverTick) {
        return getTier(pos).shouldTick(serverTick);
    }

    public int trackedChunkCount() {
        return chunkTiers.size();
    }

    public int[] getTierDistribution() {
        int[] counts = new int[4];
        chunkTiers.values().forEach(tier -> counts[tier.ordinal()]++);
        return counts;
    }

    private void handleTransition(ChunkPos pos, long packedPos, TickTier oldTier, TickTier newTier) {
         
        if (newTier.isHigherThan(oldTier)) {
            catchUpExecutor.onPromotion(packedPos, oldTier, newTier);
            LOGGER.debug("Chunk {} promoted: {} → {}", pos, oldTier, newTier);
        }

        if (newTier == TickTier.NONE && oldTier != TickTier.NONE) {
            queueDirtySave(pos);
            LOGGER.debug("Chunk {} demoted to NONE — dirty save queued", pos);
        }
    }

    private void queueDirtySave(ChunkPos pos) {
        DirtySaveCallback callback = this.dirtySaveCallback;
        if (callback == null) return;

        byte[] data = callback.serializeChunk(pos);
        if (data == null) return;  

        if (!writeBehindBuffer.enqueue(pos, data)) {
            LOGGER.warn("Failed to queue dirty save for chunk {} (backpressure)", pos);
        }
    }
}
