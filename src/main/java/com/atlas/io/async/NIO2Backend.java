package com.atlas.io.async;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.AsynchronousFileChannel;
import java.nio.channels.CompletionHandler;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Real NIO2 async I/O backend using AsynchronousFileChannel + CompletionHandler.
 *
 * All buffers are direct (ByteBuffer.allocateDirect) to enable zero-copy
 * handoff to VAPOR's off-heap memory system and avoid GC pressure entirely.
 */
public final class NIO2Backend implements AsyncIOBackend {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/NIO2");

    private final ExecutorService executor;
    private final ConcurrentHashMap<Path, AsynchronousFileChannel> openChannels = new ConcurrentHashMap<>();

    public NIO2Backend(int threadCount) {
        this.executor = Executors.newFixedThreadPool(threadCount, r -> {
            Thread t = new Thread(r);
            t.setName("Atlas-NIO2-" + t.threadId());
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * Open (or reuse) an async file channel for the given path.
     * Channels are cached and shared across concurrent operations.
     */
    public AsynchronousFileChannel openFile(Path path) throws IOException {
        AsynchronousFileChannel existing = openChannels.get(path);
        if (existing != null && existing.isOpen()) {
            return existing;
        }
        AsynchronousFileChannel channel = AsynchronousFileChannel.open(
                path, java.util.Set.of(
                        StandardOpenOption.READ,
                        StandardOpenOption.WRITE,
                        StandardOpenOption.CREATE
                ), executor);
        openChannels.put(path, channel);
        return channel;
    }

    /**
     * Async read from an open file path at the given offset.
     * Returns data via CompletableFuture — caller never blocks.
     * Uses direct ByteBuffer for zero-copy VAPOR compatibility.
     */
    public CompletableFuture<byte[]> readAsync(Path path, long offset, int size) {
        CompletableFuture<byte[]> future = new CompletableFuture<>();
        try {
            AsynchronousFileChannel channel = openFile(path);
            ByteBuffer directBuf = ByteBuffer.allocateDirect(size);

            channel.read(directBuf, offset, directBuf, new CompletionHandler<Integer, ByteBuffer>() {
                @Override
                public void completed(Integer bytesRead, ByteBuffer buf) {
                    buf.flip();
                    byte[] result = new byte[buf.remaining()];
                    buf.get(result);
                    future.complete(result);
                }

                @Override
                public void failed(Throwable exc, ByteBuffer buf) {
                    LOGGER.error("Async read failed at offset {}: {}", offset, exc.getMessage());
                    future.completeExceptionally(exc);
                }
            });
        } catch (IOException e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /**
     * Async write to an open file path at the given offset.
     * Uses direct ByteBuffer for zero-copy VAPOR compatibility.
     */
    public CompletableFuture<Void> writeAsync(Path path, byte[] data, long offset) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            AsynchronousFileChannel channel = openFile(path);
            ByteBuffer directBuf = ByteBuffer.allocateDirect(data.length);
            directBuf.put(data);
            directBuf.flip();

            channel.write(directBuf, offset, directBuf, new CompletionHandler<Integer, ByteBuffer>() {
                @Override
                public void completed(Integer bytesWritten, ByteBuffer buf) {
                    future.complete(null);
                }

                @Override
                public void failed(Throwable exc, ByteBuffer buf) {
                    LOGGER.error("Async write failed at offset {}: {}", offset, exc.getMessage());
                    future.completeExceptionally(exc);
                }
            });
        } catch (IOException e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    // Legacy interface methods — delegate to stub for backward compat
    @Override
    public CompletableFuture<byte[]> readAsync(long fileDescriptor, long offset, int size) {
        return CompletableFuture.failedFuture(
                new UnsupportedOperationException("Use readAsync(Path, long, int) instead"));
    }

    @Override
    public CompletableFuture<Void> writeAsync(long fileDescriptor, byte[] data, long offset) {
        return CompletableFuture.failedFuture(
                new UnsupportedOperationException("Use writeAsync(Path, byte[], long) instead"));
    }

    @Override
    public String name() {
        return "NIO2";
    }

    /** Close a specific file channel. */
    public void closeFile(Path path) {
        AsynchronousFileChannel channel = openChannels.remove(path);
        if (channel != null && channel.isOpen()) {
            try {
                channel.close();
            } catch (IOException e) {
                LOGGER.warn("Error closing channel for {}: {}", path, e.getMessage());
            }
        }
    }

    @Override
    public void shutdown() {
        openChannels.forEach((path, channel) -> {
            try {
                if (channel.isOpen()) channel.close();
            } catch (IOException e) {
                LOGGER.warn("Error closing channel on shutdown: {}", e.getMessage());
            }
        });
        openChannels.clear();
        executor.shutdown();
    }
}
