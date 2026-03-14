package com.atlas.memory;

import java.nio.ByteBuffer;

public final class OffHeapSWMRNibbleArray {

    public static final int BYTE_SIZE = 2048;
    public static final int NIBBLE_COUNT = 4096;

    private static final int NIBBLE_MASK = 0x0F;

    private final ByteBuffer buffer;
    private final int baseOffset;

    public OffHeapSWMRNibbleArray(ByteBuffer buffer, int baseOffset) {
        if (baseOffset + BYTE_SIZE > buffer.capacity()) {
            throw new IllegalArgumentException(
                    "Nibble array exceeds buffer bounds: offset=" + baseOffset
                            + ", capacity=" + buffer.capacity());
        }
        this.buffer = buffer;
        this.baseOffset = baseOffset;
    }

    public int get(int index) {
        int byteOffset = baseOffset + (index >> 1);
        int shift = (index & 1) << 2;
        int byteValue = Byte.toUnsignedInt(buffer.get(byteOffset));
        return (byteValue >> shift) & NIBBLE_MASK;
    }

    public void set(int index, int value) {
        int byteOffset = baseOffset + (index >> 1);
        int shift = (index & 1) << 2;
        int existing = Byte.toUnsignedInt(buffer.get(byteOffset));
        int updated = (existing & ~(NIBBLE_MASK << shift)) | ((value & NIBBLE_MASK) << shift);
        buffer.put(byteOffset, (byte) updated);
    }

    public byte[] toByteArray() {
        byte[] result = new byte[BYTE_SIZE];
        for (int i = 0; i < BYTE_SIZE; i++) {
            result[i] = buffer.get(baseOffset + i);
        }
        return result;
    }

    public void fromByteArray(byte[] data) {
        if (data.length != BYTE_SIZE) {
            throw new IllegalArgumentException("Expected " + BYTE_SIZE + " bytes, got " + data.length);
        }
        for (int i = 0; i < BYTE_SIZE; i++) {
            buffer.put(baseOffset + i, data[i]);
        }
    }

    public void clear() {
        for (int i = 0; i < BYTE_SIZE; i++) {
            buffer.put(baseOffset + i, (byte) 0);
        }
    }
}
