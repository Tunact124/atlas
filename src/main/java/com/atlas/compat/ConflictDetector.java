package com.atlas.compat;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Detects mods that conflict with ATLAS at startup. Hard conflicts (both
 * replace the same vanilla system) get ERROR-level logs. Soft conflicts
 * get WARN with instructions.
 */
public final class ConflictDetector {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Compat");

    private static final List<ConflictEntry> HARD_CONFLICTS = List.of(
            new ConflictEntry("c2me", "C2ME",
                    "Both replace the chunk scheduler. Remove one."),
            new ConflictEntry("noisium", "Noisium",
                    "Both apply direct palette writes. ATLAS includes this optimization."),
            new ConflictEntry("noisiumed", "Noisiumed",
                    "Both apply direct palette writes. ATLAS includes this optimization."),
            new ConflictEntry("mt_chunk_gen", "MT-Chunk-Generation",
                    "Both create generation thread pools. ATLAS includes this."),
            new ConflictEntry("structurelayoutoptimizer", "StructureLayoutOptimizer",
                    "ATLAS includes the octree optimization."));

    private static final List<ConflictEntry> SOFT_CONFLICTS = List.of(
            new ConflictEntry("scalablelux", "ScalableLux",
                    "ATLAS accelerates gen-time lighting only. ScalableLux handles runtime. Both can coexist."));

    private ConflictDetector() {
    }

    /** @return true if a hard conflict was detected */
    public static boolean scan() {
        FabricLoader loader = FabricLoader.getInstance();
        boolean hardConflictFound = false;

        for (ConflictEntry conflict : HARD_CONFLICTS) {
            if (loader.isModLoaded(conflict.modId())) {
                LOGGER.error("[ATLAS CONFLICT] {} is loaded. {}", conflict.displayName(), conflict.reason());
                hardConflictFound = true;
            }
        }

        for (ConflictEntry conflict : SOFT_CONFLICTS) {
            if (loader.isModLoaded(conflict.modId())) {
                LOGGER.warn("[ATLAS COMPAT] {} detected. {}", conflict.displayName(), conflict.reason());
            }
        }

        // Log compatible companions
        if (loader.isModLoaded("ingenium")) {
            LOGGER.info("[ATLAS] Ingenium detected — Governor bridge available");
        }
        if (loader.isModLoaded("vapor")) {
            LOGGER.info("[ATLAS] Vapor detected — off-heap serialization bridge available");
        }

        return hardConflictFound;
    }

    private record ConflictEntry(String modId, String displayName, String reason) {
    }
}
