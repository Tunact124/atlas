package com.atlas.io.compression;

import com.atlas.core.IngeniumSafetySystem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

public final class NativeCompression {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Compression");

    private static final int ZSTD_BUFFER_SIZE = 65536;

    private NativeCompression() {
    }

    public static byte[] compress(byte[] data, CompressionMode mode, int level) {
        return switch (mode) {
            case RAW -> data.clone();
            case RLE -> RLECodec.encode(data);
            case LZ4 -> compressDeflate(data, 1);
            case ZSTD -> compressDeflate(data, Math.min(level, 9));
            case ZSTD_DICT -> compressDeflate(data, Math.min(level + 2, 9));
        };
    }

    public static byte[] decompress(byte[] compressed, int originalSize, CompressionMode mode) {
        return switch (mode) {
            case RAW -> compressed.clone();
            case RLE -> RLECodec.decode(compressed, originalSize);
            case LZ4, ZSTD, ZSTD_DICT -> decompressDeflate(compressed, originalSize);
        };
    }

    private static byte[] compressDeflate(byte[] data, int level) {
        Deflater deflater = new Deflater(level);
        try {
            deflater.setInput(data);
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
            byte[] buf = new byte[ZSTD_BUFFER_SIZE];
            while (!deflater.finished()) {
                int count = deflater.deflate(buf);
                out.write(buf, 0, count);
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static byte[] decompressDeflate(byte[] compressed, int originalSize) {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(compressed);
            byte[] result = new byte[originalSize];
            int offset = 0;
            while (!inflater.finished() && offset < originalSize) {
                int count = inflater.inflate(result, offset, originalSize - offset);
                if (count == 0 && inflater.needsInput()) break;
                offset += count;
            }
            return result;
        } catch (java.util.zip.DataFormatException e) {
            IngeniumSafetySystem.reportFailure("NativeCompression:decompress", e);
            return new byte[originalSize];
        } finally {
            inflater.end();
        }
    }
}
