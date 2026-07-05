package com.cleannrooster.guardians.worldgen.structure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.HeightContext;
import net.minecraft.world.gen.heightprovider.HeightProvider;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import net.minecraft.world.Heightmap;

import com.cleannrooster.guardians.TrialGuardians;
import com.cleannrooster.guardians.registry.ModStructureTypes;
import com.cleannrooster.guardians.worldgen.piece.EntranceShaftPiece;
import com.cleannrooster.guardians.worldgen.piece.HydraLairPiece;
import com.cleannrooster.guardians.worldgen.piece.HydraLairPiece.PaletteKind;
import com.cleannrooster.guardians.worldgen.piece.HydraLairPiece.RoomKind;

/**
 * Fully procedural Hydra Lair dungeon.
 *
 * Main spine travels in +Z: START → [CORRIDOR → ARENA (± branch)] × N → CORRIDOR → BOSS_ARENA
 *
 * Each arena may spawn a ±X side branch (BRANCH_CORRIDOR → BRANCH_CAP).
 * Each cap may further spawn a ±Z sub-branch (CORRIDOR → BRANCH_CAP), creating
 * an L/T-shaped network rather than simple spurs.
 *
 * Overlap prevention: branches are built as a BranchNode tree first, then
 * sorted by chain length (longest first) and placed with AABB overlap checking.
 */
public class HydraLairStructure extends Structure {

    // ── Room / corridor dimensions ────────────────────────────────────────────

    private static final int START_W = 15, START_H = 7, START_D = 13;
    private static final int CORR_W  = 9,  CORR_H  = 7;
    private static final int ARENA_H = 8;
    private static final int BRANCH_CORR_W = 9, BRANCH_CORR_H = 7;
    private static final int BRANCH_CAP_W  = 13, BRANCH_CAP_H = 7, BRANCH_CAP_D = 13;
    private static final int BOSS_W  = 33, BOSS_H  = 16, BOSS_D  = 33;

    // ── Connection mask shorthands ────────────────────────────────────────────

    private static final int NORTH = HydraLairPiece.NORTH_BIT;
    private static final int SOUTH = HydraLairPiece.SOUTH_BIT;
    private static final int EAST  = HydraLairPiece.EAST_BIT;
    private static final int WEST  = HydraLairPiece.WEST_BIT;

    // ── Codec ─────────────────────────────────────────────────────────────────

    public static final MapCodec<HydraLairStructure> CODEC =
            RecordCodecBuilder.mapCodec(builder -> builder.group(
                    Structure.configCodecBuilder(builder),
                    HeightProvider.CODEC
                            .fieldOf("start_height")
                            .forGetter(s -> s.startHeight),
                    Codec.intRange(1, 8)
                            .optionalFieldOf("arena_count_min", 2)
                            .forGetter(s -> s.arenaCountMin),
                    Codec.intRange(1, 8)
                            .optionalFieldOf("arena_count_max", 4)
                            .forGetter(s -> s.arenaCountMax),
                    Codec.FLOAT
                            .optionalFieldOf("branch_chance", 0.65f)
                            .forGetter(s -> s.branchChance)
            ).apply(builder, HydraLairStructure::new));

    // ── Fields ────────────────────────────────────────────────────────────────

    private final HeightProvider startHeight;
    private final int arenaCountMin;
    private final int arenaCountMax;
    private final float branchChance;

    public HydraLairStructure(
            Structure.Config config,
            HeightProvider startHeight,
            int arenaCountMin,
            int arenaCountMax,
            float branchChance
    ) {
        super(config);
        this.startHeight    = startHeight;
        this.arenaCountMin  = arenaCountMin;
        this.arenaCountMax  = arenaCountMax;
        this.branchChance   = branchChance;
    }

    // ── Structure.getStructurePosition ───────────────────────────────────────

