package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Quartermaster;
import com.halcyon.trade.Goods;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/** Draws the Quartermaster, what lies on its ribs, and what it has in its hand. */
public class QuartermasterRenderer extends EntityRenderer<Quartermaster> {
    private static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/quartermaster.png");
    private static final RenderType FLESH = InkhoundRenderer.Types.flesh("quartermaster"), PACK = InkhoundRenderer.Types.pack("quartermaster", TEXTURE);
    /** Where things lie, as it was sculpted: left, up, forward. Two guns, then three on the lowest rib. */
    private static final Vector3f[] PLACES = {new Vector3f(0, 1.235f, 0.07f), new Vector3f(0, 1.010f, 0.07f), new Vector3f(0.175f, 0.795f, 0.06f), new Vector3f(0, 0.795f, 0.08f), new Vector3f(-0.175f, 0.795f, 0.06f)};
    private final HoundMesh mesh;
    private final ItemRenderer items;

    public QuartermasterRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
        shadowRadius = 0.9f;
        try {
            mesh = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/quartermaster.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/quartermaster" + map), Halcyon.id("textures/entity/quartermaster" + map + ".png"));
    }

    @Override
    public void render(Quartermaster q, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        QuartermasterAnimator animator = QuartermasterAnimator.of(q, mesh);
        animator.update(q, partial);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, q.yBodyRotO, q.yBodyRot)));
        mesh.skin(animator.pose, stack.last().pose(), stack.last().normal());
        VertexConsumer out = buffers.getBuffer(ShaderPacks.plain() || InkhoundRenderer.fleshShader == null ? PACK : FLESH);
        mesh.draw("body", out, light);
        mesh.draw("eyes", out, LightTexture.pack(Math.max(LightTexture.block(light), 12), LightTexture.sky(light)));
        int lit = LightTexture.pack(Math.max(LightTexture.block(light), Math.min(15, LightTexture.block(light) + 5)), LightTexture.sky(light)); // or nobody would see them in there
        if (q.opened()) for (int i = 0; i < Quartermaster.SHELF; i++) {
            ItemStack item = q.shown(i);
            if (!item.isEmpty()) item(q, item, animator.pose, "spine", PLACES[i], i < 2 ? 0.30f : 0.19f, stack, buffers, lit);
        }
        float give = QuartermasterAnimator.acting(q, Quartermaster.EVENT_GIVE, Quartermaster.GIVE, partial), eat = QuartermasterAnimator.acting(q, Quartermaster.EVENT_EAT, Quartermaster.EAT, partial);
        ItemStack held = q.held();
        if (!held.isEmpty() && (give > 0.24f && give < 0.72f || eat > 0.17f && eat < 0.63f)) {
            boolean right = give > 0;
            Vector3f palm = new Vector3f(right ? -1.10f : 1.10f, 0.47f, 0.34f);
            item(q, held, animator.pose, right ? "hand_r" : "hand_l", palm, Goods.isGun(held) ? 0.42f : 0.27f, stack, buffers, light);
        }
        stack.popPose();
        super.render(q, yaw, partial, stack, buffers, light);
    }

    /** At a place on a bone, upright and with its face to the customer. */
    private void item(Quartermaster q, ItemStack item, HoundPose pose, String bone, Vector3f place, float size, PoseStack stack, MultiBufferSource buffers, int light) {
        int b = mesh.bone.get(bone);
        Vector3f at = new Vector3f(place).sub(mesh.rest[b]).rotate(pose.globalRotation[b]).add(pose.globalPosition[b]);
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(Axis.YP.rotationDegrees(180));
        stack.scale(size, size, size);
        items.renderStatic(item, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, stack, buffers, q.level(), q.getId());
        stack.popPose();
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
