package com.atlas.generation.terrain;

import net.minecraft.world.level.levelgen.NoiseSettings;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Generation Shape Caching
 * Caches the result of noise cell dimension calculations inside NoiseSettings.
 * These are called extremely frequently during noise generation but never
 * change for a given config instance.
 */
public final class GenerationShapeCache {

    public record CachedShape(
            int horizontalCellBlockCount,
            int verticalCellBlockCount,
            int horizontalCellCount,
            int verticalCellCount,
            int minimumY,
            int height) {
        public int cellIndex(int localX, int localY, int localZ) {
            int cellX = localX / horizontalCellBlockCount;
            int cellY = localY / verticalCellBlockCount;
            int cellZ = localZ / horizontalCellBlockCount;
            return cellY * horizontalCellCount * horizontalCellCount
                    + cellZ * horizontalCellCount
                    + cellX;
        }
    }

    private static final ConcurrentHashMap<NoiseSettings, CachedShape> CACHE = new ConcurrentHashMap<>(4);

    private GenerationShapeCache() {
    }

    public static CachedShape getOrCompute(NoiseSettings config) {
        return CACHE.computeIfAbsent(config, GenerationShapeCache::compute);
    }

    private static CachedShape compute(NoiseSettings config) {
        int horizontalCellBlockCount = config.getCellWidth();
        int verticalCellBlockCount = config.getCellHeight();

        int horizontalCellCount = 16 / horizontalCellBlockCount;
        int height = config.height();
        int verticalCellCount = height / verticalCellBlockCount;

        return new CachedShape(
                horizontalCellBlockCount,
                verticalCellBlockCount,
                horizontalCellCount,
                verticalCellCount,
                config.minY(),
                height);
    }

    public static void invalidate() {
        CACHE.clear();
    }
}
