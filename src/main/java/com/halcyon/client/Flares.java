package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Flare;
import com.halcyon.item.FlareItem;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Burning flares, in the hand and out of it: the stick, the glare at its end, sparks, smoke and the hiss. Their light is in Lights. */
public final class Flares {
    private static final ModelResourceLocation BURNING = ModelResourceLocation.standalone(Halcyon.id("item/flare_burning")), SPENT = ModelResourceLocation.standalone(Halcyon.id("item/flare_spent"));
    private static final ResourceLocation GLARE = Halcyon.id("textures/entity/flare_glare.png");
    /** Where the burning end is on the model, in blocks from its middle. */
    private static final float TIP = 0.345f;
    private static final Map<Integer, Hiss> hisses = new HashMap<>();

    private Flares() {}

    static void onModels(ModelEvent.RegisterAdditional event) {
        event.register(BURNING);
        event.register(SPENT);
    }

    /** 0 to 1 and a little over: struck, it flares up, and for its last ten seconds it sinks and stutters. */
    static float strength(long end, int seed, float partial) {
        Minecraft mc = Minecraft.getInstance();
        float left = end - mc.level.getGameTime() - partial;
        if (left <= 0) return 0;
        float now = mc.level.getGameTime() % 24000 + partial + seed * 7.3f;
        float still = 1 + 0.08f * Mth.sin(now * 0.93f) + 0.06f * Mth.sin(now * 2.17f + 1) + 0.05f * Mth.sin(now * 3.7f);
        if (left > 200) return still;
        float sink = 0.25f + 0.75f * left / 200;
        return still * sink * (Mth.sin(now * 0.51f) + Mth.sin(now * 0.83f) > 1.1f ? 0.35f : 1);
    }

    // ---- drawn

    private static void stick(boolean burning, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel whole = mc.getModelManager().getModel(burning ? BURNING : SPENT);
        ItemStack item = new ItemStack(FlareItem.item());
        stack.pushPose();
        stack.translate(-0.5f, -0.5f, -0.5f);
        for (BakedModel model : whole.getRenderPasses(item, true))
            for (RenderType type : model.getRenderTypes(item, true)) mc.getItemRenderer().renderModelLists(model, item, light, overlay, stack, ItemRenderer.getFoilBufferDirect(buffers, type, true, false));
        stack.popPose();
    }

    /** The same without a stick: where the stack is. */
    static void glow(PoseStack stack, MultiBufferSource buffers, Quaternionf facing, float size, float strength, int seed) {
        stack.pushPose();
        stack.translate(0, -TIP, 0);
        glare(stack, buffers, facing, size, strength, seed);
        stack.popPose();
    }

