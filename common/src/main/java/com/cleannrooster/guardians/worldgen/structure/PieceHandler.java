package com.cleannrooster.guardians.worldgen.structure;

import net.minecraft.structure.StructurePiece;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;

/**
 * Functional hook called once per structure piece inside DungeonStructure.postPlace().
 *
 * Use this to inject per-dungeon post-placement logic — spawner blocks, decoration,
 * entity spawning — without subclassing DungeonStructure for every variant.
 *
 * The clampingBox is the chunk-level write boundary for the current postPlace pass.
 * Writes outside clampingBox will be silently ignored by the world.
 */
@FunctionalInterface
public interface PieceHandler {
    void handlePiece(
            StructureWorldAccess world,
            StructurePiece piece,
            Random random,
            BlockBox clampingBox
    );
}
