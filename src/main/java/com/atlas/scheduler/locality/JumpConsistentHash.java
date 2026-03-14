package com.atlas.scheduler.locality;

public final class JumpConsistentHash {

    private static final long MULTIPLIER = 2862933555777941757L;

    private JumpConsistentHash() {
        throw new AssertionError("Utility class");
    }

    public static int computeBucket(final long key, final int numBuckets) {
        if (numBuckets <= 0) {
            throw new IllegalArgumentException("Buckets must be positive");
        }
        
        long k = key;
        long b = -1;
        long j = 0;

        while (j < numBuckets) {
            b = j;
            k = k * MULTIPLIER + 1;
            
            final double probability = (double) (1L << 31) / (double) ((k >>> 33) + 1);
            j = (long) ((b + 1) / probability);
        }

        return (int) b;
    }

    public static long computeRegionKey(final int chunkX, final int chunkZ) {
        final int regionX = chunkX >> 5;
        final int regionZ = chunkZ >> 5;
        return (regionX & 0xFFFFFFFFL) | ((long) regionZ << 32);
    }
}
