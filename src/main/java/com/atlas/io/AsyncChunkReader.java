package com.atlas.io;

import com.atlas.core.IngeniumSafetySystem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.DataInputStream;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Submits region file reads to the I/O pool. Returns CompletableFuture
 * so the generation scheduler never blocks on disk access.
 */
public final class AsyncChunkReader {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/IO/Reader");

    private final IOThreadPool ioPool;

    public AsyncChunkReader(IOThreadPool ioPool) {
        this.ioPool = ioPool;
    }

    /**
     * Reads chunk NBT data asynchronously.
     *
     * @param storage the region file storage to read from
     * @param pos     the chunk position to read
     * @return future holding the chunk's CompoundTag, or empty if not found
     */
    public CompletableFuture<Optional<CompoundTag>> readChunk(RegionFileStorage storage, ChunkPos pos) {
        CompletableFuture<Optional<CompoundTag>> future = new CompletableFuture<>();

        ioPool.submit(() -> {
            try {
                CompoundTag tag = storage.read(pos);
                future.complete(Optional.ofNullable(tag));
            } catch (Throwable t) {
                IngeniumSafetySystem.reportFailure("AsyncChunkReader:readChunk@" + pos, t);
                future.complete(Optional.empty());
            }
        });

        return future;
    }
}
