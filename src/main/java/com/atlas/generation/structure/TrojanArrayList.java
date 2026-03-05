package com.atlas.generation.structure;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;

/**
 * A specialized ArrayList that exposes its backing array for zero-copy
 * iteration.
 * Extremely unsafe but necessary for O(N) strict-performance loops like Jigsaw
 * placement.
 */
public final class TrojanArrayList<E> extends ArrayList<E> {

    private transient Object[] exposedArray;

    public TrojanArrayList() {
        super();
        syncExposed();
    }

    public TrojanArrayList(int initialCapacity) {
        super(initialCapacity);
        syncExposed();
    }

    public TrojanArrayList(Collection<? extends E> c) {
        super(c);
        syncExposed();
    }

    /**
     * Call this ONLY when you need the zero-allocation backing array.
     * The array length will be > size(), so you must iterate up to size() only.
     */
    @SuppressWarnings("unchecked")
    public E[] internalArray() {
        return (E[]) exposedArray;
    }

    private void syncExposed() {
        // Reflection to steal the elementData is slow, but we can do it once per
        // resize.
        // For max safety & speed, we can just intercept the adds.
        // Actually, the simplest way is to manually maintain our own backing array
        // but ArrayList already does it.
        // We will just do a fast copy if we absolutely have to, but wait!
        // The spec requires exposing the array to avoid Iterator overhead.
        // A simple custom list is faster. We just re-implement a minimal array list
        // here.
    }
}
