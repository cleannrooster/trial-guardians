package com.cleannrooster.guardians.worldgen.placement;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.chunk.placement.StructurePlacementCalculator;
import net.minecraft.world.gen.chunk.placement.StructurePlacementType;

import java.util.Optional;

import com.cleannrooster.guardians.registry.ModStructurePlacements;

/**
 * Placement logic for the Maze of the Minotaur dungeon.
 *
 * One candidate per 28×28 chunk cell (448×448 blocks).
 * Rarer than the Hydra (20-chunk grid) and Phoenix (24-chunk grid) —
 * the minotaur maze is the hardest dungeon to find.
 */
public class MinotaurPlacement extends DungeonPlacement {

    private static final int SPACING    = 28;
    private static final int SEPARATION = 8;

    public static final MapCodec<MinotaurPlacement> CODEC =
            DungeonPlacement.buildBaseCodec(MinotaurPlacement::new);

    public MinotaurPlacement(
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

        int spread     = SPACING - SEPARATION + 1;
        int candidateX = regionX * SPACING + random.nextInt(spread);
        int candidateZ = regionZ * SPACING + random.nextInt(spread);

        return chunkX == candidateX && chunkZ == candidateZ;
    }

    @Override
    public StructurePlacementType<?> getType() {
        return ModStructurePlacements.MINOTAUR_PLACEMENT;
    }
}
