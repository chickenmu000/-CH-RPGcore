package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

/**
 * 버스킹 공연판 (CH-Play) — 화면 왼쪽 가운데
 *  서버: bk|무대|공연자들|남은초|관객|박수|팁|역할(0 관객 · 1 공연자 · 2 리더)|박수(0 아직 · 1 가능 · 2 침)|박수까지 남은초 · bk_off · bk_msg|글
 */
public final class BuskingHud {

    public record State(String stage, String names, int left, int audience, int claps, long tips, int role, int clap, int clapIn) {}

    public static volatile State state;
    private static long shownAt, clapsAt;
    private static int lastClaps = -1;
    static String toast = "";
    static long toastAt;

    private static final int PINK = 0xFFFF8FB8, GOLD = 0xFFF2C14E, TEXT = 0xFFE8ECF2, GRAY = 0xFF8A94A3, GREEN = 0xFF7BC88A;

    private BuskingHud() {}

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("chrpg", "busking_hud"), BuskingHud::render);
    }

    private static int num(String[] p, int i) {
        try { return i < p.length ? Integer.parseInt(p[i].trim()) : 0; } catch (RuntimeException e) { return 0; }
    }

    public static void handle(String[] p) {
        switch (p[0]) {
            case "bk_off" -> {
                state = null;
                lastClaps = -1;
                if (Minecraft.getInstance().screen instanceof BuskingScreen) Minecraft.getInstance().setScreen(null);
            }
            case "bk_msg" -> {
                toast = p.length > 1 ? p[1].replaceAll("(?i)&[0-9a-fk-or]|§.", "") : "";
                toastAt = System.currentTimeMillis();
            }
            default -> {
                long tips = 0;
                try { tips = Long.parseLong(p.length > 6 ? p[6].trim() : "0"); } catch (RuntimeException ignored) { }
                State n = new State(p.length > 1 ? p[1] : "", p.length > 2 ? p[2] : "", num(p, 3), num(p, 4), num(p, 5), tips, num(p, 7), num(p, 8), num(p, 9));
                if (state == null) shownAt = System.currentTimeMillis();
                if (lastClaps >= 0 && n.claps() > lastClaps) clapsAt = System.currentTimeMillis();
                lastClaps = n.claps();
                state = n;
            }
        }
    }

    static String money(long v) {
        return java.text.NumberFormat.getIntegerInstance(java.util.Locale.KOREA).format(v);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        State s = state;
        Minecraft mc = Minecraft.getInstance();
        if (s == null || mc.player == null || mc.options.hideGui) return;
        Font f = mc.font;
        long now = System.currentTimeMillis();
        float in = Math.min(1, (now - shownAt) / 250f);
        int w = 150, h = 62;
        int x = (int) (-w + (w + 6) * in), y = g.guiHeight() / 2 - h / 2 - 20;
        g.fill(x, y, x + w, y + h, 0xD0141020);
        int edge = now - clapsAt < 600 ? PINK : 0xFF4A3A5A;
        g.fill(x, y, x + w, y + 1, edge);
        g.fill(x, y + h - 1, x + w, y + h, edge);
        g.fill(x, y, x + 1, y + h, edge);
        g.fill(x + w - 1, y, x + w, y + h, edge);
        g.fill(x + 1, y + 1, x + 3, y + h - 1, PINK);
        float bob = (float) Math.sin(now / 300.0) * 1.5f;
        g.drawString(f, "♪", x + 7, (int) (y + 5 + bob), PINK, true);
        g.drawString(f, "버스킹 · " + clip(f, s.stage(), 90), x + 17, y + 5, PINK, true);
        g.drawString(f, clip(f, s.names(), w - 14), x + 7, y + 17, TEXT, false);
        String time = (s.left() / 60) + ":" + String.format("%02d", s.left() % 60);
        g.drawString(f, "남은 " + time + "  ·  관객 " + s.audience(), x + 7, y + 29, GRAY, false);
        float pop = now - clapsAt < 600 ? 1 + 0.3f * (1 - (now - clapsAt) / 600f) : 1;
        g.pose().pushMatrix();
        g.pose().translate(x + 7, y + 41);
        g.pose().scale(pop, pop);
        g.drawString(f, "✋ " + s.claps(), 0, 0, PINK, true);
        g.pose().popMatrix();
        g.drawString(f, "✦ " + money(s.tips()) + "원", x + 50, y + 41, GOLD, true);
        String hint;
        int hc;
        String key = RpgCoreClient.buskingKeyName();
        if (s.role() > 0) {
            hint = "[" + key + "] 공연 메뉴";
            hc = GRAY;
        } else if (s.clap() == 1) {
            hint = "[" + key + "] 박수 · 팁";
            hc = ((now / 400) % 2 == 0) ? PINK : TEXT;
        } else if (s.clap() == 0) {
            hint = "박수까지 " + s.clapIn() + "초 · [" + key + "] 팁";
            hc = GRAY;
        } else {
            hint = "박수 완료 ✔ · [" + key + "] 팁";
            hc = GREEN;
        }
        small(g, f, hint, x + 7, y + 53, hc);
        if (!toast.isEmpty() && now - toastAt < 2500 && !(mc.screen instanceof BuskingScreen)) {
            int tw = f.width(toast) + 12;
            int tx = g.guiWidth() / 2 - tw / 2, ty = g.guiHeight() - 72;
            g.fill(tx, ty, tx + tw, ty + 14, 0xD0141020);
            g.drawString(f, toast, tx + 6, ty + 3, TEXT, true);
        }
    }

    private static void small(GuiGraphics g, Font f, String s, int x, int y, int c) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.75f, 0.75f);
        g.drawString(f, s, 0, 0, c, false);
        g.pose().popMatrix();
    }

    private static String clip(Font f, String s, int w) {
        if (f.width(s) <= w) return s;
        while (!s.isEmpty() && f.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }
}
