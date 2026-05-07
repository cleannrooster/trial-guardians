package com.cleannrooster.guardians.worldgen.piece;

/**
 * Semantic role classification for Jigsaw template pieces in trial_guardians dungeons.
 * Register template ResourceLocations against these values via DungeonPieceRegistry
 * so PieceHandler implementations can branch on piece role during afterPlace.
 */
public enum DungeonPieceType {
    CORRIDOR("corridor"),
    ARENA("arena"),
    BRANCH("branch"),
    TRANSITION("transition"),
    END_CAP("end_cap");

    private final String id;

    DungeonPieceType(String id) {
        this.id = id;
    }

    /** Lowercase string key used in JSON / registry lookups. */
    public String getId() {
        return id;
    }
}
