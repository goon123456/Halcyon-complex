package com.halcyon.client;

import com.halcyon.deco.Lamp;
import com.halcyon.deco.SlidingDoor;
import com.halcyon.deco.SpecimenTank;
import com.halcyon.deco.Terminal;
import com.halcyon.entity.Flare;
import com.halcyon.item.FlareItem;
import com.halcyon.item.FlashlightItem;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModBlocks;
import com.mojang.blaze3d.systems.RenderSystem;
import com.tacz.guns.api.event.common.GunFireEvent;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.attachment.AttachmentType;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryUtil;

/**
 * Lights that move: what people hold, drop and burn with, gunfire, explosions, and the Annex's alarms and screens.
 * Every frame the strongest go to the graphics card, with a small map of the walls around the camera, and
 * shaders/include/lights.glsl lights each pixel by them. They are only seen: creatures spawn and hunt as before.
 */
public final class Lights {
    private static final int MOST = 16, W = 48, H = 40, HEAD = 64 + 16 + 16 + MOST * 48, SIZE = HEAD + W * H * W / 8;
    private static final float[] FIRE = {1, 0.62f, 0.30f}, SOUL = {0.30f, 0.82f, 1}, FLARE = {1, 0.065f, 0.03f}, RED = {1, 0.07f, 0.04f}, GREEN = {0.25f, 1, 0.40f}, WHITE = {0.84f, 0.95f, 1}, LAVA = {1, 0.42f, 0.12f}, TEAL = {0.22f, 0.95f, 0.85f}, AMBER = {1, 0.40f, 0.05f}, VIOLET = {0.75f, 0.35f, 1}, BILE = {0.55f, 1, 0.12f}, SAC = {1, 0.72f, 0.34f}, GUN = {1, 0.74f, 0.42f}, LAMP = {1, 0.93f, 0.78f};

    private record Light(Vec3 at, float reach, float r, float g, float b, float size, Vec3 beam, float width, float score) {}
    /** A light that is over at once. It is always drawn once, however slow the game runs. */
    private static final class Flash {
        final Vec3 at; final float reach, power; final float[] colour; final int millis; long since = -1;
        Flash(Vec3 at, float reach, float power, float[] colour, int millis) { this.at = at; this.reach = reach; this.power = power; this.colour = colour; this.millis = millis; }
    }
    private record Glow(BlockPos at, BlockState state) {}

    private static final Queue<Flash> FLASHES = new ConcurrentLinkedQueue<>(); // guns are fired from a thread of their own
    private static final List<Light> found = new ArrayList<>();
    private static List<Glow> glows = List.of();
    private static final int[] walls = new int[W * H * W / 32];
    private static int gx, gy, gz, buffer, age, count, drawn, frame;
    private static boolean mapped, dirty;
    private static long scanned;
    private static ByteBuffer bytes;

    private Lights() {}

