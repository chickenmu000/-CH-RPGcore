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

    public static final String VERSION = "1.24.1";

    private static KeyMapping equipmentKey;
    private static KeyMapping skillKey;
    private static KeyMapping skillModeKey;
    private static KeyMapping skillRKey;
    private static KeyMapping buskingKey;
    private static KeyMapping palKey;
    private static KeyMapping villageKey;
    private static KeyMapping chatModeKey;
    private static boolean helloSent = false;
    private static long helloAt = 0;
    private static int helloTries = 0;
    private static boolean modsSent = false;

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
            helloTries = 0;
            modsSent = false;
            BuskingHud.state = null;
            ChatModeHud.reset();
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

        buskingKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.busking", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, category));

        palKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.pal", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, category));
        villageKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.village", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, category));
        chatModeKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chrpg.chat_mode", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, category));

        // 스킬 모드에서는 1~4, F, 좌·우클릭을 기본 처리보다 먼저 가로채요
        ClientTickEvents.START_CLIENT_TICK.register(RpgCoreClient::onStartTick);
        ClientTickEvents.END_CLIENT_TICK.register(RpgCoreClient::onEndTick);

        HudRenderer.register();
        RaidHud.register();
        MobPlates.register();
        QuestTracker.register();
        GuideHud.register();
        InfoHud.register();
        BuffHud.register();
        BuskingHud.register();
        RaidCutscene.register();
        AttackMotions.init();
        ZoneBanner.register();
        EffectSettings.load();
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
            while (mc.options.keyHotbarSlots[i].consumeClick()) press(i);
        }
        // R
        while (skillRKey.consumeClick()) press(4);
        // F (원래: 왼손으로 바꾸기)
        while (mc.options.keySwapOffhand.consumeClick()) press(5);
        // 좌클릭 (원래: 공격·캐기) — 누르고 있어도 블록이 안 캐지게 눌림 해제
        while (mc.options.keyAttack.consumeClick()) press(6);
        mc.options.keyAttack.setDown(false);
        // 기본공격은 꾹 누르고 있으면 쿨타임마다 계속 나가요
        long now = System.currentTimeMillis();
        if (held(mc, mc.options.keyAttack)) {
            ClientState.SkillSlot b = ClientState.skills[6];
            if (!b.empty() && now >= autoAt && now >= b.cooldownEnd) {
                send("cast|6");
                autoAt = now + 120; // 서버 쿨타임 답이 오기 전에 또 보내지 않게
            }
        }
        // 우클릭 (원래: 아이템 사용)
        while (mc.options.keyUse.consumeClick()) press(7);
        mc.options.keyUse.setDown(false);
        // 쿨타임 중에 누른 스킬: 쿨타임이 끝나면 바로 나가요 (누르고 1초 안이면)
        for (int i = 0; i < pendingAt.length; i++) {
            if (pendingAt[i] == 0) continue;
            if (now - pendingAt[i] > 1000) {
                pendingAt[i] = 0;
                continue;
            }
            if (now >= ClientState.skills[i].cooldownEnd) {
                pendingAt[i] = 0;
                send("cast|" + i);
            }
        }
    }

    private static final long[] pendingAt = new long[ClientState.SKILL_SLOTS];
    private static long autoAt;

    /** 스킬 칸 누르기: 쿨타임 중이면 끝나자마자 쓰도록 기억해 둬요 */
    private static void press(int slot) {
        ClientState.SkillSlot s = ClientState.skills[slot];
        long now = System.currentTimeMillis();
        if (!s.empty() && s.cooldownEnd > now) {
            // 쿨타임 중: 보내지 않고 기억만 (끝나는 순간 한 번 나가요). 쿨타임은 스킬 바에 보여요
            pendingAt[slot] = now;
            return;
        }
        send("cast|" + slot);
    }

    /** 키(마우스 포함)를 실제로 누르고 있는지 — setDown(false) 와 상관없이 */
    private static boolean held(Minecraft mc, net.minecraft.client.KeyMapping key) {
        try {
            String name = key.saveString();
            long win = mc.getWindow().handle();
            if (name.startsWith("key.mouse.")) {
                int btn = switch (name) {
                    case "key.mouse.left" -> org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
                    case "key.mouse.right" -> org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;
                    case "key.mouse.middle" -> org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
                    default -> Integer.parseInt(name.substring("key.mouse.".length())) - 1;
                };
                return org.lwjgl.glfw.GLFW.glfwGetMouseButton(win, btn) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            }
            int code = com.mojang.blaze3d.platform.InputConstants.getKey(name).getValue();
            return code > 0 && org.lwjgl.glfw.GLFW.glfwGetKey(win, code) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        } catch (RuntimeException e) {
            return false;
        }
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
        // 모드 검사용: 깔린 모드 목록을 서버에 한 번 보내요
        if (mc.player != null && serverReady() && helloSent && !modsSent) {
            modsSent = true;
            StringBuilder sb = new StringBuilder("mods|");
            boolean first = true;
            for (net.fabricmc.loader.api.ModContainer m : net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods()) {
                if (!first) sb.append(',');
                sb.append(m.getMetadata().getId());
                first = false;
            }
            send(sb.toString());
        }

        if (!ClientState.skillMode) {
            while (skillRKey.consumeClick()) { /* 스킬 모드가 아닐 때는 무시 */ }
        }

        while (palKey.consumeClick()) {
            if (mc.player != null && mc.screen == null && serverReady()) mc.player.connection.sendCommand("펠");
        }
        while (villageKey.consumeClick()) {
            if (mc.player != null && mc.screen == null && serverReady()) mc.player.connection.sendCommand("마을");
        }
        while (chatModeKey.consumeClick()) {
            if (mc.player != null && mc.screen == null && serverReady()) mc.player.connection.sendCommand("채팅모드 다음");
        }
        while (buskingKey.consumeClick()) {
            if (mc.player != null && mc.screen == null && BuskingHud.state != null) BuskingScreen.open();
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

    public static String chatKeyName() {
        String s = chatModeKey == null ? "." : chatModeKey.getTranslatedKeyMessage().getString();
        return s.length() > 4 ? s.substring(0, 4) : s;
    }

    public static String buskingKeyName() {
        String s = buskingKey == null ? "B" : buskingKey.getTranslatedKeyMessage().getString();
        return s.length() > 4 ? s.substring(0, 4) : s;
    }

    public static boolean isBuskingKey(net.minecraft.client.input.KeyEvent e) {
        return buskingKey != null && KeyBindingHelper.getBoundKeyOf(buskingKey).getValue() == e.key();
    }

    public static String skillModeKeyName() {
        String s = skillModeKey == null ? "R" : skillModeKey.getTranslatedKeyMessage().getString();
        return s.length() > 4 ? s.substring(0, 4) : s;
    }
}
