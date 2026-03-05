package com.atlas.generation.concurrent;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LockFreeChunkMapTest {

    // Mockito struggles deeply with Minecraft's 'ChunkHolder' due to its internal 
    // threading and state logic. We use a fast, clean fake for the Map testing.
    private ChunkHolder createMockHolder(int x, int z) {
        return new ChunkHolder(new ChunkPos(x, z), 0, null, null, null, null);
    }

    @Test
    void putIfAbsentAndGetWorksCorrectly() {
        LockFreeChunkMap map = new LockFreeChunkMap();
        ChunkHolder mockHolder = createMockHolder(5, 10);

        // Put a holder
        ChunkHolder result = map.putIfAbsent(5, 10, mockHolder);
        assertSame(mockHolder, result);

        // Get the holder
        ChunkHolder retrieved = map.get(5, 10);
        assertSame(mockHolder, retrieved);

        // Try put again, should return existing
        ChunkHolder mockHolder2 = createMockHolder(5, 10);
        ChunkHolder result2 = map.putIfAbsent(5, 10, mockHolder2);
        assertSame(mockHolder, result2); // Returns the FIRST inserted one
    }

    @Test
    void mapHandlesNegativeCoordinatesThroughWrapping() {
        LockFreeChunkMap map = new LockFreeChunkMap();
        ChunkHolder mockHolder = createMockHolder(-5, -10);

        map.putIfAbsent(-5, -10, mockHolder);
        ChunkHolder retrieved = map.get(-5, -10);

        assertSame(mockHolder, retrieved);
    }

    @Test
    void removeDeletesHolder() {
        LockFreeChunkMap map = new LockFreeChunkMap();
        ChunkHolder mockHolder = createMockHolder(0, 0);

        map.putIfAbsent(0, 0, mockHolder);
        assertNotNull(map.get(0, 0));

        ChunkHolder removed = map.remove(0, 0);
        assertSame(mockHolder, removed);
        assertNull(map.get(0, 0));
    }

    @Test
    void replaceUpdatesHolderSuccessfully() {
        LockFreeChunkMap map = new LockFreeChunkMap();
        ChunkHolder oldHolder = createMockHolder(10, 10);
        ChunkHolder newHolder = createMockHolder(10, 10);

        map.putIfAbsent(10, 10, oldHolder);

        boolean replaced = map.replace(10, 10, oldHolder, newHolder);
        assertTrue(replaced);
        assertSame(newHolder, map.get(10, 10));
    }

    @Test
    void replaceFailsIfOldHolderDoesNotMatch() {
        LockFreeChunkMap map = new LockFreeChunkMap();
        ChunkHolder currentHolder = createMockHolder(10, 10);
        ChunkHolder wrongOldHolder = createMockHolder(10, 10);
        ChunkHolder newHolder = createMockHolder(10, 10);

        map.putIfAbsent(10, 10, currentHolder);

        boolean replaced = map.replace(10, 10, wrongOldHolder, newHolder);
        assertFalse(replaced);
        assertSame(currentHolder, map.get(10, 10)); // Unchanged
    }

    @Test
    void clearRemovesAllHolders() {
        LockFreeChunkMap map = new LockFreeChunkMap();
        map.putIfAbsent(1, 1, createMockHolder(1, 1));
        map.putIfAbsent(2, 2, createMockHolder(2, 2));
        map.putIfAbsent(63, 63, createMockHolder(63, 63));

        map.clear();

        assertNull(map.get(1, 1));
        assertNull(map.get(2, 2));
        assertNull(map.get(63, 63));
    }
}
