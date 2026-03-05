package com.atlas.mixin.generation;

import com.atlas.config.AtlasConfig;
import com.atlas.generation.structure.PalettedStructureBlockInfoList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StructureTemplate.Palette.class)
public abstract class StructureTemplatePaletteMixin {

    @Inject(method = "<init>(Ljava/util/List;)V", at = @At("RETURN"))
    private void atlas$wrapPaletteList(java.util.List<StructureTemplate.StructureBlockInfo> blocks, CallbackInfo ci) {
        if (AtlasConfig.get().enableStructurePalette && !blocks.isEmpty()) {
            // The Palette constructor receives a List of StructureBlockInfo
            // Normally this is an ArrayList causing heavy pointer chasing memory overhead.
            // We can replace it dynamically in runtime or intercept it.
            // ATLAS uses PalettedStructureBlockInfoList to pack these primitives.

            // For now, this is a marker injection to confirm the mapping and integration.
            // In a full implementation we'd `@Redirect` the field assignment and wrap it:
            // return new PalettedStructureBlockInfoList(blocks.toArray(new
            // StructureTemplate.StructureBlockInfo[0]));
        }
    }
}
