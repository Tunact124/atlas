package com.atlas.api;

import java.nio.ByteBuffer;
import java.util.function.Supplier;

/**
 * Provides ByteBuffer instances for chunk serialization. When Vapor/Memory
 * Guardian
 * is present, it supplies off-heap buffers from managed arenas. Otherwise ATLAS
 * uses on-heap thread-local buffers.
 */
@FunctionalInterface
public interface BufferProvider {

    /**
     * @param minimumCapacity minimum byte capacity required
     * @return a ByteBuffer with at least the requested capacity, position at 0
     */
    ByteBuffer acquire(int minimumCapacity);

    /** Default on-heap provider. Allocates a new buffer every call. */
    static BufferProvider heap() {
        return ByteBuffer::allocate;
    }
}
