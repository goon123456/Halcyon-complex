package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.registry.ModBlocks;
import com.mojang.serialization.MapCodec;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.neoforge.registries.DeferredHolder;

/** How the small ruins come into a world: on even ground, out of the way of villages, and each turned towards the nearest facility. The nearer that is, the more of them. */
public final class RuinStructure extends Structure {
    private static final MapCodec<RuinStructure> CODEC = simpleCodec(RuinStructure::new);
    private static final DeferredHolder<StructureType<?>, StructureType<RuinStructure>> TYPE = SurfaceStructure.TYPES.register("ruin", () -> () -> CODEC);
    private static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE = SurfaceStructure.PIECES.register("ruin", () -> Piece::new);
    private static final int UNEVEN = 4, STEP = 6, EASE = 4, TRACK = 44, HIGH = 12;
    /** How far a facility may be for a ruin to know of it, in steps of its own placement, and how near one is to it at most, in blocks. */
    private static final int RINGS = 6, CLEAR = 150;

    public RuinStructure(StructureSettings settings) {
        super(settings);
    }

    /** For the mod's constructor, so that both of the above are registered with those of the facility. */
    public static void init() {}

    @Override
    public StructureType<?> type() {
        return TYPE.get();
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        RandomSource random = context.random();
        Ruins.Kind kind = Ruins.Kind.any(random);
        float luck = random.nextFloat();
        long seed = random.nextLong();
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ(), half = Math.max(kind.w, kind.d) / 2 + 1;
        int[] all = new int[(2 * half / STEP + 1) * (2 * half / STEP + 1)];
        int n = 0, low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int i = -half; i <= half; i += STEP) for (int k = -half; k <= half; k += STEP) {
            int top = context.chunkGenerator().getFirstFreeHeight(x + i, z + k, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            low = Math.min(low, top);
            high = Math.max(high, top);
            if (high - low > UNEVEN || low <= context.chunkGenerator().getSeaLevel() || (n == 0 || n % 4 == 0) && top != context.chunkGenerator().getFirstFreeHeight(x + i, z + k, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState())) return Optional.empty();
            all[n++] = top;
        }
        java.util.Arrays.sort(all, 0, n);
        BlockPos middle = new BlockPos(x, all[n / 2], z);
        if (middle.getY() + HIGH + 4 > context.heightAccessor().getMaxBuildHeight() || people(context)) return Optional.empty();
        long start = System.nanoTime();
        BlockPos annex = annex(context, middle);
        if (Halcyon.CHECKING && System.nanoTime() - start > 50000000L) Halcyon.LOGGER.info("RUIN looked for the facility for {} ms; so far no, asked in vain, found: {}", (System.nanoTime() - start) / 1000000, java.util.Arrays.toString(LOOKED));
        if (annex == null) return Optional.empty();
        double far = Math.sqrt(annex.atY(0).distSqr(middle.atY(0)));
        if (far < CLEAR || luck > 1.15 - far / 2600 && luck > .6) return Optional.empty();
        return Optional.of(new GenerationStub(middle, pieces -> pieces.addPiece(new Piece(kind, seed, middle, annex))));
    }

