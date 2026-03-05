package com.atlas.memory.compression;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class RleCodecTest {

    private final RleCodec codec = RleCodec.INSTANCE;

    @Test
    void allZerosRoundTrip() {
        byte[] raw = new byte[4096];
        byte[] compressed = codec.compress(raw);
        byte[] decompressed = codec.decompress(compressed, raw.length);

        assertArrayEquals(raw, decompressed);
        // All-zeros should compress very well
        assertTrue(compressed.length < raw.length / 2,
                "All-zero data should compress significantly, got " + compressed.length);
    }

    @Test
    void allSameNonZeroRoundTrip() {
        byte[] raw = new byte[4096];
        Arrays.fill(raw, (byte) 0x42);
        byte[] compressed = codec.compress(raw);
        byte[] decompressed = codec.decompress(compressed, raw.length);

        assertArrayEquals(raw, decompressed);
    }

    @Test
    void mixedDataRoundTrip() {
        byte[] raw = new byte[256];
        for (int i = 0; i < raw.length; i++) {
            raw[i] = (byte) (i % 4);
        }
        byte[] compressed = codec.compress(raw);
        byte[] decompressed = codec.decompress(compressed, raw.length);

        assertArrayEquals(raw, decompressed);
    }

    @Test
    void randomDataRoundTrip() {
        Random rng = new Random(12345);
        byte[] raw = new byte[8192];
        rng.nextBytes(raw);
        byte[] compressed = codec.compress(raw);
        byte[] decompressed = codec.decompress(compressed, raw.length);

        assertArrayEquals(raw, decompressed);
    }

    @Test
    void singleByteRoundTrip() {
        byte[] raw = {42};
        byte[] compressed = codec.compress(raw);
        byte[] decompressed = codec.decompress(compressed, raw.length);

        assertArrayEquals(raw, decompressed);
    }

    @Test
    void emptyArrayRoundTrip() {
        byte[] raw = new byte[0];
        byte[] compressed = codec.compress(raw);
        byte[] decompressed = codec.decompress(compressed, 0);

        assertArrayEquals(raw, decompressed);
    }

    @Test
    void longRunLengthExceedsShortMax() {
        // 200 identical bytes — run > 127, triggers two-byte encoding
        byte[] raw = new byte[200];
        Arrays.fill(raw, (byte) 0xAA);
        byte[] compressed = codec.compress(raw);
        byte[] decompressed = codec.decompress(compressed, raw.length);

        assertArrayEquals(raw, decompressed);
    }

    @Test
    void tagIsRLE() {
        assertEquals(1, codec.tag());
    }
}
