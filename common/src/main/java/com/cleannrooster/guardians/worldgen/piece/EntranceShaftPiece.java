package com.cleannrooster.guardians.worldgen.piece;

import com.cleannrooster.guardians.registry.ModStructurePieceTypes;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LecternBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LecternBlockEntity;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.WrittenBookContentComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.state.property.Properties;
import net.minecraft.structure.StructureContext;
import net.minecraft.structure.StructurePiece;
import net.minecraft.text.RawFilteredPair;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;

import java.util.List;

public class EntranceShaftPiece extends StructurePiece {

    public enum DungeonKind { HYDRA, PHOENIX, MINOTAUR }

    private record DungeonMaterials(
        BlockState column,
        BlockState capital,
        BlockState floor,
        BlockState floorAccent,
        BlockState stairS,
        BlockState stairN,
        BlockState slab
    ) {}

    private final DungeonKind kind;
    private final int shaftX, shaftZ;
    private final int dungeonFloorY, surfaceY;

    public EntranceShaftPiece(DungeonKind kind, int shaftX, int shaftZ,
                               int dungeonFloorY, int surfaceY) {
        super(ModStructurePieceTypes.ENTRANCE_SHAFT_PIECE, 0,
              new BlockBox(shaftX - 6, dungeonFloorY, shaftZ - 6,
                           shaftX + 6, surfaceY + 8, shaftZ + 6));
        this.kind          = kind;
        this.shaftX        = shaftX;
        this.shaftZ        = shaftZ;
        this.dungeonFloorY = dungeonFloorY;
        this.surfaceY      = surfaceY;
    }

    private EntranceShaftPiece(NbtCompound nbt) {
        super(ModStructurePieceTypes.ENTRANCE_SHAFT_PIECE, nbt);
        this.kind          = DungeonKind.valueOf(nbt.getString("kind"));
        this.shaftX        = nbt.getInt("shaftX");
        this.shaftZ        = nbt.getInt("shaftZ");
        this.dungeonFloorY = nbt.getInt("dungeonFloorY");
        this.surfaceY      = nbt.getInt("surfaceY");
    }

    public static EntranceShaftPiece fromNbt(StructureContext ctx, NbtCompound nbt) {
        return new EntranceShaftPiece(nbt);
    }

    @Override
    protected void writeNbt(StructureContext ctx, NbtCompound nbt) {
        nbt.putString("kind",       kind.name());
        nbt.putInt("shaftX",        shaftX);
        nbt.putInt("shaftZ",        shaftZ);
        nbt.putInt("dungeonFloorY", dungeonFloorY);
        nbt.putInt("surfaceY",      surfaceY);
    }

    @Override
    public void generate(StructureWorldAccess world, StructureAccessor structureAccessor,
                         ChunkGenerator chunkGenerator, Random random,
                         BlockBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        DungeonMaterials mat = buildMaterials();
        placeGazebo(world, chunkBox, mat, random);
        placeShaft(world, chunkBox, mat);
        placeLectern(world, chunkBox);
    }

    // ── material palettes ──────────────────────────────────────────────────────

