package com.atlas.io;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicLong;

public final class LazyNBTDeserializer {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/LazyNBT");

    private final AtomicLong eagerBytes = new AtomicLong(0);
    private final AtomicLong lazyBytes = new AtomicLong(0);
    private final AtomicLong savedBytes = new AtomicLong(0);

    public LazyChunkData wrap(byte[] rawData) {
        eagerBytes.addAndGet(16);  
        lazyBytes.addAndGet(rawData.length - 16);
        return new LazyChunkData(rawData);
    }

    public long eagerBytes() { return eagerBytes.get(); }
    public long lazyBytes() { return lazyBytes.get(); }
    public long savedBytes() { return savedBytes.get(); }

    public void recordSaved(long bytes) {
        savedBytes.addAndGet(bytes);
    }

    public static final class LazyChunkData {
        private final byte[] rawData;

        private final int dataVersion;
        private final int chunkStatus;

        private volatile byte[] blockData;
        private volatile byte[] entityData;
        private volatile byte[] tileEntityData;
        private volatile byte[] heightmapData;

        LazyChunkData(byte[] rawData) {
            this.rawData = rawData;

            if (rawData.length >= 8) {
                ByteBuffer header = ByteBuffer.wrap(rawData, 0, Math.min(16, rawData.length));
                this.dataVersion = header.getInt(0);
                this.chunkStatus = header.getInt(4);
            } else {
                this.dataVersion = 0;
                this.chunkStatus = 0;
            }
        }

        public int dataVersion() { return dataVersion; }
        public int chunkStatus() { return chunkStatus; }

        public byte[] rawData() { return rawData; }

        public boolean hasBlockData() { return blockData != null; }
        public boolean hasEntityData() { return entityData != null; }
        public boolean hasTileEntityData() { return tileEntityData != null; }

        public int rawSize() { return rawData.length; }
    }
}
