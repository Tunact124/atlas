package com.atlas.scheduler;

import com.atlas.api.QueueStatus;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.atlas.scheduler.dag.ChunkDAGScheduler;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class ChunkGenerationScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Scheduler");

    private static final long NANOS_PER_MS = 1_000_000L;

    private final AtlasThreadPoolManager poolManager;
    private final ChunkTaskGraph taskGraph;
    private final AdaptiveThrottleController pidController;

    private final ConcurrentLinkedQueue<ChunkGenerationTask> criticalQueue = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<ChunkGenerationTask> highQueue = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<ChunkGenerationTask> normalQueue = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<ChunkGenerationTask> backgroundQueue = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<ChunkGenerationTask> idleQueue = new ConcurrentLinkedQueue<>();

    private final ConcurrentLinkedQueue<Runnable> midTickCriticalQueue = new ConcurrentLinkedQueue<>();
    private final MidTickExecutor midTickExecutor;

    private final AtomicInteger criticalDepth = new AtomicInteger();
    private final AtomicInteger highDepth = new AtomicInteger();
    private final AtomicInteger normalDepth = new AtomicInteger();
    private final AtomicInteger backgroundDepth = new AtomicInteger();
    private final AtomicInteger idleDepth = new AtomicInteger();

    private final AtomicBoolean backgroundAllowed = new AtomicBoolean(true);
    private volatile int backgroundBudget = 64;
    private volatile boolean running = true;

    @Deprecated
    private final DynamicThrottle legacyThrottle;

    public ChunkGenerationScheduler(AtlasThreadPoolManager poolManager, ChunkTaskGraph taskGraph,
                                    DynamicThrottle legacyThrottle) {
        this(poolManager, taskGraph, legacyThrottle,
                new AdaptiveThrottleController(45.0));
    }

    private final ChunkDAGScheduler dagScheduler;

    public ChunkGenerationScheduler(AtlasThreadPoolManager poolManager, ChunkTaskGraph taskGraph,
                                    DynamicThrottle legacyThrottle,
                                    AdaptiveThrottleController pidController) {
        this.poolManager = poolManager;
        this.taskGraph = taskGraph;
        this.legacyThrottle = legacyThrottle;
        this.pidController = pidController;
        this.midTickExecutor = new MidTickExecutor(midTickCriticalQueue);
        this.dagScheduler = new ChunkDAGScheduler(poolManager::submitGeneration);
    }
    
    public ChunkDAGScheduler getDagScheduler() {
        return dagScheduler;
    }

    public void submit(ChunkPos pos, ChunkStatus targetStatus,
                       ChunkPriority priority, Runnable work) {
        if (!running) return;

        ChunkGenerationTask task = new ChunkGenerationTask(pos, targetStatus, priority, work);

        switch (priority) {
            case CRITICAL -> {
                criticalQueue.add(task);
                criticalDepth.incrementAndGet();
                 
                midTickCriticalQueue.add(task::compute);
                poolManager.submitUrgent(task::compute);
            }
            case HIGH -> {
                highQueue.add(task);
                highDepth.incrementAndGet();
                poolManager.submitGeneration(task::compute);
            }
            case NORMAL -> {
                normalQueue.add(task);
                normalDepth.incrementAndGet();
                poolManager.submitGeneration(task::compute);
            }
            case BACKGROUND -> {
                backgroundQueue.add(task);
                backgroundDepth.incrementAndGet();
            }
            case IDLE -> {
                idleQueue.add(task);
                idleDepth.incrementAndGet();
            }
        }
    }

    public void tick(MinecraftServer server) {
        if (!running) return;

        long totalNanos = 0;
        long[] times = server.tickTimes;
        for (long t : times) totalNanos += t;
        long tickNanos = times.length > 0 ? totalNanos / times.length : 0;
        
        double currentMspt = tickNanos / (double) NANOS_PER_MS;

        backgroundBudget = pidController.update(currentMspt);
        legacyThrottle.recordTickDuration(tickNanos);

        purgeCompleted(criticalQueue, criticalDepth);
        purgeCompleted(highQueue, highDepth);
        purgeCompleted(normalQueue, normalDepth);
        purgeCompleted(backgroundQueue, backgroundDepth);
        purgeCompleted(idleQueue, idleDepth);

        if (!backgroundAllowed.get()) return;

        if (backgroundBudget > 0) {
            int toDrain = Math.min(backgroundBudget, backgroundDepth.get());
            drainQueue(backgroundQueue, backgroundDepth, toDrain);
        }

        if (backgroundDepth.get() == 0 && backgroundBudget > 0) {
            drainQueue(idleQueue, idleDepth, Math.min(4, backgroundBudget));
        }
    }

    public int executeMidTick(long budgetNanos) {
        return midTickExecutor.execute(budgetNanos);
    }

    private void drainQueue(ConcurrentLinkedQueue<ChunkGenerationTask> queue,
                            AtomicInteger depth, int maxDrain) {
        int drained = 0;
        ChunkGenerationTask task;
        while (drained < maxDrain && (task = queue.poll()) != null) {
            poolManager.submitGeneration(task::compute);
            drained++;
        }
    }

    private static void purgeCompleted(ConcurrentLinkedQueue<ChunkGenerationTask> queue,
                                       AtomicInteger depthCounter) {
        queue.removeIf(task -> {
            boolean done = switch (task.getTaskState()) {
                case COMPLETED, FAILED -> true;
                case PENDING, RUNNING -> false;
            };
            if (done) depthCounter.decrementAndGet();
            return done;
        });
    }

    public QueueStatus getQueueStatus() {
        return new QueueStatus(criticalDepth.get(), normalDepth.get(), backgroundDepth.get());
    }

    public int getHighDepth() {
        return highDepth.get();
    }

    public int getIdleDepth() {
        return idleDepth.get();
    }

    public int getBackgroundBudget() {
        return backgroundBudget;
    }

    public void setBackgroundAllowed(boolean allowed) {
        this.backgroundAllowed.set(allowed);
        if (!allowed) {
            LOGGER.debug("Background generation paused by Governor");
        }
    }

    public boolean isBackgroundAllowed() {
        return backgroundAllowed.get();
    }

    public ChunkTaskGraph getTaskGraph() {
        return taskGraph;
    }

    public AdaptiveThrottleController getPidController() {
        return pidController;
    }

    @Deprecated
    public DynamicThrottle getThrottle() {
        return legacyThrottle;
    }

    public MidTickExecutor getMidTickExecutor() {
        return midTickExecutor;
    }

    public AtlasThreadPoolManager getPoolManager() {
        return poolManager;
    }

    public void shutdown() {
        running = false;
        criticalQueue.clear();
        highQueue.clear();
        normalQueue.clear();
        backgroundQueue.clear();
        idleQueue.clear();
        midTickCriticalQueue.clear();
        LOGGER.info("Scheduler shut down");
    }
}
