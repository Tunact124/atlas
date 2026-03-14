package com.atlas.scheduler.wavefront;

public final class WavefrontBuilder {

    private WavefrontBuilder() {}

    public static int[][] computeRingPositions(int centerX, int centerZ, int ring) {
        if (ring < 0) {
            throw new IllegalArgumentException("Ring must be non-negative: " + ring);
        }

        if (ring == 0) {
            return new int[][]{{centerX, centerZ}};
        }

        int perimeterSize = 8 * ring;
        int[][] positions = new int[perimeterSize][2];
        int idx = 0;

        for (int dx = -ring; dx <= ring; dx++) {
            positions[idx][0] = centerX + dx;
            positions[idx][1] = centerZ - ring;
            idx++;
        }

        for (int dz = -ring + 1; dz <= ring; dz++) {
            positions[idx][0] = centerX + ring;
            positions[idx][1] = centerZ + dz;
            idx++;
        }

        for (int dx = ring - 1; dx >= -ring; dx--) {
            positions[idx][0] = centerX + dx;
            positions[idx][1] = centerZ + ring;
            idx++;
        }

        for (int dz = ring - 1; dz >= -ring + 1; dz--) {
            positions[idx][0] = centerX - ring;
            positions[idx][1] = centerZ + dz;
            idx++;
        }

        return positions;
    }

    public static int totalChunksInRadius(int radius) {
        int side = 2 * radius + 1;
        return side * side;
    }

    public static int chunksInRing(int ring) {
        return ring == 0 ? 1 : 8 * ring;
    }
}
