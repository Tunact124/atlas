package com.atlas.tick;

/**
 * Tiered tick rates per spec §6.1.
 *
 * Chunks further from players tick less frequently. When a chunk transitions
 * to NONE, it must be immediately flushed to disk (dirty save) to prevent
 * data loss on crash.
 */
public enum TickTier {

    /** Every tick (50ms). All block ticks, random ticks, entity ticks, redstone, fluid. */
    FULL(1),

    /** Every 8th tick (400ms). Random ticks only (crop growth, grass spread). */
    REDUCED(8),

    /** Every 20th tick (1s). Scheduled block ticks only (pending redstone, fluids). */
    MINIMAL(20),

    /** Never ticked server-side. Render-only for no-tick view distance. */
    NONE(0);

    private final int interval;

    TickTier(int interval) {
        this.interval = interval;
    }

    /** Tick interval. 0 means never. 1 means every tick. */
    public int interval() {
        return interval;
    }

    /** Whether this tier should tick at the given server tick count. */
    public boolean shouldTick(long serverTick) {
        if (this == NONE) return false;
        if (this == FULL) return true;
        return (serverTick % interval) == 0;
    }

    /** Whether this is a higher-frequency tier than the other. */
    public boolean isHigherThan(TickTier other) {
        if (this == NONE) return false;
        if (other == NONE) return true;
        return this.interval < other.interval;
    }
}
