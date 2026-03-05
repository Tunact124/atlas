package com.atlas.scheduler.wavefront;

/**
 * Computes chunk positions for concentric ring wavefronts.
 *
 * Ring 0: 1 chunk  (center)
 * Ring 1: 8 chunks (surrounding square border)
 * Ring 2: 16 chunks
 * Ring N: 8×N chunks (perimeter of a (2N+1)×(2N+1) square)
 *
 * Total chunks through ring R = (2R+1)²
 */
public final class WavefrontBuilder {

    private WavefrontBuilder() {}

    /**
     * Compute all chunk positions in ring N around (centerX, centerZ).
     *
     * Ring 0 = just the center.
     * Ring N = the border of the (2N+1)×(2N+1) square.
     *
     * @return array of [chunkX, chunkZ] pairs
     */
    public static int[][] computeRingPositions(int centerX, int centerZ, int ring) {
        if (ring < 0) {
            throw new IllegalArgumentException("Ring must be non-negative: " + ring);
        }

        if (ring == 0) {
            return new int[][]{{centerX, centerZ}};
        }

        // Perimeter of a (2N+1)×(2N+1) square = 8×N
        int perimeterSize = 8 * ring;
        int[][] positions = new int[perimeterSize][2];
        int idx = 0;

        // Top edge: x from -ring to +ring, z = -ring
        for (int dx = -ring; dx <= ring; dx++) {
            positions[idx][0] = centerX + dx;
            positions[idx][1] = centerZ - ring;
            idx++;
        }

        // Right edge: x = +ring, z from -ring+1 to +ring
        for (int dz = -ring + 1; dz <= ring; dz++) {
            positions[idx][0] = centerX + ring;
            positions[idx][1] = centerZ + dz;
            idx++;
        }

        // Bottom edge: x from +ring-1 to -ring, z = +ring
        for (int dx = ring - 1; dx >= -ring; dx--) {
            positions[idx][0] = centerX + dx;
            positions[idx][1] = centerZ + ring;
            idx++;
        }

        // Left edge: x = -ring, z from +ring-1 to -ring+1
        for (int dz = ring - 1; dz >= -ring + 1; dz--) {
            positions[idx][0] = centerX - ring;
            positions[idx][1] = centerZ + dz;
            idx++;
        }

        return positions;
    }

    /**
     * Compute the total number of chunks encompassed by rings 0..radius.
     */
    public static int totalChunksInRadius(int radius) {
        int side = 2 * radius + 1;
        return side * side;
    }

    /**
     * Compute the number of chunks in exactly ring N.
     */
    public static int chunksInRing(int ring) {
        return ring == 0 ? 1 : 8 * ring;
    }
}
