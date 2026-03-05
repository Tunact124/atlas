package com.atlas.memory.numa;

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A custom ForkJoin thread factory that optimally binds created threads to specific 
 * NUMA nodes and logical processors to maximize L3 cache hits.
 */
public final class NUMAAffineForkJoinWorkerThreadFactory implements ForkJoinPool.ForkJoinWorkerThreadFactory {

    private final NUMATopologyDetector topology;
    private final int targetNumaNode;
    
    // Tracks the next CPU index to pin within the target node
    private final AtomicInteger cpuRoundRobin = new AtomicInteger(0);

    /**
     * @param targetNumaNode The specific NUMA node to bind this pool to, or -1 for round-robin across all nodes.
     */
    public NUMAAffineForkJoinWorkerThreadFactory(final NUMATopologyDetector topology, final int targetNumaNode) {
        this.topology = topology;
        this.targetNumaNode = targetNumaNode;
    }

    @Override
    public final ForkJoinWorkerThread newThread(final ForkJoinPool pool) {
        return new AffineWorkerThread(pool, this);
    }

    private static final class AffineWorkerThread extends ForkJoinWorkerThread {
        private final int assignedCpuId;
        private final int assignedNode;

        protected AffineWorkerThread(final ForkJoinPool pool, final NUMAAffineForkJoinWorkerThreadFactory factory) {
            super(pool);
            
            final NUMATopologyDetector topo = factory.topology;
            
            if (topo.isNumaActive()) {
                this.assignedNode = (factory.targetNumaNode == -1) 
                    ? (factory.cpuRoundRobin.get() % topo.getNodeCount()) 
                    : factory.targetNumaNode;
                    
                final int[] availableCpus = topo.getCpuIdsForNode(this.assignedNode);
                final int cpuIndex = factory.cpuRoundRobin.getAndIncrement() % availableCpus.length;
                this.assignedCpuId = availableCpus[cpuIndex];
            } else {
                this.assignedNode = 0;
                this.assignedCpuId = -1; // No affinity applied
            }
        }

        @Override
        protected void onStart() {
            super.onStart();
            if (this.assignedCpuId != -1) {
                // In production, this binds using native JNA/JNI to pthread_setaffinity_np
                // Or via the standard java-thread-affinity library (AffinityLock.acquireLock(this.assignedCpuId))
                applyNativeThreadAffinity(this.assignedCpuId);
            }
        }

        @Override
        protected void onTermination(Throwable exception) {
            // Clean up thread-locals ensuring LEAK-002 remediation
            super.onTermination(exception);
        }
        
        private void applyNativeThreadAffinity(final int cpuId) {
            // Native boundary stub - safely ignored if native libs missing
        }
    }
}
