package com.atlas.generation.noise;

public final class NoiseTile {

    public static final int TILE_SIZE = 64;
     
    public static final int MARGIN = 4;
     
    public static final int FULL_SIZE = TILE_SIZE + MARGIN * 2;  

    public static final int HEIGHT_SAMPLES = 96;

    private final int tileX;
    private final int tileZ;

    private final float[] temperatureField;
    private final float[] humidityField;
    private final float[] erosionField;
    private final float[] continentalnessField;
    private final float[] peaksValleysField;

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

    public float density(int localX, int heightSample, int localZ) {
        return densityField[index3D(localX + MARGIN, heightSample, localZ + MARGIN)];
    }

    public int tileX() { return tileX; }
    public int tileZ() { return tileZ; }
    public long creationTimeNanos() { return creationTimeNanos; }

    public long memoryBytes() {
        long area2D = (long) FULL_SIZE * FULL_SIZE;
        long vol3D = (long) FULL_SIZE * HEIGHT_SAMPLES * FULL_SIZE;
        return (area2D * 5 + vol3D) * Float.BYTES;
    }

    private static int index2D(int x, int z) {
        return z * FULL_SIZE + x;
    }

    private static int index3D(int x, int y, int z) {
        return (y * FULL_SIZE + z) * FULL_SIZE + x;
    }
}
