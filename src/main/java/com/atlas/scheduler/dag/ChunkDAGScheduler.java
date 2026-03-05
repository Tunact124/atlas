package com.atlas.scheduler.dag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * DAG-based chunk generation scheduler.
 *
 * Each (chunkPos, targetStatus) combination is a node in a directed acyclic graph.
 * Edges represent spatial and sequential dependencies.
 */
public final class ChunkDAGScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/DAGScheduler");

    private static final int PRIORITY_LEVELS = 5;

    private final ConcurrentHashMap<Long, DAGNode> nodeMap = new ConcurrentHashMap<>(4096);
    private final Executor workerPool;
    private final AtomicLong nodesCreated = new AtomicLong(0);
    private final AtomicLong nodesCompleted = new AtomicLong(0);
    private volatile boolean running = true;

    public ChunkDAGScheduler(Executor workerPool) {
        this.workerPool = workerPool;
    }

    public static final class DAGNode {
        final long chunkPos;
        final ChunkGenStatus targetStatus;
        final AtomicInteger pendingDependencies;
        final List<DAGNode> dependents = new CopyOnWriteArrayList<>();
        volatile int priority;
        volatile Runnable task;
        final CompletableFuture<Void> future = new CompletableFuture<>();

        DAGNode(long chunkPos, ChunkGenStatus targetStatus, int depCount, int priority) {
            this.chunkPos = chunkPos;
            this.targetStatus = targetStatus;
            this.pendingDependencies = new AtomicInteger(depCount);
            this.priority = priority;
        }

        boolean onDependencySatisfied() {
            return pendingDependencies.decrementAndGet() == 0;
        }
    }

    public <T> CompletableFuture<T> requestChunk(int chunkX, int chunkZ,
                                                 ChunkGenStatus targetStatus,
                                                 int priority,
                                                 Supplier<CompletableFuture<T>> taskSupplier) {
        long pos = encodePos(chunkX, chunkZ);
        DAGNode node = getOrBuildNode(pos, targetStatus, priority);

        CompletableFuture<T> resultFuture = new CompletableFuture<>();

        node.task = () -> {
            try {
                CompletableFuture<T> inner = taskSupplier.get();
                inner.whenComplete((res, err) -> {
                    if (err != null) {
                        resultFuture.completeExceptionally(err);
                        node.future.completeExceptionally(err);
                    } else {
                        resultFuture.complete(res);
                        node.future.complete(null);
                    }
                    onNodeCompleted(node);
                });
            } catch (Throwable t) {
                resultFuture.completeExceptionally(t);
                node.future.completeExceptionally(t);
                onNodeCompleted(node);
            }
        };

        // If no pending dependencies, and task was just set, enqueue it
        if (node.pendingDependencies.get() == 0) {
            enqueueReady(node);
        }

        return resultFuture;
    }

    private DAGNode getOrBuildNode(long chunkPos, ChunkGenStatus status, int priority) {
        long key = nodeKey(chunkPos, status);
        DAGNode existing = nodeMap.get(key);
        if (existing != null) {
            return existing;
        }

        DAGNode newNode = new DAGNode(chunkPos, status, 0, priority);
        DAGNode racedNode = nodeMap.putIfAbsent(key, newNode);

        if (racedNode != null) {
            return racedNode;
        }

        nodesCreated.incrementAndGet();

        List<DAGNode> deps = buildDependencies(chunkPos, status, priority);
        newNode.pendingDependencies.set(deps.size());

        for (DAGNode dep : deps) {
            dep.dependents.add(newNode);
        }

        return newNode;
    }

    private List<DAGNode> buildDependencies(long chunkPos, ChunkGenStatus status, int priority) {
        ChunkGenStatus prereq = status.prerequisite();
        if (prereq == null) return List.of();

        List<DAGNode> deps = new ArrayList<>();
        deps.add(getOrBuildNode(chunkPos, prereq, priority));

        int radius = status.neighborReadRadius();
        if (radius > 0) {
            int cx = decodeChunkX(chunkPos);
            int cz = decodeChunkZ(chunkPos);
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    long neighborPos = encodePos(cx + dx, cz + dz);
                    deps.add(getOrBuildNode(neighborPos, prereq, priority));
                }
            }
        }
        return deps;
    }

    private void enqueueReady(DAGNode node) {
        if (!running) {
            node.future.completeExceptionally(new CancellationException("Scheduler shutdown"));
            onNodeCompleted(node);
            return;
        }
        // Submits dependents to the pool rather than executing them inline (Fix #3)
        workerPool.execute(() -> executeNode(node));
    }

    private void executeNode(DAGNode node) {
        if (!running) {
            node.future.completeExceptionally(new CancellationException("Scheduler shutdown"));
            onNodeCompleted(node);
            return;
        }
        if (node.task != null) {
            node.task.run();
        } else {
            node.future.completeExceptionally(new IllegalStateException("Executed node without task"));
            onNodeCompleted(node);
        }
    }

    private void onNodeCompleted(DAGNode node) {
        nodesCompleted.incrementAndGet();

        boolean failed = node.future.isCompletedExceptionally();

        for (DAGNode dependent : node.dependents) {
            if (failed) {
                dependent.future.completeExceptionally(new IllegalStateException("Dependency failed"));
                onNodeCompleted(dependent);
            } else if (dependent.onDependencySatisfied() && dependent.task != null) {
                enqueueReady(dependent); // Inline pool submission
            }
        }

        // Node recycling (Fix #4)
        nodeMap.remove(nodeKey(node.chunkPos, node.targetStatus));
    }

    public void promotePriority(int chunkX, int chunkZ, ChunkGenStatus targetStatus, int newPriority) {
        long pos = encodePos(chunkX, chunkZ);
        long key = nodeKey(pos, targetStatus);
        DAGNode node = nodeMap.get(key);
        if (node == null || node.priority <= newPriority) return;

        node.priority = newPriority;

        ChunkGenStatus prereq = targetStatus.prerequisite();
        if (prereq != null) {
            promotePriority(chunkX, chunkZ, prereq, newPriority);
            int radius = targetStatus.neighborReadRadius();
            if (radius > 0) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (dx == 0 && dz == 0) continue;
                        promotePriority(chunkX + dx, chunkZ + dz, prereq, newPriority);
                    }
                }
            }
        }
    }

    public void shutdown() {
        running = false;
        nodeMap.clear();
    }

    public long nodesCreated() { return nodesCreated.get(); }
    public long nodesCompleted() { return nodesCompleted.get(); }
    public int graphSize() { return nodeMap.size(); }

    private static long encodePos(int chunkX, int chunkZ) { return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL); }
    private static int decodeChunkX(long pos) { return (int) (pos >> 32); }
    private static int decodeChunkZ(long pos) { return (int) pos; }
    private static long nodeKey(long chunkPos, ChunkGenStatus status) { return chunkPos * 31 + status.ordinal(); }
}
