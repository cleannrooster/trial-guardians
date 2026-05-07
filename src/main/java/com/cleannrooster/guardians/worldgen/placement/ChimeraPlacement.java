package com.cleannrooster.guardians.worldgen.placement;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.gen.chunk.placement.StructurePlacement;
import net.minecraft.world.gen.chunk.placement.StructurePlacementCalculator;
import net.minecraft.world.gen.chunk.placement.StructurePlacementType;

import java.util.Optional;

import com.cleannrooster.guardians.registry.ModStructurePlacements;

/**
 * Placement logic for the Chimera dungeon (trench-pit arena).
 * TODO: Replace the isStartChunk stub with real rarity / biome-distance checks.
 * TODO: Rename the overridden method to match the Loom-decompiled Yarn abstract method name.
 */
public class ChimeraPlacement extends DungeonPlacement {

    public static final MapCodec<ChimeraPlacement> CODEC = DungeonPlacement.buildBaseCodec(ChimeraPlacement::new);
    @Override
    protected boolean isStartChunk(StructurePlacementCalculator calculator, int chunkX, int chunkZ) {
        return this.shouldGenerate(calculator, chunkX, chunkZ);
    }
    public ChimeraPlacement(
            Vec3i locateOffset,
            FrequencyReductionMethod frequencyReductionMethod,
            float frequency,
            int salt,
            Optional<ExclusionZone> exclusionZone
    ) {
        super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone);
    }

    // TODO: verify Yarn abstract method name against Loom sources.
    // @Override
    // protected boolean isStartChunk(ChunkGeneratorStructureAccessor accessor,
    //                                 Random random, ChunkPos pos) {
    //     return true;
    // }

    @Override
    public StructurePlacementType<?> getType() {
        return ModStructurePlacements.CHIMERA_PLACEMENT;
    }
}
