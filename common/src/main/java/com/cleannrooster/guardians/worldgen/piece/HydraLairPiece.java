package com.cleannrooster.guardians.worldgen.piece;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DispenserBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.PointedDripstoneBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.block.enums.Thickness;
import net.minecraft.block.enums.SlabType;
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
 * A single room or corridor segment of the procedural Hydra Lair dungeon.
 *
 * All coordinates stored and used during generate() are world-space.
 * The water pit (WATER_PIT_DEPTH blocks below the floor) is placed inline
 * in generate() and is NOT included in the bounding box.
 *
 * Connection mask bits: 0=NORTH (−Z face), 1=SOUTH (+Z face),
 *                       2=EAST (+X face),  3=WEST (−X face).
 */
public class HydraLairPiece extends StructurePiece {

    public enum RoomKind {
        START, CORRIDOR, ARENA, BRANCH_CORRIDOR, BRANCH_CAP, BOSS_ARENA
    }

    public enum PaletteKind {
        STANDARD,  // stone bricks / cobblestone / dripstone
        DEEP,      // calcite / dripstone heavy / cobbled deepslate
        ANCIENT    // cracked stone bricks / mossy heavy / very old stonework
    }

    private static final RegistryKey<LootTable> LOOT_RARE = RegistryKey.of(
            RegistryKeys.LOOT_TABLE, Identifier.of("trial_guardians", "chests/hydra_lair_rare"));
    private static final RegistryKey<LootTable> LOOT_SUPPLY = RegistryKey.of(
            RegistryKeys.LOOT_TABLE, Identifier.of("trial_guardians", "chests/hydra_lair_supply"));

    // How many blocks of water fill below the room floor.
    public static final int WATER_PIT_DEPTH = 8;

    // Connection mask bit constants.
    public static final int NORTH_BIT = 1;
    public static final int SOUTH_BIT = 2;
    public static final int EAST_BIT  = 4;
    public static final int WEST_BIT  = 8;

    private final RoomKind kind;
    private final long decorSeed;
    private final int connectionMask;
    private final PaletteKind paletteKind;

    // ── Construction ──────────────────────────────────────────────────────────

    public HydraLairPiece(
            RoomKind kind,
            BlockBox boundingBox,
            Direction facing,
            long decorSeed,
            int connectionMask,
            PaletteKind paletteKind
    ) {
        super(ModStructurePieceTypes.HYDRA_LAIR_PIECE, 0, boundingBox);
        this.setOrientation(facing);
        this.kind = kind;
        this.decorSeed = decorSeed;
        this.connectionMask = connectionMask;
        this.paletteKind = paletteKind;
    }

    private HydraLairPiece(NbtCompound nbt) {
        super(ModStructurePieceTypes.HYDRA_LAIR_PIECE, nbt);
        this.kind = RoomKind.valueOf(nbt.getString("kind"));
        this.decorSeed = nbt.getLong("decor_seed");
        this.connectionMask = nbt.getInt("connections");
        String ps = nbt.getString("palette");
        this.paletteKind = ps.isEmpty() ? PaletteKind.STANDARD : PaletteKind.valueOf(ps);
    }

    /** Deserialisation entry point wired into ModStructurePieceTypes. */
    public static HydraLairPiece fromNbt(StructureContext ctx, NbtCompound nbt) {
        return new HydraLairPiece(nbt);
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
        // Use a seeded Random so decoration is deterministic across chunk borders.
        Random dr = Random.create(decorSeed);

        if (kind == RoomKind.BOSS_ARENA) {
            generateBossArena(world, chunkBox, dr);
        } else {
            generateStandardRoom(world, chunkBox, dr);
        }
    }

    // ── Block-placement helpers ───────────────────────────────────────────────

