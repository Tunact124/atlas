package com.atlas.mixin.generation;

import com.atlas.config.AtlasConfig;
import com.atlas.core.AtlasMod;
import com.atlas.generator.DensityFunctionCompiler;
import com.atlas.generator.IAtlasNoiseSampler;
import com.atlas.generator.VecDensityFunction;
import com.atlas.generator.VecNoiseRouter;
import com.atlas.generator.VectorizedCoordinates;
import jdk.incubator.vector.FloatVector;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

@Mixin(NoiseChunk.class)
public abstract class ChunkNoiseSamplerMixin implements DensityFunction.FunctionContext, IAtlasNoiseSampler {

    @Shadow @Final int cellCountXZ;
    @Shadow @Final int cellCountY;
    @Shadow @Final private int firstCellX;
    @Shadow @Final private int firstCellZ;
    @Shadow @Final int firstNoiseX;
    @Shadow @Final int firstNoiseZ;
    @Shadow @Final int cellWidth;
    @Shadow @Final int cellHeight;
    @Shadow int cellStartBlockY;

    @Shadow public abstract int blockX();
    @Shadow public abstract int blockY();
    @Shadow public abstract int blockZ();

    @Unique
    private VecNoiseRouter atlas_vecRouter;

    @Unique
    private DensityFunctionCompiler atlas_compiler;

    @Override
    public void atlas_setVecRouter(VecNoiseRouter router) {
        this.atlas_vecRouter = router;
    }

    @Override
    public Optional<VecNoiseRouter> atlas_getVecRouter() {
        return Optional.ofNullable(atlas_vecRouter);
    }

    @Inject(method = "fillAllDirectly", at = @At("HEAD"), cancellable = true)
    private void atlas_redirectDensityEvaluation(double[] values, DensityFunction function, CallbackInfo ci) {
        if (!AtlasConfig.isEnabled() || atlas_vecRouter == null) return;

        if (atlas_compiler == null) {
            atlas_compiler = new DensityFunctionCompiler(AtlasMod.getInstance().getNoiseCache());
        }

        VecDensityFunction vecFunc = atlas_compiler.compile(function);
        if (vecFunc.vectorizability() == VecDensityFunction.Vectorizability.SCALAR_ONLY) {
            return; 
        }

        int size = values.length;
        float[] xCoords = new float[size];
        float[] yCoords = new float[size];
        float[] zCoords = new float[size];

        int idx = 0;
        for (int x = 0; x <= cellCountXZ; ++x) {
            int bx = (firstCellX + x) * cellWidth;
            for (int z = 0; z <= cellCountXZ; ++z) {
                int bz = (firstCellZ + z) * cellWidth;
                for (int y = 0; y <= cellCountY; ++y) {
                    int by = cellStartBlockY + y * cellHeight;
                    xCoords[idx] = bx;
                    yCoords[idx] = by;
                    zCoords[idx] = bz;
                    idx++;
                }
            }
        }

        VectorizedCoordinates coords = new VectorizedCoordinates(xCoords, yCoords, zCoords);
        int speciesLen = FloatVector.SPECIES_PREFERRED.length();
        
        for (int i = 0; i < size; i += speciesLen) {
            int limit = Math.min(speciesLen, size - i);
            if (limit == speciesLen) {
                FloatVector res = vecFunc.evalVec(coords, i);
                for (int j = 0; j < speciesLen; j++) {
                    values[i + j] = res.lane(j);
                }
            } else {
                for (int j = 0; j < limit; j++) {
                    values[i + j] = vecFunc.evalScalar(xCoords[i + j], yCoords[i + j], zCoords[i + j]);
                }
            }
        }

        ci.cancel();
    }
}
