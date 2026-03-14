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

public final class AsyncChunkReader {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/IO/Reader");

    private final IOThreadPool ioPool;

    public AsyncChunkReader(IOThreadPool ioPool) {
        this.ioPool = ioPool;
    }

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
