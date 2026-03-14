package com.atlas.io.columnar;

import com.atlas.io.compression.DeltaChunkCompression;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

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

    public boolean hasPlayerModifications(int chunkX, int chunkZ) {
        return deltaIndex.containsKey(chunkKey(chunkX, chunkZ));
    }

    public byte[] load(int chunkX, int chunkZ,
                       ChunkRegenerator regenerator,
                       ChunkDiskLoader diskLoader) {
        long key = chunkKey(chunkX, chunkZ);
        DeltaEntry entry = deltaIndex.get(key);

        if (entry == null) {
             
            regenerations.incrementAndGet();
            return regenerator.regenerate(chunkX, chunkZ);
        }

        if (entry.isDeltaValid()) {
             
            deltaLoads.incrementAndGet();
            byte[] base = regenerator.regenerate(chunkX, chunkZ);
            return compression.applyDelta(base, entry.compactDelta());
        }

        fullDiskLoads.incrementAndGet();
        LOGGER.debug("Delta stale for chunk ({}, {}), falling back to disk", chunkX, chunkZ);
        return diskLoader.loadFromDisk(chunkX, chunkZ);
    }

    public void recordSave(int chunkX, int chunkZ, byte[] currentData, byte[] baseline) {
        long key = chunkKey(chunkX, chunkZ);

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

    public void invalidate(int chunkX, int chunkZ) {
        deltaIndex.remove(chunkKey(chunkX, chunkZ));
    }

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

    public long regenerations() { return regenerations.get(); }
    public long deltaLoads() { return deltaLoads.get(); }
    public long fullDiskLoads() { return fullDiskLoads.get(); }
    public int indexSize() { return deltaIndex.size(); }

    public double regenerationRate() {
        long total = regenerations.get() + deltaLoads.get() + fullDiskLoads.get();
        return total == 0 ? 0 : (double) regenerations.get() / total;
    }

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
