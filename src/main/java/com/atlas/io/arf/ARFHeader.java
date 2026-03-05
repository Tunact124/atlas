package com.atlas.io.arf;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * ARF (Atlas Region Format) file header layout.
 *
 * Uses ByteBuffer (stable Java 21 API) — no --enable-preview required.
 */
public final class ARFHeader {

    public static final long MAGIC = 0x41544C5352474E00L;
    public static final int VERSION = 1;

    public static final int HEADER_SIZE = 0x20;
    public static final int OFFSET_TABLE_ENTRIES = 1024;
    public static final int OFFSET_TABLE_ENTRY_SIZE = 8;
    public static final int OFFSET_TABLE_SIZE = OFFSET_TABLE_ENTRIES * OFFSET_TABLE_ENTRY_SIZE;
    public static final int DATA_START = HEADER_SIZE + OFFSET_TABLE_SIZE;

    public static final int MAGIC_OFFSET = 0x0000;
    public static final int VERSION_OFFSET = 0x0008;
    public static final int REGION_X_OFFSET = 0x000C;
    public static final int REGION_Z_OFFSET = 0x0010;
    public static final int CHUNK_COUNT_OFFSET = 0x0014;
    public static final int DICT_ID_OFFSET = 0x0018;
    public static final int CHECKSUM_OFFSET = 0x001C;

    private ARFHeader() {
    }

    public static void writeHeader(ByteBuffer seg, int regionX, int regionZ,
                                   int chunkCount, short dictId) {
        seg.putLong(MAGIC_OFFSET, MAGIC);
        seg.putInt(VERSION_OFFSET, VERSION);
        seg.putInt(REGION_X_OFFSET, regionX);
        seg.putInt(REGION_Z_OFFSET, regionZ);
        seg.putInt(CHUNK_COUNT_OFFSET, chunkCount);
        seg.putShort(DICT_ID_OFFSET, dictId);
    }

    public static long readMagic(ByteBuffer seg) {
        return seg.getLong(MAGIC_OFFSET);
    }

    public static int readVersion(ByteBuffer seg) {
        return seg.getInt(VERSION_OFFSET);
    }

    public static int readRegionX(ByteBuffer seg) {
        return seg.getInt(REGION_X_OFFSET);
    }

    public static int readRegionZ(ByteBuffer seg) {
        return seg.getInt(REGION_Z_OFFSET);
    }

    public static int readChunkCount(ByteBuffer seg) {
        return seg.getInt(CHUNK_COUNT_OFFSET);
    }

    public static int chunkSlotIndex(int localX, int localZ) {
        return (localX & 31) + (localZ & 31) * 32;
    }

    public static int offsetTableEntryOffset(int slotIndex) {
        return HEADER_SIZE + slotIndex * OFFSET_TABLE_ENTRY_SIZE;
    }

    public static void writeChunkOffset(ByteBuffer seg, int slotIndex, long dataOffset, int dataSize) {
        long packed = (dataOffset & 0xFF_FFFF_FFFFL) | ((long) (dataSize & 0xFF_FFFF) << 40);
        int tableOffset = offsetTableEntryOffset(slotIndex);
        seg.putLong(tableOffset, packed);
    }

    public static long readChunkDataOffset(ByteBuffer seg, int slotIndex) {
        int tableOffset = offsetTableEntryOffset(slotIndex);
        long packed = seg.getLong(tableOffset);
        return packed & 0xFF_FFFF_FFFFL;
    }

    public static int readChunkDataSize(ByteBuffer seg, int slotIndex) {
        int tableOffset = offsetTableEntryOffset(slotIndex);
        long packed = seg.getLong(tableOffset);
        return (int) ((packed >> 40) & 0xFF_FFFF);
    }
}
