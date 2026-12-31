package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.lift.Lift;
import com.halcyon.network.LiftArrivedPayload;
import com.halcyon.network.LiftPayload;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionTransitionScreenEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;

/**
 * A ride as the people in the lift see it. When the lamps fail the last picture of the car is kept, and shown in the dark red of the
 * emergency lamp. The game's own loading screen, which comes and goes underneath, draws exactly the same thing, so it cannot be told apart.
 */
public final class LiftRide {
    private static boolean riding, dark, sent, wanted;
    private static float shade, shadeOld, speed, speedOld, jolt, joltOld;
    private static int age;
    @Nullable private static ResourceKey<Level> left; // the world they were in when it went dark
    @Nullable private static Hum hum;
    @Nullable private static RenderTarget picture;

    private LiftRide() {}

    public static void on(LiftPayload payload) {
        switch (payload.step()) {
            case RIDE -> {
                riding = true;
                age = 0;
                jolt = 0.7f;
            }
            case DARK -> {
                dark = wanted = true;
                sent = false;
                age = 0;
                left = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.dimension();
            }
            case LIGHT -> {
                dark = false;
                riding = true;
                age = 0;
            }
            case HIT -> jolt = 1.8f;
            case CLOSE -> {
                closing = 0;
                relief = 1000;
                slams = 0;
                door = door();
            }
            case RELIEF -> {
                closing = 1000;
                relief = 0;
                slams = 0;
                slam = 1000;
            }
            case SLAM -> {
                jolt = slams == 0 ? 3.0f : 1.7f;
                slam = 0;
                if (slams++ == 0 || door == null) door = door();
            }
            case POUND -> jolt = 0.45f;
            case GUEST -> guest();
            case STOP -> {
                if (riding) jolt = 0.6f;
                riding = dark = false;
            }
        }
    }

    // ---- the end of the run through the maze: the doors are shut, they let themselves sink back, and then it is there
    /** Ticks since they breathed out, and since the last blow, and how many there were. */
    private static int closing = 1000, relief = 1000, slam = 1000, slams;
    /** How much of where they look is taken over: to the doors, and back into the car. */
    private static float toDoor, toDoorOld, toSeat, toSeatOld;
    @Nullable private static com.halcyon.deco.SlidingDoorEntity door;

