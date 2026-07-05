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
import com.cleannrooster.guardians.worldgen.piece.PhoenixForgePiece;
import com.cleannrooster.guardians.worldgen.piece.PhoenixForgePiece.PaletteKind;
import com.cleannrooster.guardians.worldgen.piece.PhoenixForgePiece.RoomKind;

/**
 * Procedural Forge of the Phoenix dungeon structure.
 *
 * Main spine travels in +Z: START → [HALL → CROSS_ROOM (± SIDE_HALL → SIDE_FORGE)] × N → HALL → BOSS_FORGE
 *
 * Each cross-room may spawn ±X side branches (SIDE_HALL → SIDE_FORGE).
 * Each side forge may further spawn a ±Z sub-branch (HALL → SIDE_FORGE), creating
 * an L/T-shaped network rather than simple spurs.
 *
 * Overlap prevention: branches are built as a BranchNode tree first, then
 * sorted by chain length (longest first) and placed with AABB overlap checking.
 */
public class PhoenixStructure extends Structure {

    // ── Room / hall dimensions ────────────────────────────────────────────────

    private static final int START_W = 13, START_H = 7,  START_D = 11;
    private static final int HALL_W  = 7,  HALL_H  = 7;
    private static final int CROSS_W = 19, CROSS_H = 8,  CROSS_D = 19;
    private static final int SIDE_HALL_H = 7, SIDE_HALL_DEPTH = 7;
    private static final int SIDE_FORGE_W = 15, SIDE_FORGE_H = 7, SIDE_FORGE_D = 15;
    private static final int BOSS_W  = 33, BOSS_H  = 14, BOSS_D  = 33;

    // ── Connection mask shorthands ────────────────────────────────────────────

    private static final int NORTH = PhoenixForgePiece.NORTH_BIT;
    private static final int SOUTH = PhoenixForgePiece.SOUTH_BIT;
    private static final int EAST  = PhoenixForgePiece.EAST_BIT;
    private static final int WEST  = PhoenixForgePiece.WEST_BIT;

    // ── Codec ─────────────────────────────────────────────────────────────────

    public static final MapCodec<PhoenixStructure> CODEC =
            RecordCodecBuilder.mapCodec(builder -> builder.group(
                    Structure.configCodecBuilder(builder),
                    HeightProvider.CODEC
                            .fieldOf("start_height")
                            .forGetter(s -> s.startHeight),
                    Codec.intRange(1, 6)
                            .optionalFieldOf("cross_count_min", 1)
                            .forGetter(s -> s.crossCountMin),
                    Codec.intRange(1, 6)
                            .optionalFieldOf("cross_count_max", 3)
                            .forGetter(s -> s.crossCountMax),
                    Codec.FLOAT
                            .optionalFieldOf("side_branch_chance", 0.75f)
                            .forGetter(s -> s.sideBranchChance)
            ).apply(builder, PhoenixStructure::new));

    // ── Fields ────────────────────────────────────────────────────────────────

    private final HeightProvider startHeight;
    private final int crossCountMin;
    private final int crossCountMax;
    private final float sideBranchChance;

    public PhoenixStructure(
            Structure.Config config,
            HeightProvider startHeight,
            int crossCountMin,
            int crossCountMax,
            float sideBranchChance
    ) {
        super(config);
        this.startHeight      = startHeight;
        this.crossCountMin    = crossCountMin;
        this.crossCountMax    = crossCountMax;
        this.sideBranchChance = sideBranchChance;
    }

    // ── Structure.getStructurePosition ───────────────────────────────────────

    @Override
    public Optional<StructurePosition> getStructurePosition(Structure.Context context) {
        HeightContext heightCtx = new HeightContext(
                context.chunkGenerator(), context.world());
        int startY = startHeight.get(context.random(), heightCtx);
        ChunkPos chunk = context.chunkPos();
        BlockPos origin = new BlockPos(chunk.getStartX(), startY, chunk.getStartZ());

        int shaftX = origin.getX();
        int shaftZ = origin.getZ() + START_D / 2;

        return Optional.of(new StructurePosition(origin, collector -> {
            List<PhoenixForgePiece> pieces = buildPieces(origin, context.random());
            if (pieces.isEmpty()) return;

            int shaftSurfaceY;
            try {
                shaftSurfaceY = context.chunkGenerator().getHeight(
                        shaftX, shaftZ, Heightmap.Type.WORLD_SURFACE_WG, context.world(), context.noiseConfig());
            } catch (Exception e) {
                TrialGuardians.LOGGER.error("[TrialGuardians] PhoenixStructure shaft height check failed", e);
                return;
            }
            EntranceShaftPiece shaft = new EntranceShaftPiece(
                    EntranceShaftPiece.DungeonKind.PHOENIX, shaftX, shaftZ, startY, shaftSurfaceY);

            for (PhoenixForgePiece piece : pieces) {
                collector.addPiece(piece);
            }
            collector.addPiece(shaft);
        }));
    }

