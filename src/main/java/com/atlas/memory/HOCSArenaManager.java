package com.atlas.memory;

import com.atlas.config.AtlasConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Manages per-region off-heap arenas for HOCS tiered chunk storage.
 *
 * Each allocation returns a direct ByteBuffer (off-heap, no GC pressure).
 * When all chunks in a region are unloaded, the region's buffers are
 * dereferenced and cleaned via the JVM's direct buffer Cleaner.
 *
 * Uses ByteBuffer.allocateDirect() — stable Java 21 API, no --enable-preview.
 */
public final class HOCSArenaManager {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/HOCS");

    private static final int CHUNK_ALIGNMENT = SoASectionLayout.SIMD_ALIGNMENT;

    private final ConcurrentHashMap<Long, ConcurrentHashMap<Integer, ByteBuffer>> regionBuffers = new ConcurrentHashMap<>();
    private final AtomicLong totalAllocatedBytes = new AtomicLong(0);
    private final long maxOffHeapBytes;

    private volatile int hotRadius;
    private volatile int warmRadius;

    public HOCSArenaManager(AtlasConfig config) {
        this.maxOffHeapBytes = config.offHeapBudgetMb * 1024L * 1024L;
        this.hotRadius = config.hotRadius;
        this.warmRadius = config.warmRadius;
    }

    // ---- Region key encoding ----

    /** Pack region coordinates into a single long key. */
    public static long regionKey(int regionX, int regionZ) {
        return ((long) regionX << 32) | (regionZ & 0xFFFFFFFFL);
    }

    // ---- Allocation ----

    /** Allocate a direct ByteBuffer from the region's pool with budget enforcement. */
    public ByteBuffer allocateChunk(int regionX, int regionZ, int byteSize) {
        long current = totalAllocatedBytes.get();
        if (current + byteSize > maxOffHeapBytes) {
            LOGGER.warn("Off-heap budget exceeded ({} MB). Cannot allocate {} bytes.",
                    maxOffHeapBytes / (1024 * 1024), byteSize);
            return null;
        }

        // Align size up to CHUNK_ALIGNMENT
        int alignedSize = (byteSize + CHUNK_ALIGNMENT - 1) & ~(CHUNK_ALIGNMENT - 1);

        ByteBuffer buffer = ByteBuffer.allocateDirect(alignedSize).order(ByteOrder.LITTLE_ENDIAN);
        totalAllocatedBytes.addAndGet(alignedSize);

        long key = regionKey(regionX, regionZ);
        regionBuffers.computeIfAbsent(key, k -> new ConcurrentHashMap<>())
                .put(System.identityHashCode(buffer), buffer);

        return buffer;
    }

    /**
     * Allocate a warm section buffer (no region context — uses default region).
     */
    public ByteBuffer allocateWarmSection(int byteSize) {
        return allocateChunk(0, 0, byteSize);
    }

    /** Close and remove all buffers for a region. */
    public void closeRegionArena(int regionX, int regionZ) {
        long key = regionKey(regionX, regionZ);
        ConcurrentHashMap<Integer, ByteBuffer> buffers = regionBuffers.remove(key);
        if (buffers != null) {
            LOGGER.debug("Closing arena for region ({}, {}), {} buffers", regionX, regionZ, buffers.size());
            buffers.clear(); // Direct buffers are reclaimed by Cleaner
        }
    }

    // ---- Metrics ----

    public long totalAllocatedBytes() {
        return totalAllocatedBytes.get();
    }

    public int activeRegionCount() {
        return regionBuffers.size();
    }

    // ---- Radii management ----

    public int getHotRadius() {
        return hotRadius;
    }

    public int getWarmRadius() {
        return warmRadius;
    }

    public void shrinkHotRadius(int amount) {
        int newRadius = Math.max(2, hotRadius - amount);
        if (newRadius != hotRadius) {
            LOGGER.info("Hot radius shrunk: {} -> {}", hotRadius, newRadius);
            hotRadius = newRadius;
        }
    }

    public void expandHotRadius(int amount) {
        int configMax = AtlasConfig.get().hotRadius;
        int newRadius = Math.min(configMax, hotRadius + amount);
        if (newRadius != hotRadius) {
            LOGGER.info("Hot radius expanded: {} -> {}", hotRadius, newRadius);
            hotRadius = newRadius;
        }
    }

    public void emergencyDemoteAll() {
        LOGGER.warn("EMERGENCY: forcing demotion of all non-essential chunks to cold tier");
    }

    // ---- Shutdown ----

    public void shutdown() {
        LOGGER.info("Closing all HOCS region arenas ({} regions, {} bytes allocated)",
                regionBuffers.size(), totalAllocatedBytes.get());
        regionBuffers.values().forEach(ConcurrentHashMap::clear);
        regionBuffers.clear();
        totalAllocatedBytes.set(0);
    }
}
