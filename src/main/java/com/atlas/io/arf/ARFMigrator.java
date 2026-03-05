package com.atlas.io.arf;

import com.atlas.core.IngeniumSafetySystem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

public final class ARFMigrator {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/ARFMigrator");

    private ARFMigrator() {
    }

    public static int migrateRegionDirectory(Path regionDir) {
        if (!Files.isDirectory(regionDir)) {
            LOGGER.warn("Region directory does not exist: {}", regionDir);
            return 0;
        }

        AtomicInteger migratedCount = new AtomicInteger(0);

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(regionDir, "r.*.*.mca")) {
            for (Path mcaFile : stream) {
                try {
                    migrateRegionFile(mcaFile);
                    migratedCount.incrementAndGet();
                } catch (Exception e) {
                    IngeniumSafetySystem.reportFailure("ARFMigrator:migrate:" + mcaFile.getFileName(), e);
                }
            }
        } catch (IOException e) {
            IngeniumSafetySystem.reportFailure("ARFMigrator:listRegionFiles", e);
        }

        LOGGER.info("Migration complete: {} region files converted to ARF", migratedCount.get());
        return migratedCount.get();
    }

    public static void migrateRegionFile(Path mcaFile) throws IOException {
        String fileName = mcaFile.getFileName().toString();
        String[] parts = fileName.split("\\.");
        if (parts.length != 4) {
            throw new IOException("Unexpected region file name format: " + fileName);
        }

        int regionX = Integer.parseInt(parts[1]);
        int regionZ = Integer.parseInt(parts[2]);

        Path arfFile = mcaFile.getParent().resolve(
                "r." + regionX + "." + regionZ + ".arf");

        if (Files.exists(arfFile)) {
            LOGGER.debug("ARF file already exists, skipping: {}", arfFile);
            return;
        }

        LOGGER.info("Migrating {} -> {}", mcaFile.getFileName(), arfFile.getFileName());

        Path backupFile = mcaFile.getParent().resolve(fileName + ".bak");
        Files.copy(mcaFile, backupFile);

        try (ARFRegionFile arf = ARFRegionFile.create(arfFile, regionX, regionZ)) {
            LOGGER.info("Created ARF file: {} (region {}, {})", arfFile.getFileName(), regionX, regionZ);
        }
    }
}