    @Nullable
    private static com.halcyon.deco.SlidingDoorEntity door() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        net.minecraft.core.BlockPos at = mc.player.blockPosition();
        for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(at.offset(-6, -1, -6), at.offset(6, 3, 6)))
            if (mc.level.getBlockEntity(p) instanceof com.halcyon.deco.SlidingDoorEntity d && d.lift()) return d;
        return null;
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** 0 to 1: how far they have let themselves sink back. The first blow ends it at once. */
    static float slump(float partial) {
        if (slams > 0) return Math.max(0, 1 - (slam + partial + (slams - 1) * 10) / 4) * ease((relief + partial - slam - partial) / 26);
        return relief > 70 ? 0 : ease((relief + partial) / 26);
    }

    /** 0 to 1: how much they shrink away from the doors. */
    static float cower(float partial) {
        if (slams == 0 || relief > 260) return 0;
        return ease((slam + partial + (slams - 1) * 10) / 5) * (1 - ease((relief + partial - 200) / 50));
    }

    // ---- the last way up: the lamps fail, and when they come back there is one more of them
    /** Longer than the lamps are on for. */
    private static final int STAYS = 35;
    @Nullable private static GuiseRenderer.Borrowed guest;
    private static int guestAge;

    /** It stands by the doors with its back to them. Everybody sees somebody else there: themselves. */
    private static void guest() {
        Minecraft mc = Minecraft.getInstance();
        com.halcyon.deco.SlidingDoorEntity by = door();
        if (mc.level == null || mc.player == null || by == null) return;
        net.minecraft.core.Direction in = by.getBlockState().getValue(com.halcyon.deco.Big.FACING);
        guest = new GuiseRenderer.Borrowed(mc.level, mc.player.getGameProfile());
        guest.nameless = true;
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) if (slot.isArmor()) guest.setItemSlot(slot, mc.player.getItemBySlot(slot).copy());
        Vec3 at = by.middle().add(Vec3.atLowerCornerOf(in.getNormal()).scale(1.9));
        float yaw = in.getOpposite().toYRot();
        guest.moveTo(at.x, by.getBlockPos().getY(), at.z, yaw, 14);
        guest.yBodyRot = guest.yBodyRotO = guest.yHeadRot = guest.yHeadRotO = yaw;
        guest.setOldPosAndRot();
        guestAge = 0;
    }

    /** For scripted checks. */
    static int guests() { return guest != null ? guestAge : guestAge > 0 ? Integer.MAX_VALUE : -1; }

    static void onStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (guest == null || event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES || guest.level() != mc.level) return;
        Vec3 at = guest.position().subtract(event.getCamera().getPosition());
        var buffers = mc.renderBuffers().bufferSource();
        mc.getEntityRenderDispatcher().render(guest, at.x, at.y, at.z, guest.getYRot(), 0, event.getPoseStack(), buffers, net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level, guest.blockPosition().above()));
        buffers.endBatch();
    }

    /** How far the leaves of the lift's doors are bent inwards, in blocks: each blow, and what stays of all of them. */
    static float bent(com.halcyon.deco.SlidingDoorEntity which, float partial) {
        if (which != door || slams == 0) return 0;
        float t = slam + partial;
        return Math.min(0.10f, 0.02f * slams) + (t < 12 ? 0.16f * (float) Math.exp(-t * 0.5f) * Mth.cos(t * 1.7f) : 0);
    }

    static boolean dark() {
        return dark;
    }

    static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        riding = dark = false;
        shade = shadeOld = speed = jolt = 0;
        closing = relief = slam = 1000;
        toDoor = toSeat = 0;
        slams = 0;
        door = null;
        hum = null;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        toDoorOld = toDoor;
        toSeatOld = toSeat;
        boolean blows = slams > 0 && relief < 190;
        toDoor += ((closing > 14 && closing < 400 || blows ? 0.9f : 0) - toDoor) * (blows ? 0.4f : 0.13f);
        toSeat += ((relief < 190 ? 0.9f : 0) - toSeat) * 0.12f;
        if (closing < 1000) closing++;
        if (relief < 1000) relief++;
        if (slam < 1000) slam++;
        if (guest != null && guestAge < 16 && mc.player != null) TurningView.look(mc.player, guest.getEyePosition(), 0.22f);
        if (guest != null && (++guestAge > STAYS || dark)) guest = null;
        if (++age > 1500) riding = dark = false; // nothing was heard for over a minute
        shadeOld = shade;
        speedOld = speed;
        joltOld = jolt;
        shade = Mth.clamp(shade + (dark ? 0.1f : -0.12f), 0, 1);
        speed += ((riding ? 1 : 0) - speed) * 0.08f;
        jolt *= 0.86f;
        if (riding && (hum == null || !mc.getSoundManager().isActive(hum) && age % 5 == 0)) mc.getSoundManager().play(hum = new Hum()); // the game stops every sound when the world changes
        if (dark && !sent && left != null && mc.player != null && mc.level.dimension() != left && !(mc.screen instanceof ReceivingLevelScreen)) {
            sent = true;
            PacketDistributor.sendToServer(new LiftArrivedPayload());
        }
    }

    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && toDoor + toSeat > 0.01f && mc.options.getCameraType().isFirstPerson() && com.halcyon.lift.Seat.of(mc.player) != null) relieved(event, mc.player, com.halcyon.lift.Seat.of(mc.player).getYRot(), (float) event.getPartialTick());
        if (!ClientConfig.SHAKE.get() || mc.player == null) return;
        float partial = (float) event.getPartialTick(), t = mc.player.tickCount + partial, run = Mth.lerp(partial, speedOld, speed), hit = Mth.lerp(partial, joltOld, jolt);
        if (run < 0.01f && hit < 0.01f) return;
        event.setRoll(event.getRoll() + (Mth.sin(t * 1.9f) + Mth.sin(t * 0.63f + 1)) * 0.10f * run + Mth.sin(t * 1.4f) * hit * 2.4f);
        event.setPitch(event.getPitch() + (Mth.sin(t * 2.6f + 2) + Mth.sin(t * 0.91f)) * 0.09f * run + Mth.cos(t * 1.7f) * hit * 2.8f);
        event.setYaw(event.getYaw() + Mth.sin(t * 2.2f + 4) * 0.05f * run + Mth.sin(t * 1.9f + 1) * hit * 1.1f);
    }

    /** Their head falls back against the wall, their chest goes up and down, and at the first blow they look round at the doors. */
    private static void relieved(ViewportEvent.ComputeCameraAngles event, net.minecraft.world.entity.player.Player player, float seat, float partial) {
        float t = relief + partial, back = slump(partial), away = cower(partial), look = Mth.lerp(partial, toDoorOld, toDoor), in = Mth.lerp(partial, toSeatOld, toSeat);
        event.setYaw(event.getYaw() + in * Mth.wrapDegrees(seat - event.getYaw()));
        event.setPitch(Mth.lerp(back, event.getPitch(), -24 + 2.2f * Mth.sin(t * 0.21f)));
        event.setRoll(event.getRoll() + back * (3.5f + 0.8f * Mth.sin(t * 0.105f)) - 2.5f * away);
        if (door == null) return;
        Vec3 to = door.middle().subtract(player.getEyePosition(partial));
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
        event.setYaw(event.getYaw() + look * Mth.wrapDegrees(yaw - event.getYaw()));
        event.setPitch(Mth.lerp(look, event.getPitch(), 3));
    }

    /** Before the hotbar is drawn over the world: this is the picture to keep. */
    static void beforeGui(RenderGuiEvent.Pre event) {
        if (!wanted) return;
        wanted = false;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (picture == null) picture = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (picture.width != main.width || picture.height != main.height) picture.resize(main.width, main.height, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, picture.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
        main.bindWrite(true);
    }

    static void afterGui(RenderGuiEvent.Post event) {
        float k = Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(false), shadeOld, shade);
        if (k > 0.001f) blackout(event.getGuiGraphics(), k);
    }

    private static void blackout(GuiGraphics gui, float k) {
        gui.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gui.fill(0, 0, gui.guiWidth(), gui.guiHeight(), 4000, (int) (k * 255) << 24);
        gui.flush();
        if (picture != null) {
            double s = net.minecraft.Util.getMillis() / 1000.0;
            float turn = (float) Math.pow(0.5 + 0.5 * Math.sin(s * 5.2), 2), glow = k * k * (0.10f + 0.34f * turn);
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, picture.getColorTextureId());
            RenderSystem.setShaderColor(glow, glow * 0.10f, glow * 0.07f, 1);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
            Matrix4f at = gui.pose().last().pose();
            BufferBuilder b = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            float w = gui.guiWidth(), h = gui.guiHeight(), z = 4000, x = (float) Math.sin(s * 23) * 0.7f, y = (float) Math.sin(s * 31) * 0.9f; // the car still shakes
            b.addVertex(at, x, h + y, z).setUv(0, 0);
            b.addVertex(at, w + x, h + y, z).setUv(1, 0);
            b.addVertex(at, w + x, y, z).setUv(1, 1);
            b.addVertex(at, x, y, z).setUv(0, 1);
            BufferUploader.drawWithShader(b.buildOrThrow());
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.enableDepthTest();
    }

    static void onScreens(RegisterDimensionTransitionScreenEvent event) {
        for (int floor = 0; floor < 64; floor++) { // more than there are, so that this need not know how many
            event.registerIncomingEffect(Lift.floor(floor), LiftRide::screen);
            event.registerOutgoingEffect(Lift.floor(floor), LiftRide::screen);
        }
    }

    /** Any other way in or out, such as dying down there, has the ordinary one. */
    private static ReceivingLevelScreen screen(BooleanSupplier received, ReceivingLevelScreen.Reason reason) {
        return dark ? new Hidden(received, reason) : new ReceivingLevelScreen(received, reason);
    }

    private static final class Hidden extends ReceivingLevelScreen {
        Hidden(BooleanSupplier received, Reason reason) {
            super(received, reason);
        }

        @Override
        protected void init() { // a screen brings the mouse pointer back, and that would give it away
            var window = minecraft.getWindow();
            InputConstants.grabOrReleaseMouse(window.getWindow(), InputConstants.CURSOR_DISABLED, window.getScreenWidth() / 2.0, window.getScreenHeight() / 2.0);
        }

        @Override
        public void render(GuiGraphics gui, int mouseX, int mouseY, float partial) {
            blackout(gui, 1);
        }

        @Override
        public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partial) {}
    }

    /** No sky, no clouds, and fog that is as black as the rock. */
    static void onEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(Halcyon.id("annex"), new DimensionSpecialEffects(Float.NaN, false, DimensionSpecialEffects.SkyType.NONE, false, false) {
            @Override
            public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
                return color.scale(0.15);
            }

            @Override
            public boolean isFoggyAt(int x, int y) {
                return false;
            }
        });
    }

    private static final class Hum extends AbstractTickableSoundInstance {
        Hum() {
            super(ModSounds.LIFT_HUM.get(), SoundSource.BLOCKS, RandomSource.create());
            looping = true;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = Math.max(0.01f, speed * 0.75f);
        }

        @Override
        public void tick() {
            volume = Math.max(0.01f, speed * 0.75f);
            pitch = 0.75f + 0.25f * speed;
            if (!riding && speed < 0.03f) stop();
        }
    }
}
