package com.atlas.generation.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Three-tier cache for generation region data.
 *
 * L1: Active generation ring (4 regions, clock eviction).
 *     Full data: noise + heightmaps + biomes + density.
 *     Fits in CPU L2/L3 cache. Evicts immediately on completion.
 *
 * L2: Hot ring (configurable, default 16 regions, LRU eviction).
 *     Retained: heightmaps + biomes only (volumetric stripped).
 *     Used for neighbor lookups during feature/lighting phases.
 *
 * L3: Warm ring (64 regions, distance-based eviction).
 *     Retained: heightmaps only (~64KB per region).
 *     Used for surface-finding, structure placement queries.
 *
 * Thread-safety: L1 uses clock-scan under a lightweight lock.
 * L2 uses synchronized LinkedHashMap (access-order). L3 is ConcurrentHashMap.
 */
public final class TieredRegionCache {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/RegionCache");

    private static final int L1_SIZE = 4;
    private static final int DEFAULT_L2_SIZE = 16;
    private static final int DEFAULT_L3_SIZE = 64;

    // ═══════════════════════════════════════════
    //  L1: Active generation ring
    // ═══════════════════════════════════════════
    private final RegionDataStore[] l1Stores = new RegionDataStore[L1_SIZE];
    private final long[] l1Keys = new long[L1_SIZE];
    private int l1Clock = 0;
    private final ReentrantLock l1Lock = new ReentrantLock();

    // ═══════════════════════════════════════════
    //  L2: Hot ring (LRU, recently completed)
    // ═══════════════════════════════════════════
    private final int l2MaxSize;
    private final LinkedHashMap<Long, RegionDataStore> l2;
    private final ReentrantLock l2Lock = new ReentrantLock();

    // ═══════════════════════════════════════════
    //  L3: Warm ring (heightmaps only)
    // ═══════════════════════════════════════════
    private final ConcurrentHashMap<Long, int[]> l3Heightmaps;

    // ═══════════════════════════════════════════
    //  Metrics
    // ═══════════════════════════════════════════
    private final AtomicLong l1Hits = new AtomicLong();
    private final AtomicLong l2Hits = new AtomicLong();
    private final AtomicLong l3Hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();

    public TieredRegionCache() {
        this(DEFAULT_L2_SIZE);
    }

    public TieredRegionCache(int l2MaxSize) {
        this.l2MaxSize = l2MaxSize;
        this.l2 = new LinkedHashMap<>(l2MaxSize, 0.75f, true);
        this.l3Heightmaps = new ConcurrentHashMap<>(DEFAULT_L3_SIZE);
    }

    /**
     * Acquire a RegionDataStore for generation. Promotes from lower tiers or creates fresh.
     * The store is placed in L1 (active generation ring).
     */
    public RegionDataStore acquireForGeneration(int regionX, int regionZ) {
        long key = regionKey(regionX, regionZ);

        // Check L1 (clock scan, no hashing)
        l1Lock.lock();
        try {
            for (int i = 0; i < L1_SIZE; i++) {
                if (l1Keys[i] == key && l1Stores[i] != null) {
                    l1Hits.incrementAndGet();
                    return l1Stores[i];
                }
            }
        } finally {
            l1Lock.unlock();
        }

        // Check L2
        RegionDataStore fromL2 = removeFromL2(key);
        if (fromL2 != null) {
            l2Hits.incrementAndGet();
            promoteToL1(key, fromL2);
            return fromL2;
        }

        // Fresh store, seed heightmaps from L3 if available
        RegionDataStore fresh = new RegionDataStore(regionX, regionZ);
        int[] cachedHeights = l3Heightmaps.get(key);
        if (cachedHeights != null) {
            l3Hits.incrementAndGet();
            System.arraycopy(cachedHeights, 0, fresh.rawWorldSurface(), 0,
                    Math.min(cachedHeights.length, fresh.rawWorldSurface().length));
        } else {
            misses.incrementAndGet();
        }

        promoteToL1(key, fresh);
        return fresh;
    }

    /**
     * Mark a region as generation-complete. Demotes from L1 to L2 (strips volumetric).
     */
    public void completeGeneration(int regionX, int regionZ) {
        long key = regionKey(regionX, regionZ);

        l1Lock.lock();
        RegionDataStore evicted = null;
        try {
            for (int i = 0; i < L1_SIZE; i++) {
                if (l1Keys[i] == key && l1Stores[i] != null) {
                    evicted = l1Stores[i];
                    l1Stores[i] = null;
                    l1Keys[i] = 0;
                    break;
                }
            }
        } finally {
            l1Lock.unlock();
        }

        if (evicted != null) {
            demoteToL2(key, evicted);
        }
    }

