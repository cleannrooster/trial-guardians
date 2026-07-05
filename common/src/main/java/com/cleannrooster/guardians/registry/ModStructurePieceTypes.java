package com.cleannrooster.guardians.registry;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.structure.StructurePieceType;
import net.minecraft.util.Identifier;

import com.cleannrooster.guardians.TrialGuardians;
import com.cleannrooster.guardians.worldgen.piece.EntranceShaftPiece;
import com.cleannrooster.guardians.worldgen.piece.HydraLairPiece;
import com.cleannrooster.guardians.worldgen.piece.MinotaurMazePiece;
import com.cleannrooster.guardians.worldgen.piece.PhoenixForgePiece;

public final class ModStructurePieceTypes {

    public static final StructurePieceType HYDRA_LAIR_PIECE =
            Registry.register(
                    Registries.STRUCTURE_PIECE,
                    Identifier.of(TrialGuardians.MOD_ID, "hydra_lair_piece"),
                    HydraLairPiece::fromNbt
            );

    public static final StructurePieceType PHOENIX_FORGE_PIECE =
            Registry.register(
                    Registries.STRUCTURE_PIECE,
                    Identifier.of(TrialGuardians.MOD_ID, "phoenix_forge_piece"),
                    PhoenixForgePiece::fromNbt
            );

    public static final StructurePieceType MINOTAUR_MAZE_PIECE =
            Registry.register(
                    Registries.STRUCTURE_PIECE,
                    Identifier.of(TrialGuardians.MOD_ID, "minotaur_maze_piece"),
                    MinotaurMazePiece::fromNbt
            );

    public static final StructurePieceType ENTRANCE_SHAFT_PIECE =
            Registry.register(
                    Registries.STRUCTURE_PIECE,
                    Identifier.of(TrialGuardians.MOD_ID, "entrance_shaft_piece"),
                    EntranceShaftPiece::fromNbt
            );

    /** Call from onInitialize() to trigger class loading and run the registrations above. */
    public static void register() {
        TrialGuardians.LOGGER.debug("[TrialGuardians] Structure piece types registered.");
    }

    private ModStructurePieceTypes() {}
}
