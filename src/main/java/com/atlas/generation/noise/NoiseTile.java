package com.atlas.generation.noise;

/**
 * Pre-sampled noise data for a 4×4 chunk tile (64×64 blocks).
 *
 * Each tile stores all noise fields needed for terrain generation with
 * blending margins built into tile boundaries. A single tile feeds up
 * to 16 chunks with zero redundant noise computation.
 *
 * Immutable once constructed — safe for concurrent read access.
 */
public final class NoiseTile {

    /** Tile dimensions in blocks */
    public static final int TILE_SIZE = 64;
    /** Blending margin in blocks (4-block biome grid overlap) */
    public static final int MARGIN = 4;
    /** Total width/height including margins */
    public static final int FULL_SIZE = TILE_SIZE + MARGIN * 2; // 72

    /** Maximum height sections (384 blocks / 4-block density grid = 96 samples) */
    public static final int HEIGHT_SAMPLES = 96;

    private final int tileX;
    private final int tileZ;

    // 2D fields: FULL_SIZE × FULL_SIZE
    private final float[] temperatureField;
    private final float[] humidityField;
    private final float[] erosionField;
    private final float[] continentalnessField;
    private final float[] peaksValleysField;

    // 3D field: FULL_SIZE × HEIGHT_SAMPLES × FULL_SIZE
    private final float[] densityField;

    private final long creationTimeNanos;

    public NoiseTile(int tileX, int tileZ,
                     float[] temperatureField,
                     float[] humidityField,
                     float[] erosionField,
                     float[] continentalnessField,
                     float[] peaksValleysField,
                     float[] densityField) {
        this.tileX = tileX;
        this.tileZ = tileZ;
        this.temperatureField = temperatureField;
        this.humidityField = humidityField;
        this.erosionField = erosionField;
        this.continentalnessField = continentalnessField;
        this.peaksValleysField = peaksValleysField;
        this.densityField = densityField;
        this.creationTimeNanos = System.nanoTime();
    }

    // ---- 2D field access (local coords within tile + margin) ----

    public float temperature(int localX, int localZ) {
        return temperatureField[index2D(localX + MARGIN, localZ + MARGIN)];
    }

    public float humidity(int localX, int localZ) {
        return humidityField[index2D(localX + MARGIN, localZ + MARGIN)];
    }

    public float erosion(int localX, int localZ) {
        return erosionField[index2D(localX + MARGIN, localZ + MARGIN)];
    }

    public float continentalness(int localX, int localZ) {
        return continentalnessField[index2D(localX + MARGIN, localZ + MARGIN)];
    }

    public float peaksValleys(int localX, int localZ) {
        return peaksValleysField[index2D(localX + MARGIN, localZ + MARGIN)];
    }

    // ---- 3D density access ----

    public float density(int localX, int heightSample, int localZ) {
        return densityField[index3D(localX + MARGIN, heightSample, localZ + MARGIN)];
    }

    // ---- Tile metadata ----

    public int tileX() { return tileX; }
    public int tileZ() { return tileZ; }
    public long creationTimeNanos() { return creationTimeNanos; }

    /** Approximate memory footprint in bytes */
    public long memoryBytes() {
        long area2D = (long) FULL_SIZE * FULL_SIZE;
        long vol3D = (long) FULL_SIZE * HEIGHT_SAMPLES * FULL_SIZE;
        return (area2D * 5 + vol3D) * Float.BYTES;
    }

    // ---- Index computation ----

    private static int index2D(int x, int z) {
        return z * FULL_SIZE + x;
    }

    private static int index3D(int x, int y, int z) {
        return (y * FULL_SIZE + z) * FULL_SIZE + x;
    }
}
