package com.atlas.generation.noise;

import com.atlas.generation.simd.AtlasSimdNoise;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Hierarchical noise tiling system — the "Computational Shield."
 *
 * Pre-computes noise in aligned 4×4 chunk tiles (64×64 blocks). Chunks read
 * from tile cache instead of recomputing overlapping samples.
 *
 * Uses CompletableFuture inside ConcurrentHashMap to prevent thundering herd:
 * if 4 threads request the same missing tile, only one computes it.
 *
 * Expected cache hit rate: ~93% after initial generation wave.
 * Expected improvement: 40-60% faster noise phase.
 */
public final class NoiseTileCache {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/NoiseTile");

    /** Default maximum tiles in cache */
    private static final int DEFAULT_MAX_TILES = 64;

    private final ConcurrentHashMap<Long, CompletableFuture<NoiseTile>> tileCache;
    private final AtomicLong cacheHits = new AtomicLong(0);
    private final AtomicLong cacheMisses = new AtomicLong(0);
    private final int maxTiles;
    private final AtlasSimdNoise noiseEngine;

    public NoiseTileCache(int maxTiles) {
        this.maxTiles = maxTiles;
        this.tileCache = new ConcurrentHashMap<>(maxTiles);
        this.noiseEngine = new AtlasSimdNoise();
    }

    public NoiseTileCache() {
        this(DEFAULT_MAX_TILES);
    }

    /**
     * Get or compute a noise tile. Thread-safe, deduplicates concurrent requests.
     *
     * @param tileX tile X coordinate (world block X >> 6)
     * @param tileZ tile Z coordinate (world block Z >> 6)
     * @return the noise tile (possibly computed on this call)
     */
    public NoiseTile getOrCompute(int tileX, int tileZ) {
        long key = tileKey(tileX, tileZ);

        CompletableFuture<NoiseTile> future = tileCache.computeIfAbsent(key, k -> {
            cacheMisses.incrementAndGet();
            return CompletableFuture.supplyAsync(() -> computeTile(tileX, tileZ));
        });

        // If we didn't create the future, it's a cache hit
        if (future.isDone()) {
            cacheHits.incrementAndGet();
        }

        try {
            return future.join();
        } catch (Throwable t) {
            LOGGER.error("Failed to compute noise tile ({}, {})", tileX, tileZ, t);
            tileCache.remove(key);
            // Return empty tile as fallback
            return createEmptyTile(tileX, tileZ);
        }
    }

    /**
     * Get the noise tile for a specific chunk position.
     *
     * @param chunkX chunk X coordinate
     * @param chunkZ chunk Z coordinate
     * @return the noise tile containing this chunk
     */
    public NoiseTile getForChunk(int chunkX, int chunkZ) {
        // Each tile covers 4×4 chunks (64 blocks = 4 × 16)
        int tileX = Math.floorDiv(chunkX, 4);
        int tileZ = Math.floorDiv(chunkZ, 4);
        return getOrCompute(tileX, tileZ);
    }

