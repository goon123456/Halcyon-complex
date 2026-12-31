package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.lift.Lift;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.joml.Matrix4f;

/**
 * What does not work in the Annex: maps show static, and nobody has a name over their head. The mixins for the map mods ask here
 * whether to draw, and hand over the place their map would have been in.
 */
public final class Jammed {
    private static final int SIZE = 128, FRAME = 45; // pixels, and milliseconds that each picture stays
    private static final RandomSource RANDOM = RandomSource.create();
    @Nullable private static DynamicTexture noise;
    private static long drawn;
    private static float slideX, slideY;

    private Jammed() {}

    public static boolean on() {
        return Lift.below(Minecraft.getInstance().level);
    }

    static void onName(RenderNameTagEvent event) {
        if (on()) event.setCanRender(TriState.FALSE);
    }

    /** The maps that fill the screen. */
    static void onScreen(ScreenEvent.Render.Pre event) {
        if (!on() || !map(event.getScreen())) return;
        GuiGraphics gui = event.getGuiGraphics();
        draw(gui, 0, 0, gui.guiWidth(), gui.guiHeight(), false);
        event.setCanceled(true);
    }

    private static boolean map(Screen screen) {
        return switch (screen.getClass().getName()) {
            case "xaero.map.gui.GuiMap", "journeymap.client.ui.fullscreen.Fullscreen", "com.mamiyaotaru.voxelmap.persistent.GuiPersistentMap" -> true;
            case "dev.ftb.mods.ftblibrary.ui.ScreenWrapper" -> { // all of FTB's windows are one of these, with the real one inside
                String inside = String.valueOf(look(screen, "getGui()", "getClass()", "getName()"));
                yield inside.equals("dev.ftb.mods.ftbchunks.client.gui.LargeMapScreen") || inside.equals("dev.ftb.mods.ftbchunks.client.gui.ChunkScreen");
            }
            default -> false;
        };
    }

    /** Static in the place of a map, in a thin dark frame. */
    public static void draw(GuiGraphics gui, float x, float y, float w, float h, boolean round) {
        if (w <= 0 || h <= 0) return;
        renew();
        gui.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, noise.getId());
        boolean small = Math.max(w, h) < gui.guiWidth() * 0.9f;
        if (small) {
            RenderSystem.setShaderColor(0.10f, 0.10f, 0.11f, 1);
            shape(gui.pose().last().pose(), x, y, w, h, round);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            shape(gui.pose().last().pose(), x + 1.5f, y + 1.5f, w - 3, h - 3, round);
        } else {
            RenderSystem.setShaderColor(0.75f, 0.75f, 0.75f, 1);
            RandomSource pieces = RandomSource.create(drawn); // cut up, or it would be seen to repeat
            for (float top = y; top < y + h; top += 37) {
                slideY = pieces.nextFloat();
                for (float left = x; left < x + w; left += SIZE) {
                    slideX = pieces.nextFloat();
                    shape(gui.pose().last().pose(), left, top, Math.min(SIZE, x + w - left), Math.min(37, y + h - top), false);
                }
            }
            slideY = 0;
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
        RenderSystem.enableDepthTest();
    }

