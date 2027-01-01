package com.halcyon.compat;

import com.halcyon.Halcyon;

/**
 * Mods that show the land far beyond the view distance: Distant Horizons and LOD Server Support. Around a floor of the Annex there is nothing
 * but solid rock without an end, which they would generate, store and send for everyone below. Their mixins ask here.
 */
public final class FarTerrain {
    private static boolean failed;

    private FarTerrain() {}

    /** A dimension by its name, as either of them writes it: some put a key and an @ in front. */
    public static boolean annex(@javax.annotation.Nullable String dimension) {
        return dimension != null && dimension.substring(dimension.indexOf('@') + 1).startsWith(Halcyon.MODID + ":annex_");
    }

    /** One of Distant Horizons' own levels. If their code has moved in another version, it is treated as any other. */
    public static boolean annexLevel(Object level) {
        if (failed) return false;
        try {
            Object wrapper = level.getClass().getMethod("getLevelWrapper").invoke(level);
            return annex((String) wrapper.getClass().getMethod("getDimensionName").invoke(wrapper));
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            Halcyon.LOGGER.warn("Could not keep Distant Horizons out of the Annex", e);
            return false;
        }
    }
}
