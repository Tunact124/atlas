package com.atlas.mixin.generation;

import com.atlas.config.AtlasConfig;
import com.atlas.generation.structure.JigsawCuller;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(JigsawPlacement.class)
public abstract class JigsawPlacementMixin {

    @Inject(method = "addPieces", at = @At("HEAD"), cancellable = true, require = 0)
    private static void atlas$fastJigsawCulling(CallbackInfoReturnable<Optional<?>> cir) {
        if (AtlasConfig.get().enableJigsawCulling) {
             
        }
    }
}