    /** Place one block, skipping positions outside the current chunk. */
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
                place(world, chunkBox, x1, y, z, caveBlock(x1, y, z));
                place(world, chunkBox, x2, y, z, caveBlock(x2, y, z));
            }
            for (int x = x1 + 1; x <= x2 - 1; x++) {
                place(world, chunkBox, x, y, z1, caveBlock(x, y, z1));
                place(world, chunkBox, x, y, z2, caveBlock(x, y, z2));
            }
        }
        int floorY = y1 - pitDepth - 1;
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                place(world, chunkBox, x, floorY, z, caveBlock(x, floorY, z));
    }

    private BlockState floorBlock(Random r) {
        float f = r.nextFloat();
        if (f < 0.70f) return Blocks.STONE_BRICKS.getDefaultState();
        if (f < 0.90f) return Blocks.MOSSY_STONE_BRICKS.getDefaultState();
        return Blocks.CRACKED_STONE_BRICKS.getDefaultState();
    }

    /**
     * Coherent zone value (0..15) for a given cell coordinate and piece seed.
     * Dividing x/z by 4 and y by 2 before calling groups nearby blocks into
     * the same zone, producing ~4-block material blobs without true perlin noise.
     */
    private int posHash(int cx, int cy, int cz) {
        long h = decorSeed ^ ((long)cx * 1234567891L) ^ ((long)cy * 9876543217L) ^ ((long)cz * 4567891237L);
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        return (int)(h & 0xF);
    }

    private BlockState caveBlock(int x, int y, int z) {
        if (posHash(x >> 1, y >> 1, z >> 1) == 15) {
            return oreVeinBlock(y, posHash(x, y, z) & 3);
        }
        int zone = posHash(x >> 2, y >> 1, z >> 2);
        int fine = posHash(x, y, z) & 3;
        return switch (paletteKind) {
            case STANDARD -> standardCaveBlock(zone, fine);
            case DEEP     -> deepCaveBlock(zone, fine);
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
            case 0, 1, 2, 3, 4, 5 -> switch (fine) {
                case 0  -> Blocks.CRACKED_STONE_BRICKS.getDefaultState();
                case 1  -> Blocks.MOSSY_STONE_BRICKS.getDefaultState();
                default -> Blocks.STONE_BRICKS.getDefaultState();
            };
            case 6, 7, 8, 9 -> (fine <= 1)
                ? Blocks.MOSSY_COBBLESTONE.getDefaultState()
                : Blocks.COBBLESTONE.getDefaultState();
            case 10, 11, 12 -> (fine == 0)
                ? Blocks.STONE_BRICKS.getDefaultState()
                : Blocks.DRIPSTONE_BLOCK.getDefaultState();
            default -> switch (fine) {
                case 0  -> Blocks.COBBLESTONE.getDefaultState();
                case 1  -> Blocks.DRIPSTONE_BLOCK.getDefaultState();
                case 2  -> Blocks.CRACKED_STONE_BRICKS.getDefaultState();
                default -> Blocks.MOSSY_COBBLESTONE.getDefaultState();
            };
        };
    }

    private BlockState deepCaveBlock(int zone, int fine) {
        return switch (zone) {
            case 0, 1, 2, 3, 4 -> Blocks.CALCITE.getDefaultState();
            case 5, 6, 7       -> (fine <= 1)
                ? Blocks.DRIPSTONE_BLOCK.getDefaultState()
                : Blocks.CALCITE.getDefaultState();
            case 8, 9, 10      -> fine <= 1 ? Blocks.COBBLED_DEEPSLATE.getDefaultState()
                                            : Blocks.DEEPSLATE.getDefaultState();
            case 11, 12        -> Blocks.GRAVEL.getDefaultState();
            default            -> switch (fine) {
                case 0  -> Blocks.COBBLED_DEEPSLATE.getDefaultState();
                case 1  -> Blocks.DRIPSTONE_BLOCK.getDefaultState();
                case 2  -> Blocks.CALCITE.getDefaultState();
                default -> Blocks.DEEPSLATE.getDefaultState();
            };
        };
    }

    private BlockState ancientCaveBlock(int zone, int fine) {
        return switch (zone) {
            case 0, 1, 2, 3 -> switch (fine) {
                case 0  -> Blocks.CRACKED_STONE_BRICKS.getDefaultState();
                case 1  -> Blocks.MOSSY_STONE_BRICKS.getDefaultState();
                default -> Blocks.STONE_BRICKS.getDefaultState();
            };
            case 4, 5, 6, 7 -> fine <= 1 ? Blocks.MOSSY_COBBLESTONE.getDefaultState()
                                          : Blocks.COBBLESTONE.getDefaultState();
            case 8, 9       -> fine == 0 ? Blocks.CHISELED_STONE_BRICKS.getDefaultState()
                                         : Blocks.CRACKED_STONE_BRICKS.getDefaultState();
            case 10, 11     -> fine <= 1 ? Blocks.COBBLED_DEEPSLATE.getDefaultState()
                                         : Blocks.DEEPSLATE.getDefaultState();
            default         -> switch (fine) {
                case 0  -> Blocks.MOSSY_COBBLESTONE.getDefaultState();
                case 1  -> Blocks.CRACKED_STONE_BRICKS.getDefaultState();
                case 2  -> Blocks.INFESTED_STONE_BRICKS.getDefaultState();
                default -> Blocks.STONE_BRICKS.getDefaultState();
            };
        };
    }

    /**
     * Adds uneven ceiling thickness using the same zone noise.
     * ~44% of ceiling area gets 1–2 extra solid layers hanging downward,
     * giving the rooms a natural, cave-like overhead rather than a flat slab.
     *
     * Called BEFORE addCeilingDetails and addLanterns so those later passes
     * overwrite any stalactite/lantern positions back to their intended blocks.
     */
    private void addCeilingDepth(StructureWorldAccess world, BlockBox chunkBox,
                                 int x1, int y1, int z1, int x2, int y2, int z2) {
        if (kind == RoomKind.CORRIDOR || kind == RoomKind.BRANCH_CORRIDOR) return;

        // Never push ceiling depth below y1+5 — preserves 4 blocks of door clearance.
        int depthFloor = Math.max(y2 - (kind == RoomKind.BOSS_ARENA ? 2 : 1), y1 + 5);

        for (int x = x1 + 1; x <= x2 - 1; x++) {
            for (int z = z1 + 1; z <= z2 - 1; z++) {
                int zone = posHash(x >> 2, 0, z >> 2);
                if (zone < 9) continue;              // 56% left unchanged
                int bottom = (zone < 14) ? y2 - 1 : y2 - 2;  // 1 or 2 extra layers
                bottom = Math.max(bottom, depthFloor);
                for (int y = y2 - 1; y >= bottom; y--)
                    place(world, chunkBox, x, y, z, caveBlock(x, y, z));
            }
        }
    }

    // ── Standard room generation ──────────────────────────────────────────────

    // Pit width for arenas / branch caps (from inner wall face to platform edge).
    private static final int ARENA_PIT_W = 2;

    private void generateStandardRoom(StructureWorldAccess world, BlockBox chunkBox, Random r) {
        int x1 = boundingBox.getMinX(), x2 = boundingBox.getMaxX();
        int y1 = boundingBox.getMinY(), y2 = boundingBox.getMaxY();
        int z1 = boundingBox.getMinZ(), z2 = boundingBox.getMaxZ();

        // Water below the entire room footprint.
        fillRect(world, chunkBox, x1, y1 - WATER_PIT_DEPTH, z1, x2, y1 - 1, z2,
                 Blocks.WATER.getDefaultState());
        enclosePitWalls(world, chunkBox, x1, y1, z1, x2, z2, WATER_PIT_DEPTH);

        // Shell: four walls + ceiling. y==y1 intentionally excluded so the interior
        // floor defaults to AIR — pit holes drop straight to water below.
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                for (int y = y1; y <= y2; y++) {
                    boolean isShell = x == x1 || x == x2 || z == z1 || z == z2 || y == y2;
                    place(world, chunkBox, x, y, z,
                          isShell ? caveBlock(x, y, z) : Blocks.AIR.getDefaultState());
                }
            }
        }

        // Uneven ceiling depth — natural cave overhead texture. Before decoration so
        // stalactites and lanterns placed later overwrite at their grid positions.
        addCeilingDepth(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Floor: only the walkway/platform area for this room type.
        placePlatformFloor(world, chunkBox, x1, y1, z1, x2, z2, r);

        // Walkways bridging the pit at each connected door (arenas / branch caps only).
        if (kind == RoomKind.ARENA || kind == RoomKind.BRANCH_CAP) {
            addConnectionWalkways(world, chunkBox, x1, y1, z1, x2, z2);
        }

        // Doorway openings.
        carveOpenings(world, chunkBox, x1, y1, z1, x2, z2);

        // Atmospheric ceiling details — before lanterns so lanterns overwrite stalactites.
        addCeilingDetails(world, chunkBox, x1, y1, z1, x2, y2, z2, r);

        // Waterlogged slab edges along the platform perimeter.
        addPitDetails(world, chunkBox, x1, y1, z1, x2, z2);

        // Decorative pillar stubs and barrels on arena platforms.
        addPlatformProps(world, chunkBox, x1, y1, z1, x2, z2, r);

        // Hanging lanterns.
        addLanterns(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Spawners on the platform (not in pits).
        if (kind == RoomKind.ARENA) {
            int pfz1 = z1 + 1 + ARENA_PIT_W;
            int pfz2 = z2 - 1 - ARENA_PIT_W;
            int midX = (x1 + x2) / 2;
            int qZ1  = pfz1 + (pfz2 - pfz1) / 4;
            int qZ2  = pfz2 - (pfz2 - pfz1) / 4;
            placeTrialSpawner(world, chunkBox, midX, y1 + 1, qZ1, "minecraft:drowned");
            placeTrialSpawner(world, chunkBox, midX, y1 + 1, qZ2, "minecraft:drowned");
        }

        // Loot chest at platform centre of branch dead-ends.
        if (kind == RoomKind.BRANCH_CAP) {
            placeContainerWithLoot(world, chunkBox, (x1 + x2) / 2, y1 + 1, (z1 + z2) / 2,
                    Blocks.CHEST.getDefaultState(), LOOT_RARE);
        }
    }

    /**
     * Returns {px1, pz1, px2, pz2} — the walkable platform/walkway bounds for this room.
     *  START          — full interior.
     *  CORRIDOR       — 3-wide central strip along Z.
     *  BRANCH_CORRIDOR— 3-wide central strip along X.
     *  ARENA/CAP      — platform inset ARENA_PIT_W from each inner wall.
     *  BOSS_ARENA     — platform inset 3 blocks from each inner wall (25×25 in a 33×33 room).
     */
    private int[] platformBounds(int x1, int z1, int x2, int z2) {
        int cx = (x1 + x2) / 2;
        int cz = (z1 + z2) / 2;
        return switch (kind) {
            case START          -> new int[]{x1+1,           z1+1,           x2-1,           z2-1          };
            case CORRIDOR       -> new int[]{cx-1,           z1+1,           cx+1,           z2-1          };
            case BRANCH_CORRIDOR-> new int[]{x1+1,           cz-1,           x2-1,           cz+1          };
            case BOSS_ARENA     -> new int[]{x1+1+3,         z1+1+3,         x2-1-3,         z2-1-3        };
            default             -> new int[]{x1+1+ARENA_PIT_W, z1+1+ARENA_PIT_W, x2-1-ARENA_PIT_W, z2-1-ARENA_PIT_W};
        };
    }

    private void placePlatformFloor(StructureWorldAccess world, BlockBox chunkBox,
                                    int x1, int y1, int z1, int x2, int z2, Random r) {
        int[] b = platformBounds(x1, z1, x2, z2);
        for (int x = b[0]; x <= b[2]; x++)
            for (int z = b[1]; z <= b[3]; z++)
                place(world, chunkBox, x, y1, z, floorBlock(r));
    }

    /**
     * Bridges the pit between each connected doorway and the platform with a
     * 3-wide stone-brick walkway, matching the door width and position.
     */
    private void addConnectionWalkways(StructureWorldAccess world, BlockBox chunkBox,
                                       int x1, int y1, int z1, int x2, int z2) {
        int cx = (x1 + x2) / 2;
        int cz = (z1 + z2) / 2;
        BlockState stone = Blocks.STONE_BRICKS.getDefaultState();

        if ((connectionMask & NORTH_BIT) != 0) {
            for (int x = cx - 1; x <= cx + 1; x++)
                for (int z = z1 + 1; z <= z1 + ARENA_PIT_W; z++)
                    place(world, chunkBox, x, y1, z, stone);
        }
        if ((connectionMask & SOUTH_BIT) != 0) {
            for (int x = cx - 1; x <= cx + 1; x++)
                for (int z = z2 - ARENA_PIT_W; z <= z2 - 1; z++)
                    place(world, chunkBox, x, y1, z, stone);
        }
        if ((connectionMask & EAST_BIT) != 0) {
            for (int z = cz - 1; z <= cz + 1; z++)
                for (int x = x2 - ARENA_PIT_W; x <= x2 - 1; x++)
                    place(world, chunkBox, x, y1, z, stone);
        }
        if ((connectionMask & WEST_BIT) != 0) {
            for (int z = cz - 1; z <= cz + 1; z++)
                for (int x = x1 + 1; x <= x1 + ARENA_PIT_W; x++)
                    place(world, chunkBox, x, y1, z, stone);
        }
    }

    // ── Atmospheric decorations ───────────────────────────────────────────────

    /** Dripstone stalactite hanging down from topY for `length` blocks. */
    private void placeStalactite(StructureWorldAccess world, BlockBox chunkBox,
                                 int x, int topY, int z, int length) {
        for (int i = 0; i < length; i++) {
            Thickness thickness;
            if (length == 1 || i == length - 1) thickness = Thickness.TIP;
            else if (i == 0)                    thickness = Thickness.BASE;
            else                                thickness = Thickness.MIDDLE;
            place(world, chunkBox, x, topY - i, z,
                  Blocks.POINTED_DRIPSTONE.getDefaultState()
                          .with(PointedDripstoneBlock.VERTICAL_DIRECTION, Direction.DOWN)
                          .with(PointedDripstoneBlock.THICKNESS, thickness));
        }
    }

    /**
     * Dripstone stalactites from the ceiling, cobwebs in ceiling corners,
     * and soul lanterns along corridor side walls.
     * Call this BEFORE addLanterns so regular lanterns take priority over stalactites.
     */
    private void addCeilingDetails(StructureWorldAccess world, BlockBox chunkBox,
                                   int x1, int y1, int z1, int x2, int y2, int z2, Random r) {
        // Stalactites on a jittered 5-block grid.
        int maxLen = Math.min(3, (y2 - 1) - (y1 + 2));  // never hang too close to the floor
        if (maxLen >= 1) {
            for (int gx = x1 + 2; gx <= x2 - 2; gx += 5) {
                for (int gz = z1 + 2; gz <= z2 - 2; gz += 5) {
                    int jx = gx + r.nextInt(3) - 1;
                    int jz = gz + r.nextInt(3) - 1;
                    if (jx <= x1 || jx >= x2 || jz <= z1 || jz >= z2) continue;
                    if (r.nextFloat() < 0.28f) {
                        int len = 1 + r.nextInt(maxLen);
                        placeStalactite(world, chunkBox, jx, y2 - 1, jz, len);
                    }
                }
            }
        }

        // Cobwebs clustered in ceiling corners.
        int[][] corners = {
            {x1+1, z1+1}, {x1+1, z1+2}, {x1+2, z1+1},
            {x2-1, z1+1}, {x2-1, z1+2}, {x2-2, z1+1},
            {x1+1, z2-1}, {x1+1, z2-2}, {x1+2, z2-1},
            {x2-1, z2-1}, {x2-1, z2-2}, {x2-2, z2-1}
        };
        for (int[] c : corners) {
            if (r.nextFloat() < 0.55f)
                place(world, chunkBox, c[0], y2 - 1, c[1], Blocks.COBWEB.getDefaultState());
        }

        // Soul lanterns hanging near side walls of corridors.
        BlockState chain       = Blocks.CHAIN.getDefaultState();
        BlockState soulLantern = Blocks.SOUL_LANTERN.getDefaultState()
                                         .with(LanternBlock.HANGING, true);
        if (kind == RoomKind.CORRIDOR) {
            for (int z = z1 + 4; z <= z2 - 2; z += 8) {
                place(world, chunkBox, x1 + 1, y2 - 1, z, chain);
                place(world, chunkBox, x1 + 1, y2 - 2, z, soulLantern);
                place(world, chunkBox, x2 - 1, y2 - 1, z, chain);
                place(world, chunkBox, x2 - 1, y2 - 2, z, soulLantern);
            }
        } else if (kind == RoomKind.BRANCH_CORRIDOR) {
            for (int x = x1 + 4; x <= x2 - 2; x += 8) {
                place(world, chunkBox, x, y2 - 1, z1 + 1, chain);
                place(world, chunkBox, x, y2 - 2, z1 + 1, soulLantern);
                place(world, chunkBox, x, y2 - 1, z2 - 1, chain);
                place(world, chunkBox, x, y2 - 2, z2 - 1, soulLantern);
            }
        }
    }

    /**
     * Waterlogged stone-brick slabs at the platform perimeter (the y1-level cells
     * immediately adjacent to the platform edge, sitting in the open water pit).
     * Only placed for rooms with discrete pit + platform layouts.
     */
    private void addPitDetails(StructureWorldAccess world, BlockBox chunkBox,
                               int x1, int y1, int z1, int x2, int z2) {
        if (kind != RoomKind.ARENA && kind != RoomKind.BRANCH_CAP
                && kind != RoomKind.BOSS_ARENA) return;

        int[] b = platformBounds(x1, z1, x2, z2);
        int px1 = b[0], pz1 = b[1], px2 = b[2], pz2 = b[3];

        BlockState wetSlab = Blocks.STONE_BRICK_SLAB.getDefaultState()
                .with(SlabBlock.TYPE, SlabType.BOTTOM)
                .with(Properties.WATERLOGGED, true);

        for (int x = px1; x <= px2; x++) {
            place(world, chunkBox, x, y1, pz1 - 1, wetSlab);
            place(world, chunkBox, x, y1, pz2 + 1, wetSlab);
        }
        for (int z = pz1; z <= pz2; z++) {
            place(world, chunkBox, px1 - 1, y1, z, wetSlab);
            place(world, chunkBox, px2 + 1, y1, z, wetSlab);
        }
    }

    /**
     * Decorative 2-tall stone-brick pillar stubs at the four inner corners of
     * arena platforms, each optionally paired with a barrel.
     */
    private void addPlatformProps(StructureWorldAccess world, BlockBox chunkBox,
                                  int x1, int y1, int z1, int x2, int z2, Random r) {
        if (kind != RoomKind.ARENA && kind != RoomKind.BRANCH_CAP) return;

        int[] b = platformBounds(x1, z1, x2, z2);
        int px1 = b[0], pz1 = b[1], px2 = b[2], pz2 = b[3];
        int midX = (x1 + x2) / 2;

        int[][] pillarCorners = {
            {px1 + 2, pz1 + 2},
            {px2 - 2, pz1 + 2},
            {px1 + 2, pz2 - 2},
            {px2 - 2, pz2 - 2}
        };

        BlockState pillarBlock = Blocks.STONE_BRICKS.getDefaultState();
        for (int[] c : pillarCorners) {
            int px = c[0], pz = c[1];
            place(world, chunkBox, px, y1 + 1, pz, pillarBlock);
            place(world, chunkBox, px, y1 + 2, pz, pillarBlock);

            if (r.nextFloat() < 0.50f) {
                int bx = px + (px < midX ? 1 : -1);
                placeContainerWithLoot(world, chunkBox, bx, y1 + 1, pz,
                        Blocks.BARREL.getDefaultState(), LOOT_SUPPLY);
            }
        }
    }

    // ── Door openings ─────────────────────────────────────────────────────────

    /**
     * Carves a 3-wide × 4-high archway through each wall indicated by connectionMask.
     * Openings are centred on the midpoint of each face.
     */
    private void carveOpenings(StructureWorldAccess world, BlockBox chunkBox,
                               int x1, int y1, int z1, int x2, int z2) {
        int midX = (x1 + x2) / 2;
        int midZ = (z1 + z2) / 2;
        BlockState air = Blocks.AIR.getDefaultState();

        if ((connectionMask & NORTH_BIT) != 0) {
            for (int x = midX - 1; x <= midX + 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z1, air);
        }
        if ((connectionMask & SOUTH_BIT) != 0) {
            for (int x = midX - 1; x <= midX + 1; x++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x, y, z2, air);
        }
        if ((connectionMask & EAST_BIT) != 0) {
            for (int z = midZ - 1; z <= midZ + 1; z++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x2, y, z, air);
        }
        if ((connectionMask & WEST_BIT) != 0) {
            for (int z = midZ - 1; z <= midZ + 1; z++)
                for (int y = y1 + 1; y <= y1 + 5; y++)
                    place(world, chunkBox, x1, y, z, air);
        }
    }

    // ── Lanterns ──────────────────────────────────────────────────────────────

    /** Hanging chain + lantern pairs every 6 blocks across the ceiling. */
    private void addLanterns(StructureWorldAccess world, BlockBox chunkBox,
                             int x1, int y1, int z1, int x2, int y2, int z2) {
        BlockState chain = Blocks.CHAIN.getDefaultState();
        // TODO: verify LanternBlock.HANGING property name in Yarn 1.21.1
        BlockState lantern = Blocks.LANTERN.getDefaultState()
                .with(LanternBlock.HANGING, true);
        Random random = Random.create();

        for (int x = x1 + 3; x <= x2 - 2; x += 6) {

            for (int z = z1 + 3; z <= z2 - 2; z += 6) {
                if(random.nextInt(4) == 0) {
                    place(world, chunkBox, x, y2 - 1, z, chain);
                    place(world, chunkBox, x, y2 - 2, z, lantern);
                }
            }
        }
    }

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
            nbt.put("normal_config",  buildTrialConfig(entityIds, new String[]{LOOT_NORMAL},  1, 2f, 2f, 0f, 0f));
            nbt.put("ominous_config", buildTrialConfig(entityIds, new String[]{LOOT_OMINOUS}, 1, 4f, 2f, 0f, 0f));
            tsBE.readNbt(nbt, world.getRegistryManager());
        }
    }

    // ── Boss arena ────────────────────────────────────────────────────────────

    /**
     * Boss arena layout (top-down, inner face of walls shown):
     *
     *   [ pit 3w ][ platform 25w ][ pit 3w ]   (same on both axes, 33×33 room)
     *
     * The platform is at minY (floor level, not elevated).
     * Pits are open holes into the WATER_PIT_DEPTH water below — no raised water fills.
     * A 3-wide walkway bridges the north pit from the entry door to the platform.
     * Four dispenser cannon placeholders are mounted high on each side wall.
     */
    private void generateBossArena(StructureWorldAccess world, BlockBox chunkBox, Random r) {
        int x1 = boundingBox.getMinX(), x2 = boundingBox.getMaxX();
        int y1 = boundingBox.getMinY(), y2 = boundingBox.getMaxY();
        int z1 = boundingBox.getMinZ(), z2 = boundingBox.getMaxZ();
        int cx = (x1 + x2) / 2;
        int cz = (z1 + z2) / 2;

        // Pit depth below the entire arena footprint.
        fillRect(world, chunkBox, x1, y1 - WATER_PIT_DEPTH, z1, x2, y1 - 1, z2,
                 Blocks.WATER.getDefaultState());
        enclosePitWalls(world, chunkBox, x1, y1, z1, x2, z2, WATER_PIT_DEPTH);
        // Outer shell: four walls and ceiling; y1 interior row stays AIR (pits).
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                for (int y = y1; y <= y2; y++) {
                    boolean isOuter = x == x1 || x == x2 || z == z1 || z == z2 || y == y2;
                    place(world, chunkBox, x, y, z,
                          isOuter ? caveBlock(x, y, z) : Blocks.AIR.getDefaultState());
                }
            }
        }

        // Uneven ceiling depth — up to 2 extra layers in the tall boss room.
        addCeilingDepth(world, chunkBox, x1, y1, z1, x2, y2, z2);

        // Pits are 3 blocks wide on each side; platform fills the rest at y1.
        // Interior width = 31 (33 − 2 walls). Platform = 31 − 2×3 = 25, platHalf = 12.
        int pitW    = 3;
        int platHalf = 12;
        int platY   = y1;

        // Platform floor: 25×25 centred in the room.
        for (int x = cx - platHalf; x <= cx + platHalf; x++)
            for (int z = cz - platHalf; z <= cz + platHalf; z++)
                place(world, chunkBox, x, platY, z, floorBlock(r));

        // Walkway from each connected entry face to the platform edge.
        BlockState walkStone = Blocks.STONE_BRICKS.getDefaultState();
        if ((connectionMask & NORTH_BIT) != 0)
            for (int x = cx - 1; x <= cx + 1; x++)
                for (int z = z1 + 1; z <= z1 + pitW; z++)
                    place(world, chunkBox, x, platY, z, walkStone);
        if ((connectionMask & SOUTH_BIT) != 0)
            for (int x = cx - 1; x <= cx + 1; x++)
                for (int z = z2 - pitW; z <= z2 - 1; z++)
                    place(world, chunkBox, x, platY, z, walkStone);
        if ((connectionMask & EAST_BIT) != 0)
            for (int z = cz - 1; z <= cz + 1; z++)
                for (int x = x2 - pitW; x <= x2 - 1; x++)
                    place(world, chunkBox, x, platY, z, walkStone);
        if ((connectionMask & WEST_BIT) != 0)
            for (int z = cz - 1; z <= cz + 1; z++)
                for (int x = x1 + 1; x <= x1 + pitW; x++)
                    place(world, chunkBox, x, platY, z, walkStone);

        // Cannon placeholders — one on each side wall, high up.
        // TODO: replace DISPENSER with custom cannon block once that system exists.
        int cannonY = y2 - 4;
        placeCannonNiche(world, chunkBox, cx, cannonY, z1, Direction.SOUTH, r);
        placeCannonNiche(world, chunkBox, cx, cannonY, z2, Direction.NORTH, r);
        placeCannonNiche(world, chunkBox, x2, cannonY, cz, Direction.WEST,  r);
        placeCannonNiche(world, chunkBox, x1, cannonY, cz, Direction.EAST,  r);

        // Dripstone stalactites and cobwebs — placed before sea lanterns so
        // sea lanterns overwrite stalactite bases at shared grid positions.
        addCeilingDetails(world, chunkBox, x1, y1, z1, x2, y2, z2, r);

        // Sea-lantern ceiling grid.
        for (int x = x1 + 3; x <= x2 - 2; x += 5)
            for (int z = z1 + 3; z <= z2 - 2; z += 5)
                place(world, chunkBox, x, y2 - 1, z, Blocks.SEA_LANTERN.getDefaultState());

        // Waterlogged slab edges along the boss platform perimeter.
        addPitDetails(world, chunkBox, x1, y1, z1, x2, z2);

        // Boss trial spawner at platform centre — 50/50 pool until hydra mob exists.
        placeBossTrialSpawner(world, chunkBox, cx, y1 + 1, cz,
                "decilib:hydra");

        // Entry archway — direction-aware via connectionMask.
        carveOpenings(world, chunkBox, x1, y1, z1, x2, z2);
    }

    /**
     * Carves a 3-wide × 4-high niche in the wall at (wx, wy, wz) and places a
     * DISPENSER cannon placeholder facing inward.
     */
    private void placeCannonNiche(StructureWorldAccess world, BlockBox chunkBox,
                                  int wx, int wy, int wz, Direction facingIn, Random r) {
        BlockState air = Blocks.AIR.getDefaultState();
        // TODO: verify DispenserBlock.FACING property name in Yarn 1.21.1
        BlockState cannon = Blocks.DISPENSER.getDefaultState()
                .with(DispenserBlock.FACING, facingIn);

        // Carve a 3-wide × 4-high recess in the wall one block deep.
        for (int dy = -3; dy <= 0; dy++) {
            for (int t = -1; t <= 1; t++) {
                // Determine the "side" axis based on which wall this cannon is on.
                if (wz == boundingBox.getMinZ() || wz == boundingBox.getMaxZ()) {
                    place(world, chunkBox, wx + t, wy + dy, wz, air);
                } else {
                    place(world, chunkBox, wx, wy + dy, wz + t, air);
                }
            }
        }

        // Place the cannon at the centre of the niche.
        place(world, chunkBox, wx, wy, wz, cannon);
    }
}
