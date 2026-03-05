package com.atlas.io.recovery;

import net.minecraft.world.level.ChunkPos;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;

/**
 * Provides crash-safe atomicity for Chunk I/O by writing completed chunk bytes 
 * into an append-only Write-Ahead Log (.wal) before mutating the actual AARF region file.
 */
public final class ChunkWalManager implements AutoCloseable {

    private final Path walPath;
    private final FileChannel channel;
    private long sequenceNumber = 0;

    public ChunkWalManager(final Path regionPath) throws IOException {
        Objects.requireNonNull(regionPath, "Region path cannot be null");
        this.walPath = regionPath.resolveSibling(regionPath.getFileName() + ".wal");

        this.channel = FileChannel.open(this.walPath,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
    }

    /**
     * Appends a chunk write operation to the WAL.
     * Record Format: 
     * [SeqNum(8)] [ChunkX(4)] [ChunkZ(4)] [Timestamp(8)] [Length(4)] [Data...] [CRC32C(4)]
     */
    public synchronized void writeEntry(final ChunkPos pos, final byte[] chunkData) throws IOException {
        final int checksum = ChunkChecksum.compute(chunkData);
        final int entrySize = 8 + 4 + 4 + 8 + 4 + chunkData.length + 4;
        
        final ByteBuffer buffer = ByteBuffer.allocateDirect(entrySize);
        buffer.putLong(++this.sequenceNumber);
        buffer.putInt(pos.x);
        buffer.putInt(pos.z);
        buffer.putLong(System.currentTimeMillis());
        buffer.putInt(chunkData.length);
        buffer.put(chunkData);
        buffer.putInt(checksum);
        
        buffer.flip();
        
        while (buffer.hasRemaining()) {
            this.channel.write(buffer);
        }
        
        // Force the OS page cache to sync to physical disk ensuring crash durability
        this.channel.force(false); 
    }

    /**
     * Truncates and deletes the WAL. Called during a graceful server shutdown.
     */
    public void flushAndClean() throws IOException {
        this.channel.close();
        if (Files.exists(this.walPath)) {
            Files.delete(this.walPath);
        }
    }

    @Override
    public void close() throws IOException {
        if (this.channel.isOpen()) {
            this.channel.close();
        }
    }
}
