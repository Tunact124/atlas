package com.atlas.scheduler;

import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;

/**
 * Directed acyclic graph of ChunkStatus dependencies. Built once at startup
 * by walking the vanilla ChunkStatus registration chain. Modded statuses
 * are incorporated automatically — ATLAS reads the dependency chain, it does
 * not hardcode it.
 *
 * The graph answers one question: "What statuses must complete before I can
 * run status X?"
 */
public final class ChunkTaskGraph {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/TaskGraph");

    private final Map<ChunkStatus, Set<ChunkStatus>> dependencyMap;
    private final List<ChunkStatus> topologicalOrder;

    private ChunkTaskGraph(Map<ChunkStatus, Set<ChunkStatus>> dependencyMap,
            List<ChunkStatus> topologicalOrder) {
        this.dependencyMap = dependencyMap;
        this.topologicalOrder = topologicalOrder;
    }

    /**
     * Builds the task graph by walking the ChunkStatus parent chain.
     * Each status depends on the set of statuses that must complete
     * before it (its parent and any neighbor requirements).
     */
    public static ChunkTaskGraph build() {
        Map<ChunkStatus, Set<ChunkStatus>> deps = new HashMap<>();
        List<ChunkStatus> ordered = new java.util.ArrayList<>();

        // Walk from EMPTY through to FULL, recording dependencies
        ChunkStatus current = ChunkStatus.EMPTY;
        ChunkStatus previous = null;

        // ChunkStatus has a linear progression chain via getParent()
        // We iterate through all registered statuses
        Set<ChunkStatus> visited = new LinkedHashSet<>();
        walkStatusChain(ChunkStatus.FULL, deps, visited);

        ordered.addAll(visited);

        LOGGER.info("Task graph built: {} statuses in dependency chain", ordered.size());
        for (ChunkStatus status : ordered) {
            Set<ChunkStatus> statusDeps = deps.getOrDefault(status, Set.of());
            LOGGER.debug("  {} -> depends on {}", status.getName(),
                    statusDeps.stream().map(ChunkStatus::getName).toList());
        }

        return new ChunkTaskGraph(
                Collections.unmodifiableMap(deps),
                Collections.unmodifiableList(ordered));
    }

    /**
     * Recursively walks from the target status back through parents,
     * building the dependency set for each status.
     */
    private static void walkStatusChain(ChunkStatus target,
            Map<ChunkStatus, Set<ChunkStatus>> deps,
            Set<ChunkStatus> visited) {
        if (visited.contains(target))
            return;

        ChunkStatus parent = target.getParent();
        if (parent != target) {
            // Recurse to parent first so topological order is maintained
            walkStatusChain(parent, deps, visited);

            // This status depends on its parent
            deps.computeIfAbsent(target, k -> new LinkedHashSet<>()).add(parent);
        }

        visited.add(target);
    }

    /** Direct dependencies of the given status (must complete before it). */
    public Set<ChunkStatus> getDependencies(ChunkStatus status) {
        return dependencyMap.getOrDefault(status, Set.of());
    }

    /** All statuses in dependency order (EMPTY first, FULL last). */
    public List<ChunkStatus> getTopologicalOrder() {
        return topologicalOrder;
    }

    /** The next status after the given one, or null if already FULL. */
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
