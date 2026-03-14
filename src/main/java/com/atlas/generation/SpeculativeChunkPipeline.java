package com.atlas.generation;

import com.atlas.scheduler.ChunkGenerationScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class SpeculativeChunkPipeline {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Speculative");

    private static final int SPECULATION_DEPTH = 2;

    private final ConcurrentHashMap<Long, SpeculativeResult> inFlight = new ConcurrentHashMap<>();
    private final AtomicLong speculationsStarted = new AtomicLong(0);
    private final AtomicLong speculationsHit = new AtomicLong(0);
    private final AtomicLong speculationsMissed = new AtomicLong(0);

    public SpeculativeResult claim(int chunkX, int chunkZ) {
        long key = chunkKey(chunkX, chunkZ);
        SpeculativeResult result = inFlight.remove(key);
        if (result != null && result.isValid()) {
            speculationsHit.incrementAndGet();
            LOGGER.debug("Speculation hit for chunk ({}, {})", chunkX, chunkZ);
            return result;
        } else {
            speculationsMissed.incrementAndGet();
            return null;
        }
    }

    public void speculate(int chunkX, int chunkZ, CompletableFuture<byte[]> generationFuture) {
        if (inFlight.size() >= SPECULATION_DEPTH * 16) {
             
            trimSpeculations();
        }

        long key = chunkKey(chunkX, chunkZ);
        SpeculativeResult result = new SpeculativeResult(chunkX, chunkZ, generationFuture);
        inFlight.put(key, result);
        speculationsStarted.incrementAndGet();
    }

    public void invalidate(int chunkX, int chunkZ) {
        long key = chunkKey(chunkX, chunkZ);
        SpeculativeResult result = inFlight.remove(key);
        if (result != null) {
            result.invalidate();
            LOGGER.debug("Invalidated speculation for chunk ({}, {})", chunkX, chunkZ);
        }
    }

    public void clear() {
        inFlight.values().forEach(SpeculativeResult::invalidate);
        inFlight.clear();
    }

    private void trimSpeculations() {
        long now = System.nanoTime();
        var iterator = inFlight.entrySet().iterator();
        int trimmed = 0;
        while (iterator.hasNext() && inFlight.size() > SPECULATION_DEPTH * 8) {
            var entry = iterator.next();
            if (entry.getValue().ageNanos(now) > 5_000_000_000L) {  
                entry.getValue().invalidate();
                iterator.remove();
                trimmed++;
            }
        }
        if (trimmed > 0) {
            LOGGER.debug("Trimmed {} stale speculations", trimmed);
        }
    }

    public long speculationsStarted() { return speculationsStarted.get(); }
    public long speculationsHit() { return speculationsHit.get(); }
    public long speculationsMissed() { return speculationsMissed.get(); }
    public int inFlightCount() { return inFlight.size(); }

    public double hitRate() {
        long total = speculationsHit.get() + speculationsMissed.get();
        return total == 0 ? 0 : (double) speculationsHit.get() / total;
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    public static final class SpeculativeResult {
        private final int chunkX;
        private final int chunkZ;
        private final CompletableFuture<byte[]> future;
        private final long startTimeNanos;
        private volatile boolean valid = true;

        SpeculativeResult(int chunkX, int chunkZ, CompletableFuture<byte[]> future) {
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.future = future;
            this.startTimeNanos = System.nanoTime();
        }

        public boolean isValid() { return valid && !future.isCancelled(); }
        public void invalidate() { valid = false; future.cancel(true); }

        public byte[] getResult() {
            return future.join();
        }

        public long ageNanos(long now) { return now - startTimeNanos; }
        public int chunkX() { return chunkX; }
        public int chunkZ() { return chunkZ; }
    }
}
