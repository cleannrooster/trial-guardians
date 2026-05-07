package com.cleannrooster.guardians;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.cleannrooster.guardians.registry.ModStructurePieceTypes;
import com.cleannrooster.guardians.registry.ModStructurePlacements;
import com.cleannrooster.guardians.registry.ModStructureProcessors;
import com.cleannrooster.guardians.registry.ModStructureTypes;

public class FourGuardians implements ModInitializer {
	public static final String MOD_ID = "four-guardians";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModStructurePieceTypes.register();
		ModStructureProcessors.register();
		ModStructurePlacements.register();
		ModStructureTypes.register();
		LOGGER.info("[FourGuardians] Jigsaw dungeon infrastructure registered.");
	}
}