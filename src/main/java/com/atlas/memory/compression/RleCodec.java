package com.atlas.memory.compression;

import com.atlas.memory.OffHeapChunkHeader;

import java.io.ByteArrayOutputStream;

/**
 * Run-length encoding for section data.
 * Extremely effective for air-heavy or uniform sections.
 *
 * Format: repeated (count, value) pairs.
 * Count is encoded as 1 or 2 bytes:
 *   - If run length <= 127: single byte (0x00..0x7F)
 *   - If run length <= 32767: two bytes with high bit set on first byte (big-endian)
 * This avoids scanning ambiguity and keeps the format self-describing.
 */
public final class RleCodec implements CompressionCodec {

    public static final RleCodec INSTANCE = new RleCodec();

    private static final int SHORT_RUN_MAX = 127;
    private static final int LONG_RUN_MARKER = 0x80;
    private static final int LONG_RUN_MAX = 32767;

    private RleCodec() {}

    @Override
    public byte[] compress(byte[] raw) {
        if (raw.length == 0) return new byte[0];

        ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length / 2);
        int i = 0;
        while (i < raw.length) {
            byte current = raw[i];
            int runLength = 1;
            while (i + runLength < raw.length
                    && raw[i + runLength] == current
                    && runLength < LONG_RUN_MAX) {
                runLength++;
            }
            writeRunLength(out, runLength);
            out.write(current & 0xFF);
            i += runLength;
        }
        return out.toByteArray();
    }

    @Override
    public byte[] decompress(byte[] compressed, int originalLength) {
        byte[] result = new byte[originalLength];
        int srcPos = 0;
        int dstPos = 0;

        while (srcPos < compressed.length && dstPos < originalLength) {
            int runLength = readRunLength(compressed, srcPos);
            srcPos += (runLength > SHORT_RUN_MAX) ? 2 : 1;

            if (srcPos >= compressed.length) {
                throw new IllegalStateException(
                        "RLE stream truncated: expected value byte at offset " + srcPos);
            }

            byte value = compressed[srcPos++];
            int end = Math.min(dstPos + runLength, originalLength);
            while (dstPos < end) {
                result[dstPos++] = value;
            }
        }

        if (dstPos != originalLength) {
            throw new IllegalStateException(
                    "RLE decompress size mismatch: expected " + originalLength + ", got " + dstPos);
        }
        return result;
    }

    @Override
    public byte tag() {
        return OffHeapChunkHeader.COMPRESSION_RLE;
    }

    @Override
    public String name() {
        return "RLE";
    }

    private static void writeRunLength(ByteArrayOutputStream out, int length) {
        if (length <= SHORT_RUN_MAX) {
            out.write(length);
        } else {
            // High bit set on first byte signals two-byte length
            out.write(LONG_RUN_MARKER | (length >> 8));
            out.write(length & 0xFF);
        }
    }

    private static int readRunLength(byte[] data, int offset) {
        int first = data[offset] & 0xFF;
        if ((first & LONG_RUN_MARKER) == 0) {
            return first;
        }
        if (offset + 1 >= data.length) {
            throw new IllegalStateException("RLE stream truncated: expected second length byte");
        }
        int second = data[offset + 1] & 0xFF;
        return ((first & 0x7F) << 8) | second;
    }
}
