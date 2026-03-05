package com.atlas.io.columnar;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ColumnarChunkStorageTest {

    private ColumnarChunkStorage storage;

    @BeforeEach
    void setUp() {
        storage = new ColumnarChunkStorage();
    }

    @Test
    void encodeDecodeRoundTrip() {
        int sectionCount = 4;
        byte[][] blocks = createSectionData(sectionCount, 8192);
        byte[][] biomes = createSectionData(sectionCount, 256);
        byte[][] skyLight = createSectionData(sectionCount, 2048);
        byte[][] blockLight = createSectionData(sectionCount, 2048);
        byte[] heightmaps = new byte[256];
        byte[] entities = new byte[64];

        byte[] encoded = storage.encode(sectionCount, blocks, biomes, skyLight, blockLight,
                heightmaps, entities);

        ColumnarChunkStorage.ColumnarChunkData decoded = storage.decodeFull(encoded);

        assertEquals(sectionCount, decoded.sectionCount());
        assertTrue(decoded.hasEntities());
        assertNotNull(decoded.blockData());
        assertNotNull(decoded.biomeData());
        assertNotNull(decoded.heightmaps());
    }

    @Test
    void partialDecodeBlocksOnly() {
        int sectionCount = 2;
        byte[][] blocks = createSectionData(sectionCount, 8192);
        byte[][] biomes = createSectionData(sectionCount, 256);
        byte[][] skyLight = createSectionData(sectionCount, 2048);
        byte[][] blockLight = createSectionData(sectionCount, 2048);

        byte[] encoded = storage.encode(sectionCount, blocks, biomes, skyLight, blockLight,
                null, null);

        byte[][] decodedBlocks = storage.decodeBlocks(encoded, sectionCount);
        assertNotNull(decodedBlocks);
        assertEquals(sectionCount, decodedBlocks.length);
        assertEquals(1, storage.partialDecodes());
    }

    @Test
    void invalidMagicThrows() {
        byte[] garbage = new byte[100];
        assertThrows(IllegalArgumentException.class, () -> storage.decodeFull(garbage));
    }

    @Test
    void nullColumnsHandled() {
        int sectionCount = 1;
        byte[][] blocks = createSectionData(sectionCount, 8192);
        byte[][] biomes = createSectionData(sectionCount, 256);
        byte[][] skyLight = createSectionData(sectionCount, 2048);
        byte[][] blockLight = createSectionData(sectionCount, 2048);

        byte[] encoded = storage.encode(sectionCount, blocks, biomes, skyLight, blockLight,
                null, null);

        ColumnarChunkStorage.ColumnarChunkData decoded = storage.decodeFull(encoded);
        assertNull(decoded.heightmaps());
        assertNull(decoded.entityData());
        assertFalse(decoded.hasEntities());
    }

    @Test
    void metricsTrack() {
        int sectionCount = 1;
        byte[][] blocks = createSectionData(sectionCount, 8192);
        byte[][] biomes = createSectionData(sectionCount, 256);
        byte[][] sky = createSectionData(sectionCount, 2048);
        byte[][] blk = createSectionData(sectionCount, 2048);

        byte[] encoded = storage.encode(sectionCount, blocks, biomes, sky, blk, null, null);
        storage.decodeFull(encoded);

        assertEquals(1, storage.columnarEncodes());
        assertEquals(1, storage.columnarDecodes());
    }

    private static byte[][] createSectionData(int count, int perSection) {
        byte[][] data = new byte[count][];
        for (int i = 0; i < count; i++) {
            data[i] = new byte[perSection];
            for (int j = 0; j < perSection; j++) {
                data[i][j] = (byte) ((i * 37 + j) & 0xFF);
            }
        }
        return data;
    }
}
