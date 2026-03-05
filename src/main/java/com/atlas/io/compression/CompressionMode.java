package com.atlas.io.compression;

public enum CompressionMode {
    RAW((byte) 0),
    RLE((byte) 1),
    LZ4((byte) 2),
    ZSTD((byte) 3),
    ZSTD_DICT((byte) 4);

    private final byte id;

    CompressionMode(byte id) {
        this.id = id;
    }

    public byte id() {
        return id;
    }

    public static CompressionMode fromId(byte id) {
        return switch (id) {
            case 0 -> RAW;
            case 1 -> RLE;
            case 2 -> LZ4;
            case 3 -> ZSTD;
            case 4 -> ZSTD_DICT;
            default -> throw new IllegalArgumentException("Unknown compression mode: " + id);
        };
    }
}
