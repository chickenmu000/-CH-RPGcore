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
 *   `  스킬 모드 켜기/끄기 (1 왼쪽 물결 키)
 *
 * 스킬 모드가 켜져 있으면
 *   1~4      일반 스킬 1~4칸
 *   R        일반 스킬 R칸
 *   F        궁극기
 *   좌클릭   기본공격 스킬   (블록 캐기·때리기 대신)
 *   우클릭   일반 스킬 우클릭칸 (아이템 사용 대신)
 */
public final class RpgCoreClient implements ClientModInitializer {

    public static final String VERSION = "1.21.6";

    private static KeyMapping equipmentKey;
    private static KeyMapping skillKey;
    private static KeyMapping skillModeKey;
    private static KeyMapping skillRKey;
    private static boolean helloSent = false;
    private static long helloAt = 0;
    private static int helloTries = 0;

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playC2S().register(RpgPayload.TYPE, RpgPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PhotoPayload.TYPE, PhotoPayload.CODEC);
        // 서버 -> 클라도 등록해야 서버가 "모드 사용자"로 알아봐요
        PayloadTypeRegistry.playS2C().register(RpgPayload.TYPE, RpgPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(RpgPayload.TYPE,
                (payload, context) -> ClientState.handle(payload.data()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientState.reset();
            helloSent = false;
            helloTries = 0;
        });

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("chrpg", "main"));
        equipmentKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.equipment", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));
        skillKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.skills", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, category));
        skillModeKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.skill_mode", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT, category));
        skillRKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.skill_r", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, category));

        // 스킬 모드에서는 1~4, F, 좌·우클릭을 기본 처리보다 먼저 가로채요
        ClientTickEvents.START_CLIENT_TICK.register(RpgCoreClient::onStartTick);
        ClientTickEvents.END_CLIENT_TICK.register(RpgCoreClient::onEndTick);

        HudRenderer.register();
        MobPlates.register();
        QuestTracker.register();
        InfoHud.register();
        PalCapture.register();

        // RPG 장비 카드형 툴팁
        net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback.EVENT.register(
                data -> data instanceof RpgTooltip.Data d ? new RpgTooltip(d) : null);
    }

    private static boolean serverReady() {
        return ClientPlayNetworking.canSend(RpgPayload.TYPE);
    }

    private static void send(String msg) {
        if (serverReady()) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    private static void onStartTick(Minecraft mc) {
        PhotoCapture.tick(mc);
        PlayerMenuScreen.tick(mc); // 다른 플레이어 휠 클릭 = 플레이어 메뉴
        PalCapture.tick(mc); // 펠 포획 Q 조준 (전투 모드보다 먼저)
        if (!ClientState.skillMode || mc.player == null || mc.screen != null) return;
        // 전투 모드: 인벤토리(E)·버리기(Q)·핫바 5~9 잠금 (서버도 막아요)
        while (mc.options.keyInventory.consumeClick()) {
            mc.gui.setOverlayMessage(Component.literal("§c전투 모드에서는 인벤토리를 열 수 없어요 §7(" + skillModeKeyName() + " 키로 해제)"), false);
        }
        while (mc.options.keyDrop.consumeClick()) { }
        for (int i = 4; i < 9; i++) {
            while (mc.options.keyHotbarSlots[i].consumeClick()) { }
        }
        // 1~4
        for (int i = 0; i < 4; i++) {
            while (mc.options.keyHotbarSlots[i].consumeClick()) send("cast|" + i);
        }
        // R
        while (skillRKey.consumeClick()) send("cast|4");
        // F (원래: 왼손으로 바꾸기)
        while (mc.options.keySwapOffhand.consumeClick()) send("cast|5");
        // 좌클릭 (원래: 공격·캐기) — 누르고 있어도 블록이 안 캐지게 눌림 해제
        while (mc.options.keyAttack.consumeClick()) send("cast|6");
        mc.options.keyAttack.setDown(false);
        // 우클릭 (원래: 아이템 사용)
        while (mc.options.keyUse.consumeClick()) send("cast|7");
        mc.options.keyUse.setDown(false);
    }

    private static void onEndTick(Minecraft mc) {
        // 서버가 스킬 칸을 보내줄 때까지 3초마다 다시 인사 (처음 인사가 너무 일러서 빠지는 경우)
        long now = System.currentTimeMillis();
        if (mc.player != null && serverReady() && !ClientState.skillsReady
                && (!helloSent || (now - helloAt > 3000 && helloTries < 20))) {
            send("hello|" + VERSION);
            helloSent = true;
            helloAt = now;
            helloTries++;
        }

        if (!ClientState.skillMode) {
            while (skillRKey.consumeClick()) { /* 스킬 모드가 아닐 때는 무시 */ }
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
                if (serverReady()) {
                    // 서버에 CH-RPGcore 채널은 있는데 아직 답이 없어요 -> 바로 다시 인사
                    send("hello|" + VERSION);
                    helloAt = System.currentTimeMillis();
                    mc.gui.setOverlayMessage(Component.literal("§7서버와 연결 중이에요. 잠시 뒤 다시 눌러 주세요"), false);
                } else {
                    mc.gui.setOverlayMessage(Component.literal("§7이 서버에서는 전투 모드를 쓸 수 없어요 §8(CH-RPGcore 없음)"), false);
                }
                continue;
            }
            // 켜고 끄는 건 서버가 정해요 (무기 쥐여주기·인벤토리 잠금) -> 답장 mode|0/1
            send("mode_toggle");
        }
    }

    public static String skillModeKeyName() {
        String s = skillModeKey == null ? "R" : skillModeKey.getTranslatedKeyMessage().getString();
        return s.length() > 4 ? s.substring(0, 4) : s;
    }
}
