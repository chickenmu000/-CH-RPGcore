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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * 키
 *   G  장비창
 *   Y  스킬창
 *   R  스킬 모드 켜기/끄기 (켜져 있으면 1~4 = 스킬 1~4칸)
 */
public final class RpgCoreClient implements ClientModInitializer {

    public static final String VERSION = "1.3.0";

    private static KeyMapping equipmentKey;
    private static KeyMapping skillKey;
    private static KeyMapping skillModeKey;
    private static boolean helloSent = false;

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playC2S().register(RpgPayload.TYPE, RpgPayload.CODEC);
        // 서버 -> 클라도 등록해야 서버가 "모드 사용자"로 알아봐요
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
                "key.chrpg.equipment", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));
        skillKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.skills", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, category));
        skillModeKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.skill_mode", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, category));

        // 스킬 모드에서는 1~4 키를 기본 핫바 처리보다 먼저 가로채요
        ClientTickEvents.START_CLIENT_TICK.register(RpgCoreClient::onStartTick);
        ClientTickEvents.END_CLIENT_TICK.register(RpgCoreClient::onEndTick);

        HudRenderer.register();
    }

    private static boolean serverReady() {
        return ClientPlayNetworking.canSend(RpgPayload.TYPE);
    }

    private static void send(String msg) {
        if (serverReady()) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    private static void onStartTick(Minecraft mc) {
        if (!ClientState.skillMode || mc.player == null || mc.screen != null) return;
        for (int i = 0; i < ClientState.SKILL_SLOTS; i++) {
            KeyMapping hotbarKey = mc.options.keyHotbarSlots[i];
            while (hotbarKey.consumeClick()) {
                send("cast|" + i);
            }
        }
    }

    private static void onEndTick(Minecraft mc) {
        if (!helloSent && mc.player != null && serverReady()) {
            send("hello|" + VERSION);
            helloSent = true;
        }

        while (equipmentKey.consumeClick()) {
            if (mc.player != null && mc.screen == null) send("open_equipment");
        }
        while (skillKey.consumeClick()) {
            if (mc.player != null && mc.screen == null) send("open_skills");
        }
        while (skillModeKey.consumeClick()) {
            if (mc.player == null || mc.screen != null) continue;
            if (!ClientState.skillsReady) {
                mc.gui.setOverlayMessage(Component.literal("§7이 서버에서는 스킬을 쓸 수 없어요"), false);
                continue;
            }
            ClientState.skillMode = !ClientState.skillMode;
            mc.gui.setOverlayMessage(Component.literal(ClientState.skillMode
                    ? "§6스킬 모드 ON §7- 1~4 키로 스킬 사용"
                    : "§7스킬 모드 OFF"), false);
        }
    }

    public static String skillModeKeyName() {
        String s = skillModeKey == null ? "R" : skillModeKey.getTranslatedKeyMessage().getString();
        return s.length() > 4 ? s.substring(0, 4) : s;
    }
}
