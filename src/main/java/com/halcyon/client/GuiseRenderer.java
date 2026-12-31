package com.halcyon.client;

import com.halcyon.entity.Butcher;
import com.halcyon.entity.Guise;
import com.halcyon.entity.Worn;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws the Guise as whatever it is pretending to be, by the game's own model for that, and then as itself. When it comes out, the model
 * is caught on its way to the screen, cut into small pieces along its back, and laid open.
 */
public class GuiseRenderer extends ButcherRenderer<Guise> {
    /** How long an empty hide lies there. */
    static final int LIES = 160;

    private static final class Skin {
        CompoundTag of;
        LivingEntity body;
        /** The empty hide: where, turned how, and for how long. */
        @Nullable Vec3 shed;
        float shedYaw;
        int shedAge;
        /** Its walk, frozen as it was when it stopped being needed. */
        @Nullable LivingEntity shedBody;
    }

    public GuiseRenderer(EntityRendererProvider.Context context) {
        super(context, "guise", 0.5f);
    }

    /** Every tick, whether or not anyone is looking. */
    public static void tick(Guise g) {
        if (!(g.clientHide instanceof Skin)) g.clientHide = new Skin();
        Skin skin = (Skin) g.clientHide;
        if (!g.look().isEmpty() && !g.look().equals(skin.of) && g.level() instanceof ClientLevel level) {
            skin.of = g.look().copy();
            skin.body = make(level, skin.of);
        }
        g.clientLook = skin.body;
        if (skin.body != null) follow(g, skin.body);
        if (g.state() == Butcher.State.REVEAL) {
            if (g.clientStateAge <= 1 || skin.shed == null) {
                skin.shed = g.position();
                skin.shedYaw = g.yBodyRot;
                skin.shedBody = skin.body;
            }
            skin.shedAge = g.clientStateAge;
        } else if (skin.shed != null && ++skin.shedAge > LIES) skin.shed = null;
        g.clientShed = skin.shed;
    }

    /** Somebody's skin, all of it, whatever has become of them since. */
    static final class Borrowed extends RemotePlayer {
        /** Nobody's name hangs over an empty hide. */
        boolean nameless;

        Borrowed(ClientLevel level, GameProfile who) {
            super(level, who);
        }

        @Override public boolean isVehicle() { return nameless; } // the game shows no name over one
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isModelPartShown(PlayerModelPart part) { return part != PlayerModelPart.CAPE; }
    }

    @Nullable
    private static LivingEntity make(ClientLevel level, CompoundTag look) {
        String id = look.getString("id");
        if (id.equals("minecraft:player") && look.hasUUID("Owner")) {
            Borrowed who = new Borrowed(level, new GameProfile(look.getUUID("Owner"), look.getString("Name")));
            Worn.dress(who, look.getCompound("Items"));
            return who;
        }
        CompoundTag tag = look.copy();
        Entity e = EntityType.create(tag, level).orElse(null);
        if (!(e instanceof LivingEntity body)) return null;
        body.setUUID(UUID.randomUUID());
        return body;
    }

    static void follow(Butcher g, LivingEntity body) {
        body.setPos(g.position());
        body.xo = body.xOld = g.xo;
        body.yo = body.yOld = g.yo;
        body.zo = body.zOld = g.zo;
        body.setYRot(g.getYRot());
        body.yRotO = g.yRotO;
        body.setXRot(g.getXRot());
        body.xRotO = g.xRotO;
        body.yBodyRot = g.yBodyRot;
        body.yBodyRotO = g.yBodyRotO;
        body.yHeadRot = g.yHeadRot;
        body.yHeadRotO = g.yHeadRotO;
        body.tickCount = g.tickCount;
        body.hurtTime = g.hurtTime;
        body.hurtDuration = g.hurtDuration;
        body.setOnGround(g.onGround());
        body.walkAnimation.update(g.walkAnimation.speed(), 1);
    }

