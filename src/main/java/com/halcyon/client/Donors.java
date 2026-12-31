package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.donor.Donations;
import com.halcyon.donor.DonorEntity;
import com.halcyon.network.DonorPayload;
import com.halcyon.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.item.IGun;
import java.util.ArrayList;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * The machines of com.halcyon.donor on their walls, and the arm in them. Holding use puts one's left arm into the sleeve and keeps it there. It is really in
 * there: the arm is drawn with the machine and not in front of the eyes. The pieces are those of art/blocks/donor.py, u and v are measured as in Machines.
 */
public final class Donors implements BlockEntityRenderer<DonorEntity> {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final float JAR_LOW = .075f, JAR_HIGH = .825f, JAR_R = .190f, JAR_Z = .70f, ARM_V = -.285f;

    /** What moves in one of them, only here. */
    private static final class View {
        float full = -1, down, beat;
        long frame = Util.getMillis();
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerBlockEntityRenderer(ModBlocks.DONOR.get(), c -> new Donors()));
    }

    // ---- hands
    private static boolean pressed;
    @Nullable private static BlockPos held;

    @Nullable
    private static DonorEntity aim() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null || player.isSpectator() || !player.isAlive() || player.isPassenger()) return null;
        return mc.hitResult instanceof BlockHitResult hit && mc.level.getBlockEntity(hit.getBlockPos()) instanceof DonorEntity machine ? machine : null;
    }

    static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || Daylight.playing()) return;
        DonorEntity machine = aim();
        if (machine == null && held == null) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (pressed || machine == null) return; // the game asks again and again while it is held
        pressed = true;
        if (machine.finished()) return;
        held = machine.getBlockPos().immutable();
        PacketDistributor.sendToServer(new DonorPayload(held, true));
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            held = null;
            pressed = false;
            return;
        }
        pressed = mc.options.keyUse.isDown();
        if (held != null && (!pressed || mc.screen != null || !mc.player.isAlive())) {
            PacketDistributor.sendToServer(new DonorPayload(held, false));
            held = null;
        }
        if ((held != null || aim() != null) && IGun.mainHandHoldGun(mc.player)) { // the same button would bring up the sights
            IClientPlayerGunOperator gun = IClientPlayerGunOperator.fromLocalPlayer(mc.player);
            if (gun.isAim()) gun.aim(false);
        }
        if (mc.level.getGameTime() % 10 == 0) near(mc);
    }

    /** The one that has an arm of theirs in it, looked for now and then around whoever plays. */
    @Nullable
    private static DonorEntity at(LivingEntity who) {
        BlockPos from = who.blockPosition();
        for (DonorEntity machine : NEAR) if (!machine.isRemoved() && machine.donor() == who.getId() && machine.getBlockPos().closerThan(from, 6)) return machine;
        return null;
    }

    private static final java.util.List<DonorEntity> NEAR = new ArrayList<>();

    private static void near(Minecraft mc) {
        NEAR.clear();
        int x = mc.player.getBlockX() >> 4, z = mc.player.getBlockZ() >> 4;
        for (int cx = x - 2; cx <= x + 2; cx++) for (int cz = z - 2; cz <= z + 2; cz++) for (var any : mc.level.getChunk(cx, cz).getBlockEntities().values()) if (any instanceof DonorEntity machine) NEAR.add(machine);
    }

    /** Whether whoever plays has their left arm in one. */
    public static boolean letGo() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && at(player) != null;
    }

    static void onHand(RenderHandEvent event) {
        if (!letGo()) return;
        if (event.getHand() == InteractionHand.OFF_HAND || event.getItemStack().isEmpty()) event.setCanceled(true);
    }

    /** Its lines would lie across it. */
    static void onHighlight(RenderHighlightEvent.Block event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockState(event.getTarget().getBlockPos()).is(ModBlocks.DONOR_PANEL.get())) event.setCanceled(true);
    }

    /** From the shoulder to where the hand goes. */
    private static Vec3 reach(DonorEntity machine, LivingEntity who, float body, boolean right) {
        double a = Math.toRadians(body), side = right ? -.31 : .31;
        return machine.vein().subtract(Vec3.atLowerCornerOf(machine.facing().getNormal()).scale(.36)).subtract(who.position().add(Math.cos(a) * side, 1.33, Math.sin(a) * side));
    }

    /** An arm is short and people stand where they like: for others, whoever has theirs in one is drawn right up against it. */
    static void onPlayer(RenderPlayerEvent.Pre event) {
        var who = event.getEntity();
        DonorEntity machine = NEAR.isEmpty() ? null : at(who);
        event.getPoseStack().pushPose();
        if (machine == null) return;
        Vec3 to = reach(machine, who, Mth.rotLerp(event.getPartialTick(), who.yBodyRotO, who.yBodyRot), com.halcyon.limb.Arms.lost(who)).multiply(1, 0, 1);
        double far = to.length(), step = Mth.clamp(far - .62, 0, 1.8) * CureRenderer.ramp((Util.getMillis() - machine.donorAt) / 50f, 0, 7);
        if (step > 0) event.getPoseStack().translate(to.x / far * step, 0, to.z / far * step);
    }

    static void afterPlayer(RenderPlayerEvent.Post event) { event.getPoseStack().popPose(); }

    /** What others see: an arm held out straight, into it. */
    public static void pose(HumanoidModel<?> model, LivingEntity who) {
        if (NEAR.isEmpty()) return;
        DonorEntity machine = at(who);
        if (machine == null) return;
        boolean lost = com.halcyon.limb.Arms.lost(who instanceof net.minecraft.world.entity.player.Player p ? p : null);
        Vec3 to = reach(machine, who, who.yBodyRot, lost);
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)) - who.yBodyRot;
        ModelPart arm = lost ? model.rightArm : model.leftArm;
        arm.xRot = -Mth.HALF_PI - (float) Math.atan2(to.y, to.horizontalDistance()) + .02f * Mth.sin(Util.getMillis() * .02f);
        arm.yRot = Mth.wrapDegrees(yaw) * Mth.DEG_TO_RAD;
        arm.zRot = 0;
        model.head.xRot = Math.max(model.head.xRot, .25f);
    }

    // ---- eyes
    @Override
    public void render(DonorEntity m, float partial, PoseStack pose, MultiBufferSource buffers, int packedLight, int overlay) {
        long t = Util.getMillis();
        if (!(m.view instanceof View)) m.view = new View();
        View w = (View) m.view;
        float dt = Math.min(.1f, (t - w.frame) / 1000f), in = (t - m.donorAt) / 50f;
        w.frame = t;
        boolean arm = m.donor() >= 0, feeds = arm && in > Donations.STAB || m.bag() >= 0, chokes = t - m.badAt < 900 && feeds, on = m.live();
        w.full = w.full < 0 ? m.full() : w.full + (m.full() - w.full) * (1 - (float) Math.exp(-dt * 4));
        w.down = Mth.clamp(w.down + (arm && in > 5 ? 3.4f : -2.4f) * dt, 0, 1);
        w.beat += dt * (chokes ? 3.1f : feeds ? 2.0f : m.finished() ? 1.25f : on ? .55f : .22f);
        int light = LevelRenderer.getLightColor(m.getLevel(), m.getBlockPos().relative(m.facing()));
        if (on) light = LightTexture.pack(Math.max(LightTexture.block(light), 11), LightTexture.sky(light)); // its own lamp
        Machines.Pen pen = new Machines.Pen(pose, buffers, light, new ArrayList<>(), new ArrayList<>());
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - m.facing().toYRot()));
        pose.translate(-.5, 0, -.5);
        pen.piece("donor", 0, 0, 0, 0, 1, 1, light);
        pen.lamp(.335f, .87f, -.015f, .9f, m.finished() ? 0x58FF9A : 0xFF3A22, on ? 1 : 0);

        // the heart in the jar: two quick beats and a rest, and it throws itself about when it gets what it cannot keep
        float b = w.beat % 1, squeeze = pulse(b, .08f) + .7f * pulse(b, .26f), size = (1.02f + .10f * w.full) * (1 - .10f * squeeze), wild = chokes ? 1 : 0;
        pose.pushPose();
        pose.translate(.5 + wild * .022f * Mth.sin(t * .031f), .5 + JAR_HIGH - .40 * 1.02f, JAR_Z + wild * .02f * Mth.sin(t * .043f));
        pose.mulPose(Axis.ZP.rotationDegrees(3 * Mth.sin(t * .0011f) + wild * 16 * Mth.sin(t * .027f)));
        pose.mulPose(Axis.YP.rotationDegrees(8 * Mth.sin(t * .0007f)));
        pose.scale(size * (1 + .05f * squeeze), size, size * (1 + .05f * squeeze));
        pose.translate(-.5, -.5, -.94);
        pose.translate(0, 0, .44); // its middle is the middle of its block
        pen.piece("heart", 0, 0, 0, 0, 1, .62f + .30f * w.full + .12f * squeeze, light);
        pose.popPose();

        needle(pen, w, m, buffers, light, t, feeds, chokes);
        Minecraft mc = Minecraft.getInstance();
        if (arm && mc.player != null && m.donor() == mc.player.getId() && mc.options.getCameraType().isFirstPerson()) arm(mc.player, pose, buffers, light, CureRenderer.ramp(in, 0, 7), feeds ? .004f * Mth.sin(t * .05f) + .012f * squeeze : 0);
        if (m.card() >= 0) picture(pose, buffers, Halcyon.id("textures/block/blood_card_" + m.card() + ".png"), .328f, .487f, .092f, .1265f, .900f, light);
        if (m.bag() >= 0) picture(pose, buffers, Halcyon.id("textures/item/blood_bag_" + m.bag() + ".png"), -.33f, .40f, .15f, .15f, .835f, light);

        if (buffers instanceof MultiBufferSource.BufferSource now) now.endBatch();
        if (w.full > .004f) blood(pose, buffers, Mth.lerp(w.full, JAR_LOW, JAR_HIGH - .02f) + .5f, chokes, light, t);
        pen.see("jar", light);
        pose.popPose();
        if (buffers instanceof MultiBufferSource.BufferSource now) now.endBatch();
        pen.shine();
    }

    private static float pulse(float at, float when) {
        float d = (at - when) / .055f;
        return (float) Math.exp(-d * d);
    }

    /** It hangs beside the jar, and comes down in front of it when there is something to find. */
    private static void needle(Machines.Pen pen, View w, DonorEntity m, MultiBufferSource buffers, int light, long t, boolean feeds, boolean chokes) {
        PoseStack pose = pen.pose();
        float k = w.down * w.down * (3 - 2 * w.down), arc = Mth.sin(k * Mth.PI) * .10f;
        float sway = (1 - k) * .012f * Mth.sin(t * .0013f), u = Mth.lerp(k, .285f, .0f) + sway, v = Mth.lerp(k, .02f, -.245f) + arc, z = Mth.lerp(k, .68f, .40f);
        float roll = Mth.lerp(k, -5, 4) + (k > .95f && feeds ? .8f * Mth.sin(t * .02f) : 0), pitch = Mth.lerp(k, 0, 14);
        pose.pushPose();
        pose.translate(.5 - u, .5 + v, z);
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));
        pose.translate(-.5, -.5, -.5);
        pen.piece("spike", 0, 0, 0, 0, 1, 1, light);
        pose.popPose();
        float rp = pitch * Mth.DEG_TO_RAD, rr = roll * Mth.DEG_TO_RAD;
        Vector3f from = new Vector3f(.5f - u - .255f * Mth.sin(rr), .5f + v + .255f * Mth.cos(rp), z - .255f * Mth.sin(rp));
        Vector3f lid = new Vector3f(.5f - .15f, .5f + .875f, .60f), a = new Vector3f(from).add(-.05f, .26f, -.03f - .10f * k), b = new Vector3f(lid).add(-.10f - .06f * (1 - k), .02f, -.14f * k - .02f);
        tube(pose, buffers, from, a, b, lid, light, t, feeds, chokes);
        if (m.bag() >= 0) tube(pose, buffers, new Vector3f(.5f + .33f, .5f + .27f, .83f), new Vector3f(.5f + .33f, .5f + .12f, .74f), new Vector3f(.5f + .26f, .5f + .02f, .70f), new Vector3f(.5f + .17f, .5f + .05f, .70f), light, t, true, chokes);
    }

    /** A soft thing along a curve. What it swallows goes along it as lumps. */
    private static void tube(PoseStack pose, MultiBufferSource buffers, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int light, long t, boolean feeds, boolean chokes) {
        VertexConsumer to = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        int n = 26, sides = 7;
        Vector3f[][] ring = new Vector3f[n + 1][sides], out = new Vector3f[n + 1][sides];
        float[] lump = new float[n + 1];
        Vector3f side = new Vector3f(0, 0, 1);
        for (int i = 0; i <= n; i++) {
            float s = i / (float) n, q = 1 - s;
            Vector3f at = new Vector3f(a).mul(q * q * q).add(new Vector3f(b).mul(3 * q * q * s)).add(new Vector3f(c).mul(3 * q * s * s)).add(new Vector3f(d).mul(s * s * s));
            Vector3f along = new Vector3f(b).sub(a).mul(q * q).add(new Vector3f(c).sub(b).mul(2 * q * s)).add(new Vector3f(d).sub(c).mul(s * s)).normalize();
            side.sub(new Vector3f(along).mul(side.dot(along))).normalize();
            Vector3f other = new Vector3f(along).cross(side);
            float wave = Mth.sin((s * 3 - t * (chokes ? -.0045f : .0022f)) * Mth.TWO_PI);
            lump[i] = feeds ? Math.max(0, wave) : 0;
            float r = .0125f + .0075f * lump[i] * lump[i];
            if (feeds) at.add(.006f * Mth.sin(t * .011f + s * 9) * Mth.sin(s * Mth.PI), 0, .006f * Mth.cos(t * .013f + s * 7) * Mth.sin(s * Mth.PI));
            for (int j = 0; j < sides; j++) {
                float angle = j * Mth.TWO_PI / sides;
                out[i][j] = new Vector3f(side).mul(Mth.cos(angle)).add(new Vector3f(other).mul(Mth.sin(angle)));
                ring[i][j] = new Vector3f(out[i][j]).mul(r).add(at);
            }
        }
        for (int i = 0; i < n; i++) for (int j = 0; j < sides; j++) {
            int k = (j + 1) % sides;
            int[][] corners = {{i, j}, {i + 1, j}, {i + 1, k}, {i, k}};
            for (int[] p : corners) {
                float f = feeds ? .55f + .45f * lump[p[0]] : .30f;
                int rgb = chokes ? tint(.17f * f, .035f * f, .035f * f, 1) : feeds ? tint(.52f * f, .035f * f, .04f * f, 1) : tint(.30f, .17f, .15f, 1);
                corner(to, pose, ring[p[0]][p[1]], out[p[0]][p[1]], rgb, light);
            }
        }
    }

    private static int tint(float r, float g, float b, float a) {
        return (int) (a * 255) << 24 | (int) (r * 255) << 16 | (int) (g * 255) << 8 | (int) (b * 255);
    }

    private static void corner(VertexConsumer to, PoseStack pose, Vector3f at, Vector3f normal, int argb, int light) {
        to.addVertex(pose.last(), at.x, at.y, at.z).setColor(argb).setUv(.5f, .5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(), normal.x, normal.y, normal.z);
    }

    /** What is in the jar, up to here, with a skin on top that moves. */
    private static void blood(PoseStack pose, MultiBufferSource buffers, float top, boolean chokes, int light, long t) {
        VertexConsumer to = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        int side = chokes ? tint(.15f, .02f, .02f, .93f) : tint(.33f, .012f, .018f, .80f), skin = chokes ? tint(.24f, .06f, .05f, .96f) : tint(.45f, .03f, .035f, .92f), n = 28;
        Vector3f up = new Vector3f(0, 1, 0), middle = new Vector3f(.5f, top, JAR_Z);
        for (int i = 0; i < n; i++) {
            Vector3f[] p = new Vector3f[4], o = new Vector3f[2];
            for (int j = 0; j < 2; j++) {
                float a = (i + j) * Mth.TWO_PI / n, wave = top + (chokes ? .014f : .003f) * Mth.sin(a * 3 + t * (chokes ? .02f : .002f));
                o[j] = new Vector3f(Mth.cos(a), 0, Mth.sin(a));
                p[j] = new Vector3f(.5f + JAR_R * o[j].x, wave, JAR_Z + JAR_R * o[j].z);
                p[j + 2] = new Vector3f(p[j].x, JAR_LOW + .5f, p[j].z);
            }
            corner(to, pose, p[0], o[0], side, light); corner(to, pose, p[1], o[1], side, light); corner(to, pose, p[3], o[1], side, light); corner(to, pose, p[2], o[0], side, light);
            corner(to, pose, p[0], up, skin, light); corner(to, pose, middle, up, skin, light); corner(to, pose, middle, up, skin, light); corner(to, pose, p[1], up, skin, light);
        }
        if (buffers instanceof MultiBufferSource.BufferSource now) now.endBatch(RenderType.entityTranslucent(WHITE));
    }

    /** Something flat that hangs there, seen from the front. */
    private static void picture(PoseStack pose, MultiBufferSource buffers, ResourceLocation what, float u, float v, float halfWide, float halfHigh, float z, int light) {
        VertexConsumer to = buffers.getBuffer(RenderType.entityCutoutNoCull(what));
        float[][] corners = {{-1, 1, 0, 0}, {-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}};
        for (float[] c : corners) to.addVertex(pose.last(), .5f - u - c[0] * halfWide, .5f + v + c[1] * halfHigh, z).setColor(-1).setUv(c[2], c[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(), 0, .6f, -.8f);
    }

    /** Their own arm in the trough, palm up, its hand gone into the hole. */
    private static void arm(LocalPlayer player, PoseStack pose, MultiBufferSource buffers, int light, float in, float twitch) {
        pose.pushPose();
        pose.translate(.5 - (1 - in) * .15, .5 + ARM_V + twitch - (1 - in) * .22, .99 - (1 - in) * .62);
        pose.mulPose(Axis.XP.rotationDegrees(90 - 4)); // the model's arm hangs down, this one lies
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(.84f, 1.16f, .84f);
        limb(player, pose, buffers, light);
        pose.popPose();
    }

    /** The left arm of whoever plays, or the other one if that is gone, with its hand up at 10 sixteenths. */
    static void limb(LocalPlayer player, PoseStack pose, MultiBufferSource buffers, int light) {
        PlayerSkin skin = player.getSkin();
        PlayerModel<?> model = ((PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getSkinMap().get(skin.model())).getModel();
        boolean right = com.halcyon.limb.Arms.lost(player);
        ModelPart arm = right ? model.rightArm : model.leftArm, sleeve = right ? model.rightSleeve : model.leftSleeve;
        pose.pushPose();
        pose.translate((right ? 1 : -1) * (skin.model() == PlayerSkin.Model.SLIM ? .5f : 1) / 16f, -10 / 16f, 0);
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(skin.texture()));
        for (ModelPart part : new ModelPart[] {arm, sleeve}) {
            if (part == sleeve && (Sleeves.over(player) || !player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE))) continue;
            boolean was = part.visible;
            PartPose before = part.storePose();
            part.loadPose(PartPose.ZERO);
            part.visible = true;
            part.render(pose, out, light, OverlayTexture.NO_OVERLAY);
            part.loadPose(before);
            part.visible = was;
        }
        Sleeves.draw(pose, buffers, player, right, light);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(DonorEntity m) { return new AABB(m.getBlockPos()).inflate(.3, .6, .3); }

    @Override
    public int getViewDistance() { return 48; }
}
