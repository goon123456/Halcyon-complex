package com.halcyon.compat;

import com.google.common.collect.Iterables;
import com.halcyon.Halcyon;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;

/**
 * Nothing of ours is ever a dot on a minimap: whatever is registered under our name is left out, so a new creature needs no more
 * than that. MapRadarMixin puts this in front of the list that each map mod draws from.
 */
public final class Maps {
    private Maps() {}

    /** For something that passes for another mob. Missing from the map, it would give itself away. */
    public interface Disguised {
        /**
         * On the client: the mob to show in its place, or null to be hidden. It has to be alive, keep one UUID of its own and be
         * moved along every tick, since maps ask it where it is.
         */
        @Nullable
        Entity mapLook();
    }

    /** What a map may know about. It looks at the same list while it goes, and does not copy it. */
    public static Iterable<Entity> shown(Iterable<Entity> all) {
        return Iterables.filter(Iterables.transform(all, Maps::look), Objects::nonNull);
    }

    @Nullable
    private static Entity look(@Nullable Entity e) {
        if (e == null || !BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals(Halcyon.MODID)) return e;
        return e instanceof Disguised d ? d.mapLook() : null;
    }
}
