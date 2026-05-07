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
 * Replaces AIR blocks at or below yThreshold with WATER.
 * Used in the Hydra dungeon to fill the pit beneath the elevated platforms.
 */
public class WaterPitProcessor extends DungeonProcessor {

    public static final MapCodec<WaterPitProcessor> CODEC = RecordCodecBuilder.mapCodec(builder ->
            builder.group(
                    Codec.INT.fieldOf("y_threshold").forGetter(p -> p.yThreshold)
            ).apply(builder, WaterPitProcessor::new)
    );

    public WaterPitProcessor(int yThreshold) {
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
                    Blocks.WATER.getDefaultState(),
                    currentInfo.nbt()
            );
        }
        return currentInfo;
    }

    @Override
    public StructureProcessorType<?> getType() {
        return ModStructureProcessors.WATER_PIT;
    }
}
