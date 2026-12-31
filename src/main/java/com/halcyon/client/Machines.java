package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.network.RepairTouchPayload;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import com.halcyon.repair.Pipes;
import com.halcyon.repair.RepairEntity;
import com.halcyon.repair.Repairs;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.item.IGun;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * The machines of com.halcyon.repair as they hang on their walls, and the hands on them. They are put together from the pieces of art/blocks/machines.py.
 * There is no screen: use on the part that is looked at turns a pipe or throws a switch (sneaking turns it the other way), holding it keeps hold of the
 * wheel, and a dial that is held turns with the mouse while the view stays. u and v are how far right and up of a machine's middle something is, in blocks.
 */
final class Machines implements BlockEntityRenderer<RepairEntity> {
    private static final int WATER = 0x45D9B8, BONE = 0xD8D2B8, RED = 0xFF3A22, AMBER = 0xFFB030, GREEN = 0x58FF9A;
    private static final String[] PIECES = {"pipes", "pressure", "breakers", "signal", "pipe_i", "pipe_i_w", "pipe_l", "pipe_l_w", "pipe_t", "pipe_t_w", "pipe_x", "pipe_x_w",
            "pipe_i_rust", "pipe_i_rust_w", "pipe_l_rust", "pipe_l_rust_w", "pipe_t_rust", "pipe_t_rust_w", "pipe_x_rust", "pipe_x_rust_w", "wheel", "needle", "breaker", "breaker_t", "main", "main_t", "knob", "plate", "lamp", "lamp_g", "donor", "heart", "spike", "jar", // these four are for Donors, and the rest for Puzzles
            "head_0", "head_1", "head_2", "head_open", "head_shut", "trunk", "core_0", "core_1", "core_2", "arms_0", "arms_1", "arms_2", "ram", "slat", "lever", "crank", "plunger", "plug", "grate"};
    static final RenderType LIGHT = RenderType.entityTranslucentEmissive(ResourceLocation.withDefaultNamespace("textures/misc/white.png")), HALO = RenderType.entityTranslucentEmissive(Halcyon.id("textures/entity/machine_glow.png"));
    private static final float WHEEL_U = .36f, WHEEL_V = -.05f, GAUGE_U = -.42f, GAUGE_V = -.05f, SHADE = .85f;

    /** What moves in one of them, only here. */
    private static final class View {
        final float[] wet = new float[64], turned = new float[64], thrown = new float[8];
        int[] seen = {};
        float wheel, main;
        long frame = Util.getMillis(), stuckAt = -10000;
        int stuck = -1;
    }

    private record Aim(RepairEntity machine, int part) {}

