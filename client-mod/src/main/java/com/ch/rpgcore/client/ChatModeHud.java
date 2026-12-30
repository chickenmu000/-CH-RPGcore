package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * 채팅창을 열면 입력칸 위에 지금 채팅 모드 (마을 · 파티 · 전체)
 *  서버: chm|village/party/all
 */
public final class ChatModeHud {

    static volatile String mode = "all";
    private static long changedAt;

    private ChatModeHud() {}

    public static void handle(String[] p) {
        String m = p.length > 1 ? p[1] : "all";
        if (!m.equals(mode)) changedAt = System.currentTimeMillis();
        mode = m;
    }

    public static void reset() {
        mode = "all";
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof ChatScreen)) return;
            ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> draw(g, s.height));
        });
    }

    private static void draw(GuiGraphics g, int height) {
        if (!net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(RpgPayload.TYPE)) return;
        String label;
        int color, bg;
        switch (mode) {
            case "village" -> { label = "● 마을 채팅"; color = 0xFF7BC88A; bg = 0xC0142A1A; }
            case "party" -> { label = "● 파티 채팅"; color = 0xFFF2C14E; bg = 0xC02A2414; }
            default -> { label = "● 전체 채팅"; color = 0xFFE8ECF2; bg = 0xC0141820; }
        }
        var font = Minecraft.getInstance().font;
        String key = RpgCoreClient.chatKeyName();
        String hint = "  [" + key + "] 바꾸기";
        int w = font.width(label) + (int) (font.width(hint) * 0.75f) + 10;
        int x = 2, y = height - 28;
        long since = System.currentTimeMillis() - changedAt;
        int lift = since < 250 ? (int) (4 * (1 - since / 250f)) : 0;
        g.fill(x, y - lift, x + w, y + 12 - lift, bg);
        g.fill(x, y - lift, x + 2, y + 12 - lift, color);
        g.drawString(font, label, x + 5, y + 2 - lift, color, true);
        g.pose().pushMatrix();
        g.pose().translate(x + 6 + font.width(label), y + 3.5f - lift);
        g.pose().scale(0.75f, 0.75f);
        g.drawString(font, hint, 0, 0, 0xFF8A94A3, false);
        g.pose().popMatrix();
    }
}
