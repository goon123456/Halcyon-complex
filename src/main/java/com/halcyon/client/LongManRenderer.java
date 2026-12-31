package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.deco.Mains;
import com.halcyon.entity.LongMan;
import com.halcyon.entity.LongMan.State;
import com.halcyon.entity.Passing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The Long Man: four blocks of him, over and over, bent along whatever he is in, with a head at one end, and as many arms as there are things open. */
public class LongManRenderer extends EntityRenderer<LongMan> {
    static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/longman_body.png");
    private static final RenderType BODY = InkhoundRenderer.Types.flesh("longman_body"), BODY_PACK = InkhoundRenderer.Types.pack("longman_body", TEXTURE);
    private static final RenderType HEAD = InkhoundRenderer.Types.flesh("longman_head"), HEAD_PACK = InkhoundRenderer.Types.pack("longman_head", Halcyon.id("textures/entity/longman_head.png"));
    private static final RenderType HAND = InkhoundRenderer.Types.flesh("longman_hand"), HAND_PACK = InkhoundRenderer.Types.pack("longman_hand", Halcyon.id("textures/entity/longman_hand.png"));
    private static final RenderType ARM = InkhoundRenderer.Types.flesh("longman_arm"), ARM_PACK = InkhoundRenderer.Types.pack("longman_arm", Halcyon.id("textures/entity/longman_arm.png"));
    private static final int TILE = 4, STEPS = 24;
    /** From the point of him that everything goes by, back to where his body begins. */
    private static final double NECK = 0.85;

    private static HoundMesh near, far, head, hand;
    private static HoundPose skull, fist;
    private static final Tube TUBE = new Tube(46, 9);

    private static final class Motion {
        float last = -1, jaw = 0.3f, rear, look, up;
        final Vector3f[] plant = {new Vector3f(), new Vector3f()}, was = {new Vector3f(), new Vector3f()};
        final float[] since = {9, 9};
        boolean stood;
    }

    public LongManRenderer(EntityRendererProvider.Context context) {
        super(context);
        load(context);
    }

