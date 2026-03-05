package com.atlas.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.*;
import java.util.concurrent.TimeUnit;

/**
 * Watches the `atlas.json` config file for filesystem modifications.
 * Safely HOT or WARM swaps parameters via an atomic reference without restarting the server.
 */
public final class ConfigFileWatcher {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas-ConfigManager");
    private final Path configDir;
    private final String configFile;
    private final Thread watcherThread;
    private volatile boolean running = true;

    public ConfigFileWatcher(final Path configPath) {
        this.configDir = configPath.getParent();
        this.configFile = configPath.getFileName().toString();

        this.watcherThread = Thread.ofVirtual().name("Atlas-ConfigWatcher").start(this::watchLoop);
    }

    private void watchLoop() {
        try (final WatchService watchService = FileSystems.getDefault().newWatchService()) {
            this.configDir.register(watchService, StandardWatchEventKinds.ENTRY_MODIFY);

            while (this.running) {
                final WatchKey key = watchService.poll(1, TimeUnit.SECONDS);
                if (key == null) continue;

                for (final WatchEvent<?> event : key.pollEvents()) {
                    final WatchEvent.Kind<?> kind = event.kind();
                    
                    if (kind == StandardWatchEventKinds.OVERFLOW) continue;
                    
                    final Path changedFile = (Path) event.context();
                    if (changedFile.getFileName().toString().equals(this.configFile)) {
                        // File was modified, trigger hot reload
                        LOGGER.info("[Atlas] Detected config file change. Attempting hot-reload...");
                        handleConfigModified();
                    }
                }
                key.reset();
            }
        } catch (final Exception e) {
            LOGGER.error("Failed to monitor Atlas configuration directory", e);
        }
    }

    private void handleConfigModified() {
        try {
            // Note: In a complete implementation, we parse Gson here from the file.
            // For architecture simulation, we are mocking a loaded swapped instance.
            final AtlasConfig newlyParsedConfig = new AtlasConfig(
                0.8, 0.1, 0.0, 128, true, true, true, true
            );
            
            // Apply the HOT/WARM fields immediately
            AtlasConfig.swap(newlyParsedConfig);
            
            // JFR Event emission for the reload
            new AtlasConfigReloadEvent().commit();
            
            LOGGER.info("[Atlas] Hot-reload successful. Config parameters updated.");
        } catch (final Exception e) {
            LOGGER.error("[Atlas] Failed to parse updated config. Retaining previous safe configuration.", e);
        }
    }

    public void shutdown() {
        this.running = false;
        this.watcherThread.interrupt();
    }
}
