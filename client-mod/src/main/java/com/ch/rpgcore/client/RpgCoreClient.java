package com.ch.rpgcore.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** G키 -> 서버에 장비창 열기 요청. CH-RPGcore 가 없는 서버에서는 아무 일도 안 해요. */
public final class RpgCoreClient implements ClientModInitializer {

    public static final String VERSION = "1.1.1";
    private static KeyMapping equipmentKey;
    /** 서버에 hello 를 보냈는지 (접속마다 한 번) */
    private static boolean helloSent = false;

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playC2S().register(RpgPayload.TYPE, RpgPayload.CODEC);
        // 서버 -> 클라도 등록해야 서버가 "모드 사용자"로 알아보고 커스텀 장비창 정보를 보내요
        PayloadTypeRegistry.playS2C().register(RpgPayload.TYPE, RpgPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(RpgPayload.TYPE,
                (payload, context) -> ClientState.handle(payload.data()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientState.reset();
            helloSent = false;
        });

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("chrpg", "main"));
        equipmentKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.equipment",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                category));

        ClientTickEvents.END_CLIENT_TICK.register(RpgCoreClient::onTick);
    }

    private static void onTick(Minecraft mc) {
        // 서버가 CH-RPGcore 채널을 열어 두면 "모드 사용자" 라고 알려요
        if (!helloSent && mc.player != null && ClientPlayNetworking.canSend(RpgPayload.TYPE)) {
            ClientPlayNetworking.send(new RpgPayload("hello|" + VERSION));
            helloSent = true;
        }

        while (equipmentKey.consumeClick()) {
            if (mc.player == null || mc.screen != null) continue;
            if (!ClientPlayNetworking.canSend(RpgPayload.TYPE)) continue;
            ClientPlayNetworking.send(new RpgPayload("open_equipment"));
        }
    }
}
