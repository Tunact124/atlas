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
             
        }
    }
}
