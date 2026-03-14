package com.atlas.generation.structure;

import net.minecraft.world.phys.shapes.VoxelShape;        
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.core.Direction;
import it.unimi.dsi.fastutil.doubles.DoubleList;

/**
 * A wrapper or injected accelerator for VoxelShapes that caches common
 * structural queries
 * (e.g., boolean intersections during template placement).
 */
public abstract class TrojanVoxelShape extends VoxelShape {

    // Inherited from VoxelShape
    public TrojanVoxelShape(DiscreteVoxelShape shape) {
        super(shape);
    }

    private boolean isBoundsCached = false;
    private double cachedMinX, cachedMinY, cachedMinZ;
    private double cachedMaxX, cachedMaxY, cachedMaxZ;

    protected void cacheBounds() {
        if (!isBoundsCached) {
            this.cachedMinX = super.min(Direction.Axis.X);
            this.cachedMinY = super.min(Direction.Axis.Y);
            this.cachedMinZ = super.min(Direction.Axis.Z);
            this.cachedMaxX = super.max(Direction.Axis.X);
            this.cachedMaxY = super.max(Direction.Axis.Y);
            this.cachedMaxZ = super.max(Direction.Axis.Z);
            this.isBoundsCached = true;
        }
    }

    @Override
    public double min(Direction.Axis axis) {
        cacheBounds();
        return switch (axis) {
            case X -> cachedMinX;
            case Y -> cachedMinY;
            case Z -> cachedMinZ;
        };
    }

    @Override
    public double max(Direction.Axis axis) {
        cacheBounds();
        return switch (axis) {
            case X -> cachedMaxX;
            case Y -> cachedMaxY;
            case Z -> cachedMaxZ;
        };
    }
}
