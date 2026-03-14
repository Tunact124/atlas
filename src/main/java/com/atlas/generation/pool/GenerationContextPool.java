package com.atlas.generation.pool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.ref.Cleaner;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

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

    public static GenerationContext acquire() {
        GenerationContext ctx = THREAD_LOCAL.get();
        ctx.reset();
        acquisitions.incrementAndGet();
        return ctx;
    }

    public static void release(GenerationContext ctx) {
         
    }

    public static void evict() {
        THREAD_LOCAL.remove();
    }

    public static int contextsCreated() {
        return contextsCreated.get();
    }

    public static long acquisitions() {
        return acquisitions.get();
    }

    public static long estimatedTotalMemory() {
         
        return (long) contextsCreated.get() * new GenerationContext().memoryFootprint();
    }
}
