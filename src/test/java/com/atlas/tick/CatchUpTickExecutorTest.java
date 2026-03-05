package com.atlas.tick;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class CatchUpTickExecutorTest {

    @Test
    void promotionStartsSession() {
        CatchUpTickExecutor executor = new CatchUpTickExecutor();
        executor.onPromotion(100L, TickTier.NONE, TickTier.FULL);

        assertEquals(1, executor.activeSessionCount());
    }

    @Test
    void noSessionForSameTier() {
        CatchUpTickExecutor executor = new CatchUpTickExecutor();
        executor.onPromotion(100L, TickTier.FULL, TickTier.FULL);

        assertEquals(0, executor.activeSessionCount());
    }

    @Test
    void noSessionForDemotion() {
        CatchUpTickExecutor executor = new CatchUpTickExecutor();
        executor.onPromotion(100L, TickTier.FULL, TickTier.NONE);

        assertEquals(0, executor.activeSessionCount());
    }

    @Test
    void ticksSpreadAcrossMultipleRealTicks() {
        CatchUpTickExecutor executor = new CatchUpTickExecutor();
        executor.onPromotion(100L, TickTier.NONE, TickTier.FULL);

        AtomicInteger totalTicks = new AtomicInteger(0);
        int realTicks = 0;

        while (executor.activeSessionCount() > 0 && realTicks < 20) {
            executor.tick((chunkKey, tickCount) -> {
                assertEquals(100L, chunkKey);
                totalTicks.addAndGet(tickCount);
            });
            realTicks++;
        }

        // Should complete within 5 real ticks (100 ticks / 20 per spread)
        assertTrue(realTicks <= 5, "Should complete in at most 5 real ticks, took " + realTicks);
        assertEquals(100, totalTicks.get(), "Should execute exactly 100 catch-up ticks");
    }

    @Test
    void cancelRemovesSession() {
        CatchUpTickExecutor executor = new CatchUpTickExecutor();
        executor.onPromotion(100L, TickTier.NONE, TickTier.FULL);
        assertEquals(1, executor.activeSessionCount());

        executor.cancel(100L);
        assertEquals(0, executor.activeSessionCount());
    }

    @Test
    void reducedToFullHasFewerTicks() {
        CatchUpTickExecutor executor = new CatchUpTickExecutor();
        executor.onPromotion(200L, TickTier.REDUCED, TickTier.FULL);

        AtomicInteger totalTicks = new AtomicInteger(0);
        for (int i = 0; i < 10; i++) {
            executor.tick((chunkKey, tickCount) -> totalTicks.addAndGet(tickCount));
        }

        // REDUCED → FULL should be fewer ticks than NONE → FULL
        assertTrue(totalTicks.get() <= 20,
                "REDUCED→FULL catch-up should be ≤20, got " + totalTicks.get());
        assertTrue(totalTicks.get() > 0, "Should have some catch-up ticks");
    }
}
