package com.cleannrooster.guardians.registry;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.world.gen.chunk.placement.StructurePlacementType;

import com.cleannrooster.guardians.TrialGuardians;
import com.cleannrooster.guardians.worldgen.placement.ChimeraPlacement;
import com.cleannrooster.guardians.worldgen.placement.HydraPlacement;
import com.cleannrooster.guardians.worldgen.placement.MinotaurPlacement;
import com.cleannrooster.guardians.worldgen.placement.PhoenixPlacement;

/**
 * Registers all trial_guardians StructurePlacementTypes.
 *
 * See ModStructureProcessors for the static-init / class-loading pattern.
 *
 * VERIFY: Registries.STRUCTURE_PLACEMENT exists in net.minecraft.registry.Registries
 * for Yarn 1.21.1. If the constant name differs, check the decompiled Registries class.
 */
public final class ModStructurePlacements {

    public static final StructurePlacementType<HydraPlacement> HYDRA_PLACEMENT =
            Registry.register(
                    Registries.STRUCTURE_PLACEMENT,
                    Identifier.of(TrialGuardians.MOD_ID, "hydra_placement"),
                    () -> HydraPlacement.CODEC
            );

    public static final StructurePlacementType<PhoenixPlacement> PHOENIX_PLACEMENT =
            Registry.register(
                    Registries.STRUCTURE_PLACEMENT,
                    Identifier.of(TrialGuardians.MOD_ID, "phoenix_placement"),
                    () -> PhoenixPlacement.CODEC
            );

    public static final StructurePlacementType<MinotaurPlacement> MINOTAUR_PLACEMENT =
            Registry.register(
                    Registries.STRUCTURE_PLACEMENT,
                    Identifier.of(TrialGuardians.MOD_ID, "minotaur_placement"),
                    () -> MinotaurPlacement.CODEC
            );

    public static final StructurePlacementType<ChimeraPlacement> CHIMERA_PLACEMENT =
            Registry.register(
                    Registries.STRUCTURE_PLACEMENT,
                    Identifier.of(TrialGuardians.MOD_ID, "chimera_placement"),
                    () -> ChimeraPlacement.CODEC
            );

    /** Call from onInitialize() to trigger class loading and run the registrations above. */
    public static void register() {
        TrialGuardians.LOGGER.debug("[TrialGuardians] Structure placements registered.");
    }

    private ModStructurePlacements() {}
}
