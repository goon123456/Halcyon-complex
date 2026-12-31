package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Airdrop;
import com.halcyon.facility.Airdrops;
import com.halcyon.network.FlightPayload;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The crate under its parachute, on the ground and open (entity/Airdrop), its smoke and its lamp, and the plane it fell out of. The shapes are from art/blocks/airdrop.py. */
public final class AirdropRenderer extends EntityRenderer<Airdrop> {
    private static final String[] PIECES = {"airdrop_crate", "airdrop_crate_lid", "airdrop_crate_strap", "airdrop_crate_wet", "airdrop_crate_wet_lid", "airdrop_crate_wet_strap", "airdrop_chute", "airdrop_chute_down", "cargo_plane", "cargo_plane_prop"};
    /** Where the engines of the plane are, before it is turned. */
    private static final float[][] ENGINES = {{-10.4f, 1.75f, -6.95f}, {-5.2f, 1.75f, -6.95f}, {5.2f, 1.75f, -6.95f}, {10.4f, 1.75f, -6.95f}};
    /** Where the lines of the parachute meet, and the top of the crate. */
    private static final float TOP = 1.0f, HITCH = 1.5f;
    private static final DustParticleOptions DRIP = new DustParticleOptions(new Vector3f(0.30f, 0.01f, 0.01f), 1.4f);

