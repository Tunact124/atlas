package com.atlas.mixin;

import com.atlas.api.PalettedContainerAccessor;
import com.atlas.config.AtlasConfig;
import net.minecraft.core.IdMap;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(PalettedContainer.class)
public abstract class PalettedContainerMixin<T> implements PalettedContainerAccessor {

    @Shadow @Final private IdMap<T> registry;

    @Shadow @Final private PalettedContainer.Strategy strategy;

    @Shadow public abstract PalettedContainerRO.PackedData<T> pack(IdMap<T> idMap, PalettedContainer.Strategy strategy);

    @Override
    public int getBitsPerEntry() {
        if (!AtlasConfig.get().directPaletteWrites) return 0;
        var data = this.pack(this.registry, this.strategy);
        int paletteSize = data.paletteEntries().size();
        if (paletteSize <= 1) return 0;
        return Math.max(1, (int) Math.ceil(Math.log(paletteSize) / Math.log(2.0)));
    }

    @Override
    public int getPaletteSize() {
        if (!AtlasConfig.get().directPaletteWrites) return 0;
        var data = this.pack(this.registry, this.strategy);
        return data.paletteEntries().size();
    }

    @Override
    public int getPaletteEntry(int index) {
        if (!AtlasConfig.get().directPaletteWrites) return 0;
        var data = this.pack(this.registry, this.strategy);
        return this.registry.getId(data.paletteEntries().get(index));
    }

    @Override
    public int getSingleValueId() {
        if (!AtlasConfig.get().directPaletteWrites) return 0;
        var data = this.pack(this.registry, this.strategy);
        if (data.paletteEntries().size() == 1) {
             return this.registry.getId(data.paletteEntries().get(0));
        }
        return -1;
    }

    @Override
    public long[] getRawData() {
        if (!AtlasConfig.get().directPaletteWrites) return new long[0];
        var data = this.pack(this.registry, this.strategy);
        return data.storage().orElse(java.util.stream.LongStream.empty()).toArray();
    }
}
