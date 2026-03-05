package com.atlas.io.recovery;

/**
 * Defines the recovery strategy to apply when Atlas detects a corrupted chunk
 * (via invalid CRC32C checksum or malformed NBT structure) during a read or write operation.
 */
public enum CorruptionRecoveryStrategy {

    /**
     * Automatically discards the corrupted data, marks the chunk's status as Empty, 
     * and lets the generator deterministicly rebuild it.
     * 
     * Note: Player-placed blocks or items in chests in this chunk will be permanently lost.
     */
    REGENERATE,

    /**
     * Halts all processing of this chunk, quarantines the corrupted byte array into 
     * a `.quarantine` folder for manual operator inspection, and then regenerates 
     * a fresh chunk in its place to keep the server running smoothly.
     */
    QUARANTINE,

    /**
     * Treat corruption as a fatal infrastructure failure. The server thread will log 
     * a critical error, prevent the region from saving further cascading corruption, 
     * and gracefully halt the server.
     */
    HALT;
}
