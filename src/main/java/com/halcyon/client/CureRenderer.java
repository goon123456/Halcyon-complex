package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Bound;
import com.halcyon.infection.AdrenalineItem;
import com.halcyon.infection.CureItem;
import com.halcyon.infection.MorphineItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The Cure wherever it is seen, and the two hands that use it. Times are ticks since the use began, the same as in CureItem.
 * The hands are worked out for a right-handed player in the space of the eye (right +X, up +Y, away -Z) and mirrored for a left-handed one.
 */
public final class CureRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/cure.png"), VEINS = Halcyon.id("textures/entity/lacquer_veins.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("cure"), PACK = InkhoundRenderer.Types.pack("cure", TEXTURE),
            RED = InkhoundRenderer.Types.flesh("adrenaline"), RED_PACK = InkhoundRenderer.Types.pack("adrenaline", Halcyon.id("textures/entity/adrenaline.png")),
            VIOLET = InkhoundRenderer.Types.flesh("morphine"), VIOLET_PACK = InkhoundRenderer.Types.pack("morphine", Halcyon.id("textures/entity/morphine.png"));
    /** Which of them is being drawn, and whether it goes into somebody else. */
    private static net.minecraft.world.item.Item what;
    private static boolean over;
    /** How long the injector is in the hands. */
    private static final float LENGTH = 0.60f;
    private static HoundMesh mesh;
    private static HoundPose pose;

    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        private CureRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) renderer = new CureRenderer();
            return renderer;
        }
    };

    private CureRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    static void reload(ResourceManager resources) {
        try {
            mesh = HoundMesh.load(resources, Halcyon.id("creature/cure.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        pose = new HoundPose(mesh);
        for (String name : new String[] {"cure", "adrenaline", "morphine"}) for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), Halcyon.id("textures/entity/" + name + map + ".png"));
    }

    // ------------------------------------------------------------------ the thing itself

    /** t: how far into the use, or -1 when it is only being carried. */
    private static void draw(PoseStack stack, MultiBufferSource buffers, int light, float t, boolean spent, boolean capped) {
        if (mesh == null) return;
        float drained = spent || t > CureItem.DRAINED ? 1 : ramp(t, CureItem.STAB + 1, CureItem.DRAINED - 1);
        float out = t < 0 ? spent ? 1 : 0 : ramp(t, CureItem.PULL, CureItem.PULL + 4), in = t < 0 ? 0 : ramp(t, CureItem.STAB - 1, CureItem.STAB) * (1 - ramp(t, CureItem.PULL - 1, CureItem.PULL + 1));
        for (int i = 0; i < mesh.boneCount; i++) {
            pose.globalRotation[i].identity();
            pose.globalPosition[i].set(mesh.rest[i]);
        }
        move("piston", -0.245f * drained);
        move("guard", 0.045f * in - 0.05f * out);              // pushed in by the skin, and afterwards further out than before, over the needle
        move("needle", -0.12f * in);
        if (!capped) pose.globalPosition[mesh.bone.get("cap")].set(0, -1000, 0);
        mesh.skin(pose, stack.last().pose(), stack.last().normal());
        mesh.draw("solid", buffers.getBuffer(type()), light);
    }

    private static void move(String bone, float up) {
        pose.globalPosition[mesh.bone.get(bone)].y += up;
    }

    /** Only one part of it, held where its own origin is. */
    private static void drawAlone(String bone, String group, PoseStack stack, MultiBufferSource buffers, int light) {
        for (int i = 0; i < mesh.boneCount; i++) {
            pose.globalRotation[i].identity();
            pose.globalPosition[i].set(mesh.rest[i]);
            if (i != mesh.bone.get(bone)) pose.globalPosition[i].set(0, -1000, 0);
        }
        mesh.skin(pose, stack.last().pose(), stack.last().normal());
        mesh.draw(group, buffers.getBuffer(type()), light);
    }

    private static RenderType type() {
        return ShaderPacks.active() || InkhoundRenderer.fleshShader == null ? what instanceof MorphineItem ? VIOLET_PACK : what instanceof AdrenalineItem ? RED_PACK : PACK : what instanceof MorphineItem ? VIOLET : what instanceof AdrenalineItem ? RED : FLESH;
    }

    static float ramp(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        boolean inHand = context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        float t = inHand && seen != null && seen.getUseItem() == stack ? CureItem.progress(seen, seenPartial) : -1;
        boolean spent = CureItem.spent(stack);
        what = stack.getItem();
        poses.pushPose();
        poses.translate(0.5f, 0.5f, 0.5f);
        draw(poses, buffers, light, t, spent, !spent && t < CureItem.UNCAP);
        poses.popPose();
    }

    // ------------------------------------------------------------------ what others see

    @Nullable private static LivingEntity seen;
    private static float seenPartial;

    static void onPlayer(RenderPlayerEvent.Pre event) {
        seen = event.getEntity();
        seenPartial = event.getPartialTick();
    }

    static void afterPlayer(RenderPlayerEvent.Post event) {
        seen = null;
    }

    /** Arms for anyone in the middle of it: cap off, forearm out, needle in, and a moment to stand there. */
    public static void pose(HumanoidModel<?> model, LivingEntity who, float partial) {
        float t = CureItem.progress(who, partial);
        if (t < 0) return;
        boolean right = (who.getMainArm() == HumanoidArm.RIGHT) == (who.getUsedItemHand() == InteractionHand.MAIN_HAND);
        ModelPart hold = right ? model.rightArm : model.leftArm, other = right ? model.leftArm : model.rightArm;
        if (AdrenalineItem.uses(who)) {
            over(model, who, hold, other, right ? 1 : -1, t);
            return;
        }
        float s = right ? 1 : -1, out = ramp(t, CureItem.PULL, CureItem.LENGTH), up = ramp(t, 0, 7) * (1 - out), raise = ramp(t, 17, 24) * (1 - ramp(t, CureItem.STAB - 3, CureItem.STAB)), reach = ramp(t, 3, 9) * (1 - ramp(t, 14, 19)), arm = ramp(t, 18, 25) * (1 - out);
        float shake = t > CureItem.STAB && t < CureItem.PULL ? 0.02f * Mth.sin(t * 2.6f) : 0;
        hold.xRot = Mth.lerp(up, hold.xRot, -1.05f) - 1.0f * raise + shake;
        hold.yRot = Mth.lerp(up, hold.yRot, -0.62f * s);
        hold.zRot = Mth.lerp(up, hold.zRot, 0);
        float k = Math.max(reach, arm);
        other.xRot = Mth.lerp(k, other.xRot, reach > arm ? -1.25f : -0.92f) + shake * 0.6f;
        other.yRot = Mth.lerp(k, other.yRot, (reach > arm ? 0.65f : 0.55f) * s);
        other.zRot = Mth.lerp(k, other.zRot, 0);
        model.head.xRot = Mth.lerp(0.7f * Math.max(up, 0), model.head.xRot, 0.42f);
        model.hat.copyFrom(model.head);
    }

    /** How high above their own feet the skin is that it goes into. Kept, because afterwards nobody lies there any more. */
    private static final java.util.Map<LivingEntity, Float> HEIGHT = new java.util.WeakHashMap<>();
    /** In blocks: from the shoulder to the grip, from the grip to the point of the needle, and from the shoulder to the middle. */
    private static final float ARM_LONG = 0.586f, POINT = 0.19f, SHOULDER = 0.293f;

    /** Beside somebody, on their knees if that one is on the floor: up with both hands, and down. The needle ends up where it does in their own eyes. */
    private static void over(HumanoidModel<?> model, LivingEntity who, ModelPart hold, ModelPart other, float s, float t) {
        Bound on = AdrenalineItem.target(who);
        if (on != null) HEIGHT.put(who, (float) (on.getY() + SKIN - who.getY()));
        float high = HEIGHT.getOrDefault(who, SKIN), knees = high < 0.6f ? 1 : 0;
        float out = ramp(t, CureItem.PULL + 2, CureItem.LENGTH), k = ramp(t, 0, 9) * (1 - out), raise = ramp(t, 17, 24) * (1 - ramp(t, CureItem.STAB - 3, CureItem.STAB)), cap = ramp(t, 3, 9) * (1 - ramp(t, 14, 19)), both = ramp(t, 18, 24);
        float shake = t > CureItem.STAB && t < CureItem.PULL ? 0.02f * Mth.sin(t * 2.6f) : 0, down = 11 * knees + 1.4f * (1 - knees), ahead = knees > 0 ? 5.5f : 3;
        model.body.xRot = Mth.lerp(k, model.body.xRot, 0.88f * knees + 0.25f * (1 - knees));
        model.body.y += (down - 1.1f) * k;
        model.body.z -= ahead * k;
        model.head.y += (down - 0.6f) * k;
        model.head.z -= ahead * k;
        model.head.xRot = Mth.lerp(k, model.head.xRot, 0.85f);
        model.head.yRot = Mth.lerp(k, model.head.yRot, 0);
        model.hat.copyFrom(model.head);
        for (ModelPart arm : new ModelPart[] {hold, other}) {
            arm.y += down * k;
            arm.z -= ahead * k;
        }
        if (knees > 0) for (ModelPart leg : new ModelPart[] {model.rightLeg, model.leftLeg}) { // folded under them
            boolean up = leg == model.leftLeg == s > 0;
            leg.xRot = Mth.lerp(k, leg.xRot, up ? -0.95f : 1.1f);
            leg.yRot = Mth.lerp(k, leg.yRot, 0);
            leg.y += (up ? 5 : 6.4f) * k;
            leg.z += 4 * k;
        }
        // how far the arm has to come up for the point to be on the skin, and how far in for it to be in the middle
        float drop = (22 - down) / 16 * 0.9375f - high, long_ = Mth.sqrt(ARM_LONG * ARM_LONG + POINT * POINT);
        float bend = (float) (Math.atan2(POINT, ARM_LONG) + Math.acos(Mth.clamp(drop / long_, -1, 1)));
        float reach = Math.max(SHOULDER, ARM_LONG * Mth.sin(bend) - POINT * Mth.cos(bend)), in = (float) Math.asin(SHOULDER / reach);
        hold.xRot = Mth.lerp(k, hold.xRot, -bend) - 1.0f * raise + shake;
        hold.yRot = Mth.lerp(k, hold.yRot, -in * s);
        hold.zRot = Mth.lerp(k, hold.zRot, 0);
        float with = Math.max(cap, both) * k;
        other.xRot = Mth.lerp(with, other.xRot, cap > both ? -1.25f : -bend - 0.12f) - 1.0f * raise + shake;
        other.yRot = Mth.lerp(with, other.yRot, (cap > both ? 0.65f : in * 0.85f) * s);
        other.zRot = Mth.lerp(with, other.zRot, 0);
    }

    // ------------------------------------------------------------------ bent over somebody

    static boolean kneels(net.minecraft.world.entity.player.Player who) {
        return AdrenalineItem.uses(who);
    }

    /** Where the skin of their chest is, from the middle of what they lie in: up, and towards their feet. */
    private static final float SKIN = 0.27f;

    /** The breastbone, or for morphine the thigh on whichever side they kneel. */
    private static float along(LivingEntity who) {
        return who.getUseItem().getItem() instanceof MorphineItem ? 0.24f : -0.29f;
    }
    /** Where their chest was when it went in, because afterwards they get up. */
    @Nullable private static Vec3 into;
    /** On which side of them they kneel, or 0 before that is known, and which way they look from there. */
    private static int side;
    private static float across, fromYaw, fromPitch;

    /** Next to their chest, on whichever side is nearer and has room for it. Everybody else sees them there too. */
    private static void beside(LocalPlayer me, float t) {
        if (!AdrenalineItem.uses(me)) {
            into = null;
            side = 0;
            return;
        }
        Bound on = AdrenalineItem.target(me);
        if (on != null && t < CureItem.DRAINED) {
            float along = along(me);
            if (side == 0) {
                fromYaw = me.getYRot();
                fromPitch = me.getXRot();
                double left = me.position().subtract(on.position()).yRot(on.getYRot() * Mth.DEG_TO_RAD).x;
                side = left < 0 ? -1 : 1;
                if (spot(me, on, side) == null && spot(me, on, -side) != null) side = -side;
            }
            across = (float) Mth.wrapDegrees(on.getYRot() + 90 * side);
            into = on.out(along > 0 ? 0.12 * side : 0, SKIN, along);
            Vec3 to = spot(me, on, side);
            if (to != null && t < CureItem.STAB) me.move(net.minecraft.world.entity.MoverType.SELF, to.subtract(me.position()).multiply(1, 0, 1).scale(t < 10 ? 0.35 : 1));
        }
        if (into == null) return;
        if (t < 15) {
            me.setYRot(Mth.approachDegrees(me.getYRot(), across, 25));
            me.setXRot(Mth.approachDegrees(me.getXRot(), 45, 12));
        }
    }

    @Nullable
    private static Vec3 spot(LocalPlayer me, Bound on, int side) {
        for (double far = 0.66; far < 1.1; far += 0.06) {
            Vec3 at = on.out(far * side, 0, along(me));
            at = new Vec3(at.x, me.getY(), at.z);
            if (me.level().noCollision(me, me.getBoundingBox().move(at.subtract(me.position())).deflate(0.01))) return at;
        }
        return null;
    }

    /** Down to them, and back up. */
    public static void camera(Entity entity, float partial, Camera now, Torn.Turn view) {
        if (!(entity instanceof LocalPlayer me) || !AdrenalineItem.uses(me) || into == null) return;
        float t = CureItem.progress(me, partial), k = ramp(t, 2, 15) * (1 - ramp(t, CureItem.PULL + 3, CureItem.LENGTH));
        Vec3 eye = into.subtract(Vec3.directionFromRotation(0, across).scale(0.44)).add(0, 0.80, 0), to = into.add(0, 0.02, 0).subtract(eye);
        float pitch = (float) (-Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
        view.to(now.getPosition().lerp(eye, k), fromYaw + Mth.wrapDegrees(across - fromYaw) * ramp(t, 2, 15), Mth.lerp(k, t < 20 ? fromPitch : me.getViewXRot(partial), pitch), 0);
    }

    // ------------------------------------------------------------------ what it does to the one using it

    private static float last = -1, since = 100, sinceOld = 100;
    private static int rushAge = 1000;
    private static boolean down;

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            rushAge = 1000;
            last = -1;
            return;
        }
        if (mc.isPaused()) return;
        beside(mc.player, CureItem.progress(mc.player, 1));
        for (var p : mc.player.clientLevel.players()) if (AdrenalineItem.uses(p) && AdrenalineItem.target(p) instanceof Bound on) { // straight across them, whichever way the head is turned
            Vec3 way = on.out(0, 0, along(p)).subtract(p.position());
            if (way.horizontalDistance() > 0.2) p.yBodyRot = Mth.approachDegrees(p.yBodyRot, (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90, 30);
        }
        rushAge++;
        sinceOld = since;
        float t = CureItem.progress(mc.player, 1);
        boolean was = down;
        down = com.halcyon.hunt.Down.is(mc.player);
        if (was && !down && mc.player.isAlive() && mc.player.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED)) rushAge = 0; // somebody has put it into them
        if (t >= 0) {
            if (!(mc.player.getUseItem().getItem() instanceof AdrenalineItem) && last < CureItem.DRAINED && t >= CureItem.DRAINED) rushAge = 0;
            last = t;
            since = sinceOld = 0;
        } else since++;
    }

    /** 0 to 1: how much of the dose is racing through them. */
    static float rush(float partial) {
        float a = rushAge + partial;
        return a > 130 ? 0 : ramp(a, 0, 5) * (1 - ramp(a, 12, 130));
    }

    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !ClientConfig.SHAKE.get() || LastMoments.outside()) return;
        float partial = (float) event.getPartialTick(), t = CureItem.progress(player, partial);
        if (t < CureItem.STAB) return;
        float hit = t - CureItem.STAB, kick = (float) Math.exp(-hit * 0.35f), hold = 1 - ramp(t, CureItem.DRAINED, CureItem.PULL);
        event.setPitch(event.getPitch() + kick * 2.6f * Mth.cos(hit * 1.1f) + hold * 0.12f * Mth.sin(t * 2.9f));
        event.setRoll(event.getRoll() + kick * 1.8f * Mth.sin(hit * 1.4f) + hold * 0.15f * Mth.sin(t * 2.3f));
    }

    // ------------------------------------------------------------------ the two hands

    /** Where the injector's middle is, then how it leans (degrees, pitch yaw roll), at each time. */
    private static final float[][] INJECTOR = {
            {0, 0.40f, -0.235f, -0.74f, 14, -34, -12}, {8, 0.10f, -0.13f, -0.62f, 10, -12, -8}, {12, 0.10f, -0.13f, -0.62f, 10, -12, -8}, {13.5f, 0.12f, -0.19f, -0.61f, 14, -12, -10},
            {17, 0.16f, -0.10f, -0.62f, 10, -16, -12}, {24, 0.24f, 0.15f, -0.60f, 24, -20, -24}, {26, 0.245f, 0.165f, -0.60f, 25, -20, -25}};
    /** The free hand: the middle of its fist, then where its elbow is. */
    private static final float[][] FREE = {{3, -0.55f, -0.85f, -0.55f, -0.8f, -1.5f, -0.1f}, {9, 0, 0, 0, -0.75f, -0.75f, -0.10f}, {13, 0, 0, 0, -0.75f, -0.70f, -0.10f},
            {16, -0.30f, 0.16f, -0.52f, -0.95f, -0.55f, -0.05f}, {20, -0.75f, -0.55f, -0.50f, -1.2f, -1.2f, 0}};
    /** The forearm it goes into: from the elbow to the end of the hand, once it is there. */
    private static final Vector3f WRIST = new Vector3f(0.33f, -0.235f, -0.70f), ELBOW = new Vector3f(-0.72f, -0.485f, -0.44f);

    private static float[] at(float[][] keys, float t) {
        int i = 0;
        while (i < keys.length - 2 && t > keys[i + 1][0]) i++;
        float[] a = keys[i], b = keys[i + 1], r = new float[6];
        float k = ramp(t, a[0], b[0]);
        for (int n = 0; n < 6; n++) r[n] = Mth.lerp(k, a[n + 1], b[n + 1]);
        return r;
    }

    private record Place(Vector3f at, Quaternionf turn) {
        Place towards(Place to, float k) {
            return new Place(new Vector3f(at).lerp(to.at, k), new Quaternionf(turn).slerp(to.turn, k));
        }

        Vector3f up() {
            return new Vector3f(0, 1, 0).rotate(turn);
        }
    }

    private static Place injector(float[] k) {
        return new Place(new Vector3f(k[0], k[1], k[2]), new Quaternionf().rotationYXZ(k[4] * Mth.DEG_TO_RAD, k[3] * Mth.DEG_TO_RAD, k[5] * Mth.DEG_TO_RAD));
    }

    private static final Place IDLE = injector(new float[] {0.40f, -0.235f, -0.74f, 14, -34, -12}), AWAY = injector(new float[] {0.52f, -0.95f, -0.62f, 30, -20, -30});

    /** The skin's upward side, halfway along the forearm, and the way it faces. */
    private static Vector3f skinNormal() {
        Vector3f along = new Vector3f(WRIST).sub(ELBOW).normalize();
        return new Vector3f(0, 1, 0.45f).sub(new Vector3f(along).mul(along.dot(0, 1, 0.45f))).normalize();
    }

    private static final float ARM = 0.72f, FOREARM = 0.90f;

    private static Place place(float t) {
        float tremble = t > CureItem.STAB && t < CureItem.PULL ? 0.0022f : 0;
        Vector3f normal = skinNormal(), along = new Vector3f(WRIST).sub(ELBOW).normalize();
        Vector3f spot = new Vector3f(WRIST).sub(along.mul(0.30f)).add(new Vector3f(normal).mul(FOREARM * 2 / 16f));
        Quaternionf lean = new Quaternionf().rotationYXZ(-20 * Mth.DEG_TO_RAD, 20 * Mth.DEG_TO_RAD, -17 * Mth.DEG_TO_RAD);
        Place in = new Place(new Vector3f(0, 0.45f * LENGTH, 0).rotate(lean).add(spot).add(tremble * Mth.sin(t * 2.6f), tremble * Mth.sin(t * 3.1f + 1), 0), lean);
        if (t < CureItem.STAB) {
            float k = Mth.clamp((t - 26) / (CureItem.STAB - 26), 0, 1);
            return injector(at(INJECTOR, Math.min(t, 26))).towards(in, k * k);
        }
        if (t < CureItem.PULL) return in;
        Place off = new Place(new Vector3f(in.at).add(0.05f, 0.20f, 0.02f), new Quaternionf().rotationYXZ(-22 * Mth.DEG_TO_RAD, 16 * Mth.DEG_TO_RAD, -24 * Mth.DEG_TO_RAD));
        return in.towards(off, ramp(t, CureItem.PULL, CureItem.PULL + 4)).towards(AWAY, ramp(t, CureItem.PULL + 5, CureItem.LENGTH - 1));
    }

    /** Raised in both hands, and straight down into whoever lies there. */
    private static Place stab(float t) {
        float shake = t > CureItem.STAB && t < CureItem.PULL ? 0.003f : 0;
        Quaternionf lean = new Quaternionf().rotationYXZ(0, INTO[3] * Mth.DEG_TO_RAD, INTO[4] * Mth.DEG_TO_RAD);
        Place in = new Place(new Vector3f(0, 0.45f * LENGTH, 0).rotate(lean).add(INTO[0] + shake * Mth.sin(t * 2.6f), INTO[1] + shake * Mth.sin(t * 3.1f + 1), INTO[2]), lean);
        Place high = new Place(new Vector3f(in.at).add(0.04f, 0.30f, 0.10f), new Quaternionf().rotationYXZ(0, (INTO[3] - 16) * Mth.DEG_TO_RAD, (INTO[4] - 6) * Mth.DEG_TO_RAD));
        if (t < CureItem.STAB) {
            float k = Mth.clamp((t - 25.5f) / (CureItem.STAB - 25.5f), 0, 1);
            return injector(at(INJECTOR, Math.min(t, 16))).towards(high, ramp(t, 16, 24)).towards(in, k * k);
        }
        if (t < CureItem.PULL) return in;
        return in.towards(high, 0.6f * ramp(t, CureItem.PULL, CureItem.PULL + 4)).towards(AWAY, ramp(t, CureItem.PULL + 5, CureItem.LENGTH - 1));
    }

    /** Where the skin is, and how it leans there. */
    private static final float[] INTO = {0.01f, 0.01f, -0.90f, 30, -10};

    static void onHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || event.isCanceled()) return;
        float partial = event.getPartialTick(), t = CureItem.progress(player, partial);
        if (t >= 0 && event.getHand() != player.getUsedItemHand()) { // that hand is busy
            event.setCanceled(true);
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof CureItem) || player.isScoping()) return;
        event.setCanceled(true);
        boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == (event.getHand() == InteractionHand.MAIN_HAND), spent = CureItem.spent(stack);
        PoseStack poses = event.getPoseStack();
        poses.pushPose();
        if (!right) poses.scale(-1, 1, 1);
        poses.translate(0, -0.7f * event.getEquipProgress(), 0);
        float swing = Mth.sin(Mth.sqrt(event.getSwingProgress()) * Mth.PI);
        Place now;
        what = stack.getItem();
        if (t >= 0) over = AdrenalineItem.uses(player);
        if (t >= 0) now = over ? stab(t) : place(t);
        else { // back to only holding it, from wherever it was when they let go
            float back = Mth.lerp(partial, sinceOld, since);
            now = back < 9 && last >= 0 ? (over ? stab(last) : place(last)).towards(IDLE, ramp(back, 0, 9)) : IDLE;
            now = new Place(new Vector3f(now.at).add(-0.10f * swing, 0.03f * swing, -0.10f * swing), now.turn);
        }
        boolean one = com.halcyon.limb.Arms.lost(player); // then it goes in further down, where it cannot be seen, and the cap comes off between their teeth
        if (one && t >= 0 && !over) now = new Place(new Vector3f(now.at).add(-0.10f * ramp(t, 18, 26), -0.34f * ramp(t, 18, 26) * (1 - ramp(t, CureItem.PULL, CureItem.LENGTH)), 0), now.turn);
        Hands hands = new Hands(player, poses, event.getMultiBufferSource(), event.getPackedLight(), right);
        hands.injector(now, t, spent, !spent && t < CureItem.UNCAP);
        hands.fist(true, now, 0.235f, new Vector3f(now.at).add(0.62f, -0.42f, 0.34f));
        if (t >= 3 && !one) free(hands, now, t, partial);
        poses.popPose();
    }

    private static void free(Hands hands, Place injector, float t, float partial) {
        if (over && t >= 17) { // the other hand comes back to it
            float to = ramp(t, 17, 23) * (1 - ramp(t, CureItem.PULL + 2, CureItem.LENGTH - 2));
            Place low = new Place(new Vector3f(injector.at).add(-0.45f * (1 - to), -0.75f * (1 - to), 0), injector.turn);
            hands.fist(false, low, 0.44f, new Vector3f(low.at).add(-0.66f, -0.40f, 0.36f));
            return;
        }
        if (t < 20) {
            float[] k = at(FREE, t);
            Vector3f cap = injector.up().mul(0.43f * LENGTH).add(injector.at), fist = new Vector3f(k[0], k[1], k[2]);
            if (t < 9) fist = new Vector3f(FREE[0][1], FREE[0][2], FREE[0][3]).lerp(cap, ramp(t, 3, 9));
            else if (t < CureItem.UNCAP) fist = cap;
            else {
                Place then = over ? stab(CureItem.UNCAP) : place(CureItem.UNCAP);
                Vector3f from = then.up().mul(0.43f * LENGTH).add(then.at);
                fist = t < 16 ? from.lerp(new Vector3f(FREE[3][1], FREE[3][2], FREE[3][3]), ramp(t, CureItem.UNCAP, 16)) : fist;
            }
            Place grip = new Place(new Vector3f(fist).sub(injector.up().mul(0.43f * LENGTH)), new Quaternionf(injector.turn).rotateLocalZ(0.5f * ramp(t, CureItem.UNCAP, 17)));
            grip = new Place(new Vector3f(fist).sub(grip.up().mul(0.43f * LENGTH)), grip.turn);
            if (t >= CureItem.UNCAP) hands.part(grip.at, grip.turn, LENGTH, "cap", "solid");
            hands.fist(false, grip, 0.44f, new Vector3f(k[3], k[4], k[5]));
            return;
        }
        float in = ramp(t, 20, 26), out = ramp(t, CureItem.PULL + 5, CureItem.LENGTH - 1), hit = t - CureItem.STAB;
        float give = hit > 0 ? -0.035f * (float) Math.exp(-hit * 0.4f) * Mth.cos(hit * 0.9f) : 0;
        Vector3f move = new Vector3f(-0.35f, -0.75f, 0.05f).mul(1 - in + out).add(0, give, 0);
        if (hit > 0 && t < CureItem.PULL) move.add(0.0018f * Mth.sin(t * 2.2f), 0.0018f * Mth.sin(t * 2.9f), 0);
        float dose = ramp(t, CureItem.STAB + 4, CureItem.DRAINED + 6), sick = Math.max(sickness, 0);
        hands.forearm(new Vector3f(WRIST).add(move), new Vector3f(ELBOW).add(move), skinNormal(), Mth.clamp(0.25f + sick * 1.6f, 0, 1) * (sick > 0.01f ? 1 - dose : 0));
        if (t < CureItem.STAB) sickness = Senses.infectionShown(partial);
        if (t > CureItem.PULL) {
            Vector3f along = new Vector3f(WRIST).sub(ELBOW).normalize(), spot = new Vector3f(WRIST).add(move).sub(along.mul(0.30f)).add(skinNormal().mul(FOREARM * 2.25f / 16f));
            hands.part(spot, new Quaternionf().rotationTo(new Vector3f(0, 1, 0), skinNormal()), 0.18f + 0.60f * ramp(t, CureItem.PULL, CureItem.LENGTH), "bead", "bead");
        }
    }

    /** How ill they were when the needle went in. */
    private static float sickness;

    /** Draws hands in their owner's skin. The model's arms hang down +Y from the shoulder, and its hands are the last four pixels. */
    record Hands(LocalPlayer player, PoseStack poses, MultiBufferSource buffers, int light, boolean right) {
        void injector(Place place, float t, boolean spent, boolean capped) {
            poses.pushPose();
            move(place.at, place.turn, LENGTH);
            draw(poses, buffers, light, t, spent, capped);
            poses.popPose();
        }

        void part(Vector3f at, Quaternionf turn, float size, String bone, String group) {
            poses.pushPose();
            move(at, turn, size);
            drawAlone(bone, group, poses, buffers, light);
            poses.popPose();
        }

        private void move(Vector3f at, Quaternionf turn, float size) {
            poses.translate(at.x, at.y, at.z);
            poses.mulPose(turn);
            poses.scale(right ? size : -size, size, size); // the print on it is never mirrored
        }

        /** A hand closed around the injector, this far up it, with the arm going back towards the elbow. The one that holds it has it right through the middle; the other has the cap against its palm. */
        void fist(boolean holding, Place around, float height, Vector3f elbow) {
            float px = ARM / 16;
            Vector3f axis = around.up(), grip = new Vector3f(axis).mul(height * LENGTH).add(around.at), reach = new Vector3f(grip).sub(elbow).normalize();
            Vector3f across = new Vector3f(reach).sub(new Vector3f(axis).mul(reach.dot(axis))).normalize(), palm = new Vector3f(axis).cross(across);
            if (palm.z < 0) palm.negate(); // it is held on the side of the hand that can be seen
            Vector3f end = new Vector3f(grip).add(new Vector3f(across).mul(2 * px)).sub(new Vector3f(palm).mul(holding ? 0 : 1.6f * px));
            arm(holding, end, new Vector3f(across).add(new Vector3f(axis).mul(reach.dot(axis) * 0.55f)).normalize(), palm, ARM, 1.35f, 0);
        }

        void forearm(Vector3f wrist, Vector3f elbow, Vector3f up, float veins) {
            arm(false, wrist, new Vector3f(wrist).sub(elbow).normalize(), up, FOREARM, 1.75f, veins);
        }

        /** For client/Sickness.java: an arm from the elbow to the end of the hand, and how much of their own blood is on it. */
        void sick(Vector3f wrist, Vector3f elbow, Vector3f up, float blood) {
            arm(false, wrist, new Vector3f(wrist).sub(elbow).normalize(), up, FOREARM, 1.45f, 0);
            if (blood > 0.01f) arm(false, wrist, new Vector3f(wrist).sub(elbow).normalize(), up, FOREARM, 1.45f, -blood);
        }

        /** For client/Goop.java: the free arm in any size, with something on its skin. */
        void wiping(Vector3f wrist, Vector3f elbow, Vector3f up, float size, float stretch, ResourceLocation with, float much) {
            Vector3f along = new Vector3f(wrist).sub(elbow).normalize();
            arm(false, wrist, along, up, size, stretch, 0);
            if (much > 0.01f) arm(false, wrist, along, up, size, stretch, -much, with);
        }

        /** For client/Daylight.java: the same arm with one or two more pictures on its skin. */
        void turning(Vector3f wrist, Vector3f elbow, Vector3f up, @Nullable ResourceLocation under, @Nullable ResourceLocation over, float much) {
            Vector3f along = new Vector3f(wrist).sub(elbow).normalize();
            arm(false, wrist, along, up, FOREARM, 1.45f, 0);
            if (under != null) arm(false, wrist, along, up, FOREARM, 1.45f, -1, under);
            if (over != null && much > 0.01f) arm(false, wrist, along, up, FOREARM, 1.45f, -much, over);
        }

        private void basis(Vector3f at, Vector3f x, Vector3f y, Vector3f z) {
            poses.translate(at.x, at.y, at.z);
            poses.mulPose(new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, 0, 0, 0, 1).getNormalizedRotation(new Quaternionf()));
        }

        /** An arm whose hand ends at a point. `front` is the way its inner side faces; veins, 0 to 1, how much lacquer shows through it. */
        private void arm(boolean holding, Vector3f end, Vector3f along, Vector3f front, float size, float stretch, float veins) {
            arm(holding, end, along, front, size, stretch, veins, veins < 0 ? Sickness.BLOODY : VEINS);
        }

        private void arm(boolean holding, Vector3f end, Vector3f along, Vector3f front, float size, float stretch, float veins, ResourceLocation layer) {
            PlayerSkin skin = player.getSkin();
            PlayerModel<?> model = ((PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getSkinMap().get(skin.model())).getModel();
            boolean rightArm = holding == right;
            ModelPart arm = rightArm ? model.rightArm : model.leftArm, sleeve = rightArm ? model.rightSleeve : model.leftSleeve;
            Vector3f z = new Vector3f(front).sub(new Vector3f(along).mul(front.dot(along))).normalize().negate();
            poses.pushPose();
            basis(end, new Vector3f(along).cross(z), along, z);
            poses.scale(size, size * stretch, size);
            float middle = (skin.model() == PlayerSkin.Model.SLIM ? 0.5f : 1) / 16;
            poses.translate(rightArm ? middle : -middle, -10 / 16f, 0);
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(skin.texture()));
            if (veins >= 0) for (ModelPart part : new ModelPart[] {arm, sleeve}) {
                boolean was = part.visible;
                PartPose before = part.storePose();
                part.loadPose(PartPose.ZERO);
                part.visible = true;
                if (part == arm || !Sleeves.over(player) && player.isModelPartShown(rightArm ? net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE : net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE)) part.render(poses, out, light, OverlayTexture.NO_OVERLAY);
                part.loadPose(before);
                part.visible = was;
            }
            if (veins >= 0) Sleeves.draw(poses, buffers, player, rightArm, light);
            if (Math.abs(veins) > 0.01f) { // below nothing it is on the skin
                boolean was = sleeve.visible;
                PartPose before = sleeve.storePose();
                sleeve.loadPose(PartPose.ZERO);
                sleeve.visible = true;
                if (veins < 0 && !Sickness.gloved(skin.texture(), rightArm)) { // on the skin itself, which is a little further in
                    float across = 0.9f, middleX = sleeve.getRandomCube(net.minecraft.util.RandomSource.create(0)).minX + sleeve.getRandomCube(net.minecraft.util.RandomSource.create(0)).maxX;
                    poses.translate(middleX / 32 * (1 - across), 4 / 16f * (1 - 0.965f), 0);
                    poses.scale(across, 0.965f, across);
                } else poses.scale(1.004f, 1, 1.004f);
                sleeve.render(poses, buffers.getBuffer(RenderType.entityTranslucent(layer)), light, OverlayTexture.NO_OVERLAY, (int) (Math.abs(veins) * 255) << 24 | 0xFFFFFF);
                sleeve.loadPose(before);
                sleeve.visible = was;
            }
            poses.popPose();
        }
    }
}
