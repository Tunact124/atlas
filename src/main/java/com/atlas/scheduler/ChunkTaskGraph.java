package com.atlas.scheduler;

import net.minecraft.world.level.chunk.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;

public final class ChunkTaskGraph {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/TaskGraph");

    private final Map<ChunkStatus, Set<ChunkStatus>> dependencyMap;
    private final List<ChunkStatus> topologicalOrder;

    private ChunkTaskGraph(Map<ChunkStatus, Set<ChunkStatus>> dependencyMap,
            List<ChunkStatus> topologicalOrder) {
        this.dependencyMap = dependencyMap;
        this.topologicalOrder = topologicalOrder;
    }

    public static ChunkTaskGraph build() {
        Map<ChunkStatus, Set<ChunkStatus>> deps = new HashMap<>();
        List<ChunkStatus> ordered = new java.util.ArrayList<>();

        ChunkStatus current = ChunkStatus.EMPTY;
        ChunkStatus previous = null;

        Set<ChunkStatus> visited = new LinkedHashSet<>();
        walkStatusChain(ChunkStatus.FULL, deps, visited);

        ordered.addAll(visited);

        LOGGER.info("Task graph built: {} statuses in dependency chain", ordered.size());
        for (ChunkStatus status : ordered) {
            Set<ChunkStatus> statusDeps = deps.getOrDefault(status, Set.of());
            LOGGER.debug("  {} -> depends on {}", status.toString(),
                    statusDeps.stream().map(Object::toString).toList());
        }

        return new ChunkTaskGraph(
                Collections.unmodifiableMap(deps),
                Collections.unmodifiableList(ordered));
    }

    private static void walkStatusChain(ChunkStatus target,
            Map<ChunkStatus, Set<ChunkStatus>> deps,
            Set<ChunkStatus> visited) {
        if (visited.contains(target))
            return;

        ChunkStatus parent = target.getParent();
        if (parent != target) {
             
            walkStatusChain(parent, deps, visited);

            deps.computeIfAbsent(target, k -> new LinkedHashSet<>()).add(parent);
        }

        visited.add(target);
    }

    public Set<ChunkStatus> getDependencies(ChunkStatus status) {
        return dependencyMap.getOrDefault(status, Set.of());
    }

    public List<ChunkStatus> getTopologicalOrder() {
        return topologicalOrder;
    }

    public ChunkStatus getNextStatus(ChunkStatus current) {
        int index = topologicalOrder.indexOf(current);
        if (index < 0 || index >= topologicalOrder.size() - 1)
            return null;
        return topologicalOrder.get(index + 1);
    }

    public int statusCount() {
        return topologicalOrder.size();
    }
}