    @Override
    public Optional<StructurePosition> getStructurePosition(Structure.Context context) {
        HeightContext heightCtx = new HeightContext(
                context.chunkGenerator(),
                context.world()
        );
        int startY = startHeight.get(context.random(), heightCtx);
        ChunkPos chunk = context.chunkPos();
        BlockPos origin = new BlockPos(chunk.getStartX(), startY, chunk.getStartZ());

        int shaftX = origin.getX();
        int shaftZ = origin.getZ() + START_D / 2;

        return Optional.of(new StructurePosition(origin, collector -> {
            List<HydraLairPiece> pieces = buildPieces(origin, context.random());
            if (pieces.isEmpty()) return;

            int shaftSurfaceY;
            try {
                shaftSurfaceY = context.chunkGenerator().getHeight(
                        shaftX, shaftZ, Heightmap.Type.WORLD_SURFACE_WG, context.world(), context.noiseConfig());
            } catch (Exception e) {
                TrialGuardians.LOGGER.error("[TrialGuardians] HydraLairStructure shaft height check failed", e);
                return;
            }
            EntranceShaftPiece shaft = new EntranceShaftPiece(
                    EntranceShaftPiece.DungeonKind.HYDRA, shaftX, shaftZ, startY, shaftSurfaceY);

            for (HydraLairPiece piece : pieces) {
                collector.addPiece(piece);
            }
            collector.addPiece(shaft);
        }));
    }

    @Override
    public StructureType<?> getType() {
        return ModStructureTypes.HYDRA;
    }

    // ── Branch node tree ──────────────────────────────────────────────────────

    private static final class BranchNode {
        final BlockBox  box;
        final RoomKind  kind;
        final Direction facing;
        final int       mask;
        final long      seed;
        BranchNode      child;

        BranchNode(BlockBox box, RoomKind kind, Direction facing, int mask, long seed) {
            this.box    = box;
            this.kind   = kind;
            this.facing = facing;
            this.mask   = mask;
            this.seed   = seed;
        }

        int chainLen() { return 1 + (child == null ? 0 : child.chainLen()); }
    }

    // ── Layout generation ─────────────────────────────────────────────────────

    private static PaletteKind choosePalette(Random random) {
        int r = random.nextInt(4);
        if (r == 0) return PaletteKind.DEEP;
        if (r == 1) return PaletteKind.ANCIENT;
        return PaletteKind.STANDARD;
    }

    private List<HydraLairPiece> buildPieces(BlockPos origin, Random random) {
        List<HydraLairPiece> pieces   = new ArrayList<>();
        List<BlockBox>       reserved = new ArrayList<>();
        List<BranchNode>     roots    = new ArrayList<>();

        int cx    = origin.getX();
        int baseY = origin.getY();
        int cz    = origin.getZ();
        long[] seed = { random.nextLong() };
        PaletteKind palette = choosePalette(random);
        Direction dir = Direction.SOUTH;

        // ── 1. Start room ─────────────────────────────────────────────────────
        BlockBox startBox = box(cx - START_W / 2, baseY, cz, START_W, START_H, START_D);
        pieces.add(new HydraLairPiece(RoomKind.START, startBox, dir, seed[0]++, fwdBit(dir), palette));
        reserved.add(startBox);
        int[] fc = faceCenter(startBox, dir);
        cx = fc[0]; cz = fc[1];

        // ── 2. Arena sequence ─────────────────────────────────────────────────
        int arenaCount = arenaCountMin + random.nextInt(arenaCountMax - arenaCountMin + 1);
        boolean lastBranchLeft = false;

        for (int i = 0; i < arenaCount; i++) {

            int corrLen = 10 + random.nextInt(9);
            RoomKind corrKind = isZAxis(dir) ? RoomKind.CORRIDOR : RoomKind.BRANCH_CORRIDOR;
            BlockBox corrBox = forwardBox(cx, baseY, cz, dir, CORR_W, CORR_H, corrLen);
            pieces.add(new HydraLairPiece(corrKind, corrBox, dir, seed[0]++,
                    backBit(dir) | fwdBit(dir), palette));
            reserved.add(corrBox);
            fc = faceCenter(corrBox, dir);
            cx = fc[0]; cz = fc[1];

            // Possibly turn at this arena (1/3 chance each way)
            int roll = random.nextInt(3);
            Direction outDir = roll == 1 ? left(dir) : roll == 2 ? right(dir) : dir;

            // Square arenas work for straight, left, or right turns
            int arenaSize = 17 + random.nextInt(9);

            boolean hasBranch = outDir == dir && random.nextFloat() < branchChance;
            boolean branchLeft = !lastBranchLeft;
            if (hasBranch) lastBranchLeft = branchLeft;

            int arenaMask = backBit(dir) | fwdBit(outDir)
                    | (hasBranch ? (branchLeft ? leftBit(dir) : rightBit(dir)) : 0);

            BlockBox arenaBox = forwardBox(cx, baseY, cz, dir, arenaSize, ARENA_H, arenaSize);
            pieces.add(new HydraLairPiece(RoomKind.ARENA, arenaBox, dir, seed[0]++, arenaMask, palette));
            reserved.add(arenaBox);

            if (hasBranch) {
                Direction branchDir = branchLeft ? left(dir) : right(dir);
                int[] bfc = faceCenter(arenaBox, branchDir);
                roots.add(buildBranchTree(baseY, branchDir, bfc[0], bfc[1], seed, random));
            }

            fc = faceCenter(arenaBox, outDir);
            cx = fc[0]; cz = fc[1];
            dir = outDir;
        }

        // ── 3. Final corridor before boss ─────────────────────────────────────
        int finalCorrLen = 10 + random.nextInt(7);
        RoomKind finalCorrKind = isZAxis(dir) ? RoomKind.CORRIDOR : RoomKind.BRANCH_CORRIDOR;
        BlockBox finalCorrBox = forwardBox(cx, baseY, cz, dir, CORR_W, CORR_H, finalCorrLen);
        pieces.add(new HydraLairPiece(finalCorrKind, finalCorrBox, dir, seed[0]++,
                backBit(dir) | fwdBit(dir), palette));
        reserved.add(finalCorrBox);
        fc = faceCenter(finalCorrBox, dir);
        cx = fc[0]; cz = fc[1];

        // ── 4. Boss arena ─────────────────────────────────────────────────────
        BlockBox bossBox = forwardBox(cx, baseY, cz, dir, BOSS_W, BOSS_H, BOSS_D);
        pieces.add(new HydraLairPiece(RoomKind.BOSS_ARENA, bossBox, dir, seed[0], backBit(dir), palette));
        reserved.add(bossBox);

        // ── Phase 2: place branches longest-first with overlap checking ───────
        roots.sort(Comparator.comparingInt(BranchNode::chainLen).reversed());
        for (BranchNode root : roots) {
            placeChain(pieces, reserved, root, palette);
        }

        return pieces;
    }