    /** The block has to be there before the first shader that names it is used, even with no lights in it. */
    static void init() {
        if (buffer != 0) return;
        bytes = MemoryUtil.memCalloc(SIZE);
        buffer = GL15.glGenBuffers();
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, buffer);
        GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, bytes, GL15.GL_DYNAMIC_DRAW);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
        GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, 0, buffer);
    }

    // ---- what the walls are

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !on()) {
            mapped = false;
            glows = List.of();
            FLASHES.clear();
            return;
        }
        if (++age % 3 != 0) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        boolean moved = Math.abs(eye.x - gx - W / 2.0) > 3 || Math.abs(eye.y - gy - H / 2.0) > 3 || Math.abs(eye.z - gz - W / 2.0) > 3;
        if (!mapped || moved || of != mc.level || blocks != Changes.blocks() || racing != Daylight.racing() || age % 120 == 0) map(mc.level, eye);
    }

    /** What it was when the map was made. */
    private static ClientLevel of;
    private static int blocks;
    private static boolean racing;

    private static boolean on() {
        return ClientConfig.SPEC.isLoaded() && ClientConfig.LIGHTS.get();
    }

    private static boolean stops(BlockState state) {
        if (state.getBlock() instanceof SlidingDoor door) return door.kind != SlidingDoor.Kind.CELL && !state.getValue(SlidingDoor.OPEN);
        if (state.getBlock() instanceof DoorBlock) return !state.getValue(DoorBlock.OPEN);
        return state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private static boolean glowing(BlockState state) {
        return state.getBlock() instanceof Terminal && state.getValue(Terminal.SCREEN) != Terminal.Screen.DARK || !Daylight.racing() && (state.getBlock() instanceof SpecimenTank || state.is(ModBlocks.LAB_MONITOR.get())) || shutter(state) || state.is(ModBlocks.KLAXON.get()) && state.getValue(com.halcyon.deco.Klaxon.LIT) || state.is(ModBlocks.ALARM_LIGHT.get()) && !state.getValue(Lamp.POWERED) && !state.getValue(Lamp.DEAD);
    }

    /** The red lamp over one that has come down. */
    private static boolean shutter(BlockState state) {
        return state.is(ModBlocks.SHUTTER.get()) && state.getValue(com.halcyon.deco.Shutter.HEAD) == com.halcyon.deco.Shutter.Head.LAMP;
    }

    private static void map(ClientLevel level, Vec3 eye) {
        long start = System.nanoTime();
        of = level;
        blocks = Changes.blocks();
        racing = Daylight.racing();
        int x0 = Mth.floor(eye.x) - W / 2, y0 = Mth.floor(eye.y) - H / 2, z0 = Mth.floor(eye.z) - W / 2;
        int[] next = new int[walls.length];
        List<Glow> seen = new ArrayList<>();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int cx = x0 >> 4; cx <= x0 + W - 1 >> 4; cx++) for (int cz = z0 >> 4; cz <= z0 + W - 1 >> 4; cz++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            for (int cy = y0 >> 4; cy <= y0 + H - 1 >> 4; cy++) {
                int index = level.getSectionIndexFromSectionY(cy);
                if (index < 0 || index >= level.getSectionsCount()) continue;
                LevelChunkSection section = chunk.getSection(index);
                if (section.hasOnlyAir()) continue;
                for (int y = Math.max(y0, cy << 4); y <= Math.min(y0 + H - 1, (cy << 4) + 15); y++)
                    for (int z = Math.max(z0, cz << 4); z <= Math.min(z0 + W - 1, (cz << 4) + 15); z++)
                        for (int x = Math.max(x0, cx << 4); x <= Math.min(x0 + W - 1, (cx << 4) + 15); x++) {
                            BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                            if (state.isAir()) continue;
                            if (stops(state)) {
                                int i = x - x0 + W * (z - z0 + W * (y - y0));
                                next[i >> 5] |= 1 << (i & 31);
                            } else if (glowing(state)) seen.add(new Glow(at.set(x, y, z).immutable(), state));
                        }
            }
        }
        System.arraycopy(next, 0, walls, 0, next.length);
        gx = x0; gy = y0; gz = z0;
        glows = seen;
        mapped = dirty = true;
        scanned = System.nanoTime() - start;
    }

    private static boolean wall(Vec3 p) {
        int x = Mth.floor(p.x) - gx, y = Mth.floor(p.y) - gy, z = Mth.floor(p.z) - gz;
        if (!mapped || x < 0 || y < 0 || z < 0 || x >= W || y >= H || z >= W) return false;
        int i = x + W * (z + W * y);
        return (walls[i >> 5] >>> (i & 31) & 1) != 0;
    }

    // ---- what flashes

    public static void onFire(GunFireEvent event) {
        if (event.getLogicalSide() != LogicalSide.CLIENT) return;
        LivingEntity by = event.getShooter();
        ItemStack stack = event.getGunItemStack();
        IGun gun = IGun.getIGunOrNull(stack);
        boolean quiet = gun != null && (gun.getAttachmentId(stack, AttachmentType.MUZZLE).getPath().contains("silencer") || gun.getBuiltInAttachmentId(stack, AttachmentType.MUZZLE).getPath().contains("silencer"));
        Vec3 look = by.getViewVector(1), side = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 eye = by.getEyePosition(), at = eye.add(look.scale(1.1)).add(side.scale(0.18)).add(0, -0.14, 0);
        FLASHES.add(new Flash(wall(at) ? eye.add(look.scale(0.2)) : at, quiet ? 5 : 19, quiet ? 0.35f : 2.6f, GUN, quiet ? 40 : 75));
    }

    static void onSound(PlaySoundEvent event) {
        var sound = event.getSound();
        if (sound == null || !sound.getLocation().getPath().contains("generic.explode")) return;
        FLASHES.add(new Flash(new Vec3(sound.getX(), sound.getY() + 0.4, sound.getZ()), 28, 3.4f, FIRE, 420));
    }

    // ---- what glows

    private static float[] colour(BlockState state) {
        Block block = state.getBlock();
        String name = block.getDescriptionId();
        if (name.contains("soul")) return SOUL;
        if (block instanceof RedstoneTorchBlock || shutter(state) || state.is(ModBlocks.ALARM_LIGHT.get())) return RED;
        if (state.is(Blocks.LAVA) || state.is(Blocks.MAGMA_BLOCK) || state.is(ModBlocks.SLAG.get())) return LAVA;
        if (block instanceof Lamp || state.is(Blocks.SEA_LANTERN) || state.is(Blocks.END_ROD) || state.is(Blocks.BEACON) || state.is(Blocks.CONDUIT)) return WHITE;
        if (block instanceof SpecimenTank || block instanceof Terminal || state.is(Blocks.SEA_PICKLE) || state.is(Blocks.GLOW_LICHEN)) return TEAL;
        if (state.is(Blocks.VERDANT_FROGLIGHT)) return GREEN;
        if (state.is(Blocks.CRYING_OBSIDIAN) || state.is(Blocks.PEARLESCENT_FROGLIGHT) || state.is(Blocks.RESPAWN_ANCHOR)) return VIOLET;
        return FIRE;
    }

    private static boolean burns(Block block) {
        return block instanceof BaseTorchBlock && !(block instanceof RedstoneTorchBlock) || block instanceof CampfireBlock || block instanceof BaseFireBlock;
    }

    /** An item in a hand or on the ground. False if it gives no light, or water has put it out. */
    private static boolean item(ItemStack stack, Entity by, Vec3 at, boolean wet, float now) {
        if (stack.isEmpty()) return false;
        float level = 0;
        float[] colour = FIRE;
        boolean fire = false;
        if (stack.getItem() instanceof BlockItem item) {
            BlockState state = item.getBlock().defaultBlockState();
            level = state.getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            colour = colour(state);
            fire = burns(item.getBlock());
        } else if (stack.is(Items.LAVA_BUCKET)) { level = 14; colour = LAVA; }
        else if (stack.is(Items.BLAZE_ROD) || stack.is(Items.BLAZE_POWDER) || stack.is(Items.FIRE_CHARGE)) level = 8;
        else if (stack.is(Items.GLOWSTONE_DUST)) level = 7;
        else if (stack.is(Items.NETHER_STAR)) { level = 9; colour = WHITE; }
        else if (stack.is(Items.GLOW_INK_SAC)) { level = 6; colour = TEAL; }
        if (level < 1 || fire && wet) return false;
        float power = 0.5f + level / 12f;
        if (fire) { // a flame is never still, and neither are the shadows
            float t = now + by.getId() * 7.3f;
            power *= 1 + 0.07f * Mth.sin(t * 0.61f) + 0.05f * Mth.sin(t * 1.43f + 1) + 0.04f * Mth.sin(t * 2.9f);
            at = at.add(0.025 * Mth.sin(t * 0.9f), 0.02 * Mth.sin(t * 1.7f), 0.025 * Mth.sin(t * 1.2f + 2));
        }
        add(at, 2 + level * 0.92f, power, colour, fire ? 0.11f : 0.07f);
        return true;
    }

    private static void add(Vec3 at, float reach, float power, float[] colour, float size) {
        add(at, reach, power, colour, size, null, -2);
    }

    private static void add(Vec3 at, float reach, float power, float[] colour, float size, Vec3 beam, float width) {
        double away = Math.sqrt(at.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()));
        float edge = Mth.clamp((44 - (float) away) / 8, 0, 1); // the fog has it by then
        if (edge <= 0 || power <= 0) return;
        found.add(new Light(at, reach, colour[0] * power * edge, colour[1] * power * edge, colour[2] * power * edge, size, beam, width, power * reach / (4 + Math.max(0, (float) away - reach * 0.5f))));
    }

    /** Burning metal: strong, red and never still. The shadows it throws jump with it. */
    private static void flare(Vec3 at, long end, int seed, float now, float partial) {
        float strength = Flares.strength(end, seed, partial), t = now + seed * 7.3f;
        add(at.add(0.035 * Mth.sin(t * 1.3f), 0.025 * Mth.sin(t * 2.3f), 0.035 * Mth.sin(t * 1.7f + 2)), 44, 7.5f * strength, FLARE, 0.09f);
    }

    /** From the hand that holds it, or from the chest if it is only carried. It is aimed at what they look at, some way ahead. */
    private static void flashlight(Player who, boolean own, Vec3 camera, float partial) {
        Vec3 eye = own ? camera : who.getEyePosition(partial), look = own ? new Vec3(Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector()) : who.getViewVector(partial);
        float yaw = who.getViewYRot(partial) * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        boolean main = FlashlightItem.lit(who.getMainHandItem()), off = !main && FlashlightItem.lit(who.getOffhandItem());
        double side = (main ? 0.24 : off ? -0.24 : -0.10) * (who.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1);
        boolean flat = who.getPose() == net.minecraft.world.entity.Pose.SWIMMING;
        Vec3 at = eye.add(right.scale(side)).add(0, flat ? -0.10 : main || off ? -0.20 : -0.28, 0).add(look.scale(main || off ? 0.35 : 0.12));
        if (wall(at)) at = eye;
        beam(at, eye.add(look.scale(11)).subtract(at).normalize());
    }

    private static void beam(Vec3 at, Vec3 way) {
        add(at, 38, 6.5f, LAMP, 0.03f, way, 0.915f);
        add(at, 17, 1.0f, LAMP, 0.03f, way, 0.58f); // what spills past the edge of the reflector
    }

    private static void collect(Minecraft mc, Vec3 camera, float partial) {
        found.clear();
        float now = (mc.level.getGameTime() % 24000) + partial;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.distanceToSqr(camera) > 48 * 48 || e.isSpectator()) continue;
            Vec3 feet = e.getPosition(partial), middle = feet.add(0, e.getBbHeight() * 0.5, 0);
            if (e instanceof LivingEntity body) {
                boolean own = e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
                Vec3 eye = own ? camera : e.getEyePosition(partial);
                float yaw = (own ? body.getViewYRot(partial) : Mth.rotLerp(partial, body.yBodyRotO, body.yBodyRot)) * Mth.DEG_TO_RAD;
                Vec3 ahead = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), right = new Vec3(-ahead.z, 0, ahead.x);
                boolean wet = e.isEyeInFluid(FluidTags.WATER);
                double hand = body.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 0.36 : -0.36, low = own ? -0.22 : -0.5;
                for (int i = 0; i < 2; i++) {
                    ItemStack stack = i == 0 ? body.getMainHandItem() : body.getOffhandItem();
                    if (stack.isEmpty()) continue;
                    if (FlareItem.lit(stack)) {
                        Vec3 at = Flares.held(body, i == 0, own, eye, partial);
                        flare(wall(at) ? eye : at, FlareItem.end(stack), 0, now, partial);
                        continue;
                    }
                    Vec3 at = eye.add(ahead.scale(0.45)).add(right.scale(i == 0 ? hand : -hand)).add(0, low, 0);
                    if (wall(at)) at = eye;
                    item(stack, e, at, wet, now);
                }
            }
            if (e instanceof com.halcyon.entity.Airdrop drop && AirdropRenderer.lamp(drop, partial) > 0) add(AirdropRenderer.lampAt(drop, partial).add(0, 0.2, 0), 13, 1.6f * AirdropRenderer.lamp(drop, partial), RED, 0.08f);
            if (e instanceof com.halcyon.entity.Fathom fathom && fathom.lamp() > 0) { // a diver's lamp, to all appearances
                float t = now + e.getId() * 5.1f;
                add(fathom.lampAt(partial), 11, fathom.lamp() * (0.95f + 0.05f * Mth.sin(t * 0.8f)), LAMP, 0.16f);
            }
            if (e instanceof Player diver && diver.isEyeInFluid(FluidTags.WATER) && com.halcyon.dive.Diving.suited(diver)) { // the lamp on the helmet comes on under water
                boolean own = e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
                Vec3 way = diver.getViewVector(partial);
                int air = own ? com.halcyon.dive.AirTankItem.air(com.halcyon.dive.Diving.tank(diver)) : com.halcyon.dive.AirTankItem.FULL; // nothing on the screen says how much air is left: the lamp does
                boolean last = air < 30 * 20, blink = last && (int) now / 5 % 2 == 0;
                add((own ? camera : diver.getEyePosition(partial)).add(0, 0.22, 0).add(way.scale(own ? 0.1 : 0.3)), 22, air == 0 ? 0.7f : blink ? 0.9f : 2.6f, last ? RED : air <= com.halcyon.dive.AirTankItem.LOW ? FIRE : WHITE, 0.03f, way, 0.86f);
            }
            if (e instanceof Player p && p.getData(ModAttachments.SHINING) && (e == mc.getCameraEntity() || !com.halcyon.entity.Hideout.hides(e))) flashlight(p, e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson(), camera, partial);
            if (e.isOnFire() && !e.isInvisible() && e.getType() != EntityType.BLAZE && !(e instanceof AbstractHurtingProjectile)) {
                float t = now + e.getId() * 3.1f;
                add(middle.add(0.05 * Mth.sin(t * 0.9f), 0.1 + 0.05 * Mth.sin(t * 1.6f), 0.05 * Mth.cos(t * 1.1f)), 8 + e.getBbWidth() * 2, 1.1f + 0.14f * Mth.sin(t * 1.3f) + 0.08f * Mth.sin(t * 2.7f), FIRE, 0.2f);
            }
            if (e instanceof com.halcyon.entity.Paunch paunch && paunch.isAlive()) for (int i = 0; i < com.halcyon.entity.Paunch.SACS.length; i++) if (!paunch.open(i)) { // what is in the sacs shines through them
                Vec3 at = feet.add(com.halcyon.entity.Paunch.SACS[i].multiply(1.35, 1, 1.35).yRot(-Mth.rotLerp(partial, paunch.yBodyRotO, paunch.yBodyRot) * Mth.DEG_TO_RAD));
                add(at, i == 0 ? 7 : 5, (i == 0 ? 0.85f : 0.45f) * (0.8f + 0.2f * Mth.sin(now * 0.16f + i * 1.4f)), i == 0 ? BILE : SAC, 0.8f);
            }
            if (e instanceof com.halcyon.entity.Gob gob && gob.kind() == com.halcyon.entity.Spit.ACID) add(middle, 4, 0.7f, BILE, 0.3f);
            if (e instanceof com.halcyon.entity.Cast cast && cast.heat(partial) > 0.04f) { // out of its chest
                float hot = cast.heat(partial), turn = -Mth.rotLerp(partial, cast.yBodyRotO, cast.yBodyRot) * Mth.DEG_TO_RAD;
                add(feet.add(new Vec3(-0.08, 1.45, 0.75).yRot(turn)), 5 + 8 * hot, hot * (1.5f + 0.12f * Mth.sin(now * 0.9f) + 0.07f * Mth.sin(now * 2.3f)), LAVA, 0.25f);
            }
            if (e instanceof com.halcyon.entity.Ending ending && ending.kind() == com.halcyon.entity.Ending.Kind.POUR && ending.clock > com.halcyon.entity.Ending.POURS) {
                float hot = Math.min(1, (ending.clock - com.halcyon.entity.Ending.POURS) / 14f) * Mth.clamp((com.halcyon.entity.Ending.STOPS + 70 - ending.clock) / 60f, 0, 1);
                if (hot > 0.02f) add(feet.add(0, 1.5, 0), 9, 1.6f * hot, LAVA, 0.25f);
            }
            if (e instanceof ItemEntity item && FlashlightItem.lit(item.getItem())) { // lies where it fell, and goes on shining
                float yaw = e.getId() * 2.4f;
                beam(feet.add(0, 0.12, 0), new Vec3(Mth.cos(yaw), 0.06, Mth.sin(yaw)).normalize());
            } else if (e instanceof ItemEntity item) item(item.getItem(), e, feet.add(0, 0.35, 0), e.isInWater(), now);
            else if (e instanceof Flare f) {
                Vec3 at = f.tip(partial).add(0, 0.3, 0); // clear of the floor it lies on
                flare(wall(at) ? middle : at, f.end(), f.getId(), now, partial);
            } else if (e instanceof Creeper creeper && creeper.getSwelling(partial) > 0) add(middle, 7, creeper.getSwelling(partial) * 1.2f * (0.6f + 0.4f * Mth.sin(now * 2.2f)), WHITE, 0.2f);
            else if (e instanceof PrimedTnt tnt) add(middle.add(0, 0.6, 0), 6, tnt.getFuse() / 5 % 2 == 0 ? 1.1f : 0.35f, FIRE, 0.1f);
            else if (e instanceof AbstractHurtingProjectile) add(middle, 11, 1.2f, FIRE, 0.15f);
            else if (e instanceof LightningBolt) add(feet.add(0, 6, 0), 46, 3.2f, WHITE, 0.5f);
            else if (e instanceof FallingBlockEntity falling && falling.getBlockState().getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) > 0) add(middle, 10, 1, colour(falling.getBlockState()), 0.2f);
            else if (e.getType() == EntityType.BLAZE) add(middle, 11, 1.05f + 0.1f * Mth.sin(now * 0.7f), FIRE, 0.3f);
            else if (e.getType() == EntityType.MAGMA_CUBE) add(middle, 6, 0.7f, LAVA, 0.3f);
            else if (e.getType() == EntityType.GLOW_SQUID) add(middle, 7, 0.7f, TEAL, 0.2f);
            else if (e.getType() == EntityType.END_CRYSTAL) add(middle, 10, 0.9f, VIOLET, 0.2f);
            else if (e.getType() == EntityType.SPECTRAL_ARROW) add(middle, 5, 0.6f, FIRE, 0.05f);
        }

        if (ShowingView.light(partial) instanceof Vec3 at) add(at, 11, 1.15f, LAMP, 0.35f); // nobody should have to guess what they see

        for (Glow g : glows) {
            BlockState state = g.state;
            Vec3 middle = Vec3.atCenterOf(g.at);
            float near = Mth.clamp((23 - (float) middle.distanceTo(camera)) / 5, 0, 1);
            if (near <= 0) continue;
            if (state.is(ModBlocks.ALARM_LIGHT.get())) { // two beams from a mirror that turns, whichever way it hangs
                Direction out = switch (state.getValue(Lamp.FACE)) { case FLOOR -> Direction.UP; case CEILING -> Direction.DOWN; case WALL -> state.getValue(Lamp.FACING); };
                Vec3 n = Vec3.atLowerCornerOf(out.getNormal()), u = out.getAxis() == Direction.Axis.Y ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), v = n.cross(u);
                float turn = (now + (g.at.hashCode() & 15)) * 0.23f;
                Vec3 beam = u.scale(Mth.cos(turn)).add(v.scale(Mth.sin(turn))).add(n.scale(0.35)).normalize(), at = middle.add(n.scale(-0.12));
                add(at, 17, 2.4f * near, RED, 0.06f, beam, 0.62f);
                add(at, 17, 2.4f * near, RED, 0.06f, beam.subtract(n.scale(2 * beam.dot(n) - 0.6)).scale(-1).add(n.scale(0.95)).normalize(), 0.62f);
                add(at, 5, 0.55f * near, RED, 0.06f);
            } else if (state.getBlock() instanceof Terminal) {
                float[] colour = switch (state.getValue(Terminal.SCREEN)) { case IDLE -> TEAL; case LOCKED -> RED; case OPEN -> GREEN; case DARK -> new float[3]; };
                Direction out = state.getBlock() instanceof Terminal.Keypad ? switch (state.getValue(Lamp.FACE)) { case FLOOR -> Direction.UP; case CEILING -> Direction.DOWN; case WALL -> state.getValue(Lamp.FACING); } : Direction.UP;
                add(middle.add(Vec3.atLowerCornerOf(out.getNormal()).scale(out == Direction.UP ? 0.6 : 0.1)), 4.5f, 0.75f * near, colour, 0.12f);
            } else if (state.is(ModBlocks.KLAXON.get())) add(middle.add(Vec3.atLowerCornerOf(state.getValue(Lamp.FACING).getNormal()).scale(0.3)).add(0, -0.25, 0), 15, 2.6f * near, AMBER, 0.12f);
            else if (state.getBlock() instanceof SpecimenTank) add(middle, 5, 0.5f * near, TEAL, 0.25f);
            else if (shutter(state)) add(middle.add(0, -0.1, 0), 8, (0.9f + 0.35f * Mth.sin(now * 0.25f)) * near, RED, 0.3f);
            else add(middle.add(0, 0.1, 0), 3.6f, 0.5f * near, WHITE, 0.15f);
        }

        long clock = Util.getMillis();
        FLASHES.removeIf(f -> f.since >= 0 && clock - f.since > f.millis);
        for (Flash f : FLASHES) {
            if (f.since < 0) f.since = clock;
            float left = 1 - (float) (clock - f.since) / f.millis;
            add(f.at, f.reach, f.power * left * left, f.colour, 0.1f);
        }
    }

    // ---- to the graphics card

    static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || buffer == 0) return;
        Minecraft mc = Minecraft.getInstance();
        count = 0;
        if (!on() || mc.player == null || Gut.here()) {
            off();
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        if (!mapped || Math.abs(camera.x - gx - W / 2.0) > 6 || Math.abs(camera.y - gy - H / 2.0) > 6 || Math.abs(camera.z - gz - W / 2.0) > 6) map(mc.level, camera);
        collect(mc, camera, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        found.sort((a, b) -> Float.compare(b.score, a.score));
        drawn = count = Math.min(MOST, found.size());
        for (int i = 0; i < count; i++) {
            Light l = found.get(i);
            int at = 96 + i * 16, glow = at + MOST * 16, beam = glow + MOST * 16;
            put(at, (float) (l.at.x - camera.x), (float) (l.at.y - camera.y), (float) (l.at.z - camera.z), l.reach);
            put(glow, l.r, l.g, l.b, l.size);
            if (l.beam == null) put(beam, 0, 0, 0, -2);
            else put(beam, (float) l.beam.x, (float) l.beam.y, (float) l.beam.z, l.width);
        }
        frame = (frame + 1) % 64;
        put(80, (float) (camera.x - gx), (float) (camera.y - gy), (float) (camera.z - gz), frame);
        boolean whole = dirty;
        if (dirty) for (int i = 0; i < walls.length; i++) bytes.putInt(HEAD + i * 4, walls[i]);
        dirty = false;
        screen(event.getProjectionMatrix(), event.getModelViewMatrix(), whole ? SIZE : HEAD);
        GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, 0, buffer);
    }

    /** What is in your own hands is drawn with another lens than the world. */
    static void onHand(RenderHandEvent event) {
        if (count > 0) screen(RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix(), 80);
    }

    /** After the world and the hands: menus and what is drawn in them are not lit by any of this. */
    public static void off() {
        if (buffer == 0) return;
        count = 0;
        put(64, 1, 1, 0, 0);
        send(80);
    }

    private static void screen(Matrix4f projection, Matrix4f view, int size) {
        new Matrix4f(projection).mul(view).invert().get(0, bytes);
        var target = Minecraft.getInstance().getMainRenderTarget();
        put(64, target.width, target.height, count, ClientConfig.LIGHT_SHADOWS.get() ? 1 : 0);
        send(size);
    }

    private static void send(int size) {
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, buffer);
        GL15.nglBufferSubData(GL31.GL_UNIFORM_BUFFER, 0, size, MemoryUtil.memAddress(bytes));
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
    }

    private static void put(int at, float x, float y, float z, float w) {
        bytes.putFloat(at, x).putFloat(at + 4, y).putFloat(at + 8, z).putFloat(at + 12, w);
    }

    /** For the checks. */
    static String report() {
        StringBuilder s = new StringBuilder(drawn + " of " + found.size() + ", walls " + java.util.Arrays.stream(walls).map(Integer::bitCount).sum() + " in " + scanned / 1000 + " us");
        for (int i = 0; i < Math.min(drawn, found.size()); i++) s.append(String.format(" [%.1f %.1f %.1f reach %.0f %.2f %.2f %.2f]", found.get(i).at.x, found.get(i).at.y, found.get(i).at.z, found.get(i).reach, found.get(i).r, found.get(i).g, found.get(i).b));
        return s.toString();
    }
}
