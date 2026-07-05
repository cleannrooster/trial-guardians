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

import java.util.*;

import net.minecraft.world.Heightmap;

import com.cleannrooster.guardians.TrialGuardians;
import com.cleannrooster.guardians.registry.ModStructureTypes;
import com.cleannrooster.guardians.worldgen.piece.EntranceShaftPiece;
import com.cleannrooster.guardians.worldgen.piece.MinotaurMazePiece;
import com.cleannrooster.guardians.worldgen.piece.MinotaurMazePiece.PaletteKind;
import com.cleannrooster.guardians.worldgen.piece.MinotaurMazePiece.RoomKind;

/**
 * Procedural Maze of the Minotaur dungeon structure.
 *
 * Overall shape — fractal tree radiating in −X from a +Z spine:
 *
 *   ENTRY → BURROW_0 → BURROW_1 → … → BURROW_N → TORUS (boss)
 *              │           │               │
 *        ┌─[dead-end]  [branch─┐       [branch─┐
 *        │              └─[sub]│        └─[sub]└─[sub-sub]
 *      [sub]
 *
 * Up to 3 WEST branch points per BURROW (at ¼, ½, ¾ of its length).
 * Each branch is a recursive dead-end chain going further in −X, with a
 * configurable max depth — creating the lightning-crack fractal pattern.
 *
 * Overlap resolution: dead-end chains are built as a node tree first, then
 * sorted by chain length (longest first). Shorter chains that overlap an
 * already-placed longer chain are trimmed entirely.
 *
 * The abyss void is always on the +X side of every BURROW segment.
 * Dead-end branches go through the cavern wall on the −X side.
 */
public class MinotaurStructure extends Structure {

    // ── Dimensions ────────────────────────────────────────────────────────────

    private static final int WALL_W   = MinotaurMazePiece.WALL_W;
    private static final int PATH_W   = MinotaurMazePiece.PATH_W;
    private static final int BURROW_W = MinotaurMazePiece.BURROW_W;
    private static final int BURROW_H = MinotaurMazePiece.BURROW_H;

    private static final int ENTRY_W = 11, ENTRY_H = 7, ENTRY_D = 11;
    private static final int DEAD_END_H = 7, DEAD_END_W = 9;

    private static final int TORUS_H    = MinotaurMazePiece.TORUS_H;
    private static final int TORUS_SIZE = MinotaurMazePiece.TORUS_SIZE;

    // ── Connection mask shorthands ────────────────────────────────────────────

    private static final int NORTH   = MinotaurMazePiece.NORTH_BIT;
    private static final int SOUTH   = MinotaurMazePiece.SOUTH_BIT;
    private static final int EAST    = MinotaurMazePiece.EAST_BIT;
    private static final int WEST    = MinotaurMazePiece.WEST_BIT;
    private static final int WEST_2  = MinotaurMazePiece.WEST_2_BIT;
    private static final int WEST_3  = MinotaurMazePiece.WEST_3_BIT;

    // ── Codec ─────────────────────────────────────────────────────────────────

    public static final MapCodec<MinotaurStructure> CODEC =
            RecordCodecBuilder.mapCodec(builder -> builder.group(
                    Structure.configCodecBuilder(builder),
                    HeightProvider.CODEC
                            .fieldOf("start_height")
                            .forGetter(s -> s.startHeight),
                    Codec.intRange(2, 10)
                            .optionalFieldOf("burrow_count_min", 4)
                            .forGetter(s -> s.burrowCountMin),
                    Codec.intRange(2, 10)
                            .optionalFieldOf("burrow_count_max", 7)
                            .forGetter(s -> s.burrowCountMax),
                    Codec.FLOAT
                            .optionalFieldOf("dead_end_chance", 0.70f)
                            .forGetter(s -> s.deadEndChance),
                    Codec.intRange(1, 4)
                            .optionalFieldOf("branch_depth", 3)
                            .forGetter(s -> s.branchDepth)
            ).apply(builder, MinotaurStructure::new));