    /**
     * Builds a branch tree off a face of a room.
     * branchDir is the direction the branch travels; (bcx, bcz) is the face-center
     * entry point (first block past the room face in branchDir).
     */
    private BranchNode buildBranchTree(int baseY, Direction branchDir,
                                       int bcx, int bcz,
                                       long[] seed, Random random) {
        int branchLen = 12 + random.nextInt(9);

        BlockBox corrBox = forwardBox(bcx, baseY, bcz, branchDir,
                                      BRANCH_CORR_W, BRANCH_CORR_H, branchLen);
        int[] capEntry = faceCenter(corrBox, branchDir);

        boolean hasSubBranch = random.nextFloat() < 0.55f;
        Direction subDir = hasSubBranch
                ? (random.nextBoolean() ? left(branchDir) : right(branchDir))
                : null;

        int capMask = backBit(branchDir) | (subDir != null ? fwdBit(subDir) : 0);

        BlockBox capBox = forwardBox(capEntry[0], baseY, capEntry[1], branchDir,
                                      BRANCH_CAP_W, BRANCH_CAP_H, BRANCH_CAP_D);

        RoomKind corrKind = isZAxis(branchDir) ? RoomKind.CORRIDOR : RoomKind.BRANCH_CORRIDOR;
        BranchNode corrNode = new BranchNode(corrBox, corrKind,            branchDir,
                                              backBit(branchDir) | fwdBit(branchDir), seed[0]++);
        BranchNode capNode  = new BranchNode(capBox,  RoomKind.BRANCH_CAP, branchDir,
                                              capMask, seed[0]++);
        corrNode.child = capNode;

        if (subDir != null) {
            int zLen = 8 + random.nextInt(7);
            int[] subEntry = faceCenter(capBox, subDir);
            BlockBox zCorrBox = forwardBox(subEntry[0], baseY, subEntry[1], subDir,
                                            BRANCH_CORR_W, BRANCH_CORR_H, zLen);
            int[] zCapEntry = faceCenter(zCorrBox, subDir);
            BlockBox zCapBox = forwardBox(zCapEntry[0], baseY, zCapEntry[1], subDir,
                                           BRANCH_CAP_W, BRANCH_CAP_H, BRANCH_CAP_D);

            RoomKind zCorrKind = isZAxis(subDir) ? RoomKind.CORRIDOR : RoomKind.BRANCH_CORRIDOR;
            BranchNode zCorrNode = new BranchNode(zCorrBox, zCorrKind,            subDir,
                                                   backBit(subDir) | fwdBit(subDir), seed[0]++);
            BranchNode zCapNode  = new BranchNode(zCapBox,  RoomKind.BRANCH_CAP,   subDir,
                                                   backBit(subDir), seed[0]++);
            zCorrNode.child = zCapNode;
            capNode.child   = zCorrNode;
        }

        return corrNode;
    }

