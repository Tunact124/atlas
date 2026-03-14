package com.atlas.memory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class OffHeapChunkHeader {

    public static final int HEADER_SIZE = 64;
    public static final int MAGIC = 0x41544C53;  
    public static final int FORMAT_VERSION = 1;
    public static final int MAGIC_WITH_VERSION = MAGIC | (FORMAT_VERSION << 24);

    public static final int MAX_SECTIONS = 24;

    private static final int OFF_MAGIC           = 0x00;
    private static final int OFF_SECTION_BITMASK = 0x04;
    private static final int OFF_DIRTY_BITMASK   = 0x08;
    private static final int OFF_TICK_TIER       = 0x0C;
    private static final int OFF_COMPRESSION     = 0x0D;

    public static final byte COMPRESSION_RAW  = 0;
    public static final byte COMPRESSION_RLE  = 1;
    public static final byte COMPRESSION_LZ4  = 2;
    public static final byte COMPRESSION_ZSTD = 3;

    public static final byte TIER_HOT      = 0;
    public static final byte TIER_WARM     = 1;
    public static final byte TIER_COLD     = 2;
    public static final byte TIER_ARCHIVED = 3;

    private OffHeapChunkHeader() {}

    public static void initialize(ByteBuffer chunk) {
        for (int i = 0; i < HEADER_SIZE; i++) {
            chunk.put(i, (byte) 0);
        }
        chunk.putInt(OFF_MAGIC, MAGIC_WITH_VERSION);
    }

    public static boolean isValid(ByteBuffer chunk) {
        return chunk.getInt(OFF_MAGIC) == MAGIC_WITH_VERSION;
    }

    public static int getSectionBitmask(ByteBuffer chunk) {
        return chunk.getInt(OFF_SECTION_BITMASK);
    }

    public static void setSectionBitmask(ByteBuffer chunk, int bitmask) {
        chunk.putInt(OFF_SECTION_BITMASK, bitmask);
    }

    public static boolean isSectionPresent(ByteBuffer chunk, int sectionIndex) {
        return (getSectionBitmask(chunk) & (1 << sectionIndex)) != 0;
    }

    public static void markSectionPresent(ByteBuffer chunk, int sectionIndex) {
        setSectionBitmask(chunk, getSectionBitmask(chunk) | (1 << sectionIndex));
    }

    public static void clearSectionPresent(ByteBuffer chunk, int sectionIndex) {
        setSectionBitmask(chunk, getSectionBitmask(chunk) & ~(1 << sectionIndex));
    }

    public static int getDirtyBitmask(ByteBuffer chunk) {
        return chunk.getInt(OFF_DIRTY_BITMASK);
    }

    public static void setDirtyBitmask(ByteBuffer chunk, int bitmask) {
        chunk.putInt(OFF_DIRTY_BITMASK, bitmask);
    }

    public static void markSectionDirty(ByteBuffer chunk, int sectionIndex) {
        setDirtyBitmask(chunk, getDirtyBitmask(chunk) | (1 << sectionIndex));
    }

    public static void clearAllDirty(ByteBuffer chunk) {
        setDirtyBitmask(chunk, 0);
    }

    public static boolean isSectionDirty(ByteBuffer chunk, int sectionIndex) {
        return (getDirtyBitmask(chunk) & (1 << sectionIndex)) != 0;
    }

    public static byte getTickTier(ByteBuffer chunk) {
        return chunk.get(OFF_TICK_TIER);
    }

    public static void setTickTier(ByteBuffer chunk, Tier tier) {
        chunk.put(OFF_TICK_TIER, (byte) tier.ordinal());
    }

    public static byte getCompressionTag(ByteBuffer chunk, int sectionIndex) {
        if (sectionIndex < 0 || sectionIndex >= MAX_SECTIONS) {
            throw new IllegalArgumentException("Section index out of range: " + sectionIndex);
        }
        return chunk.get(OFF_COMPRESSION + sectionIndex);
    }

    public static void setCompressionTag(ByteBuffer chunk, int sectionIndex, byte tag) {
        if (sectionIndex < 0 || sectionIndex >= MAX_SECTIONS) {
            throw new IllegalArgumentException("Section index out of range: " + sectionIndex);
        }
        chunk.put(OFF_COMPRESSION + sectionIndex, tag);
    }
}
