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
            if (name.equals("spinning_room")) { int n = 0; for (int y = 0; y < c.h; y++) for (int z = 0; z < c.d; z++) for (int x = 0; x < c.w; x++) if (c.at(x, y, z) != null && c.at(x, y, z).is(ModBlocks.SPIDER_SILK.get())) n++; com.halcyon.Halcyon.LOGGER.info("WEBS {} silk in {}x{}x{}", n, c.w, c.h, c.d); }
        });
    }
}
