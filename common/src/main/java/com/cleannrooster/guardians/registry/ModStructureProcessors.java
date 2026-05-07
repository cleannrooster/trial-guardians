package com.cleannrooster.guardians.registry;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.structure.processor.StructureProcessorType;
import net.minecraft.util.Identifier;

import com.cleannrooster.guardians.TrialGuardians;
import com.cleannrooster.guardians.worldgen.processor.LavaPitProcessor;
import com.cleannrooster.guardians.worldgen.processor.VoidEdgeProcessor;
import com.cleannrooster.guardians.worldgen.processor.WaterPitProcessor;

/**
 * Registers all trial_guardians StructureProcessorTypes.
 *
 * Static field initialization performs the Registry.register calls.
 * Java defers static initialization until the class is first loaded,
 * so register() must be called from TrialGuardians.onInitialize() to
 * trigger class loading and execute the registrations.
 */
public final class ModStructureProcessors {

    public static final StructureProcessorType<WaterPitProcessor> WATER_PIT =
            Registry.register(
                    Registries.STRUCTURE_PROCESSOR,
                    Identifier.of(TrialGuardians.MOD_ID, "water_pit"),
                    () -> WaterPitProcessor.CODEC
            );

    public static final StructureProcessorType<LavaPitProcessor> LAVA_PIT =
            Registry.register(
                    Registries.STRUCTURE_PROCESSOR,
                    Identifier.of(TrialGuardians.MOD_ID, "lava_pit"),
                    () -> LavaPitProcessor.CODEC
            );

    public static final StructureProcessorType<VoidEdgeProcessor> VOID_EDGE =
            Registry.register(
                    Registries.STRUCTURE_PROCESSOR,
                    Identifier.of(TrialGuardians.MOD_ID, "void_edge"),
                    () -> VoidEdgeProcessor.CODEC
            );

    /** Call from onInitialize() to trigger class loading and run the registrations above. */
    public static void register() {
        TrialGuardians.LOGGER.debug("[TrialGuardians] Structure processors registered.");
    }

    private ModStructureProcessors() {}
}
