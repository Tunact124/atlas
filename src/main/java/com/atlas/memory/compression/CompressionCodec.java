package com.atlas.memory.compression;

public sealed interface CompressionCodec
        permits RawCodec, RleCodec {

    byte[] compress(byte[] raw);

    byte[] decompress(byte[] compressed, int originalLength);

    byte tag();

    String name();
}
