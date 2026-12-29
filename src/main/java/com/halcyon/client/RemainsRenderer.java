package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Remains;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

public class RemainsRenderer extends EntityRenderer<Remains> {
    public static final ResourceLocation TEXTURE = Halcyon.id("textures/entity/remains.png");

    public RemainsRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.35f;
        try {
            Torn.gore = HoundMesh.load(context.getResourceManager(), Halcyon.id("creature/remains.hmdl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String map : new String[] {"", "_n", "_s"}) HdTexture.register(Halcyon.id("hd/remains" + map), Halcyon.id("textures/entity/remains" + map + ".png"));
    }

    @Override
    public void render(Remains r, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Torn.draw(r.owner(), r, r.getPosition(partial), partial, stack, Goggles.body(buffers, r.tickCount));
        super.render(r, yaw, partial, stack, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Remains r) {
        return TEXTURE;
    }
}
