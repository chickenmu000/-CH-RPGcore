package com.ch.rpgcore.client;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** 포토존 사진 조각 (클라 → CH-Play). 채널 chplay:photo */
public record PhotoPayload(byte[] data) implements CustomPacketPayload {

    public static final Type<PhotoPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("chplay", "photo"));

    public static final StreamCodec<ByteBuf, PhotoPayload> CODEC =
            ByteBufCodecs.BYTE_ARRAY.map(PhotoPayload::new, PhotoPayload::data);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
