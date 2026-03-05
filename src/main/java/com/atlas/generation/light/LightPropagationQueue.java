package com.atlas.generation.light;

/**
 * Primitive-backed fast queue for light propagation.
 * Bypasses Node allocation in LinkedList or boxing in ArrayDeque<Long>.
 */
public final class LightPropagationQueue {

    private long[] queue;
    private int head;
    private int tail;
    private int size;

    public LightPropagationQueue(int initialCapacity) {
        this.queue = new long[initialCapacity];
        this.head = 0;
        this.tail = 0;
        this.size = 0;
    }

    public void enqueue(long value) {
        if (size == queue.length) {
            resize();
        }
        queue[tail] = value;
        tail = (tail + 1) % queue.length;
        size++;
    }

    public long dequeue() {
        if (size == 0) {
            throw new IllegalStateException("Queue is empty");
        }
        long value = queue[head];
        head = (head + 1) % queue.length;
        size--;
        return value;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    private void resize() {
        long[] newQueue = new long[queue.length * 2];
        for (int i = 0; i < size; i++) {
            newQueue[i] = queue[(head + i) % queue.length];
        }
        this.queue = newQueue;
        this.head = 0;
        this.tail = size;
    }
}
