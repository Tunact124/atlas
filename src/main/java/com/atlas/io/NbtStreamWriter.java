package com.atlas.io;

import com.atlas.api.BufferProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicReference;

public final class NbtStreamWriter {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/IO/NbtStream");

    private static final int INITIAL_BUFFER_SIZE = 16_384;

    private static final AtomicReference<BufferProvider> BUFFER_PROVIDER = new AtomicReference<>(BufferProvider.heap());

    private static final ThreadLocal<ByteArrayOutputStream> THREAD_BUFFER = ThreadLocal
            .withInitial(() -> new ByteArrayOutputStream(INITIAL_BUFFER_SIZE));

    private NbtStreamWriter() {
    }

    public static byte[] serialize(CompoundTag tag) throws IOException {
        ByteArrayOutputStream baos = THREAD_BUFFER.get();
        baos.reset();

        try (DataOutputStream dos = new DataOutputStream(baos)) {
            NbtIo.write(tag, dos);
        }

        return baos.toByteArray();
    }

    public static CompoundTag deserialize(byte[] data) throws IOException {
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data))) {
            return NbtIo.read(dis);
        }
    }

    public static void setBufferProvider(BufferProvider provider) {
        if (provider == null) {
            throw new IllegalArgumentException("BufferProvider must not be null");
        }
        BUFFER_PROVIDER.set(provider);
        LOGGER.info("Serialization buffer provider set: {}", provider.getClass().getSimpleName());
    }

    public static BufferProvider getBufferProvider() {
        return BUFFER_PROVIDER.get();
    }
}
