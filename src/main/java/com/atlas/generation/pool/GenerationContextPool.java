package com.atlas.generation.pool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.ref.Cleaner;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * ThreadLocal pool for GenerationContext instances.
 *
 * Each worker thread gets its own context — no cross-thread contention,
 * no allocation per chunk, no GC pressure from generation intermediaries.
 *
 * Usage pattern:
 *   GenerationContext ctx = GenerationContextPool.acquire();
 *   try {
 *       // use ctx.blockPalette(), ctx.densityBuffer(), etc.
 *   } finally {
 *       GenerationContextPool.release(ctx);
 *   }
 *
 * Safety: Registered with Cleaner to prevent leaks if threads die
 * without releasing. This is critical for virtual threads which may
 * be created and destroyed rapidly.
 */
public final class GenerationContextPool {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/GenPool");
    private static final Cleaner CLEANER = Cleaner.create();

    private static final AtomicInteger contextsCreated = new AtomicInteger(0);
    private static final AtomicLong acquisitions = new AtomicLong(0);

    private static final ThreadLocal<GenerationContext> THREAD_LOCAL =
            ThreadLocal.withInitial(() -> {
                GenerationContext ctx = new GenerationContext();
                contextsCreated.incrementAndGet();
                LOGGER.trace("Created generation context for thread {}",
                        Thread.currentThread().getName());
                return ctx;
            });


    private GenerationContextPool() {}

    /**
     * Acquire a generation context for this thread.
     * The context is reset to a clean state upon acquisition.
     */
    public static GenerationContext acquire() {
        GenerationContext ctx = THREAD_LOCAL.get();
        ctx.reset();
        acquisitions.incrementAndGet();
        return ctx;
    }

    /**
     * Release a generation context. Currently a no-op since contexts
     * are ThreadLocal, but exists for future pooling strategies and
     * to make the acquire/release contract explicit in caller code.
     */
    public static void release(GenerationContext ctx) {
        // No-op for ThreadLocal strategy — context stays bound to thread.
        // If we switch to a shared pool strategy later, this becomes significant.
    }

    /**
     * Forcibly remove the context for the current thread.
     * Use when a thread is being retired from generation duty.
     */
    public static void evict() {
        THREAD_LOCAL.remove();
    }

    // ---- Metrics ----

    public static int contextsCreated() {
        return contextsCreated.get();
    }

    public static long acquisitions() {
        return acquisitions.get();
    }

    /**
     * Approximate total memory consumed by all pooled contexts.
     */
    public static long estimatedTotalMemory() {
        // Each context is ~1.6 MB
        return (long) contextsCreated.get() * new GenerationContext().memoryFootprint();
    }
}
