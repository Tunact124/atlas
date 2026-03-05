package com.atlas.scheduler;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkPriorityTest {

    @Test
    void testPriorityOrdering() {
        assertTrue(ChunkPriority.CRITICAL.ordinal() < ChunkPriority.NORMAL.ordinal());
        assertTrue(ChunkPriority.NORMAL.ordinal() < ChunkPriority.BACKGROUND.ordinal());
    }
}
