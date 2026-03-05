package com.atlas.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.TimeUnit;

public final class AtlasThreadPool {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/ThreadPool");
    private static final int MINIMUM_THREADS = 2;
    private static final int RESERVED_CORES = 2;
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 10;

    private final ForkJoinPool pool;
    private final int threadCount;

    public AtlasThreadPool(int threadCount) {
        if (threadCount < MINIMUM_THREADS) {
            throw new IllegalArgumentException(
                    "Thread count must be at least " + MINIMUM_THREADS + ", got " + threadCount);
        }
        this.threadCount = threadCount;
        this.pool = new ForkJoinPool(
                threadCount,
                buildFactory(),
                this::handleUncaughtException,
                true // async mode — FIFO ordering for submitted tasks
        );
        LOGGER.info("Generation thread pool created: {} threads (work-stealing, async FIFO)", threadCount);
    }

    public static AtlasThreadPool createAutoSized() {
        int cores = Runtime.getRuntime().availableProcessors();
        int size = Math.max(MINIMUM_THREADS, cores - RESERVED_CORES);
        return new AtlasThreadPool(size);
    }

    public <T> ForkJoinTask<T> submit(ForkJoinTask<T> task) {
        return pool.submit(task);
    }

    public void submit(Runnable task) {
        pool.submit(task);
    }

    public void execute(ForkJoinTask<?> task) {
        pool.execute(task);
    }

    public int getThreadCount() {
        return threadCount;
    }

    public int getActiveThreadCount() {
        return pool.getActiveThreadCount();
    }

    public int getQueuedTaskCount() {
        return (int) pool.getQueuedTaskCount();
    }

    public boolean isShutdown() {
        return pool.isShutdown();
    }

    public void shutdown() {
        LOGGER.info("Shutting down generation thread pool...");
        pool.shutdown();
        try {
            if (!pool.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                LOGGER.warn("Pool did not terminate in {}s — forcing shutdown", SHUTDOWN_TIMEOUT_SECONDS);
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
        LOGGER.info("Generation thread pool shut down");
    }

    private static ForkJoinPool.ForkJoinWorkerThreadFactory buildFactory() {
        return pool -> {
            ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
            thread.setName("Atlas-Gen-" + thread.getPoolIndex());
            thread.setDaemon(true);
            return thread;
        };
    }

    private void handleUncaughtException(Thread thread, Throwable throwable) {
        LOGGER.error("Uncaught exception in generation thread {}: {}",
                thread.getName(), throwable.getMessage(), throwable);
    }
}
