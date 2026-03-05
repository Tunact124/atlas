package com.atlas.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AtlasConfigTest {

    @Test
    void testDefaults() {
        AtlasConfig config = AtlasConfig.defaults();
        assertTrue(config.enabled);
        assertTrue(config.flushThreshold > 0);
        assertTrue(config.writeQueueLimit > 0);
        assertTrue(config.resolvedThreadCount() >= 2);
    }
}
