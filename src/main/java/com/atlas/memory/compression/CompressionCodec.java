package com.atlas.memory.compression;

/**
 * Codec for per-section chunk data compression.
 * Each variant corresponds to a compression tag in OffHeapChunkHeader.
 */
public sealed interface CompressionCodec
        permits RawCodec, RleCodec {

    /** Compress raw section bytes. Returns compressed output. */
    byte[] compress(byte[] raw);

    /** Decompress back to original section bytes. */
    byte[] decompress(byte[] compressed, int originalLength);

    /** The tag byte stored in the chunk header. */
    byte tag();

    /** Human-readable codec name for logging. */
    String name();
}
