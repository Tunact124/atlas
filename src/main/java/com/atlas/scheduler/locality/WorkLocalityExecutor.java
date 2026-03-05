package com.atlas.scheduler.locality;

import net.minecraft.world.level.ChunkPos;

import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Wraps a standard ForkJoinPool to aggressively route tasks targeting specific chunks
 * to the exact worker thread handling that spatial region mathematically via Consistent Hashing.
 */
public final class WorkLocalityExecutor {

    private static final int MAX_LOCAL_QUEUE_DEPTH = 64;
    private static final int BATCH_DRAIN_SIZE = 8;

    private final ForkJoinPool backendPool;
    private final ConcurrentLinkedDeque<Runnable>[] workerQueues;
    private final ConcurrentLinkedDeque<Runnable> globalOverflowQueue;
    
    private final AtomicInteger activeWorkerCount;

    @SuppressWarnings("unchecked")
    public WorkLocalityExecutor(final ForkJoinPool pool, final int initialWorkers) {
        if (initialWorkers <= 0) throw new IllegalArgumentException("Initial workers must be positive");
        
        this.backendPool = pool;
        this.activeWorkerCount = new AtomicInteger(initialWorkers);
        this.globalOverflowQueue = new ConcurrentLinkedDeque<>();
        
        // Size to maximum theoretical pool size to avoid reallocation during resizing
        final int maxWorkers = 256; 
        this.workerQueues = new ConcurrentLinkedDeque[maxWorkers];
        for (int i = 0; i < maxWorkers; i++) {
            this.workerQueues[i] = new ConcurrentLinkedDeque<>();
        }
    }

    public void updateWorkerCount(final int newCount) {
        if (newCount <= 0 || newCount > this.workerQueues.length) {
            throw new IllegalArgumentException("Invalid worker count adjustment");
        }
        // Jump hash intrinsically minimizes shuffling. We do not eagerly migrate work, 
        // older queued tasks will just drain normally, while new tasks route optimally.
        this.activeWorkerCount.set(newCount);
    }

    /**
     * Submits a chunk-bound task, routing it physically to the worker handling that 32x32 region.
     */
    public void submit(final ChunkPos targetChunk, final Runnable task) {
        final long regionKey = JumpConsistentHash.computeRegionKey(targetChunk.x, targetChunk.z);
        final int targetWorkerIndex = JumpConsistentHash.computeBucket(regionKey, this.activeWorkerCount.get());

        final ConcurrentLinkedDeque<Runnable> targetQueue = this.workerQueues[targetWorkerIndex];

        if (targetQueue.size() >= MAX_LOCAL_QUEUE_DEPTH) {
            // Safety valve if a specific region becomes a severe hotspot
            this.globalOverflowQueue.offerLast(task);
            this.backendPool.execute(this::pollAndExecuteGlobal);
        } else {
            targetQueue.offerLast(task);
            this.backendPool.execute(() -> executeBatched(targetWorkerIndex));
        }
    }

    private void executeBatched(final int workerIndex) {
        final ConcurrentLinkedDeque<Runnable> localQueue = this.workerQueues[workerIndex];
        int executionCount = 0;

        // Drain up to BATCH_DRAIN_SIZE tasks from local cache-warm queue
        while (executionCount < BATCH_DRAIN_SIZE) {
            final Runnable task = localQueue.pollFirst();
            if (task == null) break;
            
            task.run();
            executionCount++;
        }

        // Steal from global overflow if we exhausted our local batch early
        if (executionCount < BATCH_DRAIN_SIZE) {
            pollAndExecuteGlobal();
        }
    }

    private void pollAndExecuteGlobal() {
        final Runnable task = this.globalOverflowQueue.pollFirst();
        if (task != null) {
            task.run();
        }
    }
}
