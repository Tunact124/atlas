package com.atlas.memory;

import java.nio.ByteBuffer;

/**
 * Off-heap SWMR (Single-Writer, Multiple-Reader) nibble array.
 *
 * Operates directly on a ByteBuffer at a given byte offset inside a chunk's
 * off-heap buffer. Each nibble stores a 4-bit light level (0–15) for one block.
 *
 * Thread safety contract (per spec §2.3):
 *   - Writer: only the light propagation thread for this section. Plain stores.
 *   - Readers: any thread. Reads see old or new value — both are valid light levels.
 *   - Byte writes are atomic on x86/AArch64 — no torn reads possible.
 *
 * No synchronized blocks. No ReadWriteLock. No volatile.
 * Uses ByteBuffer (stable Java 21 API) — no --enable-preview required.
 */
public final class OffHeapSWMRNibbleArray {

    /** 2048 bytes = 4096 nibbles = one 16³ section */
    public static final int BYTE_SIZE = 2048;
    public static final int NIBBLE_COUNT = 4096;

    private static final int NIBBLE_MASK = 0x0F;

    private final ByteBuffer buffer;
    private final int baseOffset;

    /**
     * @param buffer     the chunk's off-heap ByteBuffer
     * @param baseOffset byte offset within the buffer where this nibble array starts
     */
    public OffHeapSWMRNibbleArray(ByteBuffer buffer, int baseOffset) {
        if (baseOffset + BYTE_SIZE > buffer.capacity()) {
            throw new IllegalArgumentException(
                    "Nibble array exceeds buffer bounds: offset=" + baseOffset
                            + ", capacity=" + buffer.capacity());
        }
        this.buffer = buffer;
        this.baseOffset = baseOffset;
    }

    /**
     * Read the light level for a block within this section.
     * Safe to call from any thread.
     *
     * @param index block index within the section (0–4095), computed as (y << 8) | (z << 4) | x
     * @return light level 0–15
     */
    public int get(int index) {
        int byteOffset = baseOffset + (index >> 1);
        int shift = (index & 1) << 2;
        int byteValue = Byte.toUnsignedInt(buffer.get(byteOffset));
        return (byteValue >> shift) & NIBBLE_MASK;
    }

    /**
     * Write the light level for a block within this section.
     * Must only be called from the owning light propagation thread.
     *
     * @param index block index within the section (0–4095)
     * @param value light level 0–15
     */
    public void set(int index, int value) {
        int byteOffset = baseOffset + (index >> 1);
        int shift = (index & 1) << 2;
        int existing = Byte.toUnsignedInt(buffer.get(byteOffset));
        int updated = (existing & ~(NIBBLE_MASK << shift)) | ((value & NIBBLE_MASK) << shift);
        buffer.put(byteOffset, (byte) updated);
    }

    /** Bulk read the entire nibble array into a heap byte array (for serialization/compression). */
    public byte[] toByteArray() {
        byte[] result = new byte[BYTE_SIZE];
        for (int i = 0; i < BYTE_SIZE; i++) {
            result[i] = buffer.get(baseOffset + i);
        }
        return result;
    }

    /** Bulk write from a heap byte array into the off-heap nibble array. */
    public void fromByteArray(byte[] data) {
        if (data.length != BYTE_SIZE) {
            throw new IllegalArgumentException("Expected " + BYTE_SIZE + " bytes, got " + data.length);
        }
        for (int i = 0; i < BYTE_SIZE; i++) {
            buffer.put(baseOffset + i, data[i]);
        }
    }

    /** Zero-fill the entire nibble array (e.g. for newly created sections). */
    public void clear() {
        for (int i = 0; i < BYTE_SIZE; i++) {
            buffer.put(baseOffset + i, (byte) 0);
        }
    }
}
