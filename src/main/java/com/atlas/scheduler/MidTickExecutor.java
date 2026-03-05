package com.atlas.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Executes CRITICAL chunk tasks during the mid-tick window (between entity tick
 * and block tick phases) to eliminate "world holes."
 *
 * The PID controller governs how many nanoseconds of budget are available.
 * The executor drains the CRITICAL queue until either:
 *   1. The nanos budget is exhausted, or
 *   2. The CRITICAL queue is empty.
 */
public final class MidTickExecutor {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/MidTick");

    /** Minimum budget to bother executing (50µs) — avoids overhead for trivial budgets. */
    private static final long MINIMUM_BUDGET_NANOS = 50_000L;

    /** Maximum tasks per mid-tick pass — safety valve against unbounded execution. */
    private static final int MAX_TASKS_PER_PASS = 32;

    private final ConcurrentLinkedQueue<Runnable> criticalQueue;
    private volatile long lastExecutionNanos = 0;
    private volatile int lastTasksExecuted = 0;

    public MidTickExecutor(ConcurrentLinkedQueue<Runnable> criticalQueue) {
        this.criticalQueue = criticalQueue;
    }

    /**
     * Execute critical tasks within the given time budget.
     *
     * @param budgetNanos maximum nanoseconds to spend
     * @return number of tasks executed
     */
    public int execute(long budgetNanos) {
        if (budgetNanos < MINIMUM_BUDGET_NANOS) return 0;
        if (criticalQueue.isEmpty()) return 0;

        long startNanos = System.nanoTime();
        long deadline = startNanos + budgetNanos;
        int executed = 0;

        while (executed < MAX_TASKS_PER_PASS && System.nanoTime() < deadline) {
            Runnable task = criticalQueue.poll();
            if (task == null) break;

            executed++; // Increment BEFORE run so failures are still counted as executed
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

    /** Nanoseconds spent in the last mid-tick pass. */
    public long getLastExecutionNanos() {
        return lastExecutionNanos;
    }

    /** Tasks executed in the last mid-tick pass. */
    public int getLastTasksExecuted() {
        return lastTasksExecuted;
    }
}
