package com.halcyon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/** Draws an item as large as fits in some room. Guns are of very different lengths and not in the middle of their models, so each thing is measured once. */
final class Fitted {
    private static final Map<Integer, Bounds> MEASURED = new LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer, Bounds> eldest) { return size() > 128; }
    };

    private Fitted() {}

    /** With its face towards +Z. It stands on the origin, or has its middle there. Returns how large it came out: across, up, deep. */
    static Vector3f draw(ItemStack item, Vector3f room, boolean stands, PoseStack stack, MultiBufferSource buffers, int light) {
        return draw(item, room, stands, false, stack, buffers, light);
    }

    /** @param every whether every vertex has to go through the buffers */
    static Vector3f draw(ItemStack item, Vector3f room, boolean stands, boolean every, PoseStack stack, MultiBufferSource buffers, int light) {
        Bounds is = MEASURED.computeIfAbsent(ItemStack.hashItemAndComponents(item), k -> measure(item));
        float size = Math.min(room.x / is.across(0), Math.min(room.y / is.across(1), room.z / is.across(2)));
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180));
        stack.scale(size, size, size);
        stack.translate(-is.middle(0), stands ? -is.low[1] : -is.middle(1), -is.middle(2));
        if (every) loose(() -> put(item, stack, buffers, light));
        else put(item, stack, buffers, light);
        stack.popPose();
        return new Vector3f(is.across(0), is.across(1), is.across(2)).mul(size);
    }

    /** TaCZ draws guns it has drawn before straight from the graphics card, unless they are in a display. */
    private static void loose(Runnable drawing) {
        com.tacz.guns.client.renderer.item.DisplayItemRenderContext.render(drawing);
    }

    private static void put(ItemStack item, PoseStack stack, MultiBufferSource buffers, int light) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemRenderer().renderStatic(item, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, stack, buffers, mc.level, 0);
    }

    /** Draws it to nowhere, to see how far it reaches. */
    private static Bounds measure(ItemStack item) {
        Bounds is = new Bounds();
        loose(() -> put(item, new PoseStack(), type -> new Ruler(is), LightTexture.FULL_BRIGHT));
        if (is.low[0] > is.high[0]) for (int i = 0; i < 3; i++) {
            is.low[i] = -0.5f;
            is.high[i] = 0.5f;
        }
        return is;
    }

    private static final class Bounds {
        final float[] low = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, high = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

        float across(int axis) { return Math.max(high[axis] - low[axis], 0.01f); }
        float middle(int axis) { return (high[axis] + low[axis]) / 2; }
        void add(int axis, float v) { low[axis] = Math.min(low[axis], v); high[axis] = Math.max(high[axis], v); }
    }

    private record Ruler(Bounds is) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { is.add(0, x); is.add(1, y); is.add(2, z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
