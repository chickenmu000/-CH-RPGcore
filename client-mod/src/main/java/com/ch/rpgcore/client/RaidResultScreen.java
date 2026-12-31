package com.ch.rpgcore.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 레이드 결과 화면 (클리어하면 떠요 · 10초 뒤 돌아갈 때 닫혀요)
 *  서버: raid_result|단계|보스|걸린시간|남은초|이름~uuid~직업~피해~치유~mvp(1/0);..
 */
public final class RaidResultScreen extends Screen {

    record Card(String name, UUID id, String job, double dealt, double healed, boolean mvp) {}

    private static final int TEXT = 0xFFE8ECF4, DIM = 0xFF9AA6BC, GOLD = 0xFFF2C14E, GREEN = 0xFF7CE08A, DMG = 0xFFF5D37A;
    private static final int CARD_BG1 = 0xF0142238, CARD_BG2 = 0xF00A1222, EDGE = 0xFF3C5A86, EDGE_MVP = 0xFFE9B949;

    private String stage = "", boss = "", time = "";
    private long closeAt;
    private final List<Card> cards = new ArrayList<>();
    private final long openedAt = System.currentTimeMillis();
    private int closeX, closeY, closeW, closeH;

    private RaidResultScreen() {
        super(Component.literal("레이드 결과"));
    }

