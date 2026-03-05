package com.atlas.generation.concurrent;

import net.minecraft.server.level.ChunkHolder;

import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.BiConsumer;

/**
 * A lock-free spatial segment of the chunk map, replacing synchronized maps
 * during concurrent chunk generation.
 *
 * Each region segment covers 64x64 chunks (1024x1024 blocks).
 * Uses an AtomicReferenceArray for lock-free CAS insertions and zero-cost reads.
 *
 * This completely eliminates the global ChunkMap lock contention during the heavy
 * generation phases when workers constantly poll chunk neighbors.
 */
public final class LockFreeChunkMap {

    private static final int REGION_SIZE = 64; // Must be power of 2
    private static final int MASK = REGION_SIZE - 1;

    // Flat array of 4,096 slots
    @SuppressWarnings("unchecked")
    private final AtomicReferenceArray<ChunkHolder> slots =
            new AtomicReferenceArray<>(REGION_SIZE * REGION_SIZE);

    public LockFreeChunkMap() {
    }

    /**
     * Compute a 1D index into the 64x64 flat array.
     */
    private static int index(int chunkX, int chunkZ) {
        return (chunkX & MASK) + ((chunkZ & MASK) << 6);
    }

    /**
     * Insert a ChunkHolder lock-free.
     * Uses CAS loop to guarantee isolation without locking.
     *
     * @return The existing holder if one was already present, or the newly inserted holder.
     */
    public ChunkHolder putIfAbsent(int chunkX, int chunkZ, ChunkHolder holder) {
        int idx = index(chunkX, chunkZ);
        while (true) {
            ChunkHolder existing = slots.get(idx);
            if (existing != null) {
                return existing;
            }
            if (slots.compareAndSet(idx, null, holder)) {
                return holder;
            }
            // CAS failed — another thread inserted simultaneously, loop and retry
        }
    }

    /**
     * Lock-free read. Zero synchronization overhead.
     * The hottest path during chunk generation dependency checks.
     */
    public ChunkHolder get(int chunkX, int chunkZ) {
        return slots.get(index(chunkX, chunkZ));
    }

    /**
     * Remove a ChunkHolder lock-free.
     * Used during chunk unload.
     *
     * @return The removed holder, or null if it didn't exist.
     */
    public ChunkHolder remove(int chunkX, int chunkZ) {
        int idx = index(chunkX, chunkZ);
        while (true) {
            ChunkHolder existing = slots.get(idx);
            if (existing == null) {
                return null;
            }
            if (slots.compareAndSet(idx, existing, null)) {
                return existing;
            }
            // CAS failed, loop and retry
        }
    }

    /**
     * Replaces the old entry with a new one lock-free.
     *
     * @return true if successfully replaced, false if the old entry did not match
     */
    public boolean replace(int chunkX, int chunkZ, ChunkHolder oldHolder, ChunkHolder newHolder) {
        int idx = index(chunkX, chunkZ);
        return slots.compareAndSet(idx, oldHolder, newHolder);
    }

    /**
     * Snapshot-free iteration.
     * Safe to call concurrently with Puts/Removes, though iteration is eventually consistent.
     */
    public void forEach(BiConsumer<Integer, ChunkHolder> action) {
        for (int i = 0; i < slots.length(); i++) {
            ChunkHolder h = slots.get(i);
            if (h != null) {
                action.accept(i, h);
            }
        }
    }
    
    /**
     * Clears all entries by nullifying the slots.
     */
    public void clear() {
        for (int i = 0; i < slots.length(); i++) {
            slots.set(i, null);
        }
    }
}
