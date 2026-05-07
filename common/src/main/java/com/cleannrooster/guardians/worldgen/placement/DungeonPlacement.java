package com.cleannrooster.guardians.worldgen.placement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.chunk.placement.StructurePlacement;
import net.minecraft.world.gen.chunk.placement.StructurePlacementType;

import java.util.Optional;

/**
 * Abstract base for all trial_guardians dungeon structure placements.
 *
 * Subclasses must:
 *   - Declare a static MapCodec<T> CODEC = DungeonPlacement.buildBaseCodec(T::new)
 *   - Override isStartChunk(StructurePlacementCalculator, int, int) with the
 *     per-dungeon spatial selection logic (which chunk in a region is the candidate)
 *   - Override getType() returning their registered StructurePlacementType
 *
 * The frequency + exclusion_zone gates in the structure_set JSON are applied by
 * the engine after isStartChunk returns true, so isStartChunk only needs to handle
 * spatial distribution, not density.
 *
 * VERIFY: getter names in buildBaseCodec (getLocateOffset, getFrequencyReductionMethod,
 * getFrequency, getSalt, getExclusionZone) must match Loom-decompiled accessors.
 */
public abstract class DungeonPlacement extends StructurePlacement {

    protected DungeonPlacement(
            Vec3i locateOffset,
            FrequencyReductionMethod frequencyReductionMethod,
            float frequency,
            int salt,
            Optional<ExclusionZone> exclusionZone
    ) {
        super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone);
    }

    @Override
    public abstract StructurePlacementType<?> getType();

    /**
     * Builds a MapCodec<T> encoding the five StructurePlacement base fields.
     * Concrete placement subclasses call this as their CODEC definition:
     *
     *   public static final MapCodec<HydraPlacement> CODEC =
     *       DungeonPlacement.buildBaseCodec(HydraPlacement::new);
     *
     * VERIFY: getter method names match the Loom-decompiled StructurePlacement accessors.
     */
    public static <T extends DungeonPlacement> MapCodec<T> buildBaseCodec(
            BasePlacementFactory<T> factory
    ) {
        return RecordCodecBuilder.mapCodec(builder -> builder.group(
                Vec3i.CODEC
                        .optionalFieldOf("locate_offset", Vec3i.ZERO)
                        .forGetter(s -> s.getLocateOffset()),
                FrequencyReductionMethod.CODEC
                        .fieldOf("frequency_reduction_method")
                        .forGetter(s -> s.getFrequencyReductionMethod()),
                Codec.FLOAT
                        .optionalFieldOf("frequency", 1.0f)
                        .forGetter(s -> s.getFrequency()),
                Codec.INT
                        .fieldOf("salt")
                        .forGetter(s -> s.getSalt()),
                ExclusionZone.CODEC
                        .optionalFieldOf("exclusion_zone")
                        .forGetter(s -> s.getExclusionZone())
        ).apply(builder, (offset, method, freq, salt, zone) ->
                factory.create(offset, method, freq, salt, zone)));
    }
}
