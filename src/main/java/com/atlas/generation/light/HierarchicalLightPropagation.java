package com.atlas.generation.light;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicLong;

public final class HierarchicalLightPropagation {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/HierLight");

    private static final int MAX_LIGHT_DISTANCE = 15;

    private static final int SECTION_SIZE = 16;

    private final AtomicLong coarsePasses = new AtomicLong(0);
    private final AtomicLong finePasses = new AtomicLong(0);
    private final AtomicLong skippedSections = new AtomicLong(0);

    public int propagateColumn(int sectionCount, int sectionSkyExposure,
                                int[] blockLightSources) {
        int updatedSections = 0;

        for (int y = sectionCount - 1; y >= 0; y--) {
            boolean skyExposed = (sectionSkyExposure & (1 << y)) != 0;
            boolean hasLightSources = blockLightSources[y] > 0;

            if (!skyExposed && !hasLightSources) {
                 
                skippedSections.incrementAndGet();
                continue;
            }

            coarsePasses.incrementAndGet();

            if (skyExposed) {
                propagateSkyLight(y);
                updatedSections++;
            }
            if (hasLightSources) {
                propagateBlockLight(y, blockLightSources[y]);
                updatedSections++;
            }

            finePasses.incrementAndGet();
        }

        return updatedSections;
    }

    private void propagateSkyLight(int sectionY) {
         
        Deque<int[]> queue = new ArrayDeque<>(SECTION_SIZE * SECTION_SIZE);

        for (int x = 0; x < SECTION_SIZE; x++) {
            for (int z = 0; z < SECTION_SIZE; z++) {
                queue.offer(new int[]{x, SECTION_SIZE - 1, z, 15});
            }
        }

        propagateFromQueue(queue, sectionY);
    }

    private void propagateBlockLight(int sectionY, int sourceCount) {
         
        LOGGER.trace("Block light propagation for section Y={} ({} sources)", sectionY, sourceCount);
    }

    private void propagateFromQueue(Deque<int[]> queue, int sectionY) {
        while (!queue.isEmpty()) {
            int[] entry = queue.poll();
            int x = entry[0], y = entry[1], z = entry[2], level = entry[3];

            if (level <= 0) continue;
            if (x < 0 || x >= SECTION_SIZE || y < 0 || y >= SECTION_SIZE || z < 0 || z >= SECTION_SIZE) {
                continue;  
            }

            int nextLevel = level - 1;
            if (nextLevel > 0) {
                queue.offer(new int[]{x + 1, y, z, nextLevel});
                queue.offer(new int[]{x - 1, y, z, nextLevel});
                queue.offer(new int[]{x, y + 1, z, nextLevel});
                queue.offer(new int[]{x, y - 1, z, nextLevel});
                queue.offer(new int[]{x, y, z + 1, nextLevel});
                queue.offer(new int[]{x, y, z - 1, nextLevel});
            }
        }
    }

    public long coarsePasses() { return coarsePasses.get(); }
    public long finePasses() { return finePasses.get(); }
    public long skippedSections() { return skippedSections.get(); }

    public double skipRate() {
        long total = coarsePasses.get() + skippedSections.get();
        return total == 0 ? 0 : (double) skippedSections.get() / total;
    }
}
