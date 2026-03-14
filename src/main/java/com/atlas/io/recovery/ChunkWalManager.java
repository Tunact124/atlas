package com.atlas.io.recovery;

import net.minecraft.world.level.ChunkPos;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;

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
        
        this.channel.force(false); 
    }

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
