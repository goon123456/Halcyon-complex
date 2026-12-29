package com.halcyon.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** A large texture with smooth filtering and mipmaps, which the game does not give entity textures. */
public final class HdTexture extends AbstractTexture {
    private final ResourceLocation file;

    private HdTexture(ResourceLocation file) {
        this.file = file;
    }

    public static void register(ResourceLocation name, ResourceLocation file) {
        Minecraft.getInstance().getTextureManager().register(name, new HdTexture(file));
    }

    @Override
    public void load(ResourceManager resources) throws IOException {
        NativeImage image;
        try (InputStream in = resources.open(file)) {
            image = NativeImage.read(in);
        }
        if (RenderSystem.isOnRenderThreadOrInit()) upload(image);
        else RenderSystem.recordRenderCall(() -> upload(image));
    }

    private void upload(NativeImage image) {
        int levels = Mth.log2(image.getWidth()) - 3;
        TextureUtil.prepareImage(getId(), levels, image.getWidth(), image.getHeight());
        image.upload(0, 0, 0, 0, 0, image.getWidth(), image.getHeight(), false, false, true, true);
        bind();
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }

    /** The game resets filtering to blocky before each draw; keep it smooth. */
    @Override
    public void setFilter(boolean blur, boolean mipmap) {
        super.setFilter(true, true);
    }
}
