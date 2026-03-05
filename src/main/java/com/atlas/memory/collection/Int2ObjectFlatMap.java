package com.atlas.memory.collection;

import java.util.Arrays;

/**
 * Sorted parallel-array map from {@code int} keys to {@code Object} values.
 * Binary search on the int key array — zero per-entry overhead, excellent locality.
 *
 * Designed for palette lookups where the key space is small (block state IDs)
 * and insertions happen in bulk during section serialization.
 *
 * Not thread-safe — intended for single-threaded generation or transition contexts.
 */
public final class Int2ObjectFlatMap<V> {

    private static final int DEFAULT_CAPACITY = 16;

    private int[] keys;
    private Object[] values;
    private int size;

    public Int2ObjectFlatMap() {
        this(DEFAULT_CAPACITY);
    }

    public Int2ObjectFlatMap(int initialCapacity) {
        this.keys = new int[initialCapacity];
        this.values = new Object[initialCapacity];
        this.size = 0;
    }

    /**
     * Insert or replace a value for the given key. Maintains sorted key order.
     *
     * @return the previous value if the key already existed, otherwise null
     */
    @SuppressWarnings("unchecked")
    public V put(int key, V value) {
        int idx = Arrays.binarySearch(keys, 0, size, key);
        if (idx >= 0) {
            V old = (V) values[idx];
            values[idx] = value;
            return old;
        }

        // Insertion point (negative index from binarySearch)
        int insertionPoint = -(idx + 1);
        ensureCapacity(size + 1);

        // Shift right to maintain sort
        System.arraycopy(keys, insertionPoint, keys, insertionPoint + 1, size - insertionPoint);
        System.arraycopy(values, insertionPoint, values, insertionPoint + 1, size - insertionPoint);

        keys[insertionPoint] = key;
        values[insertionPoint] = value;
        size++;
        return null;
    }

    /** Retrieve the value for the given key, or null if absent. */
    @SuppressWarnings("unchecked")
    public V get(int key) {
        int idx = Arrays.binarySearch(keys, 0, size, key);
        return idx >= 0 ? (V) values[idx] : null;
    }

    public boolean containsKey(int key) {
        return Arrays.binarySearch(keys, 0, size, key) >= 0;
    }

    /** Remove the entry for the given key. Returns the removed value or null. */
    @SuppressWarnings("unchecked")
    public V remove(int key) {
        int idx = Arrays.binarySearch(keys, 0, size, key);
        if (idx < 0) return null;

        V old = (V) values[idx];
        int moveCount = size - idx - 1;
        if (moveCount > 0) {
            System.arraycopy(keys, idx + 1, keys, idx, moveCount);
            System.arraycopy(values, idx + 1, values, idx, moveCount);
        }
        size--;
        values[size] = null; // help GC
        return old;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public void clear() {
        Arrays.fill(values, 0, size, null);
        size = 0;
    }

    /** Direct access to the key at a given index (0-based, sorted order). */
    public int keyAt(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("index=" + index + ", size=" + size);
        }
        return keys[index];
    }

    /** Direct access to the value at a given index (0-based, sorted order). */
    @SuppressWarnings("unchecked")
    public V valueAt(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("index=" + index + ", size=" + size);
        }
        return (V) values[index];
    }

    /** Iterate all entries in sorted key order. */
    @SuppressWarnings("unchecked")
    public void forEach(IntObjectConsumer<V> consumer) {
        for (int i = 0; i < size; i++) {
            consumer.accept(keys[i], (V) values[i]);
        }
    }

    @FunctionalInterface
    public interface IntObjectConsumer<V> {
        void accept(int key, V value);
    }

    private void ensureCapacity(int minCapacity) {
        if (minCapacity <= keys.length) return;
        int newCapacity = Math.max(keys.length * 2, minCapacity);
        keys = Arrays.copyOf(keys, newCapacity);
        values = Arrays.copyOf(values, newCapacity);
    }
}
