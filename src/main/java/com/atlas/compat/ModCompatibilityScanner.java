package com.atlas.compat;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Detects known conflicting or overlapping mods (Starlight, C2ME, Lithium) 
 * and automatically degrades or configures ATLAS subsystems to prevent crashes.
 */
public final class ModCompatibilityScanner {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas-Compat");
    private static final List<String> warnings = new ArrayList<>();
    
    // Subsystem toggles managed by compat
    public static boolean enableAtlasLighting = true;
    public static boolean enableAtlasScheduler = true;

    private ModCompatibilityScanner() {}

    public static void scanAndApply() {
        final FabricLoader fl = FabricLoader.getInstance();
        
        // 1. Lighting Engine Overlaps
        if (fl.isModLoaded("starlight") || fl.isModLoaded("moonrise")) {
            LOGGER.warn("[Atlas] Starlight/Moonrise detected. Disabling ATLAS Wavefront Light Engine to prevent Mixin conflicts.");
            enableAtlasLighting = false;
            warnings.add("Lighting Engine: Disabled (Delegating to Starlight/Moonrise)");
        }

        // 2. Scheduler Overlaps
        if (fl.isModLoaded("c2me")) {
            LOGGER.error("[Atlas] C2ME detected! Both ATLAS and C2ME extensively rewrite the chunk scheduling state machine.");
            LOGGER.error("[Atlas] Running both will cause catastrophic data corruption or immediate crashes.");
            LOGGER.warn("[Atlas] ATLAS Scheduler is automatically DISABLING itself and falling back to vanilla/C2ME logic.");
            enableAtlasScheduler = false;
            warnings.add("Scheduler: Disabled (Conflict with C2ME. Pick one mod.)");
        }
        
        // 3. Lithium Entity / Block overlaps
        if (fl.isModLoaded("lithium")) {
            LOGGER.info("[Atlas] Lithium detected. Applying Lithium-safe chunk access wrappers.");
            warnings.add("Lithium Integrations: Active");
        }

        generateReport();
    }

    private static void generateReport() {
        final Path reportPath = FabricLoader.getInstance().getGameDir().resolve("atlas-compat-report.txt");
        
        final StringBuilder sb = new StringBuilder();
        sb.append("--- ATLAS Compatibility Report ---\n");
        sb.append("Loaded Mods Scanned: ").append(FabricLoader.getInstance().getAllMods().size()).append("\n\n");
        sb.append("Subsystem Status:\n");
        sb.append(" - Lighting Engine: ").append(enableAtlasLighting ? "ACTIVE" : "DISABLED").append("\n");
        sb.append(" - Generation Scheduler: ").append(enableAtlasScheduler ? "ACTIVE" : "DISABLED").append("\n");
        sb.append(" - AARF IO Pipeline: ACTIVE\n\n");
        
        sb.append("Detected Warnings / Actions:\n");
        if (warnings.isEmpty()) {
            sb.append(" - None. Clean environment detected.\n");
        } else {
            warnings.forEach(w -> sb.append(" - ").append(w).append("\n"));
        }

        try {
            Files.writeString(reportPath, sb.toString(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (final IOException e) {
            LOGGER.error("Failed to write compat report", e);
        }
    }
    
    public static List<String> getWarnings() {
        return List.copyOf(warnings);
    }
}