    @Override
    public void render(Guise g, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Skin skin = g.clientHide instanceof Skin s ? s : null;
        Butcher.State state = g.state();
        boolean out = state == Butcher.State.REVEAL, in = state == Butcher.State.DRESS;
        if (skin != null && skin.body != null && !out && !in && g.disguised()) {
            draw(skin.body, partial, stack, buffers, light);
            return;
        }
        float t = Math.max(0, g.clientStateAge - 1 + partial);
        light = LastMoments.light(g, light);
        if (skin != null && skin.body != null && in) hide(g, skin.body, g.getPosition(partial), g.yBodyRot, 40 * (1 - Math.min(1, t / Guise.DRESS_TICKS)), 0, partial, stack, buffers, light);
        else if (skin != null && skin.shed != null && skin.shedBody != null) hide(g, skin.shedBody, skin.shed, skin.shedYaw, skin.shedAge - 1 + partial, 1, partial, stack, buffers, light);
        // there is not much room in a pig
        stack.pushPose();
        float small = 1;
        if (out || in) {
            float at = out ? t : Guise.REVEAL_TICKS * (1 - Math.min(1, t / Guise.DRESS_TICKS)), room = Mth.clamp(g.lookType().getHeight() / 1.7f, 0.35f, 0.75f);
            small = Mth.lerp(LastMoments.ramp(at, 5, 22), room, 1);
            if (at < 6) {
                stack.popPose();
                return;
            }
            stack.translate(0, 0.3f * (1 - LastMoments.ramp(at, 8, 20)), 0);
        }
        stack.scale(small, small, small);
        super.render(g, yaw, partial, stack, buffers, light);
        stack.popPose();
    }

    static void draw(LivingEntity body, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(body).render(body, Mth.lerp(partial, body.yRotO, body.getYRot()), partial, stack, buffers, light);
    }