    private static void shape(Matrix4f at, float x, float y, float w, float h, boolean round) {
        BufferBuilder b;
        if (round) {
            b = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_TEX);
            corner(b, at, x + w / 2, y + h / 2);
            for (int i = 64; i >= 0; i--) corner(b, at, x + w / 2 + w / 2 * Mth.cos(i * Mth.TWO_PI / 64), y + h / 2 + h / 2 * Mth.sin(i * Mth.TWO_PI / 64)); // backwards, or it faces away
        } else {
            b = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            corner(b, at, x, y + h);
            corner(b, at, x + w, y + h);
            corner(b, at, x + w, y);
            corner(b, at, x, y);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** One pixel of the picture is one of the screen's units, over and over. */
    private static void corner(BufferBuilder b, Matrix4f at, float x, float y) {
        b.addVertex(at, x, y, 0).setUv(x / SIZE + slideX, y / SIZE + slideY);
    }

    /** A new picture: snow, bands rolling through it, and shreds of something that may have been a map. */
    private static void renew() {
        long now = Util.getMillis();
        if (noise == null) noise = new DynamicTexture(SIZE, SIZE, false); // it repeats, as no texture is told not to
        else if (now - drawn < FRAME) return;
        drawn = now;
        slideX = RANDOM.nextInt(SIZE) / (float) SIZE;
        slideY = 0;
        NativeImage image = noise.getPixels();
        if (image == null) return;
        float roll = now / 1400f;
        for (int y = 0; y < SIZE; y++) {
            float band = 0.62f + 0.38f * Mth.sin((y / (float) SIZE + roll) * Mth.TWO_PI) * Mth.sin((y * 3 / (float) SIZE - roll) * Mth.TWO_PI);
            if (RANDOM.nextInt(26) == 0) band *= 1.7f; // a line that tears
            if ((y & 1) == 0) band *= 0.82f;
            for (int x = 0; x < SIZE; x++) {
                float v = RANDOM.nextFloat();
                int grey = Math.min(255, (int) (18 + 190 * v * v * band));
                image.setPixelRGBA(x, y, FastColor.ABGR32.color(255, Math.min(255, grey + 6), grey, Math.max(0, grey - 4)));
            }
        }
        for (int i = 0; i < 7; i++) {
            int left = RANDOM.nextInt(SIZE), top = RANDOM.nextInt(SIZE), wide = 8 + RANDOM.nextInt(26), high = 2 + RANDOM.nextInt(5), kind = RANDOM.nextInt(3);
            for (int y = top; y < Math.min(SIZE, top + high); y++) {
                int torn = RANDOM.nextInt(7) - 3;
                for (int x = 0; x < wide; x++) {
                    float v = 0.55f + 0.45f * RANDOM.nextFloat();
                    int r = (int) (v * (kind == 0 ? 62 : kind == 1 ? 104 : 48)), g = (int) (v * (kind == 0 ? 96 : kind == 1 ? 86 : 66)), b = (int) (v * (kind == 0 ? 52 : kind == 1 ? 62 : 108));
                    image.setPixelRGBA(Math.floorMod(left + x + torn, SIZE), y, FastColor.ABGR32.color(255, b, g, r));
                }
            }
        }
        noise.upload();
    }

    // ---- looking into the map mods, none of which has to be installed

    /** Follows fields and methods ("name()") from one object to the next. Null if one of them is not there, as in another version of the mod. */
    @Nullable
    public static Object look(@Nullable Object from, String... path) {
        try {
            for (String step : path) {
                if (from == null) return null;
                Class<?> type = from instanceof Class<?> c ? c : from.getClass();
                Object owner = from instanceof Class<?> ? null : from;
                if (step.equals("getClass()")) from = type;
                else if (step.equals("getName()")) from = type.getName();
                else if (step.endsWith("()")) {
                    var method = type.getMethod(step.substring(0, step.length() - 2));
                    method.setAccessible(true);
                    from = method.invoke(owner);
                } else {
                    java.lang.reflect.Field field = null;
                    for (Class<?> c = type; field == null && c != null; c = c.getSuperclass()) {
                        for (var f : c.getDeclaredFields()) if (f.getName().equals(step)) field = f;
                    }
                    if (field == null) return null;
                    field.setAccessible(true);
                    from = field.get(owner);
                }
            }
            return from;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Something about a map that is slow to find out, looked up once a second. */
    public static final class Now {
        private final BooleanSupplier ask;
        private boolean last;
        private long at = Long.MIN_VALUE;

        public Now(BooleanSupplier ask) {
            this.ask = ask;
        }

        public boolean get() {
            long now = Util.getMillis() / 1000;
            if (now != at) {
                at = now;
                last = ask.getAsBoolean();
            }
            return last;
        }
    }

    /** Whether Xaero's map is set to be round. */
    public static final Now XAERO_ROUND = new Now(() -> {
        try {
            Object configs = look(Class.forName("xaero.common.HudMod"), "INSTANCE", "getHudConfigs()", "getClientConfigManager()");
            Object shape = look(Class.forName("xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions"), "SHAPE");
            if (configs == null || shape == null) return false;
            for (var m : configs.getClass().getMethods()) {
                if (m.getName().equals("getEffective") && m.getParameterCount() == 1 && m.getParameterTypes()[0].isInstance(shape)) return m.invoke(configs, shape) instanceof Integer i && i == 1;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Halcyon.LOGGER.debug("Could not tell the shape of the map", e);
        }
        return false;
    });
}
