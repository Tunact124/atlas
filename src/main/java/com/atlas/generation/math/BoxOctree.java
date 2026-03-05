package com.atlas.generation.math;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

public final class BoxOctree {
    private static final int MAX_PIECES_PER_NODE = 8;

    private final BoundingBox bounds;
    private final List<BoundingBox> pieces;
    private BoxOctree[] children;

    public BoxOctree(BoundingBox bounds) {
        this.bounds = bounds;
        this.pieces = new ArrayList<>();
    }

    public void insert(BoundingBox piece) {
        if (!bounds.intersects(piece))
            return;

        if (children != null) {
            for (BoxOctree child : children) {
                child.insert(piece);
            }
            return;
        }

        pieces.add(piece);

        if (pieces.size() > MAX_PIECES_PER_NODE && canSubdivide()) {
            subdivide();
            for (BoundingBox p : pieces) {
                for (BoxOctree child : children) {
                    child.insert(p);
                }
            }
            pieces.clear();
        }
    }

    public boolean intersects(BoundingBox query) {
        if (!bounds.intersects(query))
            return false;

        if (children != null) {
            for (BoxOctree child : children) {
                if (child.intersects(query))
                    return true;
            }
            return false;
        }

        for (BoundingBox piece : pieces) {
            if (piece.intersects(query))
                return true;
        }

        return false;
    }

    private boolean canSubdivide() {
        return bounds.getXSpan() > 1 && bounds.getYSpan() > 1 && bounds.getZSpan() > 1;
    }

    private void subdivide() {
        int midX = bounds.minX() + bounds.getXSpan() / 2;
        int midY = bounds.minY() + bounds.getYSpan() / 2;
        int midZ = bounds.minZ() + bounds.getZSpan() / 2;

        children = new BoxOctree[] {
                new BoxOctree(new BoundingBox(bounds.minX(), bounds.minY(), bounds.minZ(), midX, midY, midZ)),
                new BoxOctree(new BoundingBox(midX, bounds.minY(), bounds.minZ(), bounds.maxX(), midY, midZ)),
                new BoxOctree(new BoundingBox(bounds.minX(), midY, bounds.minZ(), midX, bounds.maxY(), midZ)),
                new BoxOctree(new BoundingBox(midX, midY, bounds.minZ(), bounds.maxX(), bounds.maxY(), midZ)),
                new BoxOctree(new BoundingBox(bounds.minX(), bounds.minY(), midZ, midX, midY, bounds.maxZ())),
                new BoxOctree(new BoundingBox(midX, bounds.minY(), midZ, bounds.maxX(), midY, bounds.maxZ())),
                new BoxOctree(new BoundingBox(bounds.minX(), midY, midZ, midX, bounds.maxY(), bounds.maxZ())),
                new BoxOctree(new BoundingBox(midX, midY, midZ, bounds.maxX(), bounds.maxY(), bounds.maxZ()))
        };
    }
}
