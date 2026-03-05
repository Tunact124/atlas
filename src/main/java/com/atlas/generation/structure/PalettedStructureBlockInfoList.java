package com.atlas.generation.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.AbstractList;

/**
 * A highly memory-efficient list that stores StructureBlockInfos as packed
 * primitive
 * arrays and palettes instead of allocating thousands of StructureBlockInfo
 * objects.
 */
public final class PalettedStructureBlockInfoList extends AbstractList<StructureTemplate.StructureBlockInfo> {

    // Parallel arrays
    private final long[] packedPositions; // BlockPos asLong()
    private final int[] statePaletteIds; // index into states array
    private final BlockState[] states; // unique block states
    private final CompoundTag[] nbts; // block entity NBTs, mostly null

    private final int size;

    public PalettedStructureBlockInfoList(StructureTemplate.StructureBlockInfo[] initial) {
        this.size = initial.length;
        this.packedPositions = new long[size];
        this.statePaletteIds = new int[size];
        this.nbts = new CompoundTag[size];

        // Simple palette building
        TrojanFastList<BlockState> stateList = new TrojanFastList<>(16);

        for (int i = 0; i < size; i++) {
            StructureTemplate.StructureBlockInfo info = initial[i];
            packedPositions[i] = info.pos().asLong();
            this.nbts[i] = info.nbt();

            BlockState state = info.state();
            int pId = -1;
            for (int p = 0; p < stateList.size; p++) {
                if (stateList.get(p) == state) { // identity check is fine for BlockStates
                    pId = p;
                    break;
                }
            }
            if (pId == -1) {
                pId = stateList.size;
                stateList.add(state);
            }
            statePaletteIds[i] = pId;
        }

        this.states = new BlockState[stateList.size];
        for (int p = 0; p < stateList.size; p++) {
            states[p] = stateList.get(p);
        }
    }

    @Override
    public StructureTemplate.StructureBlockInfo get(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException();
        }
        return new StructureTemplate.StructureBlockInfo(
                BlockPos.of(packedPositions[index]),
                states[statePaletteIds[index]],
                nbts[index]);
    }

    @Override
    public int size() {
        return size;
    }
}
