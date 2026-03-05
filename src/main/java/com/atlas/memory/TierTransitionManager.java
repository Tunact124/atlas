package com.atlas.memory;

import com.atlas.core.IngeniumSafetySystem;
import com.atlas.memory.compression.ContentAdaptiveCompressor;
import com.atlas.memory.compression.ContentAdaptiveCompressor.CompressedSection;
import com.atlas.memory.compression.CompressionCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Manages tier transitions between Hot, Warm, and Cold storage.
 *
 * Hot  ↔ Warm: serialize/deserialize block data to/from off-heap SoA layout
 * Warm ↔ Cold: compress/decompress section data via ContentAdaptiveCompressor
 *
 * Uses ByteBuffer (stable Java 21 API) — no --enable-preview required.
 */
public final class TierTransitionManager {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/TierTransition");

    private final HOCSArenaManager arenaManager;

    public TierTransitionManager(HOCSArenaManager arenaManager) {
        this.arenaManager = arenaManager;
    }

    // ---- Hot → Warm ----

    /**
     * Serialize a heap LevelChunkSection into an off-heap SoA segment.
     * Returns null on allocation failure or internal error.
     */
    public TierBinding.Warm promoteHotToWarm(LevelChunkSection section, int sectionY) {
        try {
            Map<BlockState, Integer> palette = buildPalette(section);
            int paletteSize = palette.size();
            if (paletteSize == 0) paletteSize = 1;

            int segmentSize = SoASectionLayout.computeSegmentSize(paletteSize);
            ByteBuffer seg = arenaManager.allocateWarmSection(segmentSize);
            if (seg == null) {
                return null;
            }

            // Zero fill
            for (int i = 0; i < seg.capacity(); i++) {
                seg.put(i, (byte) 0);
            }
            SoASectionLayout.writeHeader(seg, (short) sectionY, (short) paletteSize);

            int idx = 0;
            for (Map.Entry<BlockState, Integer> entry : palette.entrySet()) {
                int stateId = Block.getId(entry.getKey());
                SoASectionLayout.writePaletteEntry(seg, idx, stateId);
                entry.setValue(idx);
                idx++;
            }

            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        Integer paletteId = palette.get(state);
                        if (paletteId == null) paletteId = 0;
                        int blockIndex = SoASectionLayout.blockIndex(x, y, z);
                        SoASectionLayout.writePackedIndex(seg, paletteSize, blockIndex, paletteId);
                    }
                }
            }

            return new TierBinding.Warm(seg, paletteSize);
        } catch (Throwable t) {
            IngeniumSafetySystem.reportFailure("TierTransition:hotToWarm", t);
            return null;
        }
    }

    // ---- Warm → Hot ----

    /**
     * Deserialize an off-heap SoA segment back into a heap LevelChunkSection.
     */
    public TierBinding.Hot promoteWarmToHot(TierBinding.Warm warm) {
        try {
            ByteBuffer seg = warm.segment();
            int paletteSize = warm.paletteSize();

            BlockState[] palette = new BlockState[paletteSize];
            for (int i = 0; i < paletteSize; i++) {
                int stateId = SoASectionLayout.readPaletteEntry(seg, i);
                palette[i] = Block.stateById(stateId);
            }

            LevelChunkSection section = new LevelChunkSection(null);

            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int blockIndex = SoASectionLayout.blockIndex(x, y, z);
                        int paletteId = SoASectionLayout.readPackedIndex(seg, paletteSize, blockIndex);
                        BlockState state = palette[Math.min(paletteId, paletteSize - 1)];
                        section.setBlockState(x, y, z, state, false);
                    }
                }
            }

            return new TierBinding.Hot(section);
        } catch (Throwable t) {
            IngeniumSafetySystem.reportFailure("TierTransition:warmToHot", t);
            return null;
        }
    }

    // ---- Warm → Cold ----

    /**
     * Compress warm section data for cold storage.
     * Reads the raw bytes from the off-heap buffer and compresses via CAC.
     */
    public TierBinding.Cold demoteWarmToCold(TierBinding.Warm warm) {
        try {
            ByteBuffer seg = warm.segment();
            int rawSize = seg.capacity();
            byte[] rawBytes = new byte[rawSize];
            for (int i = 0; i < rawSize; i++) {
                rawBytes[i] = seg.get(i);
            }

            CompressedSection compressed = ContentAdaptiveCompressor.compress(rawBytes);
            LOGGER.debug("Warm→Cold compression: {} → {} bytes ({})",
                    rawSize, compressed.data().length, compressed.codec().name());

            return new TierBinding.Cold(compressed.data(), rawSize, compressed.codec().tag());
        } catch (Throwable t) {
            IngeniumSafetySystem.reportFailure("TierTransition:warmToCold", t);
            return null;
        }
    }

    // ---- Cold → Warm ----

    /**
     * Decompress cold section data back to a warm off-heap buffer.
     */
    public TierBinding.Warm promoteColdToWarm(TierBinding.Cold cold) {
        try {
            CompressionCodec codec = ContentAdaptiveCompressor.codecForTag(cold.compressionTag());
            byte[] decompressed = codec.decompress(cold.compressedData(), cold.originalSize());

            ByteBuffer seg = arenaManager.allocateWarmSection(decompressed.length);
            if (seg == null) {
                return null;
            }

            for (int i = 0; i < decompressed.length; i++) {
                seg.put(i, decompressed[i]);
            }

            int paletteSize = SoASectionLayout.readPaletteSize(seg);
            LOGGER.debug("Cold→Warm decompression: {} → {} bytes",
                    cold.compressedData().length, decompressed.length);

            return new TierBinding.Warm(seg, paletteSize);
        } catch (Throwable t) {
            IngeniumSafetySystem.reportFailure("TierTransition:coldToWarm", t);
            return null;
        }
    }

    // ---- Internals ----

    private static Map<BlockState, Integer> buildPalette(LevelChunkSection section) {
        Map<BlockState, Integer> palette = new LinkedHashMap<>();
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState state = section.getBlockState(x, y, z);
                    palette.putIfAbsent(state, palette.size());
                }
            }
        }
        return palette;
    }
}
