package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Quartermaster;
import com.halcyon.trade.Goods;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the Quartermaster, everything that hangs on it, the prices on scraps of skin, and what it eats. */
public class QuartermasterRenderer extends EntityRenderer<Quartermaster> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/quartermaster.png"), TAG = Halcyon.id("hd/skin_tag"), HAND = Halcyon.id("hand");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("quartermaster"), PACK = InkhoundRenderer.Types.pack("quartermaster", TEXTURE);
    private static final int INK = 0xFF24100E, BLOOD = 0xFF9A120E;

    /** A place for something, as it was sculpted: the bone, where (left, up, forward), which way it faces, and whether it stands there or hangs with its middle there. */
    private record Place(String bone, Vector3f at, Vector3f faces, boolean stands) {}
    /** Two for guns, three on the lowest rib, four on the inside of each door, and one in each of the small hands. */
    private static final Place[] PLACES = {rib(0, 1.158f, 0.07f), rib(0, 0.933f, 0.07f), rib(0.165f, 0.712f, 0.06f), rib(0, 0.706f, 0.08f), rib(-0.165f, 0.712f, 0.06f),
            door(1, 0.10f, 1.235f), door(-1, 0.10f, 1.235f), door(1, 0.245f, 1.215f), door(-1, 0.245f, 1.215f), door(1, 0.10f, 1.045f), door(-1, 0.10f, 1.045f), door(1, 0.245f, 1.030f), door(-1, 0.245f, 1.030f),
            new Place("suf_l", new Vector3f(0.36f, 0.462f, 0.50f), new Vector3f(0, 0, 1), true), new Place("suf_r", new Vector3f(-0.36f, 0.462f, 0.50f), new Vector3f(0, 0, 1), true)};
    /** How much room there is for a gun and for anything else: across, up, deep. */
    private static final Vector3f GUN = new Vector3f(0.50f, 0.155f, 0.17f), THING = new Vector3f(0.13f, 0.13f, 0.13f), EATEN = new Vector3f(0.22f, 0.22f, 0.22f);
    private final HoundMesh mesh;

    private static Place rib(float x, float y, float z) {
        return new Place("spine", new Vector3f(x, y, z), new Vector3f(0, 0, 1), true);
    }

    /** On the inside of a door, this far from its hinge. HINGE and OUT are those of art/creatures/quartermaster.py. */
    private static Place door(int side, float out, float y) {
        Vector3f along = new Vector3f(0.34f * side, 0, 0.94f).normalize(), in = new Vector3f(-0.94f * side, 0, 0.34f).normalize();
        return new Place(side > 0 ? "door_l" : "door_r", new Vector3f(0.345f * side, y, 0.235f).add(along.mul(out)).add(new Vector3f(in).mul(0.055f)), in, false);
    }

    public QuartermasterRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.9f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/quartermaster.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/quartermaster" + map), Halcyon.id("textures/entity/quartermaster" + map + ".png"));
        HdTexture.register(TAG, Halcyon.id("textures/entity/skin_tag.png"));
    }

    @Override
    public void render(Quartermaster q, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        QuartermasterAnimator animator = QuartermasterAnimator.of(q, mesh);
        animator.update(q, partial);
        float turn = Mth.rotLerp(partial, q.yBodyRotO, q.yBodyRot);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-turn));
        mesh.skin(animator.pose, stack.last().pose(), stack.last().normal());
        VertexConsumer out = buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH);
        mesh.draw("body", out, light);
        mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), 12), LightTexture.sky(light)));
        int lit = LightTexture.pack(Math.max(LightTexture.block(light), Math.min(15, LightTexture.block(light) + 5)), LightTexture.sky(light)); // or nobody would see them in there
        where(animator.pose, "head", new Vector3f(0, 1.665f, 0.30f), animator.mouth);
        animator.placed = true;
        if (q.opened()) {
            Vec3 e = entityRenderDispatcher.camera.getPosition().subtract(q.getPosition(partial));
            goods(q, animator, new Vector3f((float) e.x, (float) e.y, (float) e.z).rotateY(turn * Mth.DEG_TO_RAD), partial, stack, buffers, lit);
        }
        float eat = QuartermasterAnimator.acting(q, Quartermaster.EVENT_EAT, Quartermaster.EAT, partial);
        if (!q.held().isEmpty() && eat > 0.17f && eat < 0.63f) {
            stack.pushPose();
            Vector3f palm = where(animator.pose, "hand_l", new Vector3f(1.10f, 0.47f, 0.34f), new Vector3f());
            stack.translate(palm.x, palm.y, palm.z);
            Fitted.draw(q.held(), EATEN, false, stack, buffers, light);
            stack.popPose();
        }
        stack.popPose();
        super.render(q, yaw, partial, stack, buffers, light);
    }

    /** Where a place on a bone has got to. */
    private Vector3f where(HoundPose pose, String bone, Vector3f place, Vector3f to) {
        int b = mesh.bone.get(bone);
        return to.set(place).sub(mesh.rest[b]).rotate(pose.globalRotation[b]).add(pose.globalPosition[b]);
    }

    /** @param eye whoever looks, in its own space */
    private void goods(Quartermaster q, QuartermasterAnimator animator, Vector3f eye, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        List<Goods.Offer> offers = Stall.offers(q);
        int guns = 0, things = 2, focus = Stall.focus(q);
        for (int i = 0; i < offers.size() && i < animator.at.length; i++) {
            Goods.Offer offer = offers.get(i);
            boolean gun = Goods.isGun(offer.item());
            int slot = gun ? guns++ : things++;
            if (slot >= PLACES.length) continue;
            Place place = PLACES[slot];
            Quaternionf faces = new Quaternionf(animator.pose.globalRotation[mesh.bone.get(place.bone)]).mul(new Quaternionf().rotationY((float) Math.atan2(place.faces.x, place.faces.z)));
            Vector3f at = where(animator.pose, place.bone, place.at, new Vector3f()), room = gun ? GUN : THING, middle = new Vector3f(at);
            if (place.stands) middle.y += gun ? 0.06f : 0.055f;
            animator.at[i].set(middle);
            animator.along[i].set(1, 0, 0).rotate(faces);
            ItemStack item = offer.item().copyWithCount(1);
            Vector3f look = new Vector3f(eye).sub(middle).normalize();
            float flies = Stall.flies(q, i, partial);
            if (flies >= 0) thing(item, new Vector3f(middle).lerp(new Vector3f(eye).add(0, -0.45f, 0), flies), faces, room, false, stack, buffers, light);
            if (offer.left() <= 0) continue;
            float pull = 0;
            if (focus == i) { // it comes a little way by itself, and the rest has to be pulled, against what holds it
                float p = Stall.pulled(partial), time = q.tickCount + partial;
                pull = 0.045f + 0.20f * p * p;
                Vector3f to = new Vector3f(look).mul(pull).add(0.006f * p * Mth.sin(time * 2.9f), 0.006f * p * Mth.sin(time * 3.7f), 0);
                if (p > 0.05f) for (int k = 0; k < (gun ? 9 : 5); k++) {
                    float across = gun ? (k - 4) * 0.045f : (k - 2) * 0.018f, thin = 1 - 0.65f * p;
                    Vector3f root = new Vector3f(animator.along[i]).mul(across * 1.3f).add(at).add(0, place.stands ? 0.004f : 0.02f * Mth.sin(k * 2.4f), 0), end = new Vector3f(animator.along[i]).mul(across).add(middle).add(to).add(0, place.stands ? -0.03f : 0.02f * Mth.sin(k * 1.7f), 0);
                    strand(stack, buffers, light, root, end, look, (0.0085f + 0.007f * Mth.abs(Mth.sin(k * 3.1f))) * thin);
                }
                at.add(to);
                middle.add(to);
            }
            thing(item, at, faces, room, place.stands, stack, buffers, light);
            if (focus == i) label(offer, new Vector3f(middle).add(new Vector3f(look).mul(0.24f)).add(0, gun ? -0.115f : -0.125f, 0), look, stack, buffers, light);
            else {
                Vector3f tag = new Vector3f(place.stands ? at : middle).add(new Vector3f(0, place.stands ? -0.022f : -0.078f, gun || place.stands ? 0.125f : 0.060f).rotate(faces));
                if (gun) tag.add(new Vector3f(0.13f, 0, 0).rotate(faces));
                stack.pushPose();
                stack.translate(tag.x, tag.y, tag.z);
                stack.mulPose(place.stands ? faces : new Quaternionf(faces).slerp(new Quaternionf(), 0.62f)); // those on the doors are turned to the front, to be read
                stack.mulPose(Axis.ZP.rotationDegrees(5 * Mth.sin(i * 2.3f)));
                scrap(0.098f, 0.046f, stack, buffers, light);
                write(Integer.toString(offer.price()), 0, 0.0205f, 0.0036f, Stall.points() < offer.price() ? BLOOD : INK, stack, buffers, light);
                stack.popPose();
            }
        }
        if (offers.isEmpty()) return;
        Vector3f belly = where(animator.pose, "root", new Vector3f(0, 0.515f, 0.392f), new Vector3f()); // what they have left, sewn to its belly
        stack.pushPose();
        stack.translate(belly.x, belly.y, belly.z);
        stack.mulPose(Axis.XP.rotationDegrees(-8));
        stack.mulPose(Axis.ZP.rotationDegrees(-2.5f));
        scrap(0.26f, 0.118f, stack, buffers, light);
        write(Integer.toString(Stall.points()), 0, 0.046f, 0.0085f, BLOOD, stack, buffers, light);
        stack.popPose();
    }

    private static void thing(ItemStack item, Vector3f at, Quaternionf faces, Vector3f room, boolean stands, PoseStack stack, MultiBufferSource buffers, int light) {
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(faces);
        Fitted.draw(item, room, stands, stack, buffers, light);
        stack.popPose();
    }

    /** The larger one for what they look at: its name, its price, and a stroke for each that is left. It turns to them. */
    private void label(Goods.Offer offer, Vector3f at, Vector3f look, PoseStack stack, MultiBufferSource buffers, int light) {
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(new Quaternionf().rotationYXZ((float) Math.atan2(look.x, look.z), (float) -Math.asin(Mth.clamp(look.y, -1, 1)), 0.03f));
        String name = ChatFormatting.stripFormatting(offer.item().getHoverName().getString());
        if (offer.item().getCount() > 1) name = offer.item().getCount() + " " + name;
        float size = Math.min(0.0040f, 0.255f / Math.max(1, getFont().width(hand(name))));
        scrap(0.30f, 0.112f, stack, buffers, light);
        write(name, 0, 0.040f, size, INK, stack, buffers, light);
        write(offer.price() + "", offer.left() > 1 ? -0.04f : 0, 0.004f, 0.0050f, Stall.points() < offer.price() ? BLOOD : INK, stack, buffers, light);
        if (offer.left() > 1) write("I".repeat(Math.min(offer.left(), 5)), 0.075f, 0.002f, 0.0042f, INK, stack, buffers, light);
        stack.popPose();
    }

    private static Component hand(String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(HAND));
    }

    /** A piece of skin with its middle at the origin, facing +Z. */
    private static void scrap(float wide, float tall, PoseStack stack, MultiBufferSource buffers, int light) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(TAG));
        for (int i = 0; i < 4; i++) {
            float u = i == 0 || i == 3 ? 0 : 1, v = i < 2 ? 1 : 0;
            out.addVertex(stack.last(), (u - 0.5f) * wide, (0.5f - v) * tall, 0).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0); // as if lit from above, or those on the doors could not be read
        }
    }

    /** Centred on x, with its top at y. */
    private void write(String text, float x, float y, float size, int colour, PoseStack stack, MultiBufferSource buffers, int light) {
        Component line = hand(text);
        stack.pushPose();
        stack.translate(x, y, 0.0025f);
        stack.scale(size, -size, size);
        getFont().drawInBatch(line, -getFont().width(line) / 2f, 0, colour, false, stack.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        stack.popPose();
    }

    /** A string of slime from one place to another, thinnest in its middle. */
    private static void strand(PoseStack stack, MultiBufferSource buffers, int light, Vector3f a, Vector3f b, Vector3f look, float wide) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(Goop.SLIME));
        Vector3f side = new Vector3f(b).sub(a).cross(look);
        if (side.lengthSquared() < 1e-8f) return;
        side.normalize();
        for (int k = 0; k < 5; k++) for (int c = 0; c < 4; c++) {
            float t = (k + (c == 1 || c == 2 ? 1 : 0)) / 5f, w = wide * (0.35f + 2.6f * (t - 0.5f) * (t - 0.5f) * 1.6f), s = c < 2 ? -1 : 1;
            Vector3f p = new Vector3f(a).lerp(b, t).add(new Vector3f(side).mul(w * s)).add(0, -0.018f * 4 * t * (1 - t), 0);
            out.addVertex(stack.last(), p.x, p.y, p.z).setColor(-1).setUv(0.3f + 0.05f * s, t).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(stack.last(), look.x, look.y, look.z);
        }
    }

    @Override
    protected boolean shouldShowName(Quartermaster q) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(Quartermaster q) {
        return TEXTURE;
    }
}
