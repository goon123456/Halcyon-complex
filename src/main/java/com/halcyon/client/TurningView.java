package com.halcyon.client;

import com.halcyon.entity.Ending;
import com.halcyon.lift.Turning;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** {@link Turning} for those who stand by: they hold up an arm and look at it, it goes black to the shoulder, and their knees begin to give. The times are those of {@link Daylight}. */
public final class TurningView {
    /** Who, and how far they are. */
    private static final Map<Integer, Integer> ALL = new HashMap<>();
    /** How long the others cannot help but look. */
    private static final int STARE = 44;
    private static int stare;
    private static int at = -1;
    /** Ticks since they died, below nothing while they live, and where. */
    private static int dead = -1;
    @Nullable private static Vec3 lies;

    private TurningView() {}

    static void on(int who) {
        ALL.put(who, Turning.FROM);
        at = who;
        stare = STARE;
        dead = -1;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (ALL.isEmpty() && dead < 0 || mc.isPaused()) return;
        if (mc.level == null || mc.player == null) {
            ALL.clear();
            dead = -1;
            return;
        }
        ALL.replaceAll((who, t) -> t + 1);
        ALL.entrySet().removeIf(e -> {
            boolean gone = !(mc.level.getEntity(e.getKey()) instanceof LivingEntity it) || !it.isAlive();
            if (gone && e.getKey() == at && e.getValue() > Turning.FROM + Turning.LASTS - 20) dead = 0;
            return gone || e.getValue() > Turning.FROM + Turning.LASTS + 10;
        });
        LocalPlayer me = mc.player;
        if (mc.level.getEntity(at) instanceof LivingEntity it && it.isAlive() && dead < 0) lies = it.position();
        if (dead >= 0 && ++dead > Ending.BURST + 30) dead = -1;
        boolean looks = dead < 0 ? stare-- > 0 : dead < 30 || dead > Ending.BURST - 14 && dead < Ending.BURST + 14; // as they go down, and as it comes out of them
        if (!looks || lies == null || Daylight.playing() || !me.isAlive() || lies.distanceTo(me.position()) > 12) return;
        look(me, lies.add(0, dead < 0 ? 1.37 : 0.6, 0), stare > STARE - 6 ? 0.06f : 0.16f);
    }

    /** Their head goes that way by itself, by so much of what is left. */
    static void look(LocalPlayer me, Vec3 at, float k) {
        Vec3 way = at.subtract(me.getEyePosition());
        me.turn(k * Mth.wrapDegrees((float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90 - me.getYRot()) / 0.15, k * ((float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG) - me.getXRot()) / 0.15);
    }

    /** For scripted checks: ticks since the last one stood up. */
    static int age() { return ALL.containsKey(at) ? ALL.get(at) - Turning.FROM : at < 0 ? -1 : Integer.MAX_VALUE; }

    private static float time(Entity who, float partial) {
        Integer t = ALL.get(who.getId());
        return t == null ? -1 : t + partial;
    }

    private static float ramp(float t, float a, float b) { return CureRenderer.ramp(t, a, b); }

    /** From mixin/HumanoidModelMixin.java. */
    public static void pose(HumanoidModel<?> model, LivingEntity who, float partial) {
        float t = time(who, partial);
        if (t < 0) return;
        boolean right = who.getMainArm() == HumanoidArm.RIGHT;
        ModelPart arm = right ? model.leftArm : model.rightArm, other = right ? model.rightArm : model.leftArm; // the same one as in their own eyes
        float up = ramp(t, Daylight.RAISE, Daylight.RAISE + 22), fear = ramp(t, Daylight.CREEP, Daylight.FULL), fail = ramp(t, Daylight.FAIL, Daylight.FAIL + 6), s = right ? 1 : -1, shake = fear * 0.05f;
        arm.xRot = Mth.lerp(up, arm.xRot, -1.62f + shake * Mth.sin(t * 2.7f));
        arm.yRot = Mth.lerp(up, arm.yRot, s * 0.42f + shake * Mth.sin(t * 3.3f));
        arm.zRot = Mth.lerp(up, arm.zRot, 0);
        other.xRot = Mth.lerp(fear, other.xRot, -0.35f);
        other.zRot = Mth.lerp(fear, other.zRot, s * 0.12f + shake * Mth.sin(t * 2.1f));
        model.head.xRot = Mth.lerp(up, model.head.xRot, 0.16f + 0.5f * fail);
        model.head.yRot = Mth.lerp(up, model.head.yRot, s * 0.12f) + shake * Mth.sin(t * 1.9f);
        model.head.zRot = 0;
        model.hat.copyFrom(model.head);
        if (model instanceof PlayerModel<?> p) {
            p.leftSleeve.copyFrom(p.leftArm);
            p.rightSleeve.copyFrom(p.rightArm);
        }
    }

    static void onLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model kind : event.getSkins()) if (event.getSkin(kind) instanceof PlayerRenderer renderer) renderer.addLayer(new Layer(renderer));
    }

    /** What is on the skin of that arm. */
    static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer who, float swing, float swingAmount, float partial, float age, float yaw, float pitch) {
            float t = time(who, partial);
            if (t < 0 || who.isInvisible()) return;
            PlayerModel<AbstractClientPlayer> model = getParentModel();
            boolean right = who.getMainArm() == HumanoidArm.RIGHT;
            ModelPart arm = right ? model.leftArm : model.rightArm, sleeve = right ? model.leftSleeve : model.rightSleeve;
            float grown = Daylight.grown(t);
            int frame = Mth.clamp(Mth.floor(grown), 0, Daylight.FRAMES - 1);
            boolean was = sleeve.visible;
            sleeve.copyFrom(arm);
            sleeve.visible = true;
            sleeve.render(stack, buffers.getBuffer(RenderType.entityTranslucent(Daylight.SKIN[frame])), light, OverlayTexture.NO_OVERLAY);
            float next = grown - frame;
            if (frame + 1 < Daylight.FRAMES && next > 0.02f) sleeve.render(stack, buffers.getBuffer(RenderType.entityTranslucent(Daylight.SKIN[frame + 1])), light, OverlayTexture.NO_OVERLAY, (int) (next * 255) << 24 | 0xFFFFFF);
            sleeve.visible = was;
        }
    }
}
