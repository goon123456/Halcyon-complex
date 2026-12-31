package com.halcyon.facility;

import com.halcyon.deco.Lamp;
import com.halcyon.deco.SlidingDoor;
import com.halcyon.deco.Storage;
import com.halcyon.deco.Terminal;
import com.halcyon.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What is in an underground besides its walls: which lamps are dead until the power is back, where the fuses and keycards for that are,
 * and what the lockers and crates hold. Whatever a lock asks for is always on the near side of it.
 * Every place is counted from the middle of the lift's floor.
 */
final class Furnishing {
    /** How many cards say what blood is wanted. */
    static final int CARDS = 2;
    /** How many fuses a floor needs, the room its power comes from, and how many things it wants done besides: all from its Theme. */
    static final int[] FUSES = new int[Underground.FLOORS], TASKS = new int[Underground.FLOORS];
    static final String[] SOURCES = new String[Underground.FLOORS];
    static { for (int i = 0; i < Underground.FLOORS; i++) { FUSES[i] = Theme.of(i).fuses; TASKS[i] = Theme.of(i).steps(); SOURCES[i] = Theme.of(i).source; } }
    record Task(String kind, BlockPos at, int floor, int bit) {}
    /** By every block that is one, and each of them once. */
    final Long2ObjectOpenHashMap<Task> tasks = new Long2ObjectOpenHashMap<>();
    final List<Task> jobs = new ArrayList<>();
    /** Where what the dials have to show is written. */
    final List<Task> clues = new ArrayList<>();
    /** For the floors whose things want an order: which is first, second and so on. */
    final int[][] orders = new int[Underground.FLOORS][];
    /** For the floors with dials: what they have to show, four bits each. */
    final int[] codes = new int[Underground.FLOORS];
    /** For the floors whose machines run on blood: which kind, see com.halcyon.donor.BloodType. */
    final int[] bloods = new int[Underground.FLOORS];
    /** The order the pumps want, for Tasks. */
    int[] order = {0, 1, 2};
    /** What all of a floor's task done looks like in its number. */
    int goal(int floor) { return Theme.of(floor).mode == Theme.Mode.CODE ? codes[floor] : Theme.of(floor).bits(); }
    BlockPos reactor;
    /** Lit whatever happens: they have a battery. */
    private static final Set<String> OWN_POWER = Set.of("safe_room", "shelter");

    /** Rooms whose boxes hold what such a room would, on whatever floor: guns, medicine, food. */
    private static final Map<String, String> ROOMS = Map.of("guardroom", "guard", "security", "guard", "medbay", "medical", "ward", "medical", "pharmacy", "medical", "kitchen", "food", "pantry", "food", "cafeteria", "food", "coldstore", "food");

    record Box(BlockPos at, BlockPos local, Floor.Piece piece) {}
    record Find(String item, BlockPos at, int floor, String room) {}

    final Long2ObjectOpenHashMap<CompoundTag> data = new Long2ObjectOpenHashMap<>();
    /** The dead lamps of each floor, by chunk. */
    final List<Map<Long, List<BlockPos>>> lamps = new ArrayList<>();
    /** All the others that burn: those with a battery, and the alarms. They only go out when everything does. */
    final List<Map<Long, List<BlockPos>>> others = new ArrayList<>();
    /** The doors that slide, of every floor and by chunk. */
    final List<Map<Long, List<BlockPos>>> doors = new ArrayList<>();
    final BlockPos[] breakers = new BlockPos[FUSES.length];
    /** What somebody wrote, where it hangs or lies. Filled by Writings. */
    final List<BlockPos> notes = new ArrayList<>();
    final List<Find> finds = new ArrayList<>();
    final int[] boxes = new int[FUSES.length];
    /** All the boxes of each floor, and the doorways that have grown shut. */
    final List<List<Box>> kept = new ArrayList<>();
    final List<BlockPos> grown = new ArrayList<>();

