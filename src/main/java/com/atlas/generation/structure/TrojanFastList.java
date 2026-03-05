package com.atlas.generation.structure;

import java.util.Arrays;

/**
 * A specialized list that bypasses ArrayList overhead and Iterator allocations,
 * exposing the raw array directly to the Jigsaw algorithms.
 */
public final class TrojanFastList<E> {
    public Object[] data;
    public int size;

    public TrojanFastList(int capacity) {
        this.data = new Object[capacity];
    }

    public void add(E element) {
        if (size == data.length) {
            data = Arrays.copyOf(data, data.length * 2);
        }
        data[size++] = element;
    }

    @SuppressWarnings("unchecked")
    public E get(int index) {
        return (E) data[index];
    }
}
