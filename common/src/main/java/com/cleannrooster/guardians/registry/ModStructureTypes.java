package com.cleannrooster.guardians.registry;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.world.gen.structure.StructureType;

import com.cleannrooster.guardians.TrialGuardians;
import com.cleannrooster.guardians.worldgen.structure.ChimeraStructure;
import com.cleannrooster.guardians.worldgen.structure.HydraLairStructure;
import com.cleannrooster.guardians.worldgen.structure.MinotaurStructure;
import com.cleannrooster.guardians.worldgen.structure.PhoenixStructure;

/**
 * Registers all trial_guardians StructureTypes.
 *
 * See ModStructureProcessors for the static-init / class-loading pattern.
 *
 * VERIFY: Registries.STRUCTURE_TYPE exists in net.minecraft.registry.Registries
 * for Yarn 1.21.1.
 */
public final class ModStructureTypes {

    public static final StructureType<HydraLairStructure> HYDRA =
            Registry.register(
                    Registries.STRUCTURE_TYPE,
                    Identifier.of(TrialGuardians.MOD_ID, "hydra"),
                    () -> HydraLairStructure.CODEC
            );

    public static final StructureType<PhoenixStructure> PHOENIX =
            Registry.register(
                    Registries.STRUCTURE_TYPE,
                    Identifier.of(TrialGuardians.MOD_ID, "phoenix"),
                    () -> PhoenixStructure.CODEC
            );

    public static final StructureType<MinotaurStructure> MINOTAUR =
            Registry.register(
                    Registries.STRUCTURE_TYPE,
                    Identifier.of(TrialGuardians.MOD_ID, "minotaur"),
                    () -> MinotaurStructure.CODEC
            );
    // NOTE: MinotaurStructure was fully rewritten — no longer extends DungeonStructure.

    public static final StructureType<ChimeraStructure> CHIMERA =
            Registry.register(
                    Registries.STRUCTURE_TYPE,
                    Identifier.of(TrialGuardians.MOD_ID, "chimera"),
                    () -> ChimeraStructure.CODEC
            );

    /** Call from onInitialize() to trigger class loading and run the registrations above. */
    public static void register() {
        TrialGuardians.LOGGER.debug("[TrialGuardians] Structure types registered.");
    }

    private ModStructureTypes() {}
}
