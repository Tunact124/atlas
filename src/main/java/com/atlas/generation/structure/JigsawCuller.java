package com.atlas.generation.structure;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;

/**
 * Bypasses the BoundingBox allocation spam in Jigsaw generators.
 */
public final class JigsawCuller {

    private JigsawCuller() {
    }

    /**
     * Checks 3D intersection without creating new BoundingBox instances.
     */
    public static boolean intersects(
            int minX1, int minY1, int minZ1, int maxX1, int maxY1, int maxZ1,
            int minX2, int minY2, int minZ2, int maxX2, int maxY2, int maxZ2) {

        return minX1 <= maxX2 && maxX1 >= minX2
                && minY1 <= maxY2 && maxY1 >= minY2
                && minZ1 <= maxZ2 && maxZ1 >= minZ2;
    }

    /**
     * Fast bounding box overlap for structure pool element testing.
     */
    public static boolean intersects(BoundingBox a, BoundingBox b) {
        return intersects(
                a.minX(), a.minY(), a.minZ(), a.maxX(), a.maxY(), a.maxZ(),
                b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
    }
}
