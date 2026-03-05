package com.atlas.scheduler;

import org.junit.jupiter.api.Test;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class MidTickExecutorTest {

    @Test
    void executesTasksWithinBudget() {
        ConcurrentLinkedQueue<Runnable> queue = new ConcurrentLinkedQueue<>();
        AtomicInteger counter = new AtomicInteger(0);
        for (int i = 0; i < 10; i++) {
            queue.add(counter::incrementAndGet);
        }

        MidTickExecutor executor = new MidTickExecutor(queue);
        // 100ms budget — plenty for 10 trivial tasks
        int executed = executor.execute(100_000_000L);

        assertEquals(10, executed);
        assertEquals(10, counter.get());
        assertTrue(queue.isEmpty());
    }

    @Test
    void stopsWhenQueueEmpty() {
        ConcurrentLinkedQueue<Runnable> queue = new ConcurrentLinkedQueue<>();
        queue.add(() -> {});

        MidTickExecutor executor = new MidTickExecutor(queue);
        int executed = executor.execute(100_000_000L);

        assertEquals(1, executed);
        assertEquals(1, executor.getLastTasksExecuted()); // verify via getter
    }

    @Test
    void skipsWhenBudgetTooSmall() {
        ConcurrentLinkedQueue<Runnable> queue = new ConcurrentLinkedQueue<>();
        queue.add(() -> {});

        MidTickExecutor executor = new MidTickExecutor(queue);
        // Budget below minimum threshold (50µs)
        int executed = executor.execute(1_000L);

        assertEquals(0, executed);
        assertFalse(queue.isEmpty(), "Task should remain in queue");
    }

    @Test
    void handlesTaskFailureGracefully() {
        ConcurrentLinkedQueue<Runnable> queue = new ConcurrentLinkedQueue<>();
        AtomicInteger counter = new AtomicInteger(0);
        queue.add(() -> { throw new RuntimeException("test failure"); });
        queue.add(counter::incrementAndGet);

        MidTickExecutor executor = new MidTickExecutor(queue);
        // 5 second budget (5_000_000_000L) to ensure logging the exception doesn't consume it
        int executed = executor.execute(5_000_000_000L);

        // Both tasks should be attempted — failure doesn't stop the executor
        assertEquals(2, executed);
        assertEquals(1, counter.get());
    }

    @Test
    void emptyQueueReturnsZero() {
        ConcurrentLinkedQueue<Runnable> queue = new ConcurrentLinkedQueue<>();
        MidTickExecutor executor = new MidTickExecutor(queue);
        assertEquals(0, executor.execute(100_000_000L));
    }
}
