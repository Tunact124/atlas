package com.atlas.memory.numa;

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.atomic.AtomicInteger;

public final class NUMAAffineForkJoinWorkerThreadFactory implements ForkJoinPool.ForkJoinWorkerThreadFactory {

    private final NUMATopologyDetector topology;
    private final int targetNumaNode;
    
    private final AtomicInteger cpuRoundRobin = new AtomicInteger(0);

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
                this.assignedCpuId = -1;  
            }
        }

        @Override
        protected void onStart() {
            super.onStart();
            if (this.assignedCpuId != -1) {
                 
                applyNativeThreadAffinity(this.assignedCpuId);
            }
        }

        @Override
        protected void onTermination(Throwable exception) {
             
            super.onTermination(exception);
        }
        
        private void applyNativeThreadAffinity(final int cpuId) {
             
        }
    }
}
