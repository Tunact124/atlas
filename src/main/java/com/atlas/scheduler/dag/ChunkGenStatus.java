package com.atlas.scheduler.dag;

/**
 * Sealed hierarchy representing every stage a chunk can be in.
 *
 * Compiler-checked exhaustiveness: adding a stage without updating
 * the switch in ChunkDAGScheduler results in a compile error.
 *
 * The ordinal() value defines the natural ordering of the pipeline.
 * Each stage knows its neighbor read radius for dependency calculation.
 */
public enum ChunkGenStatus {

    EMPTY(0),
    STRUCTURE_STARTS(0),
    STRUCTURE_REFERENCES(8),
    BIOMES(0),
    NOISE(0),
    SURFACE(0),
    CARVERS(0),
    FEATURES(1),
    INITIALIZE_LIGHT(0),
    LIGHT(1),
    SPAWN(0),
    FULL(0);

    private final int neighborReadRadius;

    ChunkGenStatus(int neighborReadRadius) {
        this.neighborReadRadius = neighborReadRadius;
    }

    /**
     * How many chunks around the center must be at the *previous* status
     * before this status can begin. 0 = no neighbor dependency.
     */
    public int neighborReadRadius() {
        return neighborReadRadius;
    }

    /**
     * The stage that must be complete before this one can start.
     * Returns null for EMPTY (no prerequisite).
     */
    public ChunkGenStatus prerequisite() {
        int idx = this.ordinal();
        return idx == 0 ? null : values()[idx - 1];
    }
}
