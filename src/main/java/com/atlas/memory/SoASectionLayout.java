package com.atlas.memory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class SoASectionLayout {

    public static final int SECTION_VOLUME = 16 * 16 * 16;
    public static final int MAGIC = 0x41544C53;
    public static final int SIMD_ALIGNMENT = 64;

    /**
     * The 64-byte chunk header precedes all section data in a full chunk segment.
     * Matches OffHeapChunkHeader.HEADER_SIZE.
     */
    public static final int CHUNK_HEADER_SIZE = 64;

    private static final int MAGIC_OFFSET = 0;
    private static final int SECTION_Y_OFFSET = 4;
    private static final int PALETTE_SIZE_OFFSET = 6;
    private static final int PALETTE_ENTRIES_OFFSET = 8;

    private static final int BLOCK_LIGHT_SIZE = 2048;
    private static final int SKY_LIGHT_SIZE = 2048;
    private static final int BIOME_PALETTE_SIZE = 64;
    private static final int BIOME_INDICES_SIZE = 64;
    private static final int CRC_SIZE = 4;

    private SoASectionLayout() {
    }

    public static int computeSegmentSize(int paletteSize) {
        int bitsPerEntry = ceilLog2(paletteSize);
        if (bitsPerEntry < 1) bitsPerEntry = 1;
        int packedIndicesBytes = ceilDiv(SECTION_VOLUME * bitsPerEntry, 8);
        packedIndicesBytes = alignUp(packedIndicesBytes, SIMD_ALIGNMENT);

        return PALETTE_ENTRIES_OFFSET
                + (paletteSize * 4)
                + packedIndicesBytes
                + BLOCK_LIGHT_SIZE
                + SKY_LIGHT_SIZE
                + BIOME_PALETTE_SIZE
                + BIOME_INDICES_SIZE
                + CRC_SIZE;
    }

    public static void writeHeader(ByteBuffer seg, short sectionY, short paletteSize) {
        seg.putInt(MAGIC_OFFSET, MAGIC);
        seg.putShort(SECTION_Y_OFFSET, sectionY);
        seg.putShort(PALETTE_SIZE_OFFSET, paletteSize);
    }

    public static int readMagic(ByteBuffer seg) {
        return seg.getInt(MAGIC_OFFSET);
    }

    public static short readSectionY(ByteBuffer seg) {
        return seg.getShort(SECTION_Y_OFFSET);
    }

    public static short readPaletteSize(ByteBuffer seg) {
        return seg.getShort(PALETTE_SIZE_OFFSET);
    }

    public static void writePaletteEntry(ByteBuffer seg, int index, int blockStateId) {
        int offset = PALETTE_ENTRIES_OFFSET + (index * 4);
        seg.putInt(offset, blockStateId);
    }

    public static int readPaletteEntry(ByteBuffer seg, int index) {
        int offset = PALETTE_ENTRIES_OFFSET + (index * 4);
        return seg.getInt(offset);
    }

    public static long packedIndicesOffset(int paletteSize) {
        return PALETTE_ENTRIES_OFFSET + ((long) paletteSize * 4);
    }

    public static int bitsPerEntry(int paletteSize) {
        int bits = ceilLog2(paletteSize);
        return Math.max(bits, 1);
    }

    public static void writePackedIndex(ByteBuffer seg, int paletteSize, int blockIndex, int paletteId) {
        int bits = bitsPerEntry(paletteSize);
        long baseOffset = packedIndicesOffset(paletteSize);
        long bitPosition = (long) blockIndex * bits;
        int bytePos = (int) (baseOffset + (bitPosition / 8));
        int bitOffset = (int) (bitPosition % 8);

        int mask = (1 << bits) - 1;
        int existing = Byte.toUnsignedInt(seg.get(bytePos));
        if (bitOffset + bits > 8 && bytePos + 1 < seg.capacity()) {
            int nextByte = Byte.toUnsignedInt(seg.get(bytePos + 1));
            int combined = existing | (nextByte << 8);
            combined = (combined & ~(mask << bitOffset)) | ((paletteId & mask) << bitOffset);
            seg.put(bytePos, (byte) (combined & 0xFF));
            seg.put(bytePos + 1, (byte) ((combined >> 8) & 0xFF));
        } else {
            existing = (existing & ~(mask << bitOffset)) | ((paletteId & mask) << bitOffset);
            seg.put(bytePos, (byte) (existing & 0xFF));
        }
    }

    public static int readPackedIndex(ByteBuffer seg, int paletteSize, int blockIndex) {
        int bits = bitsPerEntry(paletteSize);
        long baseOffset = packedIndicesOffset(paletteSize);
        long bitPosition = (long) blockIndex * bits;
        int bytePos = (int) (baseOffset + (bitPosition / 8));
        int bitOffset = (int) (bitPosition % 8);

        int mask = (1 << bits) - 1;
        int value = Byte.toUnsignedInt(seg.get(bytePos));
        if (bitOffset + bits > 8 && bytePos + 1 < seg.capacity()) {
            int nextByte = Byte.toUnsignedInt(seg.get(bytePos + 1));
            value |= (nextByte << 8);
        }
        return (value >> bitOffset) & mask;
    }

    public static long blockLightOffset(int paletteSize) {
        int bits = bitsPerEntry(paletteSize);
        int packedBytes = ceilDiv(SECTION_VOLUME * bits, 8);
        packedBytes = alignUp(packedBytes, SIMD_ALIGNMENT);
        return packedIndicesOffset(paletteSize) + packedBytes;
    }

    public static long skyLightOffset(int paletteSize) {
        return blockLightOffset(paletteSize) + BLOCK_LIGHT_SIZE;
    }

    public static long biomePaletteOffset(int paletteSize) {
        return skyLightOffset(paletteSize) + SKY_LIGHT_SIZE;
    }

    public static long biomeIndicesOffset(int paletteSize) {
        return biomePaletteOffset(paletteSize) + BIOME_PALETTE_SIZE;
    }

    public static long crcOffset(int paletteSize) {
        return biomeIndicesOffset(paletteSize) + BIOME_INDICES_SIZE;
    }

    public static int blockIndex(int x, int y, int z) {
        return (y << 8) | (z << 4) | x;
    }

    static int ceilLog2(int value) {
        if (value <= 1) return 0;
        return 32 - Integer.numberOfLeadingZeros(value - 1);
    }

    static int ceilDiv(int a, int b) {
        return (a + b - 1) / b;
    }

    static int alignUp(int value, int alignment) {
        return (value + alignment - 1) & ~(alignment - 1);
    }
}
