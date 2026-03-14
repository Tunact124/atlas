package com.atlas.tick;

public enum TickTier {

    FULL(1),

    REDUCED(8),

    MINIMAL(20),

    NONE(0);

    private final int interval;

    TickTier(int interval) {
        this.interval = interval;
    }

    public int interval() {
        return interval;
    }

    public boolean shouldTick(long serverTick) {
        if (this == NONE) return false;
        if (this == FULL) return true;
        return (serverTick % interval) == 0;
    }

    public boolean isHigherThan(TickTier other) {
        if (this == NONE) return false;
        if (other == NONE) return true;
        return this.interval < other.interval;
    }
}
