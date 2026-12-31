package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.trade.Goods;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: what the Quartermaster has. Sent to whoever is near, and again after every change. The stock number goes back with every deal. */
public record ShopPayload(int merchant, int points, int stock, List<Goods.Offer> offers) implements CustomPacketPayload {
    public static final Type<ShopPayload> TYPE = new Type<>(Halcyon.id("shop"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShopPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, ShopPayload::merchant, ByteBufCodecs.VAR_INT, ShopPayload::points, ByteBufCodecs.VAR_INT, ShopPayload::stock, Goods.Offer.CODEC.apply(ByteBufCodecs.list(64)), ShopPayload::offers, ShopPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
