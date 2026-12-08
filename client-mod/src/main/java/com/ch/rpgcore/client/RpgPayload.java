package com.ch.rpgcore.client;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** 서버 플러그인(CH-RPGcore)으로 보내는 메시지. 채널 chrpg:main, 내용은 문자열 하나. */
public record RpgPayload(String data) implements CustomPacketPayload {

    public static final Type<RpgPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("chrpg", "main"));

    public static final StreamCodec<ByteBuf, RpgPayload> CODEC =
            ByteBufCodecs.STRING_UTF8.map(RpgPayload::new, RpgPayload::data);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
