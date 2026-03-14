package com.atlas.io.serial;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

public final class DirectChunkSerializer {

    private static final int INITIAL_CAPACITY = 1 << 18;  
    private static final int MAX_CAPACITY = 1 << 22;      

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

    public static final class SerializeBuffer {
        byte[] data;
        int position;

        SerializeBuffer(int capacity) {
            this.data = new byte[capacity];
        }

        public void reset() { position = 0; }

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

        public void writeString(String s) {
            int len = s.length();
             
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

        public void beginCompound(String name) {
            writeByte(TAG_COMPOUND);
            writeString(name);
        }

        public void beginRootCompound() {
            writeByte(TAG_COMPOUND);
            writeShort(0);  
        }

        public void endCompound() {
            writeByte(TAG_END);
        }

        public void writeNamedInt(String name, int value) {
            writeByte(TAG_INT);
            writeString(name);
            writeInt(value);
        }

        public void writeNamedByte(String name, int value) {
            writeByte(TAG_BYTE);
            writeString(name);
            writeByte(value);
        }

        public void writeNamedLong(String name, long value) {
            writeByte(TAG_LONG);
            writeString(name);
            writeLong(value);
        }

        public void writeNamedString(String name, String value) {
            writeByte(TAG_STRING);
            writeString(name);
            writeString(value);
        }

        public void beginList(String name, byte elementType, int length) {
            writeByte(TAG_LIST);
            writeString(name);
            writeByte(elementType);
            writeInt(length);
        }

        public void writeNamedLongArray(String name, long[] values) {
            writeByte(TAG_LONG_ARRAY);
            writeString(name);
            writeInt(values.length);
            ensureCapacity(values.length * 8);
            for (long v : values) {
                writeLong(v);
            }
        }

        public void writeNamedIntArray(String name, int[] values) {
            writeByte(TAG_INT_ARRAY);
            writeString(name);
            writeInt(values.length);
            ensureCapacity(values.length * 4);
            for (int v : values) {
                writeInt(v);
            }
        }

        public void writeNamedByteArray(String name, byte[] values) {
            writeByte(TAG_BYTE_ARRAY);
            writeString(name);
            writeInt(values.length);
            ensureCapacity(values.length);
            System.arraycopy(values, 0, data, position, values.length);
            position += values.length;
        }

        public void writePaletteSection(int bitsPerEntry, int[] paletteIds,
                                        long[] packedData, int singleValueId) {
            writeByte(bitsPerEntry);

            if (bitsPerEntry == 0) {
                writeVarInt(singleValueId);
                writeVarInt(0);  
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

        public byte[] toByteArray() {
            byte[] result = new byte[position];
            System.arraycopy(data, 0, result, 0, position);
            return result;
        }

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

    public static SerializeBuffer acquire() {
        SerializeBuffer buf = BUFFERS.get();
        buf.reset();
        return buf;
    }

    public static void recordCompletion(int bytesWritten) {
        totalSerializations.incrementAndGet();
        totalBytesWritten.addAndGet(bytesWritten);
    }

    public static long totalSerializations() { return totalSerializations.get(); }
    public static long totalBytesWritten() { return totalBytesWritten.get(); }
}