    static void register(IEventBus modBus) {
        modBus.addListener((ModelEvent.RegisterAdditional e) -> { for (String s : PIECES) e.register(model(s)); });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(ModEntities.AIRDROP.get(), AirdropRenderer::new));
        modBus.addListener((RegisterParticleProvidersEvent e) -> e.registerSpriteSet(ModParticles.SIGNAL.get(), SignalParticle.Provider::new));
        NeoForge.EVENT_BUS.addListener(AirdropRenderer::onTick);
        NeoForge.EVENT_BUS.addListener(AirdropRenderer::onStage);
    }

    AirdropRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.9f;
    }

    private static ModelResourceLocation model(String piece) {
        return ModelResourceLocation.standalone(Halcyon.id("block/" + piece));
    }

    /** With the middle of its bottom where the stack is. */
    private static void draw(String piece, PoseStack stack, MultiBufferSource buffers, int light) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(model(piece));
        stack.pushPose();
        stack.translate(-0.5f, 0, -0.5f);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(stack.last(), buffers.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS)), null, model, 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        stack.popPose();
    }

    private static float ramp(float t, float a, float b) {
        t = Mth.clamp((t - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    // ------------------------------------------------------------------ the crate

    /** The lamp on it: 0 to 1, a short blink every second and a half until somebody has it open. */
    static float lamp(Airdrop drop, float partial) {
        if (drop.state() == Airdrop.State.OPEN) return 0;
        float t = (drop.level().getGameTime() % 30 + partial) / 30;
        return t < 0.22f ? Mth.sin(t / 0.22f * Mth.PI) : 0;
    }

    static Vec3 lampAt(Airdrop drop, float partial) {
        return drop.getPosition(partial).add(new Vec3(0.70, 1.06, 0.50).yRot(-drop.getYRot() * Mth.DEG_TO_RAD));
    }

    @Override
    public void render(Airdrop drop, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float t = drop.level().getGameTime() % 24000 + partial + drop.getId() * 13;
        String kind = drop.wet() ? "airdrop_crate_wet" : "airdrop_crate";
        boolean falls = drop.state() == Airdrop.State.FALL, open = drop.state() == Airdrop.State.OPEN;
        float age = drop.age() + partial, sway = falls ? ramp(age, 20, 60) : 0;
        stack.pushPose();
        if (falls) { // the whole of it swings below the canopy
            stack.translate(0, 8, 0);
            stack.mulPose(new Quaternionf().rotationXYZ(0.075f * sway * Mth.sin(t * 0.071f), 0, 0.095f * sway * Mth.sin(t * 0.053f)));
            stack.translate(0, -8, 0);
        }
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-drop.getYRot() + (falls ? 14 * sway * Mth.sin(t * 0.021f) : 0)));
        draw(kind, stack, buffers, light);
        if (!open) draw(kind + "_strap", stack, buffers, light);
        lid(drop, kind, t, partial, open, stack, buffers, light);
        if (open) things(drop, stack, buffers, light);
        stack.popPose();
        chute(drop, age, t, partial, stack, buffers, light);
        stack.popPose();
        float lamp = lamp(drop, partial);
        if (lamp > 0) {
            Vec3 at = lampAt(drop, partial).subtract(drop.getPosition(partial));
            float far = (float) Math.sqrt(entityRenderDispatcher.distanceToSqr(drop));
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            Flares.glow(stack, buffers, new Quaternionf(entityRenderDispatcher.cameraOrientation()), 0.35f * Math.max(1, far / 14), lamp, drop.getId());
            stack.popPose();
        }
        super.render(drop, yaw, partial, stack, buffers, light);
    }

    /** It gives a little with every pull, jumps when something knocks at it from inside, and ends up leaning against the crate. */
    private static void lid(Airdrop drop, String kind, float t, float partial, boolean open, PoseStack stack, MultiBufferSource buffers, int light) {
        stack.pushPose();
        if (open) {
            float k = ramp(drop.openAge + partial, 0, 11), down = k * k, side = drop.front() ? -1 : 1;
            stack.translate(0, 0.10f * Mth.sin(k * Mth.PI), 1.04f * k * side); // away from whoever did it
            stack.translate(0, 0.90f - 0.44f * down, 0);
            stack.mulPose(Axis.XP.rotationDegrees(68 * k * side));
            stack.translate(0, -0.90f, 0);
        } else {
            float knock = Math.max(0, 1 - (drop.knockAge + partial) / 7), pry = drop.pried();
            float up = 0.045f * pry * (1 + 0.3f * Mth.sin(t * 1.9f)) + 0.035f * knock * Math.abs(Mth.sin(t * 1.6f));
            stack.translate(0, 0.90f, 0.62f);
            stack.mulPose(Axis.XP.rotation(up * 1.7f));
            stack.mulPose(Axis.ZP.rotation(0.02f * pry * Mth.sin(t * 1.3f)));
            stack.translate(0, -0.90f, -0.62f);
        }
        draw(kind + "_lid", stack, buffers, light);
        stack.popPose();
    }

    private static void things(Airdrop drop, PoseStack stack, MultiBufferSource buffers, int light) {
        List<ItemStack> all = drop.held();
        for (int i = 0; i < all.size(); i++) {
            ItemStack item = all.get(i);
            if (item.isEmpty()) continue;
            Vec3 at = Airdrop.place(i);
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            stack.mulPose(Axis.YP.rotationDegrees(i * 67 % 90 - 45));
            stack.mulPose(Axis.XP.rotationDegrees(82));
            boolean gun = com.tacz.guns.api.item.IGun.getIGunOrNull(item) != null; // as big as it is in a hand
            float size = gun ? 0.75f : 0.85f;
            stack.scale(size, size, size);
            Minecraft.getInstance().getItemRenderer().renderStatic(item, ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, stack, buffers, drop.level(), i);
            stack.popPose();
        }
    }

    private static void chute(Airdrop drop, float age, float t, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (drop.state() == Airdrop.State.FALL) {
            if (age < 6) return;
            float out = ramp(age, 6, Airdrop.CHUTE), full = ramp(age, Airdrop.CHUTE - 4, Airdrop.CHUTE + 16), breath = 1 + 0.018f * Mth.sin(t * 0.23f) + 0.10f * Mth.sin(ramp(age, Airdrop.CHUTE, Airdrop.CHUTE + 34) * Mth.PI);
            stack.pushPose();
            stack.translate(0, TOP, 0);
            float wide = (0.05f + 0.95f * full) * breath;
            stack.scale(wide, (0.25f + 0.75f * out) * (1.10f - 0.10f * full), wide);
            draw("airdrop_chute", stack, buffers, light);
            stack.popPose();
            return;
        }
        if (Float.isNaN(drop.chuteWay)) drop.chuteWay = evenest(drop);
        float down = drop.downAge + partial;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(drop.chuteWay));
        if (down < 34) { // the wind takes it over to one side, and it empties
            float k = ramp(down, 0, 34), over = k * k;
            stack.pushPose();
            stack.translate(0.8f * over, TOP * (1 - over) + 0.15f, 0);
            stack.mulPose(Axis.ZP.rotationDegrees(-84 * over));
            stack.scale(1 - 0.72f * over, 1 - 0.35f * k, 1 - 0.25f * k);
            draw("airdrop_chute", stack, buffers, light);
            stack.popPose();
        }
        float flat = ramp(down, 22, 44);
        if (flat > 0) {
            stack.translate(3.9f, 0.02f, 0);
            stack.scale(0.75f + 0.25f * flat, (0.6f + 0.4f * flat) * (1 + 0.04f * Mth.sin(t * 0.09f)), 0.75f + 0.25f * flat);
            draw("airdrop_chute_down", stack, buffers, light);
        }
        stack.popPose();
    }

    /** The side on which the ground is most nearly as high as here, so that it does not lie in the air or under the grass. */
    private static float evenest(Airdrop drop) {
        float best = 0, least = Float.MAX_VALUE;
        for (int i = 0; i < 16; i++) {
            float way = i * 22.5f, off = 0;
            for (float r = 2; r <= 6.5f; r += 1.5f) for (float s = -1.5f; s <= 1.5f; s += 1.5f) {
                Vec3 at = drop.position().add(new Vec3(r, 0, s).yRot(way * Mth.DEG_TO_RAD));
                off += Math.abs(drop.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z)) - (float) drop.getY());
            }
            if (off < least - 0.01f) { least = off; best = way; }
        }
        return best;
    }

    @Override
    public ResourceLocation getTextureLocation(Airdrop drop) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    // ------------------------------------------------------------------ smoke, and what is heard

    private static final Map<Integer, Heard> FLUTTER = new HashMap<>();

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            FLIGHTS.clear();
            FLUTTER.clear();
            return;
        }
        if (mc.isPaused()) return;
        FLIGHTS.removeIf(f -> f.level != mc.level || f.along(0) > Airdrops.COMES * 1.3f);
        FLUTTER.values().removeIf(AbstractTickableSoundInstance::isStopped);
        RandomSource random = mc.level.random;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof Airdrop drop)) continue;
            boolean falls = drop.state() == Airdrop.State.FALL;
            if (drop.smokes() && (!falls || drop.age() > Airdrop.CHUTE && drop.tickCount % 3 == 0)) {
                Vec3 at = drop.position().add(new Vec3(-0.66, falls ? 0.3 : 1.05, 0.46).yRot(-drop.getYRot() * Mth.DEG_TO_RAD));
                mc.level.addParticle(ModParticles.SIGNAL.get(), true, at.x, at.y, at.z, (random.nextFloat() - 0.5) * 0.04, falls ? 0.03 : 0.14 + random.nextFloat() * 0.05, (random.nextFloat() - 0.5) * 0.04);
            }
            if (!falls) continue;
            if (drop.wet() && drop.age() > 10 && random.nextInt(3) == 0) mc.level.addParticle(DRIP, true, drop.getX() + random.nextFloat() - 0.5, drop.getY() - 0.1, drop.getZ() + random.nextFloat() - 0.5, 0, 0, 0);
            if (drop.age() > Airdrop.CHUTE && !FLUTTER.containsKey(drop.getId())) {
                Heard flutter = new Heard(ModSounds.AIRDROP_FLUTTER.get()) {
                    @Override
                    public void tick() {
                        if (drop.isRemoved() || drop.state() != Airdrop.State.FALL) stop();
                        else at(drop.position().add(0, 6, 0), 3, 1);
                    }
                };
                flutter.tick();
                FLUTTER.put(drop.getId(), flutter);
                mc.getSoundManager().play(flutter);
            }
        }
    }

    private abstract static class Heard extends AbstractTickableSoundInstance {
        Heard(SoundEvent sound) {
            super(sound, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
        }

        void at(Vec3 at, float volume, float pitch) {
            x = at.x;
            y = at.y;
            z = at.z;
            this.volume = volume;
            this.pitch = pitch;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

    // ------------------------------------------------------------------ the plane

    private record Flight(net.minecraft.client.multiplayer.ClientLevel level, Vec3 over, float yaw, long since) {
        /** How far it is past the place, in blocks. Before that it is less than nothing. */
        float along(float partial) { return (level.getGameTime() - since + partial) * Airdrops.SPEED - Airdrops.COMES; }
        Vec3 way() { return new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD)); }
        Vec3 at(float partial) { return over.add(way().scale(along(partial))); }
    }

    private static final List<Flight> FLIGHTS = new ArrayList<>();

    public static void flight(FlightPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Flight f = new Flight(mc.level, p.over(), p.yaw(), p.since());
        FLIGHTS.add(f);
        Heard drone = new Heard(ModSounds.AIRDROP_PLANE.get()) {
            {
                attenuation = Attenuation.NONE; // it is heard long before it could be, by the rules of the game
            }
            private float open = 1;

            @Override
            public void tick() {
                if (mc.level != f.level || mc.player == null || !FLIGHTS.contains(f)) {
                    stop();
                    return;
                }
                Vec3 ear = mc.gameRenderer.getMainCamera().getPosition(), to = f.at(0).subtract(ear);
                float far = (float) to.length(), near = Mth.clamp(1 - far / (Airdrops.COMES * 1.12f), 0, 1);
                float sky = mc.level.getBrightness(LightLayer.SKY, net.minecraft.core.BlockPos.containing(ear)) / 15f; // through a roof there is less of it
                open = Mth.lerp(0.08f, open, 0.12f + 0.88f * sky);
                at(ear.add(to.normalize().scale(6)), 0.95f * near * near * open, (float) (0.98 - 0.07 * f.way().dot(to.normalize())));
            }
        };
        drone.tick();
        mc.getSoundManager().play(drone);
    }

    private static void onStage(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || FLIGHTS.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Flight f : FLIGHTS) {
            if (f.level != mc.level) continue;
            Vec3 to = f.at(partial).subtract(event.getCamera().getPosition());
            // further off than the game draws, it is drawn nearer and as much smaller: it looks the same
            float far = (float) to.length(), seen = mc.gameRenderer.getRenderDistance() * 0.82f, k = Math.min(1, seen / Math.max(1, far));
            if (far > Airdrops.COMES * 1.05f) continue;
            PoseStack stack = new PoseStack();
            stack.translate(to.x * k, to.y * k, to.z * k);
            stack.scale(k, k, k);
            stack.mulPose(Axis.YP.rotationDegrees(180 - f.yaw)); // its nose is to the north
            draw("cargo_plane", stack, buffers, LightTexture.FULL_SKY);
            float t = f.level.getGameTime() % 24000 + partial;
            for (float[] e : ENGINES) {
                stack.pushPose();
                stack.translate(e[0], e[1], e[2]);
                stack.mulPose(Axis.ZP.rotationDegrees(t * 47 % 360));
                stack.translate(0, -0.5f, 0);
                draw("cargo_plane_prop", stack, buffers, LightTexture.FULL_SKY);
                stack.popPose();
            }
            float blink = t % 24 / 24 < 0.2f ? Mth.sin(t % 24 / 24 / 0.2f * Mth.PI) : 0;
            if (blink > 0) {
                stack.pushPose();
                stack.translate(0, -2.3f, -1);
                Flares.glow(stack, buffers, new Quaternionf(event.getCamera().rotation()), 2.2f, blink, 0);
                stack.popPose();
            }
        }
        buffers.endBatch();
    }
}