    Furnishing(Underground u, RandomSource random) {
        List<List<Box>> all = new ArrayList<>();
        for (int i = 0; i < FUSES.length; i++) { lamps.add(new java.util.HashMap<>()); others.add(new java.util.HashMap<>()); doors.add(new java.util.HashMap<>()); all.add(new ArrayList<>()); }
        for (Floor.Piece p : u.pieces) {
            Canvas c = p.canvas();
            for (int y = -c.deep; y <= c.h; y++) for (int z = -1; z <= c.d; z++) for (int x = -1; x <= c.w; x++) {
                BlockState state = c.at(x, y, z);
                if (state == null || state.isAir()) continue;
                BlockPos local = new BlockPos(x, y, z);
                if (state.getBlock() instanceof Lamp lamp && lamp.kind() != Lamp.Kind.ALARM && !OWN_POWER.contains(p.name()) && !(p.name().equals("arrival") && y == 3)) {
                    c.put(x, y, z, state.setValue(Lamp.DEAD, true).setValue(Lamp.LIT, false));
                    BlockPos at = p.at(local);
                    lamps.get(p.floor()).computeIfAbsent(chunk(at), k -> new ArrayList<>()).add(at);
                } else if (state.getBlock() instanceof Lamp) {
                    BlockPos at = p.at(local);
                    others.get(p.floor()).computeIfAbsent(chunk(at), k -> new ArrayList<>()).add(at);
                }
                if (state.getBlock() instanceof SlidingDoor door && door.newBlockEntity(BlockPos.ZERO, state) != null) {
                    BlockPos at = p.at(local);
                    doors.get(p.floor()).computeIfAbsent(chunk(at), k -> new ArrayList<>()).add(at);
                }
                if (state.getBlock() instanceof Storage && ((EntityBlock) state.getBlock()).newBlockEntity(BlockPos.ZERO, state) != null) all.get(p.floor()).add(new Box(p.at(local), local, p));
                if (state.is(ModBlocks.CONTROL_CONSOLE.get()) && breakers[p.floor()] == null && p.name().equals(SOURCES[p.floor()])) breaker(p, local);
            }
        }
        for (int f = 0; f < Underground.FLOORS; f++) {
            Theme theme = Theme.of(f);
            int floor = f;
            String[][] wanted = switch (theme.mode) {
                case NONE, TRIALS -> new String[0][];
                case SAMPLE -> new String[][] {{"tank", "1"}, {"analyser", "1"}};
                case KEYS -> new String[][] {{"reactor", "1"}};
                case CODE -> new String[][] {{theme.kind, "" + theme.many}, {"clue", "" + theme.many}};
                case POWER -> java.util.Arrays.stream(theme.kinds()).map(k -> new String[] {k, "1"}).toArray(String[][]::new);
                default -> theme.kind.equals(Tasks.VEIN) ? new String[][] {{theme.kind, "" + theme.many}, {"card", "" + CARDS}} : new String[][] {{theme.kind, "" + theme.many}};
            };
            if (theme.mode == Theme.Mode.ORDER) {
                int[] order = new int[theme.many];
                for (int i = 0; i < order.length; i++) order[i] = i;
                for (int i = order.length - 1; i > 0; i--) { int j = random.nextInt(i + 1), t = order[i]; order[i] = order[j]; order[j] = t; }
                orders[f] = order;
                if (theme.kind.equals("pump")) this.order = order;
            }
            if (theme.mode == Theme.Mode.CODE) for (int i = 0; i < theme.many; i++) codes[f] |= 1 + random.nextInt(9) << 4 * i;
            if (theme.kind.equals(Tasks.VEIN)) bloods[f] = com.halcyon.donor.BloodType.ASKED[random.nextInt(com.halcyon.donor.BloodType.ASKED.length)];
            for (int kind = 0; kind < wanted.length; kind++) {
                String[] want = wanted[kind];
                int first = theme.mode == Theme.Mode.POWER ? kind : 0, many = Integer.parseInt(want[1]) + first, got = first; // there each kind has a bit of its own
                List<Floor.Piece> rooms = new ArrayList<>(u.floors.get(f).pieces());
                Collections.shuffle(rooms, new java.util.Random(random.nextLong()));
                for (Floor.Piece p : rooms) for (Canvas.Mark mark : p.canvas().marks) if (mark.kind().equals(want[0])) {
                    BlockPos local = mark.at(), at = p.at(local);
                    boolean tall = want[0].equals("tank") || want[0].equals("reactor"), clue = want[0].equals("clue"), dial = want[0].equals("dial");
                    if (got < many && (p.room() == null || p.room().kind == Floor.Kind.OPEN)) {
                        int bit = want[0].equals("tank") ? -1 : got++;
                        if (clue) { clues.add(new Task("clue", at, floor, bit)); data.put(at.asLong(), Jobs.sign(Jobs.letter(bit), Jobs.written(codes[floor] >> 4 * bit & 15, theme.name.equals("Solitary")))); continue; }
                        if (want[0].equals("card")) {
                            clues.add(new Task("card", at, floor, bit));
                            p.canvas().put(local.getX(), local.getY(), local.getZ(), p.canvas().at(local.getX(), local.getY(), local.getZ()).setValue(com.halcyon.donor.BloodCard.TYPE, bloods[floor]));
                            continue;
                        }
                        Task task = new Task(want[0], at, floor, bit);
                        jobs.add(task);
                        tasks.put(at.asLong(), task);
                        if (tall) tasks.put(at.above().asLong(), task);
                        if (want[0].equals("web")) { tasks.put(at.above().asLong(), task); tasks.put(at.below().asLong(), task); }
                        if (dial) data.put(at.above().asLong(), Jobs.sign(Jobs.letter(bit), "0"));
                        if (want[0].equals("reactor")) reactor = at;
                    } else if (!tall) {
                        p.canvas().put(local.getX(), local.getY(), local.getZ(), Canvas.AIR);
                        if (dial) p.canvas().put(local.getX(), local.getY() + 1, local.getZ(), Canvas.AIR);
                        if (want[0].equals("web")) for (int dy = -1; dy <= 1; dy += 2) p.canvas().put(local.getX(), local.getY() + dy, local.getZ(), Canvas.AIR);
                    }
                }
            }
        }
        for (Floor.Piece p : u.pieces) p.canvas().data.forEach((local, tag) -> {
            BlockState state = p.canvas().at(local.getX(), local.getY(), local.getZ());
            if (state == null) return;
            CompoundTag t = tag.copy();
            t.putString("id", state.getBlock() instanceof Terminal ? "halcyon:terminal" : state.getBlock() instanceof SlidingDoor ? "halcyon:sliding_door" : "halcyon:storage");
            data.put(p.at(local).asLong(), t);
        });
        for (int i = 0; i < FUSES.length; i++) {
            List<Box> here = all.get(i);
            boxes[i] = here.size();
            kept.add(here);
            for (Box box : here) {
                CompoundTag t = new CompoundTag();
                t.putString("id", "halcyon:storage");
                t.putString("LootTable", Theme.of(i).trials() && box.piece().name().equals("arrival") ? "halcyon:trials" : "halcyon:annex/" + (box.piece().room() != null && (box.piece().room().kind == Floor.Kind.SHUT || box.piece().room().kind == Floor.Kind.HIDDEN) ? "vault_" + Theme.of(i).table : ROOMS.getOrDefault(box.piece().name(), Theme.of(i).table)));
                t.putLong("LootTableSeed", random.nextLong() | 1);
                data.put(box.at().asLong(), t);
            }
            Floor floor = u.floors.get(i);
            Map<Floor.Piece, List<Box>> near = new LinkedHashMap<>(); // where people get without opening anything
            for (Box box : here) if (box.piece().room() == null ? !floor.buried(box.at()) : box.piece().room().kind == Floor.Kind.OPEN) near.computeIfAbsent(box.piece(), k -> new ArrayList<>()).add(box);
            List<Box> shut = here.stream().filter(box -> box.piece().room() != null && box.piece().room().kind == Floor.Kind.SHUT).toList();
            for (Theme.Hide hide : Theme.of(i).hides) hide(hide.item(), hide.count(), i, hide.room() == null ? near : hide.room().equals("shut") ? only(shut, null) : only(here, hide.room()), random);
            near.keySet().removeIf(p -> p.name().equals(SOURCES[p.floor()]));
            hide("fuse", FUSES[i], i, near, random);
            if (Theme.of(i).kind.equals(Tasks.VEIN)) { // for those who have other blood, or none to spare. Not every bag is the right one
                hide("blood_bag", Theme.of(i).many, i, near, random, bloods[i]);
                for (int k = 1; k <= 2; k++) hide("blood_bag", 1, i, near, random, bloods[i] ^ (random.nextBoolean() ? 7 : 4 | k));
            }
        }
    }

