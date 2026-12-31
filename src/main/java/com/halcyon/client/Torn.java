package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Butcher;
import com.halcyon.entity.Remains;
import com.halcyon.entity.Tearing;
import com.halcyon.entity.Tearing.Frame;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Someone in two halves, on this screen. A butcher moves the halves until it lets go of them, and then the Remains do.
 * It is drawn with their own skin, cut at the waist, with what art/creatures/remains.py made in between.
 * If it is the player, this is also where they see it from.
 */
public final class Torn {
    static HoundMesh gore;
    private static HoundPose gorePose;
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("remains"), PACK = InkhoundRenderer.Types.pack("remains", RemainsRenderer.TEXTURE);
    private static final ResourceLocation SOAKED = Halcyon.id("textures/entity/soaked.png");
    private static final Map<UUID, Torn> ALL = new HashMap<>();
    private static final float SCALE = 0.9375f;
    /** Ticks after the tear until the view goes dark, and until the death screen comes up. */
    private static final int DARK = 60, OVER = 82;

    /** 0 is the upper half, 1 the lower. */
    private final Frame[] old = new Frame[2], now = new Frame[2], next = new Frame[2];
    private final Entity[] holder = new Entity[2];
    private final Rope[] ropes = {new Rope(0, 1.45, 1), new Rope(1, 1.15, 0), new Rope(2, 0.85, 0)};
    /** Ticks since it began, and when they came apart. */
    private float clock;
    private int tear = 34, missing;
    private boolean apart;
    @Nullable private Butcher by;
    /** What they had on. */
    @Nullable private Armor armor;
    private Vec3 look = new Vec3(0, 0, 1), lookOld = look, eyes = Vec3.ZERO;
    private float roll, rollOld;

    private Torn() {}

