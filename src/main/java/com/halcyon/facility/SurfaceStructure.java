package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** How the facility above ground comes into a world: on dry and fairly even land, which is then levelled for it. */
public final class SurfaceStructure extends Structure {
    public static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, Halcyon.MODID);
    public static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, Halcyon.MODID);
    private static final MapCodec<SurfaceStructure> CODEC = simpleCodec(SurfaceStructure::new);
    private static final DeferredHolder<StructureType<?>, StructureType<SurfaceStructure>> TYPE = TYPES.register("annex", () -> () -> CODEC);
    private static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE = PIECES.register("annex", () -> Piece::new);
    /** How much the land may rise and fall under it. */
    private static final int UNEVEN = 14, STEP = 20, ROUND = 20;
    private static final int[][] NEARBY = {{0, 0}, {-32, 0}, {32, 0}, {0, -32}, {0, 32}};

    public SurfaceStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return TYPE.get();
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        BlockPos best = null;
        int least = UNEVEN + 1;
        for (int[] off : NEARBY) { // and the evenest of what is near
            int x0 = context.chunkPos().getMiddleBlockX() - Surface.MID + off[0], z0 = context.chunkPos().getMiddleBlockZ() - Surface.D / 2 + off[1];
            int[] flat = look(context, x0, z0, least);
            if (flat == null) continue;
            least = flat[1];
            best = new BlockPos(x0, flat[0], z0);
        }
        if (best == null) return Optional.empty();
        BlockPos corner = best;
        return Optional.of(new GenerationStub(corner.offset(Surface.MID, 0, Surface.D / 2), pieces -> pieces.addPiece(new Piece(corner))));
    }

    /** Where the land is looked at: far apart first, as each look takes a while and most places are no good. */
    private static final int[][] ORDER;
    static {
        java.util.List<int[]> all = new java.util.ArrayList<>();
        for (int x = -ROUND; x < Surface.W + ROUND; x += STEP) for (int z = -ROUND; z < Surface.D + ROUND; z += STEP) all.add(new int[] {x, z});
        java.util.List<int[]> order = new java.util.ArrayList<>(java.util.List.of(all.remove(all.size() / 2)));
        while (!all.isEmpty()) { // the one furthest from all before it
            int[] next = java.util.Collections.max(all, java.util.Comparator.comparingInt(a -> order.stream().mapToInt(b -> (a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1])).min().getAsInt()));
            all.remove(next);
            order.add(next);
        }
        ORDER = order.toArray(int[][]::new);
    }

    /**
     * Whether it is worth asking for a place there, which takes a hundred times as long as this does. It goes by how high the land is meant to be before
     * the noise is added, so now and then it says no where one could stand after all.
     */
    static boolean promising(GenerationContext context) {
        var climate = context.randomState().sampler();
        for (int[] off : NEARBY) {
            int x0 = context.chunkPos().getMiddleBlockX() - Surface.MID + off[0], z0 = context.chunkPos().getMiddleBlockZ() - Surface.D / 2 + off[1];
            double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
            for (int[] at : ORDER) {
                double top = 64 + 128 * climate.depth().compute(new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(x0 + at[0], 64, z0 + at[1]));
                low = Math.min(low, top);
                high = Math.max(high, top);
                if (high - low > UNEVEN + 4 || low < context.chunkGenerator().getSeaLevel() - 6) break;
            }
            if (high - low <= UNEVEN + 4 && low >= context.chunkGenerator().getSeaLevel() - 6) return true;
        }
        return false;
    }

    private static boolean wet(GenerationContext context, int x, int z, int top) {
        return top != context.chunkGenerator().getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
    }

    /** The height it would stand at and how uneven it is there, or null if that is no good. */
    private static int[] look(GenerationContext context, int x0, int z0, int limit) {
        int n = 0, low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        int[] all = new int[ORDER.length];
        for (int[] at : ORDER) {
            int top = context.chunkGenerator().getFirstFreeHeight(x0 + at[0], z0 + at[1], Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            low = Math.min(low, top);
            high = Math.max(high, top);
            if (high - low >= limit || low < context.chunkGenerator().getSeaLevel() || n == 0 && wet(context, x0 + at[0], z0 + at[1], top)) return null;
            all[n++] = top;
        }
        for (int i = 1; i < n; i++) if (wet(context, x0 + ORDER[i][0], z0 + ORDER[i][1], all[i])) return null;
        java.util.Arrays.sort(all, 0, n);
        int y = all[n / 2];
        return y + Surface.H + 4 > context.heightAccessor().getMaxBuildHeight() ? null : new int[] {y, high - low};
    }

    /** All of it, painted chunk by chunk. */
    public static final class Piece extends StructurePiece {
        private final BlockPos corner;

        Piece(BlockPos corner) {
            super(PIECE.get(), 0, new BoundingBox(corner.getX(), corner.getY(), corner.getZ(), corner.getX() + Surface.W - 1, corner.getY() + Surface.H, corner.getZ() + Surface.D - 1));
            this.corner = corner;
        }

        Piece(StructurePieceSerializationContext context, CompoundTag tag) {
            super(PIECE.get(), tag);
            corner = BlockPos.of(tag.getLong("Corner"));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("Corner", corner.asLong());
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            Canvas c = Surface.plan(level.getSeed(), corner).canvas();
            BlockState air = Blocks.AIR.defaultBlockState();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = Math.max(box.minX(), corner.getX()); x <= Math.min(box.maxX(), corner.getX() + Surface.W - 1); x++) for (int z = Math.max(box.minZ(), corner.getZ()); z <= Math.min(box.maxZ(), corner.getZ() + Surface.D - 1); z++) {
                int lx = x - corner.getX(), lz = z - corner.getZ(), top = Math.max(Surface.H, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - corner.getY() + 1);
                ChunkAccess here = level.getChunk(x >> 4, z >> 4);
                for (int y = -c.deep; y <= top; y++) { // whatever grew or rose there goes
                    BlockState state = c.at(lx, y, lz);
                    pos.set(x, corner.getY() + y, z);
                    if (state == null) state = air;
                    if (state.isAir() && level.isEmptyBlock(pos)) continue;
                    level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    if (!(state.getBlock() instanceof EntityBlock block)) continue;
                    CompoundTag tag = c.data.get(new BlockPos(lx, y, lz));
                    if (block.newBlockEntity(pos, state) == null) here.removeBlockEntity(pos);
                    else if (tag != null) {
                        tag = tag.copy();
                        tag.putInt("x", pos.getX());
                        tag.putInt("y", pos.getY());
                        tag.putInt("z", pos.getZ());
                        here.setBlockEntityNbt(tag);
                    }
                }
                for (int y = -c.deep - 1; y > -48; y--) { // and it does not stand on nothing
                    BlockState under = level.getBlockState(pos.set(x, corner.getY() + y, z));
                    if (!under.isAir() && under.getFluidState().isEmpty() && under.isFaceSturdy(level, pos, Direction.UP)) break;
                    level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}
