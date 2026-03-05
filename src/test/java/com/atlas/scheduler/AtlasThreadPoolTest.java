package com.atlas.scheduler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the AtlasThreadPool to ensure correct auto-sizing and clean shutdown.
 */
class AtlasThreadPoolTest {

    private AtlasThreadPool pool;

    @AfterEach
    void tearDown() {
        if (pool != null && !pool.isShutdown()) {
            pool.shutdown();
        }
    }

    @Test
    void testAutoSizedOrMinimum() {
        pool = AtlasThreadPool.createAutoSized();
        assertTrue(pool.getThreadCount() >= 2);

        pool.shutdown();
        assertTrue(pool.isShutdown());
    }
}
