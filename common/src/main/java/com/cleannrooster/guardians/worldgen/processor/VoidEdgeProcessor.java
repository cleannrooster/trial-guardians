package com.cleannrooster.guardians.worldgen.processor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Blocks;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.processor.StructureProcessorType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldView;

import com.cleannrooster.guardians.registry.ModStructureProcessors;

/**
 * Replaces ALL blocks at or below yThreshold with explicit AIR.
 * Used in the Minotaur and Chimera dungeons to carve the abyss edge.
 *
 * NOTE: This returns an explicit AIR state (not null). Returning null from process()
 * means "do not place this block" — it leaves whatever was already in the world.
 * Returning AIR guarantees that existing terrain blocks are overwritten, which is
 * necessary for carving the void pit reliably.
 */
public class VoidEdgeProcessor extends DungeonProcessor {

    public static final MapCodec<VoidEdgeProcessor> CODEC = RecordCodecBuilder.mapCodec(builder ->
            builder.group(
                    Codec.INT.fieldOf("y_threshold").forGetter(p -> p.yThreshold)
            ).apply(builder, VoidEdgeProcessor::new)
    );

    public VoidEdgeProcessor(int yThreshold) {
        super(yThreshold);
    }

    @Override
    public StructureTemplate.StructureBlockInfo process(
            WorldView world,
            BlockPos pos,
            BlockPos pivot,
            StructureTemplate.StructureBlockInfo originalInfo,
            StructureTemplate.StructureBlockInfo currentInfo,
            StructurePlacementData settings
    ) {
        if (currentInfo.pos().getY() <= yThreshold) {
            return new StructureTemplate.StructureBlockInfo(
                    currentInfo.pos(),
                    Blocks.AIR.getDefaultState(),
                    null
            );
        }
        return currentInfo;
    }

    @Override
    public StructureProcessorType<?> getType() {
        return ModStructureProcessors.VOID_EDGE;
    }
}
