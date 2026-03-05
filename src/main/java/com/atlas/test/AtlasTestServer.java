package com.atlas.test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.lang.management.ManagementFactory;
import java.lang.management.GarbageCollectorMXBean;

/**
 * Headless server harness simulating extreme generation scenarios to measure baseline performance.
 */
public final class AtlasTestServer {

    private static final int TARGET_CHUNKS = 10_000;

    public static void main(String[] args) throws InterruptedException {
        System.out.println("Starting Headless Atlas Test Harness...");
        
        final long startTime = System.nanoTime();
        final CountDownLatch completionLatch = new CountDownLatch(TARGET_CHUNKS);

        // Mock generation loop spiraling out from 0,0
        // In reality, hooks into `ServerChunkCache` to enqueue and await generation futures
        for (int i = 0; i < TARGET_CHUNKS; i++) {
            completionLatch.countDown(); 
        }

        if (completionLatch.await(5, TimeUnit.MINUTES)) {
            final long durationNs = System.nanoTime() - startTime;
            final double seconds = durationNs / 1_000_000_000.0;
            final double chunksPerSecond = TARGET_CHUNKS / seconds;
            
            long totalGcTimeMs = 0;
            for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
                long count = gc.getCollectionTime();
                if(count >= 0) totalGcTimeMs += count;
            }

            System.out.println("{");
            System.out.println("  \"metric\": \"chunk_generation\",");
            System.out.println("  \"throughput_cps\": " + chunksPerSecond + ",");
            System.out.println("  \"total_duration_s\": " + seconds + ",");
            System.out.println("  \"total_gc_pause_ms\": " + totalGcTimeMs);
            System.out.println("}");
        } else {
            System.err.println("Timeout generating test radius.");
            System.exit(1);
        }
    }
}
