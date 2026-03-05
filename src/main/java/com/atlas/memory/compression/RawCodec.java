package com.atlas.memory.compression;

import com.atlas.memory.OffHeapChunkHeader;

/** No-op pass-through: stores data uncompressed. */
public final class RawCodec implements CompressionCodec {

    public static final RawCodec INSTANCE = new RawCodec();

    private RawCodec() {}

    @Override
    public byte[] compress(byte[] raw) {
        return raw.clone();
    }

    @Override
    public byte[] decompress(byte[] compressed, int originalLength) {
        return compressed.clone();
    }

    @Override
    public byte tag() {
        return OffHeapChunkHeader.COMPRESSION_RAW;
    }

    @Override
    public String name() {
        return "RAW";
    }
}