    static void register(IEventBus modBus) {
        modBus.addListener((ModelEvent.RegisterAdditional e) -> { for (String s : PIECES) e.register(model(s)); });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerBlockEntityRenderer(ModBlocks.REPAIR.get(), c -> new Machines()));
    }

    private static ModelResourceLocation model(String piece) {
        return ModelResourceLocation.standalone(Halcyon.id("block/machine_" + piece));
    }

    private static View view(RepairEntity m) {
        if (!(m.view instanceof View)) m.view = new View();
        return (View) m.view;
    }

    // ---- where the parts are
    private static float cell(int[] s) { return Math.min(Math.min(1.78f / (s[0] + 2), 1.2f / s[1]), .26f); }
    private static float tileU(int[] s, int column) { return (column - (s[0] - 1) / 2f) * cell(s); }
    private static float tileV(int[] s, int row) { return -.04f + ((s[1] - 1) / 2f - row) * cell(s); }
    private static float breakerU(int i, int many) { int row = (many + 1) / 2, in = i < row ? row : many - row; return -.29f + ((i < row ? i : i - row) - (in - 1) / 2f) * .27f; }
    private static float breakerV(int i, int many) { return i < (many + 1) / 2 ? .27f : -.31f; }
    private static float knobU(int i, int many) { return (i - (many - 1) / 2f) * .52f; }
    private static final float KNOB_V = -.42f;

    /** Which part lies there, or -1. */
    private static int part(RepairEntity m, float u, float v) {
        int[] s = m.puzzle();
        if (s.length == 0) return -1;
        switch (m.game()) {
            case PIPES -> {
                int x = Math.round(u / cell(s) + (s[0] - 1) / 2f), y = Math.round((s[1] - 1) / 2f - (v + .04f) / cell(s));
                return x < 0 || y < 0 || x >= s[0] || y >= s[1] || s[4 + s[3] + y * s[0] + x] == 0 ? -1 : y * s[0] + x;
            }
            case PRESSURE -> { return Math.hypot(u - WHEEL_U, v - WHEEL_V) < .29 ? 0 : -1; }
            case BREAKERS -> { for (int i = 0; i < s[0]; i++) if (Math.abs(u - breakerU(i, s[0])) < .12f && Math.abs(v - breakerV(i, s[0])) < .15f) return i; }
            case SIGNAL -> { for (int i = 0; i < s[0]; i++) if (Math.hypot(u - knobU(i, s[0]), v - KNOB_V) < .15) return i; }
        }
        return -1;
    }

    /** Somewhere on a machine in the world, for the checks. */
    private static Vec3 point(RepairEntity m, float u, float v) {
        Direction f = m.facing(), right = f.getCounterClockWise();
        float k = m.size();
        return m.middle().add(right.getStepX() * u * k + f.getStepX() * .13 * k, v * k, right.getStepZ() * u * k + f.getStepZ() * .13 * k);
    }

    /** The part that the player looks at from close by, with nothing in between. */
    @Nullable
    private static Aim aim() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null || mc.hitResult == null || player.isSpectator() || player.isPassenger() || !player.isAlive() || mc.hitResult.getType() == HitResult.Type.ENTITY) return null;
        Vec3 eye = player.getEyePosition(), look = player.getViewVector(1);
        double reach = player.blockInteractionRange(), free = mc.hitResult.getType() == HitResult.Type.MISS ? reach : mc.hitResult.getLocation().distanceTo(eye);
        Aim best = null;
        double nearest = 99;
        int x = player.getBlockX(), z = player.getBlockZ();
        for (int cx = x - 6 >> 4; cx <= x + 6 >> 4; cx++) for (int cz = z - 6 >> 4; cz <= z + 6 >> 4; cz++) for (var any : mc.level.getChunk(cx, cz).getBlockEntities().values()) {
            if (!(any instanceof RepairEntity m) || m.isRemoved()) continue;
            Direction f = m.facing(), right = f.getCounterClockWise();
            Vec3 to = point(m, 0, 0).subtract(eye);
            double toward = look.x * f.getStepX() + look.z * f.getStepZ(), t = toward < -.05 ? (to.x * f.getStepX() + to.z * f.getStepZ()) / toward : -1;
            if (t <= 0 || t > reach || t > free + .6 || t >= nearest) continue;
            Vec3 on = look.scale(t).subtract(to);
            int part = part(m, (float) (on.x * right.getStepX() + on.z * right.getStepZ()) / m.size(), (float) on.y / m.size());
            if (part < 0) continue;
            nearest = t;
            best = new Aim(m, part);
        }
        return best;
    }

    // ---- hands
    private static boolean down;
    @Nullable private static RepairEntity held;
    private static int dial = -1, sent;
    private static float dialAt, moved, yaw, pitch;

    private static void touch(RepairEntity m, int part, int value) {
        PacketDistributor.sendToServer(new RepairTouchPayload(m.getBlockPos(), part, value));
    }

    private static boolean works(RepairEntity m) { return m.head(RepairEntity.LIVE) == RepairEntity.WORKS && !m.finished(); }

    static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || Daylight.playing()) return;
        Aim aim = held != null ? new Aim(held, 0) : aim();
        if (aim == null) return;
        event.setCanceled(true);
        event.setSwingHand(!down);
        if (down) return; // the game asks again and again while it is held
        down = true;
        LocalPlayer player = Minecraft.getInstance().player;
        RepairEntity m = aim.machine;
        int[] s = m.puzzle();
        if (m.finished()) return;
        if (!works(m)) { touch(m, aim.part, 1); return; } // it clicks, and that is all
        switch (m.game()) {
            case PIPES -> {
                if ((s[4 + s[3] + aim.part] & Pipes.SEIZED) != 0) {
                    view(m).stuck = aim.part;
                    view(m).stuckAt = Util.getMillis();
                    m.getLevel().playLocalSound(m.getBlockPos(), SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, .8f, .6f, false);
                } else touch(m, aim.part, player.isSecondaryUseActive() ? 1 : 0);
            }
            case BREAKERS -> touch(m, aim.part, 0);
            case PRESSURE -> { held = m; touch(m, 0, 1); }
            case SIGNAL -> {
                held = m;
                dial = aim.part;
                dialAt = sent = s[1 + dial];
                moved = 0;
                yaw = player.getYRot();
                pitch = player.getXRot();
            }
        }
    }

    private static void turn(RepairEntity m, int part, float to) {
        int was = dial >= 0 ? sent : m.puzzle()[1 + part], now = Math.round(Mth.clamp(to, 0, 100)); // what the server says may be older than the hand
        if (now == was) return;
        sent = now;
        m.puzzle()[1 + part] = now; // shown at once, and the server says the same a moment later
        touch(m, part, now);
    }

    private static void letGo() {
        if (held == null) return;
        if (dial < 0) touch(held, 0, 0);
        else if (moved < 1 && works(held)) turn(held, dial, dialAt + (Minecraft.getInstance().player != null && Minecraft.getInstance().player.isSecondaryUseActive() ? -4 : 4)); // no more than a nudge
        held = null;
        dial = -1;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            held = null;
            dial = -1;
            return;
        }
        down = mc.options.keyUse.isDown();
        Aim aim = aim();
        if (held != null) {
            boolean gone = held.isRemoved() || !works(held) || mc.screen != null || !mc.player.isAlive() || mc.player.hurtTime > 0 && mc.player.hurtTime == mc.player.hurtDuration;
            if (gone) moved = 99;
            if (gone || !down || dial < 0 && (aim == null || aim.machine != held)) letGo();
        }
        if ((held != null || aim != null) && IGun.mainHandHoldGun(mc.player)) { // the same button would bring up the sights
            IClientPlayerGunOperator gun = IClientPlayerGunOperator.fromLocalPlayer(mc.player);
            if (gun.isAim()) gun.aim(false);
        }
        if (held != null && held.game() == Repairs.Game.PRESSURE && mc.level.random.nextInt(3) == 0) {
            Vec3 at = point(held, WHEEL_U + (mc.level.random.nextFloat() - .5f) * .2f, WHEEL_V + .55f);
            var steam = mc.particleEngine.createParticle(ParticleTypes.CLOUD, at.x, at.y, at.z, held.facing().getStepX() * .03, .03, held.facing().getStepZ() * .03);
            if (steam != null) steam.scale(.35f);
        }
    }

    /** While a dial is held, the mouse turns that and not the head. */
    static void onFrame(RenderFrameEvent.Pre event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (dial < 0 || held == null || player == null) return;
        float by = (Mth.wrapDegrees(player.getYRot() - yaw) - (player.getXRot() - pitch)) * .9f;
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;
        if (by == 0) return;
        moved += Math.abs(by);
        dialAt = Mth.clamp(dialAt + by, 0, 100);
        turn(held, dial, dialAt);
    }

    static void onScroll(InputEvent.MouseScrollingEvent event) {
        Aim aim = held != null && dial >= 0 ? new Aim(held, dial) : aim();
        if (aim == null || aim.machine.game() != Repairs.Game.SIGNAL || !works(aim.machine) || event.getScrollDeltaY() == 0) return;
        event.setCanceled(true);
        float to = (dial >= 0 ? dialAt : aim.machine.puzzle()[1 + aim.part]) + (float) Math.signum(event.getScrollDeltaY()) * 2;
        dialAt = Mth.clamp(to, 0, 100);
        moved = 99;
        turn(aim.machine, aim.part, to);
    }

    /** Its block is much smaller than it, and its lines would lie across it. */
    static void onHighlight(RenderHighlightEvent.Block event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockState(event.getTarget().getBlockPos()).is(ModBlocks.REPAIR_PANEL.get())) event.setCanceled(true);
    }

    // ---- for the checks
    @Nullable
    static RepairEntity nearest() {
        Minecraft mc = Minecraft.getInstance();
        RepairEntity best = null;
        for (BlockPos at : BlockPos.betweenClosed(mc.player.blockPosition().offset(-4, -2, -4), mc.player.blockPosition().offset(4, 4, 4)))
            if (mc.level.getBlockEntity(at) instanceof RepairEntity m && (best == null || m.middle().distanceToSqr(mc.player.getEyePosition()) < best.middle().distanceToSqr(mc.player.getEyePosition()))) best = m;
        return best;
    }

    static boolean wrong(RepairEntity m) { return Util.getMillis() - m.wrongAt < 2000; }

    /** Whether the checks hold the key. */
    static boolean pressed;

    /** Looks at the part that the hint names and uses it with the real key, the way a person would. */
    static void work(RepairEntity m, @Nullable int[] hint) {
        Minecraft mc = Minecraft.getInstance();
        KeyMapping use = mc.options.keyUse;
        int[] s = m.puzzle();
        if (s.length == 0 || !works(m)) { use.setDown(pressed = false); return; }
        switch (m.game()) {
            case PRESSURE -> { // looks a little ahead
                look(point(m, WHEEL_U, WHEEL_V + .2f));
                use.setDown(pressed = !wrong(m) && !(down && held == null) && s[0] + (s[0] - m.was[0]) * 9 < (s[1] + s[2]) / 2f);
            }
            case PIPES -> { if (hint != null) press(point(m, tileU(s, hint[0] % s[0]), tileV(s, hint[0] / s[0])), use); }
            case BREAKERS -> { if (hint != null) press(point(m, breakerU(hint[0], s[0]), breakerV(hint[0], s[0])), use); }
            case SIGNAL -> {
                if (hint == null || dial >= 0 && dial != hint[0]) use.setDown(pressed = false);
                else if (dial < 0 && down) use.setDown(pressed = false); // lost hold of it, so press again
                else if (dial < 0) { look(point(m, knobU(hint[0], s[0]), KNOB_V)); use.setDown(pressed = true); }
                else mc.player.setYRot(yaw + Mth.clamp((hint[1] - dialAt) / .9f, -12, 12));
            }
        }
    }

    /** One of the parts in turn, right or not. */
    static void poke(RepairEntity m, int part) {
        int[] s = m.puzzle();
        if (s.length > 0) press(switch (m.game()) {
            case PIPES -> point(m, tileU(s, part % s[0]), tileV(s, part / s[0]));
            case BREAKERS -> point(m, breakerU(part, s[0]), breakerV(part, s[0]));
            case SIGNAL -> point(m, knobU(part, s[0]), KNOB_V);
            case PRESSURE -> point(m, WHEEL_U, WHEEL_V);
        }, Minecraft.getInstance().options.keyUse);
    }

    private static void look(Vec3 at) {
        LocalPlayer player = Minecraft.getInstance().player;
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at);
    }

    private static void press(Vec3 at, KeyMapping use) {
        look(at);
        KeyMapping.click(use.getKey());
    }

    // ---- eyes
    @Override
    public void render(RepairEntity m, float partial, PoseStack pose, MultiBufferSource buffers, int packedLight, int overlay) {
        long t = Util.getMillis();
        View w = view(m);
        float dt = Math.min(.1f, (t - w.frame) / 1000f), since = (t - m.wrongAt) / 1000f, k = m.size();
        w.frame = t;
        int[] s = m.puzzle();
        boolean on = m.head(RepairEntity.LIVE) != RepairEntity.DEAD && s.length > 0;
        int light = LevelRenderer.getLightColor(m.getLevel(), m.getBlockPos());
        if (on) light = LightTexture.pack(Math.max(LightTexture.block(light), 11), LightTexture.sky(light)); // its own lamps
        Aim aim = held == m ? new Aim(m, Math.max(dial, 0)) : aim();
        int over = aim != null && aim.machine == m && !m.finished() ? aim.part : -1;
        Pen pen = new Pen(pose, buffers, light, new ArrayList<>(), new ArrayList<>());
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - m.facing().toYRot()));
        pose.translate(0, .5 + (k == 1 ? .12 : 0), .5);
        pose.scale(k, k, k);
        if (since < .45f) pose.translate(Mth.sin(t * .09f) * .012f * (1 - since / .45f), Mth.cos(t * .073f) * .012f * (1 - since / .45f), 0);
        pose.translate(-.5, -.5, -1);
        pen.piece(m.game().getSerializedName(), 0, 0, 0, 0, 1, 1, light);
        boolean done = m.finished();
        pen.lamp(.55f, .655f, -.045f, 1.1f, done ? GREEN : m.head(RepairEntity.LIVE) == RepairEntity.WANTS ? AMBER : RED, on ? 1 : 0);
        for (int i = 0; i < m.head(RepairEntity.LAMPS); i++) pen.lamp((i - (m.head(RepairEntity.LAMPS) - 1) / 2f) * .11f, .655f, -.045f, .9f, i < m.head(RepairEntity.LIT) ? GREEN : AMBER, i < m.head(RepairEntity.LIT) && on ? 1 : 0);
        if (m.head(RepairEntity.NUMBER) > 0) pen.write(String.valueOf(m.head(RepairEntity.NUMBER)), .25f, .655f, .889f, .0150f, BONE, light);
        if (s.length > 0) switch (m.game()) {
            case PIPES -> pipes(pen, m, w, over, dt, t, light);
            case PRESSURE -> pressure(pen, m, w, over, dt, t, light, on);
            case BREAKERS -> breakers(pen, m, w, over, dt, t, light, on);
            case SIGNAL -> signal(pen, m, over, t, light, on);
        }
        pose.popPose();
        pen.shine();
    }

    private static void pipes(Pen pen, RepairEntity m, View view, int over, float dt, long t, int light) {
        int[] s = m.puzzle(), tiles = Arrays.copyOfRange(s, 4 + s[3], s.length), far = Pipes.flow(s[0], s[1], s[2], tiles);
        int w = s[0];
        float c = cell(s);
        if (view.seen.length == tiles.length) for (int i = 0; i < tiles.length; i++) {
            int a = view.seen[i] & 15, b = tiles[i] & 15;
            if (a != b) view.turned[i] = Pipes.turn(a) == b ? -90 : 90;
        }
        view.seen = tiles;
        float[] before = view.wet.clone();
        for (int i = 0; i < tiles.length; i++) { // it takes a moment to get there
            boolean fed = far[i] == 0;
            if (far[i] > 0) for (int d = 0; d < 4; d++) { int n = Pipes.next(w, s[1], i, d); fed |= n >= 0 && far[n] == far[i] - 1 && (tiles[i] >> d & 1) != 0 && before[n] > .6f; }
            view.wet[i] = Mth.clamp(view.wet[i] + (fed ? 14 : -7) * dt, 0, 1);
            view.turned[i] *= (float) Math.exp(-dt * 16);
        }
        pipe(pen, 10, false, tileU(s, -1), tileV(s, s[2]), c, 0, 1, SHADE, light);
        for (int i = 0; i < tiles.length; i++) {
            if (tiles[i] == 0) continue;
            boolean rust = (tiles[i] & Pipes.SEIZED) != 0;
            float shake = i == view.stuck && t - view.stuckAt < 300 ? Mth.sin(t * .08f) * 4 * (1 - (t - view.stuckAt) / 300f) : 0;
            pipe(pen, tiles[i] & 15, rust, tileU(s, i % w), tileV(s, i / w), c, view.turned[i] + shake, view.wet[i] * (.86f + .14f * Mth.sin(t * .006f - far[i])), i == over ? 1 : SHADE, i == over ? brighter(light) : light);
        }
        for (int o = 0; o < s[3]; o++) {
            int row = s[4 + o], end = row * w + w - 1;
            boolean on = view.wet[end] > .6f && (tiles[end] & 2) != 0;
            pipe(pen, 10, false, tileU(s, w), tileV(s, row), c, 0, on ? 1 : 0, SHADE, light);
            pen.lamp(tileU(s, w), tileV(s, row), -.14f * c / .25f, 1.2f, on ? WATER : RED, on ? 1 : .6f + .25f * Mth.sin(t * .005f));
        }
    }

    /** What is open to which sides, as a piece and how often that has to be turned. */
    private static void pipe(Pen pen, int mask, boolean rust, float u, float v, float c, float turn, float wet, float shade, int light) {
        String[] names = {"i", "l", "t", "x"};
        int[] masks = {5, 3, 7, 15};
        for (int n = 0; n < 4; n++) for (int r = 0, now = masks[n]; r < 4; r++, now = Pipes.turn(now)) if (now == mask) {
            String name = "pipe_" + names[n] + (rust ? "_rust" : "");
            pen.piece(name, u, v, 0, r * 90 + turn, c / .25f, shade, light);
            pen.piece(name + "_w", u, v, 0, r * 90 + turn, c / .25f, Mth.lerp(wet, .05f, 1), wet > .05f ? LightTexture.FULL_BRIGHT : light);
            return;
        }
    }

    private static void pressure(Pen pen, RepairEntity m, View view, int over, float dt, long t, int light, boolean on) {
        int[] s = m.puzzle();
        float along = Mth.clamp((t - m.arrived) / 50f, 0, 1), p = Mth.lerp(along, m.was[0], s[0]) / 1000f, lo = Mth.lerp(along, m.was[1], s[1]) / 1000f, hi = Mth.lerp(along, m.was[2], s[2]) / 1000f, full = Mth.lerp(along, m.was[3], s[3]) / 1000f;
        boolean inside = p >= lo && p <= hi, turning = s[4] != 0;
        if (on) pen.arc(GAUGE_U, GAUGE_V, .870f, .22f, .275f, -135 + 270 * lo, -135 + 270 * hi, inside ? 0x20C890 : 0x128060, .75f);
        pen.piece("needle", GAUGE_U, GAUGE_V, 0, -135 + 270 * p + (p > .85f ? Mth.sin(t * .08f) * 1.5f : 0), 1, 1, light);
        view.wheel += (turning ? 170 : p > .02f && !m.finished() ? -110 : 0) * dt;
        pen.piece("wheel", WHEEL_U, WHEEL_V, 0, view.wheel, 1, over >= 0 ? 1 : SHADE, over >= 0 ? brighter(light) : light);
        float top = Mth.lerp(full, -.555f, .455f);
        if (full > .001f) {
            pen.box(.765f, -.555f, .835f, top, .912f, 0x1E8C76, .95f);
            pen.box(.775f, -.555f, .795f, top, .911f, WATER, .6f);
            pen.box(.765f, top - .012f, .835f, top, .910f, 0xB8FFF0, .9f);
        }
        if (on) pen.lamp(.80f, .535f, -.01f, .8f, p > .85f ? RED : inside ? GREEN : AMBER, p > .85f ? (t / 120 % 2 == 0 ? 1 : .15f) : inside ? 1 : .35f);
    }

    private static void breakers(Pen pen, RepairEntity m, View view, int over, float dt, long t, int light, boolean live) {
        int[] s = m.puzzle();
        for (int i = 0; i < s[0]; i++) {
            float u = breakerU(i, s[0]), v = breakerV(i, s[0]), to = (s[3] >> i & 1) != 0 ? 1 : 0;
            view.thrown[i] += (to - view.thrown[i]) * (1 - (float) Math.exp(-dt * 30));
            float shade = i == over ? 1 : SHADE;
            int lit = i == over ? brighter(light) : light;
            pen.piece("breaker", u, v, 0, 0, 1, shade, lit);
            pen.lever("breaker_t", u, v, Mth.lerp(view.thrown[i], -30, 30), .895f, shade, lit);
            pen.write(String.valueOf(s[4 + i]), u, v - .170f, .921f, .0090f, to > 0 ? AMBER : BONE, to > 0 && live ? LightTexture.FULL_BRIGHT : light);
        }
        boolean trip = t - m.wrongAt < 900, blink = t / 110 % 2 == 0;
        if (live) {
            if (!trip || blink) pen.write(trip ? "---" : String.valueOf(s[2]), .62f, .31f, .890f, .0155f, m.finished() ? GREEN : trip ? RED : AMBER, LightTexture.FULL_BRIGHT);
            pen.write(String.valueOf(s[1]), .62f, -.03f, .890f, .0155f, m.finished() ? GREEN : RED, LightTexture.FULL_BRIGHT);
        }
        view.main += ((trip ? 1 : 0) - view.main) * (1 - (float) Math.exp(-dt * 25));
        pen.piece("main", .62f, -.40f, -.02f, 0, 1, SHADE, light);
        pen.lever("main_t", .62f, -.40f, Mth.lerp(view.main, 28, -28), .85f, 1, light);
    }

    private static void signal(Pen pen, RepairEntity m, int over, long t, int light, boolean on) {
        int[] s = m.puzzle();
        boolean near = s[7] > 0 || m.finished();
        float go = t * .0011f, noise = .5f + m.head(RepairEntity.HARD) * .7f;
        if (m.head(RepairEntity.LIVE) == RepairEntity.WANTS) {
            if (t / 600 % 3 != 0) pen.write("NO SAMPLE", 0, .30f, .920f, .013f, AMBER, LightTexture.FULL_BRIGHT);
            trace(pen, 0, 0, 0, go, 3, t, GREEN, .5f, .006f, .922f);
        } else if (on) {
            trace(pen, s[4], s[5], s[6], go, noise, t, AMBER, .22f, .020f, .9235f);
            trace(pen, s[4], s[5], s[6], go, noise, t, AMBER, .75f, .007f, .923f);
            trace(pen, s[1], s[2], s[3], go, .3f, t + 77, near ? 0xC8FFE0 : GREEN, .25f, .020f, .9225f);
            trace(pen, s[1], s[2], s[3], go, .3f, t + 77, near ? 0xE8FFF4 : GREEN, .95f, .007f, .922f);
            float full = m.finished() ? 1 : s[7] / 100f;
            if (full > 0) pen.box(-.395f, -.21f, -.395f + .79f * full, -.19f, .919f, GREEN, .95f);
        }
        for (int i = 0; i < s[0]; i++) {
            float u = knobU(i, s[0]), at = held == m && dial == i ? dialAt : s[1 + i];
            pen.piece("plate", u, KNOB_V, 0, 0, 1, 1, light);
            pen.piece("knob", u, KNOB_V, 0, -135 + at * 2.7f, 1, i == over ? 1 : SHADE, i == over ? brighter(light) : light);
        }
    }

    /** One trace on the scope. The dials are how often it swings, how far, and where it starts. */
    private static void trace(Pen pen, int often, int far, int start, float go, float noise, long t, int rgb, float alpha, float thick, float z) {
        float waves = 1.5f + often * .05f, high = far == 0 && often == 0 ? 0 : .03f + far * .0021f, from = start * .01f * Mth.TWO_PI;
        java.util.Random r = new java.util.Random(t / 60);
        List<Pen.Corner> to = pen.beams;
        float px = 0, py = 0;
        for (int i = 0; i <= 160; i++) {
            float x = -.81f + i * 1.62f / 160, y = .22f - high * Mth.sin(i / 160f * waves * Mth.TWO_PI + from + go) + (r.nextFloat() - .5f) * noise * .008f;
            if (i > 0) {
                float dx = x - px, dy = y - py, l = (float) Math.sqrt(dx * dx + dy * dy), nx = -dy / l * thick / 2, ny = dx / l * thick / 2;
                pen.corner(to, px + nx, py + ny, z, 0, 0, rgb, alpha); pen.corner(to, x + nx, y + ny, z, 0, 1, rgb, alpha); pen.corner(to, x - nx, y - ny, z, 1, 1, rgb, alpha); pen.corner(to, px - nx, py - ny, z, 1, 0, rgb, alpha);
            }
            px = x;
            py = y;
        }
    }

    private static int brighter(int light) { return LightTexture.pack(Math.min(15, LightTexture.block(light) + 3), LightTexture.sky(light)); }

    /** Draws in the space of the pieces, which face north with the wall behind them at z 1. z says how far from the front of the block something is. */
    record Pen(PoseStack pose, MultiBufferSource buffers, int light, List<Corner> beams, List<Corner> halos) {
        private record Corner(Vector3f at, float u, float v, int color) {}
        private static final RandomSource RANDOM = RandomSource.create();

        void piece(String name, float u, float v, float z, float turn, float size, float shade, int light) { piece(name, u, v, z, turn, size, shade, shade, shade, light); }

        void piece(String name, float u, float v, float z, float turn, float size, float r, float g, float b, int light) {
            pose.pushPose();
            pose.translate(.5 - u, .5 + v, .94 + z);
            if (turn != 0) pose.mulPose(Axis.ZP.rotationDegrees(turn)); // clockwise for whoever looks at it
            pose.scale(size, size, size);
            pose.translate(-.5, -.5, -.94);
            quads(name, r, g, b, light);
            pose.popPose();
        }

        /** Up or down about a pin behind it. */
        void lever(String name, float u, float v, float degrees, float pin, float shade, int light) {
            pose.pushPose();
            pose.translate(-u, .5 + v, pin);
            pose.mulPose(Axis.XP.rotationDegrees(degrees));
            pose.translate(0, -.5, -pin);
            quads(name, shade, shade, shade, light);
            pose.popPose();
        }

        void quads(String name, float r, float g, float b, int light) { quads(Sheets.cutoutBlockSheet(), name, r, g, b, light); }

        /** One of glass. */
        void see(String name, int light) { quads(Sheets.translucentCullBlockSheet(), name, 1, 1, 1, light); }

        private void quads(RenderType sheet, String name, float r, float g, float b, int light) {
            VertexConsumer to = buffers.getBuffer(sheet);
            var model = Minecraft.getInstance().getModelManager().getModel(model(name));
            for (Direction side : new Direction[] {null, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN}) {
                List<BakedQuad> all = model.getQuads(null, side, RANDOM, ModelData.EMPTY, null);
                for (BakedQuad quad : all) to.putBulkData(pose.last(), quad, r, g, b, 1, light, OverlayTexture.NO_OVERLAY, true);
            }
        }

        void lamp(float u, float v, float z, float size, int rgb, float how) {
            piece("lamp", u, v, z, 0, size, SHADE, light);
            float k = .16f + .84f * how;
            piece("lamp_g", u, v, z, 0, size, (rgb >> 16 & 255) / 255f * k, (rgb >> 8 & 255) / 255f * k, (rgb & 255) / 255f * k, how > .1f ? LightTexture.FULL_BRIGHT : light);
            if (how <= .05f) return;
            List<Corner> to = halos;
            float r = .10f * size, at = .888f + z;
            corner(to, u - r, v + r, at, 0, 0, rgb, how * .6f); corner(to, u - r, v - r, at, 0, 1, rgb, how * .6f); corner(to, u + r, v - r, at, 1, 1, rgb, how * .6f); corner(to, u + r, v + r, at, 1, 0, rgb, how * .6f);
        }

        void corner(List<Corner> to, float u, float v, float z, float tu, float tv, int rgb, float alpha) {
            to.add(new Corner(pose.last().pose().transformPosition(.5f - u, .5f + v, z, new Vector3f()), tu, tv, rgb | (int) (Mth.clamp(alpha, 0, 1) * 255) << 24));
        }

        /** What shines hides nothing behind it, so all of that comes when the rest of the machine is there. */
        void shine() {
            if (buffers instanceof MultiBufferSource.BufferSource now) now.endBatch(Sheets.cutoutBlockSheet());
            for (int i = 0; i < 2; i++) {
                List<Corner> all = i == 0 ? beams : halos;
                if (all.isEmpty()) continue;
                VertexConsumer to = buffers.getBuffer(i == 0 ? LIGHT : HALO);
                for (Corner c : all) to.addVertex(c.at.x, c.at.y, c.at.z).setColor(c.color).setUv(c.u, c.v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
                if (buffers instanceof MultiBufferSource.BufferSource now) now.endBatch(i == 0 ? LIGHT : HALO);
            }
        }

        void box(float u0, float v0, float u1, float v1, float z, int rgb, float alpha) {
            List<Corner> to = beams;
            corner(to, u0, v1, z, 0, 0, rgb, alpha); corner(to, u0, v0, z, 0, 1, rgb, alpha); corner(to, u1, v0, z, 1, 1, rgb, alpha); corner(to, u1, v1, z, 1, 0, rgb, alpha);
        }

        /** Part of a ring, in degrees clockwise from the top. */
        void arc(float u, float v, float z, float r0, float r1, float from, float to, int rgb, float alpha) {
            List<Corner> out = beams;
            int n = 24;
            for (int i = 0; i < n; i++) {
                float a = (float) Math.toRadians(Mth.lerp(i / (float) n, from, to)), b = (float) Math.toRadians(Mth.lerp((i + 1) / (float) n, from, to));
                corner(out, u + r0 * Mth.sin(a), v + r0 * Mth.cos(a), z, 0, 0, rgb, alpha); corner(out, u + r1 * Mth.sin(a), v + r1 * Mth.cos(a), z, 0, 1, rgb, alpha);
                corner(out, u + r1 * Mth.sin(b), v + r1 * Mth.cos(b), z, 1, 1, rgb, alpha); corner(out, u + r0 * Mth.sin(b), v + r0 * Mth.cos(b), z, 1, 0, rgb, alpha);
            }
        }

        void write(String s, float u, float v, float z, float size, int rgb, int light) {
            Font font = Minecraft.getInstance().font;
            Component c = PromptHud.text(s);
            pose.pushPose();
            pose.translate(.5 - u, .5 + v, z);
            pose.scale(-size, -size, size);
            font.drawInBatch(c, -font.width(c) / 2f, -2.1f, rgb | 0xFF000000, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
            pose.popPose();
        }
    }

    @Override
    public AABB getRenderBoundingBox(RepairEntity m) { return AABB.ofSize(m.middle(), 2.4, 2, 2.4); }

    @Override
    public int getViewDistance() { return 48; }
}
