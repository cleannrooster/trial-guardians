package com.cleannrooster.guardians.worldgen.structure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.structure.StructureLiquidSettings;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.util.Identifier;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.heightprovider.HeightProvider;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;

import java.util.Optional;

import com.cleannrooster.guardians.registry.ModStructureTypes;

/**
 * Structure definition for the Chimera dungeon (trench-pit arena).
 * See HydraStructure for VERIFY notes on StructureLiquidSettings.
 */
public class ChimeraStructure extends DungeonStructure {

    private static final PieceHandler NO_OP = (world, piece, random, box) -> {};

    public static final MapCodec<ChimeraStructure> CODEC = RecordCodecBuilder.mapCodec(builder ->
            builder.group(
                    Structure.configCodecBuilder(builder),
                    Identifier.CODEC
                            .optionalFieldOf("start_pool")
                            .forGetter(s -> s.startPool),
                    Identifier.CODEC
                            .optionalFieldOf("start_jigsaw_name")
                            .forGetter(s -> s.startJigsawName),
                    Codec.intRange(0, 7)
                            .fieldOf("size")
                            .forGetter(s -> s.size),
                    HeightProvider.CODEC
                            .fieldOf("start_height")
                            .forGetter(s -> s.startHeight),
                    Codec.BOOL
                            .optionalFieldOf("use_expansion_hack", false)
                            .forGetter(s -> s.useExpansionHack),
                    Heightmap.Type.CODEC
                            .optionalFieldOf("project_start_to_heightmap")
                            .forGetter(s -> s.projectStartToHeightmap),
                    Codec.intRange(1, 128)
                            .fieldOf("max_distance_from_center")
                            .forGetter(s -> s.maxDistanceFromCenter),
                    StructureLiquidSettings.codec
                            .optionalFieldOf("liquid_settings", StructureLiquidSettings.APPLY_WATERLOGGING)
                            .forGetter(s -> s.liquidSettings)
            ).apply(builder, (Structure.Config config, Optional<Identifier> pool, Optional<Identifier> jigsawName, Integer size, HeightProvider height, Boolean expansion, Optional<Heightmap.Type> heightmap, Integer dist, StructureLiquidSettings liquids) ->
                    new ChimeraStructure(config, pool, jigsawName, size, height, expansion, heightmap, dist, liquids, NO_OP)
            )
    );

    public ChimeraStructure(
            Structure.Config config,
            Optional<Identifier> startPool,
            Optional<Identifier> startJigsawName,
            int size,
            HeightProvider startHeight,
            boolean useExpansionHack,
            Optional<Heightmap.Type> projectStartToHeightmap,
            int maxDistanceFromCenter,
            StructureLiquidSettings liquidSettings,
            PieceHandler pieceHandler
    ) {
        super(config, startPool, startJigsawName, size, startHeight,
                useExpansionHack, projectStartToHeightmap, maxDistanceFromCenter,
                liquidSettings, pieceHandler);
    }

    @Override
    public StructureType<?> getType() {
        return ModStructureTypes.CHIMERA;
    }
}
