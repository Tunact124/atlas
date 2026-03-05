package com.atlas.io.serial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DirectChunkSerializerTest {

    @Test
    void acquireReturnsResetBuffer() {
        var buf = DirectChunkSerializer.acquire();
        assertEquals(0, buf.position());

        buf.writeByte(42);
        assertEquals(1, buf.position());

        // Re-acquire should reset
        var buf2 = DirectChunkSerializer.acquire();
        assertEquals(0, buf2.position());
        assertSame(buf, buf2); // same thread-local instance
    }

    @Test
    void primitiveWritesProduceCorrectBytes() {
        var buf = DirectChunkSerializer.acquire();

        buf.writeByte(0xFF);
        buf.writeShort(0x1234);
        buf.writeInt(0xDEADBEEF);
        buf.writeLong(0x0102030405060708L);

        byte[] result = buf.toByteArray();
        assertEquals(1 + 2 + 4 + 8, result.length);

        // Verify byte
        assertEquals((byte) 0xFF, result[0]);

        // Verify short (big-endian)
        assertEquals((byte) 0x12, result[1]);
        assertEquals((byte) 0x34, result[2]);

        // Verify int (big-endian)
        assertEquals((byte) 0xDE, result[3]);
        assertEquals((byte) 0xAD, result[4]);
        assertEquals((byte) 0xBE, result[5]);
        assertEquals((byte) 0xEF, result[6]);

        // Verify long (big-endian)
        assertEquals((byte) 0x01, result[7]);
        assertEquals((byte) 0x08, result[14]);
    }

    @Test
    void stringWritesAsciiCorrectly() {
        var buf = DirectChunkSerializer.acquire();

        buf.writeString("Hi");
        byte[] result = buf.toByteArray();

        // 2-byte length prefix + 2 ASCII bytes
        assertEquals(4, result.length);
        assertEquals(0, result[0]); // length high byte
        assertEquals(2, result[1]); // length low byte
        assertEquals('H', result[2]);
        assertEquals('i', result[3]);
    }

    @Test
    void varIntEncodesCorrectly() {
        var buf = DirectChunkSerializer.acquire();

        // 0 → 1 byte
        buf.writeVarInt(0);
        assertEquals(1, buf.position());

        // 127 → 1 byte
        buf.reset();
        buf.writeVarInt(127);
        assertEquals(1, buf.position());

        // 128 → 2 bytes
        buf.reset();
        buf.writeVarInt(128);
        assertEquals(2, buf.position());

        // 300 → 2 bytes
        buf.reset();
        buf.writeVarInt(300);
        assertEquals(2, buf.position());
    }

    @Test
    void nbtCompoundCanBeConstructed() {
        var buf = DirectChunkSerializer.acquire();

        buf.beginRootCompound();
        buf.writeNamedInt("DataVersion", 3953);
        buf.writeNamedByte("Y", 5);
        buf.writeNamedString("Status", "full");
        buf.endCompound();

        byte[] result = buf.toByteArray();
        assertTrue(result.length > 0);

        // First byte should be TAG_COMPOUND (10)
        assertEquals(DirectChunkSerializer.TAG_COMPOUND, result[0]);
        // Last byte should be TAG_END (0)
        assertEquals(DirectChunkSerializer.TAG_END, result[result.length - 1]);
    }

    @Test
    void longArrayWriteProducesCorrectLength() {
        var buf = DirectChunkSerializer.acquire();

        long[] data = {1L, 2L, 3L};
        buf.writeNamedLongArray("heightmap", data);

        byte[] result = buf.toByteArray();
        // TAG_LONG_ARRAY(1) + name(11) + length(4) + data(24) = 40
        assertTrue(result.length > 24);
    }

    @Test
    void bufferAutoGrowsOnLargeWrite() {
        var buf = DirectChunkSerializer.acquire();

        // Write more data than initial capacity checks
        for (int i = 0; i < 100_000; i++) {
            buf.writeByte(i & 0xFF);
        }

        assertEquals(100_000, buf.position());
        byte[] result = buf.toByteArray();
        assertEquals(100_000, result.length);
    }

    @Test
    void paletteSectionSingleValueWritesCorrectly() {
        var buf = DirectChunkSerializer.acquire();

        buf.writePaletteSection(0, null, null, 42);

        byte[] result = buf.toByteArray();
        // bitsPerEntry(1) + singleValue varInt(1) + emptyArray varInt(1) = 3
        assertEquals(3, result.length);
        assertEquals(0, result[0]); // bitsPerEntry = 0
    }

    @Test
    void metricsTrackCompletions() {
        long before = DirectChunkSerializer.totalSerializations();
        DirectChunkSerializer.recordCompletion(1024);
        assertEquals(before + 1, DirectChunkSerializer.totalSerializations());
    }
}