    // ── Fields ────────────────────────────────────────────────────────────────

    private final HeightProvider startHeight;
    private final int burrowCountMin;
    private final int burrowCountMax;
    private final float deadEndChance;
    private final int branchDepth;

    public MinotaurStructure(
            Structure.Config config,
            HeightProvider startHeight,
            int burrowCountMin,
            int burrowCountMax,
            float deadEndChance,
            int branchDepth
    ) {
        super(config);
        this.startHeight    = startHeight;
        this.burrowCountMin = burrowCountMin;
        this.burrowCountMax = burrowCountMax;
        this.deadEndChance  = deadEndChance;
        this.branchDepth    = branchDepth;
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
        int shaftZ = origin.getZ() + ENTRY_D / 2;

        return Optional.of(new StructurePosition(origin, collector -> {
            List<MinotaurMazePiece> pieces = buildPieces(origin, context.random());
            if (pieces.isEmpty()) return;

            int shaftSurfaceY;
            try {
                shaftSurfaceY = context.chunkGenerator().getHeight(
                        shaftX, shaftZ, Heightmap.Type.WORLD_SURFACE_WG, context.world(), context.noiseConfig());
            } catch (Exception e) {
                TrialGuardians.LOGGER.error("[TrialGuardians] MinotaurStructure shaft height check failed", e);
                return;
            }
            EntranceShaftPiece shaft = new EntranceShaftPiece(
                    EntranceShaftPiece.DungeonKind.MINOTAUR, shaftX, shaftZ, startY, shaftSurfaceY);

            for (MinotaurMazePiece piece : pieces) {
                collector.addPiece(piece);
            }
            collector.addPiece(shaft);
        }));
    }

    @Override
    public StructureType<?> getType() {
        return ModStructureTypes.MINOTAUR;
    }

    // ── Dead-end node tree ────────────────────────────────────────────────────

    /**
     * A node in the dead-end branch tree. Holds one DEAD_END piece's data and an
     * optional single child. Children are linked before any piece is placed, so
     * chain lengths can be computed and overlap-tested in the correct order.
     */
    private static final class DeadNode {
        final BlockBox  box;
        final Direction facing;
        final int       mask;
        final long      seed;
        DeadNode        child;   // null = terminal

        DeadNode(BlockBox box, Direction facing, int mask, long seed) {
            this.box    = box;
            this.facing = facing;
            this.mask   = mask;
            this.seed   = seed;
        }

        /** Number of pieces in the chain rooted here (self + descendants). */
        int chainLen() {
            return 1 + (child == null ? 0 : child.chainLen());
        }
    }

    // ── Layout generation ─────────────────────────────────────────────────────

    private static PaletteKind choosePalette(Random random) {
        int r = random.nextInt(4);
        if (r == 0) return PaletteKind.FLOODED;
        if (r == 1) return PaletteKind.ANCIENT;
        return PaletteKind.STANDARD;
    }