    /** Turned to whoever looks, from wherever the stick has been turned to. */
    private static void glare(PoseStack stack, MultiBufferSource buffers, Quaternionf facing, float size, float strength, int seed) {
        Matrix4f at = new Matrix4f(stack.last().pose());
        float scale = at.getColumn(1, new org.joml.Vector3f()).length();
        var middle = at.transformPosition(new org.joml.Vector3f(0, TIP, 0));
        VertexConsumer out = buffers.getBuffer(RenderType.eyes(GLARE));
        float now = Minecraft.getInstance().level.getGameTime() % 24000 + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        for (int i = 0; i < 2; i++) { // one turns against the other, so the rays are never still
            float s = size * scale * (i == 0 ? 1 : 0.62f) * (0.85f + 0.15f * strength), k = Mth.clamp(strength * (i == 0 ? 0.75f : 1), 0, 1);
            Matrix4f m = new Matrix4f().translate(middle).rotate(facing).rotateZ((i == 0 ? now * 0.031f : -now * 0.17f) + seed).scale(s);
            int r = (int) (255 * k), g = (int) (255 * k * (i == 0 ? 0.55f : 1)), b = (int) (255 * k * (i == 0 ? 0.5f : 1));
            for (int c = 0; c < 4; c++) {
                float x = c == 0 || c == 3 ? -1 : 1, y = c < 2 ? -1 : 1;
                out.addVertex(m, x, y, 0).setColor(r, g, b, 255).setUv(x * 0.5f + 0.5f, 0.5f - y * 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            }
        }
    }

    /** A lit one as an item. One that is not lit is an ordinary model. */
    static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        private BlockEntityWithoutLevelRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            Minecraft mc = Minecraft.getInstance();
            if (renderer == null) renderer = new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels()) {
                @Override
                public void renderByItem(ItemStack item, ItemDisplayContext where, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
                    float strength = mc.level == null ? 1 : strength(FlareItem.end(item), 0, mc.getTimer().getGameTimeDeltaPartialTick(false));
                    stack.pushPose();
                    stack.translate(0.5f, 0.5f, 0.5f);
                    stick(strength > 0, stack, buffers, light, overlay);
                    if (strength > 0 && mc.level != null) {
                        boolean flat = where == ItemDisplayContext.GUI;
                        glare(stack, buffers, flat ? new Quaternionf() : new Quaternionf(mc.gameRenderer.getMainCamera().rotation()), where == ItemDisplayContext.GUI ? 0.34f : 0.42f, strength, 0);
                    }
                    stack.popPose();
                }
            };
            return renderer;
        }
    };

    static final class Renderer extends EntityRenderer<Flare> {
        Renderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(Flare flare, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            float strength = strength(flare.end(), flare.getId(), partial);
            stack.pushPose();
            stack.translate(0, 0.07, 0);
            stack.mulPose(Axis.YP.rotationDegrees(flare.heading));
            stack.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partial, flare.tiltO, flare.tilt)));
            stack.scale(0.6f, 0.6f, 0.6f);
            stick(strength > 0, stack, buffers, light, OverlayTexture.NO_OVERLAY);
            if (strength > 0) glare(stack, buffers, new Quaternionf(entityRenderDispatcher.cameraOrientation()), 0.85f, strength, flare.getId());
            stack.popPose();
            super.render(flare, yaw, partial, stack, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(Flare flare) {
            return GLARE;
        }
    }

    // ---- where a held one burns

    /** The burning end of the flare in this hand, near enough for its light and its sparks. */
    static Vec3 held(LivingEntity who, boolean main, boolean own, Vec3 eye, float partial) {
        float yaw = (own ? who.getViewYRot(partial) : Mth.rotLerp(partial, who.yBodyRotO, who.yBodyRot)) * Mth.DEG_TO_RAD;
        Vec3 ahead = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), right = new Vec3(-ahead.z, 0, ahead.x);
        double side = main == (who.getMainArm() == HumanoidArm.RIGHT) ? 0.42 : -0.42;
        return eye.add(ahead.scale(own ? 0.62 : 0.7)).add(right.scale(side)).add(0, own ? 0.02 : -0.45, 0);
    }

    // ---- every tick

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            hisses.clear();
            return;
        }
        if (mc.isPaused()) return;
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.distanceToSqr(camera) > 64 * 64) continue;
            if (e instanceof Flare flare) {
                if (!flare.burning()) {
                    if (flare.level().getGameTime() - flare.end() < 160 && flare.tickCount % 5 == 0 && !flare.isInWater()) smoke(mc.level, flare.tip(1), false);
                    continue;
                }
                hiss(mc, flare);
                burn(mc.level, flare.tip(1), flare.way(1), flare.isInWater(), strength(flare.end(), flare.getId(), 0), 1);
            } else if (e instanceof LivingEntity body && !e.isSpectator()) {
                for (int i = 0; i < 2; i++) {
                    ItemStack stack = i == 0 ? body.getMainHandItem() : body.getOffhandItem();
                    if (!FlareItem.burns(stack, mc.level)) continue;
                    boolean own = e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
                    hiss(mc, e);
                    burn(mc.level, held(body, i == 0, own, own ? camera : e.getEyePosition(), 1), new Vec3(0, 1, 0), e.isUnderWater(), strength(FlareItem.end(stack), 0, 0), own ? 0.12f : 1);
                }
            }
        }
        hisses.values().removeIf(AbstractTickableSoundInstance::isStopped);
    }

    private static void burn(ClientLevel level, Vec3 at, Vec3 way, boolean wet, float strength, float much) {
        RandomSource random = level.random;
        if (wet) {
            if (random.nextFloat() < 0.8f * much) level.addParticle(ParticleTypes.BUBBLE, at.x, at.y, at.z, (random.nextFloat() - 0.5) * 0.1, 0.12, (random.nextFloat() - 0.5) * 0.1);
            return;
        }
        for (int i = 0; i < 3; i++) {
            if (random.nextFloat() > strength * much) continue;
            Vec3 v = way.scale(0.05 + random.nextFloat() * 0.10).add((random.nextFloat() - 0.5) * 0.14, 0.02 + random.nextFloat() * 0.09, (random.nextFloat() - 0.5) * 0.14);
            level.addParticle(ModParticles.FLARE_SPARK.get(), true, at.x, at.y, at.z, v.x, v.y, v.z);
        }
        if (much == 1 && random.nextFloat() < 0.45f) smoke(level, at, true);
    }

    private static void smoke(ClientLevel level, Vec3 at, boolean lit) {
        RandomSource random = level.random;
        level.addParticle(lit ? ModParticles.FLARE_SMOKE.get() : ParticleTypes.SMOKE, at.x, at.y + 0.05, at.z, (random.nextFloat() - 0.5) * 0.015, lit ? 0.045 : 0.01, (random.nextFloat() - 0.5) * 0.015);
    }

    private static void hiss(Minecraft mc, Entity from) {
        Hiss now = hisses.get(from.getId());
        if (now != null && !now.isStopped() && now.from == from) return;
        now = new Hiss(from);
        hisses.put(from.getId(), now);
        mc.getSoundManager().play(now);
    }

    private static final class Hiss extends AbstractTickableSoundInstance {
        private final Entity from;

        Hiss(Entity from) {
            super(ModSounds.FLARE_BURN.get(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
            this.from = from;
            looping = true;
            delay = 0;
            volume = 0.4f;
            x = from.getX();
            y = from.getY();
            z = from.getZ();
        }

        @Override
        public void tick() {
            long end = from instanceof Flare f ? f.end() : from instanceof LivingEntity body ? Math.max(FlareItem.end(body.getMainHandItem()), FlareItem.end(body.getOffhandItem())) : 0;
            if (from.isRemoved() || Minecraft.getInstance().level != from.level() || from.level().getGameTime() >= end) {
                stop();
                return;
            }
            float left = Math.min(1, (end - from.level().getGameTime()) / 200f);
            volume = (from instanceof Flare ? 0.42f : 0.26f) * (0.4f + 0.6f * left);
            pitch = (from.isInWater() ? 0.6f : 0.88f) + 0.12f * left;
            x = from.getX();
            y = from.getY() + (from instanceof Flare ? 0 : 1);
            z = from.getZ();
        }
    }
}
