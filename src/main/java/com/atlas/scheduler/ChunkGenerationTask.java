package com.atlas.scheduler;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RecursiveAction;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class ChunkGenerationTask extends RecursiveAction implements Comparable<ChunkGenerationTask> {

    private final long key;
    private final ChunkPos position;
    private final ChunkStatus targetStatus;
    private final ChunkPriority priority;
    private final Runnable work;
    private final AtomicReference<TaskState> state = new AtomicReference<>(TaskState.PENDING);
    private final long createdAtNanos;

    private final int readRadius;
    private final int writeRadius;

    private final AtomicInteger remainingDeps;
    private final List<ChunkGenerationTask> dependents = new CopyOnWriteArrayList<>();

    public enum TaskState {
        PENDING, RUNNING, COMPLETED, FAILED
    }

    public ChunkGenerationTask(ChunkPos position,
                               ChunkStatus targetStatus,
                               ChunkPriority priority,
                               Runnable work) {
        this.position = position;
        this.targetStatus = targetStatus;
        this.priority = priority;
        this.work = work;
        this.createdAtNanos = System.nanoTime();

        ChunkStatusDependencies.StatusFootprint footprint = ChunkStatusDependencies.getFootprint(targetStatus);
        this.readRadius = footprint.readRadius();
        this.writeRadius = footprint.writeRadius();
        this.remainingDeps = new AtomicInteger(0);

        this.key = ((long) position.toLong() << 8) | (targetStatus.getIndex() & 0xFF);
    }

    @Override
    protected void compute() {
        if (!state.compareAndSet(TaskState.PENDING, TaskState.RUNNING))
            return;

        try {
            work.run();
            state.set(TaskState.COMPLETED);
            notifyDependents();
        } catch (Throwable t) {
            state.set(TaskState.FAILED);
            notifyDependents();
            completeExceptionally(t);
        }
    }

    public void addDependency() {
        remainingDeps.incrementAndGet();
    }

    public void addDependent(ChunkGenerationTask dependent) {
        dependents.add(dependent);
    }

    private volatile AtlasThreadPoolManager poolManagerRef;

    public void onDependencyComplete(AtlasThreadPoolManager poolManager) {
        this.poolManagerRef = poolManager;
        if (remainingDeps.decrementAndGet() == 0) {
            poolManager.submitByPriority(priority, this::compute);
        }
    }

    private void notifyDependents() {
        for (ChunkGenerationTask dependent : dependents) {
            AtlasThreadPoolManager pm = this.poolManagerRef;
            if (pm != null) {
                dependent.onDependencyComplete(pm);
            } else {
                // Fallback: decrement without auto-submit (should not happen in normal flow)
                dependent.remainingDeps.decrementAndGet();
            }
        }
    }

    public boolean isReady() {
        return remainingDeps.get() == 0 && state.get() == TaskState.PENDING;
    }

    @Override
    public int compareTo(ChunkGenerationTask other) {
        int priorityCompare = Integer.compare(this.priority.ordinal(), other.priority.ordinal());
        if (priorityCompare != 0)
            return priorityCompare;
        return Long.compare(this.createdAtNanos, other.createdAtNanos);
    }

    public long getKey() {
        return key;
    }

    public ChunkPos getPosition() {
        return position;
    }

    public ChunkStatus getTargetStatus() {
        return targetStatus;
    }

    public ChunkPriority getPriority() {
        return priority;
    }

    public TaskState getTaskState() {
        return state.get();
    }

    public int getReadRadius() {
        return readRadius;
    }

    public int getWriteRadius() {
        return writeRadius;
    }

    public int getRemainingDeps() {
        return remainingDeps.get();
    }
}
