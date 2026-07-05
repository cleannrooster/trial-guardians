package com.cleannrooster.guardians.worldgen.piece;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.state.property.Properties;
import net.minecraft.structure.StructureContext;
import net.minecraft.structure.StructurePiece;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;

import com.cleannrooster.guardians.registry.ModStructurePieceTypes;


/**
 * A single room or corridor segment of the procedural Maze of the Minotaur dungeon.
 *
 * Layout model (top-down view of a BURROW, facing +Z):
 *   [WALL 3w] [PATH 4w] [ABYSS 4w]
 * The cavern wall is always on the −X side; the void abyss is always on the +X side.
 * Dead-end branches exit through the cavern wall (WEST opening) going in −X.
 * The TORUS boss ring is at the far end of the main spine.
 */
public class MinotaurMazePiece extends StructurePiece {

    public enum RoomKind {
        ENTRY, BURROW, DEAD_END, TORUS, EW_CONNECTOR
    }

    /** Per-dungeon-instance block palette. Chosen once in the structure generator and
     *  stored on every piece so the whole dungeon uses a consistent material theme. */
    public enum PaletteKind {
        STANDARD,  // stone / cobblestone / andesite / deepslate blobs
        FLOODED,   // mossy cobblestone / clay / dripstone — wet abandoned mine
        ANCIENT    // deepslate / tuff / deepslate bricks — very old workings
    }

    private static final RegistryKey<LootTable> LOOT_RARE = RegistryKey.of(
            RegistryKeys.LOOT_TABLE, Identifier.of("trial_guardians", "chests/minotaur_maze_rare"));
    private static final RegistryKey<LootTable> LOOT_COMMON = RegistryKey.of(
            RegistryKeys.LOOT_TABLE, Identifier.of("trial_guardians", "chests/minotaur_maze_common"));

    // Void drop depth below the burrow floor on the abyss side.
    public static final int ABYSS_DEPTH = 20;

    // Connection mask bit constants (same convention as Hydra).
    public static final int NORTH_BIT  = 1;
    public static final int SOUTH_BIT  = 2;
    public static final int EAST_BIT   = 4;
    public static final int WEST_BIT   = 8;   // opening at midZ of burrow
    public static final int WEST_2_BIT = 16;  // opening at z1 + len/4
    public static final int WEST_3_BIT = 32;  // opening at z2 - len/4

    // Burrow cross-section widths.
    public static final int WALL_W  = 3;   // cavern wall on −X
    public static final int PATH_W  = 4;   // walkway
    public static final int ABYSS_W = 4;   // open void on +X
    public static final int BURROW_W = WALL_W + PATH_W + ABYSS_W;  // 11
    public static final int BURROW_H = 8;

    // Entry room dimensions.
    private static final int ENTRY_W = 11, ENTRY_H = 7, ENTRY_D = 11;

    // Dead-end branch dimensions (bounding box going in −X).
    private static final int DEAD_END_H = 7, DEAD_END_W = 9;

    // Torus dimensions.
    public static final int TORUS_H  = 12;
    public static final int R_OUTER  = 16;
    public static final int R_INNER  = 7;
    public static final int TORUS_SIZE = 2 * (R_OUTER + 1) + 1;  // 35

    private final RoomKind kind;
    private final long decorSeed;
    private final int connectionMask;
    private final PaletteKind paletteKind;

    // ── Construction ──────────────────────────────────────────────────────────

    public MinotaurMazePiece(
            RoomKind kind,
            BlockBox boundingBox,
            Direction facing,
            long decorSeed,
            int connectionMask,
            PaletteKind paletteKind
    ) {
        super(ModStructurePieceTypes.MINOTAUR_MAZE_PIECE, 0, boundingBox);
        this.setOrientation(facing);
        this.kind           = kind;
        this.decorSeed      = decorSeed;
        this.connectionMask = connectionMask;
        this.paletteKind    = paletteKind;
    }

    private MinotaurMazePiece(NbtCompound nbt) {
        super(ModStructurePieceTypes.MINOTAUR_MAZE_PIECE, nbt);
        this.kind           = RoomKind.valueOf(nbt.getString("kind"));
        this.decorSeed      = nbt.getLong("decor_seed");
        this.connectionMask = nbt.getInt("connections");
        String ps           = nbt.getString("palette");
        this.paletteKind    = ps.isEmpty() ? PaletteKind.STANDARD : PaletteKind.valueOf(ps);
    }

    public static MinotaurMazePiece fromNbt(StructureContext ctx, NbtCompound nbt) {
        return new MinotaurMazePiece(nbt);
    }

    @Override
    protected void writeNbt(StructureContext ctx, NbtCompound nbt) {
        nbt.putString("kind", kind.name());
        nbt.putLong("decor_seed", decorSeed);
        nbt.putInt("connections", connectionMask);
        nbt.putString("palette", paletteKind.name());
    }

    // ── Generation entry point ────────────────────────────────────────────────

    @Override
    public void generate(
            StructureWorldAccess world,
            StructureAccessor structureAccessor,
            ChunkGenerator chunkGenerator,
            Random random,
            BlockBox chunkBox,
            ChunkPos chunkPos,
            BlockPos pivot
    ) {
        Random dr = Random.create(decorSeed);
        switch (kind) {
            case ENTRY        -> generateEntry(world, chunkBox, dr);
            case BURROW       -> generateBurrow(world, chunkBox, dr);
            case DEAD_END     -> generateDeadEnd(world, chunkBox, dr);
            case TORUS        -> generateTorus(world, chunkBox, dr);
            case EW_CONNECTOR -> generateEwConnector(world, chunkBox, dr);
        }
    }

    // ── Block helpers ─────────────────────────────────────────────────────────

    private void place(StructureWorldAccess world, BlockBox chunkBox,
                       int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        if (chunkBox.contains(pos))
            world.setBlockState(pos, state, Block.NOTIFY_LISTENERS);
    }

