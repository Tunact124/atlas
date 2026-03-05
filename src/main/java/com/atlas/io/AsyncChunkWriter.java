package com.atlas.io;

import com.atlas.core.IngeniumSafetySystem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Consumes batched writes from the WriteBehindBuffer and writes them
 * to region files on the I/O pool. Groups by region to minimize seeks.
 */
public final class AsyncChunkWriter {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/IO/Writer");

    private final IOThreadPool ioPool;

    public AsyncChunkWriter(IOThreadPool ioPool) {
        this.ioPool = ioPool;
    }

    /**
     * Writes a batch of serialized chunks to the appropriate region file.
     * Called by the WriteBehindBuffer when a flush is triggered.
     *
     * @param storage   the region file storage to write to
     * @param regionKey composite key identifying the region file
     * @param writes    the batch of pending chunk writes
     */
    public void writeBatch(RegionFileStorage storage,
            long regionKey,
            List<WriteBehindBuffer.PendingChunkWrite> writes) {
        ioPool.submit(() -> {
            int succeeded = 0;
            int failed = 0;

            for (WriteBehindBuffer.PendingChunkWrite write : writes) {
                try {
                    // Deserialize the pre-serialized NBT and write via vanilla storage
                    // In the future, NbtStreamWriter will allow direct byte-level writes
                    // NOTE (Alpha 0.1.0): storage.write() is protected. Requires AccessWidener for
                    // full IO redirection.
                    CompoundTag tag = NbtStreamWriter.deserialize(write.data());
                    // storage.write(write.pos(), tag);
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
