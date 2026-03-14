package com.atlas.io.async;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

public final class VirtualThreadIOPool {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/VirtualIO");

    private final ExecutorService executor;
    private final AtomicLong submittedTasks = new AtomicLong(0);
    private final AtomicLong completedTasks = new AtomicLong(0);
    private final AtomicLong failedTasks = new AtomicLong(0);
    private volatile boolean shutdown = false;

    public VirtualThreadIOPool(String name) {
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
        LOGGER.info("Virtual thread I/O pool '{}' initialized", name);
    }

    public VirtualThreadIOPool() {
        this("atlas-io");
    }

    public <T> CompletableFuture<T> submitRead(java.util.concurrent.Callable<T> task) {
        if (shutdown) {
            return CompletableFuture.failedFuture(new IllegalStateException("Pool is shut down"));
        }

        submittedTasks.incrementAndGet();
        return CompletableFuture.supplyAsync(() -> {
            try {
                T result = task.call();
                completedTasks.incrementAndGet();
                return result;
            } catch (Throwable t) {
                failedTasks.incrementAndGet();
                LOGGER.error("Virtual I/O read task failed", t);
                throw new RuntimeException(t);
            }
        }, executor);
    }

    public CompletableFuture<Void> submitWrite(Runnable task) {
        if (shutdown) {
            return CompletableFuture.failedFuture(new IllegalStateException("Pool is shut down"));
        }

        submittedTasks.incrementAndGet();
        return CompletableFuture.runAsync(() -> {
            try {
                task.run();
                completedTasks.incrementAndGet();
            } catch (Throwable t) {
                failedTasks.incrementAndGet();
                LOGGER.error("Virtual I/O write task failed", t);
                throw new RuntimeException(t);
            }
        }, executor);
    }

    public void shutdown() {
        shutdown = true;
        LOGGER.info("Shutting down virtual I/O pool ({} submitted, {} completed, {} failed)",
                submittedTasks.get(), completedTasks.get(), failedTasks.get());
        executor.shutdown();
    }

    public void shutdownNow() {
        shutdown = true;
        executor.shutdownNow();
    }

    public long submittedTasks() { return submittedTasks.get(); }
    public long completedTasks() { return completedTasks.get(); }
    public long failedTasks() { return failedTasks.get(); }
    public boolean isShutdown() { return shutdown; }

    public long pendingTasks() {
        return submittedTasks.get() - completedTasks.get() - failedTasks.get();
    }
}
