package com.atlas.api;

public interface PalettedContainerAccessor {

    int getBitsPerEntry();

    int getPaletteSize();

    int getPaletteEntry(int index);

    int getSingleValueId();

    long[] getRawData();
}
