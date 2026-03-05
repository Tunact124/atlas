package com.atlas.io.safety;

import com.atlas.control.safety.EmergencyMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Validates available disk space before attempting to serialize Chunks to AARF/Anvil files.
 * Prevents catastrophic world corruption on zero-byte disk faults.
 */
public final class DiskProtection {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas-DiskProtect");
    private static final long MIN_DISK_SPACE_BYTES = 500L * 1024L * 1024L; // 500 MB

    private DiskProtection() {
        throw new AssertionError("Utility class");
    }

    /**
     * Checks if there is sufficient disk capacity remaining to safely save data.
     */
    public static boolean isSafeToWrite(final Path dataDir) {
        try {
            final long usableSpace = Files.getFileStore(dataDir).getUsableSpace();
            if (usableSpace < MIN_DISK_SPACE_BYTES) {
                handleDiskFullCondition(usableSpace);
                return false;
            }
            return true;
        } catch (final IOException e) {
            LOGGER.error("[ATLAS] Unable to verify disk space. Proceeding with caution.", e);
            // Default to true but this represents an OS level FileStore error...
            return true;
        }
    }

    private static void handleDiskFullCondition(final long detectedBytes) {
        LOGGER.error("[ATLAS] CRITICAL: Disk space below 500MB safety threshold (Detected: {} bytes).", detectedBytes);
        LOGGER.error("[ATLAS] ALL CHUNK SERIALIZATION HALTED. Chunks running purely from HOCS Off-Heap Memory.");
        
        EmergencyMode.notifySubsystemFailure("IO_DISK_FULL");
        
        // Emitting warning to operators would hook into Minecraft server broadcast here...
        // e.g. ServerMessageBus.broadcastOps("CRITICAL: DISK FULL. SAVING DISABLED!");
    }
}
