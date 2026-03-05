package com.atlas.io.compression;

import java.io.ByteArrayOutputStream;

public final class RLECodec {

    private static final int MAX_RUN_LENGTH = 255;

    private RLECodec() {
    }

    public static byte[] encode(byte[] data) {
        if (data.length == 0) return new byte[0];

        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
        int i = 0;
        while (i < data.length) {
            byte current = data[i];
            int runLength = 1;
            while (i + runLength < data.length
                    && data[i + runLength] == current
                    && runLength < MAX_RUN_LENGTH) {
                runLength++;
            }
            out.write(runLength & 0xFF);
            out.write(current & 0xFF);
            i += runLength;
        }
        return out.toByteArray();
    }

    public static byte[] decode(byte[] encoded, int expectedLength) {
        byte[] result = new byte[expectedLength];
        int srcPos = 0;
        int dstPos = 0;

        while (srcPos < encoded.length - 1 && dstPos < expectedLength) {
            int runLength = encoded[srcPos++] & 0xFF;
            byte value = encoded[srcPos++];
            int end = Math.min(dstPos + runLength, expectedLength);
            while (dstPos < end) {
                result[dstPos++] = value;
            }
        }
        return result;
    }
}
