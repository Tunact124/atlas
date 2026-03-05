package com.atlas.memory.numa;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Detects NUMA topology natively on Linux via sysfs.
 * Falls back to single-node detection on Windows, macOS, or unsupported systems.
 */
public final class NUMATopologyDetector {

    private static final Path SYSFS_NODE_PATH = Path.of("/sys/devices/system/node");
    
    // Map of NUMA node ID -> List of logical CPU IDs
    private final Map<Integer, int[]> nodeToCpus = new HashMap<>();
    private final boolean isNumaActive;

    public NUMATopologyDetector() {
        boolean active = false;
        try {
            if (Files.exists(SYSFS_NODE_PATH)) {
                active = detectLinuxTopology();
            }
        } catch (final Exception e) {
            // Silently fall back to uniform memory access
        }
        this.isNumaActive = active && this.nodeToCpus.size() > 1;
        
        if (!this.isNumaActive) {
            // Fallback: Bind all to node 0
            this.nodeToCpus.clear();
            this.nodeToCpus.put(0, new int[]{0}); // Dummy CPU for uniform systems
        }
    }

    private boolean detectLinuxTopology() throws IOException {
        try (Stream<Path> nodes = Files.list(SYSFS_NODE_PATH)) {
            final List<Path> nodeDirs = nodes
                .filter(p -> p.getFileName().toString().startsWith("node"))
                .toList();

            for (final Path nodePath : nodeDirs) {
                final String nodeName = nodePath.getFileName().toString();
                final int nodeId = Integer.parseInt(nodeName.substring(4));
                
                final Path cpuListPath = nodePath.resolve("cpulist");
                if (Files.exists(cpuListPath)) {
                    final String cpuListStr = Files.readString(cpuListPath).trim();
                    this.nodeToCpus.put(nodeId, parseCpuList(cpuListStr));
                }
            }
        }
        return !this.nodeToCpus.isEmpty();
    }

    /**
     * Parses sysfs cpulist format (e.g., "0-3,8-11") into an array of discrete IDs.
     */
    private int[] parseCpuList(final String cpuList) {
        if (cpuList.isEmpty()) return new int[0];
        
        return Stream.of(cpuList.split(","))
            .flatMapToInt(range -> {
                final String[] bounds = range.split("-");
                if (bounds.length == 1) {
                    return java.util.stream.IntStream.of(Integer.parseInt(bounds[0]));
                }
                final int start = Integer.parseInt(bounds[0]);
                final int end = Integer.parseInt(bounds[1]);
                return java.util.stream.IntStream.rangeClosed(start, end);
            })
            .toArray();
    }

    public boolean isNumaActive() {
        return this.isNumaActive;
    }

    public int getNodeCount() {
        return this.isNumaActive ? this.nodeToCpus.size() : 1;
    }

    public int[] getCpuIdsForNode(final int nodeId) {
        return this.nodeToCpus.getOrDefault(nodeId, this.nodeToCpus.get(0));
    }
}
