package com.halcyon.facility;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.util.RandomSource;

/** Every room and hallway by name. /halcyon piece puts one down to be looked at. */
public final class Pieces {
    public static final Map<String, Function<RandomSource, Canvas>> ALL = new LinkedHashMap<>();

    static {
        ALL.put("hall_straight", Halls::straight);
        ALL.put("hall_corner", Halls::corner);
        ALL.put("hall_tee", Halls::tee);
        ALL.put("hall_crossing", Halls::crossing);
        ALL.put("hall_collapsed", Halls::collapsed);
        ALL.put("hall_checkpoint", Halls::checkpoint);
        ALL.put("hall_overgrown", Halls::overgrown);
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
    }

    public static Canvas make(String name, long seed) {
        return ALL.get(name).apply(RandomSource.create(seed));
    }

    private Pieces() {}
}
