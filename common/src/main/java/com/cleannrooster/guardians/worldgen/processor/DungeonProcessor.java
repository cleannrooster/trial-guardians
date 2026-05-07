package com.cleannrooster.guardians.worldgen.processor;

import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.processor.StructureProcessor;
import net.minecraft.structure.processor.StructureProcessorType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldView;

/**
 * Abstract base for all trial_guardians dungeon block processors.
 *
 * Subclasses must:
 *   - Declare a static MapCodec<T> CODEC with a single "y_threshold" int field
 *   - Override process() with their block-replacement logic
 *   - Override getType() returning their registered StructureProcessorType
 */
public abstract class DungeonProcessor extends StructureProcessor {

    protected final int yThreshold;

    protected DungeonProcessor(int yThreshold) {
        this.yThreshold = yThreshold;
    }

    /**
     * Called per-block during structure placement.
     *
     * Return null          → drop the block (leaves existing world block, does NOT place air).
     * Return modified info → substitute a different block.
     * Return currentInfo   → keep the block unchanged.
     *
     * Use an explicit Blocks.AIR state when you need to guarantee overwriting terrain.
     */
    @Override
    public abstract StructureTemplate.StructureBlockInfo process(
            WorldView world,
            BlockPos pos,
            BlockPos pivot,
            StructureTemplate.StructureBlockInfo originalInfo,
            StructureTemplate.StructureBlockInfo currentInfo,
            StructurePlacementData settings
    );

    @Override
    public abstract StructureProcessorType<?> getType();
}
