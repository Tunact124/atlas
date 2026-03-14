package com.atlas.generation.concurrent;

import net.minecraft.server.level.ChunkHolder;

import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.BiConsumer;

public final class LockFreeChunkMap {

    private static final int REGION_SIZE = 64;  
    private static final int MASK = REGION_SIZE - 1;

    @SuppressWarnings("unchecked")
    private final AtomicReferenceArray<ChunkHolder> slots =
            new AtomicReferenceArray<>(REGION_SIZE * REGION_SIZE);

    public LockFreeChunkMap() {
    }

    private static int index(int chunkX, int chunkZ) {
        return (chunkX & MASK) + ((chunkZ & MASK) << 6);
    }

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
             
        }
    }

    public ChunkHolder get(int chunkX, int chunkZ) {
        return slots.get(index(chunkX, chunkZ));
    }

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
             
        }
    }

    public boolean replace(int chunkX, int chunkZ, ChunkHolder oldHolder, ChunkHolder newHolder) {
        int idx = index(chunkX, chunkZ);
        return slots.compareAndSet(idx, oldHolder, newHolder);
    }

    public void forEach(BiConsumer<Integer, ChunkHolder> action) {
        for (int i = 0; i < slots.length(); i++) {
            ChunkHolder h = slots.get(i);
            if (h != null) {
                action.accept(i, h);
            }
        }
    }
    
    public void clear() {
        for (int i = 0; i < slots.length(); i++) {
            slots.set(i, null);
        }
    }
}