    @Override
    public StructureType<?> getType() {
        return ModStructureTypes.PHOENIX;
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
        if (r == 0) return PaletteKind.CORRUPTED;
        if (r == 1) return PaletteKind.ANCIENT;
        return PaletteKind.STANDARD;
    }

    private List<PhoenixForgePiece> buildPieces(BlockPos origin, Random random) {
        List<PhoenixForgePiece> pieces   = new ArrayList<>();
        List<BlockBox>          reserved = new ArrayList<>();
        List<BranchNode>        roots    = new ArrayList<>();

        int cx    = origin.getX();
        int baseY = origin.getY();
        int cz    = origin.getZ();
        long[] seed = { random.nextLong() };
        PaletteKind palette = choosePalette(random);
        Direction dir = Direction.SOUTH;

        // ── 1. Start room ─────────────────────────────────────────────────────
        BlockBox startBox = box(cx - START_W / 2, baseY, cz, START_W, START_H, START_D);
        pieces.add(new PhoenixForgePiece(RoomKind.START, startBox, dir, seed[0]++, fwdBit(dir), palette));
        reserved.add(startBox);
        int[] fc = faceCenter(startBox, dir);
        cx = fc[0]; cz = fc[1];

        // ── 2. Cross-room sequence ─────────────────────────────────────────────
        int crossCount = crossCountMin + random.nextInt(crossCountMax - crossCountMin + 1);

        for (int i = 0; i < crossCount; i++) {

            int hallLen = 8 + random.nextInt(7);
            RoomKind hallKind = isZAxis(dir) ? RoomKind.HALL : RoomKind.SIDE_HALL;
            BlockBox hallBox = forwardBox(cx, baseY, cz, dir, HALL_W, HALL_H, hallLen);
            pieces.add(new PhoenixForgePiece(hallKind, hallBox, dir, seed[0]++,
                    backBit(dir) | fwdBit(dir), palette));
            reserved.add(hallBox);
            fc = faceCenter(hallBox, dir);
            cx = fc[0]; cz = fc[1];

            // Possibly turn at the cross-room
            int roll = random.nextInt(3);
            Direction outDir = roll == 1 ? left(dir) : roll == 2 ? right(dir) : dir;

            boolean sideLeft  = outDir == dir && random.nextFloat() < sideBranchChance;
            boolean sideRight = outDir == dir && random.nextFloat() < sideBranchChance;

            int crossMask = backBit(dir) | fwdBit(outDir)
                    | (sideLeft  ? leftBit(dir)  : 0)
                    | (sideRight ? rightBit(dir) : 0);

            BlockBox crossBox = forwardBox(cx, baseY, cz, dir, CROSS_W, CROSS_H, CROSS_D);
            pieces.add(new PhoenixForgePiece(RoomKind.CROSS_ROOM, crossBox, dir, seed[0]++, crossMask, palette));
            reserved.add(crossBox);

            if (sideLeft) {
                Direction branchDir = left(dir);
                int[] bfc = faceCenter(crossBox, branchDir);
                roots.add(buildBranchTree(baseY, branchDir, bfc[0], bfc[1], seed, random));
            }
            if (sideRight) {
                Direction branchDir = right(dir);
                int[] bfc = faceCenter(crossBox, branchDir);
                roots.add(buildBranchTree(baseY, branchDir, bfc[0], bfc[1], seed, random));
            }

            fc = faceCenter(crossBox, outDir);
            cx = fc[0]; cz = fc[1];
            dir = outDir;
        }

        // ── 3. Final hall before boss ─────────────────────────────────────────
        int finalHallLen = 8 + random.nextInt(7);
        RoomKind finalHallKind = isZAxis(dir) ? RoomKind.HALL : RoomKind.SIDE_HALL;
        BlockBox finalHallBox = forwardBox(cx, baseY, cz, dir, HALL_W, HALL_H, finalHallLen);
        pieces.add(new PhoenixForgePiece(finalHallKind, finalHallBox, dir, seed[0]++,
                backBit(dir) | fwdBit(dir), palette));
        reserved.add(finalHallBox);
        fc = faceCenter(finalHallBox, dir);
        cx = fc[0]; cz = fc[1];

        // ── 4. Boss forge ─────────────────────────────────────────────────────
        BlockBox bossBox = forwardBox(cx, baseY, cz, dir, BOSS_W, BOSS_H, BOSS_D);
        pieces.add(new PhoenixForgePiece(RoomKind.BOSS_FORGE, bossBox, dir, seed[0], backBit(dir), palette));
        reserved.add(bossBox);

        // ── Phase 2: place branches longest-first with overlap checking ───────
        roots.sort(Comparator.comparingInt(BranchNode::chainLen).reversed());
        for (BranchNode root : roots) {
            placeChain(pieces, reserved, root, palette);
        }

        return pieces;
    }

