package com.atlas.io.arf;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Atlas Region Format (ARF) file — replaces vanilla .mca region files.
 *
 * Uses ByteBuffer (stable Java 21 API) — no --enable-preview required.
 */
public final class ARFRegionFile implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/ARF");

    private final Path filePath;
    private final FileChannel channel;
    private final int regionX;
    private final int regionZ;

    private ByteBuffer headerBuffer;
    private long nextWriteOffset;

    private ARFRegionFile(Path filePath, FileChannel channel, int regionX, int regionZ) {
        this.filePath = filePath;
        this.channel = channel;
        this.regionX = regionX;
        this.regionZ = regionZ;
    }

    public static ARFRegionFile create(Path filePath, int regionX, int regionZ) throws IOException {
        FileChannel channel = FileChannel.open(filePath,
                StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);

        ARFRegionFile file = new ARFRegionFile(filePath, channel, regionX, regionZ);
        file.initializeNewFile();
        return file;
    }

    public static ARFRegionFile open(Path filePath, int regionX, int regionZ) throws IOException {
        if (!filePath.toFile().exists()) {
            return create(filePath, regionX, regionZ);
        }

        FileChannel channel = FileChannel.open(filePath,
                StandardOpenOption.READ, StandardOpenOption.WRITE);

        ARFRegionFile file = new ARFRegionFile(filePath, channel, regionX, regionZ);
        file.loadHeader();
        return file;
    }

    private void initializeNewFile() throws IOException {
        int totalHeaderSize = ARFHeader.DATA_START;
        headerBuffer = ByteBuffer.allocateDirect(totalHeaderSize).order(ByteOrder.LITTLE_ENDIAN);

        // Zero fill
        for (int i = 0; i < totalHeaderSize; i++) {
            headerBuffer.put(i, (byte) 0);
        }

        ARFHeader.writeHeader(headerBuffer, regionX, regionZ, 0, (short) 0);

        headerBuffer.position(0).limit(totalHeaderSize);
        channel.write(headerBuffer, 0);
        nextWriteOffset = totalHeaderSize;
    }

    private void loadHeader() throws IOException {
        int totalHeaderSize = ARFHeader.DATA_START;
        headerBuffer = ByteBuffer.allocateDirect(totalHeaderSize).order(ByteOrder.LITTLE_ENDIAN);
        headerBuffer.position(0).limit(totalHeaderSize);
        channel.read(headerBuffer, 0);

        long magic = ARFHeader.readMagic(headerBuffer);
        if (magic != ARFHeader.MAGIC) {
            throw new IOException("Invalid ARF magic: " + Long.toHexString(magic));
        }

        nextWriteOffset = channel.size();
    }

    public void writeChunk(int localX, int localZ, byte[] chunkBlob) throws IOException {
        int slotIndex = ARFHeader.chunkSlotIndex(localX, localZ);
        long writeOffset = nextWriteOffset;
        int blobSize = chunkBlob.length;

        ByteBuffer blobBuffer = ByteBuffer.allocateDirect(blobSize).order(ByteOrder.LITTLE_ENDIAN);
        blobBuffer.put(chunkBlob);
        blobBuffer.flip();
        channel.write(blobBuffer, writeOffset);

        ARFHeader.writeChunkOffset(headerBuffer, slotIndex, writeOffset, blobSize);

        int entryOffset = ARFHeader.offsetTableEntryOffset(slotIndex);
        ByteBuffer entrySlice = headerBuffer.slice(entryOffset, 8).order(ByteOrder.LITTLE_ENDIAN);
        channel.write(entrySlice, entryOffset);

        nextWriteOffset = writeOffset + blobSize;

        int chunkCount = ARFHeader.readChunkCount(headerBuffer);
        headerBuffer.putInt(ARFHeader.CHUNK_COUNT_OFFSET, chunkCount + 1);
    }

    public byte[] readChunk(int localX, int localZ) throws IOException {
        int slotIndex = ARFHeader.chunkSlotIndex(localX, localZ);
        long dataOffset = ARFHeader.readChunkDataOffset(headerBuffer, slotIndex);
        int dataSize = ARFHeader.readChunkDataSize(headerBuffer, slotIndex);

        if (dataOffset == 0 || dataSize == 0) {
            return null;
        }

        ByteBuffer readBuf = ByteBuffer.allocateDirect(dataSize).order(ByteOrder.LITTLE_ENDIAN);
        channel.read(readBuf, dataOffset);
        readBuf.flip();
        byte[] result = new byte[dataSize];
        readBuf.get(result);
        return result;
    }

    public boolean hasChunk(int localX, int localZ) {
        int slotIndex = ARFHeader.chunkSlotIndex(localX, localZ);
        return ARFHeader.readChunkDataOffset(headerBuffer, slotIndex) != 0;
    }

    public void syncMetadata() throws IOException {
        ByteBuffer headerSlice = headerBuffer.slice(0, ARFHeader.DATA_START).order(ByteOrder.LITTLE_ENDIAN);
        channel.write(headerSlice, 0);
        channel.force(true);
    }

    public int getRegionX() {
        return regionX;
    }

    public int getRegionZ() {
        return regionZ;
    }

    @Override
    public void close() throws IOException {
        try {
            syncMetadata();
        } catch (IOException e) {
            LOGGER.warn("Failed to sync ARF metadata on close: {}", e.getMessage());
        }
        channel.close();
    }
}
