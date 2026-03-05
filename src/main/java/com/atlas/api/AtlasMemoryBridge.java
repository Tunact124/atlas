package com.atlas.api;

/**
 * Bridge for Vapor / Memory Guardian. Allows injection of off-heap
 * ByteBuffer providers for chunk serialization, eliminating GC pressure.
 */
public interface AtlasMemoryBridge {

    /**
     * Provide an off-heap ByteBuffer allocator for serialization.
     * If not called, ATLAS uses on-heap thread-local buffers.
     */
    void setSerializationBufferProvider(BufferProvider provider);
}
