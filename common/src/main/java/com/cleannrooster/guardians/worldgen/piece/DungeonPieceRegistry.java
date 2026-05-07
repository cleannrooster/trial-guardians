package com.cleannrooster.guardians.worldgen.piece;

import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Mod-internal lookup table mapping Jigsaw template Identifiers to DungeonPieceType.
 *
 * This is NOT a Minecraft registry. Populate it at mod init time — before worldgen
 * runs — so PieceHandler callbacks can use getType() to branch on piece role.
 *
 * Thread safety: registration is single-threaded at mod init; reads happen during
 * worldgen on server threads. No synchronization is needed as long as all register()
 * calls complete before any worldgen occurs.
 *
 * Usage:
 *   // At mod init:
 *   DungeonPieceRegistry.register(
 *       Identifier.of("trial_guardians", "hydra/corridor_01"),
 *       DungeonPieceType.CORRIDOR
 *   );
 *
 *   // In PieceHandler:
 *   DungeonPieceType role = DungeonPieceRegistry.getType(templateId)
 *       .orElse(DungeonPieceType.CORRIDOR);
 */
public final class DungeonPieceRegistry {

    private static final Map<Identifier, DungeonPieceType> REGISTRY = new HashMap<>();

    private DungeonPieceRegistry() {}

    /** Associates a template Identifier with a DungeonPieceType. */
    public static void register(Identifier id, DungeonPieceType type) {
        REGISTRY.put(id, type);
    }

    /**
     * Returns the DungeonPieceType for the given Identifier, or Optional.empty()
     * if the template has not been registered.
     */
    public static Optional<DungeonPieceType> getType(Identifier id) {
        return Optional.ofNullable(REGISTRY.get(id));
    }

    /** Returns true if the given Identifier has been registered. */
    public static boolean isRegistered(Identifier id) {
        return REGISTRY.containsKey(id);
    }
}
