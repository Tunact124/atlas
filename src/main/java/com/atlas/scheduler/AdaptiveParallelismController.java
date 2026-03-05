package com.atlas.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Monitors queue depth and CPU usage at runtime to dynamically scale generation workers.
 */
public final class AdaptiveParallelismController {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/AdaptiveParallelism");
    
    private final AtlasThreadPoolManager poolManager;
    private final ScheduledExecutorService monitorService;
    private final int maxThreads;
    
    // Configurable thresholds
    private static final long HIGH_QUEUE_THRESHOLD = 500;
    private static final long LOW_QUEUE_THRESHOLD = 50;
    private static final double MAX_CPU_LOAD = 0.85; // 85% cpu load limit
    
    public AdaptiveParallelismController(AtlasThreadPoolManager poolManager) {
        this.poolManager = poolManager;
        this.maxThreads = Runtime.getRuntime().availableProcessors();
        
        this.monitorService = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Atlas-ParallelismMonitor");
            t.setDaemon(true);
            return t;
        });
    }

    public void start() {
        monitorService.scheduleAtFixedRate(this::evaluateParallelism, 5, 5, TimeUnit.SECONDS);
        LOGGER.info("Adaptive Parallelism Controller started.");
    }

    public void stop() {
        monitorService.shutdownNow();
    }

    private void evaluateParallelism() {
        try {
            long queued = poolManager.getGenerationQueuedCount();
            int currentTarget = poolManager.getGenerationThreadTarget();
            int baseCount = poolManager.baseThreadCount();
            
            double systemCpuLoad = getSystemCpuLoad();

            // Scale UP if queue is building up and CPU isn't maxed out
            if (queued > HIGH_QUEUE_THRESHOLD && systemCpuLoad < MAX_CPU_LOAD) {
                if (currentTarget < maxThreads) {
                    poolManager.setGenerationThreadCount(currentTarget + 1);
                    LOGGER.debug("Scaling UP generation threads to {} (Queue: {}, CPU: {}%)", 
                        currentTarget + 1, queued, (int)(systemCpuLoad * 100));
                }
            } 
            // Scale DOWN if queue is low or CPU is exhausted
            else if (queued < LOW_QUEUE_THRESHOLD || systemCpuLoad > 0.95) {
                if (currentTarget > baseCount) {
                    poolManager.setGenerationThreadCount(currentTarget - 1);
                    LOGGER.debug("Scaling DOWN generation threads to {} (Queue: {}, CPU: {}%)", 
                        currentTarget - 1, queued, (int)(systemCpuLoad * 100));
                }
            }
        } catch (Exception e) {
            LOGGER.error("Error evaluating parallel scaling", e);
        }
    }

    private double getSystemCpuLoad() {
        OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
        if (osBean instanceof com.sun.management.OperatingSystemMXBean sunOsBean) {
            return sunOsBean.getCpuLoad();
        }
        return 0.0;
    }
}
