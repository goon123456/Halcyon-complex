package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.alive.Flesh;
import com.halcyon.alive.Scar;
import com.halcyon.deco.Growth;
import com.halcyon.deco.Pipe;
import com.halcyon.lift.Lift;
import com.halcyon.network.FleshPayload;
import com.halcyon.network.WoundPayload;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL20;

/**
 * Draws the skin of the living building over its walls. Each section of the world near the camera has a mesh of its own, made anew only when a block or
 * the light in it changes. The breathing, the pulse and the holes are all done by shaders/core/living, so a mesh that stands still costs next to nothing.
 */
public final class FleshRenderer {
    static ShaderInstance shader;
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/living.png"), COLOR = Halcyon.id("hd/living");
    /** For checks: "off", or "plain" for what a shader pack gets. */
    static String forced = "on";
    private static final int NEAR = 44;
    private static final Flesh NOWHERE = new Flesh(-1, List.of());

    private static final class Piece {
        final int x, y, z;
        long hash, blocks;
        /** Where it has any, see {@link #grown}. Null while nobody has looked. */
        int[] faces;
        VertexBuffer buffer;
        /** For a shader pack, which has to be handed every corner each frame: x, y, z, u, v, normal, how much, light. */
        float[] plain;
        final List<Vec3> spots = new ArrayList<>();
        boolean made, fresh = true;
        int fine;

        Piece(SectionPos at) { x = at.minBlockX(); y = at.minBlockY(); z = at.minBlockZ(); }
        double far(Vec3 eye) { return Math.max(Math.max(Math.abs(eye.x - x - 8), Math.abs(eye.z - z - 8)) - 8, 0) + Math.abs(eye.y - y - 8) * 0.5; }
        void close() { if (buffer != null) buffer.close(); buffer = null; plain = null; spots.clear(); }
    }

    private record Wound(Vec3 at, float size, long born) {}

    private static final Map<SectionPos, Piece> PIECES = new HashMap<>();
    private static final List<Wound> WOUNDS = new ArrayList<>();
    private static final float[] at = new float[64], ages = new float[64];
    private static FleshPayload told = new FleshPayload(-1, List.of());
    private static Flesh flesh = NOWHERE;
    private static ClientLevel world;
    private static boolean pack;
    private static int turn;
    private static double breath;
    private static Vec3 stood = Vec3.ZERO;

    private FleshRenderer() {}

    private static boolean bare() { return ShaderPacks.plain() || forced.equals("plain"); }

    public static void on(FleshPayload payload) { told = payload; }

    public static void on(WoundPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (WOUNDS.size() >= 16) WOUNDS.removeFirst();
        WOUNDS.add(new Wound(payload.at(), payload.size(), mc.level.getGameTime()));
    }

    private static int makes;
    private static long making;

    /** For the log. */
    static String state() {
        return makes + " made in " + making / 1000000 + " ms, " + PIECES.values().stream().filter(p -> p.buffer != null).count() + " sections of flesh, " + PIECES.values().stream().mapToInt(p -> p.spots.size()).sum() + " faces, floor " + flesh.floor + ", " + WOUNDS.size() + " wounds";
    }

    private static void clear() {
        PIECES.values().forEach(Piece::close);
        PIECES.clear();
    }

