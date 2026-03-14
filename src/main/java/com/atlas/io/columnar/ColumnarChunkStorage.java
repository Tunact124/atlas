package com.atlas.io.columnar;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.atomic.AtomicLong;

public final class ColumnarChunkStorage {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Columnar");

    static final int MAGIC = 0x41544C43;  
    static final short FORMAT_VERSION = 1;

    static final int FIXED_HEADER_SIZE = 12;
    static final int COLUMN_COUNT = 6;
    static final int COLUMN_HEADER_SIZE = COLUMN_COUNT * 8;  
    static final int TOTAL_HEADER_SIZE = FIXED_HEADER_SIZE + COLUMN_HEADER_SIZE;

    private static final int BLOCKS_PER_SECTION = 16 * 16 * 16;  
    private static final int BIOMES_PER_SECTION = 4 * 4 * 4;     
    private static final int LIGHT_PER_SECTION = 2048;             

    private final AtomicLong columnarEncodes = new AtomicLong(0);
    private final AtomicLong columnarDecodes = new AtomicLong(0);
    private final AtomicLong partialDecodes = new AtomicLong(0);

    public byte[] encode(int sectionCount, byte[][] blockData, byte[][] biomeData,
                         byte[][] skyLight, byte[][] blockLight,
                         byte[] heightmaps, byte[] entityData) {

        int blocksLen = totalLength(blockData);
        int biomesLen = totalLength(biomeData);
        int skyLen = totalLength(skyLight);
        int blkLightLen = totalLength(blockLight);
        int hmapLen = heightmaps != null ? heightmaps.length : 0;
        int entityLen = entityData != null ? entityData.length : 0;

        int totalPayload = blocksLen + biomesLen + skyLen + blkLightLen + hmapLen + entityLen;
        int totalSize = TOTAL_HEADER_SIZE + totalPayload;

        ByteBuffer buffer = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN);

        buffer.putInt(MAGIC);
        buffer.putShort(FORMAT_VERSION);
        buffer.putShort((short) sectionCount);
        int flags = (entityData != null ? 0x01 : 0x00);
        buffer.putInt(flags);

        int dataStart = TOTAL_HEADER_SIZE;
        int currentOffset = dataStart;

        buffer.putInt(currentOffset);
        buffer.putInt(blocksLen);
        currentOffset += blocksLen;

        buffer.putInt(currentOffset);
        buffer.putInt(biomesLen);
        currentOffset += biomesLen;

        buffer.putInt(currentOffset);
        buffer.putInt(skyLen);
        currentOffset += skyLen;

        buffer.putInt(currentOffset);
        buffer.putInt(blkLightLen);
        currentOffset += blkLightLen;

        buffer.putInt(currentOffset);
        buffer.putInt(hmapLen);
        currentOffset += hmapLen;

        buffer.putInt(currentOffset);
        buffer.putInt(entityLen);

        writeColumnData(buffer, blockData);
        writeColumnData(buffer, biomeData);
        writeColumnData(buffer, skyLight);
        writeColumnData(buffer, blockLight);
        if (heightmaps != null) buffer.put(heightmaps);
        if (entityData != null) buffer.put(entityData);

        columnarEncodes.incrementAndGet();
        return buffer.array();
    }

    public byte[][] decodeBlocks(byte[] columnarData, int sectionCount) {
        partialDecodes.incrementAndGet();
        return decodeColumn(columnarData, 0, sectionCount, blockSectionSize(sectionCount));
    }

    public byte[][] decodeBiomes(byte[] columnarData, int sectionCount) {
        partialDecodes.incrementAndGet();
        return decodeColumn(columnarData, 1, sectionCount, biomeSectionSize());
    }

    public ColumnarChunkData decodeFull(byte[] columnarData) {
        ByteBuffer buf = ByteBuffer.wrap(columnarData).order(ByteOrder.LITTLE_ENDIAN);

        int magic = buf.getInt(0);
        if (magic != MAGIC) {
            throw new IllegalArgumentException(
                    "Invalid columnar magic: 0x" + Integer.toHexString(magic));
        }

        short version = buf.getShort(4);
        int sectionCount = buf.getShort(6) & 0xFFFF;
        int flags = buf.getInt(8);

        byte[][] blocks = decodeColumn(columnarData, 0, sectionCount, blockSectionSize(sectionCount));
        byte[][] biomes = decodeColumn(columnarData, 1, sectionCount, biomeSectionSize());
        byte[][] skyLight = decodeColumn(columnarData, 2, sectionCount, LIGHT_PER_SECTION);
        byte[][] blockLight = decodeColumn(columnarData, 3, sectionCount, LIGHT_PER_SECTION);

        int hmapOffset = buf.getInt(FIXED_HEADER_SIZE + 4 * 8);
        int hmapLen = buf.getInt(FIXED_HEADER_SIZE + 4 * 8 + 4);
        byte[] heightmaps = hmapLen > 0 ? extractSlice(columnarData, hmapOffset, hmapLen) : null;

        int entityOffset = buf.getInt(FIXED_HEADER_SIZE + 5 * 8);
        int entityLen = buf.getInt(FIXED_HEADER_SIZE + 5 * 8 + 4);
        byte[] entities = entityLen > 0 ? extractSlice(columnarData, entityOffset, entityLen) : null;

        columnarDecodes.incrementAndGet();
        return new ColumnarChunkData(sectionCount, blocks, biomes, skyLight, blockLight,
                heightmaps, entities, flags);
    }

    private byte[][] decodeColumn(byte[] data, int columnIndex, int sectionCount, int perSection) {
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int offset = buf.getInt(FIXED_HEADER_SIZE + columnIndex * 8);
        int length = buf.getInt(FIXED_HEADER_SIZE + columnIndex * 8 + 4);

        byte[][] sections = new byte[sectionCount][];
        int pos = offset;
        for (int i = 0; i < sectionCount && (pos - offset) < length; i++) {
            int sectionLen = Math.min(perSection, length - (pos - offset));
            sections[i] = extractSlice(data, pos, sectionLen);
            pos += sectionLen;
        }
        return sections;
    }

    private static byte[] extractSlice(byte[] data, int offset, int length) {
        byte[] slice = new byte[length];
        System.arraycopy(data, offset, slice, 0, length);
        return slice;
    }

    private static void writeColumnData(ByteBuffer buffer, byte[][] sectionArrays) {
        if (sectionArrays == null) return;
        for (byte[] section : sectionArrays) {
            if (section != null) buffer.put(section);
        }
    }

    private static int totalLength(byte[][] arrays) {
        if (arrays == null) return 0;
        int total = 0;
        for (byte[] arr : arrays) {
            if (arr != null) total += arr.length;
        }
        return total;
    }

    private static int blockSectionSize(int sectionCount) {
         
        return BLOCKS_PER_SECTION * 2;  
    }

    private static int biomeSectionSize() {
        return BIOMES_PER_SECTION * 4;  
    }

    public long columnarEncodes() { return columnarEncodes.get(); }
    public long columnarDecodes() { return columnarDecodes.get(); }
    public long partialDecodes() { return partialDecodes.get(); }

    public record ColumnarChunkData(
            int sectionCount,
            byte[][] blockData,
            byte[][] biomeData,
            byte[][] skyLight,
            byte[][] blockLight,
            byte[] heightmaps,
            byte[] entityData,
            int flags
    ) {
        public boolean hasEntities() { return (flags & 0x01) != 0; }
    }
}