    private void fillRect(StructureWorldAccess world, BlockBox chunkBox,
                          int x1, int y1, int z1, int x2, int y2, int z2,
                          BlockState state) {
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++)
                    place(world, chunkBox, x, y, z, state);
    }

    // Position-based coherent zone (0–15) for material variety.
    private int posHash(int cx, int cy, int cz) {
        long h = decorSeed ^ ((long)cx * 1234567891L) ^ ((long)cy * 9876543217L) ^ ((long)cz * 4567891237L);
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        return (int)(h & 0xF);
    }

    /** Zone-blended cave block. Palette chosen per dungeon; ore veins are always enabled. */
    private BlockState caveBlock(int x, int y, int z) {
        // Ore vein: ~6% coverage in coherent 2-block blobs using a finer hash scale.
        if (posHash(x >> 1, y >> 1, z >> 1) == 15) {
            return oreVeinBlock(y, posHash(x, y, z) & 3);
        }
        // +2 offsets the grid so the room center falls at the center of a panel, not its edge.
        int cx = (boundingBox.getMinX() + boundingBox.getMaxX()) / 2;
        int cy = (boundingBox.getMinY() + boundingBox.getMaxY()) / 2;
        int cz = (boundingBox.getMinZ() + boundingBox.getMaxZ()) / 2;
        int px = Math.floorDiv(x - cx + 2, 5);
        int py = Math.floorDiv(y - cy + 2, 5);
        int pz = Math.floorDiv(z - cz + 2, 5);
        // Adjacent panels always shift group by 3 or 5 (mod 8); no material spans >2 groups,
        // so no orthogonal neighbor can share the same material.
        int group = Math.floorMod(px * 3 + py * 5 + pz * 3, 8);
        int zone  = group * 2 + (posHash(px, py, pz) & 1);
        int fine  = posHash(px ^ 7, py ^ 13, pz ^ 3) & 3;
        return switch (paletteKind) {
            case STANDARD -> standardCaveBlock(zone, fine);
            case FLOODED  -> floodedCaveBlock(zone, fine);
            case ANCIENT  -> ancientCaveBlock(zone, fine);
        };
    }

    private BlockState oreVeinBlock(int worldY, int hash) {
        return switch (hash) {
            case 0, 1 -> Blocks.IRON_ORE.getDefaultState();
            case 2    -> Blocks.COPPER_ORE.getDefaultState();
            default   -> worldY < -24 ? Blocks.GOLD_ORE.getDefaultState()
                                      : Blocks.IRON_ORE.getDefaultState();
        };
    }

    private BlockState standardCaveBlock(int zone, int fine) {
        return switch (zone) {
            case 0, 1, 2, 3, 4, 5 -> fine == 0 ? Blocks.CRACKED_STONE_BRICKS.getDefaultState()
                                                : Blocks.STONE_BRICKS.getDefaultState();
            case 6, 7              -> Blocks.TUFF_BRICKS.getDefaultState();
            case 8, 9              -> Blocks.POLISHED_BASALT.getDefaultState();
            case 10, 11            -> fine <= 1 ? Blocks.DEEPSLATE_BRICKS.getDefaultState()
                                                : Blocks.COBBLED_DEEPSLATE.getDefaultState();
            default                -> fine == 0 ? Blocks.CHISELED_STONE_BRICKS.getDefaultState()
                                                : Blocks.CRACKED_STONE_BRICKS.getDefaultState();
        };
    }

    /** Wet, abandoned mine: mossy stone bricks / clay / dripstone / cobbled deepslate. */
    private BlockState floodedCaveBlock(int zone, int fine) {
        return switch (zone) {
            case 0, 1, 2, 3, 4, 5 -> fine <= 1 ? Blocks.MOSSY_STONE_BRICKS.getDefaultState()
                                                : Blocks.STONE_BRICKS.getDefaultState();
            case 6, 7              -> fine == 0 ? Blocks.CLAY.getDefaultState()
                                                : Blocks.COBBLED_DEEPSLATE.getDefaultState();
            case 8, 9              -> Blocks.DRIPSTONE_BLOCK.getDefaultState();
            case 10, 11            -> fine <= 1 ? Blocks.MOSSY_STONE_BRICKS.getDefaultState()
                                                : Blocks.CRACKED_STONE_BRICKS.getDefaultState();
            default                -> fine == 0 ? Blocks.MOSSY_STONE_BRICKS.getDefaultState()
                                                : Blocks.COBBLED_DEEPSLATE.getDefaultState();
        };
    }

    /** Very old workings: deepslate / cobbled deepslate / deepslate bricks / tuff. */
    private BlockState ancientCaveBlock(int zone, int fine) {
        return switch (zone) {
            case 0, 1, 2, 3, 4, 5 -> fine <= 1 ? Blocks.DEEPSLATE.getDefaultState()
                                                : Blocks.COBBLED_DEEPSLATE.getDefaultState();
            case 6, 7              -> switch (fine) {
                case 0  -> Blocks.DEEPSLATE_BRICKS.getDefaultState();
                case 1  -> Blocks.CRACKED_DEEPSLATE_BRICKS.getDefaultState();
                default -> Blocks.COBBLED_DEEPSLATE.getDefaultState();
            };
            case 8, 9              -> Blocks.TUFF.getDefaultState();
            case 10, 11            -> fine <= 1 ? Blocks.DEEPSLATE_TILES.getDefaultState()
                                                : Blocks.CRACKED_DEEPSLATE_TILES.getDefaultState();
            default                -> fine == 0 ? Blocks.COBBLED_DEEPSLATE.getDefaultState()
                                                : Blocks.DEEPSLATE.getDefaultState();
        };
    }

    private BlockState floorBlock(int x, int z) {
        int cx = (boundingBox.getMinX() + boundingBox.getMaxX()) / 2;
        int cz = (boundingBox.getMinZ() + boundingBox.getMaxZ()) / 2;
        int px = Math.floorDiv(x - cx + 2, 5);
        int pz = Math.floorDiv(z - cz + 2, 5);
        int group = Math.floorMod(px * 3 + pz * 5, 8);
        int h = group * 2 + (posHash(px, 0, pz) & 1);
        if (h < 9)  return Blocks.STONE_BRICKS.getDefaultState();
        if (h < 12) return Blocks.CRACKED_STONE_BRICKS.getDefaultState();
        if (h < 14) return Blocks.TUFF_BRICKS.getDefaultState();
        return Blocks.COBBLED_DEEPSLATE.getDefaultState();
    }

    // ── Entry room ────────────────────────────────────────────────────────────

    private void generateEntry(StructureWorldAccess world, BlockBox chunkBox, Random r) {
        int x1 = boundingBox.getMinX(), x2 = boundingBox.getMaxX();
        int y1 = boundingBox.getMinY(), y2 = boundingBox.getMaxY();
        int z1 = boundingBox.getMinZ(), z2 = boundingBox.getMaxZ();

        // Shell: walls + ceiling; floor intentionally excluded (placed below).
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int y = y1; y <= y2; y++) {
                    boolean shell = x == x1 || x == x2 || z == z1 || z == z2 || y == y2;
                    place(world, chunkBox, x, y, z,
                          shell ? caveBlock(x, y, z) : Blocks.AIR.getDefaultState());
                }

        // Floor.
        for (int x = x1 + 1; x <= x2 - 1; x++)
            for (int z = z1 + 1; z <= z2 - 1; z++)
                place(world, chunkBox, x, y1, z, floorBlock(x, z));
        addFloorBorder(world, chunkBox, x1, y1, z1, x2, z2);

        int midX = (x1 + x2) / 2;
        // N/S doors align with the BURROW walkway centre, which sits PATH_W/2 east of the
        // room's geometric midX (the entry box is centred on baseX but the burrow walkway
        // centre is at baseX + PATH_W/2).
        int doorMidX = midX + PATH_W / 2;

        // North opening connects to north-arm BURROWs.
        if ((connectionMask & NORTH_BIT) != 0) {
            for (int x = doorMidX - 1; x <= doorMidX + 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z1, Blocks.AIR.getDefaultState());
        }

        // South opening connects to first south-arm BURROW.
        if ((connectionMask & SOUTH_BIT) != 0) {
            for (int x = doorMidX - 1; x <= doorMidX + 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z2, Blocks.AIR.getDefaultState());
        }

        addWallPilasters(world, chunkBox, x1, y1, z1, x2, y2, z2);
        addCeilingRibs(world, chunkBox, x1, y1, z1, x2, y2, z2);
        addMinotaurDecorations(world, chunkBox, r, x1, y1, z1, x2, y2, z2);
        addLanterns(world, chunkBox, x1, y1, z1, x2, y2, z2);
    }

    // ── Burrow (main corridor) ────────────────────────────────────────────────

    private void generateBurrow(StructureWorldAccess world, BlockBox chunkBox, Random r) {
        int x1 = boundingBox.getMinX(), x2 = boundingBox.getMaxX();
        int y1 = boundingBox.getMinY(), y2 = boundingBox.getMaxY();
        int z1 = boundingBox.getMinZ(), z2 = boundingBox.getMaxZ();

        // Abyss X range within the bounding box.
        int abyssStart = x1 + WALL_W + PATH_W;   // first abyss column
        int pathEnd    = abyssStart - 1;           // last walkway column

        // Clear the void below the abyss strip.
        fillRect(world, chunkBox,
                 abyssStart, y1 - ABYSS_DEPTH, z1,
                 x2,         y1 - 1,           z2,
                 Blocks.AIR.getDefaultState());

        // Enclose the abyss pit with solid walls and floor below so it isn't open to terrain.
        for (int y = y1 - ABYSS_DEPTH; y <= y1 - 1; y++) {
            for (int z = z1; z <= z2; z++)
                place(world, chunkBox, x2, y, z, caveBlock(x2, y, z));
            for (int x = abyssStart; x < x2; x++) {
                place(world, chunkBox, x, y, z1, caveBlock(x, y, z1));
                place(world, chunkBox, x, y, z2, caveBlock(x, y, z2));
            }
        }
        int abyssFloorY = y1 - ABYSS_DEPTH - 1;
        for (int x = abyssStart; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                place(world, chunkBox, x, abyssFloorY, z, caveBlock(x, abyssFloorY, z));

        BlockState air = Blocks.AIR.getDefaultState();

        // Build the room block-by-block.
        for (int x = x1; x <= x2; x++) {
            boolean inWall  = x < x1 + WALL_W;
            boolean inAbyss = x >= abyssStart;

            for (int z = z1; z <= z2; z++) {
                boolean endWall = z == z1 || z == z2;

                for (int y = y1; y <= y2; y++) {
                    BlockState bs;
                    if (inWall) {
                        // Solid cavern wall on −X side — always stone regardless of height.
                        bs = caveBlock(x, y, z);
                    } else if (inAbyss) {
                        // Abyss strip: only ceiling and end walls; interior is open void.
                        if (y == y2 || endWall) bs = caveBlock(x, y, z);
                        else                     bs = air;
                    } else {
                        // Walkway section.
                        boolean shell = endWall || y == y2;
                        bs = shell ? caveBlock(x, y, z) : air;
                    }
                    place(world, chunkBox, x, y, z, bs);
                }
            }
        }

        // Walkway floor.
        for (int x = x1 + WALL_W; x <= pathEnd; x++)
            for (int z = z1 + 1; z <= z2 - 1; z++)
                place(world, chunkBox, x, y1, z, floorBlock(x, z));

        // Iron bar railing at the void edge (pathEnd column, above floor level).
        // Connections are set explicitly: each bar connects N/S to its neighbors in the row.
        // Default state has all connections false; neighbor updates don't cross chunk borders.
        for (int z = z1 + 1; z <= z2 - 1; z++) {
            BlockState bar = Blocks.IRON_BARS.getDefaultState()
                    .with(Properties.NORTH, z > z1 + 1)
                    .with(Properties.SOUTH, z < z2 - 1);
            place(world, chunkBox, pathEnd, y1 + 1, z, bar);
            place(world, chunkBox, pathEnd, y1 + 2, z, bar);
        }

        // NORTH/SOUTH door openings (aligned to walkway centre).
        int pathMidX = x1 + WALL_W + PATH_W / 2;
        if ((connectionMask & NORTH_BIT) != 0) {
            for (int x = pathMidX - 1; x <= pathMidX + 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z1, air);
        }
        if ((connectionMask & SOUTH_BIT) != 0) {
            for (int x = pathMidX - 1; x <= pathMidX + 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z2, air);
        }

        // WEST openings: carve through the full cavern wall at up to 3 branch Z positions.
        carveWestOpening(world, chunkBox, x1, y1, (z1 + z2) / 2,         WEST_BIT);
        carveWestOpening(world, chunkBox, x1, y1, z1 + (z2 - z1) / 4,   WEST_2_BIT);
        carveWestOpening(world, chunkBox, x1, y1, z2 - (z2 - z1) / 4,   WEST_3_BIT);


        // Walkway edge trim: tuff brick columns at the path-boundary positions on end walls.
        BlockState edgeTrim = Blocks.TUFF_BRICKS.getDefaultState();
        for (int y = y1 + 1; y <= y2 - 1; y++) {
            place(world, chunkBox, x1 + WALL_W, y, z1, edgeTrim);
            place(world, chunkBox, x1 + WALL_W, y, z2, edgeTrim);
            place(world, chunkBox, pathEnd, y, z1, edgeTrim);
            place(world, chunkBox, pathEnd, y, z2, edgeTrim);
        }

        // Ceiling ribs across the full burrow width — low, oppressive coffered effect.
        addCeilingRibs(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Soul lanterns hanging from ceiling over the walkway.
        addLanterns(world, chunkBox, x1 + WALL_W, y1, z1, pathEnd, y2, z2);
    }

    /** Carve a 3-wide × 4-high opening through the cavern wall at the given Z, if the
     *  corresponding bit is set in connectionMask. */
    private void carveWestOpening(StructureWorldAccess world, BlockBox chunkBox,
                                   int x1, int y1, int midZ, int bit) {
        if ((connectionMask & bit) == 0) return;
        BlockState air = Blocks.AIR.getDefaultState();
        for (int x = x1; x < x1 + WALL_W; x++)
            for (int z = midZ - 1; z <= midZ + 1; z++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z, air);
    }

    // ── Mine support frames ────────────────────────────────────────────────────

    /**
     * Places timber support frames (two oak fence posts + a horizontal stripped-oak-log
     * beam) at regular intervals along the length of the room.
     *
     * The "length" axis is whichever of X or Z is longer; frames are spaced every 6
     * blocks along it.  The beam block is placed one below the ceiling.
     */
    private void addMineSupports(StructureWorldAccess world, BlockBox chunkBox,
                                 int x1, int y1, int z1, int x2, int y2, int z2) {
        BlockState post = Blocks.OAK_FENCE.getDefaultState();
        int beamY  = y2 - 1;   // one block below ceiling
        int postTop = beamY - 1;

        boolean longerInZ = (z2 - z1) >= (x2 - x1);
        if (longerInZ) {
            BlockState beam = Blocks.STRIPPED_OAK_LOG.getDefaultState()
                    .with(Properties.AXIS, Direction.Axis.X);
            for (int z = z1 + 4; z <= z2 - 2; z += 6) {
                for (int y = y1 + 1; y <= postTop; y++) {
                    place(world, chunkBox, x1 + 1, y, z, post);
                    place(world, chunkBox, x2 - 1, y, z, post);
                }
                for (int x = x1 + 1; x <= x2 - 1; x++)
                    place(world, chunkBox, x, beamY, z, beam);
            }
        } else {
            BlockState beam = Blocks.STRIPPED_OAK_LOG.getDefaultState()
                    .with(Properties.AXIS, Direction.Axis.Z);
            for (int x = x1 + 4; x <= x2 - 2; x += 6) {
                for (int y = y1 + 1; y <= postTop; y++) {
                    place(world, chunkBox, x, y, z1 + 1, post);
                    place(world, chunkBox, x, y, z2 - 1, post);
                }
                for (int z = z1 + 1; z <= z2 - 1; z++)
                    place(world, chunkBox, x, beamY, z, beam);
            }
        }
    }

    // ── Dead-end cavern branch ────────────────────────────────────────────────

    private void generateDeadEnd(StructureWorldAccess world, BlockBox chunkBox, Random r) {
        int x1 = boundingBox.getMinX(), x2 = boundingBox.getMaxX();
        int y1 = boundingBox.getMinY(), y2 = boundingBox.getMaxY();
        int z1 = boundingBox.getMinZ(), z2 = boundingBox.getMaxZ();
        int midX = (x1 + x2) / 2;
        int midZ = (z1 + z2) / 2;

        // Shell.
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int y = y1; y <= y2; y++) {
                    boolean shell = x == x1 || x == x2 || z == z1 || z == z2 || y == y2;
                    place(world, chunkBox, x, y, z,
                          shell ? caveBlock(x, y, z) : Blocks.AIR.getDefaultState());
                }

        // Floor.
        for (int x = x1 + 1; x <= x2 - 1; x++)
            for (int z = z1 + 1; z <= z2 - 1; z++)
                place(world, chunkBox, x, y1, z, floorBlock(x, z));
        addFloorBorder(world, chunkBox, x1, y1, z1, x2, z2);

        BlockState air = Blocks.AIR.getDefaultState();

        // Carve all openings indicated by the connection mask.
        if ((connectionMask & EAST_BIT) != 0)
            for (int z = midZ - 1; z <= midZ + 1; z++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x2, y, z, air);

        if ((connectionMask & WEST_BIT) != 0)
            for (int z = midZ - 1; z <= midZ + 1; z++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x1, y, z, air);

        if ((connectionMask & NORTH_BIT) != 0)
            for (int x = midX - 1; x <= midX + 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z1, air);

        if ((connectionMask & SOUTH_BIT) != 0)
            for (int x = midX - 1; x <= midX + 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z2, air);

        addWallPilasters(world, chunkBox, x1, y1, z1, x2, y2, z2);
        addCeilingRibs(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Mine support frames.
        addMineSupports(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Terminal rooms get a loot chest; junction rooms (outgoing branch) get barrels.
        boolean isTerminal = Integer.bitCount(connectionMask & 0xF) <= 1;
        if (isTerminal) {
            placeContainerWithLoot(world, chunkBox, x1 + 2, y1 + 1, midZ,
                    Blocks.CHEST.getDefaultState(), LOOT_RARE);
        } else {
            placeContainerWithLoot(world, chunkBox, x1 + 2, y1 + 1, midZ - 1,
                    Blocks.BARREL.getDefaultState(), LOOT_COMMON);
            placeContainerWithLoot(world, chunkBox, x1 + 2, y1 + 1, midZ + 1,
                    Blocks.BARREL.getDefaultState(), LOOT_COMMON);
        }

        // Trial spawner
        placeTrialSpawner(world, chunkBox, midX, y1 + 1, midZ,
                    "minecraft:zombie", "minecraft:skeleton");

        addMinotaurDecorations(world, chunkBox, r, x1, y1, z1, x2, y2, z2);

        addLanterns(world, chunkBox, x1, y1, z1, x2, y2, z2);
    }

    // ── Torus boss arena ──────────────────────────────────────────────────────
    //
    //  Top-down schematic (roughly):
    //     [solid fill]  ← between ring and square bounding box
    //     [outer ring wall]
    //     [ring walkway — floor + ceiling + thin inner/outer ring walls]
    //     [central void — open abyss dropping ABYSS_DEPTH below]
    //
    //  Lightning rod pylons at N / S / E / W midpoints of the ring.
    //  Single entry opening on the north side connecting to the main spine corridor.

    private void generateTorus(StructureWorldAccess world, BlockBox chunkBox, Random r) {
        int x1 = boundingBox.getMinX(), x2 = boundingBox.getMaxX();
        int y1 = boundingBox.getMinY(), y2 = boundingBox.getMaxY();
        int z1 = boundingBox.getMinZ(), z2 = boundingBox.getMaxZ();
        int cx = (x1 + x2) / 2;
        int cz = (z1 + z2) / 2;

        BlockState air = Blocks.AIR.getDefaultState();

        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                double dx   = x - cx, dz = z - cz;
                double dist = Math.sqrt(dx * dx + dz * dz);

                boolean outsideRing  = dist > R_OUTER;
                boolean inVoid       = dist < R_INNER;
                boolean outerWall    = dist > R_OUTER - 1.5 && dist <= R_OUTER;
                boolean innerWall    = dist >= R_INNER && dist < R_INNER + 1.5;

                for (int y = y1; y <= y2; y++) {
                    BlockState bs;
                    if (outsideRing) {
                        // Solid cavern fill outside the ring.
                        bs = caveBlock(x, y, z);
                    } else if (inVoid) {
                        // Central open void.
                        bs = air;
                    } else if (y == y1) {
                        // Ring floor.
                        bs = floorBlock(x, z);
                    } else if (y == y2) {
                        // Ring ceiling.
                        bs = caveBlock(x, y, z);
                    } else if (outerWall || innerWall) {
                        // Ring side walls.
                        bs = caveBlock(x, y, z);
                    } else {
                        // Open ring interior.
                        bs = air;
                    }
                    place(world, chunkBox, x, y, z, bs);
                }
            }
        }

        // Lightning rod pylons at N/S/E/W midpoints of the ring.
        int midR = (R_INNER + R_OUTER) / 2;
        placePylon(world, chunkBox, cx,        y1, cz - midR);   // North
        placePylon(world, chunkBox, cx,        y1, cz + midR);   // South
        placePylon(world, chunkBox, cx - midR, y1, cz);          // West
        placePylon(world, chunkBox, cx + midR, y1, cz);          // East

        // Boss trial spawner on the ring, south inner arc.
        placeBossTrialSpawner(world, chunkBox, cx, y1 + 1, cz + R_INNER + 2, "decilib:minotaur");

        // Entry tunnels: 3-wide × 5-high, carve through the outer ring wall on each set face.
        if ((connectionMask & NORTH_BIT) != 0)
            for (int ex = cx - 1; ex <= cx + 1; ex++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    for (int ez = z1; ez <= z1 + 3; ez++)
                        place(world, chunkBox, ex, y, ez, air);

        if ((connectionMask & SOUTH_BIT) != 0)
            for (int ex = cx - 1; ex <= cx + 1; ex++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    for (int ez = z2 - 3; ez <= z2; ez++)
                        place(world, chunkBox, ex, y, ez, air);

        if ((connectionMask & WEST_BIT) != 0)
            for (int ez = cz - 1; ez <= cz + 1; ez++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    for (int ex = x1; ex <= x1 + 3; ex++)
                        place(world, chunkBox, ex, y, ez, air);

        if ((connectionMask & EAST_BIT) != 0)
            for (int ez = cz - 1; ez <= cz + 1; ez++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    for (int ex = x2 - 3; ex <= x2; ex++)
                        place(world, chunkBox, ex, y, ez, air);

        // Hanging soul lanterns around the ring ceiling.
        BlockState chain      = Blocks.CHAIN.getDefaultState();
        BlockState soulLantern = Blocks.SOUL_LANTERN.getDefaultState()
                                        .with(LanternBlock.HANGING, true);
        for (int x = x1 + 2; x <= x2 - 2; x += 5) {
            for (int z = z1 + 2; z <= z2 - 2; z += 5) {
                double dx = x - cx, dz = z - cz;
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist >= R_INNER + 1.5 && dist <= R_OUTER - 1.5) {
                    place(world, chunkBox, x, y2 - 1, z, chain);
                    place(world, chunkBox, x, y2 - 2, z, soulLantern);
                }
            }
        }
    }

    /** Stone brick pillar (4 tall) topped with an upward-facing lightning rod. */
    private void placePylon(StructureWorldAccess world, BlockBox chunkBox,
                            int x, int y1, int z) {
        for (int i = 1; i <= 4; i++)
            place(world, chunkBox, x, y1 + i, z, Blocks.STONE_BRICKS.getDefaultState());
        place(world, chunkBox, x, y1 + 5, z,
              Blocks.LIGHTNING_ROD.getDefaultState().with(Properties.FACING, Direction.UP));
    }

    // ── E-W connector hall (bridges run-1 east to run-2) ─────────────────────

    /**
     * Wide rectangular hall that connects two parallel BURROW runs in the X direction.
     * NORTH_BIT carves a 3-wide opening on the z1 face at x1+1..x1+3 (run-1 side).
     * SOUTH_BIT carves a 3-wide opening on the z2 face at x2-3..x2-1 (run-2 side).
     * Both openings are sized/positioned to align with the respective run's path midX.
     */
    private void generateEwConnector(StructureWorldAccess world, BlockBox chunkBox, Random r) {
        int x1 = boundingBox.getMinX(), x2 = boundingBox.getMaxX();
        int y1 = boundingBox.getMinY(), y2 = boundingBox.getMaxY();
        int z1 = boundingBox.getMinZ(), z2 = boundingBox.getMaxZ();

        // Shell.
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int y = y1; y <= y2; y++) {
                    boolean shell = x == x1 || x == x2 || z == z1 || z == z2 || y == y2;
                    place(world, chunkBox, x, y, z,
                          shell ? caveBlock(x, y, z) : Blocks.AIR.getDefaultState());
                }

        // Floor.
        for (int x = x1 + 1; x <= x2 - 1; x++)
            for (int z = z1 + 1; z <= z2 - 1; z++)
                place(world, chunkBox, x, y1, z, floorBlock(x, z));
        addFloorBorder(world, chunkBox, x1, y1, z1, x2, z2);

        BlockState air = Blocks.AIR.getDefaultState();

        // North face opening (run-1 side): 3 wide centred at x1+2.
        if ((connectionMask & NORTH_BIT) != 0)
            for (int x = x1 + 1; x <= x1 + 3; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z1, air);

        // South face opening (run-2 side): 3 wide centred at x2-2.
        if ((connectionMask & SOUTH_BIT) != 0)
            for (int x = x2 - 3; x <= x2 - 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z2, air);

        addMineSupports(world, chunkBox, x1, y1, z1, x2, y2, z2);
        addCeilingRibs(world, chunkBox, x1, y1, z1, x2, y2, z2);
        addLanterns(world, chunkBox, x1, y1, z1, x2, y2, z2);
    }

    // ── Wall and ceiling modules ──────────────────────────────────────────────

    /** Tuff brick perimeter ring on the room floor — darkens the edge, separates wall from interior.
     *  Skips the 3-wide gap in front of each active doorway so no trim appears at the threshold. */
    private void addFloorBorder(StructureWorldAccess world, BlockBox chunkBox,
                                 int x1, int y1, int z1, int x2, int z2) {
        BlockState trim = Blocks.TUFF_BRICKS.getDefaultState();
        int midX = (x1 + x2) / 2, midZ = (z1 + z2) / 2;
        // Entry room's N/S doors are offset from the room centre to align with the BURROW walkway.
        int nsDoorMidX = (kind == RoomKind.ENTRY) ? midX + PATH_W / 2 : midX;
        boolean hasN = (connectionMask & NORTH_BIT) != 0;
        boolean hasS = (connectionMask & SOUTH_BIT) != 0;
        boolean hasE = (connectionMask & EAST_BIT)  != 0;
        boolean hasW = (connectionMask & WEST_BIT)  != 0;
        for (int x = x1 + 1; x <= x2 - 1; x++) {
            if (!hasN || Math.abs(x - nsDoorMidX) > 1) place(world, chunkBox, x, y1, z1 + 1, trim);
            if (!hasS || Math.abs(x - nsDoorMidX) > 1) place(world, chunkBox, x, y1, z2 - 1, trim);
        }
        for (int z = z1 + 2; z <= z2 - 2; z++) {
            if (!hasW || Math.abs(z - midZ) > 1) place(world, chunkBox, x1 + 1, y1, z, trim);
            if (!hasE || Math.abs(z - midZ) > 1) place(world, chunkBox, x2 - 1, y1, z, trim);
        }
    }

    /**
     * Wall pilasters: polished basalt corner columns + tuff brick intermediate columns
     * every 4 blocks along each wall face. Door openings are skipped via connectionMask.
     * Called after openings are carved so pilasters never re-fill a doorway.
     */
    private void addWallPilasters(StructureWorldAccess world, BlockBox chunkBox,
                                   int x1, int y1, int z1, int x2, int y2, int z2) {
        BlockState corner = Blocks.POLISHED_BASALT.getDefaultState();
        BlockState mid    = Blocks.TUFF_BRICKS.getDefaultState();
        int midX = (x1 + x2) / 2, midZ = (z1 + z2) / 2;
        int nsDoorMidX = (kind == RoomKind.ENTRY) ? midX + PATH_W / 2 : midX;
        boolean hasNorth = (connectionMask & NORTH_BIT) != 0;
        boolean hasSouth = (connectionMask & SOUTH_BIT) != 0;
        boolean hasEast  = (connectionMask & EAST_BIT)  != 0;
        boolean hasWest  = (connectionMask & WEST_BIT)  != 0;

        // Corner pilasters: polished basalt columns at the two inner edges of each wall corner.
        for (int y = y1 + 1; y <= y2 - 1; y++) {
            place(world, chunkBox, x1 + 1, y, z1, corner);
            place(world, chunkBox, x2 - 1, y, z1, corner);
            place(world, chunkBox, x1 + 1, y, z2, corner);
            place(world, chunkBox, x2 - 1, y, z2, corner);
            place(world, chunkBox, x1, y, z1 + 1, corner);
            place(world, chunkBox, x1, y, z2 - 1, corner);
            place(world, chunkBox, x2, y, z1 + 1, corner);
            place(world, chunkBox, x2, y, z2 - 1, corner);
        }
        // Intermediate pilasters every 4 blocks on N/S walls, skip door zone.
        for (int x = x1 + 3; x <= x2 - 3; x += 4) {
            boolean atDoor = Math.abs(x - nsDoorMidX) <= 1;
            for (int y = y1 + 1; y <= y2 - 1; y++) {
                if (!hasNorth || !atDoor) place(world, chunkBox, x, y, z1, mid);
                if (!hasSouth || !atDoor) place(world, chunkBox, x, y, z2, mid);
            }
        }
        // Intermediate pilasters every 4 blocks on E/W walls, skip door zone.
        for (int z = z1 + 3; z <= z2 - 3; z += 4) {
            boolean atDoor = Math.abs(z - midZ) <= 1;
            for (int y = y1 + 1; y <= y2 - 1; y++) {
                if (!hasEast  || !atDoor) place(world, chunkBox, x2, y, z, mid);
                if (!hasWest  || !atDoor) place(world, chunkBox, x1, y, z, mid);
            }
        }
    }

    /**
     * Ceiling ribs: deepslate brick strips at y2-1 across the room every 5 blocks
     * along the longer axis. Creates a coffered, oppressive overhead. Lanterns placed
     * afterward overwrite rib blocks at chain positions — correct architecturally.
     */
    private void addCeilingRibs(StructureWorldAccess world, BlockBox chunkBox,
                                 int x1, int y1, int z1, int x2, int y2, int z2) {
        if (y2 - y1 < 4) return;
        BlockState rib = Blocks.DEEPSLATE_BRICKS.getDefaultState();
        boolean longerZ = (z2 - z1) >= (x2 - x1);
        if (longerZ) {
            for (int z = z1 + 4; z <= z2 - 2; z += 5)
                for (int x = x1 + 1; x <= x2 - 1; x++)
                    place(world, chunkBox, x, y2 - 1, z, rib);
        } else {
            for (int x = x1 + 4; x <= x2 - 2; x += 5)
                for (int z = z1 + 1; z <= z2 - 1; z++)
                    place(world, chunkBox, x, y2 - 1, z, rib);
        }
    }

    // ── Lanterns ──────────────────────────────────────────────────────────────

    private void addLanterns(StructureWorldAccess world, BlockBox chunkBox,
                             int x1, int y1, int z1, int x2, int y2, int z2) {
        BlockState chain       = Blocks.CHAIN.getDefaultState();
        BlockState soulLantern = Blocks.SOUL_LANTERN.getDefaultState()
                                         .with(LanternBlock.HANGING, true);
        // Sparse grid — darkness preserved; soul lanterns give dim blue-green cast.
        for (int x = x1 + 4; x <= x2 - 2; x += 8)
            for (int z = z1 + 4; z <= z2 - 2; z += 8) {
                place(world, chunkBox, x, y2 - 1, z, chain);
                place(world, chunkBox, x, y2 - 2, z, soulLantern);
            }
    }

    // ── Decoration pool ───────────────────────────────────────────────────────

    private void addMinotaurDecorations(StructureWorldAccess world, BlockBox chunkBox, Random r,
                                        int x1, int y1, int z1, int x2, int y2, int z2) {
        // Corridors and arena handled by their own generators; skip them here.
        if (kind == RoomKind.BURROW || kind == RoomKind.TORUS || kind == RoomKind.EW_CONNECTOR)
            return;

        int pick = r.nextInt(3);
        switch (pick) {
            case 0 -> placeOfferingTable(world, chunkBox, r, x1, y1, z1, x2, y2, z2);
            case 1 -> placeBonePile(world, chunkBox, r, x1, y1, z1, x2, z2);
            case 2 -> placeFloorCrack(world, chunkBox, r, x1, y1, z1, x2, z2);
        }
        // Secondary lightweight decoration with 35% chance.
        if (r.nextFloat() < 0.35f) {
            placeCeilingTrophy(world, chunkBox, r, x1, y1, z1, x2, y2, z2);
        }
    }

    /** Chiseled stone bricks pedestal + bone block or potted dead bush at a wall corner. */
    private void placeOfferingTable(StructureWorldAccess world, BlockBox chunkBox, Random r,
                                    int x1, int y1, int z1, int x2, int y2, int z2) {
        int midX = (x1 + x2) / 2;
        int midZ = (z1 + z2) / 2;
        // Pick a corner far from the door (offset 2 inward from each wall, skip midX±1).
        int[] xs = {x1 + 2, x2 - 2};
        int[] zs = {z1 + 2, z2 - 2};
        for (int tx : xs) {
            for (int tz : zs) {
                // Avoid placing inside any door zone.
                if (Math.abs(tx - midX) <= 1 || Math.abs(tz - midZ) <= 1) continue;
                place(world, chunkBox, tx, y1 + 1, tz, Blocks.CHISELED_STONE_BRICKS.getDefaultState());
                BlockState top = r.nextBoolean()
                        ? Blocks.BONE_BLOCK.getDefaultState()
                        : Blocks.POTTED_DEAD_BUSH.getDefaultState();
                place(world, chunkBox, tx, y1 + 2, tz, top);
                return;
            }
        }
    }

    /** 2–4 bone blocks scattered on the interior floor. */
    private void placeBonePile(StructureWorldAccess world, BlockBox chunkBox, Random r,
                               int x1, int y1, int z1, int x2, int z2) {
        int count = 2 + r.nextInt(3);
        for (int i = 0; i < count; i++) {
            int bx = x1 + 2 + r.nextInt(Math.max(1, x2 - x1 - 3));
            int bz = z1 + 2 + r.nextInt(Math.max(1, z2 - z1 - 3));
            place(world, chunkBox, bx, y1 + 1, bz, Blocks.BONE_BLOCK.getDefaultState());
        }
    }

    /** 3–5 block line of cracked stone bricks / deepslate tiles replacing floor. */
    private void placeFloorCrack(StructureWorldAccess world, BlockBox chunkBox, Random r,
                                 int x1, int y1, int z1, int x2, int z2) {
        int len = 3 + r.nextInt(3);
        int midX = (x1 + x2) / 2;
        int midZ = (z1 + z2) / 2;
        boolean alongX = r.nextBoolean();
        for (int i = 0; i < len; i++) {
            int cx = alongX ? midX - len / 2 + i : midX;
            int cz = alongX ? midZ              : midZ - len / 2 + i;
            BlockState bs = (i % 2 == 0)
                    ? Blocks.CRACKED_STONE_BRICKS.getDefaultState()
                    : Blocks.DEEPSLATE_TILES.getDefaultState();
            place(world, chunkBox, cx, y1, cz, bs);
        }
    }

    /** Chain-chain-bone trophy hanging from the ceiling (only if room is tall enough). */
    private void placeCeilingTrophy(StructureWorldAccess world, BlockBox chunkBox, Random r,
                                    int x1, int y1, int z1, int x2, int y2, int z2) {
        if (y2 - y1 < 6) return;
        int tx = x1 + 2 + r.nextInt(Math.max(1, x2 - x1 - 3));
        int tz = z1 + 2 + r.nextInt(Math.max(1, z2 - z1 - 3));
        BlockState chain = Blocks.CHAIN.getDefaultState();
        place(world, chunkBox, tx, y2 - 1, tz, chain);
        place(world, chunkBox, tx, y2 - 2, tz, chain);
        place(world, chunkBox, tx, y2 - 3, tz, Blocks.BONE_BLOCK.getDefaultState());
    }

    // ── Containers ───────────────────────────────────────────────────────────

    private void placeContainerWithLoot(StructureWorldAccess world, BlockBox chunkBox,
                                        int x, int y, int z,
                                        BlockState containerState,
                                        RegistryKey<LootTable> lootTable) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!chunkBox.contains(pos)) return;
        world.setBlockState(pos, containerState, Block.NOTIFY_LISTENERS);
        if (world.getBlockEntity(pos) instanceof LootableContainerBlockEntity container) {
            container.setLootTable(lootTable, decorSeed);
        }
    }

    // ── Spawner helpers ───────────────────────────────────────────────────────

    private static final String LOOT_NORMAL  = "minecraft:chests/trial_chambers/reward";
    private static final String LOOT_OMINOUS = "minecraft:chests/trial_chambers/reward_ominous";

    private void placeTrialSpawner(StructureWorldAccess world, BlockBox chunkBox,
                                   int x, int y, int z, String... entityIds) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!chunkBox.contains(pos)) return;
        world.setBlockState(pos, Blocks.TRIAL_SPAWNER.getDefaultState(), Block.NOTIFY_LISTENERS);
        if (world.getBlockEntity(pos) instanceof BlockEntity tsBE) {
            NbtCompound nbt = new NbtCompound();
            nbt.put("normal_config",  buildTrialConfig(entityIds, new String[]{LOOT_NORMAL},  40, 6f, 2f, 2f, 1f));
            nbt.put("ominous_config", buildTrialConfig(entityIds, new String[]{LOOT_OMINOUS}, 20, 12f, 3f, 4f, 2f));
            tsBE.readNbt(nbt, world.getRegistryManager());
        }
    }

    private NbtCompound buildTrialConfig(String[] entityIds, String[] lootTableIds, int ticksBetweenSpawn,
                                         float totalMobs, float simultaneousMobs,
                                         float totalByDiff, float simultaneousByDiff) {
        NbtList potentials = new NbtList();
        for (String id : entityIds) {
            NbtCompound entity = new NbtCompound();
            entity.putString("id", id);
            NbtCompound data = new NbtCompound();
            data.put("entity", entity);
            data.put("custom_spawn_rules", new NbtCompound());
            NbtCompound entry = new NbtCompound();
            entry.putInt("weight", 1);
            entry.put("data", data);
            potentials.add(entry);
        }
        NbtList lootTables = new NbtList();
        for (String lootId : lootTableIds) {
            NbtCompound entry = new NbtCompound();
            entry.putString("data", lootId);
            entry.putInt("weight", 1);
            lootTables.add(entry);
        }
        NbtCompound config = new NbtCompound();
        config.put("spawn_potentials", potentials);
        config.put("loot_tables_to_eject", lootTables);
        config.putInt("ticks_between_spawn", ticksBetweenSpawn);
        config.putFloat("total_mobs", totalMobs);
        config.putFloat("simultaneous_mobs", simultaneousMobs);
        config.putFloat("total_mobs_added_by_difficulty", totalByDiff);
        config.putFloat("simultaneous_mobs_added_by_difficulty", simultaneousByDiff);
        return config;
    }

    private void placeBossTrialSpawner(StructureWorldAccess world, BlockBox chunkBox,
                                       int x, int y, int z, String... entityIds) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!chunkBox.contains(pos)) return;
        world.setBlockState(pos, Blocks.TRIAL_SPAWNER.getDefaultState(), Block.NOTIFY_LISTENERS);
        if (world.getBlockEntity(pos) instanceof BlockEntity tsBE) {
            NbtCompound nbt = new NbtCompound();
            nbt.put("normal_config",  buildTrialConfig(entityIds, new String[]{LOOT_NORMAL},  1, 1f, 1f, 0f, 0f));
            nbt.put("ominous_config", buildTrialConfig(entityIds, new String[]{LOOT_OMINOUS}, 1, 2f, 2f, 0f, 0f));
            tsBE.readNbt(nbt, world.getRegistryManager());
        }
    }
}
