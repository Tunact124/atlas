package com.atlas.memory.collection;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class Int2ObjectFlatMapTest {

    @Test
    void putAndGet() {
        Int2ObjectFlatMap<String> map = new Int2ObjectFlatMap<>();
        assertNull(map.put(10, "ten"));
        assertNull(map.put(5, "five"));
        assertNull(map.put(20, "twenty"));

        assertEquals("ten", map.get(10));
        assertEquals("five", map.get(5));
        assertEquals("twenty", map.get(20));
        assertNull(map.get(15));
        assertEquals(3, map.size());
    }

    @Test
    void putReplacesExisting() {
        Int2ObjectFlatMap<String> map = new Int2ObjectFlatMap<>();
        map.put(10, "old");
        String old = map.put(10, "new");

        assertEquals("old", old);
        assertEquals("new", map.get(10));
        assertEquals(1, map.size());
    }

    @Test
    void removeReturnsOldValue() {
        Int2ObjectFlatMap<String> map = new Int2ObjectFlatMap<>();
        map.put(1, "one");
        map.put(2, "two");
        map.put(3, "three");

        assertEquals("two", map.remove(2));
        assertNull(map.get(2));
        assertEquals(2, map.size());

        assertNull(map.remove(99));
    }

    @Test
    void sortedOrderMaintained() {
        Int2ObjectFlatMap<String> map = new Int2ObjectFlatMap<>();
        map.put(30, "thirty");
        map.put(10, "ten");
        map.put(20, "twenty");

        assertEquals(10, map.keyAt(0));
        assertEquals(20, map.keyAt(1));
        assertEquals(30, map.keyAt(2));
    }

    @Test
    void forEachInSortedOrder() {
        Int2ObjectFlatMap<String> map = new Int2ObjectFlatMap<>();
        map.put(3, "c");
        map.put(1, "a");
        map.put(2, "b");

        List<String> values = new ArrayList<>();
        map.forEach((k, v) -> values.add(v));

        assertEquals(List.of("a", "b", "c"), values);
    }

    @Test
    void containsKey() {
        Int2ObjectFlatMap<String> map = new Int2ObjectFlatMap<>();
        map.put(42, "answer");

        assertTrue(map.containsKey(42));
        assertFalse(map.containsKey(43));
    }

    @Test
    void clearMakesEmpty() {
        Int2ObjectFlatMap<String> map = new Int2ObjectFlatMap<>();
        map.put(1, "a");
        map.put(2, "b");
        map.clear();

        assertTrue(map.isEmpty());
        assertEquals(0, map.size());
        assertNull(map.get(1));
    }

    @Test
    void growsBeyondInitialCapacity() {
        Int2ObjectFlatMap<Integer> map = new Int2ObjectFlatMap<>(2);
        for (int i = 0; i < 100; i++) {
            map.put(i * 3, i);
        }
        assertEquals(100, map.size());
        for (int i = 0; i < 100; i++) {
            assertEquals(i, map.get(i * 3));
        }
    }

    @Test
    void indexOutOfBoundsThrows() {
        Int2ObjectFlatMap<String> map = new Int2ObjectFlatMap<>();
        map.put(1, "a");

        assertThrows(IndexOutOfBoundsException.class, () -> map.keyAt(1));
        assertThrows(IndexOutOfBoundsException.class, () -> map.keyAt(-1));
    }
}
