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
    /** The cells of doors that are locked. */
    private final LongOpenHashSet shut = new LongOpenHashSet();
    /** The doorways that are grown shut, for as long as nobody saws them open. */
    private final LongOpenHashSet grown = new LongOpenHashSet();

    private final Underground plan;

    private final int floor;

    /** One floor at a time: all twenty-five at once would not fit in memory. */
    private Walk(Underground u, int floor) {
        plan = u;
        this.floor = floor;
        int r = 720;
        for (int x = -r; x <= r; x += 16) for (int z = -r; z <= r; z += 16) u.paint(floor, x, z, (pos, state) -> blocks.put(pos.asLong(), state));
    }

    private static VoxelShape shape(BlockState s) { return s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }

    /** 0 can be gone through, 1 can be stood in although there is something low in it, 2 cannot. */
    private int full(long at) {
        BlockState s = blocks.get(at);
        if (s == null || shut.contains(at) || grown.contains(at)) return 2;
        if (s.is(BlockTags.CLIMBABLE) || s.getBlock() instanceof SlidingDoor || s.getBlock() instanceof com.halcyon.deco.BoneDoor || s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || s.is(ModBlocks.VENT_DUCT.get()) || s.is(ModBlocks.VENT_COVER.get())) return 0;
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
            long at = last = queue.dequeueLong();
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

    /** For lift/Meltdown: the real way from the reactor to the lift, in blocks, beside what Ruin takes it for. */
    public static int race(int layouts) {
        for (int i = 0; i < layouts; i++) {
            Underground u = new Underground(i * 7919L + 13);
            Walk walk = new Walk(u, Ruin.CORE);
            walk.far = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
            BlockPos box = u.things.reactor, from = null;
            for (BlockPos p : BlockPos.betweenClosed(box.offset(-2, 0, -2), box.offset(2, 0, 2))) if (walk.fits(p.asLong()) && walk.stands(p.asLong())) from = p.immutable();
            if (from == null) { Halcyon.LOGGER.info("RACE WRONG {} nowhere to stand", i); continue; }
            walk.go(from);
            int far = Direction.Plane.HORIZONTAL.stream().mapToInt(side -> walk.far.getOrDefault(new BlockPos(side.getStepX() * 4, Underground.HEIGHTS[Ruin.CORE], side.getStepZ() * 4).asLong(), 9999)).min().orElse(9999);
            Halcyon.LOGGER.info("RACE {}: {} blocks, taken for {}, {} seconds", i, far, Ruin.way(u), Ruin.seconds(u));
        }
        return layouts;
    }

    private it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap far;
    private long last;

    private void step(LongArrayFIFOQueue queue, long at) {
        if (fits(at) && stands(at) && reached.add(at)) {
            queue.enqueue(at);
            if (far != null) far.put(at, far.get(last) + 1);
        }
    }

    /** Goes on with what was found on the floors above, and only through doors that what has been found by then would open. Says what is wrong, and leaves in have what there is to take along. */
    private List<String> solve(java.util.Set<String> have) {
        List<String> wrong = new ArrayList<>();
        Underground u = plan;
        Furnishing things = u.things;
        Theme theme = Theme.of(floor);
        Direction out = plan.arrives[floor] == null ? Direction.SOUTH : plan.arrives[floor];
        BlockPos start = new BlockPos(out.getStepX() * 4, Underground.HEIGHTS[floor], out.getStepZ() * 4);
        java.util.Map<Long, String> doors = new java.util.HashMap<>();
        things.data.long2ObjectEntrySet().forEach(e -> { if (e.getValue().contains("Needs") && Math.abs(BlockPos.getY(e.getLongKey()) - Underground.HEIGHTS[floor]) < 20) doors.put(e.getLongKey(), e.getValue().getString("Needs")); });
        blocks.long2ObjectEntrySet().fastForEach(e -> { if (e.getValue().getBlock() instanceof com.halcyon.deco.BoneDoor) grown.add(e.getLongKey()); }); // nobody may need what is behind them
        List<Furnishing.Task> jobs = things.jobs.stream().filter(t -> t.floor() == floor).toList();
        java.util.Set<BlockPos> taken = new java.util.HashSet<>();
        if (theme.trials()) { have.add("power" + floor); have.add("task" + floor); } // what is asked there is asked by Trials, and only its doors stand in between
        for (boolean more = true; more; ) {
            shut.clear();
            doors.forEach((at, needs) -> {
                boolean opens = have.contains("power" + floor);
                for (String part : needs.split("\\+")) opens &= part.equals("power") || part.startsWith("trial") || have.contains(part.equals("task") ? "task" + floor : part);
                if (opens) return;
                for (BlockPos c : BlockPos.betweenClosed(BlockPos.of(at).offset(-2, 0, -2), BlockPos.of(at).offset(2, 2, 2))) if (blocks.get(c.asLong()) != null && blocks.get(c.asLong()).getBlock() instanceof SlidingDoor) shut.add(c.asLong());
            });
            reached.clear();
            go(start);
            more = false;
            int fuses = 0;
            for (Furnishing.Find find : things.finds) if (find.floor() == floor && touched(find.at())) {
                if (find.item().equals("fuse")) fuses++;
                else if (taken.add(find.at())) { have.add(find.item()); have.add(find.item() + "#" + have.stream().filter(h -> h.startsWith(find.item() + "#")).count()); more = true; }
            }
            if (fuses >= theme.fuses && (theme.mode != Theme.Mode.POWER || jobs.size() == theme.many && jobs.stream().allMatch(t -> touched(t.at()))) && things.breakers[floor] != null && touched(things.breakers[floor])) more |= have.add("power" + floor);
            long got = jobs.stream().filter(t -> touched(t.at())).count();
            boolean ready = got == jobs.size() && (!theme.wired || have.contains("power" + floor));
            if (theme.wants != null) ready &= have.stream().filter(h -> h.startsWith(theme.wants + "#")).count() >= theme.many; // all of what they want put in has been found
            if (theme.mode == Theme.Mode.CODE) ready &= things.clues.stream().filter(t -> t.floor() == floor && touched(t.at())).count() == theme.many; // what the dials have to show can be read
            if (theme.kind.equals(Tasks.VEIN)) ready &= things.clues.stream().filter(t -> t.floor() == floor && touched(t.at())).count() == Furnishing.CARDS && things.finds.stream().filter(f -> f.floor() == floor && f.item().equals("blood_bag") && touched(f.at())).count() == theme.many + 2;
            int expected = switch (theme.mode) { case NONE -> 0; case SAMPLE -> 2; case KEYS -> 1; default -> theme.many; };
            if (theme.mode != Theme.Mode.NONE && (theme.mode == Theme.Mode.SAMPLE ? jobs.size() >= expected : jobs.size() == expected) && ready) more |= have.add("task" + floor);
        }
        if (floor == 0 && things.finds.stream().noneMatch(f -> f.item().equals("flashlight") && touched(f.at()))) wrong.add("no flashlight");
        if (!have.contains("power" + floor)) wrong.add("no way to get the power of floor " + floor + " (" + theme.name + "), fuses " + things.finds.stream().filter(f -> f.item().equals("fuse") && f.floor() == floor).map(f -> f.room() + (touched(f.at()) ? "" : " NOT REACHED")).toList() + ", breaker " + (things.breakers[floor] == null ? "none" : touched(things.breakers[floor]) ? "reached" : "not reached"));
        if (theme.mode != Theme.Mode.NONE && !have.contains("task" + floor)) wrong.add("no way to do the task of floor " + floor + " (" + theme.name + "): " + jobs.size() + " places, " + jobs.stream().filter(t -> touched(t.at())).count() + " reached, clues " + things.clues.stream().filter(t -> t.floor() == floor).map(t -> touched(t.at()) ? "y" : "n").toList() + ", has " + have.stream().filter(h -> !h.contains("#") && !h.startsWith("power") && !h.startsWith("task")).toList());
        for (Theme.Hide hide : theme.hides) if (!have.contains(hide.item())) wrong.add("no way to get " + hide.item() + " on floor " + floor + " (" + theme.name + ")");
        if (floor < Underground.FLOORS - 1 && (plan.cars[floor] == null || !reached.contains((plan.carFacing[floor] == plan.carOut(floor) ? plan.cars[floor].relative(plan.carFacing[floor], 4) : plan.cars[floor]).asLong()))) wrong.add("no way into the elevator of floor " + floor + " (" + theme.name + "), doors " + doors.values());
        if (!shut.isEmpty()) wrong.add("doors stay shut on floor " + floor + " (" + theme.name + "): " + doors.values());
        if (!grown.isEmpty() && !have.contains("bone_saw")) wrong.add("no saw for the grown doors by floor " + floor);
        if (!grown.isEmpty() && things.finds.stream().noneMatch(f -> f.item().equals("bone_saw") && f.floor() == floor && touched(f.at()))) wrong.add("no saw on floor " + floor + " (" + theme.name + ")");
        for (BlockPos at : things.grown) if (floor(at.getY()) == floor && java.util.Arrays.stream(new int[] {-1, 0, 1}).noneMatch(dx -> java.util.stream.IntStream.rangeClosed(-1, 1).anyMatch(dz -> reached.contains(at.offset(dx, 0, dz).asLong())))) wrong.add("nobody gets to the grown door on floor " + floor);
        shut.clear();
        grown.clear();
        return wrong;
    }

    private boolean touched(BlockPos at) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -2, -1), at.offset(1, 1, 1))) if (reached.contains(p.asLong())) return true;
        return false;
    }

    /** What cannot be reached, and how much of each piece can. */
    private static List<String> look(long seed, TreeMap<String, int[]> parts) {
        List<String> wrong = new ArrayList<>();
        Underground u = new Underground(seed);
        java.util.Set<String> have = new java.util.HashSet<>();
        for (int floor = 0; floor < Underground.FLOORS; floor++) {
            Walk walk = new Walk(u, floor);
            int height = Underground.HEIGHTS[floor];
            for (Direction side : Direction.Plane.HORIZONTAL) { // the lift may face any way
                if (u.arrives[floor] != null && u.arrives[floor] != side) continue;
                BlockPos start = new BlockPos(side.getStepX() * 4, height, side.getStepZ() * 4);
                if (!walk.fits(start.asLong())) wrong.add(seed + ": the lift is shut in to the " + side + " on floor " + floor);
            }
            Direction out = u.arrives[floor] == null ? Direction.SOUTH : u.arrives[floor];
            BlockPos start = new BlockPos(out.getStepX() * 4, height, out.getStepZ() * 4);
            walk.go(start);
            for (Floor.Piece p : u.floors.get(floor).pieces()) {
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
                if (got * 2 < all || all == 0) wrong.add(seed + ": " + p.name() + " on floor " + floor + " at " + p.x() + " " + p.z() + " turned " + p.turn() + ", " + got + " of " + all);
            }
            walk.reached.clear();
            for (String w : walk.solve(have)) wrong.add(seed + ": " + w);
            synchronized (parts) {
                int[] n = parts.computeIfAbsent(String.format("boxes on floor %02d", floor), k -> new int[] {0, 0, 9999}); n[0] += u.things.boxes[floor]; n[1] += 100; n[2] = Math.min(n[2], u.things.boxes[floor]);
            }
            if (floor > 0) continue;
            // and with the way through decontamination blocked, nobody gets to the elevator
            for (Floor.Piece p : u.floors.get(0).pieces()) if (p.name().equals("decontamination")) for (int x = 0; x < p.canvas().w; x++) for (int z = 0; z < p.canvas().d; z++) for (int y = 0; y < 3; y++)
                walk.blocks.remove(new BlockPos(x, y, z).rotate(p.turn()).offset(p.x(), p.y(), p.z()).asLong());
            walk.reached.clear();
            walk.go(start);
            if (u.cars[0] != null && walk.reached.contains(u.cars[0].asLong())) wrong.add(seed + ": there is a way round decontamination");
        }
        if (!have.contains("task" + Ruin.CORE)) wrong.add(seed + ": the reactor cannot be set off, has " + have);
        return wrong;
    }

    /** For a check: opens every box of so many layouts and writes down what a floor has in it. The rounds are worth the damage they do from the weakest gun that takes them. */
    public static int loot(net.minecraft.server.level.ServerPlayer player, int layouts) {
        var server = player.server;
        java.util.Map<String, Float> damage = new java.util.HashMap<>(); // the weakest gun of each calibre
        com.tacz.guns.api.TimelessAPI.getAllCommonGunIndex().forEach(e -> damage.merge("" + e.getValue().getGunData().getAmmoId(), e.getValue().getBulletData().getDamageAmount(), Math::min));
        java.util.Set<String> seen = new java.util.TreeSet<>();
        double[][] n = new double[Underground.FLOORS][9];
        for (int i = 0; i < layouts; i++) for (var e : new Underground(i * 7919L + 13).things.data.long2ObjectEntrySet()) {
            BlockPos at = BlockPos.of(e.getLongKey());
            String table = e.getValue().getString("LootTable");
            if (!e.getValue().getString("id").equals("halcyon:storage")) continue;
            int floor = Math.clamp(Math.round((Underground.HEIGHTS[0] - at.getY()) / 40f), 0, Underground.FLOORS - 1);
            n[floor][0]++;
            if (table.isEmpty()) continue;
            net.minecraft.server.level.ServerLevel level = server.getLevel(com.halcyon.lift.Lift.floor(floor));
            var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, new Annex.Place(level, 0, 0, floor).real(at).getCenter())
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, player).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
            var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, net.minecraft.resources.ResourceLocation.parse(table));
            var rolled = server.reloadableRegistries().getLootTable(key).getRandomItems(params, e.getValue().getLong("LootTableSeed"));
            if (rolled.isEmpty()) n[floor][8]++;
            for (net.minecraft.world.item.ItemStack s : rolled) {
                String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
                if (com.tacz.guns.api.item.IGun.getIGunOrNull(s) instanceof com.tacz.guns.api.item.IGun gun) { n[floor][1]++; seen.add("gun " + gun.getGunId(s)); }
                else if (com.tacz.guns.api.item.IAmmo.getIAmmoOrNull(s) instanceof com.tacz.guns.api.item.IAmmo ammo) { n[floor][2] += s.getCount(); n[floor][3] += s.getCount() * damage.getOrDefault("" + ammo.getAmmoId(s), 0f); seen.add("ammo " + ammo.getAmmoId(s)); }
                else if (id.startsWith("tacz:")) n[floor][4]++;
                else if (id.contains("fracturepoint") || s.getItem() instanceof net.minecraft.world.item.ArmorItem) { n[floor][5]++; seen.add(id); }
                else if (s.has(net.minecraft.core.component.DataComponents.FOOD)) n[floor][6] += s.getCount();
                else if (s.is(com.halcyon.registry.ModItems.SOLVENT) || s.is(com.halcyon.registry.ModItems.CURE) || s.is(com.halcyon.registry.ModItems.TRAUMA_KIT)) n[floor][7]++;
                else seen.add(id);
            }
        }
        for (int f = 0; f < n.length; f++) {
            for (int k = 0; k < 9; k++) n[f][k] /= layouts;
            Halcyon.LOGGER.info("LOOT {} {}", String.format("%2d %-14s", f + 1, Theme.of(f).name), String.format("boxes %.0f guns %.1f rounds %.0f worth %.0f parts %.1f gear %.1f food %.0f medicine %.1f empty %.0f", n[f][0], n[f][1], n[f][2], n[f][3], n[f][4], n[f][5], n[f][6], n[f][7], n[f][8]));
        }
        Halcyon.LOGGER.info("LOOT kinds {}: {}", seen.size(), seen);
        Halcyon.LOGGER.info("LOOT names that are not there: {}", com.halcyon.trade.Gear.missing());
        return 1;
    }

    public static int test(int layouts) {
        TreeMap<String, int[]> parts = new TreeMap<>();
        List<String> wrong = IntStream.range(0, layouts).parallel().boxed().flatMap(i -> {
            try {
                return look(i * 7919L + 13, parts).stream();
            } catch (RuntimeException e) {
                return java.util.stream.Stream.of(i + ": " + e + " at " + java.util.Arrays.stream(e.getStackTrace()).limit(4).map(t -> t.getFileName() + ":" + t.getLineNumber()).toList());
            }
        }).toList();
        parts.forEach((name, n) -> Halcyon.LOGGER.info("WALK {}: {}% of the floor, at worst {}%", name, n[0] * 100 / Math.max(1, n[1]), n[2]));
        wrong.stream().limit(60).forEach(w -> Halcyon.LOGGER.info("WALK WRONG {}", w));
        Halcyon.LOGGER.info("WALK {} grown doors in the first layout", new Underground(13).things.grown.size());
        int[] machines = {0, 0};
        for (int i = 0; i < layouts; i++) { // those that are only half as large, because something is beside them
            Underground u = new Underground(i * 7919L + 13);
            for (Furnishing.Task t : u.things.jobs) if (u.at(t.at().getX(), t.at().getY(), t.at().getZ()) instanceof BlockState s && s.is(ModBlocks.REPAIR_PANEL.get())) {
                Direction side = s.getValue(com.halcyon.deco.Prop.FACING).getClockWise();
                boolean wide = true;
                for (int k = -1; k <= 1; k++) for (int y = 0; y < 2; y++) if (k != 0 || y != 0) wide &= u.at(t.at().getX() + side.getStepX() * k, t.at().getY() + y, t.at().getZ() + side.getStepZ() * k) instanceof BlockState b && b.isAir();
                machines[0]++;
                if (!wide) machines[1]++;
            }
        }
        Halcyon.LOGGER.info("WALK {} machines, {} of them small", machines[0], machines[1]);
        int ducts = 0, safe = 0, safes = 0;
        for (int i = 0; i < Math.min(layouts, 20); i++) for (Floor floor : new Underground(i * 7919L + 13).floors) for (Floor.Room room : floor.rooms) {
            ducts += room.vents.size();
            if (room.name.equals("safe_room")) { safes++; if (!room.vents.isEmpty()) safe++; }
        }
        Halcyon.LOGGER.info("WALK duct mouths in rooms: {} a layout, {} of {} safe rooms have one", ducts / Math.min(layouts, 20), safe, safes);
        Halcyon.LOGGER.info("WALK {} layouts, {} things wrong", layouts, wrong.size());
        return layouts;
    }

    /** For lockdowns: seals off a part round many places of many layouts, and looks whether anyone gets out of it on foot. */
    public static int seals(int layouts) {
        int[] sum = new int[5]; // tries, shutters, crossings inside, wrong, the most shutters
        java.util.TreeMap<Integer, int[]> floors = new java.util.TreeMap<>(); // tries and wrong
        IntStream.range(0, layouts * Underground.FLOORS).parallel().forEach(n -> {
            int i = n / Underground.FLOORS, index = n % Underground.FLOORS;
            Underground u = new Underground(i * 7919L + 13);
            Floor floor = u.floors.get(index);
            Walk walk = new Walk(u, index);
            walk.blocks.long2ObjectEntrySet().fastForEach(e -> { if (e.getValue().is(ModBlocks.VENT_DUCT.get()) || e.getValue().is(ModBlocks.VENT_COVER.get())) walk.ducts.add(e.getLongKey()); });
            List<BlockPos> all = floor.crossings();
            for (int k = 0; k < 4; k++) {
                BlockPos from = all.get((k * 37 + i) % all.size());
                Floor.Section section = floor.section(from, Lockdown.REACH);
                if (section == null || Lockdown.flooded(u, section)) continue;
                walk.shut.clear();
                walk.shut.addAll(walk.ducts);
                for (Floor.Gate gate : section.gates()) for (BlockPos[] row : Lockdown.rows(u, gate)) for (BlockPos p : row) walk.shut.add(p.asLong());
                walk.reached.clear();
                walk.go(from);
                java.util.Set<BlockPos> inside = new java.util.HashSet<>(section.inside());
                List<BlockPos> out = all.stream().filter(p -> !inside.contains(p) && walk.reached.contains(p.asLong())).toList();
                boolean wrong = !out.isEmpty() || section.gates().isEmpty();
                synchronized (sum) {
                    sum[0]++; sum[1] += section.gates().size(); sum[2] += inside.size();
                    sum[4] = Math.max(sum[4], section.gates().size());
                    int[] here = floors.computeIfAbsent(index, x -> new int[2]);
                    here[0]++;
                    if (wrong) { sum[3]++; here[1]++; }
                }
                if (wrong) Halcyon.LOGGER.info("SEAL WRONG layout {} floor {} from {}: out at {}", i, index, from, out.isEmpty() ? "no shutters" : out.getFirst());
            }
        });
        floors.forEach((index, n) -> Halcyon.LOGGER.info("SEAL floor {} ({}): {} places, {} wrong", index, Theme.of(index).name, n[0], n[1]));
        Halcyon.LOGGER.info("SEAL {} places, {} shutters and {} crossings each, at most {} shutters, {} wrong", sum[0], sum[1] / Math.max(1, sum[0]), sum[2] / Math.max(1, sum[0]), sum[4], sum[3]);
        return layouts;
    }

    private final LongOpenHashSet ducts = new LongOpenHashSet();

    /** Puts someone just inside a room, or into a hallway, looking down it. Which one, if there are several. */
    /** Somewhere to stand or to float: on the flooded floor it is water. */
    private static boolean room(BlockState state) { return state.isAir() || state.is(net.minecraft.world.level.block.Blocks.WATER); }

    public static int visit(net.minecraft.server.level.ServerPlayer player, String name, int which) {
        boolean there = com.halcyon.lift.Lift.below(player.level());
        int id = there ? Underground.id(player.getX()) : 0, epoch = there ? Underground.epoch(player.getZ()) : 0;
        Underground u = Underground.of(player.server.getWorldData().worldGenOptions().seed(), id, epoch);
        int[] at = null; // x, y, z, and which way to look
        if (name.equals("car") || name.equals("incar")) { // before the doors of the car that goes down from a floor, or in it, looking at its button
            int floor = Math.min(which, Underground.FLOORS - 2);
            net.minecraft.server.level.ServerLevel level = player.server.getLevel(com.halcyon.lift.Lift.floor(floor));
            BlockPos car = u.cars[floor];
            if (level == null || car == null) return 0;
            Direction facing = u.carFacing[floor], right = facing.getClockWise();
            boolean in = name.equals("incar");
            net.minecraft.world.phys.Vec3 feet = net.minecraft.world.phys.Vec3.atBottomCenterOf(car.relative(facing, in ? 0 : 5).relative(right, in ? 0 : 2));
            net.minecraft.world.phys.Vec3 panel = net.minecraft.world.phys.Vec3.atCenterOf(in ? car.relative(right, 2).above().relative(facing, 2) : car.relative(right, 3).above().relative(facing, 4));
            if (in) panel = panel.add(facing.getStepX() * .45, 0, facing.getStepZ() * .45); else panel = panel.add(facing.getStepX() * -.45, 0, facing.getStepZ() * -.45);
            net.minecraft.world.phys.Vec3 look = panel.subtract(feet.add(0, 1.62, 0));
            player.teleportTo(level, Underground.middleX(id) + feet.x, Underground.LEVEL, Underground.middleZ(epoch) + feet.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)), (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
            return 1;
        }
        if (name.equals("find") || name.equals("breaker") || name.equals("lock") || name.equals("task") || name.equals("reactor") || name.equals("pump") || name.equals("note") || name.equals("card") || name.equals("vein") || name.equals("fuse") || name.equals("job")) {
            List<BlockPos> all = new ArrayList<>();
            int here = Math.max(0, com.halcyon.lift.Lift.index(player.level())); // "fuse" and "job" count on the floor they stand on
            if (name.equals("fuse")) for (Furnishing.Find f : u.things.finds) { if (f.floor() == here && f.item().contains("fuse")) { all.add(f.at()); if (all.size() - 1 == which) Halcyon.LOGGER.info("CHECK fuse {} on floor {} is in the {}", which, here, f.room()); } }
            if (name.equals("job")) for (Furnishing.Task t : u.things.jobs) { if (t.floor() == here) { all.add(t.at()); if (all.size() - 1 == which) Halcyon.LOGGER.info("CHECK job {} on floor {} is {} {}", which, here, t.kind(), t.bit()); } }
            if (name.equals("find")) for (Furnishing.Find f : u.things.finds) { all.add(f.at()); if (all.size() - 1 == which) Halcyon.LOGGER.info("CHECK find {} is {} on floor {}", which, f.item(), f.floor()); }
            else if (name.equals("fuse") || name.equals("job")) { }
            else if (name.equals("note")) all.addAll(u.things.notes);
            else if (name.equals("vein")) u.things.jobs.stream().filter(t -> t.kind().equals(Tasks.VEIN)).forEach(t -> all.add(t.at()));
            else if (name.equals("card")) u.things.clues.stream().filter(t -> t.kind().equals("card")).forEach(t -> all.add(t.at()));
            else if (name.equals("breaker")) all.addAll(java.util.Arrays.asList(u.things.breakers));
            else if (name.equals("reactor")) all.add(u.things.reactor);
            else if (name.equals("pump")) for (int bit : u.things.order) u.things.jobs.stream().filter(t -> t.kind().equals("pump") && t.bit() == bit).forEach(t -> all.add(t.at())); // in the order they want
            else if (name.equals("task")) for (Furnishing.Task t : u.things.jobs) { all.add(t.at()); if (all.size() - 1 == which) Halcyon.LOGGER.info("CHECK task {} is {} {} on floor {}", which, t.kind(), t.bit(), t.floor()); }
            else for (Floor.Piece p : u.pieces) p.canvas().data.forEach((local, tag) -> { if (tag.contains("Needs")) {
                BlockPos door = p.at(local); // the terminal that asks for it, and not the one that lets people out
                BlockPos.betweenClosedStream(door.offset(-5, 1, -5), door.offset(5, 1, 5)).filter(q -> u.at(q.getX(), q.getY(), q.getZ()) instanceof BlockState s && s.is(ModBlocks.DOOR_TERMINAL.get())
                        && !(u.things.data.get(q.asLong()) instanceof net.minecraft.nbt.CompoundTag t && t.getBoolean("Free"))).findFirst().ifPresent(q -> all.add(q.immutable()));
            } });
            if (which >= all.size()) return 0;
            BlockPos to = all.get(which);
            List<Direction> sides = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
            if (u.at(to.getX(), to.getY(), to.getZ()) instanceof BlockState b && b.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)) { // from in front
                Direction front = b.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
                sides.remove(front);
                sides.addFirst(front);
            }
            for (Direction side : sides) for (int r = 1; r < 4; r++) for (int y = -1; y <= 0; y++) {
                if (name.equals("note") && !(u.at(to.getX() + side.getStepX(), to.getY(), to.getZ() + side.getStepZ()) instanceof BlockState next && next.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty())) continue; // not from behind a wall
                BlockPos stand = to.relative(side, r).above(y);
                if (u.at(stand.getX(), stand.getY() - 1, stand.getZ()) instanceof BlockState floor && floor.isAir() || !(u.at(stand.getX(), stand.getY(), stand.getZ()) instanceof BlockState a && room(a) && u.at(stand.getX(), stand.getY() + 1, stand.getZ()) instanceof BlockState b && room(b))) continue;
                net.minecraft.world.phys.Vec3 feet = net.minecraft.world.phys.Vec3.atBottomCenterOf(stand), look = (name.equals("note") && u.at(to.getX(), to.getY(), to.getZ()).getValue(com.halcyon.deco.Fixture.FACE) == net.minecraft.world.level.block.state.properties.AttachFace.FLOOR ? net.minecraft.world.phys.Vec3.atBottomCenterOf(to) : net.minecraft.world.phys.Vec3.atCenterOf(to)).subtract(feet.add(0, 1.62, 0));
                int floor = floor(stand.getY());
                net.minecraft.server.level.ServerLevel level = player.server.getLevel(com.halcyon.lift.Lift.floor(floor));
                if (level == null) return 0;
                player.teleportTo(level, Underground.middleX(id) + feet.x, Underground.realY(stand.getY(), floor), Underground.middleZ(epoch) + feet.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)), (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
                return 1;
            }
            return 0;
        }
        if (name.equals("bone")) { // before a doorway that has grown shut
            if (which >= u.things.grown.size()) return 0;
            BlockPos door = u.things.grown.get(which);
            at = new int[] {door.getX(), door.getY(), door.getZ(), 0};
            Direction out = u.at(door.getX(), door.getY(), door.getZ()).getValue(com.halcyon.deco.BoneDoor.FACING);
            at = new int[] {door.getX() + out.getStepX() * 3, door.getY(), door.getZ() + out.getStepZ() * 3, out.getOpposite().get2DDataValue()};
            Halcyon.LOGGER.info("CHECK bone door {} of {} is on floor {} at the {}", which, u.things.grown.size(), floor(door.getY()), u.room(door));
        } else if (name.equals("halls")) at = u.floors.get(which % Underground.HEIGHTS.length).view(which / Underground.HEIGHTS.length);
        else {
            List<int[]> all = new ArrayList<>();
            boolean vent = name.equals("vent"); // inside a room, a little way from the mouth of one of its ducts
            for (Floor floor : u.floors) for (Floor.Room room : floor.rooms) if ((vent ? !room.vents.isEmpty() : room.name.equals(name)) && room.canvas != null) {
                Canvas.Way way = vent ? room.vents.getFirst() : room.used.getFirst();
                int[] p = room.canvas.on(way.side(), way.along(), vent ? 3 : 0);
                BlockPos pos = new BlockPos(p[0] - room.w / 2, 0, p[1] - room.d / 2).rotate(room.turn);
                all.add(new int[] {floor.baseX + room.x + pos.getX(), floor.y, floor.baseZ + room.z + pos.getZ(), (vent ? room.out(way) : room.out(way).getOpposite()).get2DDataValue()});
            }
            if (!all.isEmpty()) at = all.get(which % all.size());
        }
        if (at == null) return 0;
        int floor = floor(at[1]);
        net.minecraft.server.level.ServerLevel level = player.server.getLevel(com.halcyon.lift.Lift.floor(floor));
        if (level == null) return 0;
        player.teleportTo(level, Underground.middleX(id) + at[0] + .5, Underground.realY(at[1], floor), Underground.middleZ(epoch) + at[2] + .5, Direction.from2DDataValue(at[3]).toYRot(), 4);
        return 1;
    }

    /** Which floor a height of the plan belongs to. */
    private static int floor(int y) {
        return Math.clamp((Underground.HEIGHTS[0] - y + 20) / 40, 0, Underground.FLOORS - 1);
    }

    /** One line for each piece, and then every block of floor: 0 rock, 1 something in the way, 2 free, and which piece it belongs to. */
    public static int map(net.minecraft.commands.CommandSourceStack source) {
        boolean there = com.halcyon.lift.Lift.below(source.getLevel()); // the one they stand in, or else the first there was
        Underground u = Underground.of(source.getLevel().getSeed(), there ? Underground.id(source.getPosition().x) : 0, there ? Underground.epoch(source.getPosition().z) : 0);
        Walk walk = new Walk(u, Math.max(0, com.halcyon.lift.Lift.index(source.getLevel())));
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
