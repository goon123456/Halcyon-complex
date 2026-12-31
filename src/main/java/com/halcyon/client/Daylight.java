package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.client.blood.BloodSim;
import com.halcyon.facility.Underground;
import com.halcyon.lift.Escape;
import com.halcyon.lift.Lift;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.network.AnnexEndPayload.Step;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

/**
 * The end of an Annex as those in it see it: how long is left and which way to run, the shocks, the blast, and then the two last scenes under
 * the open sky. They begin the same. lift/Meltdown.java and lift/Escape.java decide what is shown and when.
 */
public final class Daylight {
    // ticks into the scene of someone who has carried it out
    private static final int DOUBT = 72, RAISE = 84, CREEP = 104, FULL = 172, BURST = 178, OUT = 222, CLOSE = 236, BLACK = 262, SECOND = 304;
    private static final int FRAMES = 12;
    private static final ResourceLocation[] SKIN = new ResourceLocation[FRAMES];
    static {
        Arrays.setAll(SKIN, i -> Halcyon.id("textures/entity/turning_" + i + ".png"));
    }
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("claw"), PACK = InkhoundRenderer.Types.pack("claw", Halcyon.id("textures/entity/claw.png"));
    private static final String[] FINGERS = {"th", "f1", "f2", "f3", "f4"};
    private static HoundMesh mesh;
    private static HoundPose pose;

    /** Ticks left, or below nothing. */
    private static int left = -1, begun, heard;
    private static BlockPos way = BlockPos.ZERO;
    private static float shock, shockOld;
    /** Ticks since the blast, and when it gets to them: 0 for those in the car. */
    private static int blast = -1, reaches;
    @Nullable private static Step scene;
    private static int age;
    private static float yaw, pitch, open;
    @Nullable private static Loop alarm, rumble, outside;

    /** No words and no arrow under the clock. */
    private static final boolean SILENT = true;

    private Daylight() {}

