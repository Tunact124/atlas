package com.atlas.io.compression;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CACClassifier {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/CAC");

    private static final double ENTROPY_LZ4_THRESHOLD = 2.0;
    private static final double ENTROPY_ZSTD_THRESHOLD = 5.0;
    private static final int RLE_RUN_THRESHOLD = 2048;

    private CACClassifier() {
    }

    public static CompressionMode classify(byte[] sectionData, int uniqueBlocks) {
        if (uniqueBlocks <= 2) {
            int longestRun = computeLongestRun(sectionData);
            if (longestRun > RLE_RUN_THRESHOLD) {
                return CompressionMode.RLE;
            }
            return CompressionMode.RAW;
        }

        double entropy = estimateEntropy(sectionData);
        if (entropy < ENTROPY_LZ4_THRESHOLD) {
            return CompressionMode.LZ4;
        }
        if (entropy < ENTROPY_ZSTD_THRESHOLD) {
            return CompressionMode.ZSTD;
        }
        return CompressionMode.ZSTD_DICT;
    }

    public static double estimateEntropy(byte[] data) {
        int[] histogram = new int[256];
        for (byte b : data) {
            histogram[b & 0xFF]++;
        }

        double entropy = 0.0;
        double length = data.length;
        for (int count : histogram) {
            if (count == 0) continue;
            double p = count / length;
            entropy -= p * (Math.log(p) / Math.log(2));
        }
        return entropy;
    }

    public static int computeLongestRun(byte[] data) {
        if (data.length == 0) return 0;
        int maxRun = 1;
        int currentRun = 1;
        for (int i = 1; i < data.length; i++) {
            if (data[i] == data[i - 1]) {
                currentRun++;
                if (currentRun > maxRun) maxRun = currentRun;
            } else {
                currentRun = 1;
            }
        }
        return maxRun;
    }

    public static int countUniqueBytes(byte[] data) {
        boolean[] seen = new boolean[256];
        int count = 0;
        for (byte b : data) {
            int idx = b & 0xFF;
            if (!seen[idx]) {
                seen[idx] = true;
                count++;
            }
        }
        return count;
    }
}
