package com.cleannrooster.guardians.worldgen.piece;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlastFurnaceBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.state.property.Properties;
import net.minecraft.structure.StructureContext;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePieceType;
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
 * A single room or corridor segment of the procedural Forge of the Phoenix dungeon.
 *
 * Block palette: nether bricks, blackstone, polished basalt, netherrack (cave areas),
 * magma blocks, iron bar grates over lava pits.
 *
 * Connection mask bits: NORTH=1 (−Z face), SOUTH=2 (+Z face),
 *                       EAST=4  (+X face), WEST=8  (−X face).
 */
public class PhoenixForgePiece extends StructurePiece {

    public enum RoomKind {
        START, HALL, CROSS_ROOM, SIDE_HALL, SIDE_FORGE, BOSS_FORGE
    }

    public enum PaletteKind {
        STANDARD,   // nether bricks / blackstone / polished basalt
        CORRUPTED,  // cracked nether bricks / soul soil / soul sand heavy
        ANCIENT     // polished blackstone dominant / chiseled / gilded blackstone
    }

    /** Lava fills this many blocks below the room floor level. */
    public static final int LAVA_PIT_DEPTH = 5;

    public static final int NORTH_BIT = 1;
    public static final int SOUTH_BIT = 2;
    public static final int EAST_BIT  = 4;
    public static final int WEST_BIT  = 8;

    private final RoomKind kind;
    private final long decorSeed;
    private final int connectionMask;
    private final PaletteKind paletteKind;

    // ── Construction ──────────────────────────────────────────────────────────

    public PhoenixForgePiece(
            RoomKind kind,
            BlockBox boundingBox,
            Direction facing,
            long decorSeed,
            int connectionMask,
            PaletteKind paletteKind
    ) {
        super(ModStructurePieceTypes.PHOENIX_FORGE_PIECE, 0, boundingBox);
        this.setOrientation(facing);
        this.kind = kind;
        this.decorSeed = decorSeed;
        this.connectionMask = connectionMask;
        this.paletteKind = paletteKind;
    }

    private PhoenixForgePiece(NbtCompound nbt) {
        super(ModStructurePieceTypes.PHOENIX_FORGE_PIECE, nbt);
        this.kind = RoomKind.valueOf(nbt.getString("kind"));
        this.decorSeed = nbt.getLong("decor_seed");
        this.connectionMask = nbt.getInt("connections");
        String ps = nbt.getString("palette");
        this.paletteKind = ps.isEmpty() ? PaletteKind.STANDARD : PaletteKind.valueOf(ps);
    }

    public static PhoenixForgePiece fromNbt(StructureContext ctx, NbtCompound nbt) {
        return new PhoenixForgePiece(nbt);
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
        if (kind == RoomKind.BOSS_FORGE) {
            generateBossForge(world, chunkBox, dr);
        } else {
            generateStandardRoom(world, chunkBox, dr);
        }
    }

    // ── Block-placement helpers ───────────────────────────────────────────────

    private void place(StructureWorldAccess world, BlockBox chunkBox,
                       int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        if (chunkBox.contains(pos)) {
            world.setBlockState(pos, state, Block.NOTIFY_LISTENERS);
        }
    }

