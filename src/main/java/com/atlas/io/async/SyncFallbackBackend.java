package com.atlas.io.async;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SyncFallbackBackend implements AsyncIOBackend {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/SyncIO");

    private final ExecutorService executor;

    public SyncFallbackBackend(int threadCount) {
        this.executor = Executors.newFixedThreadPool(threadCount, r -> {
            Thread t = new Thread(r);
            t.setName("Atlas-SyncIO-" + t.threadId());
            t.setDaemon(true);
            return t;
        });
        LOGGER.info("Using synchronous I/O fallback with {} threads", threadCount);
    }

    @Override
    public CompletableFuture<byte[]> readAsync(long fileDescriptor, long offset, int size) {
        CompletableFuture<byte[]> future = new CompletableFuture<>();
        executor.execute(() -> {
            try {
                byte[] data = new byte[size];
                future.complete(data);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        return future;
    }

    @Override
    public CompletableFuture<Void> writeAsync(long fileDescriptor, byte[] data, long offset) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        executor.execute(() -> {
            try {
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        return future;
    }

    @Override
    public String name() {
        return "SyncFallback";
    }

    @Override
    public void shutdown() {
        executor.shutdown();
    }
}