    /**
     * Evict tiles far from any active player position.
     */
    public void evictDistant(int centerTileX, int centerTileZ, int radiusTiles) {
        int evicted = 0;
        var iterator = tileCache.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            long key = entry.getKey();
            int tx = (int) (key >> 32);
            int tz = (int) key;
            int dx = tx - centerTileX;
            int dz = tz - centerTileZ;
            if (dx * dx + dz * dz > radiusTiles * radiusTiles) {
                iterator.remove();
                evicted++;
            }
        }
        if (evicted > 0) {
            LOGGER.debug("Evicted {} distant noise tiles (cache size: {})", evicted, tileCache.size());
        }
    }

    /**
     * Evict oldest tiles when cache exceeds max size.
     */
    public void trimToSize() {
        if (tileCache.size() <= maxTiles) return;

        int toRemove = tileCache.size() - maxTiles;
        long now = System.nanoTime();
        var entries = tileCache.entrySet().stream()
                .filter(e -> e.getValue().isDone())
                .sorted((a, b) -> {
                    NoiseTile tileA = a.getValue().join();
                    NoiseTile tileB = b.getValue().join();
                    return Long.compare(tileA.creationTimeNanos(), tileB.creationTimeNanos());
                })
                .limit(toRemove)
                .toList();

        for (var entry : entries) {
            tileCache.remove(entry.getKey());
        }
    }

    // ---- Tile computation ----

    private NoiseTile computeTile(int tileX, int tileZ) {
        long startNanos = System.nanoTime();

        int fullSize = NoiseTile.FULL_SIZE;
        int area2D = fullSize * fullSize;
        int heightSamples = NoiseTile.HEIGHT_SAMPLES;
        int vol3D = fullSize * heightSamples * fullSize;

        // World-space origin of this tile (including margin)
        int worldX = tileX * NoiseTile.TILE_SIZE - NoiseTile.MARGIN;
        int worldZ = tileZ * NoiseTile.TILE_SIZE - NoiseTile.MARGIN;

        // Compute 2D noise fields using SIMD batches
        float[] tempField = computeField2D(worldX, worldZ, fullSize, 0.005f, 42);
        float[] humidField = computeField2D(worldX, worldZ, fullSize, 0.005f, 137);
        float[] erosionField = computeField2D(worldX, worldZ, fullSize, 0.01f, 271);
        float[] contField = computeField2D(worldX, worldZ, fullSize, 0.003f, 389);
        float[] pvField = computeField2D(worldX, worldZ, fullSize, 0.008f, 503);

        // Compute 3D density field
        float[] densityField = computeField3D(worldX, worldZ, fullSize, heightSamples, 0.02f, 619);

        long elapsed = System.nanoTime() - startNanos;
        LOGGER.debug("Computed noise tile ({}, {}) in {:.2f}ms ({} 2D + {} 3D samples)",
                tileX, tileZ, elapsed / 1_000_000.0, area2D * 5, vol3D);

        return new NoiseTile(tileX, tileZ, tempField, humidField, erosionField,
                contField, pvField, densityField);
    }

    private float[] computeField2D(int worldX, int worldZ, int size, float scale, int seed) {
        int count = size * size;
        float[] xBatch = new float[count];
        float[] yBatch = new float[count];
        float[] zBatch = new float[count];

        int idx = 0;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                xBatch[idx] = (worldX + x) * scale;
                yBatch[idx] = seed; // 2D noise uses fixed Y
                zBatch[idx] = (worldZ + z) * scale;
                idx++;
            }
        }

        return noiseEngine.sampleNoiseBatch(xBatch, yBatch, zBatch);
    }

    private float[] computeField3D(int worldX, int worldZ, int size,
                                    int heightSamples, float scale, int seed) {
        int count = size * heightSamples * size;
        float[] xBatch = new float[count];
        float[] yBatch = new float[count];
        float[] zBatch = new float[count];

        int idx = 0;
        for (int y = 0; y < heightSamples; y++) {
            for (int z = 0; z < size; z++) {
                for (int x = 0; x < size; x++) {
                    xBatch[idx] = (worldX + x) * scale;
                    yBatch[idx] = (y * 4 - 64) * scale; // World Y: -64 to 320
                    zBatch[idx] = (worldZ + z) * scale;
                    idx++;
                }
            }
        }

        return noiseEngine.sampleNoiseBatch(xBatch, yBatch, zBatch);
    }

    private NoiseTile createEmptyTile(int tileX, int tileZ) {
        int area2D = NoiseTile.FULL_SIZE * NoiseTile.FULL_SIZE;
        int vol3D = NoiseTile.FULL_SIZE * NoiseTile.HEIGHT_SAMPLES * NoiseTile.FULL_SIZE;
        return new NoiseTile(tileX, tileZ,
                new float[area2D], new float[area2D], new float[area2D],
                new float[area2D], new float[area2D], new float[vol3D]);
    }

    // ---- Metrics ----

    public long cacheHits() { return cacheHits.get(); }
    public long cacheMisses() { return cacheMisses.get(); }
    public int cacheSize() { return tileCache.size(); }

    public double hitRate() {
        long total = cacheHits.get() + cacheMisses.get();
        return total == 0 ? 0 : (double) cacheHits.get() / total;
    }

    public void clear() {
        tileCache.clear();
        cacheHits.set(0);
        cacheMisses.set(0);
    }

    // ---- Key encoding ----

    private static long tileKey(int tileX, int tileZ) {
        return ((long) tileX << 32) | (tileZ & 0xFFFFFFFFL);
    }
}