    static void reload(ResourceManager resources) {
        try {
            mesh = HoundMesh.load(resources, Halcyon.id("creature/claw.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        pose = new HoundPose(mesh);
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/claw" + map), Halcyon.id("textures/entity/claw" + map + ".png"));
    }

    public static void on(AnnexEndPayload p) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;
        switch (p.step()) {
            case PRESS -> {
                left = -1;
                Pressed.begin();
            }
            case COUNT -> {
                if (left < 0) begun = 0;
                left = p.value();
                way = p.way();
                heard = 0;
            }
            case QUAKE -> shock = Math.max(shock, p.value() / 100f);
            case BLAST -> {
                left = -1;
                blast = 0;
                reaches = p.value();
                shock = 1.2f;
            }
            case OVER -> {
                left = -1;
                Pressed.end();
            }
            case FREE, CARRIER -> {
                scene = p.step();
                age = 0;
                left = blast = -1;
                yaw = player.getYRot();
                pitch = player.getXRot();
                open = view(player);
                if (mc.screen instanceof AbstractContainerScreen<?>) player.closeContainer();
            }
        }
    }

    /** The way to look: as far as can be seen, towards the morning sun if that is as good, without turning round more than is needed. */
    private static float view(LocalPlayer player) {
        float best = 0, most = -1e9f;
        Vec3 eye = player.getEyePosition();
        for (int i = -8; i < 8; i++) {
            float turn = i * 22.5f;
            Vec3 ahead = Vec3.directionFromRotation(-3, player.getYRot() + turn);
            float far = (float) player.level().clip(new ClipContext(eye, eye.add(ahead.scale(72)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getLocation().distanceTo(eye);
            float score = far + 12 * (float) ahead.x - Math.abs(turn) * 0.09f;
            if (score > most) {
                most = score;
                best = turn;
            }
        }
        return player.getYRot() + best;
    }

    static boolean playing() {
        return scene != null;
    }

    private static int length() {
        return scene == Step.CARRIER ? Escape.CARRIER : Escape.FREE;
    }

    private static float ramp(float t, float a, float b) {
        return CureRenderer.ramp(t, a, b);
    }

    private static void play(SoundEvent sound, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            left = blast = -1;
            scene = null;
            shock = 0;
            alarm = rumble = outside = null; // the game has stopped them
            return;
        }
        if (mc.isPaused()) return;
        shockOld = shock;
        shock *= 0.93f;
        begun++;
        boolean below = Lift.below(mc.level);
        if (left >= 0) {
            left = Math.max(0, left - 1);
            if (++heard > 60 || !below || !mc.player.isAlive()) left = -1;
        }
        if (blast >= 0 && ++blast > 400) blast = -1;
        if (blast >= 0 && reaches > 0 && !below && blast > reaches) blast = -1; // they are awake somewhere else
        if (left >= 0) {
            alarm = keep(alarm, ModSounds.ANNEX_ALARM.get(), () -> left >= 0 ? 0.55f : 0);
            rumble = keep(rumble, ModSounds.ANNEX_RUMBLE.get(), () -> left >= 0 ? 0.35f + 0.65f * (1 - ramp(left, 0, 1600)) : blast >= 0 && blast < 90 ? 1 : 0);
        }
        if (scene == null) return;
        if (++age >= length() || !mc.player.isAlive()) {
            mc.player.setYRot(openYaw(age));
            mc.player.setXRot(0);
            scene = null;
            return;
        }
        outside = keep(outside, ModSounds.ANNEX_OUTSIDE.get(), () -> scene == null ? 0 : scene == Step.FREE ? 0.8f * (1 - ramp(age, 200, 240)) : 0.8f * (1 - 0.75f * ramp(age, DOUBT, CREEP)) * (1 - ramp(age, FULL, BURST)));
        if (scene != Step.CARRIER) return;
        for (int at : new int[] {DOUBT, 92, 110, 127, 142, 155, 167, 177, 186, 195, 204, 213, 222, 231, 240, 249, 257}) if (age == at) play(ModSounds.HEARTBEAT.get(), 0.5f + 0.5f * ramp(age, DOUBT, BURST), 1);
        if (age == CREEP - 4) play(ModSounds.ANNEX_TURNING.get(), 0.9f, 1);
        if (age == BURST) {
            play(ModSounds.ANNEX_BURST.get(), 1, 1);
            shock = 0.5f;
        }
        if (age >= BURST && age < BLACK) bleed(mc.player);
    }

    private static float openYaw(float t) {
        return Mth.rotLerp(ramp(t, 4, 78), yaw, open);
    }

    private static Loop keep(@Nullable Loop now, SoundEvent sound, java.util.function.Supplier<Float> volume) {
        Minecraft mc = Minecraft.getInstance();
        if (now != null && (mc.getSoundManager().isActive(now) || mc.player.tickCount % 5 != 0)) return now; // the game stops them all when the world changes
        if (volume.get() <= 0) return now;
        Loop next = new Loop(sound, volume);
        mc.getSoundManager().play(next);
        return next;
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final java.util.function.Supplier<Float> want;

        Loop(SoundEvent sound, java.util.function.Supplier<Float> want) {
            super(sound, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.want = want;
            looping = true;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.02f;
        }

        @Override
        public void tick() {
            float to = want.get();
            volume += (to - volume) * 0.12f;
            if (to <= 0 && volume < 0.01f) stop();
        }
    }

    // ------------------------------------------------------------------ what they can do meanwhile: nothing

    static void onInput(MovementInputUpdateEvent event) {
        if (!playing()) return;
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
        event.getEntity().setSprinting(false);
    }

    static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!playing()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    static void onScreen(ScreenEvent.Opening event) {
        if (playing() && event.getNewScreen() instanceof AbstractContainerScreen<?>) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ the view

    public static void camera(Entity entity, float partial, Camera now, Torn.Turn turn) {
        if (!playing() || entity != Minecraft.getInstance().player) return;
        float t = age + partial, breath = Mth.sin(t * 0.09f);
        float up = Mth.lerp(ramp(t, 4, 60), pitch, 16) - 22 * ramp(t, 48, 96); // the ground first, and then the sky
        if (scene == Step.CARRIER) {
            up += 11 * ramp(t, DOUBT, RAISE + 14);
            float fear = ramp(t, CREEP, BURST);
            breath = breath * (1 + fear) + fear * 0.5f * Mth.sin(t * 0.55f);
        }
        turn.to(now.getPosition().add(0, 0.012 * breath, 0), openYaw(t), up + 0.5f * breath, 0);
    }

    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (!ClientConfig.SHAKE.get() || Minecraft.getInstance().player == null) return;
        float partial = (float) event.getPartialTick(), t = Minecraft.getInstance().player.tickCount + partial, k = Mth.lerp(partial, shockOld, shock);
        if (left >= 0) k += 0.05f + 0.10f * (1 - ramp(left, 0, 1200)); // it never quite stops
        if (blast >= 0 && reaches > 0) k += 1.3f * ramp(blast + partial, 0, reaches);
        if (k < 0.01f) return;
        event.setPitch(event.getPitch() + k * (Mth.sin(t * 2.3f) * 1.3f + Mth.sin(t * 3.7f + 1) * 0.8f));
        event.setRoll(event.getRoll() + k * (Mth.sin(t * 1.7f + 2) * 1.6f + Mth.sin(t * 4.1f) * 0.5f));
        event.setYaw(event.getYaw() + k * Mth.sin(t * 2.9f + 3) * 0.8f);
    }

    // ------------------------------------------------------------------ the hand

    private static Vector3f v(double x, double y, double z) {
        return new Vector3f((float) x, (float) y, (float) z);
    }

    private static Vector3f wrist(float t) {
        float in = ramp(t, RAISE, RAISE + 22), fear = ramp(t, CREEP + 10, BURST), pain = t > BURST ? (float) Math.exp(-(t - BURST) * 0.09f) : 0;
        return v(-0.01, -0.055, -0.66).add(v(-0.28, -0.85, 0.16).mul(1 - in)).add((0.004f * fear + 0.016f * pain) * Mth.sin(t * 2.7f), (0.004f * fear + 0.020f * pain) * Mth.sin(t * 3.3f + 1) + 0.006f * Mth.sin(t * 0.13f), 0.05f * pain);
    }

    private static Vector3f elbow(float t) {
        return v(-0.28, -0.84, -0.38).add(v(-0.20, -0.55, 0.10).mul(1 - ramp(t, RAISE, RAISE + 22)));
    }

    /** It is turned to see both sides of it: first the palm, then the back. */
    private static Vector3f side(float t) {
        return v(-0.35, 0.30, 1).lerp(v(0.42, 0.26, 1), ramp(t, CREEP + 6, FULL - 10));
    }

    static void onHand(RenderHandEvent event) {
        if (!playing()) return;
        event.setCanceled(true);
        LocalPlayer player = Minecraft.getInstance().player;
        float t = age + event.getPartialTick();
        if (scene != Step.CARRIER || t < RAISE || t > BLACK + 2 || event.getHand() != InteractionHand.MAIN_HAND || player == null) return;
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        PoseStack poses = event.getPoseStack();
        poses.pushPose();
        if (!right) poses.scale(-1, 1, 1);
        CureRenderer.Hands hands = new CureRenderer.Hands(player, poses, event.getMultiBufferSource(), event.getPackedLight(), right);
        Vector3f wrist = wrist(t), elbow = elbow(t), side = side(t);
        float grown = 1.5f + ramp(t, CREEP, FULL + 14) * (FRAMES - 2.5f);
        int frame = Mth.clamp(Mth.floor(grown), -1, FRAMES - 1);
        hands.turning(wrist, elbow, side, frame < 0 ? null : SKIN[frame], frame + 1 < FRAMES && grown > -1 ? SKIN[frame + 1] : null, grown - frame);
        if (t < BURST) {
            poses.popPose();
            return;
        }
        float bloody = ramp(t, BURST, BURST + 8);
        hands.turning(wrist, elbow, side, null, Sickness.BLOODY, bloody * 0.9f);
        poses.pushPose();
        hands.atHand(wrist, elbow, side);
        poses.scale(1.12f, 1.3f, 1.12f);
        claw(t);
        mesh.skin(pose, poses.last().pose(), poses.last().normal());
        mesh.draw("all", event.getMultiBufferSource().getBuffer(ShaderPacks.plain() ? FLESH : PACK), event.getPackedLight());
        poses.popPose();
        poses.popPose();
    }

    /** The skin gives, the fingers come one after the other, try themselves, and then all of them close. */
    private static void claw(float t) {
        for (var q : pose.rotation) q.identity();
        pose.root.set(0, 0, 0);
        float shut = ramp(t, CLOSE, BLACK - 6);
        for (int i = 0; i < FINGERS.length; i++) {
            float from = BURST + new float[] {20, 9, 2, 5, 14}[i], out = ramp(t, from, from + 12), stretch = ramp(t, from + 8, from + 24), try_ = Mth.sin(t * 0.42f + i * 1.3f) * stretch * (1 - shut);
            float curl = 34 * (1 - stretch) + 9 * try_ + 44 * shut;
            pose.turn(FINGERS[i] + "a", curl * 0.45f, 0, 0);
            pose.turn(FINGERS[i] + "b", curl * 1.15f, 0, 0);
            pose.turn(FINGERS[i] + "c", curl, 0, 0);
        }
        for (int i = 1; i <= 3; i++) pose.turn("g" + i, 10 * Mth.sin(t * 0.31f + i * 2), 0, 12 * Mth.sin(t * 0.23f + i));
        pose.solve();
        for (int i = 0; i < FINGERS.length; i++) {
            float from = BURST + new float[] {20, 9, 2, 5, 14}[i], back = 0.46f * (1 - ramp(t, from, from + 12));
            for (String part : new String[] {"a", "b", "c"}) pose.globalPosition[mesh.bone.get(FINGERS[i] + part)].add(i == 0 ? 0.28f * back : 0, -back, 0); // the thumb from further in
        }
        for (int i = 1; i <= 3; i++) pose.globalPosition[mesh.bone.get("g" + i)].y -= 0.26f * (1 - ramp(t, BURST + 12 + 6 * i, BURST + 26 + 6 * i));
        pose.globalPosition[mesh.bone.get("collar")].y -= 0.16f * (1 - ramp(t, BURST - 1, BURST + 5));
    }

    private static void bleed(LocalPlayer player) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f at = wrist(age);
        if (player.getMainArm() != HumanoidArm.RIGHT) at.x = -at.x;
        Vec3 from = camera.getPosition().add(new Vec3(at.rotate(camera.rotation())));
        if (age == BURST || age == BURST + 3) BloodSim.spew(from, new Vec3(0, 0.09, 0), 0.07, 26, 0.022f, true);
        for (int late : new int[] {5, 9, 14, 20}) if (age == BURST + late) BloodSim.spew(from, new Vec3(0, 0.06, 0), 0.045, 9, 0.018f, true);
        if (age % 3 == 0) BloodSim.spew(from.add(0, -0.05, 0), Vec3.ZERO, 0.02, 1, 0.017f, true);
    }

    // ------------------------------------------------------------------ over the picture

    private static float partial(DeltaTracker delta) {
        return delta.getGameTimeDeltaPartialTick(false);
    }

    private static int see(int rgb, float alpha) {
        return (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | rgb;
    }

    /** While it runs: how long is left at the top, and under that the way up and how far it is. */
    static void race(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || playing()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float partial = partial(delta);
        if (blast >= 0) {
            float t = blast + partial;
            if (reaches > 0) g.fill(0, 0, w, h, see(0xFFF1DC, 0.35f * (float) Math.exp(-t * 0.2f) + ramp(t, reaches * 0.35f, reaches * 0.95f)));
            else g.fill(0, 0, w, h, see(0xFFC890, 0.55f * (float) Math.exp(-t * 0.12f)));
        }
        if (left < 0 || mc.options.hideGui) return;
        float t = begun + partial, in = ramp(t, 0, 8), last = 1 - ramp(left, 500, 640), beat = 0.5f + 0.5f * Mth.cos(left * Mth.TWO_PI / 20);
        int seconds = Mth.ceil(left / 20f), rgb = PromptHud.mixed(PromptHud.BONE, PromptHud.RED, last * (0.55f + 0.45f * beat));
        PromptHud.write(g, String.format("%d:%02d", seconds / 60, seconds % 60), w / 2f, 20, 2.3f + 0.25f * last * beat, rgb, in);
        if (SILENT || way.equals(BlockPos.ZERO)) return; // the clock is all they are told: where to run to is for them to know
        Vec3 at = mc.player.getPosition(partial);
        double dx = way.getX() + 0.5 - at.x, dz = way.getZ() + 0.5 - at.z;
        int far = (int) Math.sqrt(dx * dx + dz * dz);
        boolean lift = true, here = lift && far <= 3;
        PromptHud.write(g, here ? I18n.get("halcyon.end.here") : I18n.get(lift ? "halcyon.end.lift" : "halcyon.end.stairs", far), w / 2f, 38, 0.95f, PromptHud.BONE, in * 0.85f);
        if (here) return;
        float turn = (float) Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getViewYRot(partial);
        g.pose().pushPose(); // an arrow that lies on the ground, as it were
        g.pose().translate(w / 2f, 56, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(turn));
        VertexConsumer to = g.bufferSource().getBuffer(RenderType.gui());
        var m = g.pose().last().pose();
        for (int i = 0; i < 2; i++) for (int s = -1; s <= 1; s += 2) PromptHud.line(to, m, s * 4.5f, 2.5f - 4 * i, 0, -1.5f - 4 * i, 1.6f, PromptHud.BONE, in * (i == 0 ? 0.5f : 0.95f));
        g.pose().popPose();
        g.flush();
    }

    static void onGui(RenderGuiEvent.Pre event) {
        if (!playing() || LastMoments.dying()) return;
        event.setCanceled(true);
        GuiGraphics g = event.getGuiGraphics();
        float t = age + partial(event.getPartialTick()), end = length();
        int w = g.guiWidth(), h = g.guiHeight(), bar = Math.round(h * 0.095f * ramp(t, 0, 14) * (1 - ramp(t, end - 16, end)));
        float glare = ramp(t, 0, 9) * (1 - ramp(t, 12, 74)); // after all that dark
        if (glare > 0.01f) g.fill(0, 0, w, h, see(0xFFF8E8, glare * 0.96f));
        boolean carrier = scene == Step.CARRIER;
        if (carrier) {
            float dark = t < BLACK ? 0.16f * ramp(t, CREEP, BURST) : 1 - ramp(t, end - 18, end);
            g.fill(0, 0, w, h, see(0x000000, dark));
        }
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        float mid = h * 0.42f;
        if (!carrier) {
            PromptHud.write(g, I18n.get("halcyon.end.free"), w / 2f, mid, 3, PromptHud.BONE, ramp(t, 92, 116) * (1 - ramp(t, 200, 222)));
            PromptHud.write(g, I18n.get("halcyon.end.free2"), w / 2f, mid + 30, 1.25f, PromptHud.BONE, 0.85f * ramp(t, 128, 150) * (1 - ramp(t, 200, 222)));
        } else {
            float gone = 1 - ramp(t, 78, 88);
            if (t < 90) PromptHud.write(g, I18n.get("halcyon.end.free"), w / 2f, mid, 3, PromptHud.BONE, ramp(t, 40, 56) * gone * (t > DOUBT && age % 3 == 0 ? 0.35f : 1));
            if (t > BLACK) {
                float off = 1 - ramp(t, end - 26, end - 14);
                PromptHud.write(g, I18n.get("halcyon.end.free"), w / 2f, mid, 3, PromptHud.BONE, ramp(t, BLACK + 14, BLACK + 26) * off);
                PromptHud.write(g, I18n.get("halcyon.end.carrier"), w / 2f, mid + 34, 2, PromptHud.RED, ramp(t, SECOND, SECOND + 5) * off);
            }
        }
        g.flush();
    }
}
