package com.atlas.diagnostics;

import java.time.Duration;

/**
 * Runs periodically on a virtual thread to sample memory metadata (not actual heap references) 
 * for known vanilla Minecraft memory leak vectors.
 */
public final class LeakDetector {

    private static final int POI_ENTRY_THRESHOLD_PER_CHUNK = 15; // Unusually high density suggests unloading failure
    private static final long NATIVE_MEMORY_DANGER_THRESHOLD_MB = 1024; // 1GB of off-heap buffer retention

    private final Thread monitorThread;
    private volatile boolean running = true;

    public LeakDetector() {
        this.monitorThread = Thread.ofVirtual()
                .name("Atlas-LeakDetector")
                .start(this::monitorLoop);
    }

    private void monitorLoop() {
        while (this.running) {
            try {
                Thread.sleep(Duration.ofSeconds(30).toMillis());
                evaluateState();
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void evaluateState() {
        final int loadedChunks = getApproximateLoadedChunks();

        // Check 1: POI Manager Leak (LEAK-001)
        final long totalPoiEntries = countPoiEntries();
        if (loadedChunks > 0 && (totalPoiEntries / loadedChunks) > POI_ENTRY_THRESHOLD_PER_CHUNK) {
            emitEvent("POI_MANAGER_UNLOAD_FAILURE", totalPoiEntries, loadedChunks * 2L, loadedChunks);
        }

        // Check 2: Native Arena Leaks (LEAK-006)
        final long offHeapBytes = getAtlasAllocatedForeignMemory();
        if (offHeapBytes > (NATIVE_MEMORY_DANGER_THRESHOLD_MB * 1024 * 1024)) {
            emitEvent("NATIVE_ARENA_EXHAUSTION", offHeapBytes, 512L * 1024 * 1024, loadedChunks);
        }
    }

    private void emitEvent(final String type, final long current, final long baseline, final int chunks) {
        final AtlasMemoryGrowthEvent event = new AtlasMemoryGrowthEvent(type, current, baseline, chunks);
        if (event.isEnabled()) {
            event.commit();
        }
    }

    public void shutdown() {
        this.running = false;
        this.monitorThread.interrupt();
    }

    // Stubs for integration with appropriate engine managers
    private int getApproximateLoadedChunks() { return 1500; }
    private long countPoiEntries() { return 0L; }
    private long getAtlasAllocatedForeignMemory() { return 0L; }
}