    // ---- which parts are there
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            clear();
            WOUNDS.clear();
            world = mc.level;
            flesh = NOWHERE;
        }
        if (world == null || mc.isPaused()) return;
        Flesh now = told.floor() >= 0 && told.floor() == Lift.index(world) ? flesh.floor == told.floor() && known == told ? flesh : new Flesh(told.floor(), told.calm()) : NOWHERE;
        known = told;
        if (now != flesh || pack != bare()) {
            flesh = now;
            pack = bare();
            clear();
        }
        long time = world.getGameTime();
        WOUNDS.removeIf(w -> time - w.born > 200 || time < w.born);
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        SectionPos middle = SectionPos.of(BlockPos.containing(eye));
        PIECES.entrySet().removeIf(e -> {
            boolean gone = e.getValue().far(eye) > NEAR + 12;
            if (gone) e.getValue().close();
            return gone;
        });
        for (int i = -3; i <= 3; i++) for (int j = -1; j <= 1; j++) for (int k = -3; k <= 3; k++) {
            SectionPos s = SectionPos.of(middle.x() + i, middle.y() + j, middle.z() + k);
            if (!PIECES.containsKey(s)) {
                Piece p = new Piece(s);
                if (p.far(eye) < NEAR) PIECES.put(s, p);
            }
        }
        turn++;
        List<Map.Entry<SectionPos, Piece>> order = new ArrayList<>();
        int number = 0;
        for (Map.Entry<SectionPos, Piece> e : PIECES.entrySet()) { // only where something is different, and each of them now and then, to be sure
            Piece p = e.getValue();
            p.fresh |= Changes.take(e.getKey().asLong()) || (turn + number++) % 200 == 0 || !p.made && turn % 4 == 0;
            if (p.fresh || p.fine != fine(p, eye)) order.add(e);
        }
        order.sort(Comparator.comparingDouble(e -> e.getValue().far(eye)));
        long start = System.nanoTime();
        for (int i = 0; i < order.size() && System.nanoTime() - start < 2_000_000; i++) {
            Piece p = order.get(i).getValue();
            shapes = p.blocks;
            long hash = p.fresh ? hash(world, order.get(i).getKey()) : p.hash;
            p.fresh = false;
            int fine = fine(p, eye);
            if (p.made && hash == p.hash && fine == p.fine) continue;
            if (p.blocks != shapes) p.faces = null;
            p.blocks = shapes;
            p.fine = fine;
            p.hash = hash;
            p.made = hash != 0;
            p.close();
            if (hash != 0) {
                long began = System.nanoTime();
                make(world, p);
                makes++;
                making += System.nanoTime() - began;
            }
        }
        sounds(mc, eye, time);
    }

    /** Into how many pieces each side of a block goes. Far off nobody sees how it bends. It takes a few steps back to lose them again. */
    private static int fine(Piece p, Vec3 eye) {
        double far = p.far(eye), back = 3;
        return far < 9 || p.fine == 4 && far < 9 + back ? 4 : far < 22 || p.fine >= 2 && far < 22 + back ? 2 : 1;
    }

    private static FleshPayload known;

    /** What {@link #hash} made of the blocks alone. */
    private static long shapes;

    /** 0 while it is not there, and something else once anything in it is different. */
    private static long hash(ClientLevel level, SectionPos s) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(s.x(), s.z());
        int index = level.getSectionIndexFromSectionY(s.y());
        if (chunk == null || index < 0 || index >= level.getSectionsCount()) return 0;
        LevelChunkSection section = chunk.getSection(index);
        shapes = 0;
        if (section.hasOnlyAir()) return 1;
        long h = 7;
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) h = h * 31 + Block.getId(section.getBlockState(x, y, z));
        int there = 0;
        for (int i = 0; i < 6; i++) { // what stands in front of its outermost blocks is in the sections round it, which have to be there too
            Direction side = Direction.values()[i];
            there |= side.getAxis() == Direction.Axis.Y || level.getChunkSource().getChunkNow(s.x() + side.getStepX(), s.z() + side.getStepZ()) != null ? 1 << i : 0;
        }
        shapes = h = h * 31 + there;
        for (LightLayer layer : LightLayer.values()) for (int i = -1; i <= 1; i++) { // what is just over and under it lights it as well
            DataLayer data = level.getLightEngine().getLayerListener(layer).getDataLayerData(SectionPos.of(s.x(), s.y() + i, s.z()));
            h = h * 31 + (data == null ? 3 : data.isDefinitelyHomogenous() ? 5 + data.get(0, 0, 0) : Arrays.hashCode(data.getData()));
        }
        return h == 0 ? 1 : h;
    }

    // ---- the mesh
    private static boolean thin(BlockState front) {
        return front.isAir() || front.getBlock() instanceof Growth || front.getBlock() instanceof Pipe || front.canBeReplaced();
    }

    /** Whether the skin has to lie flat towards that neighbour: past it there is an edge, or something that must stay in sight. */
    private static boolean pins(ClientLevel level, BlockPos wall, Direction out) {
        BlockPos front = wall.relative(out);
        BlockState before = level.getBlockState(front);
        if (before.isSolidRender(level, front)) return false; // a corner of the room, where two of them meet
        return !thin(before) || !Flesh.carries(level, wall, level.getBlockState(wall), out);
    }

    private static float ease(float d) {
        float t = Mth.clamp(d / 0.7f, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static final Direction[] SIDES = Direction.values();

    /** Whether there are blocks of flesh in it or right beside it. */
    private static boolean blocksOfIt(ClientLevel level, Piece p) {
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow((p.x >> 4) + i, (p.z >> 4) + k);
            int index = level.getSectionIndexFromSectionY((p.y >> 4) + j);
            if (chunk != null && index >= 0 && index < level.getSectionsCount() && chunk.getSection(index).maybeHas(s -> s.is(com.halcyon.registry.ModBlocks.FLESH_BLOCK))) return true;
        }
        return false;
    }

    /** The sides of blocks in it that have some: 3 bits for the side, then 4 each for x, z and y. They stay the same for as long as the blocks do. */
    private static int[] grown(ClientLevel level, Piece p, Long2FloatOpenHashMap known) {
        LevelChunkSection section = level.getChunk(p.x >> 4, p.z >> 4).getSection(level.getSectionIndex(p.y));
        if (section.hasOnlyAir() || !section.maybeHas(Flesh::holds)) return new int[0];
        if (flesh.kind.amount() <= 0 && !blocksOfIt(level, p)) return new int[0]; // nothing here is alive by itself
        it.unimi.dsi.fastutil.ints.IntArrayList found = new it.unimi.dsi.fastutil.ints.IntArrayList();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(), next = new BlockPos.MutableBlockPos();
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            BlockState state = section.getBlockState(x, y, z);
            if (state.isAir() || !Flesh.holds(state)) continue;
            pos.set(p.x + x, p.y + y, p.z + z);
            if (!state.isSolidRender(level, pos)) continue;
            for (Direction side : SIDES) {
                int nx = x + side.getStepX(), ny = y + side.getStepY(), nz = z + side.getStepZ();
                next.setWithOffset(pos, side);
                BlockState before = (nx | ny | nz) >> 4 == 0 ? section.getBlockState(nx, ny, nz) : level.getBlockState(next);
                if (before.isSolidRender(level, next)) continue;
                Direction u = along(side), v = across(side);
                int off = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
                int ox = pos.getX() + (side.getAxis() == Direction.Axis.X ? off : 0), oy = pos.getY() + (side.getAxis() == Direction.Axis.Y ? off : 0), oz = pos.getZ() + (side.getAxis() == Direction.Axis.Z ? off : 0);
                float most = 0;
                for (int c = 0; c < 4 && most < 0.18f; c++) most = Math.max(most, flesh.corner(level, ox + u.getStepX() * (c & 1) + v.getStepX() * (c >> 1), oy + u.getStepY() * (c & 1) + v.getStepY() * (c >> 1), oz + u.getStepZ() * (c & 1) + v.getStepZ() * (c >> 1), side, known));
                if (most >= 0.18f) found.add(side.ordinal() | x << 3 | z << 7 | y << 11);
            }
        }
        return found.toIntArray();
    }

    /** The two ways along a side of a block: up and south, or east and south, or east and up. */
    private static Direction along(Direction side) { return side.getAxis() == Direction.Axis.X ? Direction.UP : Direction.EAST; }
    private static Direction across(Direction side) { return side.getAxis() == Direction.Axis.Z ? Direction.UP : Direction.SOUTH; }

    private static void make(ClientLevel level, Piece p) {
        Long2FloatOpenHashMap known = new Long2FloatOpenHashMap();
        BufferBuilder out = null;
        ByteBufferBuilder bytes = null;
        List<float[]> plain = pack ? new ArrayList<>() : null;
        if (p.faces == null) p.faces = grown(level, p, known);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int face : p.faces) {
            {
                Direction side = SIDES[face & 7];
                pos.set(p.x + (face >> 3 & 15), p.y + (face >> 11), p.z + (face >> 7 & 15));
                boolean first = side.getAxis() == Direction.Axis.X;
                Direction u = along(side), v = across(side);
                int off = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
                int ox = pos.getX() + (first ? off : 0), oy = pos.getY() + (side.getAxis() == Direction.Axis.Y ? off : 0), oz = pos.getZ() + (side.getAxis() == Direction.Axis.Z ? off : 0);
                float[] cover = new float[4];
                float most = 0;
                for (int c = 0; c < 4; c++) {
                    int a = c & 1, b = c >> 1;
                    cover[c] = flesh.corner(level, ox + u.getStepX() * a + v.getStepX() * b, oy + u.getStepY() * a + v.getStepY() * b, oz + u.getStepZ() * a + v.getStepZ() * b, side, known);
                    most = Math.max(most, cover[c]);
                }
                if (most < 0.18f) continue;
                BlockPos wall = pos.immutable(), front = wall.relative(side);
                for (int i = 0; i < 9; i++) { // beside a grate or a door it frays, and does not end along a line
                    BlockPos w = wall.relative(u, i % 3 - 1).relative(v, i / 3 - 1), f = w.relative(side);
                    BlockState beside = level.getBlockState(w);
                    if (beside.isAir() || beside.isSolidRender(level, w) || level.getBlockState(f).isSolidRender(level, f)) continue;
                    for (int c = 0; c < 4; c++) if (Math.abs(i % 3 - 2 * (c & 1)) < 2 && Math.abs(i / 3 - 2 * (c >> 1)) < 2) cover[c] = Math.min(cover[c], 0.3f);
                }
                // the eight round it, for how far it may stand out, how light it is and how much shade there is
                boolean[] pinned = new boolean[9], solid = new boolean[9];
                int[] block = new int[9], sky = new int[9];
                for (int i = 0; i < 9; i++) {
                    BlockPos w = wall.relative(u, i % 3 - 1).relative(v, i / 3 - 1), f = w.relative(side);
                    pinned[i] = i == 4 ? !thin(level.getBlockState(front)) : pins(level, w, side);
                    solid[i] = level.getBlockState(f).isSolidRender(level, f);
                    int light = LevelRenderer.getLightColor(level, f);
                    block[i] = LightTexture.block(light);
                    sky[i] = LightTexture.sky(light);
                }
                float[] shade = new float[4], lightBlock = new float[4], lightSky = new float[4];
                boolean[] corner = new boolean[4];
                for (int c = 0; c < 4; c++) {
                    int n = 0, dark = 0;
                    for (int i = 0; i < 4; i++) {
                        int at = (c & 1) + (i & 1) + 3 * ((c >> 1) + (i >> 1));
                        corner[c] |= pinned[at];
                        if (solid[at]) { dark++; continue; }
                        lightBlock[c] += block[at];
                        lightSky[c] += sky[at];
                        n++;
                    }
                    lightBlock[c] /= Math.max(1, n);
                    lightSky[c] /= Math.max(1, n);
                    shade[c] = 1 - 0.22f * dark;
                }
                if (most > 0.6f) p.spots.add(Vec3.atCenterOf(wall).add(side.getStepX() * 0.6, side.getStepY() * 0.6, side.getStepZ() * 0.6));
                boolean turns = u.getStepX() * (v.getStepY() * side.getStepZ() - v.getStepZ() * side.getStepY()) + u.getStepY() * (v.getStepZ() * side.getStepX() - v.getStepX() * side.getStepZ()) + u.getStepZ() * (v.getStepX() * side.getStepY() - v.getStepY() * side.getStepX()) < 0;
                int fine = pack ? 2 : p.fine;
                for (int j = 0; j < fine; j++) for (int i = 0; i < fine; i++) for (int k = 0; k < 4; k++) {
                    int q = turns ? 3 - k : k;
                    float a = (i + (q == 1 || q == 2 ? 1 : 0)) / (float) fine, b = (j + (q > 1 ? 1 : 0)) / (float) fine;
                    float w = pinned[4] ? 0 : 1;
                    if (pinned[3]) w = Math.min(w, ease(a));
                    if (pinned[5]) w = Math.min(w, ease(1 - a));
                    if (pinned[1]) w = Math.min(w, ease(b));
                    if (pinned[7]) w = Math.min(w, ease(1 - b));
                    for (int c = 0; c < 4; c++) if (corner[c]) w = Math.min(w, ease((float) Math.hypot(a - (c & 1), b - (c >> 1))));
                    float there = blend(cover, a, b), dark = blend(shade, a, b);
                    float px = ox - p.x + u.getStepX() * a + v.getStepX() * b, py = oy - p.y + u.getStepY() * a + v.getStepY() * b, pz = oz - p.z + u.getStepZ() * a + v.getStepZ() * b;
                    float tu = ((first ? p.z + pz : p.x + px)) / 4f % 1024, tv = (side.getAxis() == Direction.Axis.Y ? p.z + pz : -(p.y + py)) / 4f % 1024;
                    int light = LightTexture.pack(Math.round(blend(lightBlock, a, b)), Math.round(blend(lightSky, a, b)));
                    if (pack) {
                        float h = 0.012f + 0.09f * w * Mth.clamp((there - 0.45f) * 2, 0, 1);
                        plain.add(new float[] {px + side.getStepX() * h, py + side.getStepY() * h, pz + side.getStepZ() * h, tu, tv, side.getStepX(), side.getStepY(), side.getStepZ(), Mth.clamp((there - 0.38f) * 5, 0, 1), Float.intBitsToFloat(light), dark});
                        continue;
                    }
                    if (out == null) out = new BufferBuilder(bytes = new ByteBufferBuilder(1 << 16), VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
                    out.addVertex(px, py, pz, FastColor.ARGB32.color(255, (int) (there * 255), (int) (w * 255), (int) (dark * 255)), tu, tv, OverlayTexture.NO_OVERLAY, light, side.getStepX(), side.getStepY(), side.getStepZ());
                }
            }
        }
        if (pack && !plain.isEmpty()) {
            p.plain = new float[plain.size() * 11];
            for (int i = 0; i < plain.size(); i++) System.arraycopy(plain.get(i), 0, p.plain, i * 11, 11);
        }
        if (out == null) return;
        MeshData mesh = out.build();
        if (mesh != null) {
            p.buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            p.buffer.bind();
            p.buffer.upload(mesh);
            VertexBuffer.unbind();
        }
        bytes.close();
    }

    private static float blend(float[] corners, float a, float b) {
        return Mth.lerp(b, Mth.lerp(a, corners[0], corners[1]), Mth.lerp(a, corners[2], corners[3]));
    }

    // ---- what is heard
    private static void sounds(Minecraft mc, Vec3 eye, long time) {
        double now = flesh.breath(time);
        boolean in = now < breath;
        breath = now;
        if (mc.player == null) return;
        if (in && flesh.floor >= 0) {
            List<Vec3> near = new ArrayList<>();
            for (Piece p : PIECES.values()) if (p.far(eye) < 12) for (Vec3 s : p.spots) if (s.distanceToSqr(eye) < 100) near.add(s);
            if (near.size() > 5) {
                Vec3 from = near.get(world.random.nextInt(near.size()));
                world.playLocalSound(from.x, from.y, from.z, ModSounds.ALIVE_BREATH.get(), SoundSource.AMBIENT, Math.min(1, near.size() / 90f) * 0.8f, Mth.clamp(6.5f / flesh.kind.seconds(), 0.7f, 1.35f), false);
            }
        }
        if (mc.player.onGround() && mc.player.position().distanceToSqr(stood) > 3.2) { // it gives underfoot
            boolean walked = mc.player.position().distanceToSqr(stood) < 16;
            stood = mc.player.position();
            BlockPos under = mc.player.getOnPos();
            if (walked && flesh.floor >= 0 && flesh.lives(world, under, Direction.UP, stood)) world.playLocalSound(stood.x, stood.y, stood.z, ModSounds.STEP_FLESH.get(), SoundSource.PLAYERS, mc.player.isCrouching() ? 0.12f : 0.4f, 0.85f + world.random.nextFloat() * 0.2f, false);
        }
    }

    // ---- drawing
    /** What is the same for every part this frame. The holes are in arrays, which the game's own shaders do not know, so they are put in by hand. */
    private static void frame(ClientLevel level, Vec3 camera, float partial) {
        double time = level.getGameTime() + (double) partial;
        Flesh.Kind kind = flesh.floor < 0 ? new Flesh.Kind(0, 0, 0, 0, 3, 1, 0.9f, 0.86f, 6, 1, 0.7f) : flesh.kind;
        shader.safeGetUniform("Breath").set((float) flesh.breath(time));
        shader.safeGetUniform("Clock").set((float) (time / 20 % 1000));
        shader.safeGetUniform("Motion").set(com.halcyon.Config.FLESH_MOVEMENT.get().floatValue());
        shader.safeGetUniform("Bulge").set(kind.bulge());
        shader.safeGetUniform("Veins").set(kind.veins());
        shader.safeGetUniform("Pale").set(Mth.clamp(((kind.g() + kind.b()) / (2 * kind.r()) - 0.7f) * 1.25f, 0, 0.62f)); // colder kinds have less blood in them
        shader.safeGetUniform("Tone").set(kind.r(), kind.g(), kind.b());
        Arrays.fill(at, 0);
        Arrays.fill(ages, 0);
        for (int i = 0; i < WOUNDS.size(); i++) {
            Wound w = WOUNDS.get(i);
            float age = (float) (time - w.born) / 20;
            at[i * 4] = (float) (w.at.x - camera.x);
            at[i * 4 + 1] = (float) (w.at.y - camera.y);
            at[i * 4 + 2] = (float) (w.at.z - camera.z);
            at[i * 4 + 3] = w.size;
            ages[i * 4] = age;
            ages[i * 4 + 1] = (float) Mth.smoothstep(Mth.clamp((age - 2.5) / 7, 0, 1));
        }
    }

    private static void holes() {
        int id = shader.getId();
        GL20.glUniform4fv(GL20.glGetUniformLocation(id, "Wounds[0]"), at);
        GL20.glUniform4fv(GL20.glGetUniformLocation(id, "Ages[0]"), ages);
    }

    private static float wrap(double v) { return (float) (v - Math.floor(v / 4096) * 4096); }

    static void onStage(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level != world) return;
        Vec3 camera = event.getCamera().getPosition();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) { // before the creatures, for those of it that are one
            if (shader == null || pack) return;
            frame(mc.level, camera, event.getPartialTick().getGameTimeDeltaPartialTick(false));
            shader.apply();
            holes();
            shader.clear();
            if (!late() && !PIECES.isEmpty() && !forced.equals("off")) draw(mc, event, camera);
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS && shader != null && !pack && late() && !PIECES.isEmpty() && !forced.equals("off")) draw(mc, event, camera);
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && pack && !PIECES.isEmpty() && !forced.equals("off")) plain(mc, event, camera);
    }

    private static final boolean FAR_TERRAIN = net.neoforged.fml.ModList.get().isLoaded("distanthorizons");

    /** Distant Horizons paints its land over all that is there before the first blocks, so beside it the skin has to wait for them. It keeps out of the Annex. */
    private static boolean late() { return FAR_TERRAIN && !com.halcyon.compat.FarTerrain.annex(world.dimension().location().toString()); }

    /** Before the blocks where it can be, see {@link #late}, and the near ones first: what lies under it is then never drawn at all, which pays for most of it. */
    private static void draw(Minecraft mc, RenderLevelStageEvent event, Vec3 camera) {
        FogRenderer.setupFog(event.getCamera(), FogRenderer.FogMode.FOG_TERRAIN, Math.max(mc.gameRenderer.getRenderDistance(), 32), false, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (world.effects().constantAmbientLight()) Lighting.setupNetherLevel(); else Lighting.setupLevel();
        List<Piece> seen = new ArrayList<>();
        for (Piece p : PIECES.values()) if (p.buffer != null && p.far(camera) <= NEAR + 4 && event.getFrustum().isVisible(new AABB(p.x - 0.5, p.y - 0.5, p.z - 0.5, p.x + 16.5, p.y + 16.5, p.z + 16.5))) seen.add(p);
        if (seen.isEmpty()) return;
        seen.sort(Comparator.comparingDouble(p -> p.far(camera)));
        RenderType type = Types.LIVING;
        type.setupRenderState();
        ShaderInstance s = RenderSystem.getShader();
        boolean started = false;
        for (Piece p : seen) {
            s.safeGetUniform("Offset").set((float) (p.x - camera.x), (float) (p.y - camera.y), (float) (p.z - camera.z));
            s.safeGetUniform("Origin").set(wrap(p.x), wrap(p.y), wrap(p.z));
            if (!started) {
                s.setDefaultUniforms(VertexFormat.Mode.QUADS, event.getModelViewMatrix(), event.getProjectionMatrix(), mc.getWindow());
                s.apply();
                started = true;
            } else {
                if (s.getUniform("Offset") != null) s.getUniform("Offset").upload();
                if (s.getUniform("Origin") != null) s.getUniform("Origin").upload();
            }
            p.buffer.bind();
            p.buffer.draw();
        }
        if (started) s.clear();
        VertexBuffer.unbind();
        type.clearRenderState();
    }

    /** With a shader pack it only lies there. */
    private static void plain(Minecraft mc, RenderLevelStageEvent event, Vec3 camera) {
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(Types.PLAIN);
        Flesh.Kind k = flesh.kind;
        for (Piece p : PIECES.values()) {
            if (p.plain == null || p.far(camera) > NEAR || !event.getFrustum().isVisible(new AABB(p.x, p.y, p.z, p.x + 16, p.y + 16, p.z + 16))) continue;
            float x = (float) (p.x - camera.x), y = (float) (p.y - camera.y), z = (float) (p.z - camera.z);
            for (int o = 0; o < p.plain.length; o += 11) {
                float[] v = p.plain;
                out.addVertex(x + v[o], y + v[o + 1], z + v[o + 2], FastColor.ARGB32.colorFromFloat(v[o + 8], Math.min(1, k.r() * v[o + 10] * 0.9f), Math.min(1, k.g() * v[o + 10] * 0.9f), Math.min(1, k.b() * v[o + 10] * 0.9f)),
                        v[o + 3], v[o + 4], OverlayTexture.NO_OVERLAY, Float.floatToRawIntBits(v[o + 9]), v[o + 5], v[o + 6], v[o + 7]);
            }
        }
        buffers.endBatch(Types.PLAIN);
    }

    // ---- where a hallway has healed
    /** A ring of flesh that grows in from the walls until nothing is left of the hole. */
    static final class Closed extends EntityRenderer<Scar> {
        private static final int ROUND = 64, IN = 12;

        Closed(EntityRendererProvider.Context context) {
            super(context);
            for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/living" + map), Halcyon.id("textures/entity/living" + map + ".png"));
        }

        @Override
        public ResourceLocation getTextureLocation(Scar scar) { return TEXTURE; }

        private static float edge(float a) { // from the middle to the walls of a hallway 5 wide and 4 high
            float c = Math.abs(Mth.cos(a)), s = Math.abs(Mth.sin(a));
            return Math.min(c < 1e-4f ? 99 : 2.58f / c, s < 1e-4f ? 99 : 2.08f / s);
        }

        /** @param t 0 at the hole and 1 at the wall */
        private static Vector3f point(float a, float t, float gone, float time, int seed, float side) {
            float rag = 1 + 0.20f * Mth.sin(a * 3 + seed) + 0.11f * Mth.sin(a * 7 + seed * 2.1f + time * 0.05f) + 0.05f * Mth.sin(a * 13 - time * 0.08f);
            float hole = Mth.clamp((float) Math.pow(gone, 0.8) * rag, 0, 1.02f), r = edge(a) * Mth.lerp(t, hole, 1);
            float shut = 1 - gone, round = (float) Math.sqrt(Math.min(1, t / 0.22f));
            float pucker = 0.085f * Mth.sin(a * 11 + 0.8f * Mth.sin(a * 2 + seed) + r * 1.2f) * Mth.sin(Math.min(1, t * 1.6f) * Mth.PI * 0.5f) * (1.1f - t) * (0.3f + 0.7f * shut);
            float thick = (0.07f * shut + 0.20f * round + 0.42f * t * t * t + pucker) * Math.min(1, 0.3f + shut * 1.6f);
            float bow = 0.10f * Mth.sin(time * 0.045f) * shut * (1 - t * t); // it is sucked in and out as well
            return new Vector3f(Mth.cos(a) * r, 2 + Mth.sin(a) * r, side * thick + bow);
        }

        @Override
        public void render(Scar scar, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            float gone = 1 - scar.shut(partial);
            if (gone > 0.985f) return;
            boolean plain = bare() || shader == null, x = scar.alongX();
            if (!plain) { // the place this frame is counted from is where the camera is
                Vec3 camera = entityRenderDispatcher.camera.getPosition();
                shader.safeGetUniform("Offset").set(0f, 0f, 0f);
                shader.safeGetUniform("Origin").set(wrap(camera.x), wrap(camera.y), wrap(camera.z));
            }
            VertexConsumer out = buffers.getBuffer(plain ? Types.PLAIN : Types.SCAR);
            float time = scar.tickCount + partial;
            Vector3f[][] at = new Vector3f[IN + 1][ROUND + 1];
            for (int side = -1; side <= 1; side += 2) {
                int[] lights = new int[6];
                for (int i = 0; i < 6; i++) lights[i] = LevelRenderer.getLightColor(scar.level(), BlockPos.containing(scar.getX() + (x ? side : i % 2 * 2 - 1), scar.getY() + 0.5 + i / 2 * 1.3, scar.getZ() + (x ? i % 2 * 2 - 1 : side)));
                for (int i = 0; i <= IN; i++) for (int j = 0; j <= ROUND; j++) at[i][j] = point(j * Mth.TWO_PI / ROUND, i / (float) IN, gone, time, scar.getId() & 63, side);
                for (int i = 0; i < IN; i++) for (int j = 0; j < ROUND; j++) for (int k = 0; k < 4; k++) {
                    int q = side > 0 != x ? k : 3 - k, a = i + (q == 1 || q == 2 ? 1 : 0), b = j + (q > 1 ? 1 : 0);
                    Vector3f p = at[a][b], du = new Vector3f(at[Math.min(IN, a + 1)][b]).sub(at[Math.max(0, a - 1)][b]), dv = new Vector3f(at[a][b == ROUND ? 1 : b + 1]).sub(at[a][b == 0 ? ROUND - 1 : b - 1]);
                    Vector3f n = du.cross(dv);
                    if (n.lengthSquared() < 1e-9f) n.set(0, 0, side); else n.normalize();
                    if (n.z * side < 0) n.negate();
                    float t = a / (float) IN, r = (float) Math.hypot(p.x, p.y - 2);
                    int up = Mth.clamp((int) (p.y / 1.4f), 0, 2) * 2 + (p.x > 0 ? 1 : 0);
                    int color = plain ? FastColor.ARGB32.colorFromFloat(1, 0.5f + 0.4f * t, 0.45f + 0.35f * t, 0.45f + 0.33f * t) : FastColor.ARGB32.color(255, 255, (int) (110 * t), (int) (255 * (0.38f + 0.62f * Math.min(1, t * 1.8f))));
                    out.addVertex(stack.last(), x ? p.z : p.x, p.y, x ? p.x : p.z).setColor(color).setUv(b * 2f / ROUND, r * 0.27f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lights[up]).setNormal(stack.last(), x ? n.z : n.x, n.y, x ? n.x : n.z);
                }
            }
            if (!plain && buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(Types.SCAR); // while the numbers above still hold
        }
    }

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_living", () -> {}, () -> {});
        }

        private static RenderType of(String name, CullStateShard cull) {
            return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1 << 18, false, false,
                    RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> shader))
                            .setTextureState(new TextureStateShard(COLOR, false, false))
                            .setTexturingState(new TexturingStateShard("halcyon_living_maps", () -> {
                                RenderSystem.setShaderTexture(3, Halcyon.id("hd/living_n"));
                                RenderSystem.setShaderTexture(4, Halcyon.id("hd/living_s"));
                            }, () -> {}))
                            .setCullState(cull).setLightmapState(LIGHTMAP).createCompositeState(false));
        }

        static final RenderType LIVING = of("halcyon_living", CULL), SCAR = of("halcyon_scar", NO_CULL), PLAIN = RenderType.entityTranslucent(TEXTURE);
    }
}
