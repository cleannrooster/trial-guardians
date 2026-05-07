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
 * Replaces AIR blocks at or below yThreshold with LAVA.
 * Used in the Phoenix dungeon to fill the forge pit with flowing magma.
 */
public class LavaPitProcessor extends DungeonProcessor {

    public static final MapCodec<LavaPitProcessor> CODEC = RecordCodecBuilder.mapCodec(builder ->
            builder.group(
                    Codec.INT.fieldOf("y_threshold").forGetter(p -> p.yThreshold)
            ).apply(builder, LavaPitProcessor::new)
    );

    public LavaPitProcessor(int yThreshold) {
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
        if (currentInfo.pos().getY() <= yThreshold && currentInfo.state().isAir()) {
            return new StructureTemplate.StructureBlockInfo(
                    currentInfo.pos(),
                    Blocks.LAVA.getDefaultState(),
                    currentInfo.nbt()
            );
        }
        return currentInfo;
    }

    @Override
    public StructureProcessorType<?> getType() {
        return ModStructureProcessors.LAVA_PIT;
    }
}
