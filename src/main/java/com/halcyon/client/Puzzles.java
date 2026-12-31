package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.deco.Prop;
import com.halcyon.puzzle.CableEntity;
import com.halcyon.puzzle.ChoirEntity;
import com.halcyon.puzzle.FittingEntity;
import com.halcyon.puzzle.PuzzleEntity;
import com.halcyon.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What moves in the puzzles as big as a room (com.halcyon.puzzle): the cable on its way round the posts, the line with the presses, and the heads with the grate above.
 * The pieces are those of art/blocks/puzzles.py. Each room is drawn from the one block that keeps track of it, and right, up and out are measured as PuzzleEntity.at does.
 */
public abstract class Puzzles<T extends PuzzleEntity> implements BlockEntityRenderer<T> {
    private static final RenderType SOFT = RenderType.entityCutoutNoCull(ResourceLocation.withDefaultNamespace("textures/misc/white.png")), HALO = RenderType.entityTranslucentEmissive(Halcyon.id("textures/entity/puzzle_glow.png"));
    private static final int AMBER = 0xFFB030, RED = 0xFF3A22, GREEN = 0x58FF9A, SPARK = 0xA8D8FF;

    static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerBlockEntityRenderer(ModBlocks.CABLE.get(), c -> new Cable());
            e.registerBlockEntityRenderer(ModBlocks.FITTING.get(), c -> new Fitting());
            e.registerBlockEntityRenderer(ModBlocks.CHOIR.get(), c -> new Choir());
        });
    }

    /** For the checks: what went wrong in one of them just now, SHORTED or GRATE. */
    static String seen = "";
    static long seenAt;

    static boolean sees(String what) { return seen.equals(what) && net.minecraft.Util.getMillis() - seenAt < 250; }

    static void see(String what) {
        seen = what;
        seenAt = net.minecraft.Util.getMillis();
    }

    // ---- the one frame that is being drawn
    PoseStack pose;
    MultiBufferSource buffers;
    Machines.Pen pen;
    Level level;
    Vec3 base;
    /** The level's time with the part of a tick that has gone by. */
    double now;
    private final List<Object[]> halos = new ArrayList<>();

    abstract void draw(T p, float partial);

    @Override
    public void render(T p, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (p.getLevel() == null) return;
        this.pose = pose;
        this.buffers = buffers;
        level = p.getLevel();
        base = Vec3.atLowerCornerOf(p.getBlockPos());
        now = level.getGameTime() + partial;
        pen = new Machines.Pen(pose, buffers, light, new ArrayList<>(), new ArrayList<>());
        halos.clear();
        draw(p, partial);
        if (buffers instanceof MultiBufferSource.BufferSource all) {
            all.endBatch(SOFT);
            all.endBatch(Sheets.cutoutBlockSheet());
        }
        pen.shine();
        if (!halos.isEmpty()) {
            var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            VertexConsumer to = buffers.getBuffer(HALO);
            for (Object[] h : halos) {
                Vec3 at = ((Vec3) h[0]).subtract(base);
                float size = (float) h[1];
                Vector3f left = new Vector3f(camera.getLeftVector()).mul(size), up = new Vector3f(camera.getUpVector()).mul(size), toward = camera.getPosition().subtract((Vec3) h[0]).normalize().toVector3f().mul(.10f);
                for (int[] c : new int[][] {{1, 1, 0, 0}, {1, -1, 0, 1}, {-1, -1, 1, 1}, {-1, 1, 1, 0}})
                    to.addVertex(pose.last(), (float) at.x + left.x * c[0] + up.x * c[1] + toward.x, (float) at.y + left.y * c[0] + up.y * c[1] + toward.y, (float) at.z + left.z * c[0] + up.z * c[1] + toward.z)
                            .setColor((int) h[2]).setUv(c[2], c[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            }
            if (buffers instanceof MultiBufferSource.BufferSource all) all.endBatch(HALO);
        }
    }

    void halo(Vec3 at, float size, int rgb, float how) {
        if (how > .02f) halos.add(new Object[] {at, size, rgb | (int) (Mth.clamp(how, 0, 1) * 255) << 24});
    }

    int light(Vec3 at, int least) {
        int light = LevelRenderer.getLightColor(level, BlockPos.containing(at));
        return LightTexture.pack(Math.max(LightTexture.block(light), least), LightTexture.sky(light));
    }

    /** From here on what is drawn stands on that place, and its front looks to where the front of the puzzle does. */
    void stand(T p, double right, double up, double out) {
        Vec3 at = p.at(right, up, out).subtract(base);
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - p.facing().toYRot()));
    }

    /** A piece with the middle of its block's floor where the pose is. */
    void piece(String name, int light) { piece(name, 1, 1, 1, light); }

    void piece(String name, float r, float g, float b, int light) {
        pose.pushPose();
        pose.translate(-.5, 0, -.5);
        pen.quads(name, r, g, b, light);
        pose.popPose();
    }

    interface Skin { int color(float along); }
    interface Shine { int light(int point, float along); }

    /** Something round along places in the world. */
    void tube(List<Vec3> line, float r, int sides, Skin skin, Shine shine) {
        int n = line.size();
        if (n < 2) return;
        VertexConsumer to = buffers.getBuffer(SOFT);
        Vector3f side = null;
        Vector3f[] ring = new Vector3f[sides], out = new Vector3f[sides], lastRing = null, lastOut = null;
        float along = 0;
        int lastColor = 0, lastLight = 0;
        for (int i = 0; i < n; i++) {
            Vec3 at = line.get(i);
            Vector3f way = line.get(Math.min(i + 1, n - 1)).subtract(line.get(Math.max(i - 1, 0))).toVector3f();
            if (way.lengthSquared() < 1e-9f) continue;
            way.normalize();
            if (side == null) side = Math.abs(way.y) < .9f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
            side.sub(new Vector3f(way).mul(side.dot(way)));
            if (side.lengthSquared() < 1e-6f) side.set(way.z, way.x, way.y).sub(new Vector3f(way).mul(new Vector3f(way.z, way.x, way.y).dot(way)));
            side.normalize();
            Vector3f other = new Vector3f(way).cross(side);
            if (i > 0) along += (float) at.distanceTo(line.get(i - 1));
            ring = new Vector3f[sides];
            out = new Vector3f[sides];
            for (int j = 0; j < sides; j++) {
                float a = j * Mth.TWO_PI / sides;
                out[j] = new Vector3f(side).mul(Mth.cos(a)).add(new Vector3f(other).mul(Mth.sin(a)));
                ring[j] = new Vector3f(out[j]).mul(r).add((float) (at.x - base.x), (float) (at.y - base.y), (float) (at.z - base.z));
            }
            int color = skin.color(along), light = shine.light(i, along);
            if (lastRing != null) for (int j = 0; j < sides; j++) {
                int k = (j + 1) % sides;
                corner(to, lastRing[j], lastOut[j], lastColor, lastLight);
                corner(to, ring[j], out[j], color, light);
                corner(to, ring[k], out[k], color, light);
                corner(to, lastRing[k], lastOut[k], lastColor, lastLight);
            }
            lastRing = ring;
            lastOut = out;
            lastColor = color;
            lastLight = light;
        }
    }

    private void corner(VertexConsumer to, Vector3f at, Vector3f normal, int argb, int light) {
        to.addVertex(pose.last(), at.x, at.y, at.z).setColor(argb).setUv(.5f, .5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(), normal.x, normal.y, normal.z);
    }

    static float ramp(double t) {
        float k = (float) Mth.clamp(t, 0, 1);
        return k * k * (3 - 2 * k);
    }

    static int blend(int from, int to, float k) {
        int r = (int) Mth.lerp(k, from >> 16 & 255, to >> 16 & 255), g = (int) Mth.lerp(k, from >> 8 & 255, to >> 8 & 255), b = (int) Mth.lerp(k, from & 255, to & 255);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Sees the whole room, even from where its middle is behind somebody. */
    @Override public boolean shouldRenderOffScreen(T p) { return true; }
    @Override public int getViewDistance() { return 40; }
    @Override public AABB getRenderBoundingBox(T p) { return new AABB(p.getBlockPos()).inflate(21, 7, 21); }

    // ======== the cable
    /** Who carries the end of which. */
    private static final Map<Integer, CableEntity> CARRIED = new HashMap<>();

    @Nullable
    private static CableEntity carried(LivingEntity who) {
        CableEntity cable = CARRIED.get(who.getId());
        if (cable == null) return null;
        if (!cable.isRemoved() && cable.getLevel() == who.level() && cable.holder() == who.getId()) return cable;
        CARRIED.remove(who.getId());
        return null;
    }

    /** Whether whoever plays has the plug in their left hand. */
    public static boolean letGo() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && !CARRIED.isEmpty() && carried(player) != null;
    }

    static void onHand(RenderHandEvent event) {
        if (letGo() && (event.getHand() == InteractionHand.OFF_HAND || event.getItemStack().isEmpty() && com.halcyon.limb.Arms.lost(Minecraft.getInstance().player))) event.setCanceled(true);
    }

    /** What others see: an arm held out with the plug in it. */
    public static void pose(HumanoidModel<?> model, LivingEntity who) {
        if (CARRIED.isEmpty() || carried(who) == null) return;
        ModelPart arm = who instanceof Player p && com.halcyon.limb.Arms.lost(p) ? model.rightArm : model.leftArm;
        arm.xRot = -.95f;
        arm.yRot = 0;
        arm.zRot = 0;
    }

    private static final class Cable extends Puzzles<CableEntity> {
        private static final double WRAP = .078;

        @Override
        void draw(CableEntity p, float partial) {
            Minecraft mc = Minecraft.getInstance();
            Vec3 out = p.outlet(), socket = p.socket();
            Entity who = p.holder() >= 0 ? level.getEntity(p.holder()) : null;
            for (int i = 0; i < p.posts().size(); i++) if (p.lit(i)) { // what lies against a post runs through it
                var post = p.posts().get(i);
                Vec3 at = new Vec3(post.x(), base.y + 1.10, post.z());
                float beat = .72f + .14f * Mth.sin((float) now * .5f + i * 2) + .10f * Mth.sin((float) now * 1.7f + i);
                halo(at, .30f, AMBER, beat);
                halo(at.add(0, -.12, 0), .75f, AMBER, beat * .35f);
                List<Vec3> ring = new ArrayList<>();
                for (int k = 0; k <= 16; k++) ring.add(at.add(.070 * Math.cos(k * Math.PI / 8), -.185, .070 * Math.sin(k * Math.PI / 8)));
                tube(ring, .012f, 5, a -> 0xFFFFC060, (a, b) -> LightTexture.FULL_BRIGHT);
            }
            double since = now - p.shortedAt();
            if (since >= 0 && since < 14 && p.shorted() >= 0 && p.shorted() < p.posts().size()) {
                var post = p.posts().get(p.shorted());
                see("SHORTED");
                shorts(new Vec3(post.x(), base.y + 1, post.z()), (float) (1 - since / 14));
            }

            Vec3 end, back; // where its last bit is, and where that comes from
            if (p.finished() && socket != null) {
                Direction f = Direction.NORTH;
                for (int up = 0; up < 2; up++) {
                    var state = level.getBlockState(BlockPos.containing(socket.x, socket.y - up * .5, socket.z));
                    if (state.is(ModBlocks.CABLE_SOCKET.get())) f = state.getValue(Prop.FACING);
                }
                Vec3 at = plugged(socket, f);
                int light = light(at.add(f.getStepX() * .4, 0, f.getStepZ() * .4), 6);
                pose.pushPose();
                pose.translate(at.x - base.x, at.y - base.y, at.z - base.z);
                pose.mulPose(Axis.YP.rotationDegrees(-f.toYRot()));
                piece("plug", light);
                pose.popPose();
                halo(at.add(f.getStepX() * .1, .5, f.getStepZ() * .1), .5f, GREEN, .5f + .1f * Mth.sin((float) now * .3f));
                end = at;
                back = at.add(f.getStepX() * .5, -.28, f.getStepZ() * .5);
            } else if (who instanceof LivingEntity one) {
                CARRIED.put(one.getId(), p);
                boolean right = one instanceof Player player && com.halcyon.limb.Arms.lost(player);
                Vec3 at = one.getPosition(partial);
                if (one == mc.player && mc.options.getCameraType().isFirstPerson()) {
                    var camera = mc.gameRenderer.getMainCamera();
                    Quaternionf turn = new Quaternionf(camera.rotation());
                    float walk = mc.player.walkDist - mc.player.walkDistO, step = (mc.player.walkDist + walk * partial) * Mth.PI, bob = Mth.lerp(partial, mc.player.oBob, mc.player.bob);
                    Vector3f hand = new Vector3f((right ? .34f : -.34f) + Mth.sin(step) * bob * .12f, -.30f - Math.abs(Mth.cos(step) * bob) * .16f, -.62f);
                    Vec3 eye = camera.getPosition();
                    int light = light(eye, 0);
                    pose.pushPose();
                    pose.translate(eye.x - base.x, eye.y - base.y, eye.z - base.z);
                    pose.mulPose(turn);
                    pose.translate(hand.x, hand.y, hand.z);
                    pose.mulPose(Axis.YP.rotationDegrees(right ? 9 : -9));
                    pose.mulPose(Axis.XP.rotationDegrees(12));
                    pose.pushPose(); // the plug sticks out of the fist
                    pose.translate(0, .01, .06);
                    pose.mulPose(Axis.ZP.rotationDegrees(3 * Mth.sin((float) now * .9f)));
                    piece("plug", light);
                    pose.popPose();
                    pose.mulPose(Axis.XP.rotationDegrees(-78));
                    pose.scale(.80f, .95f, .80f);
                    Donors.limb(mc.player, pose, buffers, light);
                    pose.popPose();
                    end = eye.add(new Vec3(turn.transform(new Vector3f(hand).add(right ? .02f : -.02f, -.05f, .04f))));
                    back = end.add(new Vec3(turn.transform(new Vector3f(right ? .10f : -.10f, -.45f, .10f))));
                } else {
                    float body = one instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : 0;
                    double a = Math.toRadians(body), side = right ? -.33 : .33, up = one.isCrouching() ? .80 : .98;
                    Vec3 ahead = new Vec3(-Math.sin(a), 0, Math.cos(a));
                    end = at.add(Math.cos(a) * side, up, Math.sin(a) * side).add(ahead.scale(.46));
                    pose.pushPose();
                    pose.translate(end.x - base.x, end.y - base.y, end.z - base.z);
                    pose.mulPose(Axis.YP.rotationDegrees(180 - body));
                    piece("plug", light(at.add(0, 1, 0), 0));
                    pose.popPose();
                    back = end.subtract(ahead.scale(.25)).add(0, -.40, 0);
                }
            } else { // it hangs from the reel, and somebody has only to take it
                Direction f = p.facing();
                Vec3 at = out.add(f.getStepX() * .10, -.40, f.getStepZ() * .10);
                pose.pushPose();
                pose.translate(at.x - base.x, at.y - base.y, at.z - base.z);
                pose.mulPose(Axis.YP.rotationDegrees(180 - f.toYRot()));
                pose.mulPose(Axis.XP.rotationDegrees(-80 + 4 * Mth.sin((float) now * .07f)));
                piece("plug", light(at.add(f.getStepX() * .4, 0, f.getStepZ() * .4), 5));
                pose.popPose();
                if (p.live()) halo(at.add(0, -.25, 0), .16f, SPARK, Mth.sin((float) now * 1.3f) * Mth.sin((float) now * .23f) - .4f);
                List<Vec3> line = new ArrayList<>();
                bezier(line, out.add(f.getStepX() * -.05, 0, f.getStepZ() * -.05), out.add(f.getStepX() * .10, 0, f.getStepZ() * .10), at.add(0, .22, 0), at, 12);
                cable(p, line, false);
                return;
            }
            cable(p, line(p, out, end, back), p.live());
        }

        private static Vec3 plugged(Vec3 socket, Direction f) { return socket.add(f.getStepX() * .12 + f.getStepX() * -.03, 0, f.getStepZ() * .12 + f.getStepZ() * -.03); }

        /** From the reel, tight round each post on the side it lies on, to where it ends. */
        private static List<Vec3> line(CableEntity p, Vec3 from, Vec3 end, Vec3 back) {
            int n = p.bends() + 2;
            double[] x = new double[n], z = new double[n], r = new double[n], way = new double[n];
            x[0] = from.x; z[0] = from.z; x[n - 1] = end.x; z[n - 1] = end.z;
            for (int i = 1; i < n - 1; i++) {
                var post = p.posts().get(p.post(i - 1));
                x[i] = post.x();
                z[i] = post.z();
                r[i] = -p.way(i - 1) * WRAP;
            }
            for (int i = 0; i < n - 1; i++) {
                double dx = x[i + 1] - x[i], dz = z[i + 1] - z[i];
                way[i] = Math.atan2(dz, dx) - Math.asin(Mth.clamp((r[i] - r[i + 1]) / Math.max(Math.hypot(dx, dz), .01), -1, 1));
            }
            List<Vec3> line = new ArrayList<>();
            double y = from.y;
            for (int i = 0; i < n - 1; i++) {
                Vec3 a = new Vec3(x[i] - Math.sin(way[i]) * r[i], i == 0 ? from.y : y, z[i] + Math.cos(way[i]) * r[i]);
                if (i > 0) { // round the post
                    double turn = way[i] - way[i - 1], w = p.way(i - 1);
                    turn = (turn * w % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI);
                    if (turn > 2 * Math.PI - .5) turn = 0;
                    int steps = Mth.ceil(turn / .35);
                    for (int k = 0; k <= steps; k++) {
                        double t = way[i - 1] + w * turn * k / Math.max(steps, 1);
                        line.add(new Vec3(x[i] - Math.sin(t) * r[i], y, z[i] + Math.cos(t) * r[i]));
                    }
                }
                if (i == n - 2) {
                    double far = a.distanceTo(end);
                    Vec3 along = new Vec3(Math.cos(way[i]), 0, Math.sin(way[i])).scale(far * .4);
                    Vec3 pull = end.add(back.subtract(end).scale(Math.min(1, far * .5)));
                    double low = Math.min(a.y - .05, .12 * far);
                    bezier(line, a, a.add(along).add(0, -Math.min(low, .5), 0), pull, end, Math.max(10, Mth.ceil(far * 5)));
                } else {
                    Vec3 b = new Vec3(x[i + 1] - Math.sin(way[i]) * r[i + 1], y, z[i + 1] + Math.cos(way[i]) * r[i + 1]);
                    double far = a.distanceTo(b), low = Math.min(.03 * far + .004 * far * far, .55);
                    int steps = Math.max(4, Mth.ceil(far * 3));
                    for (int k = 0; k <= steps; k++) {
                        double t = k / (double) steps;
                        line.add(a.lerp(b, t).add(0, -4 * low * t * (1 - t), 0));
                    }
                }
            }
            line.removeIf(new java.util.function.Predicate<>() {
                private Vec3 last;
                @Override public boolean test(Vec3 v) {
                    if (last != null && last.distanceToSqr(v) < 1e-6) return true;
                    last = v;
                    return false;
                }
            });
            return line;
        }

        private static void bezier(List<Vec3> line, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int n) {
            for (int k = 0; k <= n; k++) {
                double s = k / (double) n, q = 1 - s;
                line.add(a.scale(q * q * q).add(b.scale(3 * q * q * s)).add(c.scale(3 * q * s * s)).add(d.scale(s * s * s)));
            }
        }

        /** Black rubber, with what runs through it every now and then. */
        private void cable(CableEntity p, List<Vec3> line, boolean live) {
            int[] lights = new int[line.size()];
            for (int i = 0; i < lights.length; i++) lights[i] = i % 5 == 0 ? light(line.get(i), 1) : lights[i - 1];
            float speed = p.finished() ? .55f : .30f, gap = p.finished() ? 2.2f : 3.4f;
            java.util.function.Function<Float, Float> pulse = a -> {
                float d = Mth.positiveModulo(a - (float) (now % 100000) * speed, gap);
                return live ? (float) Math.exp(-Math.pow((d - .5) / .20, 2)) : 0f;
            };
            tube(line, .029f, 7, a -> blend(0x24201E, 0xFF9A30, pulse.apply(a)), (i, a) -> pulse.apply(a) > .25f ? LightTexture.FULL_BRIGHT : lights[i]);
            if (!live) return;
            float along = 0;
            for (int i = 1; i < line.size(); i++) {
                float next = along + (float) line.get(i).distanceTo(line.get(i - 1));
                for (float at = (float) (now % 100000) * speed % gap + .5f; at <= next; at += gap) if (at > along) halo(line.get(i - 1).lerp(line.get(i), (at - along) / (next - along)), .20f, AMBER, .55f);
                along = next;
            }
        }

        private void shorts(Vec3 at, float how) {
            halo(at, .5f + 1.4f * how, SPARK, how);
            halo(at, .35f, 0xFFFFFF, how);
            java.util.Random r = new java.util.Random((long) (now * 1.5));
            for (int i = 0; i < 6; i++) {
                List<Vec3> bolt = new ArrayList<>(List.of(at));
                Vec3 v = at, way = new Vec3(r.nextGaussian(), r.nextGaussian() - .4, r.nextGaussian()).normalize();
                for (int k = 0; k < 7; k++) {
                    v = v.add(way.scale(.16)).add(r.nextGaussian() * .07, r.nextGaussian() * .07, r.nextGaussian() * .07);
                    bolt.add(v);
                }
                tube(bolt, .010f * how + .002f, 4, a -> 0xFFE8F6FF, (k, a) -> LightTexture.FULL_BRIGHT);
            }
        }
    }

    // ======== the line
    private static final class Fitting extends Puzzles<FittingEntity> {
        /** How high the trunk stands, where a press rests, where its foot is once it is down, and how much of what it holds is below that. */
        private static final float STAND = (float) FittingEntity.BELT + .135f, REST = 2.68f;
        private static final float[] FOOT = {STAND + .60f, STAND + .80f, STAND + 1.13f}, BELOW = {.60f, .80f, .43f}, AHEAD = {.24f, 0, 0};
        private static final String[] KIND = {"core_", "arms_", "head_"};

        @Override
        void draw(FittingEntity p, float partial) {
            double trunk = p.trunk(now);
            boolean moves = p.started() >= 0 && (p.refused() >= 0 || trunk < FittingEntity.GATE);
            double off = trunk < 0 ? 0 : (trunk - FittingEntity.START) % .25;
            for (int i = 0; i < 62; i++) {
                double x = .1 + i * .25 + off;
                stand(p, x, 0, FittingEntity.LINE);
                piece("slat", light(p.at(x, 1, FittingEntity.LINE), 0));
                pose.popPose();
            }
            console(p);
            for (int k = 0; k < 3; k++) press(p, k);

            if (looks(p) > 8 && looks(p) < 20) see("SCANS");
            if (trunk > 15.9 && !p.finished()) see("FALLS");
            if (trunk >= 0) {
                boolean fights = p.refused() >= 0;
                double fall = Math.max(0, trunk - 15.5), tip = Math.min(fall * 95, 80);
                stand(p, trunk, STAND + .012 * (moves ? Math.sin(now * 2.1) : 0) - fall * fall * 1.1, FittingEntity.LINE);
                if (fights) pose.mulPose(Axis.YP.rotationDegrees(7 * Mth.sin((float) now * 1.9f)));
                pose.mulPose(Axis.ZP.rotationDegrees((float) tip + (fights ? 3 * Mth.sin((float) now * 2.7f) : 0)));
                body(p, light(p.at(trunk, 1.4, FittingEntity.LINE), p.finished() ? 9 : 0), p.on(0), p.on(1), p.on(2), p.finished(), fights || p.finished());
                pose.popPose();
            }
            // the one behind the glass is as it should be, and has been for long
            if (p.want(0) >= 0) {
                stand(p, 2.5, 1.19, -6);
                pose.scale(1.6f, 1.6f, 1.6f);
                pose.mulPose(Axis.YP.rotationDegrees(5 * Mth.sin((float) now * .013f)));
                body(p, LightTexture.pack(15, 0), p.want(0), p.want(1), p.want(2), false, false);
                pose.popPose();
                halo(p.at(2.5, 3.7, -6.2), .7f, 0xE8F0D8, .45f);
            }
            // and what looks at them
            double looks = looks(p);
            boolean scans = looks >= 0;
            int color = p.finished() ? GREEN : RED;
            float how = scans ? 1 : p.finished() || p.refused() >= 0 ? .8f : p.live() ? .3f : 0;
            for (double side : new double[] {-.47, .47}) halo(p.at(FittingEntity.GATE - .3, 2.9, FittingEntity.LINE + side), .28f, color, how);
            if (scans) {
                float high = 1.45f + .75f * Mth.cos((float) looks * .25f), z = (float) FittingEntity.LINE;
                stand(p, FittingEntity.GATE, 0, z);
                for (int i = 0; i < 3; i++) sheet(high, .02f + i * .05f, .30f - i * .09f);
                pose.popPose();
                for (double side : new double[] {-.45, .45}) halo(p.at(FittingEntity.GATE, high, z + side), .22f, RED, .9f);
            }
        }

        /** How long the trunk has been looked at, or -1. */
        private double looks(FittingEntity p) { return p.started() < 0 || p.refused() >= 0 ? -1 : Math.max(-1, now - p.started() - (FittingEntity.GATE - FittingEntity.START) / .048); }

        /** Light that lies flat across the arch. */
        private void sheet(float high, float thick, float alpha) {
            float w = .42f;
            for (float y : new float[] {high - thick, high + thick}) for (int side = 0; side < 2; side++) {
                float[][] c = {{-w, -w}, {-w, w}, {w, w}, {w, -w}};
                for (int i = 0; i < 4; i++) { float[] v = c[side == 0 ? i : 3 - i]; pen.corner(pen.beams(), .5f - v[0], y - .5f, v[1], 0, 0, RED, alpha * .5f); }
            }
        }

        private void console(FittingEntity p) {
            Vec3 above = p.at(0, 1.1, 0);
            int light = light(above, p.live() ? 7 : 0);
            stand(p, 0, .885, -.07);
            float down = p.started() >= 0 ? 1 - ramp((now - p.started()) / 5) : 1; // it goes over, and comes back when the line is free
            pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(down, -34, 28)));
            piece("lever", light);
            pose.popPose();
            for (int k = 0; k < 3; k++) if (p.on(k) >= 0 || p.finished()) halo(p.at(.26, .95, .08 - .13 * k), .11f, p.finished() ? GREEN : AMBER, .95f);
        }

        private void press(FittingEntity p, int k) {
            double x = FittingEntity.PRESS[k], t = now - p.pressed(k), turn = now - p.turned(k);
            float down = t < 0 ? 0 : t < FittingEntity.DOWN ? (float) Mth.square(t / FittingEntity.DOWN) : t < 10 ? 1 : 1 - ramp((t - 10) / 12);
            float foot = Mth.lerp(down, REST, FOOT[k]);
            double out = FittingEntity.LINE + AHEAD[k];
            int light = light(p.at(x, foot, out), 2);
            stand(p, x, foot, out);
            piece("ram", light);
            float half = (float) Mth.clamp(turn / 8, 0, 1);
            boolean holds = p.shown(k) >= 0 && !p.finished() && !(t >= FittingEntity.DOWN && t < 24);
            if (holds) {
                pose.translate(0, -BELOW[k] + (t < 32 && t >= 24 ? .5f * (1 - ramp((t - 24) / 8)) : 0), 0);
                pose.mulPose(Axis.YP.rotationDegrees(ramp(half) * 360));
                piece(KIND[k] + (half < .5f ? (p.shown(k) + 2) % 3 : p.shown(k)), light);
            }
            pose.popPose();
            List<Vec3> rod = List.of(p.at(x, foot + 1.7, out), p.at(x, 4.1, out));
            if (foot + 1.7 < 4.05) tube(rod, .045f, 10, a -> 0xFF8A8C8C, (i, a) -> light);

            int near = light(p.at(x, 1.1, -2), 3);
            stand(p, x - 1, .82, -2 + .06);
            pose.mulPose(Axis.ZP.rotationDegrees(-ramp(half) * 360));
            pose.translate(0, -.5, 0);
            piece("crank", near);
            pose.popPose();
            stand(p, x, .872 - .045 * Mth.clamp(1 - (float) (t - 3) / 5, 0, 1) * (t < 0 ? 0 : 1), -2.05);
            piece("plunger", near);
            pose.popPose();
        }

        /** One of them, as far as there is one. */
        private void body(FittingEntity p, int light, int core, int arms, int head, boolean awake, boolean moves) {
            float breath = awake ? Mth.sin((float) now * .11f) : 0, beat = (float) Math.exp(-Math.pow((now * .06 % 1 - .2) / .08, 2));
            pose.pushPose();
            pose.scale(1 + .012f * breath, 1 + .006f * breath, 1 + .03f * breath);
            piece("trunk", light);
            if (core >= 0) {
                pose.pushPose();
                float size = moves && core == 0 ? 1 + .09f * beat : 1;
                pose.translate(0, .395, -.08);
                pose.scale(size, size, size);
                pose.translate(0, -.395, .08);
                piece("core_" + core, light);
                pose.popPose();
            }
            if (arms >= 0) {
                pose.pushPose();
                if (moves) {
                    pose.translate(0, .59, 0);
                    pose.mulPose(Axis.XP.rotationDegrees(awake ? 6 + 5 * Mth.sin((float) now * .07f) : 26 + 24 * Mth.sin((float) now * 1.3f)));
                    pose.translate(0, -.59, 0);
                }
                piece("arms_" + arms, light);
                pose.popPose();
            }
            pose.popPose();
            if (head < 0) return;
            pose.pushPose();
            pose.translate(0, .705, .015);
            if (awake) { // it looks at whoever is there
                Player who = level.getNearestPlayer(p.getBlockPos().getX(), p.getBlockPos().getY(), p.getBlockPos().getZ(), 24, false);
                Vec3 to = who == null ? Vec3.ZERO : p.local(who.getEyePosition());
                double wakes = ramp((now - p.finishedAt() - 20) / 40);
                float yaw = (float) Math.toDegrees(Math.atan2(to.x - FittingEntity.GATE, to.z - FittingEntity.LINE)), lift = (float) Math.toDegrees(Math.atan2(to.y - 1.7, Math.hypot(to.x - FittingEntity.GATE, to.z - FittingEntity.LINE)));
                pose.mulPose(Axis.YP.rotationDegrees((float) wakes * Mth.clamp(yaw, -75, 75)));
                pose.mulPose(Axis.XP.rotationDegrees((float) Mth.lerp(wakes, -28, Mth.clamp(lift, -20, 20)) + 2 * breath));
            } else if (moves) pose.mulPose(Axis.ZP.rotationDegrees(14 * Mth.sin((float) now * 1.7f)));
            piece("head_" + head, head == 2 && (awake || !moves) ? LightTexture.FULL_BRIGHT : light);
            pose.popPose();
        }
    }

    // ======== the choir
    private static final class Choir extends Puzzles<ChoirEntity> {
        private static final int[] LAMP = {0xFF3A22, 0xFFB030, 0x58FF9A, 0x4FA8FF, 0xC060FF};
        private static final float[][] SKIN = {{1, .86f, .82f}, {.96f, .94f, .74f}, {.80f, .92f, .80f}, {.78f, .84f, .98f}, {.90f, .76f, .90f}};

        @Override
        void draw(ChoirEntity p, float partial) {
            double t = now - p.voiceAt();
            boolean all = p.voice() == ChoirEntity.HEADS, amen = all && p.finished();
            if (amen && t < 80) see("AMEN");
            for (int i = 0; i < ChoirEntity.HEADS; i++) {
                double x = (i - 2) * ChoirEntity.APART;
                boolean sings = t >= 0 && (p.voice() == i && t < 11 || all && t < (amen ? 84 : 26));
                float how = sings ? 1 - ramp((t - (all ? amen ? 70 : 20 : 8)) / (amen ? 14 : 4)) : 0;
                if (how > .9f && t > 2 && t < 7 && !all) see("SINGS" + i);
                if (how > .9f && all && !amen) see("SCREAMS");
                int light = light(p.at(x, 1.7, ChoirEntity.OUT + .8), p.live() ? 5 + (int) (6 * how) : 0);
                stand(p, x, 1.185, ChoirEntity.OUT - .10);
                pose.scale(1.6f, 1.6f, 1.6f);
                float shake = sings ? all && !amen ? 5 : 1.2f : 0;
                pose.mulPose(Axis.YP.rotationDegrees(3 * Mth.sin((float) now * .021f + i * 1.7f) + shake * Mth.sin((float) now * 2.9f + i)));
                pose.mulPose(Axis.XP.rotationDegrees((amen ? 16 : 9) * how - (p.finished() && t > 90 ? 13 * ramp((t - 90) / 40) : 0)));
                pose.mulPose(Axis.ZP.rotationDegrees((i - 2) * 1.5f + shake * .6f * Mth.sin((float) now * 3.7f + i * 2)));
                float[] c = SKIN[i];
                piece(sings && how > .15f ? "head_open" : "head_shut", c[0], c[1], c[2], light);
                pose.popPose();
                stand(p, x, 1, ChoirEntity.OUT); // each has a lamp of its own at its feet
                pose.translate(-.5, 0, -.5);
                pen.lamp(0, -.375f, -.54f, 1.1f, LAMP[i], p.live() ? p.finished() && !sings ? .6f : how : 0);
                pose.popPose();
                halo(p.at(x, 1.35, ChoirEntity.OUT + .30), .75f, LAMP[i], how * .45f);
            }
            stand(p, 0, 0, 0); // how many rounds they have had
            pose.translate(-.5, 0, -.5);
            for (int i = 0; i < ChoirEntity.ROUNDS; i++) pen.lamp((i - 1.5f) * .16f, .33f, -.33f, .9f, p.finished() ? GREEN : AMBER, i < p.round() && p.live() ? 1 : 0);
            pose.popPose();
            if (p.live() && p.listens()) halo(p.at(0, .72, .1), .55f, 0xFFE0A0, .28f + .08f * Mth.sin((float) now * .2f));

            var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (camera.distanceToSqr(p.at(0, 1, -2.5)) > 20 * 20) return;
            double high = p.grate(now);
            if (high < .4) see("GRATE");
            for (int x = -5; x <= 5; x++) for (int z = 0; z < 6; z++) {
                stand(p, x, high, -z);
                piece("grate", light(p.at(x, Math.max(high - .4, .1), -z), 1));
                pose.popPose();
            }
            for (int x : new int[] {-5, 5}) for (int z : new int[] {0, -5}) {
                int light = light(p.at(x, 5, z), 1);
                tube(List.of(p.at(x, high + .15, z), p.at(x, 7, z)), .022f, 6, a -> 0xFF4A3A30, (i, a) -> light);
            }
        }
    }
}
