package com.atlas.memory.collection;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LongOpenHashSetTest {

    @Test
    void addContainsRemove() {
        LongOpenHashSet set = new LongOpenHashSet();
        assertTrue(set.add(42L));
        assertTrue(set.add(100L));
        assertFalse(set.add(42L)); // duplicate

        assertTrue(set.contains(42L));
        assertTrue(set.contains(100L));
        assertFalse(set.contains(99L));

        assertEquals(2, set.size());

        assertTrue(set.remove(42L));
        assertFalse(set.contains(42L));
        assertEquals(1, set.size());

        assertFalse(set.remove(999L));
    }

    @Test
    void resizeMaintainsElements() {
        LongOpenHashSet set = new LongOpenHashSet(4);
        for (long i = 1; i <= 1000; i++) {
            assertTrue(set.add(i));
        }
        assertEquals(1000, set.size());
        for (long i = 1; i <= 1000; i++) {
            assertTrue(set.contains(i), "Missing: " + i);
        }
    }

    @Test
    void clearResetsState() {
        LongOpenHashSet set = new LongOpenHashSet();
        set.add(1L);
        set.add(2L);
        set.clear();

        assertEquals(0, set.size());
        assertTrue(set.isEmpty());
        assertFalse(set.contains(1L));
    }

    @Test
    void forEachVisitsAll() {
        LongOpenHashSet set = new LongOpenHashSet();
        Set<Long> expected = Set.of(10L, 20L, 30L, 40L);
        expected.forEach(set::add);

        Set<Long> visited = new HashSet<>();
        set.forEach(visited::add);

        assertEquals(expected, visited);
    }

    @Test
    void sentinelValueRejected() {
        LongOpenHashSet set = new LongOpenHashSet();
        assertThrows(IllegalArgumentException.class, () -> set.add(Long.MIN_VALUE));
    }

    @Test
    void chunkPositionPattern() {
        // Simulates typical chunk position storage
        LongOpenHashSet set = new LongOpenHashSet(256);
        for (int x = -16; x <= 16; x++) {
            for (int z = -16; z <= 16; z++) {
                long packed = ((long) x << 32) | (z & 0xFFFFFFFFL);
                set.add(packed);
            }
        }
        assertEquals(33 * 33, set.size());

        long probe = ((long) 5 << 32) | (10 & 0xFFFFFFFFL);
        assertTrue(set.contains(probe));
    }

    @Test
    void randomStressTest() {
        Random rng = new Random(54321);
        LongOpenHashSet set = new LongOpenHashSet();
        Set<Long> reference = new HashSet<>();

        for (int i = 0; i < 5000; i++) {
            long val = rng.nextLong();
            if (val == Long.MIN_VALUE) val++;
            boolean added = set.add(val);
            assertEquals(reference.add(val), added);
        }
        assertEquals(reference.size(), set.size());

        for (long val : reference) {
            assertTrue(set.contains(val));
        }
    }
}
