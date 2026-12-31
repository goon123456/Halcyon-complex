package com.halcyon.mixin;

import java.util.List;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What a player has on is drawn by these, one after another. For client/Armor.java. */
@Mixin(LivingEntityRenderer.class)
public interface LayersAccessor {
    @Accessor("layers")
    List<RenderLayer<?, ?>> halcyon$layers();
}
