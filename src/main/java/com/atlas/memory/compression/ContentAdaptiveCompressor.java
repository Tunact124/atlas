package com.atlas.memory.compression;

/**
 * Chooses the best CompressionCodec per section based on data characteristics.
 *
 * Decision logic:
 *   - If RLE output is smaller than raw → use RLE
 *   - Otherwise → store RAW (compression overhead not worth it for dense data)
 *
 * Future: LZ4/ZSTD candidates will be evaluated here once native bindings exist.
 */
public final class ContentAdaptiveCompressor {

    /** Below this ratio (compressed / raw), we accept the compression. */
    private static final double COMPRESSION_ACCEPT_RATIO = 0.90;

    private ContentAdaptiveCompressor() {}

    /** Compress section data, choosing the best codec. */
    public static CompressedSection compress(byte[] raw) {
        byte[] rleCompressed = RleCodec.INSTANCE.compress(raw);
        double rleRatio = (double) rleCompressed.length / raw.length;

        if (rleRatio < COMPRESSION_ACCEPT_RATIO) {
            return new CompressedSection(rleCompressed, raw.length, RleCodec.INSTANCE);
        }

        // RLE didn't help — store raw
        return new CompressedSection(raw.clone(), raw.length, RawCodec.INSTANCE);
    }

    /** Decompress a section using its stored codec. */
    public static byte[] decompress(CompressedSection section) {
        return section.codec().decompress(section.data(), section.originalLength());
    }

    /** Resolve codec from a header tag byte. */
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