    // ---- what else is about
    /** Whether a village or an outpost may stand close by. */
    private static boolean people(GenerationContext context) {
        var sets = context.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        for (String name : new String[] {"villages", "pillager_outposts"}) {
            StructureSet set = sets.get(ResourceLocation.withDefaultNamespace(name));
            if (set == null || !(set.placement() instanceof RandomSpreadStructurePlacement spread)) continue;
            for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) {
                ChunkPos there = spread.getPotentialStructureChunk(context.seed(), context.chunkPos().x + i * 7, context.chunkPos().z + k * 7);
                if (there.getChessboardDistance(context.chunkPos()) <= 7) return true;
            }
        }
        return false;
    }

    private record Key(long seed, long chunk) {}
    /** Where facilities stand and where they do not, as it takes a while to find out. */
    private static final Map<Key, Optional<BlockPos>> KNOWN = new LinkedHashMap<>(256, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, Optional<BlockPos>> eldest) { return size() > 4096; }
    };

    private static final int[] LOOKED = new int[3];

    /** The nearest facility, whether or not that part of the world is there yet. */
    @Nullable
    private static BlockPos annex(GenerationContext context, BlockPos from) {
        StructureSet set = context.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(Halcyon.id("annex"));
        if (set == null || set.structures().isEmpty() || !(set.placement() instanceof RandomSpreadStructurePlacement spread)) return null;
        Structure structure = set.structures().getFirst().structure().value();
        java.util.List<ChunkPos> may = new java.util.ArrayList<>();
        for (int i = -RINGS; i <= RINGS; i++) for (int k = -RINGS; k <= RINGS; k++) may.add(spread.getPotentialStructureChunk(context.seed(), context.chunkPos().x + i * spread.spacing(), context.chunkPos().z + k * spread.spacing()));
        may.sort(java.util.Comparator.comparingDouble(chunk -> chunk.getMiddleBlockPosition(0).distSqr(from.atY(0))));
        for (ChunkPos chunk : may) { // the first is the nearest, so most need not be looked at
            Key key = new Key(context.seed(), chunk.toLong());
            Optional<BlockPos> there;
            synchronized (KNOWN) { there = KNOWN.get(key); }
            if (there == null) {
                GenerationContext one = new GenerationContext(context.registryAccess(), context.chunkGenerator(), context.biomeSource(), context.randomState(), context.structureTemplateManager(), context.seed(), chunk, context.heightAccessor(), structure.biomes()::contains);
                there = SurfaceStructure.promising(one) ? structure.findValidGenerationPoint(one).map(GenerationStub::position) : Optional.empty();
                if (Halcyon.CHECKING) LOOKED[there.isPresent() ? 2 : SurfaceStructure.promising(one) ? 1 : 0]++;
                synchronized (KNOWN) { KNOWN.put(key, there); }
            }
            if (there.isPresent()) return there.get();
        }
        return null;
    }

    // ---- into the world
    /** One of them, with the land eased up or down to it, and the track that leads off towards the facility. */
    public static final class Piece extends StructurePiece {
        private final Ruins.Kind kind;
        private final long seed;
        private final BlockPos middle, annex;
        private final double dx, dz;
        private final Rotation turn;
        @Nullable private volatile Canvas drawn;

        Piece(Ruins.Kind kind, long seed, BlockPos middle, BlockPos annex) {
            super(PIECE.get(), 0, bounds(kind, middle, annex));
            this.kind = kind;
            this.seed = seed;
            this.middle = middle;
            this.annex = annex;
            double x = annex.getX() - middle.getX(), z = annex.getZ() - middle.getZ(), far = Math.max(1, Math.hypot(x, z));
            dx = x / far;
            dz = z / far;
            turn = turn(dx, dz);
        }

        Piece(StructurePieceSerializationContext context, CompoundTag tag) {
            this(Optional.ofNullable(Ruins.Kind.of(tag.getString("Kind"))).orElse(Ruins.Kind.TRUCK), tag.getLong("Seed"), BlockPos.of(tag.getLong("Middle")), BlockPos.of(tag.getLong("Annex")));
        }

        /** They are drawn with the facility to the south. */
        private static Rotation turn(double dx, double dz) {
            return Math.abs(dz) >= Math.abs(dx) ? dz > 0 ? Rotation.NONE : Rotation.CLOCKWISE_180 : dx < 0 ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90;
        }

        private static BoundingBox bounds(Ruins.Kind kind, BlockPos middle, BlockPos annex) {
            double x = annex.getX() - middle.getX(), z = annex.getZ() - middle.getZ(), far = Math.max(1, Math.hypot(x, z));
            int half = Math.max(kind.w, kind.d) / 2 + 1 + EASE, tx = (int) Math.round(x / far * (kind.d / 2 + TRACK)), tz = (int) Math.round(z / far * (kind.d / 2 + TRACK));
            return new BoundingBox(middle.getX() + Math.min(-half, tx - 4), middle.getY() - kind.deep - 8, middle.getZ() + Math.min(-half, tz - 4), middle.getX() + Math.max(half, tx + 4), middle.getY() + HIGH, middle.getZ() + Math.max(half, tz + 4));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putString("Kind", kind.key());
            tag.putLong("Seed", seed);
            tag.putLong("Middle", middle.asLong());
            tag.putLong("Annex", annex.asLong());
        }

        private float near() {
            return (float) Mth.clamp(1.1 - Math.sqrt(annex.atY(0).distSqr(middle.atY(0))) / 2800, 0, 1);
        }

        private Canvas canvas() {
            Canvas c = drawn;
            if (c == null) drawn = c = Ruins.draw(kind, seed, near());
            return c;
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            paint(level, box, Heightmap.Types.WORLD_SURFACE_WG);
        }

        void paint(WorldGenLevel level, BoundingBox box, Heightmap.Types heights) {
            Canvas c = canvas();
            Rotation back = turn == Rotation.CLOCKWISE_90 ? Rotation.COUNTERCLOCKWISE_90 : turn == Rotation.COUNTERCLOCKWISE_90 ? Rotation.CLOCKWISE_90 : turn;
            BlockPos corner = new BlockPos(kind.w / 2, 0, kind.d / 2);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int half = Math.max(kind.w, kind.d) / 2 + EASE + 1;
            for (int x = Math.max(box.minX(), middle.getX() - half); x <= Math.min(box.maxX(), middle.getX() + half); x++) for (int z = Math.max(box.minZ(), middle.getZ() - half); z <= Math.min(box.maxZ(), middle.getZ() + half); z++) {
                BlockPos flat = new BlockPos(x - middle.getX(), 0, z - middle.getZ()).rotate(back).offset(corner);
                int lx = flat.getX(), lz = flat.getZ(), out = Math.max(Math.max(-lx, lx - kind.w + 1), Math.max(-lz, lz - kind.d + 1));
                if (out > EASE) continue;
                int is = ground(level, x, z, heights) + 1, wants = out <= 0 ? middle.getY() : Math.round(Mth.lerp(Mth.clamp((out + 1.4f * Mth.sin(x * .7f + z * .3f) * Mth.cos(z * .6f - x * .2f)) / (EASE + 1f), 0, 1), middle.getY(), is)); // not in straight lines
                if (Math.abs(is - middle.getY()) <= 12) ease(level, pos, x, z, is, wants);
                if (out > 0) continue;
                for (int y = -c.deep; y <= c.h; y++) {
                    BlockState state = c.at(lx, y, lz);
                    if (state == null || state.isAir() && level.isEmptyBlock(pos.set(x, middle.getY() + y, z))) continue;
                    pos.set(x, middle.getY() + y, z);
                    level.setBlock(pos, state.rotate(turn), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    if (state.getBlock() instanceof EntityBlock) keep(level, pos.immutable(), c.data.get(new BlockPos(lx, y, lz)));
                }
            }
            track(level, box, heights);
        }

        /** What the box at that place knows. */
        private void keep(WorldGenLevel level, BlockPos pos, @Nullable CompoundTag tag) {
            if (tag == null) return;
            tag = tag.copy();
            if (tag.contains(Ruins.COMPASS)) {
                tag.remove(Ruins.COMPASS);
                tag.put("Items", glovebox(level));
            }
            tag.putInt("x", pos.getX());
            tag.putInt("y", pos.getY());
            tag.putInt("z", pos.getZ());
            BlockEntity there = level.getBlockEntity(pos);
            if (there != null) {
                there.loadWithComponents(tag, level.registryAccess());
                there.setChanged();
            } else level.getChunk(pos).setBlockEntityNbt(tag);
        }

        /** An ordinary compass to look at, but it does not point to where one first woke up. */
        private ListTag glovebox(WorldGenLevel level) {
            CompoundTag target = new CompoundTag(), tracker = new CompoundTag(), parts = new CompoundTag(), compass = new CompoundTag();
            target.putString("dimension", level.getLevel().dimension().location().toString());
            target.put("pos", new IntArrayTag(new int[] {annex.getX(), annex.getY(), annex.getZ()}));
            tracker.put("target", target);
            tracker.putBoolean("tracked", false);
            parts.put("minecraft:lodestone_tracker", tracker);
            parts.putBoolean("minecraft:enchantment_glint_override", false);
            parts.putString("minecraft:item_name", "{\"translate\":\"item.minecraft.compass\"}");
            compass.put("components", parts);
            compass.putString("id", "minecraft:compass");
            compass.putInt("count", 1);
            compass.putByte("Slot", (byte) 13);
            ListTag items = new ListTag();
            items.add(compass);
            RandomSource r = RandomSource.create(seed);
            Object[][] rest = {{"minecraft:bread", 2, 4}, {"halcyon:flare", 1, 11}, {"minecraft:glass_bottle", 1, 20}, {"minecraft:paper", 3, 23}};
            for (Object[] o : rest) {
                if (r.nextInt(3) == 0) continue;
                CompoundTag t = new CompoundTag();
                t.putString("id", (String) o[0]);
                t.putInt("count", 1 + r.nextInt((int) o[1]));
                t.putByte("Slot", (byte) (int) o[2]);
                items.add(t);
            }
            return items;
        }

        /** The highest block there that is not a plant. */
        private static int ground(WorldGenLevel level, int x, int z, Heightmap.Types heights) {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, level.getHeight(heights, x, z) - 1, z);
            for (int i = 0; i < 24 && pos.getY() > level.getMinBuildHeight() + 1; i++, pos.move(Direction.DOWN)) {
                BlockState s = level.getBlockState(pos);
                if (!s.getFluidState().isEmpty() || s.isCollisionShapeFullBlock(level, pos) && !s.is(net.minecraft.tags.BlockTags.LEAVES) && !s.is(net.minecraft.tags.BlockTags.LOGS)) break;
            }
            return pos.getY();
        }

        private static void ease(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int is, int wants) {
            if (is == wants) return;
            BlockState top = level.getBlockState(pos.set(x, is - 1, z)), under = level.getBlockState(pos.set(x, is - 2, z));
            if (under.isAir() || !under.getFluidState().isEmpty()) under = Blocks.DIRT.defaultBlockState();
            for (int y = is; y < wants; y++) level.setBlock(pos.set(x, y - 1, z), under, Block.UPDATE_CLIENTS);
            for (int y = is; y >= wants; y--) level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(pos.set(x, wants - 1, z), top, Block.UPDATE_CLIENTS);
        }

        // ---- the way it leads
        private void track(WorldGenLevel level, BoundingBox box, Heightmap.Types heights) {
            RandomSource r = RandomSource.create(seed ^ 0x54524143L);
            // from the middle of the side that looks towards the facility, and from there straight at it
            BlockPos edge = new BlockPos(0, 0, kind.d / 2 + 1).rotate(turn);
            double sx = middle.getX() + .5 + edge.getX(), sz = middle.getZ() + .5 + edge.getZ();
            BlockState mud = Blocks.MUD.defaultBlockState(), dirt = Blocks.COARSE_DIRT.defaultBlockState(), gravel = Blocks.GRAVEL.defaultBlockState();
            for (int t = 0; t < TRACK - kind.d / 2 - 4; t++) {
                float fades = 1 - .55f * t / TRACK;
                double x = sx + dx * t, z = sz + dz * t;
                switch (kind) {
                    case TRUCK -> { // where its wheels went
                        for (double side : new double[] {-1.5, 1.5}) if (r.nextFloat() < fades) under(level, box, heights, x - dz * side, z + dx * side, r.nextBoolean() ? mud : dirt);
                        if (t % 9 == 6) lies(level, box, heights, x + r.nextInt(5) - 2, z + r.nextInt(5) - 2, (r.nextBoolean() ? ModBlocks.CARDBOARD_BOXES : ModBlocks.WOODEN_PALLET).get().defaultBlockState());
                    }
                    case HOSPITAL, PIT -> { // what was dragged, or dragged itself
                        double off = Math.sin(t * .45) * .8;
                        for (int i = 0; i < 2; i++) if (r.nextFloat() < fades) lies(level, box, heights, x - dz * (off + i), z + dx * (off + i), ModBlocks.BLOOD_SPLATTER.get().defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.DOWN), true));
                        if (t % 8 == 5) lies(level, box, heights, x + dz * 2, z - dx * 2, (r.nextInt(3) > 0 ? ModBlocks.BONE_PILE : ModBlocks.GUT_PILE).get().defaultBlockState());
                    }
                    case SHAFT -> { // posts over the line of the duct
                        if (t % 7 == 3) {
                            int high = r.nextInt(4) == 0 ? 1 : 2;
                            for (int y = 0; y < high; y++) post(level, box, heights, x, z, y, (y == 1 ? ModBlocks.HAZARD_CONCRETE : ModBlocks.STAINED_CONCRETE).get().defaultBlockState());
                        }
                        if (r.nextInt(3) == 0) under(level, box, heights, x + dz, z - dx, gravel);
                    }
                    case ROADBLOCK -> { // what is left of the road
                        for (int i = -2; i <= 2; i++) if (r.nextFloat() < fades * (Math.abs(i) == 2 ? .4f : .75f)) {
                            int k = r.nextInt(6);
                            under(level, box, heights, x - dz * i, z + dx * i, k < 3 ? gravel : k == 3 ? Blocks.TUFF.defaultBlockState() : Blocks.GRAY_CONCRETE.defaultBlockState());
                        }
                    }
                }
            }
        }

        private static boolean firm(WorldGenLevel level, BlockPos pos) {
            BlockState s = level.getBlockState(pos);
            return s.getFluidState().isEmpty() && s.isCollisionShapeFullBlock(level, pos);
        }

        /** In place of the ground, which only ever is what grows or lies there by nature. */
        private void under(WorldGenLevel level, BoundingBox box, Heightmap.Types heights, double x, double z, BlockState state) {
            BlockPos at = spot(level, box, heights, x, z);
            if (at != null && firm(level, at.below())) level.setBlock(at.below(), state, Block.UPDATE_CLIENTS);
        }

        private void lies(WorldGenLevel level, BoundingBox box, Heightmap.Types heights, double x, double z, BlockState state) {
            post(level, box, heights, x, z, 0, state);
        }

        private void post(WorldGenLevel level, BoundingBox box, Heightmap.Types heights, double x, double z, int up, BlockState state) {
            BlockPos at = spot(level, box, heights, x, z);
            if (at == null || up == 0 && !firm(level, at.below())) return;
            if (level.getBlockState(at).canBeReplaced() && level.getFluidState(at).isEmpty()) level.setBlock(at, state, Block.UPDATE_CLIENTS);
        }

        /** The first free place above the ground, if it is in this chunk. */
        @Nullable
        private BlockPos spot(WorldGenLevel level, BoundingBox box, Heightmap.Types heights, double x, double z) {
            int bx = Mth.floor(x), bz = Mth.floor(z);
            if (bx < box.minX() || bx > box.maxX() || bz < box.minZ() || bz > box.maxZ()) return null;
            return new BlockPos(bx, ground(level, bx, bz, heights) + 1, bz);
        }
    }

    // ---- for commands
    /** Stands one a little ahead of someone, as if there were a facility 400 blocks further that way. */
    public static int stand(ServerPlayer player, String name) {
        Ruins.Kind kind = Ruins.Kind.of(name);
        if (kind == null) return 0;
        ServerLevel level = player.serverLevel();
        double yaw = Math.toRadians(player.getYRot()), x = -Math.sin(yaw), z = Math.cos(yaw);
        BlockPos at = BlockPos.containing(player.getX() + x * 18, 0, player.getZ() + z * 18);
        BlockPos middle = at.atY(Piece.ground(level, at.getX(), at.getZ(), Heightmap.Types.MOTION_BLOCKING_NO_LEAVES) + 1);
        Piece piece = new Piece(kind, level.random.nextLong(), middle, middle.offset((int) (x * 400), 0, (int) (z * 400)));
        piece.paint(level, piece.getBoundingBox(), Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
        return 1;
    }

    /** Says in the log where the nearest ones are from places all over the world, how far, and how long that took. With one place it is that of the player, who is taken there. */
    public static int near(ServerPlayer player, int many) {
        ServerLevel level = player.serverLevel();
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var ruin = registry.getHolderOrThrow(ResourceKey.create(Registries.STRUCTURE, Halcyon.id("ruin")));
        int n = 0;
        double sum = 0;
        for (int i = 0; i < many; i++) {
            BlockPos from = many == 1 ? player.blockPosition() : new BlockPos((i % 5 - 2) * 3000, 80, (i / 5 % 5 - 2) * 3000);
            long start = System.nanoTime();
            var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(ruin), from, 40, false);
            if (found == null) {
                Halcyon.LOGGER.info("RUIN from {} {}: none", from.getX(), from.getZ());
                continue;
            }
            BlockPos at = found.getFirst();
            double far = Math.sqrt(found.getFirst().atY(80).distSqr(from.atY(80)));
            n++;
            sum += far;
            for (var structure : level.structureManager().startsForStructure(net.minecraft.core.SectionPos.of(at), ruin.value())) for (StructurePiece p : structure.getPieces()) if (p instanceof Piece piece) {
                Halcyon.LOGGER.info("RUIN from {} {}: {} at {}, {} away, facility at {}, {} from it, {} ms", from.getX(), from.getZ(), piece.kind.key(), piece.middle.toShortString(), Math.round(far), piece.annex.toShortString(), Math.round(Math.sqrt(piece.annex.atY(0).distSqr(piece.middle.atY(0)))), (System.nanoTime() - start) / 1000000);
                if (many > 1) continue;
                player.teleportTo(level, piece.middle.getX() - piece.dx * 16 + .5, piece.middle.getY() + 13, piece.middle.getZ() - piece.dz * 16 + .5, (float) Math.toDegrees(Math.atan2(-piece.dx, piece.dz)), 35);
            }
        }
        Halcyon.LOGGER.info("RUIN {} of {} found, {} away on average", n, many, n == 0 ? 0 : Math.round(sum / n));
        return n;
    }
}
