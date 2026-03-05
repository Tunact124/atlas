package com.atlas.api.generator;

/**
 * Sealed hierarchy enforcing safe generator extensions.
 */
public sealed interface IAtlasGenerator permits 
    IAtlasGenerator.TerrainShaper, 
    IAtlasGenerator.SurfaceDecorator, 
    IAtlasGenerator.FeaturePlacer, 
    IAtlasGenerator.StructureLocator {
    
    String generatorId();

    non-sealed interface TerrainShaper extends IAtlasGenerator {
        void shapeTerrain(long chunkPos, short[] heightmap, byte[] densityVolume);
    }

    non-sealed interface SurfaceDecorator extends IAtlasGenerator {
        void decorateSurface(long chunkPos);
    }
    
    non-sealed interface FeaturePlacer extends IAtlasGenerator {
        void placeFeatures(long chunkPos);
    }
    
    non-sealed interface StructureLocator extends IAtlasGenerator {
        void locateStructures(long chunkPos);
    }
}