    private static void load(EntityRendererProvider.Context context) {
        try {
            near = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/longman_body.hmdl"));
            far = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/longman_body_far.hmdl"));
            head = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/longman_head.hmdl"));
            hand = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/longman_hand.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        skull = new HoundPose(head);
        fist = new HoundPose(hand);
        for (String name : new String[] {"longman_body", "longman_head", "longman_hand", "longman_arm"}) for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
    }

    private static boolean plain() {
        return ShaderPacks.plain() || InkhoundRenderer.fleshShader == null;
    }

    private static float ramp(float t, float a, float b) {
        return Spatter.ramp(t, a, b);
    }

    private static int light(Level level, double x, double y, double z) {
        return LevelRenderer.getLightColor(level, BlockPos.containing(x, y, z));
    }

    // ------------------------------------------------------------------ his body

    /** What has happened to one point of him: how wide he is there, and a colour. */
    private interface Look {
        float wide(double s);

        int colour(double s);
    }

    /**
     * @param here where the pose stack is
     * @param front how far along he begins, and long: how much of him there is
     */
    private static void body(Level level, Mains.Line line, double front, double length, float time, Look look, Vec3 here, PoseStack.Pose at, MultiBufferSource buffers) {
        VertexConsumer out = buffers.getBuffer(plain() ? BODY_PACK : BODY);
        Frustum seen = Minecraft.getInstance().levelRenderer.getFrustum();
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double[][] f = new double[STEPS + 3][9];
        float[] wide = new float[STEPS + 3];
        int[] light = new int[STEPS + 3], colour = new int[STEPS + 3];
        for (int k = 0; k * TILE < length; k++) {
            double base = front - (k + 1) * TILE, step = TILE / (double) STEPS;
            AABB box = null;
            for (int i = 0; i < 5; i++) {
                line.at(base + i, f[0]);
                AABB one = AABB.ofSize(new Vec3(f[0][0], f[0][1], f[0][2]), 1.2, 1.2, 1.2);
                box = box == null ? one : box.minmax(one);
            }
            double d = Math.sqrt(box.distanceToSqr(eye));
            if (d > 56 || seen != null && !seen.isVisible(box)) continue;
            HoundMesh mesh = d < 8 ? near : far;
            for (int i = 0; i < f.length; i++) {
                double s = base + (i - 1) * step, tail = s - (front - length);
                line.at(Math.max(s, front - length), f[i]);
                wide[i] = look.wide(s) * (float) Math.sqrt(Mth.clamp(tail / 1.1, 0, 1)) * (1 + 0.035f * Mth.sin((float) s * 1.1f - time * 0.13f) + 0.02f * Mth.sin((float) s * 2.7f + time * 0.09f));
                light[i] = light(level, f[i][0], f[i][1], f[i][2]);
                colour[i] = look.colour(s);
            }
            float[] v = mesh.made();
            int n = v.length / 8;
            float[] p = new float[n * 6];
            int[] ring = new int[n];
            for (int i = 0; i < n; i++) {
                int o = i * 8, w = i * 6;
                double x = Mth.clamp(v[o + 2] / step + 1, 0, STEPS + 1.999);
                int r = (int) x;
                double u = x - r, q = 1 - u;
                double[] a = f[r], b = f[r + 1];
                ring[i] = u < 0.5 ? r : r + 1;
                float thick = (float) (wide[r] * q + wide[r + 1] * u);
                double tx = a[3] * q + b[3] * u, ty = a[4] * q + b[4] * u, tz = a[5] * q + b[5] * u, ux = a[6] * q + b[6] * u, uy = a[7] * q + b[7] * u, uz = a[8] * q + b[8] * u;
                double sx = uy * tz - uz * ty, sy = uz * tx - ux * tz, sz = ux * ty - uy * tx;
                float lx = v[o] * thick, ly = v[o + 1] * thick, nx = v[o + 3], ny = v[o + 4], nz = v[o + 5];
                p[w] = (float) (a[0] * q + b[0] * u - here.x + sx * lx + ux * ly);
                p[w + 1] = (float) (a[1] * q + b[1] * u - here.y + sy * lx + uy * ly);
                p[w + 2] = (float) (a[2] * q + b[2] * u - here.z + sz * lx + uz * ly);
                p[w + 3] = (float) (sx * nx + ux * ny + tx * nz);
                p[w + 4] = (float) (sy * nx + uy * ny + ty * nz);
                p[w + 5] = (float) (sz * nx + uz * ny + tz * nz);
            }
            for (int i : mesh.groups.get("all")) {
                int w = i * 6, o = i * 8;
                out.addVertex(at, p[w], p[w + 1], p[w + 2]).setColor(colour[ring[i]]).setUv(v[o + 6], v[o + 7]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light[ring[i]]).setNormal(at, p[w + 3], p[w + 4], p[w + 5]);
            }
        }
    }

    private static Quaternionf frame(double[] f) {
        Vector3f t = new Vector3f((float) f[3], (float) f[4], (float) f[5]).normalize(), u = new Vector3f((float) f[6], (float) f[7], (float) f[8]), s = new Vector3f(u).cross(t).normalize();
        t.cross(s, u);
        return new Quaternionf().setFromNormalized(new Matrix3f(s, u, t));
    }

    /** The head, bent the way he is, and then the way he looks. Gives back where his shoulders are and how they are turned. */
    private static Quaternionf head(Level level, Mains.Line line, double s, float jaw, float pitch, float yaw, float roll, int colour, boolean cut, Vec3 here, PoseStack stack, MultiBufferSource buffers, Vector3f where) {
        double[] f = new double[9];
        line.at(s - NECK, f);
        where.set((float) (f[0] - here.x), (float) (f[1] - here.y), (float) (f[2] - here.z));
        Quaternionf root = frame(f), back = new Quaternionf(root).conjugate();
        int light = light(level, f[0], f[1], f[2]);
        for (Quaternionf q : skull.rotation) q.identity();
        line.at(s - NECK + 0.5, f);
        Quaternionf neck = new Quaternionf(back).mul(frame(f));
        line.at(s - NECK + 1.05, f);
        Quaternionf face = new Quaternionf(back).mul(frame(f));
        light = Math.max(light & 0xFFFF, light(level, f[0], f[1], f[2]) & 0xFFFF) | Math.max(light >> 16, light(level, f[0], f[1], f[2]) >> 16) << 16;
        skull.rotation[head.bone.get("neck")].set(neck);
        skull.rotation[head.bone.get("head")].set(new Quaternionf(neck).conjugate().mul(face));
        skull.turn("neck", pitch * 0.6f, yaw * 0.4f, roll * 0.4f);
        skull.turn("head", pitch * 0.4f, yaw * 0.6f, roll * 0.6f);
        skull.turn("jaw", -56 * (1 - jaw), 0, 0);
        skull.solve();
        stack.pushPose();
        stack.translate(where.x, where.y, where.z);
        stack.mulPose(root);
        if (cut) head.detail(stack.last().pose()); // a part of it needs every vertex of it
        head.skin(skull, stack.last().pose(), stack.last().normal());
        if (cut) head.draw(part(false), buffers.getBuffer(plain() ? HEAD_PACK : HEAD), light);
        else head.draw("all", buffers.getBuffer(plain() ? HEAD_PACK : HEAD), light, colour);
        stack.popPose();
        return root;
    }

    private static final int[][] PARTS = new int[2][];

    /** The triangles of his head, or of what it sits on. */
    private static int[] part(boolean above) {
        int i = above ? 1 : 0;
        if (PARTS[i] == null) PARTS[i] = head.of("all", above ? java.util.Set.of(head.bone.get("head"), head.bone.get("jaw")) : java.util.Set.of(head.bone.get("root"), head.bone.get("neck")));
        return PARTS[i];
    }

    /** Only the head, with the middle of it here. */
    static void skull(Vector3f at, Quaternionf turn, float jaw, PoseStack stack, MultiBufferSource buffers, int light) {
        for (Quaternionf q : skull.rotation) q.identity();
        skull.turn("jaw", -56 * (1 - jaw), 0, 0);
        skull.solve();
        Vector3f mid = skull.globalPosition[head.bone.get("head")];
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(turn);
        stack.translate(-mid.x, -mid.y, -mid.z);
        head.detail(stack.last().pose());
        head.skin(skull, stack.last().pose(), stack.last().normal());
        head.draw(part(true), buffers.getBuffer(plain() ? HEAD_PACK : HEAD), light);
        stack.popPose();
    }

    /** Skin from here to there. waist: how much thinner it is halfway. */
    static void neck(Vector3f from, Vector3f to, float a, float b, float waist, PoseStack stack, MultiBufferSource buffers, int light) {
        int n = 24;
        float sag = 0.10f * from.distance(to);
        for (int i = 0; i < n; i++) {
            float u = i / (n - 1f), w = Mth.sin(u * Mth.PI);
            from.lerp(to, u, TUBE.line[i]).sub(0, sag * w * 0.4f, 0);
            TUBE.thick[i] = Math.max(0.015f, Mth.lerp(u, a, b) - waist * w + 0.007f * Mth.sin(i * 1.7f));
            TUBE.light[i] = light;
        }
        TUBE.draw(n, 0.6f, 0.3f, -1, stack.last(), buffers.getBuffer(plain() ? ARM_PACK : ARM));
    }

    // ------------------------------------------------------------------ his arms

    /** A hand at the end of something, pointing along `way`, its palm to `palm`. */
    static void hand(Vector3f at, Vector3f way, Vector3f palm, float size, float curl, boolean left, int light, PoseStack stack, MultiBufferSource buffers) {
        for (Quaternionf q : fist.rotation) q.identity();
        for (int i = 0; i < 4; i++) {
            float k = Mth.clamp(curl + 0.05f * Mth.sin(i * 2.1f), -0.2f, 1);
            fist.turn("f" + i + "a", 62 * k, 0, 0);
            fist.turn("f" + i + "b", 74 * k, 0, 0);
            fist.turn("f" + i + "c", 52 * k, 0, 0);
        }
        fist.turn("f4a", 20 * curl, 40 * curl, 0);
        fist.turn("f4b", 0, 40 * curl, 0);
        fist.solve();
        Vector3f t = new Vector3f(way).normalize(), s = new Vector3f(palm).negate().cross(t);
        if (s.lengthSquared() < 1e-4f) s.set(1, 0, 0).cross(t);
        s.normalize();
        Vector3f u = new Vector3f(t).cross(s);
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(s, u, t)));
        stack.scale(size, size, size);
        hand.skin(fist, stack.last().pose(), stack.last().normal());
        hand.draw("all", buffers.getBuffer(plain() ? HAND_PACK : HAND), light);
        stack.popPose();
    }

    /** One that has more elbows the less far it has to go. Everything from where the pose stack is. */
    static void reach(Level level, Vec3 here, Vector3f from, Vector3f out, Vector3f to, float curl, float seed, float time, float thick, PoseStack stack, MultiBufferSource buffers) {
        float far = from.distance(to);
        if (far < 0.05f) return;
        Vector3f one = new Vector3f(from).add(new Vector3f(out).mul(Math.min(1.6f, 0.2f + far * 0.4f))), two = new Vector3f(to).lerp(from, 0.3f).add(0, 0.10f * far, 0);
        Vector3f way = new Vector3f(to).sub(from).normalize(), side = new Vector3f(way).cross(0, 1, 0);
        if (side.lengthSquared() < 0.01f) side.set(1, 0, 0);
        side.normalize();
        Vector3f over = new Vector3f(side).cross(way);
        int joints = 5, n = TUBE.rings;
        float amp = Math.min(far * 0.22f, 0.12f + 0.42f * (1 - Mth.clamp(far / 9.5f, 0, 1)));
        for (int i = 0; i < n; i++) {
            float u = i / (n - 1f), q = 1 - u, x = u * joints, saw = 1 - Math.abs(Mth.positiveModulo(x, 2) - 1) * 2, w = Mth.sin(u * Mth.PI);
            float bend = Math.abs(Math.round(x) - x), knob = (float) Math.exp(-bend * bend / 0.012f) * (i == 0 || i == n - 1 ? 0 : 1);
            float a = seed + Mth.floor(x + 0.5f) * 2.1f + 0.1f * Mth.sin(time * 0.05f + seed);
            Vector3f p = TUBE.line[i].set(from).mul(q * q * q).add(new Vector3f(one).mul(3 * q * q * u)).add(new Vector3f(two).mul(3 * q * u * u)).add(new Vector3f(to).mul(u * u * u));
            p.add(new Vector3f(side).mul(amp * w * saw * Mth.cos(a * 0.35f))).add(new Vector3f(over).mul(amp * w * saw * (0.55f + 0.3f * Mth.sin(a))));
            p.add(0, 0.02f * w * Mth.sin(time * 0.7f + u * 11), 0);
            TUBE.thick[i] = thick * (0.92f - 0.26f * u + 0.26f * knob + 0.10f * Mth.sin(x * Mth.TWO_PI - 1.2f));
            TUBE.light[i] = light(level, here.x + p.x, here.y + p.y, here.z + p.z);
        }
        TUBE.draw(n, 0.55f, seed, -1, stack.last(), buffers.getBuffer(plain() ? ARM_PACK : ARM));
        Vector3f last = new Vector3f(TUBE.line[n - 1]).sub(TUBE.line[n - 5]).normalize().lerp(way, 0.4f);
        Vector3f wrist = new Vector3f(TUBE.line[n - 1]).sub(new Vector3f(last).normalize().mul(0.03f));
        hand(wrist, last, new Vector3f(0, -1, 0), thick / 0.085f, curl, true, TUBE.light[n - 1], stack, buffers);
    }

    /** One with a single elbow, from his shoulder. */
    private static void limb(Vector3f from, Vector3f to, Vector3f pole, Vector3f palm, float curl, boolean left, int light, PoseStack stack, MultiBufferSource buffers) {
        Vector3f d = new Vector3f(to).sub(from);
        float l1 = 0.95f, l2 = 0.95f, l = Mth.clamp(d.length(), 0.3f, 1.88f);
        d.normalize();
        Vector3f bend = new Vector3f(pole).sub(new Vector3f(d).mul(pole.dot(d))).normalize(), elbow = new Vector3f(from).add(new Vector3f(d).mul(l / 2)).add(new Vector3f(bend).mul(Mth.sqrt(Math.max(0.004f, l1 * l1 - l * l / 4)))), end = new Vector3f(from).add(new Vector3f(d).mul(l));
        int n = 22;
        for (int i = 0; i < n; i++) {
            float u = i / (n - 1f) * 2, k = (float) Math.exp(-Mth.square((u - 1) / 0.13f));
            if (u < 1) from.lerp(elbow, u, TUBE.line[i]);
            else elbow.lerp(end, u - 1, TUBE.line[i]);
            TUBE.line[i].sub(new Vector3f(bend).mul(0.05f * k));
            TUBE.thick[i] = 0.105f - 0.022f * u + 0.014f * k + 0.012f * Mth.sin(u * 5.5f);
            TUBE.light[i] = light;
        }
        TUBE.draw(n, 0.6f, left ? 0 : 0.4f, -1, stack.last(), buffers.getBuffer(plain() ? ARM_PACK : ARM));
        Vector3f way = new Vector3f(end).sub(elbow).normalize();
        if (palm.y < -0.5f) way.set(way.x, 0, way.z).normalize().add(0, -0.12f, 0);
        hand(end, way, palm, 1.05f, curl, left, light, stack, buffers);
    }

    // ------------------------------------------------------------------ all of him

    @Override
    public void render(LongMan m, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Mains.Line line = m.line();
        if (line == null) return;
        Motion q = m.clientAnimation instanceof Motion old ? old : new Motion();
        m.clientAnimation = q;
        float time = m.tickCount + partial, dt = q.last < 0 ? 0 : Mth.clamp(time - q.last, 0, 5), t = Math.max(0, m.clientStateAge - 1 + partial);
        q.last = time;
        Vec3 here = m.getPosition(partial);
        double s = m.headAt(partial), length = m.length(partial);
        State state = m.state();
        Mains.Run run = m.run();
        boolean loose = m.loose();
        Level level = m.level();
        if (loose) s -= 0.35 * (1 - partial) * 0.5;
        float dead = m.deathTime > 0 ? Math.max(0, ShowingView.falls(m, partial)) : 0, limp = ramp(dead, 6, 46), hit = m.clientFlinchAge + partial < 7 ? Mth.sin(Mth.PI * (m.clientFlinchAge + partial) / 7) : 0;
        boolean pinned = !loose && cold(level, run, s);
        Look look = new Look() {
            @Override
            public float wide(double x) {
                return (loose ? 0.86f : 1) * (state == State.THRASH ? 1 + 0.07f * Mth.sin(time * 1.3f + (float) x * 3) : 1);
            }

            @Override
            public int colour(double x) {
                return !loose && cold(level, run, x) ? 0xFFA9CBE8 : -1;
            }
        };
        Vec3 lies = here.add(0, 0.13 * limp, 0); // a little lower, once he does not hold himself up
        body(level, line, s - NECK + 0.06, length - NECK, m.isAlive() && !pinned ? time : 0, look, lies, stack.last(), buffers);

        // what he looks at, and what his mouth does
        Entity near = level.getNearestPlayer(here.x, here.y, here.z, 7, e -> !e.isSpectator());
        double[] f = new double[9];
        line.at(s, f);
        float yawTo = 0, pitch = 0, jaw = 0.42f + 0.12f * Mth.sin(time * 0.09f), roll = 6 * Mth.sin(time * 0.037f), rear = 0;
        if (near != null && dead == 0 && !pinned) {
            Vector3f to = near.getEyePosition(partial).subtract(f[0], f[1], f[2]).toVector3f().rotate(frame(f).conjugate());
            yawTo = Mth.clamp((float) Mth.atan2(to.x, to.z) * Mth.RAD_TO_DEG, -46, 46);
            pitch = Mth.clamp((float) -Mth.atan2(to.y, new Vector3f(to.x, 0, to.z).length()) * Mth.RAD_TO_DEG, loose ? -38 : -22, 22);
        }
        boolean stares = LongManScene.stares(m, partial), cut = LongManScene.taken(m, partial);
        if (stares) { // right at them
            Vector3f to = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(f[0], f[1], f[2]).toVector3f().rotate(frame(f).conjugate());
            yawTo = Mth.clamp((float) Mth.atan2(to.x, to.z) * Mth.RAD_TO_DEG, -88, 88);
            pitch = Mth.clamp((float) -Mth.atan2(to.y, new Vector3f(to.x, 0, to.z).length()) * Mth.RAD_TO_DEG, -30, 30);
            jaw = 0.25f + 0.75f * ramp(ShowingView.time(partial), com.halcyon.entity.Showing.SLAPS - 2, com.halcyon.entity.Showing.SLAPS + 6);
        }
        if (state == State.THRASH) {
            jaw = 1;
            roll = 24 * Mth.sin(time * 0.9f);
        }
        if (loose && dead == 0) pitch -= 10;
        if (state == State.LUNGE) {
            rear = ramp(t, 0, LongMan.REAR - 2) * (1 - ramp(t, LongMan.REAR - 1, LongMan.REAR + 2));
            jaw = 0.4f + 0.6f * ramp(t, 3, LongMan.REAR);
        }
        if (state == State.MAUL) {
            jaw = 0.75f + 0.25f * Mth.sin(time * 1.1f);
            rear = 0.95f;
        }
        if (state == State.STUN) {
            pitch = 14;
            roll = 16 * Mth.sin(time * 0.4f);
        }
        float k = 1 - (float) Math.exp(-dt * 0.22f);
        q.look += (yawTo * (1 - limp) - q.look) * k;
        q.up += (pitch * (1 - limp) + 26 * limp - 10 * hit - q.up) * k;
        q.jaw += (Mth.lerp(limp, jaw, 0.9f) - q.jaw) * k;
        q.rear += (rear - q.rear) * (1 - (float) Math.exp(-dt * 0.5f));
        Vector3f shoulders = new Vector3f();
        Vec3 up = here.add(0, 0.13 * limp - (state == State.MAUL ? -0.35 : 0.42) * q.rear - (loose ? 0.12 * (1 - limp) : 0), 0);
        Quaternionf root = head(level, line, s, q.jaw, q.up - 34 * q.rear, q.look, roll * (1 - limp) + 30 * limp + 9 * hit, pinned ? 0xFFA9CBE8 : -1, cut, up, stack, buffers, shoulders);
        if (loose && m.deathTime > 0) {
            Vector3f at = new Vector3f(skull.globalPosition[head.bone.get("head")]).rotate(root).add(shoulders), end = new Vector3f(0, 0, 0.20f).rotate(skull.globalRotation[head.bone.get("neck")]).add(skull.globalPosition[head.bone.get("neck")]).rotate(root).add(shoulders);
            LongManScene.at(m, here.add(at.x, at.y, at.z), new Quaternionf(root).mul(skull.globalRotation[head.bone.get("head")]), here.add(end.x, end.y, end.z));
            if (cut && LongManScene.HEADLESS.contains(m.getId())) PartingView.scrap(end, new Vector3f(0, 0, 1).rotate(root), 0.17f, stack, buffers, light(level, here.x, here.y + 0.4, here.z));
        }
        if (loose) crawl(m, q, shoulders, root, state, t, dt, limp, here, partial, light, stack, buffers);
        else for (LongMan.Arm a : m.arms()) if (a.kind != 0) {
            Vec3 tip = a.was.lerp(a.tip, partial).subtract(here), from = a.from.subtract(here);
            float curl = a.phase == LongMan.HOLD ? 0.72f + 0.06f * Mth.sin(time * 0.8f) : a.kind == 2 ? ramp(a.age, 18, 30) * 0.8f : a.phase == LongMan.BACK ? 0.5f : 0.06f + 0.10f * Mth.sin(time * 0.45f);
            reach(level, here, from.toVector3f(), a.out.toVector3f(), tip.toVector3f(), curl, a.cell * 1.37f, time, 0.085f, stack, buffers);
        }
        super.render(m, yaw, partial, stack, buffers, light);
    }

    private static boolean cold(Level level, @Nullable Mains.Run run, double s) {
        if (run == null) return false;
        BlockState b = level.getBlockState(run.cells.get(run.cell(s)));
        return b.getBlock() instanceof Mains.Length && b.getValue(Mains.Length.GLASS) == Mains.Glass.COLD;
    }

    /** On the floor he goes hand over hand, and what is behind him comes after. */
    private static void crawl(LongMan m, Motion q, Vector3f shoulders, Quaternionf root, State state, float t, float dt, float limp, Vec3 here, float partial, int light, PoseStack stack, MultiBufferSource buffers) {
        Entity held = m.held();
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1;
            Vector3f from = new Vector3f(side * 0.30f, 0.02f, 0.33f).rotate(root).add(shoulders), rest = new Vector3f(side * 0.72f, 0, 1.45f).rotate(root).add(shoulders), pole = new Vector3f(side * 0.5f, 1, -0.4f).rotate(root);
            rest.y = 0.05f;
            Vec3 world = here.add(rest.x, 0, rest.z);
            if (!q.stood || q.plant[i].distance(world.toVector3f()) > 6) {
                q.plant[i].set(world.toVector3f());
                q.was[i].set(q.plant[i]);
            }
            Vector3f back = new Vector3f(q.plant[i]).sub(world.toVector3f());
            q.since[i] += dt;
            if (back.length() > 1.05f && q.since[i] > 5 && q.since[1 - i] > 3.2f && limp == 0) {
                q.was[i].set(q.plant[i]);
                q.plant[i].set(world.toVector3f()).add(new Vector3f(0, 0, 0.35f).rotate(root).mul(1, 0, 1));
                q.since[i] = 0;
            }
            float u = Mth.clamp(q.since[i] / 4.5f, 0, 1);
            Vector3f to = new Vector3f(q.was[i]).lerp(q.plant[i], u * u * (3 - 2 * u)).sub(here.toVector3f()).add(0, 0.42f * Mth.sin(u * Mth.PI), 0), palm = new Vector3f(0, -1, 0);
            float curl = 0.15f + 0.3f * Mth.sin(u * Mth.PI);
            if (state == State.LUNGE) {
                float wind = ramp(t, 0, LongMan.REAR - 2), leap = ramp(t, LongMan.REAR - 1, LongMan.REAR + 2);
                Vector3f lifted = new Vector3f(side * 0.85f, 1.1f, 0.75f).rotate(root).add(shoulders), out = new Vector3f(side * 0.35f, 0.25f, 2.2f).rotate(root).add(shoulders);
                to.lerp(lifted, wind).lerp(out, leap);
                curl = 0.35f * wind - 0.4f * leap;
                q.since[i] = 0;
                q.was[i].set(q.plant[i].set(world.toVector3f()));
            } else if (state == State.MAUL && held != null) {
                Vector3f body = held.getPosition(partial).subtract(here).toVector3f();
                to.set(body).add(new Vector3f(side * 0.3f, 1.15f, 0).rotate(root));
                palm.set(-side, 0, 0).rotate(root);
                curl = 0.7f;
            }
            limb(from, to, pole, palm, Mth.lerp(limp, curl, 0.4f), i == 0, light, stack, buffers);
        }
        q.stood = true;
    }

    /** What he takes somebody down, and his arms out of it. In the space of the Ending. */
    static void drain(com.halcyon.entity.Ending ending, LastMoments.Scene scene, HoundPose body, float t, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float open = ramp(t, 0, 3), time = ending.tickCount + partial;
        stack.pushPose();
        stack.translate(-0.5, 0.004 - 0.05 * (1 - open), -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(com.halcyon.registry.ModBlocks.DRAIN_PIPE.get().defaultBlockState(), stack, buffers, light, OverlayTexture.NO_OVERLAY, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, RenderType.cutout());
        stack.popPose();
        VertexConsumer black = buffers.getBuffer(RenderType.entitySolid(Halcyon.id("textures/block/drain_pipe.png")));
        PoseStack.Pose at = stack.last();
        for (int i = 0; i < 12; i++) {
            float a = i * Mth.TWO_PI / 12, b = (i + 1) * Mth.TWO_PI / 12;
            for (float[] p : new float[][] {{0, 0}, {Mth.sin(a), Mth.cos(a)}, {Mth.sin(b), Mth.cos(b)}, {0, 0}}) black.addVertex(at, p[0] * 0.115f, 0.012f, p[1] * 0.115f).setColor(0xFF000000).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0).setNormal(at, 0, 1, 0);
        }
        Vec3 here = ending.position();
        Vector3f up = new Vector3f(0, 1, 0);
        int first = com.halcyon.entity.Ending.PULLS[0];
        if (t < first + 8) { // round both their ankles
            float out = ramp(t, 0, 7), in = ramp(t, first, first + 5);
            Vector3f to = new Vector3f(0.02f, 0.02f, 0).lerp(new Vector3f(0.24f, 0.62f, 0.24f), Math.min(1, out * 1.6f)).lerp(new Vector3f(0.06f, 0.24f, 0.17f), ramp(t, 5, 11)).lerp(new Vector3f(0, -0.4f, 0), in);
            thin(new Vector3f(0, -0.3f, 0), up, to, 0.05f + 0.8f * ramp(t, 9, 13), 1, time, light, stack, buffers);
        }
        int face = com.halcyon.entity.Ending.FACE_HELD;
        if (t > face - 12 && t < com.halcyon.entity.Ending.GONE) { // and then the last of them
            Vec3 f = scene.face(partial);
            Vector3f over = scene.local(f).add(0, 0.20f, 0.06f);
            float out = ramp(t, face - 12, face - 2), on = ramp(t, face - 4, face + 5);
            Vector3f to = new Vector3f(0, 0.05f, 0.12f).lerp(new Vector3f(0.05f, 0.85f, 0.50f), out).lerp(over, on);
            if (to.y > -0.1f) thin(new Vector3f(0, -0.3f, 0.02f), up, to, 0.05f + 0.55f * on, 2.6f, time, light, stack, buffers);
        }
    }

    /** One that has come up through something that small, and bends over whatever it wants. */
    private static void thin(Vector3f from, Vector3f out, Vector3f to, float curl, float seed, float time, int light, PoseStack stack, MultiBufferSource buffers) {
        int n = TUBE.rings;
        Vector3f one = new Vector3f(from).add(new Vector3f(out).mul(0.35f + Math.max(0, to.y) * 1.1f)), two = new Vector3f(to).add(to.x * 0.6f, 0.28f, to.z * 0.6f + 0.10f);
        for (int i = 0; i < n; i++) {
            float u = i / (n - 1f), q = 1 - u;
            TUBE.line[i].set(from).mul(q * q * q).add(new Vector3f(one).mul(3 * q * q * u)).add(new Vector3f(two).mul(3 * q * u * u)).add(new Vector3f(to).mul(u * u * u)).add(0.012f * Mth.sin(u * 14 + time * 0.5f), 0, 0.012f * Mth.cos(u * 11 + time * 0.4f));
            TUBE.thick[i] = 0.058f - 0.010f * u + 0.010f * (float) Math.exp(-Mth.square((u - 0.5f) / 0.07f));
            TUBE.light[i] = light;
        }
        TUBE.draw(n, 0.8f, seed, -1, stack.last(), buffers.getBuffer(plain() ? ARM_PACK : ARM));
        Vector3f way = new Vector3f(TUBE.line[n - 1]).sub(TUBE.line[n - 5]).normalize();
        hand(TUBE.line[n - 1], way, new Vector3f(-to.x, -0.3f, -to.z - 0.05f), 0.72f, curl, true, light, stack, buffers);
    }

    @Override protected boolean shouldShowName(LongMan m) { return false; }
    @Override public ResourceLocation getTextureLocation(LongMan m) { return TEXTURE; }

    // ------------------------------------------------------------------ and somewhere else, going by

    public static class PassingBy extends EntityRenderer<Passing> {
        private float look;

        public PassingBy(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(Passing p, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            Mains.Run run = p.run();
            if (run == null || near == null) return;
            double s = p.headAt(partial), end = run.length();
            if (s < 0 || s - LongMan.WHOLE > end) return;
            Vec3 here = p.getPosition(partial);
            float time = p.level().getGameTime() % 100000 + partial;
            body(p.level(), run, s - NECK + 0.06, LongMan.WHOLE, time, new Look() {
                @Override public float wide(double x) { return x < 0.05 || x > end - 0.05 ? 0.2f : 1; }
                @Override public int colour(double x) { return -1; }
            }, here, stack.last(), buffers);
            if (s < end - 0.2 && s > 1) {
                double[] f = new double[9];
                run.at(s, f);
                Vector3f to = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(f[0], f[1], f[2]).toVector3f().rotate(frame(f).conjugate());
                boolean near = to.length() < 6;
                float turn = near ? Mth.clamp((float) Mth.atan2(to.x, to.z) * Mth.RAD_TO_DEG, -50, 50) : 0, nod = near ? Mth.clamp((float) -Mth.atan2(to.y, Mth.sqrt(to.x * to.x + to.z * to.z)) * Mth.RAD_TO_DEG, -24, 24) : 0;
                look += (turn - look) * 0.05f;
                head(p.level(), run, s, 0.45f + 0.1f * Mth.sin(time * 0.09f), nod, look, 8 * Mth.sin(time * 0.04f), -1, false, here, stack, buffers, new Vector3f());
            }
        }

        @Override public ResourceLocation getTextureLocation(Passing p) { return TEXTURE; }
    }
}
