package com.atlas.scheduler.locality;

/**
 * Implementation of Google's Jump Consistent Hashing algorithm (Lamping & Veach, 2014).
 * Provides O(ln n) bucket assignment that requires no memory allocation and 
 * minimizes shuffling when the bucket count (worker threads) scales up or down.
 */
public final class JumpConsistentHash {

    private static final long MULTIPLIER = 2862933555777941757L;

    private JumpConsistentHash() {
        throw new AssertionError("Utility class");
    }

    /**
     * Hashes a 64-bit key into a bucket index in the range [0, numBuckets).
     */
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
            
            // Generate a deterministic pseudo-random double in [0, 1)
            final double probability = (double) (1L << 31) / (double) ((k >>> 33) + 1);
            j = (long) ((b + 1) / probability);
        }

        return (int) b;
    }

    /**
     * Converts a ChunkPos (X, Z) into a 32x32 Region Key.
     * Groups spatially adjacent chunks so they map to the same hash ring bucket, 
     * preserving L2/L3 cache warmth for worker threads.
     */
    public static long computeRegionKey(final int chunkX, final int chunkZ) {
        final int regionX = chunkX >> 5;
        final int regionZ = chunkZ >> 5;
        return (regionX & 0xFFFFFFFFL) | ((long) regionZ << 32);
    }
}