    private DungeonMaterials buildMaterials() {
        return switch (kind) {
            case HYDRA -> new DungeonMaterials(
                Blocks.STONE_BRICKS.getDefaultState(),
                Blocks.CHISELED_STONE_BRICKS.getDefaultState(),
                Blocks.SMOOTH_STONE.getDefaultState(),
                Blocks.POLISHED_ANDESITE.getDefaultState(),
                stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH),
                stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH),
                slab(Blocks.STONE_BRICK_SLAB)
            );
            case PHOENIX -> new DungeonMaterials(
                Blocks.BLACKSTONE.getDefaultState(),
                Blocks.GILDED_BLACKSTONE.getDefaultState(),
                Blocks.POLISHED_BLACKSTONE.getDefaultState(),
                Blocks.CHISELED_POLISHED_BLACKSTONE.getDefaultState(),
                stair(Blocks.BLACKSTONE_STAIRS, Direction.SOUTH),
                stair(Blocks.BLACKSTONE_STAIRS, Direction.NORTH),
                slab(Blocks.POLISHED_BLACKSTONE_SLAB)
            );
            case MINOTAUR -> new DungeonMaterials(
                Blocks.MOSSY_STONE_BRICKS.getDefaultState(),
                Blocks.CHISELED_STONE_BRICKS.getDefaultState(),
                Blocks.COBBLESTONE.getDefaultState(),
                Blocks.MOSSY_COBBLESTONE.getDefaultState(),
                stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH),
                stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH),
                slab(Blocks.COBBLESTONE_SLAB)
            );
        };
    }

    private static BlockState stair(Block block, Direction facing) {
        return block.getDefaultState()
            .with(Properties.HORIZONTAL_FACING, facing)
            .with(Properties.BLOCK_HALF, BlockHalf.BOTTOM);
    }

    private static BlockState slab(Block block) {
        return block.getDefaultState().with(Properties.SLAB_TYPE, SlabType.BOTTOM);
    }

    // ── gazebo ─────────────────────────────────────────────────────────────────

    private void placeGazebo(StructureWorldAccess world, BlockBox chunkBox,
                              DungeonMaterials mat, Random random) {
        int sy = surfaceY;

        // Step ring: 13×13 slab at sy-1
        fillRect(world, chunkBox, mat.slab(),
                 shaftX - 6, sy - 1, shaftZ - 6,
                 shaftX + 6, sy - 1, shaftZ + 6);

        // Stylobate floor: 11×11 at sy
        fillRect(world, chunkBox, mat.floor(),
                 shaftX - 5, sy, shaftZ - 5,
                 shaftX + 5, sy, shaftZ + 5);

        // Checkerboard accent inlay on stylobate
        for (int x = shaftX - 5; x <= shaftX + 5; x++) {
            for (int z = shaftZ - 5; z <= shaftZ + 5; z++) {
                if (((x - shaftX) + (z - shaftZ)) % 2 == 0) {
                    place(world, chunkBox, x, sy, z, mat.floorAccent());
                }
            }
        }

        // Clear shaft opening in stylobate floor (3×3 center)
        fillRect(world, chunkBox, Blocks.AIR.getDefaultState(),
                 shaftX - 1, sy, shaftZ - 1,
                 shaftX + 1, sy, shaftZ + 1);

        // 12 columns: 4 front, 4 back, 2 left inner, 2 right inner
        int[] colXs  = { shaftX - 4, shaftX - 1, shaftX + 2, shaftX + 5 };
        int   frontZ = shaftZ - 5, backZ = shaftZ + 5;
        int   leftX  = shaftX - 4, rightX = shaftX + 5;
        int[] sideZs = { shaftZ - 2, shaftZ + 2 };

        for (int cx : colXs) {
            placeColumn(world, chunkBox, mat, random, cx, frontZ, sy);
            placeColumn(world, chunkBox, mat, random, cx, backZ,  sy);
        }
        for (int cz : sideZs) {
            placeColumn(world, chunkBox, mat, random, leftX,  cz, sy);
            placeColumn(world, chunkBox, mat, random, rightX, cz, sy);
        }

        // Entablature at sy+5: solid ring connecting column capitals
        for (int x = leftX; x <= rightX; x++) {
            place(world, chunkBox, x, sy + 5, frontZ, mat.capital());
            place(world, chunkBox, x, sy + 5, backZ,  mat.capital());
        }
        for (int z = frontZ + 1; z < backZ; z++) {
            place(world, chunkBox, leftX,  sy + 5, z, mat.capital());
            place(world, chunkBox, rightX, sy + 5, z, mat.capital());
        }

        // Pediments on front (stairS = facing inward) and back (stairN = facing inward)
        placePediment(world, chunkBox, mat, sy, frontZ, false);
        placePediment(world, chunkBox, mat, sy, backZ,  true);

        // Front approach step at outer edge of step ring (stair ascends toward temple)
        for (int x = leftX; x <= rightX; x++) {
            place(world, chunkBox, x, sy - 1, shaftZ - 6,
                  stair(approachStairBlock(), Direction.SOUTH));
        }
    }

    private void placeColumn(StructureWorldAccess world, BlockBox chunkBox,
                              DungeonMaterials mat, Random random,
                              int cx, int cz, int sy) {
        boolean ruined   = random.nextFloat() < 0.25f;
        int     topDelta = ruined ? 3 : 5;
        for (int dy = 1; dy < topDelta; dy++) {
            place(world, chunkBox, cx, sy + dy, cz, mat.column());
        }
        place(world, chunkBox, cx, sy + topDelta, cz, mat.capital());
    }

    private void placePediment(StructureWorldAccess world, BlockBox chunkBox,
                                DungeonMaterials mat, int sy, int pz, boolean back) {
        BlockState raking = back ? mat.stairN() : mat.stairS();
        int leftX  = shaftX - 4, rightX = shaftX + 5;

        // Raking cornice: full column span at sy+6
        for (int x = leftX; x <= rightX; x++) {
            place(world, chunkBox, x, sy + 6, pz, raking);
        }
        // Second tier narrowed by 2 each side at sy+7; ends are stairs, middle solid
        for (int x = leftX + 2; x <= rightX - 2; x++) {
            boolean isEnd = (x == leftX + 2 || x == rightX - 2);
            place(world, chunkBox, x, sy + 7, pz, isEnd ? raking : mat.capital());
        }
        // Apex blocks at sy+8
        place(world, chunkBox, shaftX,     sy + 8, pz, mat.capital());
        place(world, chunkBox, shaftX + 1, sy + 8, pz, mat.capital());
    }

    private Block approachStairBlock() {
        return kind == DungeonKind.PHOENIX ? Blocks.BLACKSTONE_STAIRS : Blocks.STONE_BRICK_STAIRS;
    }

    // ── shaft ──────────────────────────────────────────────────────────────────

    private void placeShaft(StructureWorldAccess world, BlockBox chunkBox,
                             DungeonMaterials mat) {
        // 5×5 hollow encasing around the shaft, from just above the dungeon room
        // ceiling up through the terrain — prevents liquids from pouring in.
        // Stops at dungeonFloorY+7 (the dungeon room's own walls handle containment below).
        for (int y = dungeonFloorY + 7; y <= surfaceY - 1; y++) {
            for (int x = shaftX - 2; x <= shaftX + 2; x++) {
                for (int z = shaftZ - 2; z <= shaftZ + 2; z++) {
                    boolean interior = x >= shaftX - 1 && x <= shaftX + 1
                                    && z >= shaftZ - 1 && z <= shaftZ + 1;
                    if (!interior) {
                        place(world, chunkBox, x, y, z, mat.column());
                    }
                }
            }
        }

        // Straight 3×3 shaft from the stylobate floor down to just above the dungeon
        // floor. Passing through dungeonFloorY+6 carves the ceiling breach automatically.
        carve(world, chunkBox,
              shaftX - 1, dungeonFloorY + 1, shaftZ - 1,
              shaftX + 1, surfaceY - 1,       shaftZ + 1);

        // Ladder on south wall (z=shaftZ+1, FACING=NORTH attaches to block at shaftZ+2).
        BlockState ladderN = Blocks.LADDER.getDefaultState()
            .with(Properties.HORIZONTAL_FACING, Direction.NORTH);
        for (int y = dungeonFloorY + 1; y <= surfaceY - 1; y++) {
            place(world, chunkBox, shaftX, y, shaftZ + 1, ladderN);
        }
    }

    // ── lectern ────────────────────────────────────────────────────────────────

    private void placeLectern(StructureWorldAccess world, BlockBox chunkBox) {
        // Each dungeon kind: position lectern to the right of the shaft inside the start room.
        int lx = switch (kind) {
            case HYDRA    -> shaftX + 4;
            case PHOENIX  -> shaftX + 3;
            case MINOTAUR -> shaftX + 3;
        };
        int ly = dungeonFloorY + 1;
        int lz = shaftZ;

        String text = switch (kind) {
            case HYDRA    -> "lore.decilib.hydra";
            case MINOTAUR -> "lore.decilib.minotaur";
            case PHOENIX  -> "lore.decilib.phoenix";
        };

        BlockPos pos = new BlockPos(lx, ly, lz);
        if (!chunkBox.contains(pos)) return;

        world.setBlockState(pos, Blocks.LECTERN.getDefaultState()
                .with(LecternBlock.FACING, Direction.WEST)
                .with(LecternBlock.HAS_BOOK, true),
                Block.NOTIFY_LISTENERS);

        BlockEntity be = world.getBlockEntity(pos);
        if (!(be instanceof LecternBlockEntity)) return;

        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponentTypes.WRITTEN_BOOK_CONTENT,
                new WrittenBookContentComponent(
                        RawFilteredPair.of("Anonymous"),
                        "Anonymous",
                        0,
                        List.of(RawFilteredPair.of(Text.translatable(text))),
                        true));

        NbtCompound nbt = new NbtCompound();
        nbt.put("Book", book.encode(world.getRegistryManager()));
        be.readNbt(nbt, world.getRegistryManager());
        be.markDirty();
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private void carve(StructureWorldAccess world, BlockBox chunkBox,
                       int x1, int y1, int z1, int x2, int y2, int z2) {
        fillRect(world, chunkBox, Blocks.AIR.getDefaultState(), x1, y1, z1, x2, y2, z2);
    }

    private void fillRect(StructureWorldAccess world, BlockBox chunkBox, BlockState state,
                           int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    place(world, chunkBox, x, y, z, state);
                }
            }
        }
    }

    private void place(StructureWorldAccess world, BlockBox chunkBox,
                       int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        if (chunkBox.contains(pos)) {
            world.setBlockState(pos, state, Block.NOTIFY_LISTENERS);
        }
    }
}
