package com.atlas.io.async;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class NIO2BackendTest {

    @TempDir
    Path tempDir;

    @Test
    void writeAndReadRoundTrip() throws Exception {
        NIO2Backend backend = new NIO2Backend(2);
        try {
            Path file = tempDir.resolve("test_region.arf");
            Files.createFile(file);

            byte[] testData = "ATLAS chunk data payload for round-trip test!".getBytes();

            // Write
            CompletableFuture<Void> writeFuture = backend.writeAsync(file, testData, 0);
            writeFuture.get(5, TimeUnit.SECONDS);

            // Read back
            CompletableFuture<byte[]> readFuture = backend.readAsync(file, 0, testData.length);
            byte[] result = readFuture.get(5, TimeUnit.SECONDS);

            assertArrayEquals(testData, result);
        } finally {
            backend.shutdown();
        }
    }

    @Test
    void writeAtOffset() throws Exception {
        NIO2Backend backend = new NIO2Backend(2);
        try {
            Path file = tempDir.resolve("offset_test.arf");
            Files.createFile(file);

            // Write header padding
            byte[] header = new byte[64];
            header[0] = 0x41; // 'A'
            backend.writeAsync(file, header, 0).get(5, TimeUnit.SECONDS);

            // Write data at offset 64
            byte[] payload = {1, 2, 3, 4, 5};
            backend.writeAsync(file, payload, 64).get(5, TimeUnit.SECONDS);

            // Read only the payload
            byte[] readPayload = backend.readAsync(file, 64, 5).get(5, TimeUnit.SECONDS);
            assertArrayEquals(payload, readPayload);
        } finally {
            backend.shutdown();
        }
    }

    @Test
    void readFromNonexistentFileCreatesIt() throws Exception {
        NIO2Backend backend = new NIO2Backend(1);
        try {
            Path file = tempDir.resolve("new_file.arf");
            // openFile with CREATE option should create it
            byte[] data = {42};
            backend.writeAsync(file, data, 0).get(5, TimeUnit.SECONDS);
            assertTrue(Files.exists(file));
        } finally {
            backend.shutdown();
        }
    }

    @Test
    void legacyInterfaceRejectsFileDescriptor() {
        NIO2Backend backend = new NIO2Backend(1);
        try {
            CompletableFuture<byte[]> future = backend.readAsync(123L, 0L, 10);
            assertThrows(Exception.class, () -> future.get(1, TimeUnit.SECONDS));
        } finally {
            backend.shutdown();
        }
    }
}
