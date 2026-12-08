package com.ch.rpgcore.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** G키 -> 서버에 장비창 열기 요청. CH-RPGcore 가 없는 서버에서는 아무 일도 안 해요. */
public final class RpgCoreClient implements ClientModInitializer {

    private static KeyMapping equipmentKey;

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playC2S().register(RpgPayload.TYPE, RpgPayload.CODEC);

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
        while (equipmentKey.consumeClick()) {
            if (mc.player == null || mc.screen != null) continue;
            if (!ClientPlayNetworking.canSend(RpgPayload.TYPE)) continue;
            ClientPlayNetworking.send(new RpgPayload("open_equipment"));
        }
    }
}
