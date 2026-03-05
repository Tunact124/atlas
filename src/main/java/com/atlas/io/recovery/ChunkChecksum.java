package com.atlas.io.recovery;

import java.util.zip.Checksum;

/**
 * High-performance hardware-accelerated CRC-32C (Castagnoli) checksum implementation.
 * Wraps java.util.zip.CRC32C which inherently binds to intrinsic CPU instructions 
 * (SSE4.2 `crc32` on x86, CRC extensions on ARM) when running on Java 9+.
 */
public final class ChunkChecksum {

    private ChunkChecksum() {
        throw new AssertionError("Utility class");
    }

    /**
     * Computes the 32-bit CRC32C hash of the provided byte array.
     */
    public static int compute(final byte[] data) {
        if (data == null || data.length == 0) return 0;
        
        final Checksum crc = new java.util.zip.CRC32C();
        crc.update(data, 0, data.length);
        return (int) crc.getValue();
    }

    /**
     * Verifies that the data matches the expected 32-bit checksum.
     */
    public static boolean verify(final byte[] data, final int expectedChecksum) {
        return compute(data) == expectedChecksum;
    }
}
