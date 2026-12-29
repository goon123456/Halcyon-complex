package com.halcyon.client;

import com.halcyon.Halcyon;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

/**
 * Asks Fracture Point, if it is installed, what the player is looking through. It has no interface for this, so anything that has
 * moved in another version is passed over: the goggles then work as they do without us, but the game still runs.
 */
public final class Goggles {
    private static final String THEIRS = "com.raiiiden.fracturepoint.";
    private static final MethodHandle THERMAL, HEAT;

    static {
        MethodHandle thermal = null, heat = null;
        if (ModList.get().isLoaded("fracturepoint")) {
            try {
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                Class<?> render = Class.forName(THEIRS + "client.vision.ThermalRender");
                thermal = lookup.findStatic(render, "isRendering", MethodType.methodType(boolean.class));
                heat = lookup.findStatic(render, "heatBuffer", MethodType.methodType(MultiBufferSource.class, MultiBufferSource.class, float.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                Halcyon.LOGGER.warn("This version of Fracture Point is not the one Halcyon knows, so its thermal goggles may not show the creatures", e);
            }
        }
        THERMAL = thermal;
        HEAT = heat;
    }

    private Goggles() {}

    /** Whether everything is being drawn by how warm it is. Everything alive is then handed other buffers, which only the game's own shaders understand. */
    public static boolean thermal() {
        try {
            return THERMAL != null && (boolean) THERMAL.invokeExact();
        } catch (Throwable e) {
            return false;
        }
    }

    /** For a body, which they do not know was alive until a moment ago. It takes a day to go cold. */
    static MultiBufferSource body(MultiBufferSource buffers, int age) {
        float left = 1 - age / 24000f;
        if (HEAT == null || left <= 0 || !thermal()) return buffers;
        try {
            return (MultiBufferSource) HEAT.invokeExact(buffers, 0.85f * left);
        } catch (Throwable e) {
            return buffers;
        }
    }

    /** Developer checks only: looks through these without wearing them. */
    static void hold(String name) {
        try {
            Class<?> vision = Class.forName(THEIRS + "pack.VisionDefinition");
            Object what = name.equals("off") ? null : Class.forName(THEIRS + "pack.PackContent").getMethod("vision", ResourceLocation.class).invoke(null, ResourceLocation.fromNamespaceAndPath("fracturepoint", name));
            Class.forName(THEIRS + "client.vision.VisionClient").getMethod("holdForTest", vision).invoke(null, what);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("vision needs -Pfracture", e);
        }
    }
}
