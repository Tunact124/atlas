package com.atlas.generation.terrain;

import com.atlas.config.AtlasConfig;
import com.atlas.scheduler.ChunkPriority;
import com.atlas.core.AtlasMod;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Parallel Noise & Biome Population.
 * Divides chunk sections by height and processes them concurrently.
 */
public final class ParallelTerrainPopulator {

    @FunctionalInterface
    public interface SectionPopulator {
        void populate(ChunkAccess chunk, LevelChunkSection section, int sectionIndex, int sectionWorldY);
    }

    private ParallelTerrainPopulator() {
    }

    public static CompletableFuture<Void> populateParallel(
            ChunkAccess chunk,
            SectionPopulator populator) {

        if (!AtlasConfig.get().enableParallelTerrain) {
            return CompletableFuture.runAsync(() -> populateSequential(chunk, populator));
        }

        LevelChunkSection[] sections = chunk.getSections();
        int bottomY = chunk.getMinBuildHeight();

        List<CompletableFuture<Void>> futures = new ArrayList<>(sections.length);

        for (int i = 0; i < sections.length; i++) {
            final int sectionIndex = i;
            final int sectionWorldY = bottomY + (sectionIndex * 16);
            final LevelChunkSection section = sections[sectionIndex];

            if (section == null)
                continue;

            CompletableFuture<Void> future = new CompletableFuture<>();
            AtlasMod.getInstance().getPoolManager().submitGeneration(() -> {
                try {
                    populator.populate(chunk, section, sectionIndex, sectionWorldY);
                    future.complete(null);
                } catch (Throwable t) {
                    future.completeExceptionally(t);
                }
            });
            futures.add(future);
        }

        return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
    }

    private static void populateSequential(ChunkAccess chunk, SectionPopulator populator) {
        LevelChunkSection[] sections = chunk.getSections();
        int bottomY = chunk.getMinBuildHeight();

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null)
                continue;
            int sectionWorldY = bottomY + (i * 16);
            populator.populate(chunk, section, i, sectionWorldY);
        }
    }
}
