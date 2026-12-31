package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Dog;
import com.halcyon.entity.Litter;
import com.halcyon.entity.Litter.State;
import com.halcyon.entity.Ward;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The Litter, whoever is still part of it, and those that are not. */
public class LitterRenderer extends EntityRenderer<Litter> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/litter_body.png");
    /** From the bone of a head to what is between its teeth, for each of the five. By art/creatures/litter.py. */
    private static final float[] SIZE = {3.5f, 2.7f, 2.7f, 2.35f, 2.5f}, PITCH = {4, 10, 18, 26, 2}, YAW = {0, 24, -26, 12, -20};
    private static final Vector3f[] MOUTH = new Vector3f[5];
    static HoundMesh body, bodyFar, dog, dogFar;
    static Mover.Skin skin, dogs;
    private static HoundPose lying;

    static {
        for (int i = 0; i < 5; i++) MOUTH[i] = new Vector3f(0, -0.045f, 0.19f).mul(SIZE[i]).rotateX(PITCH[i] * Mth.DEG_TO_RAD).rotateY(YAW[i] * Mth.DEG_TO_RAD);
    }

    public LitterRenderer(EntityRendererProvider.Context context) {
        super(context);
        body = Mover.load(context, "litter_body");
        bodyFar = Mover.load(context, "litter_body_far");
        dog = Mover.load(context, "litter_dog");
        dogFar = Mover.load(context, "litter_dog_far");
        skin = Mover.Skin.of("litter_body");
        dogs = Mover.Skin.of("litter_dog");
        lying = new HoundPose(dog);
    }

    private static void draw(HoundMesh mesh, HoundPose pose, Mover.Skin look, PoseStack stack, MultiBufferSource buffers, int light) {
        mesh.skin(pose, stack.last().pose(), stack.last().normal());
        mesh.draw("all", buffers.getBuffer(look.type()), light);
    }

    /** Where the teeth of that head are, in its own space. The pose has to be solved. */
    static Vector3f teeth(HoundPose pose, int head) {
        int b = body.bone.get("head" + head);
        return new Vector3f(MOUTH[head]).rotate(pose.globalRotation[b]).add(pose.globalPosition[b]);
    }

    /** The same, with the face of it turned that far up or down and to the side, whatever its neck does. */
    static void hold(HoundPose pose, int head, Vector3f to, float pitch, float yaw, float roll, float k) {
        if (k <= 0) return;
        int b = body.bone.get("head" + head);
        Quaternionf made = new Quaternionf().rotationY(YAW[head] * Mth.DEG_TO_RAD).rotateX(PITCH[head] * Mth.DEG_TO_RAD);
        Quaternionf want = new Quaternionf().rotationYXZ(yaw * Mth.DEG_TO_RAD, pitch * Mth.DEG_TO_RAD, roll * Mth.DEG_TO_RAD).mul(made.conjugate());
        Quaternionf goal = new Quaternionf(pose.globalRotation[b]).slerp(want, k);
        for (int round = 0; round < 3; round++) {
            pose.rotation[b].set(new Quaternionf(pose.globalRotation[body.parent[b]]).conjugate().mul(goal).normalize());
            pose.solve();
            if (round < 2) reach(pose, head, to, k);
        }
    }

    /** Bends a neck until the teeth of that head are there, or as near as it gets. */
    static void reach(HoundPose pose, int head, Vector3f to, float k) {
        if (k <= 0) return;
        Vector3f want = teeth(pose, head).lerp(to, k);
        for (int round = 0; round < 4; round++) for (String bone : new String[] {"nape", "neck"}) {
            int b = body.bone.get(bone + head), p = body.parent[b];
            Vector3f at = pose.globalPosition[b], from = teeth(pose, head).sub(at), goal = new Vector3f(want).sub(at);
            Quaternionf q = new Quaternionf().rotationTo(from, goal);
            q = new Quaternionf().slerp(q, round < 2 ? 0.6f : 1);
            pose.rotation[b].set(new Quaternionf(pose.globalRotation[p]).conjugate().mul(q).mul(pose.globalRotation[b]).normalize());
            pose.solve();
        }
    }

    @Override
    public void render(Litter e, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        State state = e.state();
        float t = Math.max(0, e.clientStateAge - 1 + partial), time = e.tickCount + partial;
        LastMoments.Scene scene = LastMoments.with(e);
        Mover m = Mover.of(e.clientAnimation, body, e.getId());
        e.clientAnimation = m;
        boolean dead = e.deathTime > 0;
        Vec3 here = e.getPosition(partial);
        float falls = ShowingView.falls(e, partial);
        m.move(time, here, dead ? falls < 0 ? 103 : 100 : scene != null ? 101 : state.ordinal(), state == State.WAKE ? 2 : 5, x -> {
            if (dead && falls < 0) x.play("idle", time);
            else if (dead) x.play("death", falls);
            else if (scene != null) x.play("pull", time);
            else switch (state) {
                case ASLEEP -> x.play("death", 72);
                case WAKE -> {
                    x.pose.clip("death", 1 - Spatter.ramp(t, 0, 40), 1);
                    HoundPose up = new HoundPose(x.mesh);
                    up.clip("idle", x.idle % 1, 1);
                    x.pose.blend(up, Spatter.ramp(t, 26, 46));
                }
                case BITE -> x.play("bite", t);
                case LEAP -> x.play("leap", t);
                case SHAKE -> x.play("shake", t);
                case SNATCH -> x.play("snatch", t);
                case PULL -> x.play("pull", t);
                case CALL -> x.play("call", t);
                case RAGE -> x.play("rage", time);
                default -> x.gait(0.11f, 0.26f);
            }
        });
        if (!dead) m.flinch(e.clientFlinchAge + partial, 0.45f);
        if (state == State.ASLEEP) m.pose.turn("spine", 1.6f * Mth.sin(time * 0.07f), 0, 0);
        if (!e.manned()) { // he hangs in there
            float k = Spatter.ramp(e.clientSilent + partial, 0, 14);
            m.pose.turn("man_chest", 30 * k, 0, 12 * k);
            m.pose.turn("man_head", 38 * k, 0, 24 * k);
        } else if (state == State.CALL) m.pose.turn("man_head", -8, 0, 0);
        LitterScene.before(e, m.pose, partial);
        m.pose.solve();
        LitterScene.after(e, m.pose, partial);
        if (scene != null) for (int i = 0; i < 4; i++) { // every one of them has something in its teeth
            Vector3f to = scene.held(i, partial);
            if (to != null) reach(m.pose, i, new Vector3f(-to.x, to.y, 2.35f - to.z), 1);
        }
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot)));
        light = LevelRenderer.getLightColor(e.level(), BlockPos.containing(here.x, here.y + 2, here.z));
        boolean away = Mover.beyond(here, 17);
        draw(away ? bodyFar : body, m.pose, skin, stack, buffers, light);
        for (int i = 0; i < Litter.SLOTS.length; i++) {
            if (!e.on(i)) continue;
            Ward.Slot s = Litter.SLOTS[i];
            stack.pushPose();
            m.onto(stack, s.bone(), s.x(), s.y(), s.z(), new Vector3f(s.ux(), s.uy(), s.uz()), new Vector3f(s.nx(), s.ny(), s.nz()));
            stack.mulPose(new Quaternionf(0, Mth.SQRT_OF_TWO / 2, Mth.SQRT_OF_TWO / 2, 0)); // it lies with its belly on the rest
            stack.scale(1.12f, 1.12f, 1.12f);
            stack.translate(0, -0.52f, 0.05f);
            String clip = "cling" + i % 2;
            boolean still = dead && falls > 30 || state == State.ASLEEP;
            lying.clip(clip, ((still ? i * 9 : time * (e.manned() ? 1 : 1.9f)) / 20 / dog.clips.get(clip).seconds() + i * 0.29f) % 1, 1);
            lying.solve();
            draw(away || Mover.beyond(here, 10) ? dogFar : dog, lying, dogs, stack, buffers, light);
            stack.popPose();
        }
        stack.popPose();
        super.render(e, yaw, partial, stack, buffers, light);
    }

    @Override protected boolean shouldShowName(Litter e) { return false; }
    @Override public ResourceLocation getTextureLocation(Litter e) { return TEXTURE; }

    public static class OnTheirOwn extends EntityRenderer<Dog> {
        public OnTheirOwn(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.42f;
        }

        @Override
        public void render(Dog d, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            if (dog == null) return;
            Mover m = Mover.of(d.clientAnimation, dog, d.getId());
            d.clientAnimation = m;
            float t = Math.max(0, d.clientStateAge - 1 + partial), hit = d.clientFlinchAge + partial;
            boolean dead = d.deathTime > 0;
            m.move(d.tickCount + partial, d.getPosition(partial), dead ? 100 : d.stateIndex(), 3, x -> {
                if (dead) x.play("death", d.deathTime - 1 + partial);
                else switch (d.state()) {
                    case FALL -> x.play("leap", t);
                    case BITE -> x.play("bite", t);
                    case LEAP -> x.play("leap", t);
                    case HANG -> x.play("hang", t);
                    default -> x.gait(0.05f, 0.17f);
                }
            });
            if (!dead) {
                if (d.state() == Dog.State.FERAL && hit < 16) m.pose.clip("bite", hit / 16, 1 - Spatter.ramp(hit, 12, 16));
                else m.flinch(hit, 0.7f);
            }
            m.pose.solve();
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, d.yBodyRotO, d.yBodyRot)));
            draw(Mover.beyond(d.position(), 13) ? dogFar : dog, m.pose, dogs, stack, buffers, light);
            stack.popPose();
            super.render(d, yaw, partial, stack, buffers, light);
        }

        @Override protected boolean shouldShowName(Dog d) { return false; }
        @Override public ResourceLocation getTextureLocation(Dog d) { return TEXTURE; }
    }
}
