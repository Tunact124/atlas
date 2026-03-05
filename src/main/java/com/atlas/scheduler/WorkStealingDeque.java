package com.atlas.scheduler;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

public final class WorkStealingDeque<T> {

    private static final int INITIAL_LOG_CAPACITY = 10;

    private volatile CircularArray<T> array;
    private final AtomicLong top = new AtomicLong(0);
    private final AtomicLong bottom = new AtomicLong(0);

    public WorkStealingDeque() {
        this.array = new CircularArray<>(INITIAL_LOG_CAPACITY);
    }

    @SuppressWarnings("unchecked")
    public void pushBottom(T item) {
        long b = bottom.get();
        long t = top.get();
        CircularArray<T> a = array;

        if (b - t >= a.capacity() - 1) {
            a = a.grow((int) b, (int) t);
            array = a;
        }

        a.put((int) b, item);
        bottom.lazySet(b + 1);
    }

    @SuppressWarnings("unchecked")
    public T popBottom() {
        long b = bottom.get() - 1;
        bottom.set(b);
        CircularArray<T> a = array;
        long t = top.get();

        if (t > b) {
            bottom.set(t);
            return null;
        }

        T item = a.get((int) b);

        if (t < b) {
            return item;
        }

        if (!top.compareAndSet(t, t + 1)) {
            item = null;
        }
        bottom.set(t + 1);
        return item;
    }

    @SuppressWarnings("unchecked")
    public T steal() {
        long t = top.get();
        long b = bottom.get();

        if (t >= b) {
            return null;
        }

        CircularArray<T> a = array;
        T item = a.get((int) t);

        if (!top.compareAndSet(t, t + 1)) {
            return null;
        }

        return item;
    }

    public int size() {
        long b = bottom.get();
        long t = top.get();
        return (int) Math.max(0, b - t);
    }

    public boolean isEmpty() {
        return size() == 0;
    }

    @SuppressWarnings("unchecked")
    private static final class CircularArray<T> {
        private final int logCapacity;
        private final Object[] segment;

        CircularArray(int logCapacity) {
            this.logCapacity = logCapacity;
            this.segment = new Object[1 << logCapacity];
        }

        int capacity() {
            return 1 << logCapacity;
        }

        T get(int index) {
            return (T) segment[index & (capacity() - 1)];
        }

        void put(int index, T value) {
            segment[index & (capacity() - 1)] = value;
        }

        CircularArray<T> grow(int bottom, int top) {
            CircularArray<T> newArray = new CircularArray<>(logCapacity + 1);
            for (int i = top; i < bottom; i++) {
                newArray.put(i, get(i));
            }
            return newArray;
        }
    }
}
