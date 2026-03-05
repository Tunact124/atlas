package com.atlas.memory;

import com.atlas.config.AtlasConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Owns the off-heap native memory budget for NBT I/O and generation
 * scratchpads.
 */
public final class OffHeapArenaManager {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/OffHeap");

    public static final int CHUNK_BUFFER_SIZE = 1024 * 128; // 128 KB per chunk usually
    private static final ConcurrentLinkedQueue<ByteBuffer> POOL = new ConcurrentLinkedQueue<>();
    private static final AtomicLong allocatedBytes = new AtomicLong(0);

    private OffHeapArenaManager() {
    }

    public static ByteBuffer claimBuffer() {
        ByteBuffer buf = POOL.poll();
        if (buf != null) {
            buf.clear();
            return buf;
        }

        long budget = AtlasConfig.get().offHeapBudgetMb * 1024L * 1024L;
        if (allocatedBytes.get() + CHUNK_BUFFER_SIZE > budget) {
            LOGGER.warn("Off-heap budget exceeded ({} MB). Falling back to on-heap allocation.",
                    AtlasConfig.get().offHeapBudgetMb);
            return ByteBuffer.allocate(CHUNK_BUFFER_SIZE);
        }

        allocatedBytes.addAndGet(CHUNK_BUFFER_SIZE);
        return ByteBuffer.allocateDirect(CHUNK_BUFFER_SIZE);
    }

    public static void releaseBuffer(ByteBuffer buffer) {
        if (buffer.isDirect() && buffer.capacity() == CHUNK_BUFFER_SIZE) {
            POOL.offer(buffer);
        }
    }
}
