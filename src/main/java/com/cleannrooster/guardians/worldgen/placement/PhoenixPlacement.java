package com.cleannrooster.guardians.worldgen.placement;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.chunk.placement.StructurePlacementCalculator;
import net.minecraft.world.gen.chunk.placement.StructurePlacementType;

import java.util.Optional;

import com.cleannrooster.guardians.registry.ModStructurePlacements;

/**
 * Placement logic for the Phoenix Forge dungeon.
 *
 * One candidate per 24×24 chunk cell (384×384 blocks).  The structure_set JSON
 * applies an additional frequency gate on top of the spatial selection.
 *
 * Denser than the Hydra (20-chunk grid) to reflect the forge being a more
 * "findable" landmark — players are actively seeking the Phoenix boss.
 */
public class PhoenixPlacement extends DungeonPlacement {

    private static final int SPACING    = 24;
    private static final int SEPARATION = 7;

    public static final MapCodec<PhoenixPlacement> CODEC =
            DungeonPlacement.buildBaseCodec(PhoenixPlacement::new);

    public PhoenixPlacement(
            Vec3i locateOffset,
            FrequencyReductionMethod frequencyReductionMethod,
            float frequency,
            int salt,
            Optional<ExclusionZone> exclusionZone
    ) {
        super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone);
    }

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
        return ModStructurePlacements.PHOENIX_PLACEMENT;
    }
}
