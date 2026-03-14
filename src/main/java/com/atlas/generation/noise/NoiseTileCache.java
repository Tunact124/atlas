package com.atlas.generation.noise;

import com.atlas.generation.simd.AtlasSimdNoise;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class NoiseTileCache {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/NoiseTile");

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

    public NoiseTile getOrCompute(int tileX, int tileZ) {
        long key = tileKey(tileX, tileZ);

        CompletableFuture<NoiseTile> future = tileCache.computeIfAbsent(key, k -> {
            cacheMisses.incrementAndGet();
            return CompletableFuture.supplyAsync(() -> computeTile(tileX, tileZ));
        });

        if (future.isDone()) {
            cacheHits.incrementAndGet();
        }

        try {
            return future.join();
        } catch (Throwable t) {
            LOGGER.error("Failed to compute noise tile ({}, {})", tileX, tileZ, t);
            tileCache.remove(key);
             
            return createEmptyTile(tileX, tileZ);
        }
    }

    public NoiseTile getForChunk(int chunkX, int chunkZ) {
         
        int tileX = Math.floorDiv(chunkX, 4);
        int tileZ = Math.floorDiv(chunkZ, 4);
        return getOrCompute(tileX, tileZ);
    }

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

    private NoiseTile computeTile(int tileX, int tileZ) {
        long startNanos = System.nanoTime();

        int fullSize = NoiseTile.FULL_SIZE;
        int area2D = fullSize * fullSize;
        int heightSamples = NoiseTile.HEIGHT_SAMPLES;
        int vol3D = fullSize * heightSamples * fullSize;

        int worldX = tileX * NoiseTile.TILE_SIZE - NoiseTile.MARGIN;
        int worldZ = tileZ * NoiseTile.TILE_SIZE - NoiseTile.MARGIN;

        float[] tempField = computeField2D(worldX, worldZ, fullSize, 0.005f, 42);
        float[] humidField = computeField2D(worldX, worldZ, fullSize, 0.005f, 137);
        float[] erosionField = computeField2D(worldX, worldZ, fullSize, 0.01f, 271);
        float[] contField = computeField2D(worldX, worldZ, fullSize, 0.003f, 389);
        float[] pvField = computeField2D(worldX, worldZ, fullSize, 0.008f, 503);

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
                yBatch[idx] = seed;  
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
                    yBatch[idx] = (y * 4 - 64) * scale;  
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

    private static long tileKey(int tileX, int tileZ) {
        return ((long) tileX << 32) | (tileZ & 0xFFFFFFFFL);
    }
}