    /**
     * Builds the full piece list for one dungeon instance.
     *
     * Layout — zigzag spine with a short north arm, two parallel south runs, and
     * an E-W connector hall that bridges them:
     *
     *   (north arm, 1–2 BURROWs going −Z)
     *          │
     *        ENTRY
     *          │
     *   run-1 (2–3 BURROWs, +Z) ── EW_CONNECTOR ── run-2 (2–3 BURROWs, +Z)
     *                                                       │
     *                                                     TORUS
     *
     * Dead-end branches always go −X (through the cavern wall side).
     * The overlap check silently drops run-2 branches that reach run-1's AABB.
     *
     * Phase 1 — build spine + dead-node trees (no branch pieces committed yet).
     * Phase 2 — sort branch roots by chain length descending, then place with AABB
     *            overlap checking; shorter chains that conflict with a longer one
     *            are dropped entirely.
     */
    private List<MinotaurMazePiece> buildPieces(BlockPos origin, Random random) {
        List<MinotaurMazePiece> pieces   = new ArrayList<>();
        List<BlockBox>          reserved = new ArrayList<>();
        List<DeadNode>          roots    = new ArrayList<>();

        int baseX = origin.getX();
        int baseY = origin.getY();
        int baseZ = origin.getZ();
        long[] seed = { random.nextLong() };

        PaletteKind palette = choosePalette(random);

        // Run-1 at standard X; run-2 shifted 15 blocks east.
        int burrowX1      = baseX - WALL_W;
        final int X_SHIFT = 15;
        int burrowX2      = burrowX1 + X_SHIFT;
        // path-midpoint X for each run — used to align connector openings.
        int run1PathMidX  = burrowX1 + WALL_W + PATH_W / 2;
        int run2PathMidX  = burrowX2 + WALL_W + PATH_W / 2;

        // ── 1. Entry room ─────────────────────────────────────────────────────
        int northArmCount = 2 + random.nextInt(2);   // 2–3 north-arm burrows
        int entryX1 = baseX - ENTRY_W / 2;
        BlockBox entryBox = box(entryX1, baseY, baseZ, ENTRY_W, ENTRY_H, ENTRY_D);
        pieces.add(new MinotaurMazePiece(
                RoomKind.ENTRY, entryBox, Direction.SOUTH, seed[0]++,
                NORTH | SOUTH, palette));
        reserved.add(entryBox);

        // ── 2. North arm (BURROWs going −Z from entry) ───────────────────────
        int northCurZ = baseZ;
        for (int i = 0; i < northArmCount; i++) {
            int burrowLen = 12 + random.nextInt(10);
            int qLen      = burrowLen / 4;
            boolean isLast = (i == northArmCount - 1);

            boolean bMid = random.nextFloat() < deadEndChance;
            boolean bQ1  = random.nextFloat() < deadEndChance * 0.75f;
            boolean bQ3  = random.nextFloat() < deadEndChance * 0.75f;

            // SOUTH (z2 face) connects back toward entry; NORTH (z1 face) continues arm.
            int mask = SOUTH
                    | (isLast ? 0 : NORTH)
                    | (bMid ? WEST   : 0)
                    | (bQ1  ? WEST_2 : 0)
                    | (bQ3  ? WEST_3 : 0);

            int z2 = northCurZ - 1;
            int z1 = northCurZ - burrowLen;
            BlockBox bBox = new BlockBox(
                    burrowX1, baseY, z1,
                    burrowX1 + BURROW_W - 1, baseY + BURROW_H - 1, z2);
            pieces.add(new MinotaurMazePiece(
                    RoomKind.BURROW, bBox, Direction.SOUTH, seed[0]++, mask, palette));
            reserved.add(bBox);

            if (bMid) roots.add(buildDeadNodeTree(burrowX1, baseY, z1 + burrowLen / 2,    0, seed, random));
            if (bQ1)  roots.add(buildDeadNodeTree(burrowX1, baseY, z1 + qLen,             0, seed, random));
            if (bQ3)  roots.add(buildDeadNodeTree(burrowX1, baseY, z2 - qLen,             0, seed, random));

            northCurZ -= burrowLen;
        }

        // ── 3. South run-1 (BURROWs going +Z) ────────────────────────────────
        int curZ      = baseZ + ENTRY_D;
        int run1Count = 2 + random.nextInt(2);  // 2–3
        for (int i = 0; i < run1Count; i++) {
            int burrowLen = 12 + random.nextInt(10);
            int qLen      = burrowLen / 4;

            boolean bMid = random.nextFloat() < deadEndChance;
            boolean bQ1  = random.nextFloat() < deadEndChance * 0.75f;
            boolean bQ3  = random.nextFloat() < deadEndChance * 0.75f;

            int mask = NORTH | SOUTH
                    | (bMid ? WEST   : 0)
                    | (bQ1  ? WEST_2 : 0)
                    | (bQ3  ? WEST_3 : 0);

            BlockBox bBox = box(burrowX1, baseY, curZ, BURROW_W, BURROW_H, burrowLen);
            pieces.add(new MinotaurMazePiece(
                    RoomKind.BURROW, bBox, Direction.SOUTH, seed[0]++, mask, palette));
            reserved.add(bBox);

            if (bMid) roots.add(buildDeadNodeTree(burrowX1, baseY, curZ + burrowLen / 2,    0, seed, random));
            if (bQ1)  roots.add(buildDeadNodeTree(burrowX1, baseY, curZ + qLen,             0, seed, random));
            if (bQ3)  roots.add(buildDeadNodeTree(burrowX1, baseY, curZ + burrowLen - qLen, 0, seed, random));

            curZ += burrowLen;
        }

        // ── 4. E-W connector hall ─────────────────────────────────────────────
        // connX1 set so that the NORTH opening centre (connX1+2) == run1PathMidX.
        // connX2 set so that the SOUTH opening centre (connX2-2) == run2PathMidX.
        int connX1 = run1PathMidX - 2;
        int connX2 = run2PathMidX + 2;
        int connD  = 9;
        BlockBox connBox = new BlockBox(
                connX1, baseY, curZ,
                connX2, baseY + DEAD_END_H - 1, curZ + connD - 1);
        pieces.add(new MinotaurMazePiece(
                RoomKind.EW_CONNECTOR, connBox, Direction.SOUTH, seed[0]++,
                NORTH | SOUTH, palette));
        reserved.add(connBox);
        curZ += connD;

        // ── 5. South run-2 (BURROWs going +Z, shifted east) ──────────────────
        int run2Count = 1 + random.nextInt(2);  // 1–2
        for (int i = 0; i < run2Count; i++) {
            int burrowLen = 12 + random.nextInt(10);
            int qLen      = burrowLen / 4;

            boolean bMid = random.nextFloat() < deadEndChance;
            boolean bQ1  = random.nextFloat() < deadEndChance * 0.75f;
            boolean bQ3  = random.nextFloat() < deadEndChance * 0.75f;

            int mask = NORTH | SOUTH
                    | (bMid ? WEST   : 0)
                    | (bQ1  ? WEST_2 : 0)
                    | (bQ3  ? WEST_3 : 0);

            BlockBox bBox = box(burrowX2, baseY, curZ, BURROW_W, BURROW_H, burrowLen);
            pieces.add(new MinotaurMazePiece(
                    RoomKind.BURROW, bBox, Direction.SOUTH, seed[0]++, mask, palette));
            reserved.add(bBox);

            if (bMid) roots.add(buildDeadNodeTree(burrowX2, baseY, curZ + burrowLen / 2,    0, seed, random));
            if (bQ1)  roots.add(buildDeadNodeTree(burrowX2, baseY, curZ + qLen,             0, seed, random));
            if (bQ3)  roots.add(buildDeadNodeTree(burrowX2, baseY, curZ + burrowLen - qLen, 0, seed, random));

            curZ += burrowLen;
        }

        // ── 6. Torus boss arena (at end of run-2) ────────────────────────────
        int torusX1 = run2PathMidX - TORUS_SIZE / 2;
        BlockBox torusBox = box(torusX1, baseY, curZ, TORUS_SIZE, TORUS_H, TORUS_SIZE);
        pieces.add(new MinotaurMazePiece(
                RoomKind.TORUS, torusBox, Direction.SOUTH, seed[0], NORTH, palette));
        reserved.add(torusBox);

        // ── Phase 2: place branch chains, longest first ───────────────────────
        roots.sort(Comparator.comparingInt(DeadNode::chainLen).reversed());
        for (DeadNode root : roots) {
            placeChain(pieces, reserved, root, palette);
        }

        return pieces;
    }

