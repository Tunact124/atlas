package com.atlas.generation.pool;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GenerationContextPoolTest {

    @Test
    void bufferSizesMatchMinecraftDimensions() {
        assertEquals(98304, GenerationContext.BLOCK_BUFFER_SIZE);   // 16×16×384
        assertEquals(98304, GenerationContext.DENSITY_BUFFER_SIZE); // 16×16×384
        assertEquals(256, GenerationContext.HEIGHTMAP_BUFFER_SIZE); // 16×16
        assertEquals(1536, GenerationContext.BIOME_BUFFER_SIZE);    // 4×4×96
        assertEquals(2425, GenerationContext.NOISE_COLUMN_SIZE);    // 5×5×97
    }

    @Test
    void acquireReturnsCleanContext() {
        GenerationContext ctx = GenerationContextPool.acquire();
        assertNotNull(ctx);

        // Modify a buffer
        ctx.blockPalette()[0] = 42;
        ctx.markBlocksDirty(1);

        // Re-acquire should reset
        GenerationContext ctx2 = GenerationContextPool.acquire();
        assertSame(ctx, ctx2, "ThreadLocal should return same instance");
        assertEquals(0, ctx2.blockPalette()[0], "Buffer should be cleared after reset");
    }

    @Test
    void dirtyTrackingClearsOnlyUsedRange() {
        GenerationContext ctx = GenerationContextPool.acquire();

        // Dirty first 10 elements
        for (int i = 0; i < 10; i++) {
            ctx.blockPalette()[i] = i + 1;
        }
        ctx.markBlocksDirty(10);

        // Also write far into density buffer
        ctx.densityBuffer()[50000] = 3.14;
        ctx.markDensityDirty(50001);

        // Reset should clear dirty ranges
        ctx.reset();
        assertEquals(0, ctx.blockPalette()[0]);
        assertEquals(0, ctx.blockPalette()[9]);
        assertEquals(0.0, ctx.densityBuffer()[50000]);
    }

    @Test
    void reuseCountIncrements() {
        GenerationContext ctx = GenerationContextPool.acquire();
        long initial = ctx.reuseCount();

        GenerationContextPool.acquire(); // triggers reset
        assertEquals(initial + 1, ctx.reuseCount());

        GenerationContextPool.acquire();
        assertEquals(initial + 2, ctx.reuseCount());
    }

    @Test
    void memoryFootprintIsReasonable() {
        GenerationContext ctx = new GenerationContext();
        long footprint = ctx.memoryFootprint();
        // ~1.5-2 MB is expected
        assertTrue(footprint > 1_000_000, "Footprint should be > 1MB");
        assertTrue(footprint < 5_000_000, "Footprint should be < 5MB");
    }

    @Test
    void evictRemovesContext() {
        GenerationContext ctx1 = GenerationContextPool.acquire();
        GenerationContextPool.evict();

        // After evict, acquire creates a new context
        GenerationContext ctx2 = GenerationContextPool.acquire();
        // New context may or may not be same object depending on GC,
        // but its reuse count should be 1 (incremented during acquire() -> reset())
        assertEquals(1, ctx2.reuseCount());
    }

    @Test
    void metricsTrack() {
        long beforeAcq = GenerationContextPool.acquisitions();
        GenerationContextPool.acquire();
        assertTrue(GenerationContextPool.acquisitions() > beforeAcq);
        assertTrue(GenerationContextPool.contextsCreated() > 0);
    }
}
