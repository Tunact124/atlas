package com.atlas.generation.cache;

import com.atlas.io.serial.DirectChunkSerializer.SerializeBuffer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

/**
 * Packed memory representation of an entire chunk.
 *
 * Replaces the vanilla object tree (400+ objects per chunk, ~6KB overhead per
 * chunk just in object headers and pointers) with a single flat byte[] array
 * and a small int[] offset table.
 *
 * This dramatically reduces GC pressure and heap footprint for cached chunks,
 * while improving CPU cache locality during read queries.
 *
 * Memory layout within the flat array matches the streaming format:
 *   [Header: 32 bytes]
 *   [Section 0 data (variable size)]
 *   [Section 1 data (variable size)]
 *   ...
 */
public final class PackedChunk {

    private final byte[] data;
    private final int[] sectionOffsets;

    // Fixed Header Offsets
    private static final int OFF_CHUNK_X     = 0;
    private static final int OFF_CHUNK_Z     = 4;
    private static final int OFF_STATUS      = 8;
    private static final int OFF_SECTION_CNT = 12;
    private static final int OFF_INHABITED   = 16;
    private static final int OFF_MIN_SECTION = 24;
    private static final int HEADER_SIZE     = 32;

    /**
     * One-shot serialization from a LevelChunk into the packed representation.
     */
    public PackedChunk(LevelChunk chunk) {
        // Reuse a thread-local buffer to construct the packed bytes without allocation
        SerializeBuffer buf = com.atlas.io.serial.DirectChunkSerializer.acquire();
        try {
            buf.reset();

            // 1. Write Header (32 bytes)
            buf.writeInt(chunk.getPos().x);
            buf.writeInt(chunk.getPos().z);
            buf.writeInt(chunk.getPersistedStatus().hashCode()); // MC 1.21 status is an object/holder, we just hash it

            LevelChunkSection[] sections = chunk.getSections();
            buf.writeInt(sections.length);

            buf.writeLong(chunk.getInhabitedTime());
            buf.writeInt(chunk.getMinSection());

            // Pad remaining 4 bytes of the 32-byte header
            buf.writeInt(0);

            // 2. Write Sections
            this.sectionOffsets = new int[sections.length];
            for (int i = 0; i < sections.length; i++) {
                this.sectionOffsets[i] = buf.position();
                writeSection(buf, sections[i].getStates());
                // Cast safe because biomes are generally PalettedContainer under the hood
                writeSection(buf, (PalettedContainer<?>) sections[i].getBiomes());
            }

            // 3. Extract final byte array
            this.data = buf.toByteArray();

        } finally {
            // Buffer is kept in ThreadLocal
        }
    }

    /**
     * Reads the block state out of the packed palette data without unpacking
     * the entire section.
     *
     * @param localX 0-15
     * @param y      Absolute Y coordinate
     * @param localZ 0-15
     * @return The palette index for the block at that coordinate.
     */
    public int getBlockStateIndex(int localX, int y, int localZ) {
        int minSection = readInt(OFF_MIN_SECTION);
        int sectionIdx = (y >> 4) - minSection;

        if (sectionIdx < 0 || sectionIdx >= sectionOffsets.length) {
            return -1; // Out of bounds
        }

        int offset = sectionOffsets[sectionIdx];

        int bitsPerBlock = data[offset] & 0xFF;
        if (bitsPerBlock == 0) {
            // Single-value section — the state is simply the single palette entry
            return readVarInt(offset + 1);
        }

        // Section has a multi-value palette. Skip to the packed data.
        int pos = offset + 1;
        int paletteSize = readVarInt(pos);
        pos += varIntLength(paletteSize);

        // Skip the palette entries themselves
        for (int i = 0; i < paletteSize; i++) {
            int entryId = readVarInt(pos);
            pos += varIntLength(entryId);
        }

        // Now at the packed long[] data array
        int longsCount = readVarInt(pos);
        pos += varIntLength(longsCount);

        // Compute where in the packed longs our block lives
        int localIdx = (y & 15) * 256 + (localZ & 15) * 16 + (localX & 15);
        int entriesPerLong = 64 / bitsPerBlock;
        int longIdx = localIdx / entriesPerLong;
        int bitOffset = (localIdx % entriesPerLong) * bitsPerBlock;

        long packed = readLong(pos + longIdx * 8);

        // Extract the specific bits for this coordinate
        int paletteIdx = (int) ((packed >>> bitOffset) & ((1L << bitsPerBlock) - 1));

        return paletteIdx;
    }

    public int getChunkX() { return readInt(OFF_CHUNK_X); }
    public int getChunkZ() { return readInt(OFF_CHUNK_Z); }
    public int getStatusOrdinal() { return readInt(OFF_STATUS); }
    public int getSectionCount() { return readInt(OFF_SECTION_CNT); }

    /** Total bytes retained in memory for this chunk. */
    public int memoryFootprint() {
        return data.length + (sectionOffsets.length * 4) + 16 /* object header */;
    }

    // ═══════════════════════════════════════════
    //  Internal packing helpers
    // ═══════════════════════════════════════════

    private void writeSection(SerializeBuffer buf, PalettedContainer<?> container) {
        com.atlas.api.PalettedContainerAccessor accessor = (com.atlas.api.PalettedContainerAccessor) container;
        int bitsPerEntry = accessor.getBitsPerEntry();
        buf.writeByte(bitsPerEntry);

        if (bitsPerEntry == 0) {
            buf.writeVarInt(accessor.getSingleValueId());
            buf.writeVarInt(0); // empty data array length
        } else {
            int paletteSize = accessor.getPaletteSize();
            buf.writeVarInt(paletteSize);
            for (int i = 0; i < paletteSize; i++) {
                buf.writeVarInt(accessor.getPaletteEntry(i));
            }

            long[] rawData = accessor.getRawData();
            buf.writeVarInt(rawData.length);
            for (long raw : rawData) {
                buf.writeLong(raw);
            }
        }
    }

    private int readInt(int offset) {
        return ((data[offset] & 0xFF) << 24) |
               ((data[offset + 1] & 0xFF) << 16) |
               ((data[offset + 2] & 0xFF) << 8) |
               (data[offset + 3] & 0xFF);
    }

    private long readLong(int offset) {
        return ((long) readInt(offset) << 32) | (readInt(offset + 4) & 0xFFFFFFFFL);
    }

    private int readVarInt(int offset) {
        int value = 0;
        int position = 0;
        byte currentByte;

        do {
            currentByte = data[offset++];
            value |= (currentByte & 0x7F) << position;
            position += 7;
            if (position >= 32) {
                throw new RuntimeException("VarInt is too big");
            }
        } while ((currentByte & 0x80) != 0);

        return value;
    }

    private int varIntLength(int value) {
        for (int i = 1; i < 5; i++) {
            if ((value & -1 << i * 7) == 0) {
                return i;
            }
        }
        return 5;
    }
}
