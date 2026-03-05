package com.atlas.scheduler;

import com.atlas.config.AtlasConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class AtlasThreadPoolManager {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/ThreadPoolManager");

    private static final int MINIMUM_GEN_THREADS = 2;
    private static final int RESERVED_CORES = 2;
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 10;

    private final AtomicReference<ForkJoinPool> generationPoolRef;
    private final ExecutorService ioPool;
    private final ExecutorService promotionDemotionPool;
    private final ExecutorService urgentPool;
    private final ExecutorService lightingPool;

    private final int baseGenerationThreadCount;
    private volatile int currentGenerationThreadTarget;

    public AtlasThreadPoolManager(AtlasConfig config) {
        int cores = Runtime.getRuntime().availableProcessors();
        this.baseGenerationThreadCount = config.resolvedThreadCount();
        this.currentGenerationThreadTarget = baseGenerationThreadCount;

        this.generationPoolRef = new AtomicReference<>(createNewGenerationPool(baseGenerationThreadCount));

        // Java 21 Virtual Threads for I/O
        this.ioPool = Executors.newVirtualThreadPerTaskExecutor();

        this.promotionDemotionPool = Executors.newFixedThreadPool(2, buildDaemonFactory("Atlas-Tier"));

        int urgentThreads = Math.max(1, Math.min(2, cores / 4));
        this.urgentPool = Executors.newFixedThreadPool(urgentThreads, buildDaemonFactory("Atlas-Urgent"));

        // Dedicated fixed thread pool for lighting
        int lightingThreads = 2; 
        this.lightingPool = Executors.newFixedThreadPool(lightingThreads, buildDaemonFactory("Atlas-Light"));

        LOGGER.info("Thread pools created: gen={}, io=virtual, tier=2, urgent={}, lighting={}",
                baseGenerationThreadCount, urgentThreads, lightingThreads);
    }

    private static ForkJoinPool createNewGenerationPool(int parallelism) {
        return new ForkJoinPool(
                parallelism,
                buildFactory("Atlas-Gen"),
                (t, e) -> LOGGER.error("Uncaught in generation thread {}: {}", t.getName(), e.getMessage(), e),
                true // asyncMode=true guarantees FIFO scheduling
        );
    }

    public void submitGeneration(Runnable task) {
        generationPoolRef.get().execute(task);
    }

    public void submitIO(Runnable task) {
        ioPool.execute(task);
    }

    public void submitTierTransition(Runnable task) {
        promotionDemotionPool.execute(task);
    }

    public void submitUrgent(Runnable task) {
        urgentPool.execute(task);
    }
    
    public void submitLighting(Runnable task) {
        lightingPool.execute(task);
    }

    public void submitByPriority(ChunkPriority priority, Runnable task) {
        switch (priority) {
            case CRITICAL -> urgentPool.execute(task);
            case HIGH, NORMAL, BACKGROUND, IDLE -> generationPoolRef.get().execute(task);
        }
    }

    public int baseThreadCount() {
        return baseGenerationThreadCount;
    }

    public int getGenerationActiveCount() {
        return generationPoolRef.get().getActiveThreadCount();
    }

    public long getGenerationQueuedCount() {
        return generationPoolRef.get().getQueuedTaskCount();
    }

    public void setGenerationThreadCount(int target) {
        int newTarget = Math.max(MINIMUM_GEN_THREADS, target);
        if (newTarget != currentGenerationThreadTarget) {
            this.currentGenerationThreadTarget = newTarget;
            ForkJoinPool newPool = createNewGenerationPool(newTarget);
            ForkJoinPool oldPool = generationPoolRef.getAndSet(newPool);
            // Drain old pool gracefully. It won't accept new tasks due to atomic reference swap
            oldPool.shutdown(); 
            LOGGER.info("Resized generation pool to {} threads via active pool swapping", newTarget);
        }
    }

    public int getGenerationThreadTarget() {
        return currentGenerationThreadTarget;
    }

    public void shutdown() {
        LOGGER.info("Shutting down all thread pools...");
        shutdownPool("generation", generationPoolRef.get());
        shutdownPool("io", ioPool);
        shutdownPool("tier", promotionDemotionPool);
        shutdownPool("urgent", urgentPool);
        shutdownPool("lighting", lightingPool);
        LOGGER.info("All thread pools shut down");
    }

    private void shutdownPool(String name, ExecutorService pool) {
        pool.shutdown();
        try {
            if (!pool.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                LOGGER.warn("{} pool did not terminate in {}s — forcing", name, SHUTDOWN_TIMEOUT_SECONDS);
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static ForkJoinPool.ForkJoinWorkerThreadFactory buildFactory(String prefix) {
        AtomicInteger counter = new AtomicInteger(0);
        return pool -> {
            ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
            thread.setName(prefix + "-" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
    }

    private static ThreadFactory buildDaemonFactory(String prefix) {
        AtomicInteger counter = new AtomicInteger(0);
        return r -> {
            Thread thread = new Thread(r);
            thread.setName(prefix + "-" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
    }
}
