package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Ending.Kind;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws someone's body the way LastMoments has it: their own skin, and as much of what is under it as there is to see. */
public class EndingRenderer extends EntityRenderer<Ending> {
    static HoundMesh bones;
    private static HoundMesh flayed, broken, stump;
    private static HoundPose stumpPose;
    private static final Map<String, int[]> CUTS = new HashMap<>();
    static ShaderInstance hideShader, meltShader;
    private static final Matrix4f HERE = new Matrix4f();
    private static final Matrix3f UPRIGHT = new Matrix3f();
    private static final Hide[] HIDES = new Hide[2];
    private static final RenderType BONES = InkhoundRenderer.Types.flesh("bones"), STUMP = InkhoundRenderer.Types.flesh("stump"), FLAYED = Types.melt();
    private static final RenderType BONES_PACK = InkhoundRenderer.Types.pack("bones", texture("bones")), STUMP_PACK = InkhoundRenderer.Types.pack("stump", texture("stump")), FLAYED_PACK = InkhoundRenderer.Types.pack("flayed", texture("flayed"));

    private static ResourceLocation texture(String name) {
        return Halcyon.id("textures/entity/" + name + ".png");
    }

    public EndingRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.4f;
        try {
            bones = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/bones.hmdl"));
            flayed = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/flayed.hmdl"));
            broken = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/flayed.hmdl"));
            stump = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/stump.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        flayed.part((a, b) -> {
            boolean arms = Math.abs(a.x) > Hide.U * 4 && a.y < Hide.U * 8, other = Math.abs(b.x) > Hide.U * 4 && b.y < Hide.U * 8; // hands were sculpted resting on the hips, and legs on each other
            return arms != other && Math.min(a.y, b.y) < 0.24f || !arms && !other && Math.max(a.y, b.y) < -Hide.U * 4 && a.x * b.x < 0;
        });
        broken.part((a, b) -> LastMoments.Scene.chunk(a.x, a.y, a.z) != LastMoments.Scene.chunk(b.x, b.y, b.z));
        CUTS.clear();
        stumpPose = new HoundPose(stump);
        HIDES[0] = HIDES[1] = null;
        for (String name : new String[] {"bones", "flayed", "stump"}) for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/" + name + map), texture(name + map));
    }

    @Override
    public void render(Ending ending, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (ending.owner() == null || ending.clock < 0) return;
        LastMoments.Scene scene = LastMoments.of(ending);
        buffers = Goggles.body(buffers, ending.tickCount);
        float t = scene.time(partial);
        light = LastMoments.light(ending, light);
        HoundPose pose = scene.pose(partial);
        PlayerSkin skin = skin(ending);
        Hide hide = hide(skin);
        Armor armor = Armor.dead(ending, ending.owner(), ending.worn());
        boolean pack = pack(), melting = scene.kind == Kind.MELT || scene.kind == Kind.DROWNED, headless = LastMoments.ownEyes(scene, t);

        String without = WITHOUT.computeIfAbsent(ending, e -> ending.level().getPlayerByUUID(ending.owner()) instanceof net.minecraft.world.entity.player.Player p && com.halcyon.limb.Arms.lost(p) ? com.halcyon.limb.Arms.side(p) == net.minecraft.world.entity.HumanoidArm.LEFT ? "arm_l" : "arm_r" : "");
        missing = without.isEmpty() ? null : without;
        try {
            draw(ending, scene, t, pose, skin, hide, armor, pack, melting, headless, partial, stack, buffers, light);
        } finally {
            missing = null;
        }
        super.render(ending, yaw, partial, stack, buffers, light);
    }

