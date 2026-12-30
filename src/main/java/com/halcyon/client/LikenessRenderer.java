package com.halcyon.client;

import com.halcyon.entity.Butcher;
import com.halcyon.entity.Guise;
import com.halcyon.entity.Likeness;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws the Likeness as the player it is a copy of, by the game's own player renderer, name and all, and then as itself. When it comes
 * out, the copy opens from the front: the face down the middle, then the chest, and then it slides off.
 */
public class LikenessRenderer extends ButcherRenderer<Likeness> {
    /** Every so often something moves under the skin, for so many ticks. */
    private static final int EVERY = 150, STIRS = 16;

    private static final class Skin {
        CompoundTag of;
        UUID who;
        GuiseRenderer.Borrowed body;
        @Nullable Vec3 shed;
        float shedYaw;
        int shedAge;
        @Nullable GuiseRenderer.Borrowed shedBody;
    }

    public LikenessRenderer(EntityRendererProvider.Context context) {
        super(context, "likeness", 0.5f);
    }

    /** Every tick, whether or not anyone is looking. */
    public static void tick(Likeness g) {
        if (!(g.clientHide instanceof Skin)) g.clientHide = new Skin();
        Skin skin = (Skin) g.clientHide;
        CompoundTag look = g.look();
        if (look.hasUUID("Owner") && !look.equals(skin.of) && g.level() instanceof ClientLevel level) {
            skin.of = look.copy();
            if (skin.body == null || !look.getUUID("Owner").equals(skin.who)) {
                skin.who = look.getUUID("Owner");
                skin.body = new GuiseRenderer.Borrowed(level, new GameProfile(skin.who, look.getString("Name")));
            }
            CompoundTag items = look.getCompound("Items");
            for (EquipmentSlot slot : EquipmentSlot.values()) skin.body.setItemSlot(slot, ItemStack.parseOptional(level.registryAccess(), items.getCompound(slot.getName())));
        }
        g.clientLook = skin.body;
        if (skin.body != null) {
            GuiseRenderer.follow(g, skin.body);
            skin.body.oAttackAnim = g.oAttackAnim;
            skin.body.attackAnim = g.attackAnim;
            skin.body.swingingArm = g.swingingArm;
            skin.body.setPose(g.crouching() ? Pose.CROUCHING : Pose.STANDING);
        }
        if (g.state() == Butcher.State.REVEAL) {
            if (g.clientStateAge <= 1 || skin.shed == null) {
                skin.shed = g.position();
                skin.shedYaw = g.yBodyRot;
                skin.shedBody = skin.body;
            }
            skin.shedAge = g.clientStateAge;
        } else if (skin.shed != null && ++skin.shedAge > GuiseRenderer.LIES) skin.shed = null;
        g.clientShed = skin.shed;
    }

    @Override
    public void render(Likeness g, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Skin skin = g.clientHide instanceof Skin s ? s : null;
        Butcher.State state = g.state();
        boolean out = state == Butcher.State.REVEAL, in = state == Butcher.State.DRESS;
        if (skin != null && skin.body != null && g.hidden()) {
            float stir = (g.tickCount + g.getId() * 37) % EVERY + partial;
            Vec3 crouched = g.crouching() ? new Vec3(0, -0.125, 0) : Vec3.ZERO; // the game's own renderer leaves this to the dispatcher
            stack.pushPose();
            stack.translate(crouched.x, crouched.y, crouched.z);
            if (stir < STIRS) stirring(skin.body, Mth.rotLerp(partial, g.yBodyRotO, g.yBodyRot), stir, g.getId() + (g.tickCount + g.getId() * 37) / EVERY, partial, stack, buffers, light);
            else GuiseRenderer.draw(skin.body, partial, stack, buffers, light);
            stack.popPose();
            return;
        }
        float t = Math.max(0, g.clientStateAge - 1 + partial);
        light = LastMoments.light(g, light);
        if (skin != null && skin.body != null && in) hide(g, skin.body, g.getPosition(partial), g.yBodyRot, 34 * (1 - Math.min(1, t / Guise.DRESS_TICKS)), 0, partial, stack, buffers, light);
        else if (skin != null && skin.shed != null && skin.shedBody != null) hide(g, skin.shedBody, skin.shed, skin.shedYaw, skin.shedAge - 1 + partial, 1, partial, stack, buffers, light);
        stack.pushPose();
        if (out || in) { // it is a little too big for them
            float at = out ? t : Guise.REVEAL_TICKS * (1 - Math.min(1, t / Guise.DRESS_TICKS));
            if (at < 5) {
                stack.popPose();
                return;
            }
            float small = Mth.lerp(LastMoments.ramp(at, 6, 24), 0.80f, 1);
            stack.scale(small, small, small);
        }
        super.render(g, yaw, partial, stack, buffers, light);
        stack.popPose();
    }

    private interface Bend {
        GuiseRenderer.Cut of(VertexConsumer to, Matrix4f here, Matrix4f back);
    }

