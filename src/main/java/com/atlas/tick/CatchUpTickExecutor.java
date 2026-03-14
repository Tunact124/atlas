package com.atlas.tick;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class CatchUpTickExecutor {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/CatchUp");

    private static final int MAX_CATCH_UP_TICKS = 100;

    private static final int SPREAD_TICKS = 5;

    private static final int TICKS_PER_SPREAD = MAX_CATCH_UP_TICKS / SPREAD_TICKS;

    private final ConcurrentHashMap<Long, AtomicInteger> activeSessions = new ConcurrentHashMap<>();

    public void onPromotion(long chunkKey, TickTier oldTier, TickTier newTier) {
        if (!newTier.isHigherThan(oldTier)) return;

        int missedTicks = estimateMissedTicks(oldTier);
        int catchUpTicks = Math.min(missedTicks, MAX_CATCH_UP_TICKS);

        if (catchUpTicks <= 0) return;

        activeSessions.put(chunkKey, new AtomicInteger(catchUpTicks));
        LOGGER.debug("Catch-up started for chunk {}: {} simulated ticks", chunkKey, catchUpTicks);
    }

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

    public void cancel(long chunkKey) {
        activeSessions.remove(chunkKey);
    }

    public int activeSessionCount() {
        return activeSessions.size();
    }

    @FunctionalInterface
    public interface CatchUpTickCallback {
         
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
