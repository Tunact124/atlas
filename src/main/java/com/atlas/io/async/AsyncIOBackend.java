package com.atlas.io.async;

import java.util.concurrent.CompletableFuture;

public interface AsyncIOBackend {

    CompletableFuture<byte[]> readAsync(long fileDescriptor, long offset, int size);

    CompletableFuture<Void> writeAsync(long fileDescriptor, byte[] data, long offset);

    String name();

    void shutdown();
}
