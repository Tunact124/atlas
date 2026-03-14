package com.atlas.generation.structure;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;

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

    @SuppressWarnings("unchecked")
    public E[] internalArray() {
        return (E[]) exposedArray;
    }

    private void syncExposed() {
         
    }
}
