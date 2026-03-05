package com.atlas.scheduler.dag;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class ChunkDAGSchedulerTest {

    private ExecutorService pool;
    private ChunkDAGScheduler scheduler;

    @BeforeEach
    void setUp() {
        pool = Executors.newFixedThreadPool(4);
        scheduler = new ChunkDAGScheduler(pool);
    }

    @AfterEach
    void tearDown() {
        scheduler.shutdown();
        pool.shutdownNow();
    }

    @Test
    void requestEmptyChunkCompletesImmediately() throws Exception {
        CompletableFuture<Void> future = scheduler.requestChunk(0, 0, ChunkGenStatus.EMPTY, 2, 
                () -> CompletableFuture.completedFuture(null));

        future.get(5, TimeUnit.SECONDS);

        assertTrue(future.isDone());
        assertEquals(1, scheduler.nodesCompleted());
    }

    @Test
    void requestNoiseChunkBuildsDependencyChain() throws Exception {
        CompletableFuture<Void> future = scheduler.requestChunk(0, 0, ChunkGenStatus.NOISE, 2, 
                () -> CompletableFuture.completedFuture(null));

        // Wait for it to complete the chain
        future.get(5, TimeUnit.SECONDS);

        assertTrue(future.isDone());
    }

    @Test
    void featuresRequireNeighborDependencies() throws Exception {
        // FEATURES has neighborReadRadius=1, so it needs 8 neighbors at CARVERS status
        CompletableFuture<Void> dummyTask = new CompletableFuture<>();
        CompletableFuture<Void> future = scheduler.requestChunk(5, 5, ChunkGenStatus.FEATURES, 2, 
                () -> dummyTask);

        // Before dummyTask is completed, the graph should be populated with the neighbor requirements
        assertTrue(scheduler.graphSize() > 10,
                "FEATURES node should create neighbor dependency nodes, got " + scheduler.graphSize());
                
        // Cleanup so thread pool isn't stuck waiting
        scheduler.shutdown();
    }

    @Test
    void shutdownClearsState() {
        scheduler.requestChunk(0, 0, ChunkGenStatus.NOISE, 2, () -> new CompletableFuture<>()); // Hanging task
        assertTrue(scheduler.graphSize() > 0);

        scheduler.shutdown();
        assertEquals(0, scheduler.graphSize());
    }

    @Test
    void concurrentRequestsDoNotCorruptGraph() throws Exception {
        int threadCount = 8;
        int chunksPerThread = 10;
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int t = 0; t < threadCount; t++) {
            int startX = t * chunksPerThread;
            pool.execute(() -> {
                try {
                    for (int i = 0; i < chunksPerThread; i++) {
                        scheduler.requestChunk(startX + i, 0, ChunkGenStatus.SURFACE, 2, 
                                () -> CompletableFuture.completedFuture(null));
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(10, TimeUnit.SECONDS);

        assertTrue(scheduler.nodesCreated() > 0);
        // Graph size should return to zero, since everything completes immediately
        assertEquals(0, scheduler.graphSize());
    }

    @Test
    void chunkGenStatusPrerequisiteChain() {
        assertNull(ChunkGenStatus.EMPTY.prerequisite());
        assertEquals(ChunkGenStatus.EMPTY, ChunkGenStatus.STRUCTURE_STARTS.prerequisite());
        assertEquals(ChunkGenStatus.CARVERS, ChunkGenStatus.FEATURES.prerequisite());
        assertEquals(ChunkGenStatus.INITIALIZE_LIGHT, ChunkGenStatus.LIGHT.prerequisite());
        assertEquals(ChunkGenStatus.SPAWN, ChunkGenStatus.FULL.prerequisite());
    }

    @Test
    void chunkGenStatusNeighborRadii() {
        assertEquals(0, ChunkGenStatus.EMPTY.neighborReadRadius());
        assertEquals(0, ChunkGenStatus.NOISE.neighborReadRadius());
        assertEquals(1, ChunkGenStatus.FEATURES.neighborReadRadius());
        assertEquals(1, ChunkGenStatus.LIGHT.neighborReadRadius());
        assertEquals(8, ChunkGenStatus.STRUCTURE_REFERENCES.neighborReadRadius());
    }
}
