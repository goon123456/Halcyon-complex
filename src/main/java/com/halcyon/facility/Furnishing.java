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
    /** How many fuses a floor needs, and the room its power comes from. */
    static final int[] FUSES = {2, 3, 3, 3, 3, 2};
    static final String[] SOURCES = {"generators", "switchroom", "servers", "guardroom", "turbines", "shelter"};
    /** How many things a floor wants done besides, see Tasks. For the Core they are the reactor's two keys. */
    static final int[] TASKS = {0, 3, 1, 2, 3, 2};
    record Task(String kind, BlockPos at, int floor, int bit) {}
    /** By every block that is one, and each of them once. */
    final Long2ObjectOpenHashMap<Task> tasks = new Long2ObjectOpenHashMap<>();
    final List<Task> jobs = new ArrayList<>();
    /** Which pump of the Works has to be started first, second and third. */
    final int[] order = {0, 1, 2};
    BlockPos reactor;
    private static final String[] TABLES = {"quarters", "gardens", "research", "cells", "works", "core"};
    /** Lit whatever happens: they have a battery. */
    private static final Set<String> OWN_POWER = Set.of("safe_room", "shelter");

    record Box(BlockPos at, BlockPos local, Floor.Piece piece) {}
    record Find(String item, BlockPos at, int floor, String room) {}

    final Long2ObjectOpenHashMap<CompoundTag> data = new Long2ObjectOpenHashMap<>();
    /** The dead lamps of each floor, by chunk. */
    final List<Map<Long, List<BlockPos>>> lamps = new ArrayList<>();
    final BlockPos[] breakers = new BlockPos[FUSES.length];
    final List<Find> finds = new ArrayList<>();
    final int[] boxes = new int[FUSES.length];

    Furnishing(Underground u, RandomSource random) {
        List<List<Box>> all = new ArrayList<>();
        for (int i = 0; i < FUSES.length; i++) { lamps.add(new java.util.HashMap<>()); all.add(new ArrayList<>()); }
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
                }
                if (state.getBlock() instanceof Storage && ((EntityBlock) state.getBlock()).newBlockEntity(BlockPos.ZERO, state) != null) all.get(p.floor()).add(new Box(p.at(local), local, p));
                if (state.is(ModBlocks.CONTROL_CONSOLE.get()) && breakers[p.floor()] == null && p.name().equals(SOURCES[p.floor()])) breaker(p, local);
            }
        }
        for (String[] want : new String[][] {{"valve", "1", "3"}, {"tank", "2", "1"}, {"analyser", "2", "1"}, {"lever", "3", "2"}, {"pump", "4", "3"}, {"reactor", "5", "1"}}) {
            int floor = Integer.parseInt(want[1]), many = Integer.parseInt(want[2]), got = 0;
            List<Floor.Piece> rooms = new ArrayList<>(u.pieces);
            Collections.shuffle(rooms, new java.util.Random(random.nextLong()));
            for (Floor.Piece p : rooms) for (Canvas.Mark mark : p.canvas().marks) if (mark.kind().equals(want[0])) {
                BlockPos local = mark.at(), at = p.at(local);
                boolean tall = want[0].equals("tank") || want[0].equals("reactor");
                if (p.floor() == floor && got < many && (p.room() == null || p.room().kind == Floor.Kind.OPEN)) {
                    Task task = new Task(want[0], at, floor, want[0].equals("tank") ? -1 : got++);
                    jobs.add(task);
                    tasks.put(at.asLong(), task);
                    if (tall) tasks.put(at.above().asLong(), task);
                    if (want[0].equals("reactor")) reactor = at;
                } else if (!tall && !want[0].equals("analyser")) p.canvas().put(local.getX(), local.getY(), local.getZ(), Canvas.AIR);
            }
        }
        for (int i = 2; i > 0; i--) { int j = random.nextInt(i + 1), t = order[i]; order[i] = order[j]; order[j] = t; }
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
            for (Box box : here) {
                CompoundTag t = new CompoundTag();
                t.putString("id", "halcyon:storage");
                t.putString("LootTable", "halcyon:annex/" + (box.piece().room() != null && (box.piece().room().kind == Floor.Kind.SHUT || box.piece().room().kind == Floor.Kind.HIDDEN) ? "vault_" : "") + TABLES[i]);
                t.putLong("LootTableSeed", random.nextLong() | 1);
                data.put(box.at().asLong(), t);
            }
            Floor floor = u.floors.get(i);
            Map<Floor.Piece, List<Box>> near = new LinkedHashMap<>(); // where people get without opening anything
            for (Box box : here) if (box.piece().room() == null ? !floor.buried(box.at()) : box.piece().room().kind == Floor.Kind.OPEN) near.computeIfAbsent(box.piece(), k -> new ArrayList<>()).add(box);
            if (i == 0) hide("flashlight", 1, i, only(here, "arrival"), random); // it is dark until they find the fuses
            if (i == 0) hide("id_tag", 1, i, only(near.values().stream().flatMap(List::stream).toList(), "dorms"), random); // decontamination wants to know who it lets through
            if (i == 3) hide("reactor_key", 1, i, near, random);
            if (i == 4) hide("reactor_key", 1, i, only(here, "vault"), random);
            if (i == 2) hide("red_keycard", 1, i, only(here, "security"), random);
            if (i == 4) {
                hide("blue_keycard", 1, i, near, random);
                hide("black_keycard", 1, i, only(here, "vault"), random);
            }
            near.keySet().removeIf(p -> p.name().equals(SOURCES[p.floor()]));
            hide("fuse", FUSES[i], i, near, random);
        }
    }

    private static Map<Floor.Piece, List<Box>> only(List<Box> all, String room) {
        Map<Floor.Piece, List<Box>> found = new LinkedHashMap<>();
        for (Box box : all) if (box.piece().name().equals(room)) found.computeIfAbsent(box.piece(), k -> new ArrayList<>()).add(box);
        return found;
    }

    private void breaker(Floor.Piece p, BlockPos local) {
        breakers[p.floor()] = p.at(local);
        p.canvas().data(local.getX(), local.getY(), local.getZ()).putBoolean("Breaker", true);
    }

    /** Puts something into as many boxes, each in another room for as long as there are any left. */
    private void hide(String item, int count, int floor, Map<Floor.Piece, List<Box>> where, RandomSource random) {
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
    private static boolean open(Box box) {
        Canvas c = box.piece().canvas();
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos at = box.local().relative(side);
            for (int down = 0; down < 2; down++) if (c.free(at.getX(), at.getY() - down, at.getZ()) && c.free(at.getX(), at.getY() - down + 1, at.getZ()) && c.at(at.getX(), at.getY() - down - 1, at.getZ()) instanceof BlockState floor && !floor.isAir()) return true;
        }
        return false;
    }

    /** The chunk something is in, for the middle of the lift's floor is always 8 into one. */
    static long chunk(BlockPos at) {
        return ChunkPos.asLong(at.getX() + 8 >> 4, at.getZ() + 8 >> 4);
    }
}
