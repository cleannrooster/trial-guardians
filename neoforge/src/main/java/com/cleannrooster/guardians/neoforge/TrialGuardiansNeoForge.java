package com.cleannrooster.guardians.neoforge;

import com.cleannrooster.guardians.TrialGuardians;
import com.cleannrooster.guardians.registry.ModStructurePieceTypes;
import com.cleannrooster.guardians.registry.ModStructurePlacements;
import com.cleannrooster.guardians.registry.ModStructureProcessors;
import com.cleannrooster.guardians.registry.ModStructureTypes;
import net.minecraft.registry.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(TrialGuardians.MOD_ID)
public class TrialGuardiansNeoForge {

    public TrialGuardiansNeoForge(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, this::onRegister);
        TrialGuardians.LOGGER.info("[TrialGuardians] Initialized (NeoForge).");
    }

    private void onRegister(RegisterEvent event) {
        if (event.getRegistryKey().equals(Registries.STRUCTURE_PIECE.getKey())) {
            ModStructurePieceTypes.register();
        } else if (event.getRegistryKey().equals(Registries.STRUCTURE_PROCESSOR.getKey())) {
            ModStructureProcessors.register();
        } else if (event.getRegistryKey().equals(Registries.STRUCTURE_PLACEMENT.getKey())) {
            ModStructurePlacements.register();
        } else if (event.getRegistryKey().equals(Registries.STRUCTURE_TYPE.getKey())) {
            ModStructureTypes.register();
        }
    }
}
