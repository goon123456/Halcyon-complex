package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.deco.WardBed;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Hurled;
import com.halcyon.entity.Patient;
import com.halcyon.entity.Ward;
import com.halcyon.entity.Ward.State;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The Ward: the one that stands up, whoever is still sewn to it, the faces it has kept, and before all that forty beds. */
public class WardRenderer extends EntityRenderer<Ward> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/ward_body.png");
    static HoundMesh body, bodyFar, patient, patientFar, bed, bedFar;
    static Mover.Skin skin, people, beds;
    private static HoundPose lying, tossed;
    private static final Tube THREAD = new Tube(9, 4);

    /** Where a face it has kept goes. */
    private static final Ward.Slot[] FACES = {
            new Ward.Slot("chest", -0.02f, 3.30f, 0.74f, 0.05f, 1, 0, 0, 0.02f, 1), new Ward.Slot("chest", 0.62f, 3.05f, 0.62f, -0.2f, 1, 0, 0.35f, 0.05f, 0.9f),
            new Ward.Slot("chest", -0.68f, 3.25f, 0.60f, 0.25f, 1, 0, -0.4f, 0.1f, 0.9f), new Ward.Slot("spine", -0.12f, 2.55f, 0.52f, -0.3f, 1, 0, 0, 0, 1),
            new Ward.Slot("spine", 0.34f, 2.62f, 0.48f, 0.3f, 1, 0, 0.3f, 0, 1), new Ward.Slot("chest", 0.05f, 3.62f, 0.66f, 0, 1, 0, 0, 0.3f, 1)};

    public WardRenderer(EntityRendererProvider.Context context) {
        super(context);
        load(context);
    }

    private static void load(EntityRendererProvider.Context context) {
        body = Mover.load(context, "ward_body");
        bodyFar = Mover.load(context, "ward_body_far");
        patient = Mover.load(context, "ward_patient");
        patientFar = Mover.load(context, "ward_patient_far");
        bed = Mover.load(context, "ward_bed");
        bedFar = Mover.load(context, "ward_bed_far");
        skin = Mover.Skin.of("ward_body");
        people = Mover.Skin.of("ward_patient");
        beds = Mover.Skin.of("ward_bed");
        lying = new HoundPose(patient);
        tossed = new HoundPose(bed);
    }

    private static float ramp(float t, float a, float b) {
        return Spatter.ramp(t, a, b);
    }

    /** The mesh for this distance, in a pose that fits all of them. */
    private static void draw(HoundMesh near, HoundMesh far, boolean away, HoundPose pose, Mover.Skin look, PoseStack stack, MultiBufferSource buffers, int light) {
        HoundMesh m = away ? far : near;
        m.skin(pose, stack.last().pose(), stack.last().normal());
        m.draw("all", buffers.getBuffer(look.type()), light);
    }

    @Override
    public void render(Ward w, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        State state = w.state();
        float t = Math.max(0, w.clientStateAge - 1 + partial), time = w.tickCount + partial;
        LastMoments.Scene scene = LastMoments.with(w);
        if (state == State.BEDS || state == State.RISE) hall(w, state == State.RISE ? t : -1, time, partial, stack, buffers);
        if (state == State.BEDS || state == State.RISE && t < 22) return;
        Mover m = Mover.of(w.clientAnimation, body, w.getId());
        w.clientAnimation = m;
        boolean dead = w.deathTime > 0;
        float falls = ShowingView.falls(w, partial);
        m.move(time, w.getPosition(partial), dead ? falls < 0 ? 103 : 100 : scene != null ? scene.outside(partial) ? 102 : 101 : state.ordinal(), state == State.KNEEL ? 14 : 5, x -> {
            if (dead && falls < 0) x.play("kneel", time);
            else if (dead) x.play("death", ShowingView.held(w) ? 14 + falls : falls); // it is on its knees already
            else if (scene != null) x.play(scene.outside(partial) ? "idle" : "hold", time);
            else switch (state) {
                case RISE -> x.play("rise", t);
                case SWEEP, HURL -> x.play("sweep", t);
                case SLAM -> x.play("slam", t);
                case SNATCH -> x.play("snatch", t);
                case SEW -> x.play("hold", t);
                case GATHER, ROUSE -> x.play("gather", t);
                case CHARGE -> {
                    if (t < Ward.RUNS) x.play("gather", t);
                    else x.gait(0.10f, 0.26f);
                }
                case KNEEL -> x.play("kneel", t);
                default -> x.gait(0.10f, 0.26f);
            }
        });
        if (!dead) m.flinch(w.clientFlinchAge + partial, state == State.KNEEL ? 0.2f : 0.5f);
        WardScene.pose(w, m.pose, partial);
        m.pose.solve();
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, w.yBodyRotO, w.yBodyRot)));
        Vec3 here = w.getPosition(partial);
        light = LevelRenderer.getLightColor(w.level(), BlockPos.containing(here.x, here.y + 2.5, here.z));
        boolean away = Mover.beyond(here, 17);
        draw(body, bodyFar, away, m.pose, skin, stack, buffers, light);
        float all = state == State.RISE ? ramp(t, 30, 80) : 1;
        for (int i = 0; i < Ward.SLOTS.length; i++) {
            if (!w.on(i) || i >= all * Ward.SLOTS.length) continue;
            if (i < 3 && scene != null) continue; // they have made room
            Ward.Slot s = Ward.SLOTS[i];
            stack.pushPose();
            m.onto(stack, s.bone(), s.x(), s.y(), s.z(), new Vector3f(s.ux(), s.uy(), s.uz()), new Vector3f(s.nx(), s.ny(), s.nz()));
            stack.translate(0, -1.2f, 0.07f);
            String clip = "cling" + i % 3;
            lying.clip(clip, (time / 20 / patient.clips.get(clip).seconds() + i * 0.29f) % 1, 1);
            if (dead) lying.turn("head", 30 * ramp(falls, 10, 60), 0, 20);
            lying.solve();
            draw(patient, patientFar, away || Mover.beyond(here, 9), lying, people, stack, buffers, light);
            stack.popPose();
        }
        List<UUID> kept = w.faces();
        for (int i = 0; i < kept.size() && i < FACES.length; i++) {
            if (scene != null && kept.get(i).equals(scene.ending.owner())) continue; // it is not on yet
            Ward.Slot s = FACES[i];
            face(m, s, kept.get(i), time + i * 31, dead, stack, buffers, light);
        }
        if (state == State.HURL && t < Ward.SWUNG && t > 3) { // it takes one of its own
            stack.pushPose();
            Vector3f p = m.place("grip_l", 1.65f, 0.35f, 0.45f);
            stack.translate(p.x, p.y, p.z);
            stack.mulPose(m.pose.globalRotation[body.bone.get("grip_l")]);
            stack.mulPose(Axis.XP.rotationDegrees(70));
            stack.translate(0, -0.5f, 0);
            draw(bed, bedFar, away, still(), beds, stack, buffers, light);
            stack.popPose();
        }
        stack.popPose();
        super.render(w, yaw, partial, stack, buffers, light);
    }

    /** One of those it has kept. It is alive in the way that they all are. */
    static void face(Mover m, Ward.Slot s, UUID who, float time, boolean dead, PoseStack stack, MultiBufferSource buffers, int light) {
        stack.pushPose();
        m.onto(stack, s.bone(), s.x(), s.y(), s.z(), new Vector3f(s.ux(), s.uy(), s.uz()), new Vector3f(s.nx(), s.ny(), s.nz()));
        float look = dead ? 0 : Mth.sin(time * 0.043f) + 0.5f * Mth.sin(time * 0.11f + 1);
        EndingRenderer.wear(ArmRenderer.skin(who), "head", new Vector3f(0, -0.20f, -0.17f), new Quaternionf().rotateYXZ(0.16f * look, dead ? 0.3f : 0.09f * Mth.sin(time * 0.07f), 0.10f * look), 1.12f, stack.last(), buffers, light);
        for (int i = 0; i < 11; i++) { // what it is held on with
            float a = i * Mth.TWO_PI / 11 + 0.2f, r = 0.27f;
            stitch(new Vector3f(Mth.sin(a) * r * 0.78f, Mth.cos(a) * r + 0.06f, 0.03f), new Vector3f(Mth.sin(a) * r * 1.35f, Mth.cos(a) * r * 1.3f + 0.06f, -0.03f), 0.05f, stack, buffers, light);
        }
        stack.popPose();
    }

    /** One thread from here to there, over whatever is between. */
    static void stitch(Vector3f a, Vector3f b, float over, PoseStack stack, MultiBufferSource buffers, int light) {
        for (int i = 0; i < THREAD.rings; i++) {
            float u = i / (THREAD.rings - 1f);
            new Vector3f(a).lerp(b, u, THREAD.line[i]).add(0, 0, over * Mth.sin(u * Mth.PI));
            THREAD.thick[i] = 0.0045f;
            THREAD.light[i] = light;
        }
        THREAD.draw(THREAD.rings, 1, 0, 0xFF1A1210, stack.last(), buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? InkhoundRenderer.Types.pack("longman_arm", Halcyon.id("textures/entity/longman_arm.png")) : InkhoundRenderer.Types.flesh("longman_arm")));
    }

    private static HoundPose still() {
        tossed.clip("idle", 0, 1);
        tossed.solve();
        return tossed;
    }

    // ------------------------------------------------------------------ the hall before

    /** @param t how long it has been getting up, or -1 */
    private static void hall(Ward w, float t, float time, float partial, PoseStack stack, MultiBufferSource buffers) {
        if (t < 0 && w.tickCount - w.clientLooked > (w.clientBeds.isEmpty() ? 10 : 60)) {
            w.clientLooked = w.tickCount;
            w.clientBeds = Ward.beds(w.level(), w.blockPosition());
            w.clientFacing.clear();
            for (BlockPos p : w.clientBeds) w.clientFacing.add(w.level().getBlockState(p).getValue(WardBed.FACING));
        }
        Vec3 here = w.getPosition(partial);
        for (int i = 0; i < w.clientBeds.size(); i++) {
            BlockPos p = w.clientBeds.get(i);
            Direction way = w.clientFacing.get(i);
            float seed = i * 1.7f, begins = t < 0 ? 1e9f : (float) Math.max(0, Math.sqrt(p.distSqr(w.blockPosition())) - 2) / 0.45f, k = ramp(t, begins, begins + 26);
            if (k >= 1) continue;
            Vec3 at = Vec3.atBottomCenterOf(p).add(way.getOpposite().getStepX() * 0.5, 0, way.getOpposite().getStepZ() * 0.5).subtract(here);
            boolean away = Mover.beyond(at.add(here), 8);
            int light = LevelRenderer.getLightColor(w.level(), p.above());
            stack.pushPose();
            float in = k * k, shake = t < 0 ? 0 : ramp(t, 0, 8) * (1 - k) * 0.03f;
            stack.translate(at.x * (1 - in) + shake * Mth.sin(time * 2.3f + seed), (0.2f + 1.5f * Mth.sin(seed) * Mth.sin(seed)) * in + 0.9f * Mth.sin(k * Mth.PI) * k, at.z * (1 - in) + shake * Mth.sin(time * 2.9f + seed));
            stack.mulPose(Axis.YP.rotationDegrees(-way.toYRot() + 60 * in * Mth.sin(seed)));
            stack.mulPose(Axis.XP.rotationDegrees(-95 * k * (0.6f + 0.4f * Mth.sin(seed * 2))));
            stack.mulPose(Axis.ZP.rotationDegrees(70 * in * Mth.sin(seed * 3)));
            stack.scale(1 - 0.45f * in, 1 - 0.45f * in, 1 - 0.45f * in);
            tossed.clip("idle", (time / 80 + seed) % 1, 1);
            float sits = WardScene.sits(w, partial);
            if (sits > 0) tossed.turn("breast", 9 * sits, 0, 0);
            else if (t >= 0) tossed.clip("wake", ramp(t, begins * 0.4f, begins * 0.4f + 16), ramp(t, 0, 4));
            tossed.solve();
            draw(bed, bedFar, away, tossed, beds, stack, buffers, light);
            if (sits > 0) sitting(sits, seed, time, away, stack, buffers, light);
            stack.popPose();
        }
    }

    /** One of them, upright out of the sheets. In the space of the bed, which has its pillow at the far end of z. */
    private static void sitting(float up, float seed, float time, boolean away, PoseStack stack, MultiBufferSource buffers, int light) {
        for (Quaternionf q : lying.rotation) q.identity();
        lying.root.set(0, 0, 0);
        float over = 1.1f * Mth.sin(Math.min(1, up * 1.1f) * Mth.PI) * up, back = -84 * (1 - up) + 9 * over;
        lying.turn("spine", back * 0.55f, 0, 0);
        lying.turn("chest", back * 0.45f, 0, 2 * Mth.sin(seed * 5));
        lying.turn("neck", 14 * (1 - up) - 6 * up, 0, 0);
        lying.turn("head", 4 * up, 0, (9 * Mth.sin(seed * 3) + 1.5f * Mth.sin(time * 1.7f + seed)) * up);
        lying.turn("jaw", 16 * up + 6 * Mth.sin(seed * 2) * up, 0, 0);
        for (int way = -1; way <= 1; way += 2) {
            String s = way > 0 ? "_l" : "_r";
            lying.turn("thigh" + s, -90, 0, 0);
            lying.turn("arm" + s, 6 * Mth.sin(seed + way), 0, -way * 26);
            lying.turn("fore" + s, -14 * up, 0, -way * 12);
        }
        lying.solve();
        stack.pushPose();
        stack.translate(0, 0.50f + 0.06f * up, 0.02f);
        stack.mulPose(Axis.YP.rotationDegrees(180));
        stack.translate(0, -patient.rest[patient.bone.get("pelvis")].y, 0);
        draw(patient, patientFar, away, lying, people, stack, buffers, light);
        stack.popPose();
    }

    // ------------------------------------------------------------------ their last moments

    /** The threads through them. In the space of the Ending. */
    static void sewing(LastMoments.Scene scene, HoundPose pose, float t, PoseStack stack, MultiBufferSource buffers, int light) {
        int n = 0;
        for (int s : Ending.STITCHES) if (t > s) n++;
        String[] bones = {"chest", "arm_l", "arm_r", "chest", "leg_l", "chest", "leg_r", "chest", "arm_l", "arm_r"};
        for (int i = 0; i < n; i++) {
            Vector3f from = new Vector3f(pose.globalPosition[EndingRenderer.bones.bone.get(bones[i])]);
            float pull = 1 - 0.6f * ramp(t, Ending.STITCHES[i], Ending.STITCHES[i] + 5);
            for (int k = 0; k < 4; k++) {
                float a = i * 2.4f + k * 1.3f;
                Vector3f to = new Vector3f(from).add(0.55f * pull * Mth.sin(a), 0.5f * pull * Mth.cos(a), 0);
                to.z = Ending.SKIN_AT;
                Vector3f in = new Vector3f(from).add(0.10f * Mth.sin(a), 0.12f * Mth.cos(a), -0.12f);
                stitch(in, to, -0.10f, stack, buffers, light);
            }
        }
    }

    @Override protected boolean shouldShowName(Ward w) { return false; }
    @Override public ResourceLocation getTextureLocation(Ward w) { return TEXTURE; }

    // ------------------------------------------------------------------ those that have come off

    public static class OnTheirOwn extends EntityRenderer<Patient> {
        public OnTheirOwn(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.45f;
        }

        @Override
        public void render(Patient p, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            if (patient == null) return;
            Mover m = Mover.of(p.clientAnimation, patient, p.getId());
            p.clientAnimation = m;
            float t = Math.max(0, p.clientStateAge - 1 + partial);
            boolean dead = p.deathTime > 0;
            m.move(p.tickCount + partial, p.getPosition(partial), dead ? 100 : p.stateIndex(), 5, x -> {
                if (dead) x.play("death", p.deathTime - 1 + partial);
                else switch (p.state()) {
                    case THROWN -> x.play("thrown", t);
                    case LIE -> x.play("lie", x.time);
                    case CLUTCH -> x.play("clutch", t);
                    default -> x.pose.clip("crawl", x.covered("crawl"), 1);
                }
            });
            if (!dead) { // hit, they only jerk
                float f = ramp(p.clientFlinchAge + partial, 0, 2) * (1 - ramp(p.clientFlinchAge + partial, 2, 9));
                m.pose.turn("chest", -10 * f, 12 * f, 0);
                m.pose.turn("head", -14 * f, 0, 20 * f);
            }
            m.pose.solve();
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot)));
            draw(patient, patientFar, Mover.beyond(p.position(), 12), m.pose, people, stack, buffers, light);
            stack.popPose();
            super.render(p, yaw, partial, stack, buffers, light);
        }

        @Override protected boolean shouldShowName(Patient p) { return false; }
        @Override public ResourceLocation getTextureLocation(Patient p) { return TEXTURE; }
    }

    /** A bed on its way to somebody. */
    public static class Thrown extends EntityRenderer<Hurled> {
        public Thrown(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.7f;
        }

        @Override
        public void render(Hurled h, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            if (bed == null) return;
            float air = h.tickCount - h.landed + (h.down() ? 0 : partial), on = h.down() ? ramp(h.landed + partial, 0, 6) : 0, spin = (h.getId() % 7 - 3) * 6;
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(-h.getYRot() + spin * 3));
            stack.translate(0, 0.45f, 0);
            float tumble = Mth.lerp(on, air * 21 % 360, 90 * Math.round(air * 21 % 360 / 90)); // on whichever side is nearest
            stack.mulPose(Axis.XP.rotationDegrees(tumble));
            stack.mulPose(Axis.ZP.rotationDegrees(spin * (1 - on)));
            stack.translate(0, -0.45f, 0);
            tossed.clip("idle", 0, 1);
            tossed.solve();
            draw(bed, bedFar, Mover.beyond(h.position(), 14), tossed, beds, stack, buffers, light);
            stack.popPose();
        }

        @Override public ResourceLocation getTextureLocation(Hurled h) { return TEXTURE; }
    }
}
