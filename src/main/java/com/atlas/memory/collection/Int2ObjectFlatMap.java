package com.atlas.memory.collection;

import java.util.Arrays;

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

    @SuppressWarnings("unchecked")
    public V put(int key, V value) {
        int idx = Arrays.binarySearch(keys, 0, size, key);
        if (idx >= 0) {
            V old = (V) values[idx];
            values[idx] = value;
            return old;
        }

        int insertionPoint = -(idx + 1);
        ensureCapacity(size + 1);

        System.arraycopy(keys, insertionPoint, keys, insertionPoint + 1, size - insertionPoint);
        System.arraycopy(values, insertionPoint, values, insertionPoint + 1, size - insertionPoint);

        keys[insertionPoint] = key;
        values[insertionPoint] = value;
        size++;
        return null;
    }

    @SuppressWarnings("unchecked")
    public V get(int key) {
        int idx = Arrays.binarySearch(keys, 0, size, key);
        return idx >= 0 ? (V) values[idx] : null;
    }

    public boolean containsKey(int key) {
        return Arrays.binarySearch(keys, 0, size, key) >= 0;
    }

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
        values[size] = null;  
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

    public int keyAt(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("index=" + index + ", size=" + size);
        }
        return keys[index];
    }

    @SuppressWarnings("unchecked")
    public V valueAt(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("index=" + index + ", size=" + size);
        }
        return (V) values[index];
    }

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
