package com.atlas.scheduler;

public enum ChunkPriority {

    CRITICAL,
    HIGH,
    NORMAL,
    BACKGROUND,
    IDLE;

    public boolean isAtLeast(ChunkPriority other) {
        return this.ordinal() <= other.ordinal();
    }

    public boolean isHigherThan(ChunkPriority other) {
        return this.ordinal() < other.ordinal();
    }
}
