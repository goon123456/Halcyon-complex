package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: I am pushing my way into a duct in front of me. */
public record CrawlPayload() implements CustomPacketPayload {
    public static final Type<CrawlPayload> TYPE = new Type<>(Halcyon.id("crawl"));
    public static final StreamCodec<ByteBuf, CrawlPayload> CODEC = StreamCodec.unit(new CrawlPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