    /**
     * Walks the node tree and places pieces, skipping any node whose bounding
     * box overlaps an already-reserved box. If a node is skipped, its entire
     * subtree is also skipped (the chain is trimmed at the first conflict).
     */
    private void placeChain(List<MinotaurMazePiece> pieces,
                            List<BlockBox> reserved, DeadNode node, MinotaurMazePiece.PaletteKind palette) {
        if (node == null) return;
        if (overlapsAny(reserved, node.box)) return;

        pieces.add(new MinotaurMazePiece(
                RoomKind.DEAD_END, node.box, node.facing, node.seed, node.mask,palette));
        reserved.add(node.box);
        placeChain(pieces, reserved, node.child,palette);
    }

    // ── Dead-node tree builder ────────────────────────────────────────────────

    /**
     * Recursively builds a dead-end chain as a linked DeadNode tree.
     * No pieces are created here; placeChain() commits them later.
     *
     * @param parentX1  x1 of the parent piece (WEST face of the BURROW wall)
     * @param baseY     shared floor Y
     * @param midZ      Z-centre of the branch opening from the parent
     * @param depth     current recursion depth (0 = first branch off spine)
     */
    private DeadNode buildDeadNodeTree(int parentX1, int baseY,
                                       int midZ, int depth,
                                       long[] seed, Random random) {
        int deadDepth = 10 + random.nextInt(10);   // 10–19 blocks in −X
        int deadX2    = parentX1 - 1;
        int deadX1    = deadX2 - deadDepth + 1;
        int deadZ1    = midZ - DEAD_END_W / 2;
        int deadZ2    = deadZ1 + DEAD_END_W - 1;
        int deadMidX  = (deadX1 + deadX2) / 2;

        boolean hasBranch = depth < branchDepth && random.nextFloat() < 0.65f;
        int childDir = hasBranch ? random.nextInt(3) : -1;  // 0=−X, 1=+Z, 2=−Z

        int childBit = switch (childDir) {
            case 0  -> WEST;
            case 1  -> SOUTH;
            case 2  -> NORTH;
            default -> 0;
        };

        DeadNode node = new DeadNode(
                new BlockBox(deadX1, baseY, deadZ1,
                             deadX2, baseY + DEAD_END_H - 1, deadZ2),
                Direction.WEST,
                EAST | childBit,
                seed[0]++
        );

        if (childDir == 0) {
            node.child = buildDeadNodeTree(deadX1, baseY, midZ, depth + 1, seed, random);

        } else if (childDir == 1) {
            // +Z strip exits through the south face (z2).
            int stripDepth = 10 + random.nextInt(8);
            int stripX1    = deadMidX - DEAD_END_W / 2;
            node.child = new DeadNode(
                    new BlockBox(stripX1, baseY, deadZ2 + 1,
                                 stripX1 + DEAD_END_W - 1,
                                 baseY + DEAD_END_H - 1,
                                 deadZ2 + stripDepth),
                    Direction.SOUTH,
                    NORTH,
                    seed[0]++
            );

        } else if (childDir == 2) {
            // −Z strip exits through the north face (z1).
            int stripDepth = 10 + random.nextInt(8);
            int stripX1    = deadMidX - DEAD_END_W / 2;
            node.child = new DeadNode(
                    new BlockBox(stripX1, baseY, deadZ1 - stripDepth,
                                 stripX1 + DEAD_END_W - 1,
                                 baseY + DEAD_END_H - 1,
                                 deadZ1 - 1),
                    Direction.NORTH,
                    SOUTH,
                    seed[0]++
            );
        }

        return node;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static boolean overlapsAny(List<BlockBox> reserved, BlockBox box) {
        for (BlockBox r : reserved) {
            if (overlaps(r, box)) return true;
        }
        return false;
    }

    /** Strict AABB intersection (touching faces = no overlap). */
    private static boolean overlaps(BlockBox a, BlockBox b) {
        return a.getMinX() < b.getMaxX() && a.getMaxX() > b.getMinX()
            && a.getMinY() < b.getMaxY() && a.getMaxY() > b.getMinY()
            && a.getMinZ() < b.getMaxZ() && a.getMaxZ() > b.getMinZ();
    }

    private static BlockBox box(int minX, int minY, int minZ,
                                int width, int height, int depth) {
        return new BlockBox(minX, minY, minZ,
                            minX + width  - 1,
                            minY + height - 1,
                            minZ + depth  - 1);
    }
}
