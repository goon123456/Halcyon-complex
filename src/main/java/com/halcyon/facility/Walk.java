package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.deco.SlidingDoor;
import com.halcyon.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Goes through a layout block by block, the way a person would, to see that everywhere can be reached. */
public final class Walk {
    private final Long2ObjectOpenHashMap<BlockState> blocks = new Long2ObjectOpenHashMap<>();
    final LongOpenHashSet reached = new LongOpenHashSet();

    private Walk(Underground u) {
        int r = 720;
        for (int x = -r; x <= r; x += 16) for (int z = -r; z <= r; z += 16) u.paint(x, z, (pos, state) -> blocks.put(pos.asLong(), state));
    }

    private static VoxelShape shape(BlockState s) { return s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }

    /** 0 can be gone through, 1 can be stood in although there is something low in it, 2 cannot. */
    private int full(long at) {
        BlockState s = blocks.get(at);
        if (s == null) return 2;
        if (s.getBlock() instanceof SlidingDoor || s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || s.is(ModBlocks.VENT_DUCT.get()) || s.is(ModBlocks.VENT_COVER.get())) return 0;
        VoxelShape shape = shape(s);
        return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y) <= .5625 ? 1 : 2;
    }

    private boolean crawl(long at) {
        BlockState s = blocks.get(at);
        return s != null && s.is(ModBlocks.VENT_DUCT.get());
    }

    private boolean fits(long at) { return full(at) < 2 && (crawl(at) || full(BlockPos.offset(at, 0, 1, 0)) == 0); }

    private boolean floats(long at) {
        BlockState s = blocks.get(at);
        return s != null && (!s.getFluidState().isEmpty() || s.is(BlockTags.CLIMBABLE));
    }

    private boolean stands(long at) {
        long under = BlockPos.offset(at, 0, -1, 0);
        BlockState s = blocks.get(under);
        return full(at) == 1 || floats(at) || crawl(at) || s == null || full(under) > 0 || floats(under);
    }

    void go(BlockPos from) {
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        queue.enqueue(from.asLong());
        reached.add(from.asLong());
        while (!queue.isEmpty()) {
            long at = queue.dequeueLong();
            if (floats(at) || floats(BlockPos.offset(at, 0, -1, 0))) for (int dy : new int[] {-1, 1}) step(queue, BlockPos.offset(at, 0, dy, 0));
            for (Direction d : Direction.Plane.HORIZONTAL) {
                long to = BlockPos.offset(at, d);
                if (fits(to)) {
                    for (int drop = 0; drop < 4 && !stands(to) && fits(BlockPos.offset(to, 0, -1, 0)); drop++) to = BlockPos.offset(to, 0, -1, 0);
                    step(queue, to);
                } else if (!crawl(at) && full(BlockPos.offset(at, 0, 2, 0)) == 0) {
                    BlockState s = blocks.get(to);
                    if (s != null && shape(s).max(Direction.Axis.Y) <= 1) step(queue, BlockPos.offset(to, 0, 1, 0));
                }
            }
        }
    }

    private void step(LongArrayFIFOQueue queue, long at) {
        if (fits(at) && stands(at) && reached.add(at)) queue.enqueue(at);
    }

    /** What cannot be reached, and how much of each piece can. */
    private static List<String> look(long seed, TreeMap<String, int[]> parts) {
        List<String> wrong = new ArrayList<>();
        Underground u = new Underground(seed);
        Walk walk = new Walk(u);
        for (Direction side : Direction.Plane.HORIZONTAL) { // the lift may face any way
            BlockPos start = new BlockPos(side.getStepX() * 4, Underground.HEIGHTS[0], side.getStepZ() * 4);
            if (!walk.fits(start.asLong())) wrong.add(seed + ": the lift is shut in to the " + side);
        }
        BlockPos start = new BlockPos(0, Underground.HEIGHTS[0], 4);
        walk.go(start);
        for (Floor.Piece p : u.pieces) {
            Canvas c = p.canvas();
            int all = 0, got = 0;
            for (int x = 0; x < c.w; x++) for (int z = 0; z < c.d; z++) {
                long at = new BlockPos(x, 0, z).rotate(p.turn()).offset(p.x(), p.y(), p.z()).asLong();
                if (c.at(x, 0, z) == null || !walk.fits(at) || !walk.stands(at)) continue;
                all++;
                if (walk.reached.contains(at)) got++;
            }
            synchronized (parts) {
                int[] sum = parts.computeIfAbsent(p.name(), n -> new int[] {0, 0, 101});
                sum[0] += got; sum[1] += all; sum[2] = Math.min(sum[2], got * 100 / Math.max(1, all));
            }
            if (got * 2 < all || all == 0) wrong.add(seed + ": " + p.name() + " at " + p.x() + " " + p.y() + " " + p.z() + " turned " + p.turn() + ", " + got + " of " + all);
        }
        // and with the way through decontamination blocked, nobody gets further down
        for (Floor.Piece p : u.pieces) if (p.name().equals("decontamination")) for (int x = 0; x < p.canvas().w; x++) for (int z = 0; z < p.canvas().d; z++) for (int y = 0; y < 3; y++)
            walk.blocks.remove(new BlockPos(x, y, z).rotate(p.turn()).offset(p.x(), p.y(), p.z()).asLong());
        walk.reached.clear();
        walk.go(start);
        if (walk.reached.longStream().anyMatch(at -> BlockPos.getY(at) < Underground.HEIGHTS[1] + 5)) wrong.add(seed + ": there is a way round decontamination");
        return wrong;
    }

    public static int test(int layouts) {
        TreeMap<String, int[]> parts = new TreeMap<>();
        List<String> wrong = IntStream.range(0, layouts).parallel().boxed().flatMap(i -> {
            try {
                return look(i * 7919L + 13, parts).stream();
            } catch (RuntimeException e) {
                return java.util.stream.Stream.of(i + ": " + e);
            }
        }).toList();
        parts.forEach((name, n) -> Halcyon.LOGGER.info("WALK {}: {}% of the floor, at worst {}%", name, n[0] * 100 / Math.max(1, n[1]), n[2]));
        wrong.stream().limit(60).forEach(w -> Halcyon.LOGGER.info("WALK WRONG {}", w));
        Halcyon.LOGGER.info("WALK {} layouts, {} things wrong", layouts, wrong.size());
        return layouts;
    }

    /** Puts someone just inside a room, or into a hallway, looking down it. Which one, if there are several. */
    public static int visit(net.minecraft.server.level.ServerPlayer player, String name, int which) {
        net.minecraft.server.level.ServerLevel level = player.server.getLevel(com.halcyon.lift.Lift.ANNEX);
        if (level == null) return 0;
        boolean there = player.level() == level;
        int id = there ? Underground.id(player.getX()) : 0, epoch = there ? Underground.epoch(player.getZ()) : 0;
        Underground u = Underground.of(level.getSeed(), id, epoch);
        int[] at = null; // x, y, z, and which way to look
        if (name.equals("halls")) at = u.floors.get(which % 4).view(which / 4);
        else {
            List<int[]> all = new ArrayList<>();
            for (Floor floor : u.floors) for (Floor.Room room : floor.rooms) if (room.name.equals(name) && room.canvas != null) {
                Canvas.Way way = room.used.getFirst();
                int[] p = room.canvas.on(way.side(), way.along(), 0);
                BlockPos pos = new BlockPos(p[0] - room.w / 2, 0, p[1] - room.d / 2).rotate(room.turn);
                all.add(new int[] {floor.baseX + room.x + pos.getX(), floor.y, floor.baseZ + room.z + pos.getZ(), room.out(way).getOpposite().get2DDataValue()});
            }
            if (!all.isEmpty()) at = all.get(which % all.size());
        }
        if (at == null) return 0;
        player.teleportTo(level, Underground.middleX(id) + at[0] + .5, at[1], Underground.middleZ(epoch) + at[2] + .5, Direction.from2DDataValue(at[3]).toYRot(), 4);
        return 1;
    }

    /** One line for each piece, and then every block of floor: 0 rock, 1 something in the way, 2 free, and which piece it belongs to. */
    public static int map(net.minecraft.commands.CommandSourceStack source) {
        boolean there = source.getLevel().dimension() == com.halcyon.lift.Lift.ANNEX; // the one they stand in, or else the first there was
        Underground u = Underground.of(source.getLevel().getSeed(), there ? Underground.id(source.getPosition().x) : 0, there ? Underground.epoch(source.getPosition().z) : 0);
        Walk walk = new Walk(u);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < u.pieces.size(); i++) {
            Floor.Piece p = u.pieces.get(i);
            BlockPos far = new BlockPos(p.canvas().w - 1, 0, p.canvas().d - 1).rotate(p.turn());
            out.append("P ").append(i).append(' ').append(p.name()).append(' ').append(p.x()).append(' ').append(p.y()).append(' ').append(p.z()).append(' ').append(p.x() + far.getX()).append(' ').append(p.z() + far.getZ()).append('\n');
        }
        walk.blocks.long2ObjectEntrySet().fastForEach(e -> {
            int y = BlockPos.getY(e.getLongKey());
            for (int height : Underground.HEIGHTS) if (y == height) out.append("B ").append(BlockPos.getX(e.getLongKey())).append(' ').append(y).append(' ').append(BlockPos.getZ(e.getLongKey())).append(' ').append(walk.full(e.getLongKey())).append('\n');
        });
        try {
            Files.writeString(Path.of("annex-map.txt"), out);
        } catch (IOException e) {
            Halcyon.LOGGER.error("Could not write the map", e);
        }
        return 1;
    }
}
