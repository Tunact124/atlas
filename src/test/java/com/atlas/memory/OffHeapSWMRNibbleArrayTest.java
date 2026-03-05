package com.atlas.memory;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

class OffHeapSWMRNibbleArrayTest {

    private static ByteBuffer allocateBuffer(int size) {
        return ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    @Test
    void getSetNibbleRoundTrip() {
        ByteBuffer seg = allocateBuffer(OffHeapSWMRNibbleArray.BYTE_SIZE);
        OffHeapSWMRNibbleArray nibbles = new OffHeapSWMRNibbleArray(seg, 0);
        nibbles.clear();

        nibbles.set(0, 15);
        nibbles.set(1, 7);
        nibbles.set(4095, 12);

        assertEquals(15, nibbles.get(0));
        assertEquals(7, nibbles.get(1));
        assertEquals(12, nibbles.get(4095));
        assertEquals(0, nibbles.get(100));
    }

    @Test
    void evenOddNibblePacking() {
        ByteBuffer seg = allocateBuffer(OffHeapSWMRNibbleArray.BYTE_SIZE);
        OffHeapSWMRNibbleArray nibbles = new OffHeapSWMRNibbleArray(seg, 0);
        nibbles.clear();

        // Even index stores in low nibble, odd in high nibble
        nibbles.set(0, 5);
        nibbles.set(1, 10);

        assertEquals(5, nibbles.get(0));
        assertEquals(10, nibbles.get(1));
    }

    @Test
    void bulkReadWrite() {
        ByteBuffer seg = allocateBuffer(OffHeapSWMRNibbleArray.BYTE_SIZE);
        OffHeapSWMRNibbleArray nibbles = new OffHeapSWMRNibbleArray(seg, 0);
        nibbles.clear();

        nibbles.set(0, 15);
        nibbles.set(100, 9);

        byte[] exported = nibbles.toByteArray();
        assertEquals(OffHeapSWMRNibbleArray.BYTE_SIZE, exported.length);

        // Write to a new buffer and verify
        ByteBuffer seg2 = allocateBuffer(OffHeapSWMRNibbleArray.BYTE_SIZE);
        OffHeapSWMRNibbleArray nibbles2 = new OffHeapSWMRNibbleArray(seg2, 0);
        nibbles2.fromByteArray(exported);

        assertEquals(15, nibbles2.get(0));
        assertEquals(9, nibbles2.get(100));
    }

    @Test
    void clearZerosAll() {
        ByteBuffer seg = allocateBuffer(OffHeapSWMRNibbleArray.BYTE_SIZE);
        OffHeapSWMRNibbleArray nibbles = new OffHeapSWMRNibbleArray(seg, 0);

        nibbles.set(0, 15);
        nibbles.set(2000, 8);
        nibbles.clear();

        assertEquals(0, nibbles.get(0));
        assertEquals(0, nibbles.get(2000));
    }

    @Test
    void offsetWithinLargerSegment() {
        int offset = 128;
        ByteBuffer seg = allocateBuffer(offset + OffHeapSWMRNibbleArray.BYTE_SIZE);
        OffHeapSWMRNibbleArray nibbles = new OffHeapSWMRNibbleArray(seg, offset);
        nibbles.clear();

        nibbles.set(42, 13);
        assertEquals(13, nibbles.get(42));
    }

    @Test
    void boundsCheckOnConstruction() {
        ByteBuffer seg = allocateBuffer(100); // too small
        assertThrows(IllegalArgumentException.class,
                () -> new OffHeapSWMRNibbleArray(seg, 0));
    }
}