    private static Map<Floor.Piece, List<Box>> only(List<Box> all, @javax.annotation.Nullable String room) {
        Map<Floor.Piece, List<Box>> found = new LinkedHashMap<>();
        for (Box box : all) if (room == null || box.piece().name().equals(room)) found.computeIfAbsent(box.piece(), k -> new ArrayList<>()).add(box);
        return found;
    }

    private void breaker(Floor.Piece p, BlockPos local) {
        breakers[p.floor()] = p.at(local);
        p.canvas().data(local.getX(), local.getY(), local.getZ()).putBoolean("Breaker", true);
    }

    /** Puts something into as many boxes, each in another room for as long as there are any left. */
    void hide(String item, int count, int floor, Map<Floor.Piece, List<Box>> where, RandomSource random) { hide(item, count, floor, where, random, -1); }

    private void hide(String item, int count, int floor, Map<Floor.Piece, List<Box>> where, RandomSource random, int blood) {
        List<List<Box>> rooms = new ArrayList<>(where.values());
        Collections.shuffle(rooms, new java.util.Random(random.nextLong()));
        for (int i = 0, tries = 0; i < count && !rooms.isEmpty() && tries < 600; tries++) {
            List<Box> room = rooms.get(tries % rooms.size());
            Box box = room.get(random.nextInt(room.size()));
            CompoundTag t = data.get(box.at().asLong());
            if (t.contains("Items") || !open(box) || box.piece().name().equals("theatre")) continue; // some of those are up behind the glass
            CompoundTag thing = new CompoundTag();
            thing.putByte("Slot", (byte) (9 + random.nextInt(9)));
            thing.putString("id", "halcyon:" + item);
            thing.putInt("count", 1);
            if (blood >= 0) {
                CompoundTag parts = new CompoundTag();
                parts.putInt("halcyon:blood", blood);
                thing.put("components", parts);
            }
            ListTag items = new ListTag();
            items.add(thing);
            t.remove("LootTable");
            t.remove("LootTableSeed");
            t.put("Items", items);
            finds.add(new Find(item, box.at(), floor, box.piece().name()));
            i++;
        }
    }

    /** Whether there is room to stand in front of it. */
    /** Nothing in the way of an arm: air, or water on a flooded floor. */
    private static boolean clear(Canvas c, int x, int y, int z) {
        return c.free(x, y, z) || c.at(x, y, z) instanceof BlockState s && s.is(net.minecraft.world.level.block.Blocks.WATER);
    }

    private static boolean open(Box box) {
        Canvas c = box.piece().canvas();
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos at = box.local().relative(side);
            for (int down = 0; down < 2; down++) if (clear(c, at.getX(), at.getY() - down, at.getZ()) && clear(c, at.getX(), at.getY() - down + 1, at.getZ()) && c.at(at.getX(), at.getY() - down - 1, at.getZ()) instanceof BlockState floor && !floor.isAir()) return true;
        }
        return false;
    }

    /** The chunk something is in, for the middle of the lift's floor is always 8 into one. */
    static long chunk(BlockPos at) {
        return ChunkPos.asLong(at.getX() + 8 >> 4, at.getZ() + 8 >> 4);
    }
}
