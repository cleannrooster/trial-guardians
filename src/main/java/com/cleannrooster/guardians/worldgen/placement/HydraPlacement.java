package com.cleannrooster.guardians.worldgen.placement;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.chunk.placement.StructurePlacement;
import net.minecraft.world.gen.chunk.placement.StructurePlacementCalculator;
import net.minecraft.world.gen.chunk.placement.StructurePlacementType;

import java.util.Optional;

import com.cleannrooster.guardians.registry.ModStructurePlacements;

/**
 * Placement logic for the Hydra dungeon (water-pit sewer).
 *
 * The world is divided into SPACING×SPACING chunk regions.  Within each region
 * a single candidate chunk is chosen pseudorandomly, leaving at least SEPARATION
 * chunks of breathing room from the region edges so structures don't spawn right
 * on a boundary.  The structure_set JSON then applies an additional 35% frequency
 * gate and an 8-chunk exclusion zone on top of this selection.
 *
 * Effective density: one lair per ~20-chunk cell × 35% ≈ one dungeon per ~370 blocks
 * on average, which is appropriate for a "sewer network" that should be findable but
 * not trivially common.
 */
public class HydraPlacement extends DungeonPlacement {

    /** One candidate per 20×20 chunk cell (320×320 blocks). */
    private static final int SPACING = 20;

    /**
     * Candidate is restricted to the inner (SPACING − SEPARATION) × … zone of
     * each cell, keeping structures away from cell edges.
     */
    private static final int SEPARATION = 6;

    public static final MapCodec<HydraPlacement> CODEC =
            DungeonPlacement.buildBaseCodec(HydraPlacement::new);

    public HydraPlacement(
            Vec3i locateOffset,
            FrequencyReductionMethod frequencyReductionMethod,
            float frequency,
            int salt,
            Optional<ExclusionZone> exclusionZone
    ) {
        super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone);
    }

    /**
     * Returns true if (chunkX, chunkZ) is the single candidate chunk for its region.
     *
     * The random is seeded from the region coordinates and the placement salt so
     * the pattern is deterministic per structure type and unique across structure
     * types (each type has a distinct salt value in its structure_set JSON).
     * The magic multipliers are the same ones Minecraft uses in its own spread logic.
     */
    @Override
    protected boolean isStartChunk(StructurePlacementCalculator calculator,
                                   int chunkX, int chunkZ) {
        int regionX = Math.floorDiv(chunkX, SPACING);
        int regionZ = Math.floorDiv(chunkZ, SPACING);

        long seed = (long) regionX * 341873128712L
                  ^ (long) regionZ * 132897987541L
                  ^ (long) getSalt();
        Random random = Random.create(seed);

        int spread = SPACING - SEPARATION + 1;
        int candidateX = regionX * SPACING + random.nextInt(spread);
        int candidateZ = regionZ * SPACING + random.nextInt(spread);

        return chunkX == candidateX && chunkZ == candidateZ;
    }

    @Override
    public StructurePlacementType<?> getType() {
        return ModStructurePlacements.HYDRA_PLACEMENT;
    }
}
