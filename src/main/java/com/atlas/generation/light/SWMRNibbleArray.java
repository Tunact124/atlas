package com.atlas.generation.light;

public final class SWMRNibbleArray {
    private static final int BYTES_PER_CHUNK_SECTION = 2048;

    private volatile byte[] storageVisible;
    private final byte[] storageUpdating;

    public SWMRNibbleArray() {
        this.storageVisible = new byte[BYTES_PER_CHUNK_SECTION];
        this.storageUpdating = new byte[BYTES_PER_CHUNK_SECTION];
    }

    public SWMRNibbleArray(byte[] existingData) {
        if (existingData.length != BYTES_PER_CHUNK_SECTION) {
            throw new IllegalArgumentException("Invalid light data array size: " + existingData.length);
        }
        this.storageVisible = existingData.clone();
        this.storageUpdating = existingData.clone();
    }

    public int getVisible(int index) {
        return getNibble(this.storageVisible, index);
    }

    public void setUpdating(int index, int value) {
        setNibble(this.storageUpdating, index, value);
    }

    public void updateVisible() {
        this.storageVisible = this.storageUpdating.clone();
    }

    private static int getNibble(byte[] array, int index) {
        int byteIndex = index >> 1;
        int shift = (index & 1) << 2;
        return (array[byteIndex] >> shift) & 15;
    }

    private static void setNibble(byte[] array, int index, int value) {
        int byteIndex = index >> 1;
        int shift = (index & 1) << 2;
        array[byteIndex] = (byte) ((array[byteIndex] & ~(15 << shift)) | ((value & 15) << shift));
    }
}
