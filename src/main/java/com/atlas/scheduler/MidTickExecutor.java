package com.atlas.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentLinkedQueue;

public final class MidTickExecutor {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/MidTick");

    private static final long MINIMUM_BUDGET_NANOS = 50_000L;

    private static final int MAX_TASKS_PER_PASS = 32;

    private final ConcurrentLinkedQueue<Runnable> criticalQueue;
    private volatile long lastExecutionNanos = 0;
    private volatile int lastTasksExecuted = 0;

    public MidTickExecutor(ConcurrentLinkedQueue<Runnable> criticalQueue) {
        this.criticalQueue = criticalQueue;
    }

    public int execute(long budgetNanos) {
        if (budgetNanos < MINIMUM_BUDGET_NANOS) return 0;
        if (criticalQueue.isEmpty()) return 0;

        long startNanos = System.nanoTime();
        long deadline = startNanos + budgetNanos;
        int executed = 0;

        while (executed < MAX_TASKS_PER_PASS && System.nanoTime() < deadline) {
            Runnable task = criticalQueue.poll();
            if (task == null) break;

            executed++;  
            try {
                task.run();
            } catch (Throwable t) {
                LOGGER.error("Mid-tick critical task failed", t);
            }
        }

        lastExecutionNanos = System.nanoTime() - startNanos;
        lastTasksExecuted = executed;
        return executed;
    }

    public long getLastExecutionNanos() {
        return lastExecutionNanos;
    }

    public int getLastTasksExecuted() {
        return lastTasksExecuted;
    }
}
