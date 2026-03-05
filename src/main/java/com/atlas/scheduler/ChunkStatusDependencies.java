package com.atlas.scheduler;

import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.Map;

public final class ChunkStatusDependencies {

    private ChunkStatusDependencies() {
    }

    public record StatusFootprint(int readRadius, int writeRadius, boolean parallelizable) {
    }

    private static final StatusFootprint DEFAULT = new StatusFootprint(0, 0, true);

    private static final Map<String, StatusFootprint> FOOTPRINTS = Map.ofEntries(
            Map.entry("empty", new StatusFootprint(0, 0, true)),
            Map.entry("structure_starts", new StatusFootprint(0, 0, true)),
            Map.entry("structure_references", new StatusFootprint(8, 0, false)),
            Map.entry("biomes", new StatusFootprint(0, 0, true)),
            Map.entry("noise", new StatusFootprint(0, 0, true)),
            Map.entry("surface", new StatusFootprint(0, 0, true)),
            Map.entry("carvers", new StatusFootprint(0, 1, false)),
            Map.entry("features", new StatusFootprint(1, 1, false)),
            Map.entry("initialize_light", new StatusFootprint(0, 0, true)),
            Map.entry("light", new StatusFootprint(1, 1, false)),
            Map.entry("spawn", new StatusFootprint(0, 0, true)),
            Map.entry("full", new StatusFootprint(0, 0, true))
    );

    public static StatusFootprint getFootprint(ChunkStatus status) {
        return FOOTPRINTS.getOrDefault(status.getName(), DEFAULT);
    }

    public static int getReadRadius(ChunkStatus status) {
        return getFootprint(status).readRadius();
    }

    public static int getWriteRadius(ChunkStatus status) {
        return getFootprint(status).writeRadius();
    }

    public static boolean isParallelizable(ChunkStatus status) {
        return getFootprint(status).parallelizable();
    }
}
