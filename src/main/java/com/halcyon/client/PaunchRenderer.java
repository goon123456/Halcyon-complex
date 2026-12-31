package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Paunch;
import com.halcyon.entity.Paunch.State;
import com.halcyon.entity.Spit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;

/**
 * The Paunch, the four sacs on it, what holds it to the walls, and what it brings up. There are no clips: it does not move so much as it is moved
 * by what is going on inside, so every part of it is worked out from what it is doing and when it began.
 */
public class PaunchRenderer extends EntityRenderer<Paunch> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/paunch.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("paunch"), PACK = InkhoundRenderer.Types.pack("paunch", TEXTURE);
    private static final RenderType PARTS = InkhoundRenderer.Types.flesh("paunch_parts"), PARTS_PACK = InkhoundRenderer.Types.pack("paunch_parts", Halcyon.id("textures/entity/paunch_parts.png"));
    private static final RenderType STRAND = InkhoundRenderer.Types.flesh("paunch_strand"), STRAND_PACK = InkhoundRenderer.Types.pack("paunch_strand", Halcyon.id("textures/entity/paunch_strand.png"));
    private static final RenderType GLOW = CastRenderer.Types.glow("paunch_sacs");
    private static final int LUMPS = 8, ALONG = 26;
    /** When a wave that starts at its foot gets to each of the lumps. */
    private static final float[] RISES = {0.05f, 0.10f, 0.12f, 0.16f, 0.42f, 0.46f, 0.50f, 0.86f};

    private final HoundMesh mesh, parts;
    private final Membrane sacs;
    private final Tube tube = new Tube(ALONG, 9), thin = new Tube(7, 5), jet = new Tube(260, 16);

    /** One that is tied to something. All of it from the middle of its foot, and it does not turn with it. */
    private record Cord(Vector3f from, Vector3f to, Vector3f out, float thick, float seed, float snaps, int[] light, Vector3f[] roots) {}

    private static final class Motion {
        float last = -1, eyeYaw, eyePitch, top, lean, mid, roll, jaw, drop;
        final float[] lump = new float[LUMPS], sway = new float[Paunch.SACS.length];
        List<Cord> cords = List.of();
        int looked = -10000;
        HoundPose pose;
    }

    public PaunchRenderer(EntityRendererProvider.Context context) {
        super(context);
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/paunch.hmdl"));
            parts = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/paunch_parts.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        body = mesh;
        sacs = new Membrane(context, "paunch_sacs");
        for (String name : new String[] {"paunch", "paunch_parts", "paunch_strand", "paunch_eye"}) for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
        HdTexture.register(Halcyon.id("hd/paunch_sacs_e"), Halcyon.id("textures/entity/paunch_sacs_e.png"));
    }

    static RenderType strand() {
        return plain() ? STRAND_PACK : STRAND;
    }

    private static float ramp(float t, float a, float b) {
        return Spatter.ramp(t, a, b);
    }

    private static boolean plain() {
        return ShaderPacks.plain() || InkhoundRenderer.fleshShader == null;
    }

    // ------------------------------------------------------------------ how it holds itself

    private Motion move(Paunch p, float partial) {
        Motion m = p.clientAnimation instanceof Motion old && old.pose.rotation.length == mesh.boneCount ? old : new Motion();
        float time = p.tickCount + partial, t = Math.max(0, p.clientStateAge - 1 + partial);
        boolean fresh = m.pose == null;
        if (fresh) {
            m.pose = new HoundPose(mesh);
            m.last = time;
            p.clientAnimation = m;
        }
        float dt = Mth.clamp(time - m.last, 0, 5);
        m.last = time;
        State state = p.state();
        float breath = Mth.sin(time * (state == State.SLEEP ? 0.065f : 0.11f)), top = 1.5f * breath, lean = 0, mid = 0, roll = 2 * Mth.sin(time * 0.031f), jaw = -5 + 2 * breath, quick = 0.35f;
        float[] lump = new float[LUMPS];
        for (int i = 0; i < LUMPS; i++) lump[i] = 0.05f + 0.045f * Mth.sin(time * 0.11f - i * 0.5f) + 0.05f * Math.max(0, Mth.sin(time * 0.043f + i * 2.3f));
        float heave = -1, out = 0;
        switch (state) {
            case SLEEP -> {
                top = 8 + 2 * breath;
                mid = 2;
                jaw = -13 + 2 * breath;
                roll = 4;
                for (int i = 0; i < LUMPS; i++) lump[i] = 0.03f + 0.06f * breath;
            }
            case WAKE -> {
                float up = ramp(t, 4, 26), roar = ramp(t, 24, 30) * (1 - ramp(t, 52, 62));
                top = 8 - 10 * up - 11 * roar + 1.5f * roar * Mth.sin(time * 2.1f);
                jaw = -13 + 8 * up + 24 * roar;
                roll = 4 - 4 * up + 3 * roar * Mth.sin(time * 1.3f);
                for (int i = 0; i < LUMPS; i++) lump[i] += 0.18f * up * (1 - ramp(t, 40, 62)) + 0.07f * roar * Mth.sin(time * 1.9f + i);
            }
            case SPEW -> {
                heave = t / Paunch.HEAVE;
                out = ramp(t, Paunch.HEAVE - 2, Paunch.HEAVE + 2) * (1 - ramp(t, Paunch.HEAVE + p.lasts() - 2, Paunch.HEAVE + p.lasts() + 6));
            }
            case COUGH -> heave = t / 24;
            case LOB -> {
                heave = t / 12;
                if (t > 11) jaw += 12 + 8 * Mth.sin(t * Mth.HALF_PI);
                if (t > 11) top += 5 * Mth.sin(t * Mth.HALF_PI);
            }
            case RAIN -> {
                heave = t / Paunch.HEAVE;
                float up = ramp(t, Paunch.HEAVE - 3, Paunch.HEAVE + 2) * (1 - ramp(t, Paunch.HEAVE + 26, Paunch.HEAVE + 38));
                top -= 24 * up;
                mid -= 5 * up;
                jaw += 26 * up + 5 * up * Mth.sin(time * 2.3f);
                for (int i = 0; i < LUMPS; i++) lump[i] += up * (0.04f + 0.12f * Mth.sin(time * 0.95f - RISES[i] * 6));
            }
            case GRAB -> {
                top = 7;
                jaw = 8 + 6 * Mth.sin(time * 0.5f);
            }
            case BURST -> {
                float k = 1 - ramp(t, 56, Paunch.CONVULSION);
                top = k * (-13 + 6 * Mth.sin(time * 0.9f));
                roll = k * 7 * Mth.sin(time * 0.71f);
                mid = k * 3 * Mth.sin(time * 1.1f);
                jaw = 20 * k + 3 * k * Mth.sin(time * 2.2f);
                for (int i = 0; i < LUMPS; i++) lump[i] += k * (0.10f + 0.16f * Mth.sin(time * 0.8f + i * 1.9f));
                quick = 0.6f;
            }
            case KILL -> {
                heave = t / 20;
                out = ramp(t, 18, 22) * (1 - ramp(t, Ending.DRENCHED - 4, Ending.DRENCHED + 6));
            }
            default -> {}
        }
        if (heave >= 0 && heave < 1.4f) { // it comes up from the bottom, and all of it can be seen coming
            for (int i = 0; i < LUMPS; i++) lump[i] += 0.62f * (float) Math.exp(-Mth.square((heave - RISES[i]) / 0.17f)) - 0.10f * (float) Math.exp(-Mth.square((heave - RISES[i] - 0.38f) / 0.2f));
            float up = ramp(heave, 0.1f, 0.85f) * (1 - ramp(heave, 0.92f, 1.05f));
            top -= 13 * up;
            jaw -= 8 * up;
            quick = 0.55f;
        }
        if (out > 0) {
            top += 15 * out + 2 * out * Mth.sin(time * 1.7f);
            mid += 3 * out;
            jaw += 20 * out + 4 * out * Mth.sin(time * 2.3f);
            for (int i = 0; i < LUMPS; i++) lump[i] += out * (0.04f + 0.12f * Mth.sin(time * 0.95f - RISES[i] * 6));
        }
        float hit = p.clientFlinchAge + partial;
        if (hit < 7) {
            float k = Mth.sin(Mth.PI * hit / 7);
            roll += 2.5f * k * ((p.tickCount & 8) == 0 ? 1 : -1);
            for (int i = 0; i < LUMPS; i++) lump[i] += 0.05f * k;
        }
        float down = 0, falls = ShowingView.falls(p, partial) * (ShowingView.held(p) ? 1.35f : 1);
        if (p.deathTime > 0 && falls < 0) { // somebody has their arms in it
            float rip = PaunchScene.rip(partial);
            top = -4 - 10 * rip + 3 * rip * Mth.sin(time * 1.1f);
            roll = (2 + 5 * rip) * Mth.sin(time * 0.6f);
            jaw = 6 + 20 * rip;
            for (int i = 0; i < LUMPS; i++) lump[i] = i == 0 ? 0.05f : 0.08f + 0.16f * rip * Mth.sin(time * 0.8f + i * 1.7f);
            quick = 0.6f;
        } else if (p.deathTime > 0) { // it comes to rest a good deal lower
            float d = falls, fit = 1 - ramp(d, 60, 110);
            down = ramp(d, 50, 128);
            top = 15 * down - 12 * fit + 5 * fit * Mth.sin(time * 0.8f);
            roll = 9 * down + 6 * fit * Mth.sin(time * 0.67f);
            mid = 4 * down;
            jaw = 20 * fit + 8 * down;
            for (int i = 0; i < LUMPS; i++) lump[i] = fit * (0.14f + 0.16f * Mth.sin(time * 0.7f + i * 1.7f)) + down * (i < 4 ? 0.42f : 0.10f);
        }
        float k = fresh || p.isNoAi() ? 1 : 1 - (float) Math.exp(-dt * quick);
        m.top += (top - m.top) * k;
        m.lean += (lean - m.lean) * k;
        m.mid += (mid - m.mid) * k;
        m.roll += (roll - m.roll) * k;
        m.jaw += (jaw - m.jaw) * k;
        m.drop += (down - m.drop) * k;
        for (int i = 0; i < LUMPS; i++) m.lump[i] += (lump[i] - m.lump[i]) * k;

        HoundPose q = m.pose;
        for (var r : q.rotation) r.identity();
        q.root.set(0, 0, 0);
        q.turn("low", 0, 0, -m.roll * 0.25f);
        q.turn("mid", m.mid, 0, m.roll * 0.6f);
        q.turn("top", m.top * 0.6f, 0, m.roll * 0.5f);
        q.turn("crown", m.top * 0.5f, 0, m.roll * 0.4f);
        q.turn("jaw", m.jaw, 0, 0);
        for (int i = 0; i < Paunch.SACS.length; i++) {
            float full = p.left(i), jump = (state == State.BURST || state == State.SPEW ? 3.5f : 1.6f) + (full > 0 ? 3 * (1 - full) : 0);
            q.turn("sac" + i, jump * Mth.sin(time * (0.13f + 0.02f * i) + i * 2), jump * 0.7f * Mth.sin(time * 0.11f + i), jump * Mth.sin(time * (0.17f + 0.013f * i) + i));
        }
        q.solve();
        for (int i = 0; i < mesh.boneCount; i++) {
            Vector3f at = q.globalPosition[i], rest = mesh.rest[i];
            String name = mesh.boneNames[i];
            if (name.length() == 2 && name.charAt(0) == 'b') {
                int n = name.charAt(1) - '0';
                Vector3f push = new Vector3f(rest.x, n == 7 ? 1.2f : 0.1f, rest.z).normalize(m.lump[n]).rotate(q.globalRotation[mesh.bone.get("mid")]);
                at.add(push);
            } else if (name.startsWith("sac")) at.add(new Vector3f(rest.x, 0, rest.z).normalize(0.05f + 0.04f * Mth.sin(time * 0.2f + i) - 1.3f * (1 - Spatter.ease(p.out(partial))))); // or under the skin
            at.y -= rest.y * 0.40f * m.drop;
        }
        return m;
    }

    @Override
    public void render(Paunch p, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Motion m = move(p, partial);
        float time = p.tickCount + partial;
        Vec3 here = p.getPosition(partial);
        // the light at its middle, where nothing is in the way of it
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot)));
        PoseStack.Pose at = stack.last();
        mesh.skin(m.pose, at.pose(), at.normal());
        mesh.draw("body", buffers.getBuffer(plain() ? PACK : FLESH), light);
        eye(p, m, time, partial, stack, buffers, light);
        float dead = p.deathTime > 0 ? ShowingView.falls(p, partial) : 0;
        parts.skin(m.pose, at.pose(), at.normal());
        VertexConsumer inside = buffers.getBuffer(plain() ? PARTS_PACK : PARTS);
        for (int i = 0; i < Paunch.SACS.length; i++) parts.draw((p.open(i) || dead > 70 + i * 11 ? "rag" : "in") + i, inside, light);
        sacs.skin(m.pose, at);
        for (int i = 0; i < Paunch.SACS.length; i++) if (!p.open(i) && dead <= 70 + i * 11) {
            float beat = 0.5f + 0.5f * Mth.sin(time * (0.16f + 0.10f * (1 - p.left(i))) + i * 1.4f), lit = ((p.state() == State.SLEEP ? 0.16f : 0.34f) + 0.26f * beat) * (0.12f + 0.88f * p.out(partial));
            int g = (int) (255 * Mth.clamp(lit, 0, 1));
            sacs.draw("sac" + i, buffers, light);
            sacs.draw("sac" + i, GLOW, buffers, LightTexture.FULL_BRIGHT, 0xFF000000 | g << 16 | g << 8 | g);
        }
        stack.popPose();
        cords(p, m, partial, here, stack.last(), buffers, light);
        stream(p, partial, here, stack.last(), buffers, light);
        LastMoments.Scene scene = LastMoments.with(p);
        if (scene != null) gush(scene, p.mouthAt().subtract(p.position()).toVector3f(), here, 1, partial, stack, buffers, light);
        super.render(p, yaw, partial, stack, buffers, light);
    }

    // ------------------------------------------------------------------ what it sees with

    private static final RenderType EYE = InkhoundRenderer.Types.flesh("paunch_eye"), EYE_PACK = InkhoundRenderer.Types.pack("paunch_eye", Halcyon.id("textures/entity/paunch_eye.png"));
    static final float HIGH = 4.52f, ROUND = 0.46f;
    private static HoundMesh body;
    private static float deep = -1, skinU, skinV;

    /** A place on it, given as it was made, wherever that is now. */
    static Vector3f place(Paunch p, String bone, float x, float y, float z) {
        if (!(p.clientAnimation instanceof Motion m) || m.pose == null) return new Vector3f(x, y, z);
        int b = body.bone.get(bone);
        return new Vector3f(x, y, z).sub(body.rest[b]).rotate(m.pose.globalRotation[b]).add(m.pose.globalPosition[b]);
    }

    /** Asleep it is only one more swelling. Awake it looks at whoever is nearest. */
    private void eye(Paunch p, Motion m, float time, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (deep < 0) {
            float[] v = mesh.made();
            for (int i = 0; i < v.length; i += 8) if (Math.abs(v[i]) < 0.12f && Math.abs(v[i + 1] - HIGH) < 0.12f && v[i + 2] > deep) {
                deep = v[i + 2];
                skinU = v[i + 6];
                skinV = v[i + 7];
            }
        }
        float falls = p.deathTime > 0 ? ShowingView.falls(p, partial) : 0, open = PaunchScene.lids(p, partial), blink = p.deathTime > 0 ? 1 : 1 - Math.max(0, 1 - Math.abs(Mth.positiveModulo(time, 97) - 5) / 3);
        if (open < 0) open = p.state() == State.SLEEP ? 0 : p.state() == State.WAKE ? ramp(p.clientStateAge + partial, 2, 12) : 1;
        open *= blink * (1 - 0.45f * ramp(falls, 60, 110));
        Vector3f at = place(p, "crown", 0, HIGH, deep - ROUND * 0.72f - 1.2f * ramp(falls * (ShowingView.held(p) ? 1.35f : 1), 50, 95)); // it goes in as the rest goes down
        Entity near = p.level().getNearestPlayer(p.getX(), p.getY(), p.getZ(), 30, e -> !e.isSpectator());
        Vector3f to = new Vector3f(0, 0, 1);
        Vec3 seen = PaunchScene.seen(p, partial);
        if (seen == null && near != null) seen = near.getEyePosition(partial);
        if (seen != null) to = p.toLocal(seen).toVector3f().sub(at).normalize();
        float yaw = Mth.clamp((float) Mth.atan2(to.x, to.z), -0.75f, 0.75f), pitch = Mth.clamp((float) -Math.asin(to.y), -0.45f, 0.60f);
        if (falls > 0) { // and then at nothing
            yaw *= 1 - ramp(falls, 4, 20);
            pitch = Mth.lerp(ramp(falls, 4, 24), pitch, -0.55f);
        }
        float dt = 0.25f;
        m.eyeYaw += (yaw - m.eyeYaw) * dt;
        m.eyePitch += (pitch - m.eyePitch) * dt;
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(m.pose.globalRotation[mesh.bone.get("crown")]);
        light = Math.max(light & 0xFFFF, 0x50) | light & 0xFFFF0000;
        VertexConsumer flesh = buffers.getBuffer(plain() ? PACK : FLESH);
        for (int lid = 0; lid < 2; lid++) {
            stack.pushPose();
            stack.mulPose(Axis.XP.rotationDegrees(lid == 0 ? -58 * open : 34 * open));
            ball(stack.last(), flesh, light, ROUND * 1.09f, lid == 0 ? 0 : Mth.PI, 7, (dx, dy, dz) -> skinU + dx * 0.035f, (dx, dy, dz) -> skinV + dy * 0.035f);
            stack.popPose();
        }
        stack.mulPose(new org.joml.Quaternionf().rotationYXZ(m.eyeYaw, m.eyePitch, 0));
        if (open > 0.02f) ball(stack.last(), buffers.getBuffer(plain() ? EYE_PACK : EYE), light, ROUND, -1, 14, (dx, dy, dz) -> 0.5f + 0.5f * dx * (dz < 0 ? 2 - (float) Math.sqrt(dx * dx + dy * dy) : 1) * 0.98f, (dx, dy, dz) -> 0.5f - 0.5f * dy * 0.98f);
        stack.popPose();
    }

    private interface Map { float at(float x, float y, float z); }

    /** Half a ball that looks along z, or a lid of it: the half of that half above (0) or below (pi) the middle, thicker at its rim. */
    private static void ball(PoseStack.Pose at, VertexConsumer out, int light, float size, float half, int rings, Map u, Map v) {
        int round = half < 0 ? 28 : 16;
        float all = half < 0 ? Mth.TWO_PI : Mth.PI, from = Math.max(0, half);
        for (int i = 0; i < rings; i++) for (int k = 0; k < round; k++) for (int c : new int[] {0, 1, 2, 0, 2, 3}) {
            float r = (i + (c == 1 || c == 2 ? 1 : 0)) / (float) rings * 1.75f, a = from + (k + (c >= 2 ? 1 : 0)) * all / round, x = Mth.sin(r) * Mth.cos(a), y = Mth.sin(r) * Mth.sin(a), z = Mth.cos(r);
            float thick = half < 0 ? 1 : 1 + 0.10f * (float) Math.exp(-Mth.square(y / 0.16f)); // the rim of it
            out.addVertex(at, x * size * thick, y * size * thick, z * size * thick).setColor(half < 0 ? -1 : 0xFFE8D4CC).setUv(u.at(x, y, z), v.at(x, y, z)).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(at, x, y, z);
        }
    }

    // ------------------------------------------------------------------ what holds it

    private static int light(Paunch p, Vec3 at) {
        return LevelRenderer.getLightColor(p.level(), BlockPos.containing(at));
    }

    /** Finds the walls. They do not move, so it only looks again now and then. */
    private void look(Paunch p, Motion m, Vec3 here) {
        m.looked = p.tickCount;
        List<Cord> all = new ArrayList<>();
        RandomSource r = RandomSource.create(BlockPos.containing(here).asLong());
        for (int i = 0; i < 34; i++) {
            float turn, from, pitch, thick = 0.13f + 0.13f * r.nextFloat();
            if (i < 24) { // six to a wall
                turn = (i / 6) * 90 + new float[] {-36, -21, -8, 9, 23, 38}[i % 6] + (r.nextFloat() - 0.5f) * 8;
                boolean low = i % 6 == 1 || i % 6 == 4; // over its mouth and what hangs on it, or under
                from = low ? 1.2f + 0.5f * r.nextFloat() : 4.5f + 0.9f * r.nextFloat();
                pitch = low ? 15 + 9 * r.nextFloat() : -3 + 22 * r.nextFloat();
            } else if (i < 29) { // up
                turn = i * 72 + 30 * r.nextFloat();
                from = 5;
                pitch = 58 + 20 * r.nextFloat();
            } else { // down past the edge of what it sits on
                turn = i * 72 + 36 + 20 * r.nextFloat();
                from = 0.9f;
                pitch = -34 - 12 * r.nextFloat();
                thick += 0.05f;
            }
            float a = turn * Mth.DEG_TO_RAD, e = pitch * Mth.DEG_TO_RAD;
            Vec3 way = new Vec3(Mth.sin(a) * Mth.cos(e), Mth.sin(e), Mth.cos(a) * Mth.cos(e)), start = new Vec3(way.x, 0, way.z).normalize().scale(i < 24 ? from < 3 ? 1.9 : 0.75 : i < 29 ? 0.5 : 2.3).add(0, from, 0);
            BlockHitResult hit = p.level().clip(new ClipContext(here.add(start), here.add(start).add(way.scale(26)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(here.add(start)) < (i < 29 ? 1.4 : 3)) continue;
            Vector3f to = hit.getLocation().subtract(here).toVector3f(), out = new Vector3f(hit.getDirection().getStepX(), hit.getDirection().getStepY(), hit.getDirection().getStepZ());
            Vector3f side = Math.abs(out.y) > 0.5f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), other = new Vector3f(out).cross(side);
            int n = 6 + r.nextInt(3);
            Vector3f[] roots = new Vector3f[n]; // and what it grows into it with
            for (int k = 0; k < n; k++) {
                float b = (k + r.nextFloat() * 0.7f) * Mth.TWO_PI / n, far = 0.5f + 0.9f * r.nextFloat();
                roots[k] = new Vector3f(side).mul(Mth.cos(b) * far).add(new Vector3f(other).mul(Mth.sin(b) * far));
            }
            int[] lights = new int[ALONG];
            for (int k = 0; k < ALONG; k++) lights[k] = light(p, here.add(start.lerp(new Vec3(to).add(new Vec3(out).scale(0.3)), k / (ALONG - 1.0))));
            for (int k = 0; k < ALONG && k < 4; k++) lights[k] = lights[4]; // in there it is always dark
            all.add(new Cord(start.toVector3f(), to, out, thick, r.nextFloat() * 40, 14 + 88 * r.nextFloat(), lights, roots));
        }
        m.cords = all;
    }

    private static void along(Cord c, float s, float time, float stir, Vector3f into) {
        float len = c.from.distance(c.to), loose = 4 * s * (1 - s), sag = 0.028f * len * loose;
        c.from.lerp(c.to, s, into);
        float w = loose * (0.05f + 0.012f * len) * stir;
        into.add(w * Mth.sin(time * 0.05f + c.seed + s * 7), w * Mth.sin(time * 0.063f + c.seed * 1.7f + s * 9) - sag * 1.6f, w * Mth.cos(time * 0.047f + c.seed + s * 6));
    }

    private void cords(Paunch p, Motion m, float partial, Vec3 here, PoseStack.Pose at, MultiBufferSource buffers, int light) {
        if (p.tickCount - m.looked > 100 || p.tickCount < m.looked) look(p, m, here);
        VertexConsumer out = buffers.getBuffer(plain() ? STRAND_PACK : STRAND);
        float time = p.tickCount + partial, dead = p.deathTime > 0 ? p.deathTime - 1 + partial : 0;
        State state = p.state();
        float stir = p.deathTime > 0 ? 1 : state == State.SLEEP ? 0.5f : state == State.BURST ? 3 : state == State.SPEW ? 1.8f : 1, pace = state == State.SLEEP ? 0.006f : state == State.SPEW || state == State.BURST ? 0.028f : 0.013f;
        Vector3f hang = new Vector3f();
        for (Cord c : m.cords) {
            if (PaunchScene.hides(p, c.to)) continue;
            float gone = dead - c.snaps, len = c.from.distance(c.to);
            for (int half = 0; half < (gone > 0 ? 2 : 1); half++) {
                float fall = gone > 0 ? ramp(gone, 0, 15) : 0;
                for (int i = 0; i < ALONG; i++) {
                    float u = i / (ALONG - 1f), s = gone <= 0 ? u : half == 0 ? 0.55f + 0.45f * u : 0.5f * u;
                    along(c, s, time, stir, tube.line[i]);
                    if (fall > 0 && half == 0) { // it hangs from the wall
                        float l = (1 - u) * len * 0.42f;
                        hang.set(c.to).add(new Vector3f(c.out).mul(0.12f + 0.2f * Mth.sin(Math.min(1, l) * 2))).add(0.06f * Mth.sin(time * 0.05f + l), -l, 0.06f * Mth.cos(time * 0.05f + l));
                        tube.line[i].lerp(hang, fall);
                    } else if (fall > 0) { // or lies over what it was holding
                        float l = u * len * 0.42f;
                        Vector3f way = new Vector3f(c.to.x - c.from.x, 0, c.to.z - c.from.z).normalize();
                        float far = 1.0f + Math.min(l, 1.9f), low = Math.max(0.12f, c.from.y * 0.62f - Math.max(0, l - 0.9f) * 1.5f);
                        hang.set(way.x * (c.from.x == 0 ? 0 : 1.2f) + way.x * far, low, way.z * 1.2f + way.z * far);
                        tube.line[i].lerp(hang, fall);
                    }
                    // what it takes out of the walls comes along it in lumps
                    float swallow = 0;
                    if (gone <= 0) for (int k = 0; k < 2; k++) swallow += (float) Math.exp(-Mth.square((s - 1 + ((time * pace + c.seed + k * 0.5f) % 1)) / 0.045f));
                    float flare = gone > 0 && half == 1 ? 0 : 1.7f * (float) Math.exp(-Mth.square((1 - s) / 0.05f)), root = 0.9f * (float) Math.exp(-s / 0.10f), torn = gone > 0 && (half == 0 ? i == 0 : i == ALONG - 1) ? 0.15f : 1;
                    tube.thick[i] = c.thick * torn * (0.70f + 0.10f * Mth.sin(s * 31 + c.seed) + flare + root + 0.55f * swallow);
                    tube.light[i] = c.light[Mth.clamp((int) (s * (ALONG - 1)), 0, ALONG - 1)];
                }
                tube.draw(ALONG, 0.45f, c.seed, -1, at, out);
            }
            for (Vector3f root : c.roots) {
                for (int i = 0; i < thin.rings; i++) {
                    float u = i / (thin.rings - 1f), w = 0.12f * Mth.sin(u * 5 + root.x * 9 + c.seed);
                    thin.line[i].set(c.to).add(root.x * u + root.y * w, root.y * u + root.z * w, root.z * u + root.x * w).add(new Vector3f(c.out).mul(0.09f * (1 - u) + 0.005f));
                    thin.thick[i] = c.thick * 0.52f * (1 - 0.85f * u);
                    thin.light[i] = c.light[ALONG - 1];
                }
                thin.draw(thin.rings, 0.9f, c.seed, -1, at, out);
            }
        }
        feelers(p, time, dead, partial, here, at, out, light);
    }

    /** Short ones round its foot. They are what is felt of it first, by whoever goes too near. */
    private void feelers(Paunch p, float time, float dead, float partial, Vec3 here, PoseStack.Pose at, VertexConsumer out, int light) {
        Entity held = p.held();
        for (int n = 0; n < 11; n++) {
            float a = n * Mth.TWO_PI / 11 + 0.3f, len = 1.5f + 0.7f * Mth.sin(n * 2.7f), life = dead > 0 ? 1 - ramp(dead, 60, 120) : p.state() == State.SLEEP ? 0.35f : 1;
            for (int i = 0; i < ALONG; i++) {
                float s = i / (ALONG - 1f), turn = a + life * s * (0.35f * Mth.sin(time * 0.07f + n * 1.9f + s * 2.4f)), far = 2.25f + len * s, lift = life * s * (0.30f + 0.45f * Math.max(0, Mth.sin(time * 0.055f + n * 1.3f - s * 1.5f)));
                tube.line[i].set(Mth.sin(turn) * far, 0.20f * (1 - s) + 0.06f + lift, Mth.cos(turn) * far);
                tube.thick[i] = 0.21f * (1 - s) + 0.018f;
                tube.light[i] = light;
            }
            tube.draw(ALONG, 0.8f, n * 0.3f, -1, at, out);
        }
        if (held == null) return;
        float t = Math.max(0, p.clientStateAge - 1 + partial), reach = ramp(t, 1, p.reachTicks()), round = ramp(t, p.reachTicks() - 3, p.reachTicks() + 6);
        Vector3f to = held.getPosition(partial).subtract(here).toVector3f(), way = new Vector3f(to.x, 0, to.z).normalize();
        float their = (float) Mth.atan2(-way.x, -way.z);
        for (int one = 0; one < 2; one++) {
            float side = one == 0 ? 0.5f : -0.6f;
            Vector3f from = new Vector3f(way).rotateY(side).mul(2.1f).add(0, 0.5f + 0.5f * one, 0), end = new Vector3f(to).add(0, one == 0 ? 0.55f : 1.15f, 0);
            for (int i = 0; i < ALONG; i++) {
                float s = i / (ALONG - 1f), u = Math.min(1, s / 0.55f) * reach, w = Math.max(0, (s - 0.55f) / 0.45f) * round;
                Vector3f q = tube.line[i];
                from.lerp(end, u, q);
                q.add(0, 0.9f * Mth.sin(u * Mth.PI) * (1 - 0.6f * reach) + 0.05f * Mth.sin(time * 0.6f + s * 9) * Mth.sin(u * Mth.PI), 0);
                float a = their + w * 9.5f * (one == 0 ? 1 : -1);
                q.add(Mth.sin(a) * 0.36f * reach * Math.min(1, u * u), w * 0.42f, Mth.cos(a) * 0.36f * reach * Math.min(1, u * u));
                tube.thick[i] = (0.17f - 0.10f * s) * (1 + 0.12f * Mth.sin(time * 0.5f - s * 20));
                tube.light[i] = light;
            }
            tube.draw(ALONG, 0.8f, one, -1, at, out);
        }
    }

    // ------------------------------------------------------------------ what comes out of it

    private Vec3 stood = Vec3.ZERO;

    /** Every tick's worth of it is where it would have got to by now. All that is drawn is a skin round them. */
    private void stream(Paunch p, float partial, Vec3 here, PoseStack.Pose at, MultiBufferSource buffers, int light) {
        stood = here;
        List<Paunch.Slug> all = p.stream();
        if (all.isEmpty()) return;
        VertexConsumer out = buffers.getBuffer(GobRenderer.type());
        float time = p.tickCount + partial;
        int n = 0, last = Integer.MIN_VALUE;
        Spit kind = Spit.BILE;
        boolean pouring = p.state() == State.SPEW && p.clientStateAge < Paunch.HEAVE + p.lasts();
        for (Paunch.Slug s : all) {
            if (s.age > 900) continue;
            if (n > 0 && s.born != last + 1 || n + 4 > jet.rings) {
                draw(n, kind, time, at, out);
                n = 0;
            }
            kind = s.kind;
            Vec3 to = s.was.lerp(s.at, partial).subtract(here);
            if (n > 0) for (int k = 1; k <= 2; k++) n = ring(n, new Vector3f(jet.line[n - k]).lerp(to.toVector3f(), k == 1 ? 1 / 3f : 0.5f), s, k / 3f, time, light);
            n = ring(n, to.toVector3f(), s, 1, time, light);
            last = s.born;
        }
        if (n > 0 && pouring && last >= p.tickCount - 1) n = ring(n, p.mouthAt().subtract(p.position()).toVector3f(), new Mouthful(last, kind), time, light);
        draw(n, kind, time, at, out);
    }

    private record Mouthful(int born, Spit kind) {}

    private int ring(int n, Vector3f at, Mouthful m, float time, int light) {
        jet.line[n].set(at);
        jet.thick[n] = 0.24f;
        jet.light[n] = GobRenderer.light(m.kind, light);
        return n + 1;
    }

    private int ring(int n, Vector3f at, Paunch.Slug s, float between, float time, int light) {
        float x = s.born * 3 + between * 3;
        jet.line[n].set(at).add(0.05f * Mth.sin(x * 1.3f), 0.05f * Mth.sin(x * 1.9f + 1), 0.05f * Mth.cos(x * 1.1f));
        jet.thick[n] = (0.23f + 0.012f * Math.min(s.age, 14)) * (1 + 0.24f * Mth.sin(x * 0.9f) + 0.15f * Mth.sin(x * 2.3f + 2)) * (s.down ? 1.5f : 1);
        jet.light[n] = GobRenderer.light(s.kind, light);
        return n + 1;
    }

    private void draw(int n, Spit kind, float time, PoseStack.Pose at, VertexConsumer out) {
        // whoever stands in it can still make something out
        Vector3f eye = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(stood).toVector3f();
        for (int i = 0; i < n; i++) jet.thick[i] *= Mth.clamp(jet.line[i].distance(eye) / 2.6f, 0.22f, 1);
        if (n > 1) jet.draw(n, 0.42f, -time * 0.02f, GobRenderer.colour(kind), at, out);
    }

    private static final Tube GUSH = new Tube(26, 16), TIE = new Tube(18, 7);

    /** Over somebody who is not going to get up. from: where the mouth is, from the middle of the foot of whoever does it. */
    static void gush(LastMoments.Scene scene, Vector3f from, Vec3 here, float thick, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float t = scene.time(partial);
        if (scene.kind != Ending.Kind.DROWNED) return;
        PoseStack.Pose at = stack.last();
        if (thick > 0.9f && t < Ending.LOOSE + Ending.LATER) { // held up by the wrists until there are none
            VertexConsumer out = buffers.getBuffer(plain() ? STRAND_PACK : STRAND);
            float off = ramp(t, Ending.LOOSE + Ending.LATER - 26, Ending.LOOSE + Ending.LATER);
            for (int s = 1; s >= -1; s -= 2) {
                Vector3f to = scene.wrist(s > 0, partial).subtract(here).toVector3f(), way = new Vector3f(to.x, 0, to.z).normalize(), start = new Vector3f(way).mul(2.0f).rotateY(-s * 0.75f).add(0, 2.3f, 0);
                float reach = ramp(t, 0, 9) * (1 - off);
                for (int i = 0; i < TIE.rings; i++) {
                    float u = i / (TIE.rings - 1f), v = Math.min(1, u / 0.72f), a = Math.max(0, u - 0.72f) / 0.28f * 11;
                    start.lerp(to, v * reach, TIE.line[i]);
                    TIE.line[i].add(0.10f * Mth.sin(a) * (a > 0 ? 1 : 0), 0.9f * (1 - v) * v + 0.03f * Mth.sin(t * 0.7f + u * 9), a > 0 ? 0.10f * Mth.cos(a) : 0);
                    TIE.thick[i] = 0.15f - 0.105f * u;
                    TIE.light[i] = light;
                }
                TIE.draw(TIE.rings, 0.8f, s, -1, at, out);
            }
        }
        if (t < Ending.DRENCH - 3 || t > Ending.DRENCHED + 8) return;
        float out = ramp(t, Ending.DRENCH - 3, Ending.DRENCH + 1), gone = ramp(t, Ending.DRENCHED, Ending.DRENCHED + 8);
        Vector3f to = scene.face(partial).subtract(here).toVector3f();
        float far = new Vector3f(to).sub(from).length();
        for (int i = 0; i < GUSH.rings; i++) {
            float s = Mth.lerp(i / (GUSH.rings - 1f), gone, Math.max(out, gone + 0.001f));
            from.lerp(to, s, GUSH.line[i]);
            GUSH.line[i].add(0.03f * Mth.sin(s * 17 - t), 0.09f * far * s * (1 - s) * 4 * Math.min(1, far / 5), 0.03f * Mth.cos(s * 13 - t));
            GUSH.thick[i] = thick * (0.23f + 0.05f * Mth.sin(s * far * 5 - t * 1.4f) + 0.03f * Mth.sin(s * far * 11 - t * 2.6f)) * (i == 0 && gone > 0 ? 0.2f : 1);
            GUSH.light[i] = light;
        }
        GUSH.draw(GUSH.rings, 0.5f, -t * 0.35f, GobRenderer.colour(Spit.BILE), at, buffers.getBuffer(GobRenderer.type()));
    }

    @Override
    protected boolean shouldShowName(Paunch p) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Paunch p) {
        return TEXTURE;
    }
}
