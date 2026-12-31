package com.halcyon.facility;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.util.RandomSource;

/** Every room and hallway by name. /halcyon piece puts one down to be looked at. */
public final class Pieces {
    public static final Map<String, Function<RandomSource, Canvas>> ALL = new LinkedHashMap<>();

    private static void halls(String floor, Canvas.Look look) {
        ALL.put(floor + "hall_straight", r -> Halls.straight(look, r));
        ALL.put(floor + "hall_corner", r -> Halls.corner(look, r));
        ALL.put(floor + "hall_tee", r -> Halls.tee(look, r));
        ALL.put(floor + "hall_crossing", r -> Halls.crossing(look, r));
        ALL.put(floor + "hall_collapsed", r -> Halls.collapsed(look, r));
        ALL.put(floor + "hall_checkpoint", r -> Halls.checkpoint(look, r));
        ALL.put(floor + "hall_overgrown", r -> Halls.overgrown(look, r));
    }

    static {
        halls("", Looks.HALL);
        halls("lab_", Looks.LAB_HALL);
        halls("garden_", Looks.GARDEN_HALL);
        halls("cell_", Looks.CELL_HALL);
        halls("works_", Looks.WORKS_HALL);
        halls("flesh_", Looks.FLESH);
        ALL.put("arrival", Quarters::arrival);
        ALL.put("atrium", Quarters::atrium);
        ALL.put("dorms", Quarters::dorms);
        ALL.put("washroom", Quarters::washroom);
        ALL.put("cafeteria", Quarters::cafeteria);
        ALL.put("kitchen", Quarters::kitchen);
        ALL.put("freezer", Quarters::freezer);
        ALL.put("generators", Quarters::generators);
        ALL.put("pumps", Quarters::pumps);
        ALL.put("safe_room", Quarters::safe);
        ALL.put("store", Quarters::store);
        ALL.put("nursery", Quarters::nursery);
        ALL.put("hideout", Quarters::hideout);
        ALL.put("stairwell", Quarters::stairwell);
        ALL.put("decontamination", Research::decontamination);
        ALL.put("specimens", Research::specimens);
        ALL.put("containment", Research::containment);
        ALL.put("medbay", Research::medbay);
        ALL.put("theatre", Research::theatre);
        ALL.put("library", Research::library);
        ALL.put("security", Research::security);
        ALL.put("servers", Research::servers);
        ALL.put("study", Research::study);
        ALL.put("listening", Research::listening);
        ALL.put("greenhouse", Gardens::greenhouse);
        ALL.put("racks", Gardens::racks);
        ALL.put("switchroom", Gardens::switchroom);
        ALL.put("fishery", Gardens::fishery);
        ALL.put("orchard", Gardens::orchard);
        ALL.put("compost", Gardens::compost);
        ALL.put("cellar", Gardens::cellar);
        ALL.put("bower", Gardens::bower);
        ALL.put("cellblock", Cells::cellblock);
        ALL.put("padded", Cells::padded);
        ALL.put("showers", Cells::showers);
        ALL.put("interrogation", Cells::interrogation);
        ALL.put("chapel", Cells::chapel);
        ALL.put("exercise", Cells::exercise);
        ALL.put("morgue", Cells::morgue);
        ALL.put("guardroom", Cells::guardroom);
        ALL.put("burrow", Cells::burrow);
        ALL.put("tunnel", Works::tunnel);
        ALL.put("valves", Works::valves);
        ALL.put("turbines", Works::turbines);
        ALL.put("reactor", Works::reactor);
        ALL.put("maze", Works::maze);
        ALL.put("shelter", Works::shelter);
        ALL.put("shrine", Works::shrine);
        ALL.put("vault", Works::vault);
        halls("deep_", Deep.HALL); // the flooded floor: whoever lays it out floods these with Deep.flood
        ALL.put("dive_station", r -> wet(Deep.diveStation(r)));
        ALL.put("surface_lock", r -> wet(Deep.surfaceLock(r)));
        ALL.put("flooded_dorms", r -> wet(Deep.dorms(r)));
        ALL.put("flooded_lab", r -> wet(Deep.lab(r)));
        ALL.put("flooded_store", r -> wet(Deep.store(r)));
        ALL.put("air_bell", r -> wet(Deep.airBell(r)));
        ALL.put("cistern", r -> wet(Deep.cistern(r)));
        ALL.put("sump", r -> wet(Deep.sump(r)));
        ALL.put("cavern", Core::cavern);
        ALL.put("pool", Core::pool);
        ALL.put("hoard", Core::hoard);
    }

    /** The same with the Weavers in it, to look at. */
    public static Canvas webbed(String name, long seed, float thick) {
        Canvas c = make(name, seed);
        Webs.dress(c, RandomSource.create(seed + 1), thick);
        return c;
    }

    public static Canvas make(String name, long seed) {
        return ALL.get(name).apply(RandomSource.create(seed));
    }

    /** A room of the flooded floor with its water in, as the floor would have it. */
    private static Canvas wet(Canvas c) { Deep.dress("", c); return c; }

    private Pieces() {}
}
