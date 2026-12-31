package com.halcyon.network;

import com.halcyon.Halcyon;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** Server to client: what the Quartermaster just handed you is covered in slime. See client/Goop.java. */
public record GoopPayload(ItemStack item) implements CustomPacketPayload {
    public static final Type<GoopPayload> TYPE = new Type<>(Halcyon.id("goop"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GoopPayload> CODEC = ItemStack.STREAM_CODEC.map(GoopPayload::new, GoopPayload::item);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