    // ------------------------------------------------------------------ keeping up with them

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            ALL.clear();
            kept = null;
            return;
        }
        if (mc.isPaused()) return;
        for (Torn t : ALL.values()) t.next[0] = t.next[1] = null;
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Remains r && r.owner() != null) {
            boolean known = ALL.containsKey(r.owner());
            Torn t = ALL.computeIfAbsent(r.owner(), u -> new Torn());
            int i = r.upper() ? 0 : 1;
            if (t.next[i] != null && t.holder[i] instanceof Remains last && last.getId() > r.getId()) continue; // the newest ones, if they have died like this before
            t.next[i] = r.frame(1);
            t.holder[i] = r;
            t.apart = true;
            if (!known) t.clock = 1000; // it was over before anyone here saw it
        }
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Butcher b && b.isAlive() && b.state() == Butcher.State.KILL && b.victim() != null && b.tearing() != null) {
            Torn t = ALL.computeIfAbsent(b.victim(), u -> new Torn());
            if (t.by != b || b.clientStateAge < t.clock - 20) t.begin(b);
            t.clock = b.clientStateAge - 1;
            for (int i = 0; i < 2; i++) if (t.next[i] == null || t.holder[i] instanceof Remains r && r.tickCount > 60) {
                t.next[i] = b.tearing().half(i == 0, b.clientStateAge).in(b.position(), b.yBodyRot);
                t.holder[i] = b;
            }
            t.apart = b.clientStateAge >= t.tear;
        }
        ALL.values().removeIf(t -> !t.tick(mc.level));
        Torn before = ALL.get(mc.player.getUUID());
        if (before != null && before.clock > before.tear + OVER && !mc.player.isDeadOrDying()) before.by = null; // that was another life, and the next death may be a different one
        Torn mine = mine();
        if (mine != null && mc.player.deathTime > 8 && mine.clock < mine.tear + OVER) mc.player.deathTime = 8;
        if (kept != null && (mine == null || mine.clock >= mine.tear + OVER)) {
            DeathScreen screen = kept;
            kept = null;
            if (mc.player.isDeadOrDying()) mc.setScreen(screen);
        }
    }

    private void begin(Butcher b) {
        by = b;
        armor = Minecraft.getInstance().level.getPlayerByUUID(b.victim()) instanceof Player p && p.isAlive() ? Armor.of(p) : null;
        tear = b.tearing().tear;
        now[0] = now[1] = null;
        apart = false;
        for (Rope r : ropes) r.out = false;
        look = lookOld = Vec3.directionFromRotation(0, b.yBodyRot + 180);
        roll = rollOld = 0;
    }

    private boolean tick(Level level) {
        clock++;
        missing = next[0] == null && next[1] == null ? missing + 1 : 0;
        if (missing > 3) return false;
        for (int i = 0; i < 2; i++) {
            old[i] = now[i];
            if (next[i] != null) now[i] = next[i];
            if (old[i] == null || now[i] != null && old[i].at().distanceToSqr(now[i].at()) > 9) old[i] = now[i];
        }
        if (now[0] == null || now[1] == null) return true;
        if (apart) for (Rope r : ropes) r.tick(level);
        if (by != null && by.isAlive() && !by.isRemoved()) eyes = by.headAt();
        // at what is doing it; then, for a moment, at the rest of yourself; then up at it again
        Vec3 eye = eye(1), at = clock > tear + 5 && clock < tear + 30 ? now[1].out(0, -0.35, 0) : eyes == Vec3.ZERO ? eye.add(0, 1, 0.01) : eyes;
        lookOld = look;
        look = look.lerp(at.subtract(eye).normalize(), clock < tear ? 0.35 : 0.16).normalize();
        rollOld = roll;
        Vec3 up = now[0].out(0, 1, 0).subtract(now[0].at()), right = look.cross(new Vec3(0, 1, 0)).normalize(), over = right.cross(look);
        double a = up.dot(right), b = up.dot(over);
        if (a * a + b * b > 0.06) roll += Mth.wrapDegrees((float) (Mth.atan2(a, b) * Mth.RAD_TO_DEG) - roll) * 0.4f;
        return true;
    }

    private Frame frame(int half, float partial) {
        return old[half].lerp(now[half], partial);
    }

    // ------------------------------------------------------------------ seen from inside

    @Nullable private static DeathScreen kept;

    private Vec3 eye(float partial) {
        return frame(0, partial).out(0, 0.80, 0.32);
    }

    @Nullable
    private static Torn mine() {
        Player player = Minecraft.getInstance().player;
        if (player == null || !player.isDeadOrDying() && !(player.getVehicle() instanceof Butcher b && b.state() == Butcher.State.KILL)) return null;
        Torn t = ALL.get(player.getUUID());
        return t == null || t.by == null || t.now[0] == null || t.now[1] == null ? null : t;
    }

    /** The player's own, if that is what they are looking out of. */
    @Nullable
    private static Torn view() {
        return Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON ? watching() : null;
    }

    /** The player's own, in whichever view, for as long as there is something to see. */
    @Nullable
    private static Torn watching() {
        return ClientConfig.DEATH_VIEW.get() ? mine() : null;
    }

    static boolean dying() {
        return watching() != null;
    }

    public interface Turn {
        void to(Vec3 at, float yaw, float pitch, float roll);
    }

    /** Called when the camera has been put where the player is, which is no longer the whole truth. */
    public static void camera(Entity entity, float partial, Turn turn) {
        Torn t = entity == Minecraft.getInstance().player ? view() : null;
        if (t == null) return;
        Vec3 dir = t.lookOld.lerp(t.look, partial).normalize();
        float shake = ClientConfig.SHAKE.get() && t.clock < t.tear + 6 ? 1.6f * Tearing.ramp(t.clock, t.tear - 20, t.tear) : 0, time = t.clock + partial;
        turn.to(t.eye(partial), (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90 + shake * Mth.sin(time * 2.9f), (float) -(Mth.atan2(dir.y, dir.horizontalDistance()) * Mth.RAD_TO_DEG) + shake * Mth.sin(time * 2.3f + 1),
                t.rollOld + Mth.wrapDegrees(t.roll - t.rollOld) * partial);
    }

    static void onGui(RenderGuiEvent.Pre event) {
        Torn t = watching();
        if (t == null) return;
        event.setCanceled(true);
        float dark = Tearing.ramp(t.clock + event.getPartialTick().getGameTimeDeltaPartialTick(false), t.tear + DARK, t.tear + OVER - 4);
        if (dark > 0) event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(), (int) (dark * 255) << 24);
    }

    static void onHand(RenderHandEvent event) {
        if (view() != null) event.setCanceled(true);
    }

    /** The death screen waits until it is over. */
    static void onScreen(ScreenEvent.Opening event) {
        if (!(event.getNewScreen() instanceof DeathScreen screen)) return;
        Torn t = watching();
        if (t == null || t.clock >= t.tear + OVER) return;
        if (kept == null) kept = screen; // the first has the reason on it. Later ones are the game wondering where it went
        event.setCanceled(true);
    }

    /** They are not in one piece, so they are not drawn in one piece. */
    static void onPlayer(RenderPlayerEvent.Pre event) {
        Player p = event.getEntity();
        Torn t = ALL.get(p.getUUID());
        if (t != null && t.now[0] != null && (p.isDeadOrDying() || p.getVehicle() instanceof Butcher b && b.state() == Butcher.State.KILL)) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ drawing

    private record Doll(ModelPart head, ModelPart chest, ModelPart armR, ModelPart armL, ModelPart hips, ModelPart legR, ModelPart legL) {
        /** The same in Hide.PARTS. */
        String name(ModelPart part) {
            return part == head ? "head" : part == armR ? "arm_r" : part == armL ? "arm_l" : part == legR ? "leg_r" : part == legL ? "leg_l" : "torso";
        }

        /** The game's player model, with its body cut in two and everything measured from the cut. layer: 0 skin, 1 clothes, 2 blood. */
        static Doll make(boolean slim, int layer) {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            CubeDeformation g = new CubeDeformation(layer == 0 ? 0 : layer == 1 ? 0.25f : 0.29f), h = new CubeDeformation(layer == 0 ? 0 : layer == 1 ? 0.5f : 0.04f);
            boolean over = layer == 1;
            float w = slim ? 3 : 4;
            root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(over ? 32 : 0, 0).addBox(-4, -8, -4, 8, 8, 8, h), PartPose.offset(0, -8, 0));
            root.addOrReplaceChild("chest", CubeListBuilder.create().texOffs(16, over ? 32 : 16).addBox(-4, -8, -2, 8, 8, 4, g), PartPose.ZERO);
            root.addOrReplaceChild("hips", CubeListBuilder.create().texOffs(16, over ? 40 : 24).addBox(-4, 0, -2, 8, 4, 4, g), PartPose.ZERO);
            root.addOrReplaceChild("armR", CubeListBuilder.create().texOffs(40, over ? 32 : 16).addBox(slim ? -2 : -3, -2, -2, w, 12, 4, g), PartPose.offset(-5, -6, 0));
            root.addOrReplaceChild("armL", CubeListBuilder.create().texOffs(over ? 48 : 32, 48).addBox(-1, -2, -2, w, 12, 4, g), PartPose.offset(5, -6, 0));
            root.addOrReplaceChild("legR", CubeListBuilder.create().texOffs(0, over ? 32 : 16).addBox(-2, 0, -2, 4, 12, 4, g), PartPose.offset(-1.9f, 4, 0));
            root.addOrReplaceChild("legL", CubeListBuilder.create().texOffs(over ? 0 : 16, 48).addBox(-2, 0, -2, 4, 12, 4, g), PartPose.offset(1.9f, 4, 0));
            ModelPart r = LayerDefinition.create(mesh, 64, 64).bakeRoot();
            return new Doll(r.getChild("head"), r.getChild("chest"), r.getChild("armR"), r.getChild("armL"), r.getChild("hips"), r.getChild("legR"), r.getChild("legL"));
        }
    }

    /** What came out of the middle of them is on what they had on as well. */
    private static final Hide.Look SOAKED_THROUGH = new Hide.Look() {
        @Override
        public int color(float x, float y, float z) {
            return 0;
        }

        @Override
        public int mark(float x, float y, float z) {
            return Math.abs(x) > 0.2355f && y > -0.24f || y > 0.4687f ? 0 : (int) (255 * Mth.clamp(1.15f - Math.abs(y) * 2.6f + 0.2f * Mth.sin(x * 37 + z * 29), 0, 1));
        }
    };

    private static final Doll[][] DOLLS = new Doll[2][3];

    /** Draws whichever halves this entity has hold of. */
    static void draw(@Nullable UUID who, Entity holder, Vec3 origin, float partial, PoseStack stack, MultiBufferSource buffers) {
        Torn t = who == null ? null : ALL.get(who);
        if (t == null || gore == null || t.now[0] == null || t.now[1] == null) return;
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(who);
        PlayerSkin skin = info != null ? info.getSkin() : DefaultPlayerSkin.get(who);
        int slim = skin.model() == PlayerSkin.Model.SLIM ? 1 : 0;
        if (gorePose == null) gorePose = new HoundPose(gore);
        Armor armor = t.armor != null ? t.armor : holder instanceof Remains r ? Armor.dead(r, r.owner(), r.worn()) : Armor.NONE;
        for (int half = 0; half < 2; half++) {
            if (t.holder[half] != holder) continue;
            Frame f = t.frame(half, partial);
            int light = LevelRenderer.getLightColor(holder.level(), BlockPos.containing(f.at().add(0, 0.2, 0)));
            stack.pushPose();
            stack.translate(f.at().x - origin.x, f.at().y - origin.y, f.at().z - origin.z);
            stack.mulPose(f.turn());
            stack.scale(SCALE, -SCALE, -SCALE);
            for (int layer = 0; layer < (t.apart ? 3 : 2); layer++) {
                if (DOLLS[slim][layer] == null) DOLLS[slim][layer] = Doll.make(slim == 1, layer);
                Doll d = DOLLS[slim][layer];
                t.pose(d, partial);
                VertexConsumer out = buffers.getBuffer(layer == 2 ? RenderType.entityTranslucent(SOAKED) : RenderType.entityCutoutNoCull(skin.texture()));
                boolean own = view() == t;
                for (ModelPart part : half == 0 ? List.of(d.head, d.chest, d.armR, d.armL) : List.of(d.hips, d.legR, d.legL))
                    if (!(own && part == d.head || part == d.head && armor.enclosed || layer == 1 && armor.bare.contains(d.name(part)))) part.render(stack, out, light, OverlayTexture.NO_OVERLAY);
                if (layer == 0) for (ModelPart part : half == 0 ? List.of(d.head, d.chest, d.armR, d.armL) : List.of(d.hips, d.legR, d.legL)) {
                    if (own && part == d.head) continue;
                    stack.pushPose();
                    part.translateAndRotate(stack);
                    armor.limb(d.name(part), part == d.chest ? 1 : part == d.hips ? -1 : 0, stack.last(), t.apart ? SOAKED_THROUGH : null, buffers, light);
                    stack.popPose();
                }
            }
            stack.popPose();
            if (!t.apart) continue;
            int bone = gore.bone.get(half == 0 ? "upper" : "lower");
            gorePose.globalPosition[bone].set((float) (f.at().x - origin.x), (float) (f.at().y - origin.y), (float) (f.at().z - origin.z));
            gorePose.globalRotation[bone].set(f.turn());
            if (half == 0) for (Rope r : t.ropes) r.pose(origin, partial);
            gore.skin(gorePose, stack.last().pose(), stack.last().normal());
            VertexConsumer out = buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH);
            gore.draw(half == 0 ? "upper" : "lower", out, light);
            if (half == 0) for (int i = 0; i < 3; i++) if (t.ropes[i].out) gore.draw("gut" + i, out, light);
        }
    }

    /** Pushing at it and kicking, then rigid, then nothing, apart from the legs, which have not been told. */
    private void pose(Doll d, float partial) {
        float t = clock + partial, fight = 1 - Tearing.ramp(t, tear - 2, tear + 3), limp = Tearing.ramp(t, tear + 2, tear + 16), stiff = Tearing.ramp(t, tear - 14, tear - 2) * (1 - limp);
        float kick = fight * (1 - 0.7f * stiff) * 0.55f, after = apart ? 0.30f * (1 - Tearing.ramp(t, tear + 20, tear + 75)) * Math.max(0, Mth.sin(t * 0.55f)) : 0;
        d.head.xRot = -0.55f * stiff + 0.12f * limp + 0.1f * fight * Mth.sin(t * 0.9f);
        d.head.yRot = 0.25f * fight * Mth.sin(t * 0.7f) + 0.5f * limp;
        d.armR.xRot = -1.25f * fight + 0.3f * fight * Mth.sin(t * 1.1f) - 0.12f * limp;
        d.armL.xRot = -1.25f * fight + 0.3f * fight * Mth.sin(t * 1.1f + 2.2f) - 0.12f * limp;
        d.armR.zRot = 0.2f * fight + 0.9f * limp + 0.5f * stiff;
        d.armL.zRot = -0.2f * fight - 1.5f * limp - 0.5f * stiff;
        d.legR.xRot = kick * Mth.sin(t * 0.95f) + after * Mth.sin(t * 2.3f);
        d.legL.xRot = -kick * Mth.sin(t * 0.95f + 0.4f) + after * Mth.sin(t * 2.6f + 1);
        d.legR.zRot = 0.10f + 0.16f * limp;
        d.legL.zRot = -0.10f - 0.10f * limp;
    }

    // ------------------------------------------------------------------ what still joins them

    /** A length of gut. It pays out as the halves part, and lets go of one of them when there is no more of it. */
    private final class Rope {
        private static final int KNOTS = 12;
        private static final double STEP = 0.085; // as in remains.py
        private final int index, keeps;
        private final double limit;
        private final Vec3[] at = new Vec3[KNOTS], was = new Vec3[KNOTS];
        private boolean out, snapped;

        Rope(int index, double limit, int keeps) {
            this.index = index;
            this.limit = limit;
            this.keeps = keeps;
        }

        private Vec3 end(int half) {
            double x = new double[] {-0.07, 0.08, 0.0}[index], z = new double[] {0.04, 0.03, -0.03}[index];
            return now[half].out(half == 0 ? x : -x * 0.5, half == 0 ? 0.0 : 0.0, z);
        }

        void tick(Level level) {
            Vec3 top = end(0), low = end(1);
            if (!out) {
                out = true;
                snapped = clock > 900 || top.distanceTo(low) > limit;
                Vec3 to = snapped ? end(keeps).add(0.25 * (index - 1), 0, 0.2) : low, from = snapped ? end(keeps) : top;
                for (int i = 0; i < KNOTS; i++) at[i] = was[i] = from.lerp(to, i / (KNOTS - 1.0)).add(0, 0, 0.02 * Math.sin(i * 2.1));
            }
            if (!snapped && top.distanceTo(low) > limit) snapped = true;
            double step = snapped ? STEP : Math.max(STEP, top.distanceTo(low) / (KNOTS - 1)); // it stretches before it goes
            for (int i = 0; i < KNOTS; i++) {
                Vec3 v = at[i].subtract(was[i]).scale(0.94);
                if (v.lengthSqr() > 0.36) v = v.normalize().scale(0.6);
                was[i] = at[i];
                at[i] = at[i].add(v).add(0, -0.045, 0);
            }
            for (int pass = 0; pass < 14; pass++) {
                if (!snapped || keeps == 0) at[0] = top;
                if (!snapped || keeps == 1) at[KNOTS - 1] = low;
                for (int i = 0; i + 1 < KNOTS; i++) {
                    Vec3 d = at[i + 1].subtract(at[i]);
                    double l = Math.max(1e-4, d.length()), want = Mth.clamp(l, step * 0.72, step);
                    Vec3 fix = d.scale(0.5 * (l - want) / l);
                    at[i] = at[i].add(fix);
                    at[i + 1] = at[i + 1].subtract(fix);
                }
            }
            for (int i = 0; i < KNOTS; i++) { // whatever is solid holds it up
                BlockPos pos = BlockPos.containing(at[i].x, at[i].y - 0.02, at[i].z);
                VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
                if (shape.isEmpty()) continue;
                double floor = pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) + 0.022;
                if (at[i].y >= floor || at[i].y < floor - 0.7) continue;
                at[i] = new Vec3(at[i].x, floor, at[i].z);
                was[i] = at[i].lerp(was[i], 0.35);
            }
        }

        void pose(Vec3 origin, float partial) {
            if (!out) return;
            int first = gore.bone.get("gut" + index + "_0");
            Vector3f down = new Vector3f(0, -1, 0);
            for (int i = 0; i < KNOTS; i++) {
                Vec3 p = was[i].lerp(at[i], partial).subtract(origin), a = was[Math.max(i - 1, 0)].lerp(at[Math.max(i - 1, 0)], partial), b = was[Math.min(i + 1, KNOTS - 1)].lerp(at[Math.min(i + 1, KNOTS - 1)], partial);
                Vector3f dir = b.subtract(a).toVector3f();
                if (dir.lengthSquared() < 1e-8f) dir.set(down);
                gorePose.globalPosition[first + i].set((float) p.x, (float) p.y, (float) p.z);
                gorePose.globalRotation[first + i].set(new Quaternionf().rotationTo(down, dir.normalize()));
            }
        }
    }
}
