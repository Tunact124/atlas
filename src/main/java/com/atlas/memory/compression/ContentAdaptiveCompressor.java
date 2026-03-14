package com.atlas.memory.compression;

public final class ContentAdaptiveCompressor {

    private static final double COMPRESSION_ACCEPT_RATIO = 0.90;

    private ContentAdaptiveCompressor() {}

    public static CompressedSection compress(byte[] raw) {
        byte[] rleCompressed = RleCodec.INSTANCE.compress(raw);
        double rleRatio = (double) rleCompressed.length / raw.length;

        if (rleRatio < COMPRESSION_ACCEPT_RATIO) {
            return new CompressedSection(rleCompressed, raw.length, RleCodec.INSTANCE);
        }

        return new CompressedSection(raw.clone(), raw.length, RawCodec.INSTANCE);
    }

    public static byte[] decompress(CompressedSection section) {
        return section.codec().decompress(section.data(), section.originalLength());
    }

    public static CompressionCodec codecForTag(byte tag) {
        return switch (tag) {
            case 0 -> RawCodec.INSTANCE;
            case 1 -> RleCodec.INSTANCE;
            default -> throw new IllegalArgumentException(
                    "Unsupported compression tag: " + tag + " (LZ4/ZSTD not yet implemented)");
        };
    }

    public record CompressedSection(byte[] data, int originalLength, CompressionCodec codec) {}
}
