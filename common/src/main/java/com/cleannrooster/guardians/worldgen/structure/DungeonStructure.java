package com.cleannrooster.guardians.worldgen.structure;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.structure.StructureLiquidSettings;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePiecesList;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.structure.pool.StructurePoolBasedGenerator;
import net.minecraft.structure.pool.alias.StructurePoolAliasLookup;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.HeightContext;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.heightprovider.HeightProvider;
import net.minecraft.world.gen.structure.DimensionPadding;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;

import java.util.Optional;

/**
 * Abstract base for all trial_guardians Jigsaw dungeon structures.
 *
 * Extends Structure directly (JigsawStructure is final in Yarn 1.21.1).
 * Replicates the JigsawStructure field set and delegates generate() to
 * StructurePoolBasedGenerator. Calls PieceHandler for each piece in postPlace().
 *
 * VERIFY BEFORE COMPILING:
 *   - StructurePoolAliasLookup package/constant — check Loom sources.
 *   - DimensionPadding package/constant — check Loom sources.
 *   - StructureLiquidSettings package/constants (APPLY_WATERLOGGING) — check Loom sources.
 *   - postPlace method name on Structure — check Structure.java in Loom.
 *   - StructurePiecesList.pieces() method name.
 */
public abstract class DungeonStructure extends Structure {

    protected final Optional<Identifier> startPool;
    protected final Optional<Identifier> startJigsawName;
    protected final int size;
    protected final HeightProvider startHeight;
    protected final boolean useExpansionHack;
    protected final Optional<Heightmap.Type> projectStartToHeightmap;
    protected final int maxDistanceFromCenter;
    // Controls how placed pieces interact with water/lava in the world.
    // Hydra/Phoenix dungeons may want IGNORE_WATERLOGGING since they fill
    // pits manually via processors.
    protected final StructureLiquidSettings liquidSettings;
    protected final PieceHandler pieceHandler;

    protected DungeonStructure(
            Structure.Config config,
            Optional<Identifier> startPool,
            Optional<Identifier> startJigsawName,
            int size,
            HeightProvider startHeight,
            boolean useExpansionHack,
            Optional<Heightmap.Type> projectStartToHeightmap,
            int maxDistanceFromCenter,
            StructureLiquidSettings liquidSettings,
            PieceHandler pieceHandler
    ) {
        super(config);

        this.startPool = startPool;
        this.startJigsawName = startJigsawName;
        this.size = size;
        this.startHeight = startHeight;
        this.useExpansionHack = useExpansionHack;
        this.projectStartToHeightmap = projectStartToHeightmap;
        this.maxDistanceFromCenter = maxDistanceFromCenter;
        this.liquidSettings = liquidSettings;
        this.pieceHandler = pieceHandler;
    }

    @Override
    public Optional<StructurePosition> getStructurePosition(Structure.Context context) {
        HeightContext heightContext = new HeightContext(
                context.chunkGenerator(),
                context.world() // or level()
        );
        int startY = this.startHeight.get(context.random(), heightContext);
        ChunkPos chunkPos = context.chunkPos();
        BlockPos startPos = new BlockPos(chunkPos.getStartX(), startY, chunkPos.getStartZ());
        Registry<StructurePool> registry =
                context.dynamicRegistryManager().get(RegistryKeys.TEMPLATE_POOL);

        Optional<RegistryEntry.Reference<StructurePool>> entry =
                registry.getEntry(startPool.get());
        return StructurePoolBasedGenerator.generate(
                context,
                entry.get(),
                this.startJigsawName,
                this.size,
                startPos,
                this.useExpansionHack,
                this.projectStartToHeightmap,
                this.maxDistanceFromCenter,
                // TODO: verify StructurePoolAliasLookup.EMPTY constant name
                StructurePoolAliasLookup.EMPTY,
                // TODO: verify DimensionPadding.ZERO constant name
                DimensionPadding.NONE,
                this.liquidSettings
        );
    }

    /**
     * TODO: verify method name (postPlace vs afterPlace) against Loom Structure.java.
     * TODO: verify StructurePiecesList.pieces() method name.
     */
    @Override
    public void postPlace(
            StructureWorldAccess world,
            StructureAccessor structureAccessor,
            ChunkGenerator chunkGenerator,
            Random random,
            BlockBox clampingBox,
            ChunkPos chunkPos,
            StructurePiecesList pieces
    ) {
        for (StructurePiece piece : pieces.pieces()) {
            pieceHandler.handlePiece(world, piece, random, clampingBox);
        }
    }

    @Override
    public abstract StructureType<?> getType();
}
