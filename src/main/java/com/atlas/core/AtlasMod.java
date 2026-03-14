package com.atlas.core;

import com.atlas.api.AtlasBatchAPI;
import com.atlas.api.AtlasGovernorBridge;
import com.atlas.api.AtlasMemoryBridge;
import com.atlas.bridge.AtlasGovernorBridgeImpl;
import com.atlas.bridge.ScalableLuxBridge;
import com.atlas.bridge.VaporMemoryBridgeImpl;
import com.atlas.compat.ConflictDetector;
import com.atlas.config.AtlasConfig;
import com.atlas.control.AtlasCommand;
import com.atlas.control.MetricsCollector;
import com.atlas.control.PlayerMovementPredictor;
import com.atlas.control.PolicyEngine;
import com.atlas.control.TPSController;
import com.atlas.io.AsyncChunkReader;
import com.atlas.io.AsyncChunkWriter;
import com.atlas.io.IOThreadPool;
import com.atlas.io.NbtStreamWriter;
import com.atlas.io.WriteBehindBuffer;
import com.atlas.io.async.AsyncIOBackend;
import com.atlas.io.async.AsyncIOBackendFactory;
import com.atlas.memory.HOCSArenaManager;
import com.atlas.memory.MemoryPressureService;
import com.atlas.scheduler.AtlasThreadPoolManager;
import com.atlas.scheduler.BatchModeManager;
import com.atlas.scheduler.ChunkGenerationScheduler;
import com.atlas.scheduler.ChunkTaskGraph;
import com.atlas.scheduler.DynamicThrottle;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AtlasMod implements ModInitializer {

    public static final String MOD_ID = "atlas";
    public static final String MOD_VERSION = "0.2.0-alpha";
    public static final Logger LOGGER = LoggerFactory.getLogger("Atlas");

    private static volatile AtlasMod instance;
    private static volatile boolean initialized = false;

    private HOCSArenaManager hocsManager;
    private AtlasThreadPoolManager poolManager;
    private ChunkTaskGraph taskGraph;
    private ChunkGenerationScheduler scheduler;
    private DynamicThrottle throttle;
    private BatchModeManager batchManager;

    private IOThreadPool ioPool;
    private WriteBehindBuffer writeBuffer;
    private AsyncChunkReader chunkReader;
    private AsyncChunkWriter chunkWriter;
    private AsyncIOBackend asyncIOBackend;

    private TPSController tpsController;
    private MetricsCollector metrics;
    private PolicyEngine policyEngine;
    private com.atlas.generation.predictive.PredictiveGenerationEngine playerPredictor;

    private AtlasGovernorBridgeImpl governorBridge;
    private VaporMemoryBridgeImpl vaporBridge;
    private ScalableLuxBridge scalableLuxBridge;

    private int tickCounter = 0;

    @Override
    public void onInitialize() {
        try {
            AtlasConfig.init();
            AtlasConfig config = AtlasConfig.get();

            if (ConflictDetector.scan()) {
                LOGGER.error("Hard conflicts detected — ATLAS subsystems will NOT activate.");
                LOGGER.error("Remove conflicting mods or remove ATLAS.");
                return;
            }

            initLayer0(config);
            initLayer1(config);
            initLayer3(config);
            initLayer4(config);
            initBridges(config);
            registerLifecycleHooks();
            registerCommands();

            instance = this;
            initialized = true;

            LOGGER.info("ATLAS {} initialized. gen={}, io={}, hocs_hot={}, hocs_warm={}",
                    MOD_VERSION,
                    poolManager.baseThreadCount(),
                    ioPool.getThreadCount(),
                    hocsManager.getHotRadius(),
                    hocsManager.getWarmRadius());

        } catch (Throwable t) {
            IngeniumSafetySystem.reportFailure("AtlasMod:onInitialize", t);
        }
    }

    private void initLayer0(AtlasConfig config) {
        hocsManager = new HOCSArenaManager(config);
        LOGGER.info("Layer 0 (HOCS) ready: hot_radius={}, warm_radius={}, budget={}MB",
                config.hotRadius, config.warmRadius, config.offHeapBudgetMb);
    }

    private void initLayer1(AtlasConfig config) {
        poolManager = new AtlasThreadPoolManager(config);
        taskGraph = ChunkTaskGraph.build();
        throttle = new DynamicThrottle();
        scheduler = new ChunkGenerationScheduler(poolManager, taskGraph, throttle);
        batchManager = new BatchModeManager(scheduler);

        LOGGER.info("Layer 1 (Scheduler) ready: {} statuses in task graph", taskGraph.statusCount());
    }

    private void initLayer3(AtlasConfig config) {
        ioPool = IOThreadPool.createAutoSized();
        chunkWriter = new AsyncChunkWriter(ioPool);

        writeBuffer = new WriteBehindBuffer(config.writeQueueLimit, (regionKey, writes) ->
                LOGGER.debug("Write buffer flush: {} chunks for region {}", writes.size(),
                        Long.toHexString(regionKey)));

        batchManager.setListener(writeBuffer::setBatchMode);
        chunkReader = new AsyncChunkReader(ioPool);
        asyncIOBackend = AsyncIOBackendFactory.create(config);

        LOGGER.info("Layer 3 (I/O) ready: {} I/O threads, backend={}", ioPool.getThreadCount(), asyncIOBackend.name());
    }

    private void initLayer4(AtlasConfig config) {
        tpsController = new TPSController(config.pidKp, config.pidKi, config.pidKd);
        metrics = new MetricsCollector();
        policyEngine = new PolicyEngine(tpsController, metrics, poolManager, hocsManager);
        playerPredictor = new com.atlas.generation.predictive.PredictiveGenerationEngine();

        LOGGER.info("Layer 4 (UCP) ready: PID[kp={}, ki={}, kd={}], prediction={}t ahead",
                config.pidKp, config.pidKi, config.pidKd, config.predictionTicksAhead);
    }

    private void initBridges(AtlasConfig config) {
        governorBridge = new AtlasGovernorBridgeImpl(scheduler, metrics);
        vaporBridge = new VaporMemoryBridgeImpl(hocsManager);
        scalableLuxBridge = new ScalableLuxBridge();

        FabricLoader loader = FabricLoader.getInstance();
        if (loader.isModLoaded("vapor") && config.vaporEnabled) {
            vaporBridge.setVaporPresent(true);
        }
        if (loader.isModLoaded("scalablelux")) {
            scalableLuxBridge.setScalableLuxPresent(true);
        }

        LOGGER.info("Bridges initialized: vapor={}, scalablelux={}",
                vaporBridge.isVaporPresent(), scalableLuxBridge.isScalableLuxPresent());
    }

    private void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            AtlasCommand command = new AtlasCommand(metrics, policyEngine);
            command.register(dispatcher);
        });
    }

    private void registerLifecycleHooks() {
        ServerTickEvents.END_SERVER_TICK.register(server -> IngeniumSafetySystem.guard("AtlasMod:serverTick", () -> {
            long tickStart = System.nanoTime();
            scheduler.tick(server);
            playerPredictor.tick(server.getPlayerList().getPlayers(), scheduler);
            writeBuffer.tick();

            tickCounter++;
            long tickDuration = System.nanoTime() - tickStart;
            
            long totalNanos = 0;
            long[] times = server.tickTimes;
            for (long t : times) totalNanos += t;
            long avgNanos = times.length > 0 ? totalNanos / times.length : 0;
            metrics.recordTick(avgNanos);

            if (tickCounter % 20 == 0) {
                metrics.recordHeapUsage();
                metrics.recordOffHeapBytes(hocsManager.totalAllocatedBytes());
                metrics.recordGenerationQueueDepth(scheduler.getQueueStatus().totalDepth());
                metrics.recordIOQueueDepth(writeBuffer.getPendingCount());
                metrics.updateThroughput();
                MemoryPressureService.tick();
            }

            policyEngine.evaluate();
        }));

        ServerLifecycleEvents.SERVER_STOPPING
                .register(server -> IngeniumSafetySystem.guard("AtlasMod:serverStopping", this::shutdown));
    }

    private void shutdown() {
        LOGGER.info("ATLAS shutting down...");

        writeBuffer.flushAll();
        scheduler.shutdown();
        poolManager.shutdown();
        ioPool.shutdown();
        asyncIOBackend.shutdown();
        hocsManager.shutdown();

        initialized = false;
        LOGGER.info("ATLAS shutdown complete");
    }

    public static AtlasMod getInstance() {
        if (instance == null) {
            throw new IllegalStateException("ATLAS accessed before initialization");
        }
        return instance;
    }

    public static boolean isInitialized() {
        return initialized;
    }

    public ChunkGenerationScheduler getScheduler() {
        return scheduler;
    }

    public AtlasThreadPoolManager getPoolManager() {
        return poolManager;
    }

    public HOCSArenaManager getHocsManager() {
        return hocsManager;
    }

    public WriteBehindBuffer getWriteBuffer() {
        return writeBuffer;
    }

    public AsyncChunkReader getChunkReader() {
        return chunkReader;
    }

    public AsyncChunkWriter getChunkWriter() {
        return chunkWriter;
    }

    public MetricsCollector getMetrics() {
        return metrics;
    }

    public PolicyEngine getPolicyEngine() {
        return policyEngine;
    }

    public com.atlas.generation.predictive.PredictiveGenerationEngine getPlayerPredictor() {
        return playerPredictor;
    }

    public AtlasGovernorBridge getGovernorBridge() {
        return governorBridge;
    }

    public AtlasMemoryBridge getMemoryBridge() {
        return NbtStreamWriter::setBufferProvider;
    }

    public AtlasBatchAPI getBatchAPI() {
        return batchManager;
    }
}