    /**
     * Look up cached heightmap data without promoting to L1.
     * Useful for structure placement and surface queries.
     */
    public int[] lookupHeightmap(int regionX, int regionZ) {
        long key = regionKey(regionX, regionZ);

        // Check L1
        l1Lock.lock();
        try {
            for (int i = 0; i < L1_SIZE; i++) {
                if (l1Keys[i] == key && l1Stores[i] != null) {
                    return l1Stores[i].rawWorldSurface();
                }
            }
        } finally {
            l1Lock.unlock();
        }

        // Check L2
        l2Lock.lock();
        try {
            RegionDataStore store = l2.get(key);
            if (store != null) return store.rawWorldSurface();
        } finally {
            l2Lock.unlock();
        }

        // Check L3
        return l3Heightmaps.get(key);
    }

    /**
     * Evict L3 entries beyond a distance from a center point.
     */
    public int evictDistant(int centerRegionX, int centerRegionZ, int radiusRegions) {
        int radiusSq = radiusRegions * radiusRegions;
        int evicted = 0;

        var iterator = l3Heightmaps.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            long key = entry.getKey();
            int rx = decodeRegionX(key);
            int rz = decodeRegionZ(key);
            int dx = rx - centerRegionX;
            int dz = rz - centerRegionZ;
            if (dx * dx + dz * dz > radiusSq) {
                iterator.remove();
                evicted++;
            }
        }

        if (evicted > 0) {
            LOGGER.debug("Evicted {} distant L3 heightmap entries", evicted);
        }
        return evicted;
    }

    // ═══════════════════════════════════════════
    //  Internal tier transitions
    // ═══════════════════════════════════════════

    private void promoteToL1(long key, RegionDataStore store) {
        l1Lock.lock();
        try {
            int slot = l1Clock++ & (L1_SIZE - 1);
            if (l1Stores[slot] != null) {
                // Evict current occupant to L2
                demoteToL2(l1Keys[slot], l1Stores[slot]);
            }
            l1Stores[slot] = store;
            l1Keys[slot] = key;
        } finally {
            l1Lock.unlock();
        }
    }

    private void demoteToL2(long key, RegionDataStore store) {
        // Strip volumetric data before storing in L2 (keep heightmaps + biomes)
        store.stripVolumetric();

        RegionDataStore evictedFromL2 = null;
        long evictedKey = 0;

        l2Lock.lock();
        try {
            if (l2.size() >= l2MaxSize) {
                // Remove eldest entry manually
                var eldest = l2.entrySet().iterator();
                if (eldest.hasNext()) {
                    var entry = eldest.next();
                    evictedKey = entry.getKey();
                    evictedFromL2 = entry.getValue();
                    eldest.remove();
                }
            }
            l2.put(key, store);
        } finally {
            l2Lock.unlock();
        }

        // Demote L2 eviction to L3 (heightmaps only)
        if (evictedFromL2 != null) {
            demoteToL3(evictedKey, evictedFromL2);
        }
    }

    private void demoteToL3(long key, RegionDataStore store) {
        l3Heightmaps.put(key, store.copyWorldSurface());
    }

    private RegionDataStore removeFromL2(long key) {
        l2Lock.lock();
        try {
            return l2.remove(key);
        } finally {
            l2Lock.unlock();
        }
    }

    // ═══════════════════════════════════════════
    //  Key encoding
    // ═══════════════════════════════════════════

    private static long regionKey(int regionX, int regionZ) {
        return ((long) regionX << 32) | (regionZ & 0xFFFFFFFFL);
    }

    private static int decodeRegionX(long key) { return (int) (key >> 32); }
    private static int decodeRegionZ(long key) { return (int) key; }

    // ═══════════════════════════════════════════
    //  Metrics
    // ═══════════════════════════════════════════

    public long l1Hits() { return l1Hits.get(); }
    public long l2Hits() { return l2Hits.get(); }
    public long l3Hits() { return l3Hits.get(); }
    public long misses() { return misses.get(); }

    public int l2Size() {
        l2Lock.lock();
        try { return l2.size(); } finally { l2Lock.unlock(); }
    }

    public int l3Size() { return l3Heightmaps.size(); }
}