    private void draw(Ending ending, LastMoments.Scene scene, float t, HoundPose pose, PlayerSkin skin, Hide hide, Armor armor, boolean pack, boolean melting, boolean headless, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-ending.getYRot()));
        PoseStack.Pose at = stack.last();
        Matrix4f view = at.pose();
        Matrix3f normal = at.normal();
        if (scene.kind == Kind.DIGEST) { // whoever is in there is drawn by Gut, for nobody but themselves
            if (t >= Ending.VOMIT) {
                bones.skin(pose, view, normal);
                VertexConsumer out = buffers.getBuffer(pack ? BONES_PACK : BONES);
                String[] of = {"torso", "torso", "head", "head", "arm_l", "arm_l", "leg_l", "leg_l", "arm_r", "arm_r", "leg_r", "leg_r"};
                for (int i = 0; i < of.length; i += 2) if (scene.up(i, t)) bones.draw(of[i], out, light);
                armor.draw(pose, 0, null, false, at, buffers, light, part -> { // it did not agree with it
                    for (int i = 0; i < of.length; i += 2) if (of[i].equals(part)) return !scene.up(i, t);
                    return true;
                }, false, null);
                if (scene.how() == Digestion.TEETH) Digestion.leavings(t, scene.lips(partial), at, buffers, light);
            }
            stack.popPose();
            return;
        }
        if (scene.kind == Kind.FOLD && t < Ending.DOOR_OPEN - 2) { // there is a door in front of it
            stack.popPose();
            return;
        }
        if (scene.kind == Kind.EMPTIED) { // in there until it comes out, and then there is nothing in it
            if (t > Ending.SLIPS) {
                Hide.Look look = scene.look(t, false);
                hide(hide, armor.off(), skin, pose, look, at, buffers, light, false, (rest, v, n) -> HollowRenderer.left(ending, t, hide, rest, v));
                armor.draw(pose, 0, new Hide.Look() { // it is thicker than skin, so only as much of it as is out
                    @Override
                    public int color(float x, float y, float z) {
                        return HollowRenderer.within(t, x, y) ? 0xFF000000 : 0;
                    }

                    @Override
                    public int mark(float x, float y, float z) {
                        return look.mark(x, y, z);
                    }
                }, true, at, buffers, light, part -> gone(part, false), false, (rest, v, n) -> HollowRenderer.left(ending, t, hide, rest, v));
            }
            stack.popPose();
            return;
        }
        boolean piped = scene.kind == Kind.PIPED;
        if (piped) {
            LongManRenderer.drain(ending, scene, pose, t, partial, stack, buffers, light);
            if (t > Ending.GONE) {
                stack.popPose();
                return;
            }
        }
        if (scene.kind == Kind.SEWN) {
            WardRenderer.sewing(scene, pose, t, stack, buffers, light);
            if (t > scene.kind.length) { // it has the rest
                stack.popPose();
                return;
            }
        }
        boolean smashed = scene.kind == Kind.SHATTER && t >= Ending.SMASH, hatching = scene.kind == Kind.HATCH, birth = scene.kind == Kind.BIRTH, bearing = birth || hatching || scene.kind == Kind.BROOD, flaying = Ending.flays(scene.kind), faceless = scene.kind == Kind.FACE && t > Ending.CHEW;
        int burst = hatching ? Ending.EGGS_OUT : birth ? Ending.BURST : Ending.HATCHED;
        if (flaying ? t < (scene.kind == Kind.WORN ? Ending.DRESSES + 6 : scene.kind.length) : !melting || scene.eaten(t) < Ending.SKIN + 90) {
            robbed = birth && t >= Ending.TAKE;
            hide.pressed = scene.kind == Kind.CRUSH ? LastMoments.Scene.crush(t) : 0;
            hide(hide, melting ? armor.off() : armor, skin, pose, scene.look(t, false), at, buffers, light, headless, (rest, v, n) -> {
                if (melting) scene.run(rest, v, t, false);
                if (flaying) scene.peel(rest, v, t);
                if (piped) scene.narrow(v, t);
                if (bearing) scene.swell(rest, v, t);
                if (smashed) scene.smash(rest, v, t, n, partial);
            });
        }
        if (melting) armor.draw(pose, 0, scene.look(t, false), false, at, buffers, light, part -> gone(part, headless), headless, null); // nothing it can do to that
        if (melting && scene.eaten(t) > Ending.SKIN && scene.eaten(t) < Ending.FLESH + 82 || flaying && t > Ending.SLIT || faceless || bearing && t > burst - 4)
            flesh(pose, scene.look(t, true), at, buffers, light, headless, v -> {
                if (melting) scene.run(flayed.made(), v, t, true);
                if (bearing) scene.swell(flayed.made(), v, t);
            });
        if (smashed) {
            flesh(broken, pose, scene.look(t, true), at, buffers, light, headless, v -> scene.smash(broken.made(), v, t, 1, partial));
            VertexConsumer out = buffers.getBuffer(pack ? FLAYED_PACK : FLAYED);
            float[] made = broken.made();
            for (String part : Hide.PARTS) {
                int[] edge = CUTS.computeIfAbsent(part, broken::edges);
                for (int i = 0; i < edge.length; i += 2) {
                    int v = edge[i] * 8, piece = LastMoments.Scene.chunk(made[v], made[v + 1], made[v + 2]);
                    if (scene.now[piece] != null) broken.cap(edge[i], edge[i + 1], view.transformPosition(new Vector3f(scene.now[piece])), out, light, pack ? -1 : 0x00808080, pack ? OverlayTexture.NO_OVERLAY : 30 << 24);
                }
            }
        }
        if (scene.kind == Kind.BROOD) scene.climbers(pose, t, stack, buffers, light);
        if (bearing && t > burst) {
            bones.skin(pose, view, normal);
            bones.draw("torso", buffers.getBuffer(pack ? BONES_PACK : BONES), light);
        }
        robbed = false;
        if (melting && scene.eaten(t) > Ending.FLESH) bones(pose, at, buffers, light, headless);
        for (LastMoments.Stump s : scene.stumps(t)) {
            int bone = bones.bone.get(s.bone());
            Quaternionf turn = pose.globalRotation[bone];
            stumpPose.globalRotation[0].set(turn).mul(s.turn());
            stumpPose.globalPosition[0].set(s.at()).sub(bones.rest[bone]).rotate(turn).add(pose.globalPosition[bone]);
            stump.skin(stumpPose, view, normal);
            stump.draw("all", buffers.getBuffer(pack ? STUMP_PACK : STUMP), light);
        }
        stack.popPose();
    }

    static PlayerSkin skin(Ending ending) {
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(ending.owner());
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(ending.owner());
    }

    /** Whoever is being drawn has no head and no arms any more. */
    private static boolean robbed;

    /** And this arm is somewhere else. */
    @javax.annotation.Nullable static String missing;
    /** The same for more than one, see ArmRenderer.lying. */
    static final java.util.Set<String> without = new java.util.HashSet<>();
    /** Who died without one. By the time they are looked at they may have both again. */
    private static final Map<Ending, String> WITHOUT = new java.util.WeakHashMap<>();

    private static boolean gone(String part, boolean headless) {
        return part.equals(missing) || without.contains(part) || part.equals("head") && (headless || robbed) || robbed && part.startsWith("arm");
    }

    private static boolean pack() {
        return ShaderPacks.plain() || hideShader == null || meltShader == null || InkhoundRenderer.fleshShader == null;
    }

    private static Hide hide(PlayerSkin skin) {
        int slim = skin.model() == PlayerSkin.Model.SLIM ? 1 : 0;
        if (HIDES[slim] == null) HIDES[slim] = new Hide(slim == 1, bones);
        return HIDES[slim];
    }

    private static void hide(Hide hide, Armor armor, PlayerSkin skin, HoundPose pose, Hide.Look look, PoseStack.Pose at, MultiBufferSource buffers, int light, boolean headless, Armor.Run run) {
        boolean pack = pack();
        Hide.Look below = look;
        hide.skin(pose, bones);
        if (pack) look = plain(look);
        run.move(hide.rest, hide.skinned, 6);
        SeeperRenderer.place(hide.skinned, at.pose(), at.normal());
        VertexConsumer out = pack ? cut(buffers.getBuffer(PACK.apply(skin.texture()))) : buffers.getBuffer(HIDE.apply(skin.texture()));
        for (var layer : List.of(hide.under, hide.over)) for (String part : Hide.PARTS)
            if (!gone(part, headless) && !(armor.enclosed && part.equals("head")) && !(layer == hide.over && armor.bare.contains(part))) hide.draw(layer.get(part), out, light, look);
        if (out instanceof Cut c) c.flush();
        armor.draw(pose, hide.pressed, below, true, at, buffers, light, part -> gone(part, headless), headless, run);
    }

    private static void flesh(HoundPose pose, Hide.Look look, PoseStack.Pose at, MultiBufferSource buffers, int light, boolean headless, Consumer<float[]> run) {
        flesh(flayed, pose, look, at, buffers, light, headless, run);
    }

    private static void flesh(HoundMesh flayed, HoundPose pose, Hide.Look look, PoseStack.Pose at, MultiBufferSource buffers, int light, boolean headless, Consumer<float[]> run) {
        boolean pack = pack();
        flayed.skin(pose, HERE, UPRIGHT);
        run.accept(flayed.skinned());
        SeeperRenderer.place(flayed.skinned(), at.pose(), at.normal());
        VertexConsumer out = pack ? cut(buffers.getBuffer(FLAYED_PACK)) : buffers.getBuffer(FLAYED);
        if (pack) look = plain(look);
        for (String part : Hide.PARTS) if (!gone(part, headless)) flayed.draw(part, out, light, look);
        if (out instanceof Cut c) c.flush();
    }

    /** Where a part of them turns: the neck, the shoulders, the waist. In the space of the skeleton. */
    static Vector3f pivot(String part, PlayerSkin skin) {
        return switch (part) {
            case "head" -> new Vector3f(0, 8 * Hide.U, 0);
            case "torso" -> new Vector3f(0, -Hide.U, 0);
            default -> new Vector3f((part.endsWith("l") ? 1 : -1) * Hide.U * (skin.model() == PlayerSkin.Model.SLIM ? 5.5f : 6), 7 * Hide.U, 0);
        };
    }

    /** One part of somebody, torn off and somewhere else. For what the Outgrowth wears. */
    static void wear(PlayerSkin skin, String part, Vector3f at, Quaternionf turn, float size, PoseStack.Pose view, MultiBufferSource buffers, int light) {
        wear(skin, Armor.NONE, part, at, turn, size, view, buffers, light);
    }

    /** The same, with what they had on it. */
    static void wear(PlayerSkin skin, Armor armor, String part, Vector3f at, Quaternionf turn, float size, PoseStack.Pose view, MultiBufferSource buffers, int light) {
        boolean pack = pack(), back = part.equals("torso"), head = part.equals("head");
        Hide hide = hide(skin);
        Matrix4f m = new Matrix4f(view.pose()).translate(at.x, at.y, at.z).rotate(turn).scale(size).translate(pivot(part, skin).negate());
        Matrix3f n = new Matrix3f(view.normal()).rotate(turn);
        for (int layer = 0; layer < 2; layer++) {
            boolean flesh = layer == 0;
            if (flesh && back) continue; // that is only the skin
            Hide.Look look = new Hide.Look() {
                @Override
                public int color(float x, float y, float z) {
                    float rag = 0.022f * Mth.sin(x * 47 + z * 31) + 0.014f * Mth.sin(x * 83 - z * 67 + 1), gone;
                    if (head) gone = flesh ? 0 : (0.50f + rag - y) * 9;
                    else if (back) gone = Math.max((z + 0.05f + rag) * 14, Math.max((Math.abs(x) - 0.19f + rag) * 12, (0.03f + rag * 2 - y) * 9));
                    else gone = flesh ? 0 : (y - 0.38f + rag) * 9;
                    if (!flesh && !back) gone = Math.max(gone, 0.55f * (Mth.sin(x * 23 + 2) * Mth.sin(y * 19 + z * 27) - 0.45f)); // and what it has rubbed through
                    return (int) (255 * Mth.clamp(gone, 0, 1)) << 24 | (int) (255 * (x * 0.5f + 0.5f)) << 16 | (int) (255 * (y * 0.5f + 0.5f)) << 8 | (int) (255 * (z * 0.5f + 0.5f));
                }

                @Override
                public int mark(float x, float y, float z) {
                    float wet = head ? 1.4f - (y - 0.4687f) * 4.5f : back ? 0.75f : 1.3f - (0.4687f - y) * 2.4f;
                    return (int) (255 * Mth.clamp(wet, 0.15f, 1)) | (int) (255 * 0.22f) << 16;
                }
            };
            Hide.Look below = look;
            if (pack) look = plain(look);
            if (flesh) {
                move(flayed.made(), flayed.skinned(), m, n);
                VertexConsumer out = pack ? cut(buffers.getBuffer(FLAYED_PACK)) : buffers.getBuffer(FLAYED);
                flayed.draw(part, out, light, look);
                if (out instanceof Cut c) c.flush();
            } else {
                move(hide.rest, hide.skinned, m, n);
                VertexConsumer out = pack ? cut(buffers.getBuffer(PACK.apply(skin.texture()))) : buffers.getBuffer(HIDE.apply(skin.texture()));
                if (!(armor.enclosed && head)) {
                    hide.draw(hide.under.get(part), out, light, look);
                    if (!armor.bare.contains(part)) hide.draw(hide.over.get(part), out, light, look);
                }
                if (out instanceof Cut c) c.flush();
                armor.part(part, 0, m, n, below, buffers, light);
            }
        }
    }

    /** Where to draw somebody's skin on something that has its own shape. */
    static void drape(PlayerSkin skin, MultiBufferSource buffers, java.util.function.BiConsumer<VertexConsumer, java.util.function.UnaryOperator<Hide.Look>> draw) {
        boolean pack = pack();
        VertexConsumer out = pack ? cut(buffers.getBuffer(PACK.apply(skin.texture()))) : buffers.getBuffer(HIDE.apply(skin.texture()));
        draw.accept(out, look -> pack ? plain(look) : look);
        if (out instanceof Cut c) c.flush();
    }

    private static void move(float[] rest, float[] to, Matrix4f m, Matrix3f n) {
        Vector3f p = new Vector3f();
        for (int i = 0; i < to.length / 6; i++) {
            int r = i * 8, s = i * 6;
            m.transformPosition(p.set(rest[r], rest[r + 1], rest[r + 2]));
            to[s] = p.x;
            to[s + 1] = p.y;
            to[s + 2] = p.z;
            n.transform(p.set(rest[r + 3], rest[r + 4], rest[r + 5]));
            to[s + 3] = p.x;
            to[s + 4] = p.y;
            to[s + 5] = p.z;
        }
    }

    private static void bones(HoundPose pose, PoseStack.Pose at, MultiBufferSource buffers, int light, boolean headless) {
        bones.skin(pose, at.pose(), at.normal());
        VertexConsumer out = buffers.getBuffer(pack() ? BONES_PACK : BONES);
        for (String part : Hide.PARTS) if (!gone(part, headless)) bones.draw(part, out, light);
    }

    /** Whoever is dead and still in there. */
    static void digested(LastMoments.Scene scene, Digestion how, float t, PlayerSkin skin, Armor armor, HoundPose pose, PoseStack.Pose at, MultiBufferSource buffers, int light, boolean headless) {
        Hide hide = hide(skin);
        hide.pressed = how == Digestion.SNAKE ? Digestion.pressed(t) : 0;
        boolean runs = how != Digestion.TEETH;
        if (how.skin(t)) hide(hide, armor.off(), skin, pose, scene.look(t, false), at, buffers, light, headless, (rest, v, n) -> {
            if (runs) scene.run(rest, v, t, false);
        });
        if (how.raw(t)) flesh(pose, scene.look(t, true), at, buffers, light, headless, v -> {
            if (runs) scene.run(flayed.made(), v, t, true);
        });
        if (how.bare(t)) bones(pose, at, buffers, light, headless);
        armor.draw(pose, hide.pressed, null, false, at, buffers, light, part -> gone(part, headless), headless, null);
        hide.pressed = 0;
    }

    /** Whoever is not dead yet, seen by themselves. */
    static void alive(Digestion how, float t, float hurt, PlayerSkin skin, Armor armor, HoundPose pose, PoseStack.Pose at, MultiBufferSource buffers, int light) {
        Hide hide = hide(skin);
        hide.pressed = 0;
        if (hurt > 0.05f) flesh(pose, how.look(t, false, hurt, true), at, buffers, light, true, v -> {});
        hide(hide, armor.off(), skin, pose, how.look(t, false, hurt, false), at, buffers, light, true, (rest, v, n) -> {});
        armor.draw(pose, 0, null, false, at, buffers, light, part -> gone(part, true), true, null);
    }

    /** Whoever a Lodger has, alive. wet: how much of the blood on them is to be seen, from the feet up. */
    static void held(PlayerSkin skin, Armor armor, HoundPose pose, float wet, PoseStack.Pose at, MultiBufferSource buffers, int light, boolean headless, Consumer<float[]> run) {
        Hide hide = hide(skin);
        hide.pressed = 0;
        hide(hide, armor, skin, pose, new Hide.Look() {
            @Override
            public int color(float x, float y, float z) {
                return (int) (255 * (x * 0.5f + 0.5f)) << 16 | (int) (255 * (y * 0.5f + 0.5f)) << 8 | (int) (255 * (z * 0.5f + 0.5f));
            }

            @Override
            public int mark(float x, float y, float z) {
                return Math.abs(x) > 0.2355f && y > -0.24f ? 0 : (int) (255 * Mth.clamp(wet * 1.3f - 0.4f - y * 1.4f + 0.12f * Mth.sin(x * 40 + z * 31), 0, 1));
            }
        }, at, buffers, light, headless, (rest, v, n) -> run.accept(v));
    }

    /** Whoever is on a table, or lies where they fell. hole: how much of it is gone at a place. Chest draws what is in there. */
    static void patient(PlayerSkin skin, Armor armor, HoundPose pose, Hole hole, PoseStack.Pose at, MultiBufferSource buffers, int light, boolean headless, java.util.function.BiConsumer<float[], float[]> run) {
        Hide hide = hide(skin);
        hide.pressed = 0;
        hide(hide, armor, skin, pose, new Hide.Look() {
            @Override
            public int color(float x, float y, float z) {
                return (int) (255 * Mth.clamp(hole.gone(x, y, z), 0, 1)) << 24 | (int) (255 * (x * 0.5f + 0.5f)) << 16 | (int) (255 * (y * 0.5f + 0.5f)) << 8 | (int) (255 * (z * 0.5f + 0.5f));
            }

            @Override
            public int mark(float x, float y, float z) {
                return 0;
            }
        }, at, buffers, light, headless, (rest, v, n) -> run.accept(rest, v));
    }

    interface Hole {
        float gone(float x, float y, float z);
    }

    /** A torn-off piece of somebody. */
    static void scrap(Vector3f where, Quaternionf turn, float size, PoseStack.Pose at, MultiBufferSource buffers, int light) {
        stumpPose.globalRotation[0].set(turn);
        stumpPose.globalPosition[0].zero();
        stump.skin(stumpPose, new Matrix4f(at.pose()).translate(where).scale(size * 2), at.normal());
        stump.draw("all", buffers.getBuffer(pack() ? STUMP_PACK : STUMP), light);
    }

    /** With a shader pack there is only the ordinary look, so what is going goes a triangle at a time. */
    private static Hide.Look plain(Hide.Look look) {
        return new Hide.Look() {
            @Override
            public int color(float x, float y, float z) {
                float going = (look.color(x, y, z) >>> 24) / 255f;
                double n = Math.sin(Math.floor(x * 30) * 12.99 + Math.floor(y * 30) * 78.23 + Math.floor(z * 30) * 37.72) * 43758.5;
                int mark = look.mark(x, y, z), ice = mark >>> 24 & 127;
                if (mark < 0) { // iron, and while it runs it is at least orange
                    float over = Math.min(1, ice / 63f), cold = Mth.clamp((ice - 63) / 64f, 0, 1);
                    return 0xFF000000 | (int) (255 - over * 190 * cold) << 16 | (int) (255 - over * Mth.lerp(cold, 140, 198)) << 8 | (int) (255 - over * Mth.lerp(cold, 220, 200));
                }
                // the ordinary look can at least be the right colour
                return going > 0.15 + 0.85 * (n - Math.floor(n)) ? 0 : 0xFF000000 | 255 - ice * 100 / 127 << 16 | 255 - ice * 60 / 127 << 8 | 255 - ice * 25 / 127;
            }

            @Override
            public int mark(float x, float y, float z) {
                return OverlayTexture.NO_OVERLAY;
            }
        };
    }

    private static VertexConsumer cut(VertexConsumer out) {
        return new Cut(out);
    }

    /** Leaves out every triangle that has a corner with no colour. */
    private static final class Cut implements VertexConsumer {
        private final VertexConsumer out;
        private final float[][] at = new float[3][8];
        private final int[][] how = new int[3][3];
        private int n;

        Cut(VertexConsumer out) {
            this.out = out;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            at[n] = new float[] {x, y, z, u, v, nx, ny, nz};
            how[n] = new int[] {color, overlay, light};
            if (++n == 3) flush();
        }

        void flush() {
            if (n == 3 && how[0][0] != 0 && how[1][0] != 0 && how[2][0] != 0)
                for (int i = 0; i < 3; i++) out.addVertex(at[i][0], at[i][1], at[i][2], how[i][0], at[i][3], at[i][4], how[i][1], how[i][2], at[i][5], at[i][6], at[i][7]);
            n = 0;
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setUv(float u, float v) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setUv1(int u, int v) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setUv2(int u, int v) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setNormal(float x, float y, float z) { throw new UnsupportedOperationException(); }
    }

    @Override
    protected boolean shouldShowName(Ending ending) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Ending ending) {
        return texture("bones");
    }

    private static final Function<ResourceLocation, RenderType> HIDE = Util.memoize(Types::hide), PACK = Util.memoize(Types::pack);

    private static final class Types extends RenderStateShard {
        private Types() {
            super("halcyon_ending", () -> {}, () -> {});
        }

        private static RenderType make(String name, RenderType.CompositeState state) {
            return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1 << 20, true, false, state);
        }

        static RenderType hide(ResourceLocation skin) {
            return make("halcyon_hide", RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> hideShader)).setTextureState(new TextureStateShard(skin, false, false))
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).createCompositeState(true));
        }

        static RenderType pack(ResourceLocation skin) {
            return make("halcyon_hide_pack", RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER).setTextureState(new TextureStateShard(skin, false, false))
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        }

        static RenderType melt() {
            return make("halcyon_melt", RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(() -> meltShader)).setTextureState(new TextureStateShard(Halcyon.id("hd/flayed"), false, false))
                    .setTexturingState(new TexturingStateShard("halcyon_melt_maps", () -> {
                        RenderSystem.setShaderTexture(3, Halcyon.id("hd/flayed_n"));
                        RenderSystem.setShaderTexture(4, Halcyon.id("hd/flayed_s"));
                    }, () -> {}))
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).createCompositeState(true));
        }
    }
}
