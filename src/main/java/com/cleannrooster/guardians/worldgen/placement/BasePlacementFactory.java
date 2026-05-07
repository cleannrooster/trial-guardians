package com.cleannrooster.guardians.worldgen.placement;

import net.minecraft.util.math.Vec3i;
import net.minecraft.world.gen.chunk.placement.StructurePlacement;

import java.util.Optional;

/**
 * Five-argument factory used by DungeonPlacement.buildBaseCodec so each
 * concrete placement subclass can supply a constructor reference without
 * depending on a third-party Function5 type.
 */
@FunctionalInterface
public interface BasePlacementFactory<T extends DungeonPlacement> {
    T create(
            Vec3i locateOffset,
            StructurePlacement.FrequencyReductionMethod frequencyReductionMethod,
            float frequency,
            int salt,
            Optional<StructurePlacement.ExclusionZone> exclusionZone
    );
}
