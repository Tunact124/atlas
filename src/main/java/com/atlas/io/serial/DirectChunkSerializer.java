package com.atlas.io.serial;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Zero-allocation streaming NBT serializer.
 *
 * Writes NBT tag data directly to a reusable thread-local byte buffer
 * without creating intermediate CompoundTag / ListTag objects. After JIT
 * warmup, the entire serialize path is allocation-free.
 *
 * Thread-local buffers auto-grow but never shrink, converging to the
 * largest chunk seen on each thread. Typical steady-state: 128-256KB.
 */
public final class DirectChunkSerializer {

    private static final int INITIAL_CAPACITY = 1 << 18; // 256KB
    private static final int MAX_CAPACITY = 1 << 22;     // 4MB safety cap

    // NBT type tags
    static final byte TAG_END = 0;
    static final byte TAG_BYTE = 1;
    static final byte TAG_SHORT = 2;
    static final byte TAG_INT = 3;
    static final byte TAG_LONG = 4;
    static final byte TAG_FLOAT = 5;
    static final byte TAG_DOUBLE = 6;
    static final byte TAG_BYTE_ARRAY = 7;
    static final byte TAG_STRING = 8;
    static final byte TAG_LIST = 9;
    static final byte TAG_COMPOUND = 10;
    static final byte TAG_INT_ARRAY = 11;
    static final byte TAG_LONG_ARRAY = 12;

    private static final ThreadLocal<SerializeBuffer> BUFFERS =
            ThreadLocal.withInitial(() -> new SerializeBuffer(INITIAL_CAPACITY));

    private static final AtomicLong totalSerializations = new AtomicLong();
    private static final AtomicLong totalBytesWritten = new AtomicLong();

    private DirectChunkSerializer() {}

    /**
     * The reusable, thread-local serialization buffer.
     * Zero-allocation after warmup: all writes go directly to data[].
     */
    public static final class SerializeBuffer {
        byte[] data;
        int position;

        SerializeBuffer(int capacity) {
            this.data = new byte[capacity];
        }

        public void reset() { position = 0; }

        // ═══════════════════════════════════════════
        //  Primitive writes — no boxing, no objects
        // ═══════════════════════════════════════════

        public void writeByte(int v) {
            ensureCapacity(1);
            data[position++] = (byte) v;
        }

        public void writeShort(int v) {
            ensureCapacity(2);
            data[position++] = (byte) (v >>> 8);
            data[position++] = (byte) v;
        }

        public void writeInt(int v) {
            ensureCapacity(4);
            data[position++] = (byte) (v >>> 24);
            data[position++] = (byte) (v >>> 16);
            data[position++] = (byte) (v >>> 8);
            data[position++] = (byte) v;
        }

        public void writeLong(long v) {
            ensureCapacity(8);
            data[position++] = (byte) (v >>> 56);
            data[position++] = (byte) (v >>> 48);
            data[position++] = (byte) (v >>> 40);
            data[position++] = (byte) (v >>> 32);
            data[position++] = (byte) (v >>> 24);
            data[position++] = (byte) (v >>> 16);
            data[position++] = (byte) (v >>> 8);
            data[position++] = (byte) v;
        }

        public void writeFloat(float v) {
            writeInt(Float.floatToRawIntBits(v));
        }

        public void writeDouble(double v) {
            writeLong(Double.doubleToRawLongBits(v));
        }

        /**
         * Write a Modified UTF-8 string inline — no intermediate byte array.
         */
        public void writeString(String s) {
            int len = s.length();
            // Worst case: 3 bytes per char + 2 byte length prefix
            ensureCapacity(2 + len * 3);
            writeShort(len);
            for (int i = 0; i < len; i++) {
                char c = s.charAt(i);
                if (c >= 0x01 && c <= 0x7F) {
                    data[position++] = (byte) c;
                } else if (c <= 0x07FF) {
                    data[position++] = (byte) (0xC0 | (c >> 6));
                    data[position++] = (byte) (0x80 | (c & 0x3F));
                } else {
                    data[position++] = (byte) (0xE0 | (c >> 12));
                    data[position++] = (byte) (0x80 | ((c >> 6) & 0x3F));
                    data[position++] = (byte) (0x80 | (c & 0x3F));
                }
            }
        }

        public void writeVarInt(int v) {
            ensureCapacity(5);
            while ((v & ~0x7F) != 0) {
                data[position++] = (byte) ((v & 0x7F) | 0x80);
                v >>>= 7;
            }
            data[position++] = (byte) v;
        }

        // ═══════════════════════════════════════════
        //  NBT structure helpers
        // ═══════════════════════════════════════════

        /** Begin a named compound tag. */
        public void beginCompound(String name) {
            writeByte(TAG_COMPOUND);
            writeString(name);
        }

