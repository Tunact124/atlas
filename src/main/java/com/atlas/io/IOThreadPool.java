package com.atlas.io;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Dedicated I/O thread pool, separate from the generation pool.
 * Deliberately small: disk I/O benefits from limited concurrency
 * to avoid thrashing, especially on spinning disks.
 *
 * Pool size = max(1, min(4, availableProcessors / 4))
 */
public final class IOThreadPool {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/IO");
    private static final int MIN_THREADS = 1;
    private static final int MAX_THREADS = 4;
    private static final int DIVISOR = 4;
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 30;

    private final ExecutorService executor;
    private final int threadCount;

    public IOThreadPool(int threadCount) {
        if (threadCount < MIN_THREADS) {
            throw new IllegalArgumentException(
                    "I/O thread count must be at least " + MIN_THREADS + ", got " + threadCount);
        }
        this.threadCount = threadCount;
        this.executor = Executors.newFixedThreadPool(threadCount, r -> {
            Thread thread = new Thread(r);
            thread.setName("Atlas-IO-" + thread.threadId());
            thread.setDaemon(true);
            return thread;
        });
        LOGGER.info("I/O thread pool created: {} threads", threadCount);
    }

    public static IOThreadPool createAutoSized() {
        int cores = Runtime.getRuntime().availableProcessors();
        int size = Math.max(MIN_THREADS, Math.min(MAX_THREADS, cores / DIVISOR));
        return new IOThreadPool(size);
    }

    public void submit(Runnable task) {
        executor.submit(task);
    }

    public int getThreadCount() {
        return threadCount;
    }

    /** Blocks until all pending I/O completes or timeout expires. */
    public void shutdown() {
        LOGGER.info("Shutting down I/O thread pool...");
        executor.shutdown();
        try {
            // I/O shutdown gets more time — must flush all pending writes
            if (!executor.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                LOGGER.warn("I/O pool did not terminate in {}s — forcing shutdown. DATA MAY BE LOST.",
                        SHUTDOWN_TIMEOUT_SECONDS);
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            LOGGER.error("I/O shutdown interrupted — forcing immediate shutdown. DATA MAY BE LOST.");
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        LOGGER.info("I/O thread pool shut down");
    }
}