    // ── Direction helpers ─────────────────────────────────────────────────────

    private static boolean isZAxis(Direction dir) {
        return dir == Direction.NORTH || dir == Direction.SOUTH;
    }

    private static Direction left(Direction dir) {
        return switch (dir) {
            case SOUTH -> Direction.EAST;  case EAST  -> Direction.NORTH;
            case NORTH -> Direction.WEST;  case WEST  -> Direction.SOUTH;
            default    -> dir;
        };
    }

    private static Direction right(Direction dir) {
        return switch (dir) {
            case SOUTH -> Direction.WEST;  case WEST  -> Direction.NORTH;
            case NORTH -> Direction.EAST;  case EAST  -> Direction.SOUTH;
            default    -> dir;
        };
    }

    private static int fwdBit(Direction dir) {
        return switch (dir) {
            case NORTH -> NORTH; case SOUTH -> SOUTH;
            case EAST  -> EAST;  case WEST  -> WEST;
            default    -> 0;
        };
    }

    private static int backBit(Direction dir)  { return fwdBit(dir.getOpposite()); }
    private static int leftBit(Direction dir)  { return fwdBit(left(dir));  }
    private static int rightBit(Direction dir) { return fwdBit(right(dir)); }

    /**
     * Box extending {@code fwdD} blocks forward from (cx, cz) in direction {@code dir},
     * centred {@code perpW/2} blocks on the perpendicular axis.
     */
    private static BlockBox forwardBox(int cx, int cy, int cz, Direction dir,
                                       int perpW, int h, int fwdD) {
        int hw = perpW / 2;
        return switch (dir) {
            case SOUTH -> box(cx - hw,    cy, cz,        perpW, h, fwdD);
            case NORTH -> box(cx - hw,    cy, cz - fwdD, perpW, h, fwdD);
            case EAST  -> box(cx,         cy, cz - hw,   fwdD,  h, perpW);
            case WEST  -> box(cx - fwdD,  cy, cz - hw,   fwdD,  h, perpW);
            default    -> throw new IllegalArgumentException("Bad dir: " + dir);
        };
    }

    /**
     * Returns the centre of the given face of {@code box}, positioned one block
     * past the face (i.e., the first block of the next room placed in that direction).
     */
    private static int[] faceCenter(BlockBox box, Direction face) {
        int cx = (box.getMinX() + box.getMaxX()) / 2;
        int cz = (box.getMinZ() + box.getMaxZ()) / 2;
        return switch (face) {
            case NORTH -> new int[]{cx, box.getMinZ()};
            case SOUTH -> new int[]{cx, box.getMaxZ() + 1};
            case EAST  -> new int[]{box.getMaxX() + 1, cz};
            case WEST  -> new int[]{box.getMinX(), cz};
            default    -> throw new IllegalArgumentException("Bad face: " + face);
        };
    }

    // ── Overlap-checked placement ─────────────────────────────────────────────

    private void placeChain(List<HydraLairPiece> pieces,
                            List<BlockBox> reserved, BranchNode node, PaletteKind palette) {
        if (node == null) return;
        if (overlapsAny(reserved, node.box)) return;
        pieces.add(new HydraLairPiece(node.kind, node.box, node.facing, node.seed, node.mask, palette));
        reserved.add(node.box);
        placeChain(pieces, reserved, node.child, palette);
    }

    private static boolean overlapsAny(List<BlockBox> reserved, BlockBox box) {
        for (BlockBox r : reserved) {
            if (overlaps(r, box)) return true;
        }
        return false;
    }

    private static boolean overlaps(BlockBox a, BlockBox b) {
        return a.getMinX() < b.getMaxX() && a.getMaxX() > b.getMinX()
            && a.getMinY() < b.getMaxY() && a.getMaxY() > b.getMinY()
            && a.getMinZ() < b.getMaxZ() && a.getMaxZ() > b.getMinZ();
    }

    private static BlockBox box(int minX, int minY, int minZ,
                                int width, int height, int depth) {
        return new BlockBox(minX, minY, minZ,
                            minX + width - 1,
                            minY + height - 1,
                            minZ + depth - 1);
    }
}