        /** Begin the root compound (empty name). */
        public void beginRootCompound() {
            writeByte(TAG_COMPOUND);
            writeShort(0); // empty name
        }

        /** End any compound tag. */
        public void endCompound() {
            writeByte(TAG_END);
        }

        /** Write a named int tag. */
        public void writeNamedInt(String name, int value) {
            writeByte(TAG_INT);
            writeString(name);
            writeInt(value);
        }

        /** Write a named byte tag. */
        public void writeNamedByte(String name, int value) {
            writeByte(TAG_BYTE);
            writeString(name);
            writeByte(value);
        }

        /** Write a named long tag. */
        public void writeNamedLong(String name, long value) {
            writeByte(TAG_LONG);
            writeString(name);
            writeLong(value);
        }

        /** Write a named string tag. */
        public void writeNamedString(String name, String value) {
            writeByte(TAG_STRING);
            writeString(name);
            writeString(value);
        }

        /** Begin a named list tag. */
        public void beginList(String name, byte elementType, int length) {
            writeByte(TAG_LIST);
            writeString(name);
            writeByte(elementType);
            writeInt(length);
        }

        /** Write a named long array tag. */
        public void writeNamedLongArray(String name, long[] values) {
            writeByte(TAG_LONG_ARRAY);
            writeString(name);
            writeInt(values.length);
            ensureCapacity(values.length * 8);
            for (long v : values) {
                writeLong(v);
            }
        }

        /** Write a named int array tag. */
        public void writeNamedIntArray(String name, int[] values) {
            writeByte(TAG_INT_ARRAY);
            writeString(name);
            writeInt(values.length);
            ensureCapacity(values.length * 4);
            for (int v : values) {
                writeInt(v);
            }
        }

        /** Write a named byte array tag. */
        public void writeNamedByteArray(String name, byte[] values) {
            writeByte(TAG_BYTE_ARRAY);
            writeString(name);
            writeInt(values.length);
            ensureCapacity(values.length);
            System.arraycopy(values, 0, data, position, values.length);
            position += values.length;
        }

        // ═══════════════════════════════════════════
        //  Section writing (palette-compressed)
        // ═══════════════════════════════════════════

        /**
         * Write a palette-compressed section directly from raw data.
         * Avoids constructing intermediate PalettedContainer objects.
         *
         * @param bitsPerEntry  bits per block state index
         * @param paletteIds    global block state IDs in the palette (null if single-value)
         * @param packedData    packed long array of palette indices (null if single-value)
         * @param singleValueId global ID if single-value palette (-1 if not)
         */
        public void writePaletteSection(int bitsPerEntry, int[] paletteIds,
                                        long[] packedData, int singleValueId) {
            writeByte(bitsPerEntry);

            if (bitsPerEntry == 0) {
                writeVarInt(singleValueId);
                writeVarInt(0); // empty data array
            } else {
                writeVarInt(paletteIds.length);
                for (int id : paletteIds) {
                    writeVarInt(id);
                }
                writeVarInt(packedData.length);
                for (long l : packedData) {
                    writeLong(l);
                }
            }
        }

        // ═══════════════════════════════════════════
        //  Output
        // ═══════════════════════════════════════════

        /** Return a trimmed copy of the serialized data. */
        public byte[] toByteArray() {
            byte[] result = new byte[position];
            System.arraycopy(data, 0, result, 0, position);
            return result;
        }

        /** Current write position (number of bytes written). */
        public int position() { return position; }

        private void ensureCapacity(int additional) {
            if (position + additional <= data.length) return;
            int newCapacity = Math.min(MAX_CAPACITY,
                    Math.max(data.length * 2, position + additional));
            if (newCapacity > MAX_CAPACITY) {
                throw new IllegalStateException(
                        "Chunk serialization exceeded " + MAX_CAPACITY + " byte safety cap");
            }
            byte[] newData = new byte[newCapacity];
            System.arraycopy(data, 0, newData, 0, position);
            data = newData;
        }
    }

    // ═══════════════════════════════════════════
    //  Public API
    // ═══════════════════════════════════════════

    /**
     * Acquire the thread-local buffer, reset it, and return it for direct writing.
     * The caller uses the SerializeBuffer API to build the NBT stream.
     */
    public static SerializeBuffer acquire() {
        SerializeBuffer buf = BUFFERS.get();
        buf.reset();
        return buf;
    }

    /**
     * Record metrics after a serialization completes.
     */
    public static void recordCompletion(int bytesWritten) {
        totalSerializations.incrementAndGet();
        totalBytesWritten.addAndGet(bytesWritten);
    }

    // ═══════════════════════════════════════════
    //  Metrics
    // ═══════════════════════════════════════════

    public static long totalSerializations() { return totalSerializations.get(); }
    public static long totalBytesWritten() { return totalBytesWritten.get(); }
}