    /**
     * Builds a branch tree off a face of a cross-room.
     * branchDir is the direction the branch travels; (bcx, bcz) is the face-center
     * entry point (first block past the room face in branchDir).
     */
    private BranchNode buildBranchTree(int baseY, Direction branchDir,
                                       int bcx, int bcz,
                                       long[] seed, Random random) {
        int sideLen = 8 + random.nextInt(7);

        BlockBox hallBox = forwardBox(bcx, baseY, bcz, branchDir,
                                      SIDE_HALL_DEPTH, SIDE_HALL_H, sideLen);
        int[] forgeEntry = faceCenter(hallBox, branchDir);

        boolean hasSubBranch = random.nextFloat() < 0.55f;
        Direction subDir = hasSubBranch
                ? (random.nextBoolean() ? left(branchDir) : right(branchDir))
                : null;

        int forgeMask = backBit(branchDir) | (subDir != null ? fwdBit(subDir) : 0);

        BlockBox forgeBox = forwardBox(forgeEntry[0], baseY, forgeEntry[1], branchDir,
                                        SIDE_FORGE_W, SIDE_FORGE_H, SIDE_FORGE_D);

        RoomKind hallKind = isZAxis(branchDir) ? RoomKind.HALL : RoomKind.SIDE_HALL;
        BranchNode hallNode  = new BranchNode(hallBox,  hallKind,            branchDir,
                                               backBit(branchDir) | fwdBit(branchDir), seed[0]++);
        BranchNode forgeNode = new BranchNode(forgeBox, RoomKind.SIDE_FORGE, branchDir,
                                               forgeMask, seed[0]++);
        hallNode.child = forgeNode;

        if (subDir != null) {
            int zLen = 8 + random.nextInt(7);
            int[] subEntry = faceCenter(forgeBox, subDir);
            BlockBox zHallBox = forwardBox(subEntry[0], baseY, subEntry[1], subDir,
                                            SIDE_HALL_DEPTH, SIDE_HALL_H, zLen);
            int[] zForgeEntry = faceCenter(zHallBox, subDir);
            BlockBox zForgeBox = forwardBox(zForgeEntry[0], baseY, zForgeEntry[1], subDir,
                                             SIDE_FORGE_W, SIDE_FORGE_H, SIDE_FORGE_D);

            RoomKind zHallKind = isZAxis(subDir) ? RoomKind.HALL : RoomKind.SIDE_HALL;
            BranchNode zHallNode  = new BranchNode(zHallBox,  zHallKind,            subDir,
                                                    backBit(subDir) | fwdBit(subDir), seed[0]++);
            BranchNode zForgeNode = new BranchNode(zForgeBox, RoomKind.SIDE_FORGE,   subDir,
                                                    backBit(subDir), seed[0]++);
            zHallNode.child  = zForgeNode;
            forgeNode.child  = zHallNode;
        }

        return hallNode;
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

    private void placeChain(List<PhoenixForgePiece> pieces,
                            List<BlockBox> reserved, BranchNode node, PaletteKind palette) {
        if (node == null) return;
        if (overlapsAny(reserved, node.box)) return;
        pieces.add(new PhoenixForgePiece(node.kind, node.box, node.facing, node.seed, node.mask, palette));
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
