package com.atlas.memory.collection;

import java.util.Arrays;

/**
 * Open-addressing, linear-probing hash set for unboxed {@code long} keys.
 * Designed for chunk position sets (packed chunkX/chunkZ coordinates).
 *
 * Properties:
 *   - No boxing — keys stored in a flat {@code long[]}
 *   - Cache-line-friendly linear probing (sequential memory access)
 *   - Robin Hood hashing for bounded probe lengths
 *   - Automatic resize at 75% load factor
 */
public final class LongOpenHashSet {

    private static final long EMPTY = Long.MIN_VALUE;
    private static final float LOAD_FACTOR = 0.75f;
    private static final int MINIMUM_CAPACITY = 16;

    private long[] keys;
    private int size;
    private int resizeThreshold;

    public LongOpenHashSet() {
        this(MINIMUM_CAPACITY);
    }

    public LongOpenHashSet(int expectedSize) {
        int capacity = tableSizeFor(Math.max(MINIMUM_CAPACITY, (int) (expectedSize / LOAD_FACTOR) + 1));
        this.keys = new long[capacity];
        Arrays.fill(this.keys, EMPTY);
        this.size = 0;
        this.resizeThreshold = (int) (capacity * LOAD_FACTOR);
    }

    public boolean add(long key) {
        if (key == EMPTY) {
            throw new IllegalArgumentException("Cannot store Long.MIN_VALUE (reserved as sentinel)");
        }
        if (size >= resizeThreshold) {
            resize(keys.length * 2);
        }
        int mask = keys.length - 1;
        int slot = hash(key) & mask;
        int dist = 0;

        while (true) {
            long existing = keys[slot];
            if (existing == EMPTY) {
                keys[slot] = key;
                size++;
                return true;
            }
            if (existing == key) {
                return false; // already present
            }

            // Robin Hood: if current probe distance exceeds the existing element's
            // probe distance, swap and continue inserting the displaced element
            int existingDist = (slot - (hash(existing) & mask)) & mask;
            if (dist > existingDist) {
                keys[slot] = key;
                key = existing;
                dist = existingDist;
            }

            slot = (slot + 1) & mask;
            dist++;
        }
    }

    public boolean contains(long key) {
        if (key == EMPTY) return false;
        int mask = keys.length - 1;
        int slot = hash(key) & mask;
        int dist = 0;

        while (true) {
            long existing = keys[slot];
            if (existing == EMPTY) return false;
            if (existing == key) return true;

            int existingDist = (slot - (hash(existing) & mask)) & mask;
            if (dist > existingDist) return false; // Robin Hood invariant: key would have been here

            slot = (slot + 1) & mask;
            dist++;
        }
    }

    public boolean remove(long key) {
        if (key == EMPTY) return false;
        int mask = keys.length - 1;
        int slot = hash(key) & mask;

        while (true) {
            long existing = keys[slot];
            if (existing == EMPTY) return false;
            if (existing == key) {
                // Backward-shift deletion to maintain Robin Hood invariant
                shiftBack(slot, mask);
                size--;
                return true;
            }
            slot = (slot + 1) & mask;
        }
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public void clear() {
        Arrays.fill(keys, EMPTY);
        size = 0;
    }

    /** Iterate all stored keys. Consumer receives each key exactly once. */
    public void forEach(LongConsumer consumer) {
        for (long key : keys) {
            if (key != EMPTY) {
                consumer.accept(key);
            }
        }
    }

    @FunctionalInterface
    public interface LongConsumer {
        void accept(long value);
    }

    // --- Internals ---

    private void shiftBack(int slot, int mask) {
        int next = (slot + 1) & mask;
        while (true) {
            long nextKey = keys[next];
            if (nextKey == EMPTY) break;

            int naturalSlot = hash(nextKey) & mask;
            int dist = (next - naturalSlot) & mask;
            if (dist == 0) break;

            keys[slot] = nextKey;
            slot = next;
            next = (next + 1) & mask;
        }
        keys[slot] = EMPTY;
    }

    private void resize(int newCapacity) {
        long[] oldKeys = keys;
        keys = new long[newCapacity];
        Arrays.fill(keys, EMPTY);
        resizeThreshold = (int) (newCapacity * LOAD_FACTOR);
        size = 0;

        for (long key : oldKeys) {
            if (key != EMPTY) {
                add(key);
            }
        }
    }

    /** Stafford variant 13 of MurmurHash3 64-bit finalizer. */
    private static int hash(long key) {
        key ^= (key >>> 30);
        key *= 0xbf58476d1ce4e5b9L;
        key ^= (key >>> 27);
        key *= 0x94d049bb133111ebL;
        key ^= (key >>> 31);
        return (int) (key ^ (key >>> 32));
    }

    private static int tableSizeFor(int cap) {
        int n = -1 >>> Integer.numberOfLeadingZeros(cap - 1);
        return (n < 0) ? 1 : (n >= (1 << 30)) ? (1 << 30) : n + 1;
    }
}