    private void fillRect(StructureWorldAccess world, BlockBox chunkBox,
                          int x1, int y1, int z1, int x2, int y2, int z2,
                          BlockState state) {
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++)
                    place(world, chunkBox, x, y, z, state);
    }

    private void enclosePitWalls(StructureWorldAccess world, BlockBox chunkBox,
                                  int x1, int y1, int z1, int x2, int z2, int pitDepth) {
        for (int y = y1 - pitDepth; y <= y1 - 1; y++) {
            for (int z = z1; z <= z2; z++) {
                place(world, chunkBox, x1, y, z, forgeBlock(x1, y, z));
                place(world, chunkBox, x2, y, z, forgeBlock(x2, y, z));
            }
            for (int x = x1 + 1; x <= x2 - 1; x++) {
                place(world, chunkBox, x, y, z1, forgeBlock(x, y, z1));
                place(world, chunkBox, x, y, z2, forgeBlock(x, y, z2));
            }
        }
        int floorY = y1 - pitDepth - 1;
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                place(world, chunkBox, x, floorY, z, forgeBlock(x, floorY, z));
    }

    // ── Block selectors ───────────────────────────────────────────────────────

    /** Position-based zone hash (0..15) using this piece's decorSeed. */
    private int posHash(int cx, int cy, int cz) {
        long h = decorSeed ^ ((long)cx * 1234567891L) ^ ((long)cy * 9876543217L) ^ ((long)cz * 4567891237L);
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        return (int)(h & 0xF);
    }

    private BlockState forgeBlock(int x, int y, int z) {
        int cx = (boundingBox.getMinX() + boundingBox.getMaxX()) / 2;
        int cy = (boundingBox.getMinY() + boundingBox.getMaxY()) / 2;
        int cz = (boundingBox.getMinZ() + boundingBox.getMaxZ()) / 2;
        int px = Math.floorDiv(x - cx + 2, 5);
        int py = Math.floorDiv(y - cy + 2, 5);
        int pz = Math.floorDiv(z - cz + 2, 5);
        int group = Math.floorMod(px * 3 + py * 5 + pz * 3, 8);
        int zone  = group * 2 + (posHash(px, py, pz) & 1);
        int fine  = posHash(px ^ 7, py ^ 13, pz ^ 3) & 3;
        return switch (paletteKind) {
            case STANDARD  -> standardForgeBlock(zone, fine);
            case CORRUPTED -> corruptedForgeBlock(zone, fine);
            case ANCIENT   -> ancientForgeBlock(zone, fine);
        };
    }

    private BlockState standardForgeBlock(int zone, int fine) {
        return switch (zone) {
            case 0, 1, 2, 3, 4, 5 -> fine == 0 ? Blocks.CRACKED_NETHER_BRICKS.getDefaultState()
                                                : Blocks.NETHER_BRICKS.getDefaultState();
            case 6, 7              -> fine <= 1 ? Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState()
                                                : Blocks.POLISHED_BLACKSTONE.getDefaultState();
            case 8, 9              -> fine <= 2 ? Blocks.POLISHED_BASALT.getDefaultState()
                                                : Blocks.SMOOTH_BASALT.getDefaultState();
            case 10, 11            -> fine <= 1 ? Blocks.POLISHED_BLACKSTONE.getDefaultState()
                                                : Blocks.BLACKSTONE.getDefaultState();
            default                -> switch (fine) {
                case 0  -> Blocks.GILDED_BLACKSTONE.getDefaultState();
                case 1  -> Blocks.CHISELED_POLISHED_BLACKSTONE.getDefaultState();
                case 2  -> Blocks.CRACKED_NETHER_BRICKS.getDefaultState();
                default -> Blocks.NETHER_BRICKS.getDefaultState();
            };
        };
    }

    private BlockState corruptedForgeBlock(int zone, int fine) {
        return switch (zone) {
            case 0, 1, 2, 3, 4, 5 -> fine == 0 ? Blocks.NETHER_BRICKS.getDefaultState()
                                                : Blocks.CRACKED_NETHER_BRICKS.getDefaultState();
            case 6, 7              -> fine <= 1 ? Blocks.SOUL_SOIL.getDefaultState()
                                                : Blocks.SOUL_SAND.getDefaultState();
            case 8, 9              -> fine <= 1 ? Blocks.BLACKSTONE.getDefaultState()
                                                : Blocks.CRACKED_NETHER_BRICKS.getDefaultState();
            case 10, 11            -> fine <= 1 ? Blocks.SOUL_SOIL.getDefaultState()
                                                : Blocks.BLACKSTONE.getDefaultState();
            default -> switch (fine) {
                case 0  -> Blocks.SOUL_SOIL.getDefaultState();
                case 1  -> Blocks.CRACKED_NETHER_BRICKS.getDefaultState();
                case 2  -> Blocks.BLACKSTONE.getDefaultState();
                default -> Blocks.NETHERRACK.getDefaultState();
            };
        };
    }

    private BlockState ancientForgeBlock(int zone, int fine) {
        return switch (zone) {
            case 0, 1, 2, 3, 4, 5 -> fine <= 1 ? Blocks.POLISHED_BLACKSTONE.getDefaultState()
                                                : Blocks.BLACKSTONE.getDefaultState();
            case 6, 7              -> fine == 0
                ? Blocks.CHISELED_POLISHED_BLACKSTONE.getDefaultState()
                : Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
            case 8, 9              -> fine <= 1 ? Blocks.GILDED_BLACKSTONE.getDefaultState()
                                                : Blocks.POLISHED_BLACKSTONE.getDefaultState();
            case 10, 11            -> fine <= 1 ? Blocks.POLISHED_BASALT.getDefaultState()
                                                : Blocks.BASALT.getDefaultState();
            default -> switch (fine) {
                case 0  -> Blocks.POLISHED_BLACKSTONE.getDefaultState();
                case 1  -> Blocks.CHISELED_POLISHED_BLACKSTONE.getDefaultState();
                case 2  -> Blocks.BLACKSTONE.getDefaultState();
                default -> Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
            };
        };
    }

    private BlockState forgeFloorBlock(int x, int z) {
        int cx = (boundingBox.getMinX() + boundingBox.getMaxX()) / 2;
        int cz = (boundingBox.getMinZ() + boundingBox.getMaxZ()) / 2;
        int px = Math.floorDiv(x - cx + 2, 5);
        int pz = Math.floorDiv(z - cz + 2, 5);
        int group = Math.floorMod(px * 3 + pz * 5, 8);
        int h = group * 2 + (posHash(px, 0, pz) & 1);
        if (h < 11) return Blocks.NETHER_BRICKS.getDefaultState();
        if (h < 14) return Blocks.CRACKED_NETHER_BRICKS.getDefaultState();
        return Blocks.MAGMA_BLOCK.getDefaultState();
    }

    // ── Platform bounds ───────────────────────────────────────────────────────

    /**
     * Returns {px1, pz1, px2, pz2} — the solid walkable area for this room type.
     *
     *  START/SIDE_FORGE/CROSS_ROOM — platform inset 2 from each inner wall.
     *  HALL     — 3-wide central strip along Z (pits on X sides).
     *  SIDE_HALL— 3-wide central strip along X (pits on Z sides).
     *  BOSS_FORGE— platform inset 3 from each inner wall (25×25 in 33×33 room).
     */
    private int[] platformBounds(int x1, int z1, int x2, int z2) {
        int cx = (x1 + x2) / 2;
        int cz = (z1 + z2) / 2;
        return switch (kind) {
            case START       -> new int[]{x1+1,   z1+1,   x2-1,   z2-1  };
            case HALL        -> new int[]{cx-1,   z1+1,   cx+1,   z2-1  };
            case SIDE_HALL   -> new int[]{x1+1,   cz-1,   x2-1,   cz+1  };
            case BOSS_FORGE  -> new int[]{x1+4,   z1+4,   x2-4,   z2-4  };
            default          -> new int[]{x1+3,   z1+3,   x2-3,   z2-3  };
        };
    }

    // ── Standard room generation ──────────────────────────────────────────────

    private void generateStandardRoom(StructureWorldAccess world, BlockBox chunkBox, Random r) {
        int x1 = boundingBox.getMinX(), x2 = boundingBox.getMaxX();
        int y1 = boundingBox.getMinY(), y2 = boundingBox.getMaxY();
        int z1 = boundingBox.getMinZ(), z2 = boundingBox.getMaxZ();

        // Lava below the room footprint.
        fillRect(world, chunkBox, x1, y1 - LAVA_PIT_DEPTH, z1, x2, y1 - 1, z2,
                 Blocks.LAVA.getDefaultState());
        enclosePitWalls(world, chunkBox, x1, y1, z1, x2, z2, LAVA_PIT_DEPTH);

        // Shell: four walls + ceiling. y==y1 excluded — pit row filled with grates below.
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                for (int y = y1; y <= y2; y++) {
                    boolean isShell = x == x1 || x == x2 || z == z1 || z == z2 || y == y2;
                    place(world, chunkBox, x, y, z,
                          isShell ? forgeBlock(x, y, z) : Blocks.AIR.getDefaultState());
                }
            }
        }

        // Iron bar grates at y1 over the lava — fill entire interior first, then
        // overwrite with solid floor where the platform/walkway is.
        // Every bar in the grid is bounded by walls or other bars on all four sides,
        // so all connections are unconditionally true.
        BlockState fullBar = Blocks.IRON_BARS.getDefaultState()
                .with(Properties.NORTH, true).with(Properties.SOUTH, true)
                .with(Properties.EAST,  true).with(Properties.WEST,  true);
        for (int x = x1 + 1; x <= x2 - 1; x++)
            for (int z = z1 + 1; z <= z2 - 1; z++)
                place(world, chunkBox, x, y1, z, fullBar);

        // Solid platform/walkway floor over the grates.
        int[] b = platformBounds(x1, z1, x2, z2);
        for (int x = b[0]; x <= b[2]; x++)
            for (int z = b[1]; z <= b[3]; z++)
                place(world, chunkBox, x, y1, z, forgeFloorBlock(x, z));

        // Walkways bridging the pit at each connected door.
        addConnectionWalkways(world, chunkBox, x1, y1, z1, x2, z2);

        // Doorway openings.
        carveOpenings(world, chunkBox, x1, y1, z1, x2, z2);

        // Wall and ceiling modules — after openings so trim never re-fills a doorway.
        addForgeFloorBorder(world, chunkBox, x1, y1, z1, x2, z2);
        addForgeWallTrim(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Uneven ceiling — before lanterns so lanterns overwrite depth blocks.
        addCeilingDepth(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Ceiling ribs after depth variation so ribs are on the final ceiling surface.
        addForgeCeilingRibs(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Hanging lanterns.
        addLanterns(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Spawners in cross-rooms.
        if (kind == RoomKind.CROSS_ROOM) {
            int pfx1 = b[0], pfz1 = b[1], pfx2 = b[2], pfz2 = b[3];
            int midX = (pfx1 + pfx2) / 2;
            int qZ1  = pfz1 + (pfz2 - pfz1) / 4;
            int qZ2  = pfz2 - (pfz2 - pfz1) / 4;
            placeTrialSpawner(world, chunkBox, midX, y1 + 1, qZ1, "minecraft:wither_skeleton");
            placeTrialSpawner(world, chunkBox, midX, y1 + 1, qZ2, "minecraft:wither_skeleton");
        }

        // Side-forge props: blast furnace + fire.
        if (kind == RoomKind.SIDE_FORGE) {
            int midX = (x1 + x2) / 2;
            int midZ = (z1 + z2) / 2;
            // Two blast furnaces facing each other across the room centre.
            place(world, chunkBox, midX - 1, y1 + 1, midZ,
                  Blocks.BLAST_FURNACE.getDefaultState()
                          .with(Properties.HORIZONTAL_FACING, Direction.EAST));
            place(world, chunkBox, midX + 1, y1 + 1, midZ,
                  Blocks.BLAST_FURNACE.getDefaultState()
                          .with(Properties.HORIZONTAL_FACING, Direction.WEST));
            // Fire above the furnaces.
            place(world, chunkBox, midX - 1, y1 + 2, midZ, Blocks.FIRE.getDefaultState());
            place(world, chunkBox, midX + 1, y1 + 2, midZ, Blocks.FIRE.getDefaultState());
        }

        addForgeDecorations(world, chunkBox, r, x1, y1, z1, x2, z2);
    }

    // ── Connection walkways ───────────────────────────────────────────────────

    /**
     * Bridges the pit strip between each connected doorway and the platform edge
     * with a 3-wide nether-brick walkway. Only placed when a pit actually exists
     * between the inner wall face and the platform edge.
     */
    private void addConnectionWalkways(StructureWorldAccess world, BlockBox chunkBox,
                                       int x1, int y1, int z1, int x2, int z2) {
        int[] b = platformBounds(x1, z1, x2, z2);
        int px1 = b[0], pz1 = b[1], px2 = b[2], pz2 = b[3];
        int cx = (x1 + x2) / 2;
        int cz = (z1 + z2) / 2;
        BlockState brick = Blocks.NETHER_BRICKS.getDefaultState();

        if ((connectionMask & NORTH_BIT) != 0 && pz1 > z1 + 1)
            for (int x = cx - 1; x <= cx + 1; x++)
                for (int z = z1 + 1; z < pz1; z++)
                    place(world, chunkBox, x, y1, z, brick);

        if ((connectionMask & SOUTH_BIT) != 0 && pz2 < z2 - 1)
            for (int x = cx - 1; x <= cx + 1; x++)
                for (int z = pz2 + 1; z <= z2 - 1; z++)
                    place(world, chunkBox, x, y1, z, brick);

        if ((connectionMask & EAST_BIT) != 0 && px2 < x2 - 1)
            for (int z = cz - 1; z <= cz + 1; z++)
                for (int x = px2 + 1; x <= x2 - 1; x++)
                    place(world, chunkBox, x, y1, z, brick);

        if ((connectionMask & WEST_BIT) != 0 && px1 > x1 + 1)
            for (int z = cz - 1; z <= cz + 1; z++)
                for (int x = x1 + 1; x < px1; x++)
                    place(world, chunkBox, x, y1, z, brick);
    }

    // ── Wall and ceiling modules ──────────────────────────────────────────────

    /**
     * Polished blackstone brick border ring around the walkable platform floor.
     * Skipped for narrow hall types.
     * Skips the 3-wide gap on each connected platform edge so the walkway entry
     * isn't interrupted by a trim block at the junction.
     */
    private void addForgeFloorBorder(StructureWorldAccess world, BlockBox chunkBox,
                                      int x1, int y1, int z1, int x2, int z2) {
        if (kind == RoomKind.HALL || kind == RoomKind.SIDE_HALL) return;
        int[] b = platformBounds(x1, z1, x2, z2);
        int px1 = b[0], pz1 = b[1], px2 = b[2], pz2 = b[3];
        int cx = (x1 + x2) / 2, cz = (z1 + z2) / 2;
        boolean hasN = (connectionMask & NORTH_BIT) != 0;
        boolean hasS = (connectionMask & SOUTH_BIT) != 0;
        boolean hasE = (connectionMask & EAST_BIT)  != 0;
        boolean hasW = (connectionMask & WEST_BIT)  != 0;
        BlockState trim = Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
        for (int x = px1; x <= px2; x++) {
            if (!hasN || Math.abs(x - cx) > 1) place(world, chunkBox, x, y1, pz1, trim);
            if (!hasS || Math.abs(x - cx) > 1) place(world, chunkBox, x, y1, pz2, trim);
        }
        for (int z = pz1 + 1; z <= pz2 - 1; z++) {
            if (!hasW || Math.abs(z - cz) > 1) place(world, chunkBox, px1, y1, z, trim);
            if (!hasE || Math.abs(z - cz) > 1) place(world, chunkBox, px2, y1, z, trim);
        }
    }

    /**
     * Wall trim: gilded blackstone base strip at y1+1, chiseled polished blackstone cap
     * strip at y2-1 on all four wall faces. For halls, adds polished basalt pilasters
     * every 5 blocks on side walls to break up the long surface.
     * Called after openings are carved so trim never re-fills a doorway.
     */
    private void addForgeWallTrim(StructureWorldAccess world, BlockBox chunkBox,
                                   int x1, int y1, int z1, int x2, int y2, int z2) {
        BlockState base = Blocks.GILDED_BLACKSTONE.getDefaultState();
        BlockState cap  = Blocks.CHISELED_POLISHED_BLACKSTONE.getDefaultState();
        int midX = (x1 + x2) / 2, midZ = (z1 + z2) / 2;
        boolean hasN = (connectionMask & NORTH_BIT) != 0;
        boolean hasS = (connectionMask & SOUTH_BIT) != 0;
        boolean hasE = (connectionMask & EAST_BIT)  != 0;
        boolean hasW = (connectionMask & WEST_BIT)  != 0;
        // Base strip at y1+1, skipping the doorway 3-wide gap.
        for (int x = x1; x <= x2; x++) {
            if (!hasN || Math.abs(x - midX) > 1) place(world, chunkBox, x, y1 + 1, z1, base);
            if (!hasS || Math.abs(x - midX) > 1) place(world, chunkBox, x, y1 + 1, z2, base);
        }
        for (int z = z1 + 1; z <= z2 - 1; z++) {
            if (!hasW || Math.abs(z - midZ) > 1) place(world, chunkBox, x1, y1 + 1, z, base);
            if (!hasE || Math.abs(z - midZ) > 1) place(world, chunkBox, x2, y1 + 1, z, base);
        }
        // Cap strip at y2-1 (above doorway height — no skip needed).
        for (int x = x1; x <= x2; x++) {
            place(world, chunkBox, x, y2 - 1, z1, cap);
            place(world, chunkBox, x, y2 - 1, z2, cap);
        }
        for (int z = z1 + 1; z <= z2 - 1; z++) {
            place(world, chunkBox, x1, y2 - 1, z, cap);
            place(world, chunkBox, x2, y2 - 1, z, cap);
        }
        // Hall pilasters on long-axis side walls every 5 blocks.
        if (kind == RoomKind.HALL) {
            BlockState pilaster = Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
            for (int z = z1 + 4; z <= z2 - 2; z += 5)
                for (int y = y1 + 2; y <= y2 - 2; y++) {
                    place(world, chunkBox, x1, y, z, pilaster);
                    place(world, chunkBox, x2, y, z, pilaster);
                }
        } else if (kind == RoomKind.SIDE_HALL) {
            BlockState pilaster = Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
            for (int x = x1 + 4; x <= x2 - 2; x += 5)
                for (int y = y1 + 2; y <= y2 - 2; y++) {
                    place(world, chunkBox, x, y, z1, pilaster);
                    place(world, chunkBox, x, y, z2, pilaster);
                }
        }
    }

    /**
     * Ceiling ribs: polished basalt strips at y2-1 every 4 blocks along the long axis.
     * The forge's taller rooms benefit from tighter rib spacing — more grandiose overhead.
     * Lanterns placed after overwrite rib blocks at their chain positions.
     */
    private void addForgeCeilingRibs(StructureWorldAccess world, BlockBox chunkBox,
                                      int x1, int y1, int z1, int x2, int y2, int z2) {
        if (y2 - y1 < 4) return;
        BlockState rib = Blocks.POLISHED_BASALT.getDefaultState();
        boolean longerZ = (z2 - z1) >= (x2 - x1);
        if (longerZ) {
            for (int z = z1 + 3; z <= z2 - 2; z += 4)
                for (int x = x1 + 1; x <= x2 - 1; x++)
                    place(world, chunkBox, x, y2 - 1, z, rib);
        } else {
            for (int x = x1 + 3; x <= x2 - 2; x += 4)
                for (int z = z1 + 1; z <= z2 - 1; z++)
                    place(world, chunkBox, x, y2 - 1, z, rib);
        }
    }

    // ── Door openings ─────────────────────────────────────────────────────────

    private void carveOpenings(StructureWorldAccess world, BlockBox chunkBox,
                               int x1, int y1, int z1, int x2, int z2) {
        int midX = (x1 + x2) / 2;
        int midZ = (z1 + z2) / 2;
        BlockState air = Blocks.AIR.getDefaultState();

        if ((connectionMask & NORTH_BIT) != 0)
            for (int x = midX - 1; x <= midX + 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z1, air);

        if ((connectionMask & SOUTH_BIT) != 0)
            for (int x = midX - 1; x <= midX + 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z2, air);

        if ((connectionMask & EAST_BIT) != 0)
            for (int z = midZ - 1; z <= midZ + 1; z++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x2, y, z, air);

        if ((connectionMask & WEST_BIT) != 0)
            for (int z = midZ - 1; z <= midZ + 1; z++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x1, y, z, air);
    }

    // ── Ceiling depth ─────────────────────────────────────────────────────────

    /**
     * Adds uneven ceiling thickness using zone noise.
     * ~44% of ceiling area gets 1-2 extra solid layers hanging downward.
     * Skipped for narrow halls. Lanterns placed afterward take priority.
     */
    private void addCeilingDepth(StructureWorldAccess world, BlockBox chunkBox,
                                 int x1, int y1, int z1, int x2, int y2, int z2) {
        if (kind == RoomKind.HALL || kind == RoomKind.SIDE_HALL) return;

        int maxDepth = (kind == RoomKind.BOSS_FORGE) ? 2 : 1;
        int depthFloor = Math.max(y2 - maxDepth, y1 + 5);

        for (int x = x1 + 1; x <= x2 - 1; x++) {
            for (int z = z1 + 1; z <= z2 - 1; z++) {
                int zone = posHash(x >> 2, 0, z >> 2);
                if (zone < 9) continue;
                int bottom = (zone < 14) ? y2 - 1 : y2 - 2;
                bottom = Math.max(bottom, depthFloor);
                for (int y = y2 - 1; y >= bottom; y--)
                    place(world, chunkBox, x, y, z, forgeBlock(x, y, z));
            }
        }
    }

    // ── Lanterns ─────────────────────────────────────────────────────────────

    private void addLanterns(StructureWorldAccess world, BlockBox chunkBox,
                             int x1, int y1, int z1, int x2, int y2, int z2) {
        BlockState chain   = Blocks.CHAIN.getDefaultState();
        BlockState lantern = Blocks.LANTERN.getDefaultState()
                                     .with(LanternBlock.HANGING, true);
        // Denser grid — forge should feel hot and well-lit.
        for (int x = x1 + 3; x <= x2 - 2; x += 5) {
            for (int z = z1 + 3; z <= z2 - 2; z += 5) {
                place(world, chunkBox, x, y2 - 1, z, chain);
                place(world, chunkBox, x, y2 - 2, z, lantern);
            }
        }
    }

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

    // ── Decoration pool ───────────────────────────────────────────────────────

    private void addForgeDecorations(StructureWorldAccess world, BlockBox chunkBox, Random r,
                                     int x1, int y1, int z1, int x2, int z2) {
        // Narrow halls and the boss chamber have their own visual language.
        if (kind == RoomKind.HALL || kind == RoomKind.SIDE_HALL
                || kind == RoomKind.BOSS_FORGE || kind == RoomKind.START) return;

        int[] b = platformBounds(x1, z1, x2, z2);
        int px1 = b[0], pz1 = b[1], px2 = b[2], pz2 = b[3];

        int pick = r.nextInt(3);
        switch (pick) {
            case 0 -> placeBrazier(world, chunkBox, r, px1, y1, pz1, px2, pz2);
            case 1 -> placeAshPile(world, chunkBox, r, px1, y1, pz1, px2, pz2);
            case 2 -> placeForgeVent(world, chunkBox, r, x1, y1, z1, x2, z2);
        }
        if (r.nextFloat() < 0.45f) {
            // Secondary: a second brazier or ash pile on the opposite side.
            if (pick == 0) placeAshPile(world, chunkBox, r, px1, y1, pz1, px2, pz2);
            else           placeBrazier(world, chunkBox, r, px1, y1, pz1, px2, pz2);
        }
    }

    /** Polished blackstone pedestal + campfire at a platform corner, flanking chains. */
    private void placeBrazier(StructureWorldAccess world, BlockBox chunkBox, Random r,
                              int px1, int y1, int pz1, int px2, int pz2) {
        if (px2 - px1 < 3 || pz2 - pz1 < 3) return;
        int bx = r.nextBoolean() ? px1 + 1 : px2 - 1;
        int bz = r.nextBoolean() ? pz1 + 1 : pz2 - 1;
        place(world, chunkBox, bx, y1 + 1, bz, Blocks.POLISHED_BLACKSTONE.getDefaultState());
        place(world, chunkBox, bx, y1 + 2, bz,
              Blocks.CAMPFIRE.getDefaultState().with(Properties.LIT, true));
        BlockState chain = Blocks.CHAIN.getDefaultState();
        place(world, chunkBox, bx - 1, y1 + 2, bz, chain);
        place(world, chunkBox, bx + 1, y1 + 2, bz, chain);
    }

    /** 3 soul sand blocks + bone block on top at a random interior platform position. */
    private void placeAshPile(StructureWorldAccess world, BlockBox chunkBox, Random r,
                              int px1, int y1, int pz1, int px2, int pz2) {
        int ax = px1 + 1 + r.nextInt(Math.max(1, px2 - px1 - 2));
        int az = pz1 + 1 + r.nextInt(Math.max(1, pz2 - pz1 - 2));
        // Scatter three soul sand tiles plus one bone block cap.
        int[][] spots = {{ax, az}, {ax + 1, az}, {ax, az + 1}};
        for (int[] s : spots)
            place(world, chunkBox, s[0], y1 + 1, s[1], Blocks.SOUL_SAND.getDefaultState());
        place(world, chunkBox, ax, y1 + 2, az, Blocks.BONE_BLOCK.getDefaultState());
    }

    /** Iron bars stack wall-adjacent (y1+1 to y1+3) + chain at y1+4 — exhaust vent look. */
    private void placeForgeVent(StructureWorldAccess world, BlockBox chunkBox, Random r,
                                int x1, int y1, int z1, int x2, int z2) {
        // Place against one of the four inner walls.
        int side = r.nextInt(4);
        int vx, vz;
        switch (side) {
            case 0  -> { vx = x1 + 1; vz = (z1 + z2) / 2; }
            case 1  -> { vx = x2 - 1; vz = (z1 + z2) / 2; }
            case 2  -> { vx = (x1 + x2) / 2; vz = z1 + 1; }
            default -> { vx = (x1 + x2) / 2; vz = z2 - 1; }
        }
        BlockState bars = Blocks.IRON_BARS.getDefaultState()
                .with(Properties.NORTH, true).with(Properties.SOUTH, true);
        for (int dy = 1; dy <= 3; dy++)
            place(world, chunkBox, vx, y1 + dy, vz, bars);
        place(world, chunkBox, vx, y1 + 4, vz, Blocks.CHAIN.getDefaultState());
    }

    // ── Boss forge ────────────────────────────────────────────────────────────

    /**
     * Boss forge layout (33×33 room, 14 blocks tall):
     *
     *   [ pit 3w ][ platform 25w ][ pit 3w ]   same on both axes
     *
     * Platform at minY. Lava fills the pit below.
     * Iron bar grates at the pit floor level.
     * Nether brick fence guardrails on the platform perimeter.
     * Blast furnace cannon placeholders on each side wall.
     * North entry archway with 3-wide walkway bridge over the north pit.
     */
    private void generateBossForge(StructureWorldAccess world, BlockBox chunkBox, Random r) {
        int x1 = boundingBox.getMinX(), x2 = boundingBox.getMaxX();
        int y1 = boundingBox.getMinY(), y2 = boundingBox.getMaxY();
        int z1 = boundingBox.getMinZ(), z2 = boundingBox.getMaxZ();
        int cx = (x1 + x2) / 2;
        int cz = (z1 + z2) / 2;

        // Lava below the arena.
        fillRect(world, chunkBox, x1, y1 - LAVA_PIT_DEPTH, z1, x2, y1 - 1, z2,
                 Blocks.LAVA.getDefaultState());
        enclosePitWalls(world, chunkBox, x1, y1, z1, x2, z2, LAVA_PIT_DEPTH);

        // Shell: walls + ceiling.
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                for (int y = y1; y <= y2; y++) {
                    boolean isOuter = x == x1 || x == x2 || z == z1 || z == z2 || y == y2;
                    place(world, chunkBox, x, y, z,
                          isOuter ? forgeBlock(x, y, z) : Blocks.AIR.getDefaultState());
                }
            }
        }

        // Ceiling depth variation (up to 2 extra layers in the tall room).
        addCeilingDepth(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Wall and ceiling modules for the boss arena.
        addForgeWallTrim(world, chunkBox, x1, y1, z1, x2, y2, z2);
        addForgeCeilingRibs(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Iron bar grates at y1 for all interior positions.
        BlockState fullBar = Blocks.IRON_BARS.getDefaultState()
                .with(Properties.NORTH, true).with(Properties.SOUTH, true)
                .with(Properties.EAST,  true).with(Properties.WEST,  true);
        for (int x = x1 + 1; x <= x2 - 1; x++)
            for (int z = z1 + 1; z <= z2 - 1; z++)
                place(world, chunkBox, x, y1, z, fullBar);

        // Platform floor: 25×25 centred (cx±12, cz±12).
        int platHalf = 12;
        for (int x = cx - platHalf; x <= cx + platHalf; x++)
            for (int z = cz - platHalf; z <= cz + platHalf; z++)
                place(world, chunkBox, x, y1, z, forgeFloorBlock(x, z));

        // Walkway from each connected entry face to the platform edge.
        int pitW = 3;
        BlockState walkBrick = Blocks.NETHER_BRICKS.getDefaultState();
        if ((connectionMask & NORTH_BIT) != 0)
            for (int x = cx - 1; x <= cx + 1; x++)
                for (int z = z1 + 1; z <= z1 + pitW; z++)
                    place(world, chunkBox, x, y1, z, walkBrick);
        if ((connectionMask & SOUTH_BIT) != 0)
            for (int x = cx - 1; x <= cx + 1; x++)
                for (int z = z2 - pitW; z <= z2 - 1; z++)
                    place(world, chunkBox, x, y1, z, walkBrick);
        if ((connectionMask & EAST_BIT) != 0)
            for (int z = cz - 1; z <= cz + 1; z++)
                for (int x = x2 - pitW; x <= x2 - 1; x++)
                    place(world, chunkBox, x, y1, z, walkBrick);
        if ((connectionMask & WEST_BIT) != 0)
            for (int z = cz - 1; z <= cz + 1; z++)
                for (int x = x1 + 1; x <= x1 + pitW; x++)
                    place(world, chunkBox, x, y1, z, walkBrick);

        // Nether brick fence guardrails on the platform perimeter.
        // Leave a 3-wide gap on the north edge for the walkway approach.
        BlockState fence = Blocks.NETHER_BRICK_FENCE.getDefaultState();
        for (int x = cx - platHalf; x <= cx + platHalf; x++) {
            if (Math.abs(x - cx) > 1)
                place(world, chunkBox, x, y1 + 1, cz - platHalf, fence);
            place(world, chunkBox, x, y1 + 1, cz + platHalf, fence);
        }
        for (int z = cz - platHalf + 1; z <= cz + platHalf - 1; z++) {
            place(world, chunkBox, cx - platHalf, y1 + 1, z, fence);
            place(world, chunkBox, cx + platHalf, y1 + 1, z, fence);
        }

        // Blast furnace cannon placeholders on each side wall, high up.
        // TODO: replace with custom cannon block once that system exists.
        int cannonY = y2 - 4;
        placeCannonNiche(world, chunkBox, cx, cannonY, z1, Direction.SOUTH);
        placeCannonNiche(world, chunkBox, cx, cannonY, z2, Direction.NORTH);
        placeCannonNiche(world, chunkBox, x2, cannonY, cz, Direction.WEST);
        placeCannonNiche(world, chunkBox, x1, cannonY, cz, Direction.EAST);

        // Lanterns.
        addLanterns(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Boss trial spawner at platform centre.
        placeBossTrialSpawner(world, chunkBox, cx, y1 + 1, cz, "decilib:phoenix");

        // Entry archway — direction-aware via connectionMask.
        carveOpenings(world, chunkBox, x1, y1, z1, x2, z2);
    }

    /**
     * Carves a 3-wide × 4-high niche and places a blast furnace cannon placeholder.
     */
    private void placeCannonNiche(StructureWorldAccess world, BlockBox chunkBox,
                                  int wx, int wy, int wz, Direction facingIn) {
        BlockState air    = Blocks.AIR.getDefaultState();
        BlockState cannon = Blocks.BLAST_FURNACE.getDefaultState()
                .with(Properties.HORIZONTAL_FACING, facingIn);

        for (int dy = -3; dy <= 0; dy++) {
            for (int t = -1; t <= 1; t++) {
                if (wz == boundingBox.getMinZ() || wz == boundingBox.getMaxZ()) {
                    place(world, chunkBox, wx + t, wy + dy, wz, air);
                } else {
                    place(world, chunkBox, wx, wy + dy, wz + t, air);
                }
            }
        }
        place(world, chunkBox, wx, wy, wz, cannon);
    }
}
