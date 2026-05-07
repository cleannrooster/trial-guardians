package com.cleannrooster.guardians;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.cleannrooster.guardians.registry.ModStructurePieceTypes;
import com.cleannrooster.guardians.registry.ModStructurePlacements;
import com.cleannrooster.guardians.registry.ModStructureProcessors;
import com.cleannrooster.guardians.registry.ModStructureTypes;

public class TrialGuardians {
	public static final String MOD_ID = "trial_guardians";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static void init() {
		ModStructurePieceTypes.register();
		ModStructureProcessors.register();
		ModStructurePlacements.register();
		ModStructureTypes.register();
		LOGGER.info("[TrialGuardians] Jigsaw dungeon infrastructure registered.");
	}
}
