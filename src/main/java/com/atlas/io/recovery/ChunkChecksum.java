package com.atlas.io.recovery;

import java.util.zip.Checksum;

public final class ChunkChecksum {

    private ChunkChecksum() {
        throw new AssertionError("Utility class");
    }

    public static int compute(final byte[] data) {
        if (data == null || data.length == 0) return 0;
        
        final Checksum crc = new java.util.zip.CRC32C();
        crc.update(data, 0, data.length);
        return (int) crc.getValue();
    }

    public static boolean verify(final byte[] data, final int expectedChecksum) {
        return compute(data) == expectedChecksum;
    }
}
