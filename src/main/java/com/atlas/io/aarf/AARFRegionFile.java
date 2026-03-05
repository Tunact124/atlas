package com.atlas.io.aarf;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;

/**
 * Handles mapping and reading/writing of AARF region files.
 * Uses Java 21 FFM API (MemorySegment) for direct, zero-copy buffer access.
 */
public final class AARFRegionFile implements AutoCloseable {

    private static final long MAGIC_NUMBER = 0x41544C4153415246L; // 'ATLASARF'
    private static final int FORMAT_VERSION = 1;
    
    // Header layout: Magic(8) + Version(4) + Flags(4) + 1024 * Entry(8+4+4+2)
    private static final long HEADER_OFFSET_MAGIC = 0L;
    private static final long HEADER_OFFSET_VERSION = 8L;
    private static final long HEADER_OFFSET_FLAGS = 12L;
    private static final long HEADER_TABLE_START = 16L;
    
    private static final int TOTAL_CHUNKS = 1024;
    private static final long ENTRY_SIZE_BYTES = 18L; 
    private static final long EXPECTED_HEADER_SIZE = HEADER_TABLE_START + (TOTAL_CHUNKS * ENTRY_SIZE_BYTES);

    private final FileChannel channel;
    private final Arena sharedArena;
    private final MemorySegment headerSegment;

    public AARFRegionFile(final Path path) throws IOException {
        Objects.requireNonNull(path, "AARF file path cannot be null");
        
        this.channel = FileChannel.open(path, 
                StandardOpenOption.READ, 
                StandardOpenOption.WRITE, 
                StandardOpenOption.CREATE);
        
        // The header table remains mapped for the lifetime of the RegionFile.
        this.sharedArena = Arena.ofShared();
        this.headerSegment = this.channel.map(FileChannel.MapMode.READ_WRITE, 0, EXPECTED_HEADER_SIZE, this.sharedArena);
        
        initializeOrVerifyHeader();
    }

    private void initializeOrVerifyHeader() {
        // We use UNALIGNED layouts because entries are packed 18 bytes wide.
        final long magic = this.headerSegment.get(ValueLayout.JAVA_LONG_UNALIGNED, HEADER_OFFSET_MAGIC);
        if (magic == 0L) { // Uninitialized file
            this.headerSegment.set(ValueLayout.JAVA_LONG_UNALIGNED, HEADER_OFFSET_MAGIC, MAGIC_NUMBER);
            this.headerSegment.set(ValueLayout.JAVA_INT_UNALIGNED, HEADER_OFFSET_VERSION, FORMAT_VERSION);
            this.headerSegment.set(ValueLayout.JAVA_INT_UNALIGNED, HEADER_OFFSET_FLAGS, 0);
        } else if (magic != MAGIC_NUMBER) {
            throw new IllegalStateException("Invalid AARF magic number. Expected " + MAGIC_NUMBER + " but got " + magic);
        } else {
            final int version = this.headerSegment.get(ValueLayout.JAVA_INT_UNALIGNED, HEADER_OFFSET_VERSION);
            if (version > FORMAT_VERSION) {
                throw new IllegalStateException("Unsupported AARF version. Max " + FORMAT_VERSION + ", got " + version);
            }
        }
    }

    /**
     * Maps a specific chunk's data on-demand within a strictly confined arena.
     */
    public MemorySegment readChunkSegment(final int chunkX, final int chunkZ, final Arena confinedArena) throws IOException {
        final int slot = (chunkX & 31) + ((chunkZ & 31) * 32);
        final long entryOffset = HEADER_TABLE_START + ((long) slot * ENTRY_SIZE_BYTES);
        
        final long dataOffset = this.headerSegment.get(ValueLayout.JAVA_LONG_UNALIGNED, entryOffset);
        if (dataOffset == 0L) {
            return MemorySegment.NULL;
        }
        
        final int compressedSize = this.headerSegment.get(ValueLayout.JAVA_INT_UNALIGNED, entryOffset + 8);
        if (compressedSize <= 0) {
            throw new IllegalStateException("Corrupt chunk entry: non-positive compressed size " + compressedSize);
        }

        return this.channel.map(FileChannel.MapMode.READ_ONLY, dataOffset, compressedSize, confinedArena);
    }

    @Override
    public void close() throws IOException {
        try {
            this.sharedArena.close();
        } finally {
            this.channel.close();
        }
    }
}
