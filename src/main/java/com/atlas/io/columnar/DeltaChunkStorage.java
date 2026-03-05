package com.atlas.io.columnar;

import com.atlas.io.compression.DeltaChunkCompression;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Delta-aware chunk storage that can REGENERATE unmodified chunks
 * instead of reading from disk.
 *
 * Key insight: most chunks in exploration worlds have never been modified
 * by a player. For these chunks, regeneration from seed + noise cache is
 * often FASTER than disk I/O (especially on HDDs or remote storage).
 *
 * Modified chunks store a compact XOR delta against the generated baseline.
 * Deltas are typically <200 bytes for chunks with minor player changes.
 *
 * Load decision tree:
 *   1. Is chunk modified? → check delta index (ConcurrentHashMap, O(1))
 *   2. NO  → regenerate from world seed (uses NoiseTileCache)
 *   3. YES → regenerate base + apply delta (still avoids full disk read)
 *
 * Expected improvement: 2-3x faster chunk loading during exploration.
 */
public final class DeltaChunkStorage {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/DeltaStorage");

    private final ConcurrentHashMap<Long, DeltaEntry> deltaIndex;
    private final DeltaChunkCompression compression;

    private final AtomicLong regenerations = new AtomicLong(0);
    private final AtomicLong deltaLoads = new AtomicLong(0);
    private final AtomicLong fullDiskLoads = new AtomicLong(0);

    public DeltaChunkStorage(DeltaChunkCompression compression) {
        this.deltaIndex = new ConcurrentHashMap<>(4096);
        this.compression = compression;
    }

    /**
     * Check if a chunk has player modifications.
     * Lock-free O(1) lookup.
     */
    public boolean hasPlayerModifications(int chunkX, int chunkZ) {
        return deltaIndex.containsKey(chunkKey(chunkX, chunkZ));
    }

    /**
     * Load a chunk, choosing the fastest path.
     *
     * @param chunkX     chunk X coordinate
     * @param chunkZ     chunk Z coordinate
     * @param regenerator callback to regenerate a pristine chunk from seed
     * @param diskLoader  callback to load raw chunk from disk (fallback)
     * @return chunk data bytes
     */
    public byte[] load(int chunkX, int chunkZ,
                       ChunkRegenerator regenerator,
                       ChunkDiskLoader diskLoader) {
        long key = chunkKey(chunkX, chunkZ);
        DeltaEntry entry = deltaIndex.get(key);

        if (entry == null) {
            // No modifications — regenerate is faster than disk
            regenerations.incrementAndGet();
            return regenerator.regenerate(chunkX, chunkZ);
        }

        if (entry.isDeltaValid()) {
            // Has modifications — regenerate base + apply delta
            deltaLoads.incrementAndGet();
            byte[] base = regenerator.regenerate(chunkX, chunkZ);
            return compression.applyDelta(base, entry.compactDelta());
        }

        // Fallback: delta is stale or seed changed → full disk load
        fullDiskLoads.incrementAndGet();
        LOGGER.debug("Delta stale for chunk ({}, {}), falling back to disk", chunkX, chunkZ);
        return diskLoader.loadFromDisk(chunkX, chunkZ);
    }

    /**
     * Record a chunk save, computing delta against generated baseline.
     *
     * @param chunkX      chunk X coordinate
     * @param chunkZ      chunk Z coordinate
     * @param currentData current chunk state
     * @param baseline    regenerated (pristine) chunk data
     */
    public void recordSave(int chunkX, int chunkZ, byte[] currentData, byte[] baseline) {
        long key = chunkKey(chunkX, chunkZ);

        // If current equals baseline, chunk hasn't been modified
        if (java.util.Arrays.equals(currentData, baseline)) {
            deltaIndex.remove(key);
            return;
        }

        DeltaEntry existing = deltaIndex.get(key);
        int chainLength = existing != null ? existing.chainLength() : 0;

        DeltaChunkCompression.DeltaResult result =
                compression.computeDelta(baseline, currentData, chainLength);

        deltaIndex.put(key, new DeltaEntry(
                result.data(),
                result.isDelta(),
                result.chainLength(),
                System.nanoTime()
        ));
    }

    /**
     * Invalidate a delta entry (e.g., world seed changed, region file corrupted).
     */
    public void invalidate(int chunkX, int chunkZ) {
        deltaIndex.remove(chunkKey(chunkX, chunkZ));
    }

    /**
     * Clear all deltas for a region.
     */
    public void clearRegion(int regionX, int regionZ) {
        long prefix = ((long) regionX << 37) | ((long) regionZ << 5);
        deltaIndex.entrySet().removeIf(entry -> {
            long key = entry.getKey();
            int cx = (int) (key >> 32);
            int cz = (int) key;
            return (cx >> 5) == regionX && (cz >> 5) == regionZ;
        });
    }

    public void clear() {
        deltaIndex.clear();
    }

    // ---- Metrics ----

    public long regenerations() { return regenerations.get(); }
    public long deltaLoads() { return deltaLoads.get(); }
    public long fullDiskLoads() { return fullDiskLoads.get(); }
    public int indexSize() { return deltaIndex.size(); }

    public double regenerationRate() {
        long total = regenerations.get() + deltaLoads.get() + fullDiskLoads.get();
        return total == 0 ? 0 : (double) regenerations.get() / total;
    }

    // ---- Internal types ----

    private static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    record DeltaEntry(byte[] compactDelta, boolean isDelta, int chainLength, long timestampNanos) {
        boolean isDeltaValid() {
            return isDelta && compactDelta != null && compactDelta.length > 0;
        }
    }

    @FunctionalInterface
    public interface ChunkRegenerator {
        byte[] regenerate(int chunkX, int chunkZ);
    }

    @FunctionalInterface
    public interface ChunkDiskLoader {
        byte[] loadFromDisk(int chunkX, int chunkZ);
    }
}
