package com.atlas.memory;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

class OffHeapChunkHeaderTest {

    private static ByteBuffer allocateBuffer(int size) {
        return ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    @Test
    void initializeWritesMagicAndZerosFill() {
        ByteBuffer seg = allocateBuffer(256);
        OffHeapChunkHeader.initialize(seg);

        assertTrue(OffHeapChunkHeader.isValid(seg));
        assertEquals(0, OffHeapChunkHeader.getSectionBitmask(seg));
        assertEquals(0, OffHeapChunkHeader.getDirtyBitmask(seg));
        assertEquals(0, OffHeapChunkHeader.getTickTier(seg));
    }

    @Test
    void sectionBitmaskRoundTrip() {
        ByteBuffer seg = allocateBuffer(256);
        OffHeapChunkHeader.initialize(seg);

        OffHeapChunkHeader.markSectionPresent(seg, 0);
        OffHeapChunkHeader.markSectionPresent(seg, 5);
        OffHeapChunkHeader.markSectionPresent(seg, 23);

        assertTrue(OffHeapChunkHeader.isSectionPresent(seg, 0));
        assertTrue(OffHeapChunkHeader.isSectionPresent(seg, 5));
        assertTrue(OffHeapChunkHeader.isSectionPresent(seg, 23));
        assertFalse(OffHeapChunkHeader.isSectionPresent(seg, 1));

        OffHeapChunkHeader.clearSectionPresent(seg, 5);
        assertFalse(OffHeapChunkHeader.isSectionPresent(seg, 5));
    }

    @Test
    void dirtyBitmaskRoundTrip() {
        ByteBuffer seg = allocateBuffer(256);
        OffHeapChunkHeader.initialize(seg);

        OffHeapChunkHeader.markSectionDirty(seg, 3);
        assertTrue(OffHeapChunkHeader.isSectionDirty(seg, 3));
        assertFalse(OffHeapChunkHeader.isSectionDirty(seg, 4));

        OffHeapChunkHeader.clearAllDirty(seg);
        assertFalse(OffHeapChunkHeader.isSectionDirty(seg, 3));
    }

    @Test
    void tickTierRoundTrip() {
        ByteBuffer seg = allocateBuffer(256);
        OffHeapChunkHeader.initialize(seg);

        OffHeapChunkHeader.setTickTier(seg, Tier.WARM);
        assertEquals(OffHeapChunkHeader.TIER_WARM, OffHeapChunkHeader.getTickTier(seg));

        OffHeapChunkHeader.setTickTier(seg, Tier.COLD);
        assertEquals(OffHeapChunkHeader.TIER_COLD, OffHeapChunkHeader.getTickTier(seg));
    }

    @Test
    void compressionTagRoundTrip() {
        ByteBuffer seg = allocateBuffer(256);
        OffHeapChunkHeader.initialize(seg);

        OffHeapChunkHeader.setCompressionTag(seg, 0, OffHeapChunkHeader.COMPRESSION_RLE);
        OffHeapChunkHeader.setCompressionTag(seg, 23, OffHeapChunkHeader.COMPRESSION_ZSTD);

        assertEquals(OffHeapChunkHeader.COMPRESSION_RLE, OffHeapChunkHeader.getCompressionTag(seg, 0));
        assertEquals(OffHeapChunkHeader.COMPRESSION_RAW, OffHeapChunkHeader.getCompressionTag(seg, 1));
        assertEquals(OffHeapChunkHeader.COMPRESSION_ZSTD, OffHeapChunkHeader.getCompressionTag(seg, 23));
    }

    @Test
    void compressionTagBoundsCheck() {
        ByteBuffer seg = allocateBuffer(256);
        OffHeapChunkHeader.initialize(seg);

        assertThrows(IllegalArgumentException.class,
                () -> OffHeapChunkHeader.getCompressionTag(seg, -1));
        assertThrows(IllegalArgumentException.class,
                () -> OffHeapChunkHeader.getCompressionTag(seg, 24));
    }

    @Test
    void headerSizeIs64Bytes() {
        assertEquals(64, OffHeapChunkHeader.HEADER_SIZE);
    }
}
