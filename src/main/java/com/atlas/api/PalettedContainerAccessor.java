package com.atlas.api;

/**
 * Accessor for vanilla PalettedContainer internal data.
 * Used by DirectChunkSerializer and PackedChunk to bypass object inflation
 * and write packed chunk data directly.
 *
 * Implemented by PalettedContainerMixin.
 */
public interface PalettedContainerAccessor {

    int getBitsPerEntry();

    int getPaletteSize();

    int getPaletteEntry(int index);

    int getSingleValueId();

    long[] getRawData();
}