    /** Draws somebody with every flat face cut up small and bent. */
    private static void bent(LivingEntity body, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light, Bend bend) {
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-yaw));
        Matrix4f here = new Matrix4f(stack.last().pose()), back = new Matrix4f(here).invert();
        stack.popPose();
        GuiseRenderer.draw(body, partial, stack, type -> {
            VertexConsumer to = buffers.getBuffer(type);
            return type.mode() == VertexFormat.Mode.QUADS && type.format() == DefaultVertexFormat.NEW_ENTITY ? bend.of(to, here, back) : to;
        }, light);
    }

    /** One lump, about as big as a fist, that goes from somewhere to somewhere else. */
    private static void stirring(LivingEntity body, float yaw, float t, int seed, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float k = t / STIRS, high = Mth.sin(k * Mth.PI);
        Vector3f from = new Vector3f(0.22f * Mth.sin(seed * 2.4f), 0.85f + 0.15f * Mth.sin(seed * 1.7f), 0.14f), to = new Vector3f(-0.18f * Mth.sin(seed * 2.4f + 1), 1.62f, 0.22f), at = from.lerp(to, k, new Vector3f());
        bent(body, yaw, partial, stack, buffers, light, (out, here, back) -> new GuiseRenderer.Cut(out, here, back, 0, 0, 1.8f, 0.6f) {
            @Override
            protected void bend(Vector3f q, float side) {
                float near = (float) Math.exp(-q.distanceSquared(at) / 0.016f) * high;
                q.z += 0.10f * near;
                q.x += (q.x - at.x) * 0.5f * near;
            }
        });
    }

    /** t: ticks since it began to open, on past the end of that for as long as it lies there. */
    private static void hide(Likeness g, GuiseRenderer.Borrowed body, Vec3 at, float yaw, float t, float shake, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Vec3 off = at.subtract(g.getPosition(partial));
        float was = body.yBodyRot, wasO = body.yBodyRotO, head = body.yHeadRot, headO = body.yHeadRotO, pitch = body.getXRot(), pitchO = body.xRotO;
        ItemStack main = body.getMainHandItem(), other = body.getOffhandItem();
        Pose pose = body.getPose();
        body.yBodyRot = body.yBodyRotO = yaw;
        body.yHeadRot = body.yHeadRotO = yaw + (t < 9 ? shake * 16 * Mth.sin(t * 2.3f) : 0);
        body.setXRot(0);
        body.xRotO = 0;
        body.setPose(Pose.STANDING);
        body.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY); // guns do not bend
        body.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        body.nameless = true;
        stack.pushPose();
        stack.translate(off.x, off.y, off.z);
        bent(body, yaw, partial, stack, buffers, light, (out, here, back) -> new Opened(out, here, back, t, shake));
        stack.popPose();
        body.nameless = false;
        body.setItemSlot(EquipmentSlot.MAINHAND, main);
        body.setItemSlot(EquipmentSlot.OFFHAND, other);
        body.setPose(pose);
        body.yBodyRot = was;
        body.yBodyRotO = wasO;
        body.yHeadRot = head;
        body.yHeadRotO = headO;
        body.setXRot(pitch);
        body.xRotO = pitchO;
    }

    private static final class Opened extends GuiseRenderer.Cut {
        Opened(VertexConsumer to, Matrix4f here, Matrix4f back, float t, float shake) {
            super(to, here, back, t, shake, 1.8f, 0.6f);
        }

        /** Two doors with the hinge at the back, the face before the rest, and after that a heap on either side. */
        @Override
        protected void bend(Vector3f q, float side) {
            float high = Mth.clamp(q.y / h, 0, 1.1f), push = shake * LastMoments.ramp(t, 0, 3) * (1 - LastMoments.ramp(t, 9, 15));
            float lump = 0.5f + 0.5f * Mth.sin(t * 2.9f + q.x * 11 + q.y * 7);
            q.x *= 1 + push * 0.30f * lump;
            q.z += push * 0.10f * lump * Math.signum(q.z);
            boolean face = q.y > 1.38f;
            float k = face ? LastMoments.ramp(t, 4, 12) : LastMoments.ramp(t, 9 + 5 * (0.77f - high), 18 + 5 * (0.77f - high)), angle = 1.75f * k, back = face ? -0.20f : -0.10f;
            float x = q.x, z = q.z - back, c = Mth.cos(angle), s = Mth.sin(angle);
            q.x = x * c + side * z * s;
            q.z = back - side * x * s + z * c;
            float flat = LastMoments.ramp(t, 15 + 4 * (1 - high), 28 + 3 * high), gone = shake * LastMoments.ramp(t, GuiseRenderer.LIES - 45, GuiseRenderer.LIES);
            q.x += side * flat * (0.12f + 0.55f * high);
            q.z -= flat * 0.10f * high;
            q.y = Mth.lerp(flat, q.y, 0.04f + 0.055f * (1 + Mth.sin(q.x * 13 + q.y * 9) * Mth.cos(q.z * 11 + q.y * 5)));
            q.y = Math.max(q.y, 0.012f) - 0.2f * gone;
        }
    }
}
