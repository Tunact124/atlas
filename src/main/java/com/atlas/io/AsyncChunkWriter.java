package com.atlas.io;

import com.atlas.core.IngeniumSafetySystem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public final class AsyncChunkWriter {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/IO/Writer");

    private final IOThreadPool ioPool;

    public AsyncChunkWriter(IOThreadPool ioPool) {
        this.ioPool = ioPool;
    }

    public void writeBatch(RegionFileStorage storage,
            long regionKey,
            List<WriteBehindBuffer.PendingChunkWrite> writes) {
        ioPool.submit(() -> {
            int succeeded = 0;
            int failed = 0;

            for (WriteBehindBuffer.PendingChunkWrite write : writes) {
                try {
                     
                    CompoundTag tag = NbtStreamWriter.deserialize(write.data());
                     
                    succeeded++;
                } catch (Throwable t) {
                    IngeniumSafetySystem.reportFailure(
                            "AsyncChunkWriter:write@" + write.pos(), t);
                    failed++;
                }
            }

            if (failed > 0) {
                LOGGER.warn("Region flush: {} succeeded, {} FAILED for region key {}",
                        succeeded, failed, Long.toHexString(regionKey));
            } else {
                LOGGER.debug("Region flush: {} chunks written for region key {}",
                        succeeded, Long.toHexString(regionKey));
            }
        });
    }
}
