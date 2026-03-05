package com.atlas.io;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WriteBehindBufferTest {

    @Test
    void testBatchAccumulationAndFlush() {
        AtomicInteger flushCount = new AtomicInteger();
        List<WriteBehindBuffer.PendingChunkWrite> flushedWrites = new ArrayList<>();

        WriteBehindBuffer buffer = new WriteBehindBuffer(10, (regionKey, writes) -> {
            flushCount.incrementAndGet();
            flushedWrites.addAll(writes);
        });

        // Add writes
        buffer.enqueue(new ChunkPos(0, 0), new byte[] { 1, 2, 3 });
        buffer.enqueue(new ChunkPos(0, 1), new byte[] { 4, 5, 6 });

        assertEquals(2, buffer.getPendingCount());

        buffer.flushAll();

        assertEquals(0, buffer.getPendingCount());
        assertEquals(1, flushCount.get()); // Both chunks belong to region (0,0)
        assertEquals(2, flushedWrites.size());
    }
}
