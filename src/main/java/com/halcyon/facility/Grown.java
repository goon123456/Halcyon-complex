package com.halcyon.facility;

import com.halcyon.deco.BoneDoor;
import com.halcyon.lift.Lifts;
import com.halcyon.lift.Meltdown;
import com.halcyon.lift.Purge;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/**
 * Which rooms flesh and bone have grown shut (deco/BoneDoor), and where the saw for them lies. Only rooms that nobody needs for the way down: what they
 * hold is better than elsewhere. The saw is on the same floor, somewhere that can be got to without it. It draws its own numbers, like {@link Writings}.
 */
public final class Grown {
    /** The first floor with one, counted from 0, and from where on there are two. */
    private static final int FIRST = 5, MORE = 14;
    /** Something lives there, or people do. */
    private static final Set<String> NEVER = Set.of("freezer", "theatre", "surgeon_theatre", "nest", "brood_ward");

    static void put(Underground u, long seed) {
        java.util.Random random = new java.util.Random(seed ^ 0x424F4E45);
        RandomSource source = RandomSource.create(seed ^ 0x534157);
        for (int i = FIRST; i < Underground.FLOORS; i++) {
            Theme theme = Theme.of(i);
            if (theme.maze() || theme.name.equals("Waterworks")) continue;
            List<Floor.Piece> rooms = new ArrayList<>();
            for (Floor.Piece p : u.floors.get(i).pieces()) if (fits(u, p)) rooms.add(p);
            Collections.shuffle(rooms, random);
            rooms = new ArrayList<>(rooms.subList(0, Math.min(rooms.size(), i < MORE ? 1 : 2)));
            Map<Floor.Piece, List<Furnishing.Box>> near = new LinkedHashMap<>();
            for (Furnishing.Box box : u.things.kept.get(i)) {
                Floor.Room room = box.piece().room();
                if (!rooms.contains(box.piece()) && (room == null ? !u.floors.get(i).buried(box.at()) : room.kind == Floor.Kind.OPEN)) near.computeIfAbsent(box.piece(), k -> new ArrayList<>()).add(box);
            }
            int before = u.things.finds.size();
            if (!rooms.isEmpty()) u.things.hide("bone_saw", 1, i, near, source);
            if (u.things.finds.size() == before) continue; // nowhere to leave a saw, so nothing that needs one
            for (Floor.Piece p : rooms) {
                Floor.Room room = p.room();
                room.grown = true;
                for (Canvas.Way way : room.used) for (int across = 0; across < 3; across++) for (int up = 0; up < 3; up++) {
                    BlockPos first = at(room.canvas, way, 0), here = BoneDoor.step(first, way.side(), across, up, 0);
                    room.canvas.put(here.getX(), here.getY(), here.getZ(), BoneDoor.part(way.side(), across, up));
                }
                for (Furnishing.Box box : u.things.kept.get(i)) if (box.piece().equals(p) && u.things.data.get(box.at().asLong()) instanceof CompoundTag tag && tag.contains("LootTable"))
                    tag.putString("LootTable", tag.getString("LootTable").replace("annex/vault_", "annex/").replace("annex/", "annex/vault_"));
                for (Canvas.Way way : room.used) u.things.grown.add(p.at(at(room.canvas, way, 1)));
            }
        }
    }

    private static BlockPos at(Canvas canvas, Canvas.Way way, int across) {
        int[] middle = canvas.on(way.side(), way.along(), -1);
        return BoneDoor.step(new BlockPos(middle[0], 0, middle[1]), way.side(), across - 1, 0, 0);
    }

    /** Whether nobody would miss it. */
    private static boolean fits(Underground u, Floor.Piece p) {
        Floor.Room room = p.room();
        if (room == null || room.kind != Floor.Kind.OPEN || room.canvas == null || room.used.isEmpty() || room.used.size() > 2 || !room.vents.isEmpty()) return false;
        if (Alive.SPARED.contains(p.name()) || NEVER.contains(p.name()) || p.name().equals(Furnishing.SOURCES[p.floor()])) return false;
        for (Canvas.Mark mark : room.canvas.marks) if (Guests.KEEPERS.containsKey(mark.kind()) || mark.kind().equals("elevator")) return false;
        Furnishing things = u.things;
        List<BlockPos> needed = new ArrayList<>(things.notes);
        things.finds.forEach(f -> needed.add(f.at()));
        things.jobs.forEach(t -> needed.add(t.at()));
        things.clues.forEach(t -> needed.add(t.at()));
        needed.add(things.breakers[p.floor()]);
        needed.add(things.reactor);
        BlockPos a = p.at(new BlockPos(-1, 0, -1)), b = p.at(new BlockPos(room.canvas.w, 0, room.canvas.d));
        for (BlockPos at : needed) if (at != null && Math.abs(at.getY() - p.y()) < 20 && at.getX() >= Math.min(a.getX(), b.getX()) && at.getX() <= Math.max(a.getX(), b.getX()) && at.getZ() >= Math.min(a.getZ(), b.getZ()) && at.getZ() <= Math.max(a.getZ(), b.getZ())) return false;
        for (Canvas.Way way : room.used) for (int across = 0; across < 3; across++) for (int up = 0; up < 3; up++) {
            BlockPos here = at(room.canvas, way, across);
            if (!(room.canvas.at(here.getX(), up, here.getZ()) instanceof net.minecraft.world.level.block.state.BlockState s) || !s.isAir()) return false;
        }
        return things.kept.get(p.floor()).stream().anyMatch(box -> box.piece().equals(p)); // and something to find in it
    }

    /** Whether everybody has to get out, and nothing may be in the way. */
    public static boolean freed(ServerLevel level, BlockPos pos) {
        Annex.Place place = Annex.place(level, pos);
        if (place == null) return false;
        Meltdown melt = Ruin.melt(place);
        Purge purge = Lifts.get(level.getServer()).purge(place.id());
        return melt != null && melt.running() || purge != null && purge.running() || Ruin.dark(place);
    }

    /** Whether a room can be walked into right now. */
    static boolean shut(Annex.Place place, Floor.Room room) {
        if (!room.grown) return false;
        Canvas.Way way = room.used.getFirst();
        int[] p = room.canvas.on(way.side(), way.along(), -1);
        BlockPos in = new BlockPos(p[0] - room.w / 2, 0, p[1] - room.d / 2).rotate(room.turn);
        Floor floor = place.plan().floors.get(place.floor());
        BlockPos at = place.real(new BlockPos(floor.baseX + room.x + in.getX(), floor.y, floor.baseZ + room.z + in.getZ()));
        var state = place.level().isLoaded(at) ? place.level().getBlockState(at) : null;
        return state == null || state.getBlock() instanceof BoneDoor && !state.getValue(BoneDoor.OPEN);
    }

    private Grown() {}
}