    /** t: ticks since it began to open, on past the end of that for as long as it lies there. */
    private static void hide(Guise g, LivingEntity body, Vec3 at, float yaw, float t, float shake, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Vec3 off = at.subtract(g.getPosition(partial));
        float was = body.yBodyRot, wasO = body.yBodyRotO, head = body.yHeadRot, headO = body.yHeadRotO, pitch = body.getXRot(), pitchO = body.xRotO;
        body.yBodyRot = body.yBodyRotO = yaw;
        body.yHeadRot = body.yHeadRotO = yaw + (t < 14 ? shake * 14 * Mth.sin(t * 2.1f) : 0);
        body.setXRot(0);
        body.xRotO = 0;
        stack.pushPose();
        stack.translate(off.x, off.y, off.z);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-yaw));
        Matrix4f here = new Matrix4f(stack.last().pose());
        stack.popPose();
        Matrix4f back = new Matrix4f(here).invert();
        float h = body.getBbHeight(), w = body.getBbWidth();
        draw(body, partial, stack, type -> {
            VertexConsumer to = buffers.getBuffer(type);
            return type.mode() == VertexFormat.Mode.QUADS && type.format() == DefaultVertexFormat.NEW_ENTITY ? new Cut(to, here, back, t, shake, h, w) : to;
        }, light);
        stack.popPose();
        body.yBodyRot = was;
        body.yBodyRotO = wasO;
        body.yHeadRot = head;
        body.yHeadRotO = headO;
        body.setXRot(pitch);
        body.xRotO = pitchO;
    }

    /** Takes the game's flat faces, cuts each into small ones, and bends those away to either side. */
    static class Cut implements VertexConsumer {
        private static final int N = 5;
        private final VertexConsumer to;
        private final Matrix4f here, back;
        protected final float t, shake, h, w;
        private final Vector3f[] p = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
        private final float[] u = new float[4], v = new float[4];
        private int n, color, overlay, light;
        private final Vector3f[] grid = new Vector3f[4];

        Cut(VertexConsumer to, Matrix4f here, Matrix4f back, float t, float shake, float h, float w) {
            this.to = to;
            this.here = here;
            this.back = back;
            this.t = t;
            this.shake = shake;
            this.h = h;
            this.w = w;
            for (int i = 0; i < 4; i++) grid[i] = new Vector3f();
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            back.transformPosition(x, y, z, p[n]);
            this.u[n] = u;
            this.v[n] = v;
            this.color = color;
            this.overlay = overlay;
            this.light = light;
            if (++n < 4) return;
            n = 0;
            for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) piece(i / (float) N, j / (float) N, (i + 1) / (float) N, (j + 1) / (float) N);
        }

        private float mix(float a, float b, float c, float d, float s, float r) {
            return Mth.lerp(r, Mth.lerp(s, a, b), Mth.lerp(s, d, c));
        }

        private void corner(int k, float s, float r) {
            grid[k].set(mix(p[0].x, p[1].x, p[2].x, p[3].x, s, r), mix(p[0].y, p[1].y, p[2].y, p[3].y, s, r), mix(p[0].z, p[1].z, p[2].z, p[3].z, s, r));
        }

        private void piece(float s0, float r0, float s1, float r1) {
            corner(0, s0, r0);
            corner(1, s1, r0);
            corner(2, s1, r1);
            corner(3, s0, r1);
            float cx = (grid[0].x + grid[2].x) / 2, cy = (grid[0].y + grid[2].y) / 2, cz = (grid[0].z + grid[2].z) / 2;
            float side = cx + 0.05f * Mth.sin(cz * 19) * Mth.sin(cy * 13 + 1) >= 0 ? 1 : -1; // a ragged edge
            for (Vector3f q : grid) bend(q, side);
            Vector3f a = new Vector3f(grid[1]).sub(grid[0]), normal = new Vector3f(grid[2]).sub(grid[0]).cross(a).negate();
            if (normal.lengthSquared() < 1e-12f) return;
            normal.normalize();
            float[] s = {s0, s1, s1, s0}, r = {r0, r0, r1, r1};
            boolean open = t > 3;
            for (int k = 0; k < 4; k++) put(k, s[k], r[k], normal, 0, color, overlay);
            if (!open) return;
            normal.negate();
            float n = 0.75f + 0.25f * Mth.sin(cx * 31 + cz * 17) * Mth.sin(cy * 27); // the wet side
            int raw = (color >>> 24) << 24 | (int) (168 * n) << 16 | (int) (26 * n) << 8 | (int) (24 * n);
            for (int k = 3; k >= 0; k--) put(k, s[k], r[k], normal, 0.012f, raw, OverlayTexture.NO_OVERLAY);
        }

        private void put(int k, float s, float r, Vector3f normal, float in, int color, int overlay) {
            Vector3f q = here.transformPosition(new Vector3f(normal).mul(in).add(grid[k])), m = here.transformDirection(new Vector3f(normal));
            to.addVertex(q.x, q.y, q.z, color, mix(u[0], u[1], u[2], u[3], s, r), mix(v[0], v[1], v[2], v[3], s, r), overlay, light, m.x, m.y, m.z);
        }

        /** From a whole animal to two halves of one, flat on the floor with the inside up. */
        protected void bend(Vector3f q, float side) {
            float high = Mth.clamp(q.y / h, 0, 1.2f);
            // something pushes from inside
            float push = shake * LastMoments.ramp(t, 0, 3) * (1 - LastMoments.ramp(t, 9, 16));
            q.x *= 1 + push * 0.16f * (0.5f + 0.5f * Mth.sin(t * 2.7f + q.z * 5 + q.y * 6));
            q.y *= 1 + push * 0.10f * Mth.sin(t * 2.2f + q.z * 4);
            // it goes from the top down
            float k = LastMoments.ramp(t, 4 + 9 * (1 - high), 17 + 7 * (1 - high)), flat = LastMoments.ramp(t, 16, 30), angle = k * Mth.lerp(flat, 0.45f + 0.75f * high, 1) * 1.62f;
            float hinge = side * w * 0.45f, x = (q.x - hinge) * side, y = q.y, c = Mth.cos(angle), s = Mth.sin(angle);
            q.x = hinge + side * (x * c + y * s);
            q.y = y * c - x * s;
            float gone = shake * LastMoments.ramp(t, LIES - 45, LIES);
            q.y = Mth.lerp(flat, q.y, 0.03f + Math.max(0, q.y) * 0.30f + 0.02f * Mth.sin(q.x * 11 + q.z * 9));
            q.y = Math.max(q.y, 0.012f) - 0.16f * gone;
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