    static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            RaidResultScreen s = new RaidResultScreen();
            s.stage = strip(get(p, 1));
            s.boss = strip(get(p, 2));
            s.time = get(p, 3);
            s.closeAt = System.currentTimeMillis() + Math.max(1, num(get(p, 4))) * 1000L;
            for (String m : get(p, 5).split(";")) {
                String[] a = m.split("~", -1);
                if (a.length < 6) continue;
                UUID id = null;
                try {
                    id = UUID.fromString(a[1]);
                } catch (IllegalArgumentException ignored) {
                }
                s.cards.add(new Card(a[0], id, a[2], dbl(a[3]), dbl(a[4]), a[5].equals("1")));
            }
            if (s.cards.isEmpty()) return;
            mc.setScreen(s);
        });
    }

    private static String get(String[] p, int i) {
        return i < p.length ? p[i] : "";
    }

    private static long num(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double dbl(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String strip(String s) {
        return s.replaceAll("[&§][0-9a-fk-orA-FK-OR]", "");
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        // 흐림 없이 (render 에서 어둡게)
    }

    @Override
    public void tick() {
        if (System.currentTimeMillis() >= closeAt) onClose();
    }

    private float t() {
        return (System.currentTimeMillis() - openedAt) / 1000f;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        float t = t();
        float fade = Math.min(1f, t / 0.3f);
        g.fill(0, 0, width, height, ((int) (0xB0 * fade) << 24) | 0x050A14);

        int n = cards.size();
        int cw = Math.min(118, (width - 40) / Math.max(1, n) - 10);
        int ch = Math.min(height - 80, 210);
        int gap = 10;
        int total = n * cw + (n - 1) * gap;
        int x0 = (width - total) / 2;
        int y0 = Math.max(46, (height - ch) / 2 + 12);

        // 제목 줄
        int topY = y0 - 40;
        g.fillGradient(x0 - 10, topY, x0 + total + 10, topY + 18, 0x00000000, 0x00000000);
        g.fill(width / 2 - 90, topY + 16, width / 2 + 90, topY + 17, 0x553C5A86);
        String title = "레이드 결과";
        g.pose().pushMatrix();
        g.pose().translate(width / 2f, topY);
        g.pose().scale(1.4f, 1.4f);
        g.drawString(font, title, -font.width(title) / 2, 0, TEXT, true);
        g.pose().popMatrix();
        String sub = stage + "  ·  " + time;
        g.drawString(font, sub, width / 2 - font.width(sub) / 2, topY + 22, DIM, false);

        // 닫기
        long left = Math.max(0, (closeAt - System.currentTimeMillis() + 999) / 1000);
        String cl = "[닫기] X";
        closeW = font.width(cl) + 8;
        closeH = 12;
        closeX = width - closeW - 10;
        closeY = 10;
        boolean hv = mx >= closeX && mx < closeX + closeW && my >= closeY && my < closeY + closeH;
        g.drawString(font, cl, closeX + 4, closeY + 2, hv ? TEXT : DIM, false);
        String cd = left + "초 뒤 돌아가요";
        g.drawString(font, cd, width / 2 - font.width(cd) / 2, y0 + ch + 10, DIM, false);

        for (int i = 0; i < n; i++) {
            float ct = Math.max(0f, Math.min(1f, (t - 0.15f - i * 0.12f) / 0.35f));
            if (ct <= 0) continue;
            float ease = 1f - (1f - ct) * (1f - ct);
            Card c = cards.get(i);
            int x = x0 + i * (cw + gap);
            int lift = c.mvp() ? 8 : 0;
            int y = y0 - lift + (int) ((1f - ease) * 24);
            card(g, c, x, y, cw, ch + lift, t - 0.15f - i * 0.12f, mx, my);
        }
    }

    private void card(GuiGraphics g, Card c, int x, int y, int w, int h, float ct, int mx, int my) {
        int edge = c.mvp() ? EDGE_MVP : EDGE;
        g.fillGradient(x, y, x + w, y + h, CARD_BG1, CARD_BG2);
        Theme.outline(g, x, y, w, h, edge);
        Theme.outline(g, x + 2, y + 2, w - 4, h - 4, (c.mvp() ? 0x55E9B949 : 0x333C5A86));
        if (c.mvp()) {
            // 위 보석
            int cx = x + w / 2;
            for (int i = 0; i < 5; i++) g.fill(cx - i, y - 5 + i, cx + i + 1, y - 4 + i, 0xFFF5A524);
            for (int i = 0; i < 4; i++) g.fill(cx - 3 + i, y + i, cx + 4 - i, y + 1 + i, 0xFFF5A524);
        }
        int mid = x + w / 2;
        String nm = clip(c.name(), w - 8);
        g.drawString(font, nm, mid - font.width(nm) / 2, y + 10, TEXT, true);
        String job = c.job().isEmpty() ? "-" : c.job();
        g.drawString(font, job, mid - font.width(job) / 2, y + 21, GOLD, false);

        // 캐릭터
        int statH = 40;
        int bodyTop = y + 34, bodyBot = y + h - statH - (c.mvp() ? 16 : 4);
        Player e = c.id() == null || minecraft == null || minecraft.level == null ? null : minecraft.level.getPlayerByUUID(c.id());
        int size = Math.max(20, (bodyBot - bodyTop) / 2 - 4);
        if (e != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 6, bodyTop, x + w - 6, bodyBot, size, 0.0625F,
                    mid, bodyTop + (bodyBot - bodyTop) / 3f, e);
        } else {
            int fs = Math.min(48, w - 40);
            int fy = bodyTop + (bodyBot - bodyTop - fs) / 2;
            PlayerInfo info = c.id() == null || minecraft == null || minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(c.id());
            g.fill(mid - fs / 2 - 1, fy - 1, mid + fs / 2 + 1, fy + fs + 1, 0xFF3A3546);
            if (info != null) PlayerFaceRenderer.draw(g, info.getSkin(), mid - fs / 2, fy, fs);
            else g.fill(mid - fs / 2, fy, mid + fs / 2, fy + fs, 0xFF6A5A4A);
        }
        if (c.mvp()) {
            float pulse = 0.75f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 250.0);
            int a = (int) (255 * pulse);
            String mvp = "• MVP •";
            g.pose().pushMatrix();
            g.pose().translate(mid, bodyBot + 2);
            g.pose().scale(1.5f, 1.5f);
            g.drawString(font, mvp, -font.width(mvp) / 2, 0, (a << 24) | 0xF2C14E, true);
            g.pose().popMatrix();
        }

        // 아래 기록
        int sy = y + h - statH;
        g.fill(x + 1, sy, x + w - 1, y + h - 1, c.mvp() ? 0x663A1E1E : 0x66000000);
        g.fill(x + 1, sy, x + w - 1, sy + 1, c.mvp() ? 0x88E9B949 : 0x553C5A86);
        float count = Math.max(0f, Math.min(1f, (ct - 0.2f) / 1.0f));
        float eased = 1f - (1f - count) * (1f - count) * (1f - count);
        row(g, x, sy + 8, w, true, "데미지", c.dealt() * eased, DMG);
        row(g, x, sy + 23, w, false, "치유량", c.healed() * eased, GREEN);
    }

    private void row(GuiGraphics g, int x, int y, int w, boolean sword, String label, double v, int col) {
        int ix = x + 7;
        if (sword) {
            for (int i = 0; i < 6; i++) {
                g.fill(ix + i, y + i, ix + i + 1, y + i + 1, DIM);
                g.fill(ix + 5 - i, y + i, ix + 6 - i, y + i + 1, DIM);
            }
        } else {
            g.fill(ix + 2, y, ix + 4, y + 6, DIM);
            g.fill(ix, y + 2, ix + 6, y + 4, DIM);
        }
        g.drawString(font, label, ix + 10, y - 1, DIM, false);
        String s = String.format(Locale.ROOT, "%,.1f", v);
        g.drawString(font, s, x + w - 7 - font.width(s), y - 1, col, false);
    }

    private String clip(String s, int maxW) {
        if (font.width(s) <= maxW) return s;
        while (s.length() > 1 && font.width(s + "…") > maxW) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.x() >= closeX && event.x() < closeX + closeW && event.y() >= closeY && event.y() < closeY + closeH) {
            onClose();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }
}
