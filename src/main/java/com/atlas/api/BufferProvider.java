package com.atlas.api;

import java.nio.ByteBuffer;
import java.util.function.Supplier;

@FunctionalInterface
public interface BufferProvider {

    ByteBuffer acquire(int minimumCapacity);

    static BufferProvider heap() {
        return ByteBuffer::allocate;
    }
}
