package com.atlas.generation.light;

import net.minecraft.world.level.ChunkPos;

import java.util.concurrent.atomic.AtomicBoolean;

public final class LockToken {
    private final ChunkPos pos;
    private final AtomicBoolean locked;

    public LockToken(ChunkPos pos) {
        this.pos = pos;
        this.locked = new AtomicBoolean(false);
    }

    public boolean tryAcquire() {
        return locked.compareAndSet(false, true);
    }

    public void release() {
        if (!locked.compareAndSet(true, false)) {
            throw new IllegalStateException("Attempted to release an unowned lock for chunk " + pos);
        }
    }

    public ChunkPos getPos() {
        return pos;
    }
}
