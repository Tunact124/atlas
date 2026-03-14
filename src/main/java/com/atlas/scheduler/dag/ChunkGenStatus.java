package com.atlas.scheduler.dag;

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

    public int neighborReadRadius() {
        return neighborReadRadius;
    }

    public ChunkGenStatus prerequisite() {
        int idx = this.ordinal();
        return idx == 0 ? null : values()[idx - 1];
    }
}
