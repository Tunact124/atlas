package com.atlas.tick;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Executes catch-up tick bursts when a chunk is promoted to a higher TickTier.
 *
 * Per spec §6.2:
 *   - Cap: 100 catch-up ticks per promotion event (5s of simulated time)
 *   - Spread: across 5 real ticks (20 simulated per real tick)
 *   - Scope: random ticks + scheduled block ticks only (no entity replay)
 */
public final class CatchUpTickExecutor {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/CatchUp");

    /** Maximum simulated ticks per promotion event. */
    private static final int MAX_CATCH_UP_TICKS = 100;

    /** Number of real ticks to spread the catch-up across. */
    private static final int SPREAD_TICKS = 5;

    /** Simulated ticks executed per real tick during catch-up. */
    private static final int TICKS_PER_SPREAD = MAX_CATCH_UP_TICKS / SPREAD_TICKS;

    /**
     * Active catch-up sessions. Key = packed chunk position.
     * Value = remaining simulated ticks.
     */
    private final ConcurrentHashMap<Long, AtomicInteger> activeSessions = new ConcurrentHashMap<>();

    /**
     * Start a catch-up session for a chunk that was promoted.
     *
     * @param chunkKey packed chunk position (ChunkPos.toLong())
     * @param oldTier  the tier the chunk was in
     * @param newTier  the tier the chunk is being promoted to
     */
    public void onPromotion(long chunkKey, TickTier oldTier, TickTier newTier) {
        if (!newTier.isHigherThan(oldTier)) return;

        // Estimate missed ticks based on tier intervals and a default off-screen duration
        int missedTicks = estimateMissedTicks(oldTier);
        int catchUpTicks = Math.min(missedTicks, MAX_CATCH_UP_TICKS);

        if (catchUpTicks <= 0) return;

        activeSessions.put(chunkKey, new AtomicInteger(catchUpTicks));
        LOGGER.debug("Catch-up started for chunk {}: {} simulated ticks", chunkKey, catchUpTicks);
    }

    /**
     * Called once per server tick. Processes one spread-slice of catch-up
     * ticks for all active sessions.
     *
     * @param tickExecutor callback that executes N simulated ticks for a chunk
     */
    public void tick(CatchUpTickCallback tickExecutor) {
        if (activeSessions.isEmpty()) return;

        activeSessions.forEach((chunkKey, remaining) -> {
            int toExecute = Math.min(TICKS_PER_SPREAD, remaining.get());
            if (toExecute <= 0) {
                activeSessions.remove(chunkKey);
                return;
            }

            try {
                tickExecutor.executeSimulatedTicks(chunkKey, toExecute);
            } catch (Throwable t) {
                LOGGER.error("Catch-up tick failed for chunk {}", chunkKey, t);
            }

            int left = remaining.addAndGet(-toExecute);
            if (left <= 0) {
                activeSessions.remove(chunkKey);
                LOGGER.debug("Catch-up complete for chunk {}", chunkKey);
            }
        });
    }

    /** Cancel a pending catch-up (e.g., chunk unloaded again). */
    public void cancel(long chunkKey) {
        activeSessions.remove(chunkKey);
    }

    public int activeSessionCount() {
        return activeSessions.size();
    }

    @FunctionalInterface
    public interface CatchUpTickCallback {
        /** Execute N simulated random ticks + scheduled ticks for the chunk. */
        void executeSimulatedTicks(long chunkKey, int tickCount);
    }

    private static int estimateMissedTicks(TickTier oldTier) {
        return switch (oldTier) {
            case NONE -> MAX_CATCH_UP_TICKS;
            case MINIMAL -> 60;
            case REDUCED -> 20;
            case FULL -> 0;
        };
    }
}
