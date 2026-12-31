package com.halcyon.facility;

import static net.minecraft.core.Direction.NORTH;

import com.halcyon.registry.ModBlocks;
import net.minecraft.core.BlockPos;

/** What the other parts of the mod bring to the floors. Guests looks for this class by name, so the floors work without it. */
final class Joined {
    private Joined() {}

    static {
        Guests.KEEPERS.put("merchant", com.halcyon.entity.Quartermaster::keep);
        Guests.KEEPERS.put("nest", (level, at, facing, depth) -> com.halcyon.entity.BroodMother.nest(level, at, facing.toYRot()));
        Guests.KEEPERS.put("operating_table", (level, at, facing, depth) -> com.halcyon.entity.Surgeon.keep(level, at, facing));
        Guests.ROOMS.put("surgeon_theatre", r -> { // the theatre whose table is his
            Canvas c = Research.theatre(r);
            c.put(6, 0, 7, Canvas.AIR);
            c.put(6, 0, 8, Canvas.AIR);
            c.flat(ModBlocks.OPERATING_TABLE, 6, 0, 7, NORTH);
            c.marks.add(new Canvas.Mark("operating_table", new BlockPos(6, 0, 7)));
            return c;
        });
        Guests.RESIDENTS.put("The webs", java.util.List.of(com.halcyon.registry.ModEntities.WEAVER, com.halcyon.registry.ModEntities.WEAVERLING));
        Guests.DRESS.put("The webs", (name, c) -> { // silk over everything but where people mend themselves and rest
            if (name.equals("medbay") || name.equals("safe_room") || name.equals("arrival") || name.equals("elevator")) return;
            Webs.dress(c, net.minecraft.util.RandomSource.create(name.hashCode() * 31L + c.marks.size()), name.equals("halls") ? 0.35f : 0.6f);
        });
        // the flooded floor: its rooms lie six under the decks where its two elevators stop
        Guests.SUNK.put("Waterworks", 6);
        Guests.ROOMS.put("arrival@Waterworks", Deep::diveStation);
        Guests.ROOMS.put("elevator@Waterworks", Deep::surfaceLock);
        Guests.ROOMS.put("flooded_dorms", r -> drained(Deep.dorms(r))); // what gets something to do hung in it is flooded afterwards
        Guests.ROOMS.put("flooded_lab", r -> drained(Deep.lab(r)));
        Guests.ROOMS.put("cistern", r -> drained(Deep.cistern(r)));
        Guests.ROOMS.put("sump", r -> drained(Deep.sump(r)));
        Guests.ROOMS.put("flooded_store", Deep::store);
        Guests.ROOMS.put("air_bell", Deep::airBell);
        Guests.RESIDENTS.put("Waterworks", java.util.List.of(com.halcyon.registry.ModEntities.FATHOM, com.halcyon.registry.ModEntities.CLINGER));
        Guests.DRESS.put("Waterworks", (name, c) -> {
            switch (name) {
                case "arrival", "elevator", "air_bell", "flooded_store" -> {}
                case "cistern" -> Deep.flood(c, 8);
                default -> Deep.flood(c);
            }
        });
    }

    private static Canvas drained(Canvas c) {
        for (int y = -c.deep; y < c.h; y++) for (int z = -1; z <= c.d; z++) for (int x = -1; x <= c.w; x++) {
            net.minecraft.world.level.block.state.BlockState state = c.at(x, y, z);
            if (state == null) continue;
            if (state.is(net.minecraft.world.level.block.Blocks.WATER)) c.put(x, y, z, Canvas.AIR);
            else if (state.hasProperty(com.halcyon.deco.Wet.IN) && state.getValue(com.halcyon.deco.Wet.IN)) c.put(x, y, z, state.setValue(com.halcyon.deco.Wet.IN, false));
        }
        return c;
    }
}
