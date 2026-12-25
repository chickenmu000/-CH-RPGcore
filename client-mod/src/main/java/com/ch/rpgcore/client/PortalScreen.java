package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 스폰 포탈 (CH-Play)
 *  서버: portal|열기|마지막있음|마지막설명|마을이름|랜덤쿨초|야생월드|같이갈파티원수 · portal_msg|글 · portal_close
 *  클라: portal_random · portal_last (|party = 파티원과 함께) · portal_town · portal_close
 */
public final class PortalScreen extends Screen {

    private static final int W = 324, H = 196;
    private static final int TEXT = 0xFFEDE7FF, GRAY = 0xFF9A90B8, FAINT = 0xFF5E5578;
    private static final int PURPLE = 0xFFB98CFF, GOLD = 0xFFF2C86B, GREEN = 0xFF7BD88F, ORANGE = 0xFFFFB46B, RED = 0xFFFF7A6B;

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private boolean hasLast;
    private String lastDesc = "", village = "", wildWorld = "";
    private long cooldownUntil;
    private String message = "";
    private long messageAt;
    private boolean sent;
    /** 같이 갈 수 있는 파티원 수 (내가 파티장일 때) · 고르는 중인 이동 */
    private int mates;
    private String choosing;
    private final List<Hit> hits = new ArrayList<>();
    private final long openedAt = System.currentTimeMillis();

    private PortalScreen() {
        super(Component.literal("차원 포탈"));
    }

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    public static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        PortalScreen s = mc.screen instanceof PortalScreen x ? x : new PortalScreen();
        s.hasLast = get(p, 2).equals("1");
        s.lastDesc = get(p, 3);
        s.village = strip(get(p, 4));
        long cd = 0;
        try { cd = Long.parseLong(get(p, 5).trim()); } catch (RuntimeException ignored) {}
        s.cooldownUntil = System.currentTimeMillis() + cd * 1000;
        s.wildWorld = get(p, 6);
        try { s.mates = Integer.parseInt(get(p, 7).trim()); } catch (RuntimeException e) { s.mates = 0; }
        s.choosing = null;
        s.sent = false;
        if (mc.screen != s) mc.setScreen(s);
    }

    public static void message(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof PortalScreen s) {
            s.message = strip(get(p, 1));
            s.messageAt = System.currentTimeMillis();
            s.sent = false;
        }
    }

    public static void closeNow() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof PortalScreen s) {
            s.closing = true;
            mc.setScreen(null);
        }
    }

    private boolean closing;

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    @Override
    public void onClose() {
        if (!closing) send("portal_close");
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        long now = System.currentTimeMillis();
        float t = (now - openedAt) / 1000f;
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0xA0000000);

        // 판: 우주 같은 배경
        g.fillGradient(x, y, x + W, y + H, 0xF6160E2A, 0xF6070512);
        // 별
        Random r = new Random(7);
        for (int i = 0; i < 60; i++) {
            int sx = x + 4 + r.nextInt(W - 8), sy = y + 4 + r.nextInt(H - 8);
            int a = (int) (60 + 80 * (0.5 + 0.5 * Math.sin(t * (1 + r.nextFloat() * 2) + i)));
            g.fill(sx, sy, sx + 1, sy + 1, (a << 24) | 0xFFFFFF);
        }
        // 소용돌이
        int cx = x + W / 2, cy = y + H / 2 + 8;
        for (int i = 0; i < 90; i++) {
            double k = i / 90.0;
            double ang = t * 1.4 + k * Math.PI * 6;
            double rad = 8 + k * 70;
            int px = cx + (int) (Math.cos(ang) * rad), py = cy + (int) (Math.sin(ang) * rad * 0.55);
            int a = (int) (110 * (1 - k));
            g.fill(px, py, px + 2, py + 2, (a << 24) | 0x8A4BFF);
        }
        border(g, x, y, W, H, 0xFF6B4BA8);
        border(g, x + 2, y + 2, W - 4, H - 4, 0xFF2C2148);

        String title = "✦ 차원 포탈 ✦";
        int glow = mix(PURPLE, GOLD, (float) (0.5 + 0.5 * Math.sin(t * 2)));
        g.drawString(font, title, x + W / 2 - font.width(title) / 2, y + 9, glow, true);
        small(g, "어디로 떠날까요?", x + W / 2, y + 21, GRAY, true);

        int cw = (W - 36) / 2, ch = H - 52, cyTop = y + 32;
        int lx = x + 12, rx = x + 24 + cw;

        // ---------------- 야생 카드
        boolean lh = mx >= lx && mx < lx + cw && my >= cyTop && my < cyTop + ch;
        card(g, lx, cyTop, cw, ch, 0xFF1E4A2C, 0xFF0B1610, lh ? GREEN : 0xFF2F6B40, t);
        icon(g, new ItemStack(Items.GRASS_BLOCK), lx + 10, cyTop + 8, t);
        g.drawString(font, "야생", lx + 36, cyTop + 10, GREEN, true);
        small(g, wildWorld.isEmpty() ? "자원을 모으는 넓은 땅" : wildWorld + " · 자원을 모으는 넓은 땅", lx + 36, cyTop + 21, GRAY, false);

        long cdLeft = Math.max(0, (cooldownUntil - now + 999) / 1000);
        int by = cyTop + 38;
        button(g, lx + 8, by, cw - 16, 34, new ItemStack(Items.ENDER_PEARL), "랜덤 이동",
                cdLeft > 0 ? cdLeft + "초 뒤에 다시 쓸 수 있어요" : "아무 곳으로 멀리 떠나요",
                GREEN, cdLeft == 0 && !sent, mx, my, t, () -> pick("portal_random"));
        button(g, lx + 8, by + 40, cw - 16, 34, new ItemStack(hasLast ? Items.RECOVERY_COMPASS : Items.COMPASS), "마지막 위치",
                hasLast ? lastDesc : "아직 기록이 없어요",
                0xFF7CC8FF, hasLast && !sent, mx, my, t, () -> pick("portal_last"));

        // ---------------- 마을 카드
        boolean rh = mx >= rx && mx < rx + cw && my >= cyTop && my < cyTop + ch;
        card(g, rx, cyTop, cw, ch, 0xFF4A321C, 0xFF170F08, rh ? ORANGE : 0xFF6B4A2A, t);
        icon(g, new ItemStack(Items.BELL), rx + 10, cyTop + 8, t);
        g.drawString(font, "마을", rx + 36, cyTop + 10, ORANGE, true);
        small(g, "우리 마을로 돌아가요", rx + 36, cyTop + 21, GRAY, false);
        if (village.isEmpty()) {
            String m1 = "마을이 없어요";
            g.drawString(font, m1, rx + cw / 2 - font.width(m1) / 2, by + 14, FAINT, false);
            small(g, "/마을 생성 <이름> 으로 만들 수 있어요", rx + cw / 2, by + 28, FAINT, true);
        } else {
            String vn = clip(village, cw - 20);
            g.drawString(font, vn, rx + cw / 2 - font.width(vn) / 2, by + 4, TEXT, true);
            button(g, rx + 8, by + 40, cw - 16, 34, new ItemStack(Items.OAK_DOOR), "마을로 가기", "마을 집으로 이동해요",
                    ORANGE, !sent, mx, my, t, () -> act("portal_town"));
        }

        // 파티원과 함께 갈지 고르기
        if (choosing != null) {
            hits.clear();
            g.fill(x + 3, y + 3, x + W - 3, y + H - 3, 0xD8070512);
            String q = choosing.equals("portal_random") ? "랜덤 이동" : "마지막 위치";
            g.drawString(font, q, x + W / 2 - font.width(q) / 2, y + 40, GREEN, true);
            small(g, "파티원과 함께 갈까요?", x + W / 2, y + 54, GRAY, true);
            int bw = 200, bx = x + (W - bw) / 2;
            String go = choosing;
            button(g, bx, y + 68, bw, 34, new ItemStack(Items.ENDER_PEARL), "혼자 이동", "나만 떠나요",
                    0xFF7CC8FF, !sent, mx, my, t, () -> act(go));
            button(g, bx, y + 108, bw, 34, new ItemStack(Items.TOTEM_OF_UNDYING), "파티원과 함께 이동",
                    "파티원 " + mates + "명에게 같이 가자고 해요 · 수락하면 내 옆으로",
                    PURPLE, !sent, mx, my, t, () -> act(go + "|party"));
            boolean bh = mx >= x + W / 2 - 30 && mx < x + W / 2 + 30 && my >= y + 150 && my < y + 162;
            small(g, "◀ 돌아가기", x + W / 2, y + 152, bh ? TEXT : FAINT, true);
            hits.add(new Hit(x + W / 2 - 30, y + 150, 60, 12, () -> choosing = null));
        }

        // 알림
        if (!message.isEmpty() && now - messageAt < 3000) {
            float fade = now - messageAt > 2400 ? 1 - (now - messageAt - 2400) / 600f : 1;
            int a = (int) (230 * fade);
            String m = clip(message, W - 40);
            int mw = font.width(m) + 16;
            int mxp = x + W / 2, myp = y + H - 16;
            g.fill(mxp - mw / 2, myp - 3, mxp + mw / 2, myp + 11, (a << 24) | 0x0C0A16);
            border(g, mxp - mw / 2, myp - 3, mw, 14, (a << 24) | (RED & 0xFFFFFF));
            g.drawString(font, m, mxp - font.width(m) / 2, myp, (Math.max(8, a) << 24) | 0xFFD6D0, false);
        } else {
            small(g, "ESC 로 닫기", x + W / 2, y + H - 12, FAINT, true);
        }
    }

    /** 파티장이고 같이 갈 파티원이 있으면 먼저 물어봐요 */
    private void pick(String msg) {
        if (mates > 0) choosing = msg;
        else act(msg);
    }

    private void act(String msg) {
        if (sent) return;
        sent = true;
        send(msg);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.2f, 1.2f);
    }

    private static void card(GuiGraphics g, int x, int y, int w, int h, int top, int bot, int edge, float t) {
        g.fillGradient(x, y, x + w, y + h, (0xE0 << 24) | (top & 0xFFFFFF), (0xE0 << 24) | (bot & 0xFFFFFF));
        border(g, x, y, w, h, edge);
        // 위쪽 빛줄기
        int sweep = (int) ((t * 40) % (w + 40)) - 20;
        for (int i = 0; i < 14; i++) {
            int sx = x + sweep + i;
            if (sx > x && sx < x + w - 1) g.fill(sx, y + 1, sx + 1, y + 2, ((int) (90 * (1 - i / 14f)) << 24) | 0xFFFFFF);
        }
    }

    private void icon(GuiGraphics g, ItemStack it, int x, int y, float t) {
        float bob = (float) Math.sin(t * 2.4) * 1.2f;
        g.pose().pushMatrix();
        g.pose().translate(x, y + bob);
        g.pose().scale(1.4f, 1.4f);
        g.renderItem(it, 0, 0);
        g.pose().popMatrix();
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, ItemStack icon, String label, String sub,
                        int color, boolean on, int mx, int my, float t, Runnable r) {
        boolean hover = on && mx >= x && mx < x + w && my >= y && my < y + h;
        int bg = on ? (hover ? mix(color, 0xFF000000, 0.55f) : 0xFF14101F) : 0xFF0F0D16;
        g.fill(x, y, x + w, y + h, bg);
        border(g, x, y, w, h, on ? (hover ? color : mix(color, 0xFF000000, 0.5f)) : 0xFF2A2638);
        g.renderItem(icon, x + 6, y + (h - 16) / 2);
        g.drawString(font, label, x + 28, y + 7, on ? color : FAINT, true);
        small(g, clip(sub, (w - 34) * 2), x + 28, y + 19, on ? GRAY : FAINT, false);
        if (hover) {
            String arrow = "➜";
            int ax = x + w - 12 + (int) (Math.sin(t * 6) * 2);
            g.drawString(font, arrow, ax, y + h / 2 - 4, color, false);
        }
        if (on) hits.add(new Hit(x, y, w, h, r));
    }

    private static int mix(int a, int b, float k) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * k) << 16) | ((int) (ag + (bg - ag) * k) << 8) | (int) (ab + (bb - ab) * k);
    }

    private void small(GuiGraphics g, String s, int x, int y, int color, boolean center) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f, 0.5f);
        g.drawString(font, s, center ? -font.width(s) / 2 : 0, 0, color, false);
        g.pose().popMatrix();
    }

    private String clip(String s, int w) {
        if (s == null) return "";
        if (font.width(s) <= w) return s;
        while (!s.isEmpty() && font.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static void border(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y, x + 1, y + h, c);
        g.fill(x + w - 1, y, x + w, y + h, c);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (Hit h : new ArrayList<>(hits)) {
            if (h.in(event.x(), event.y())) {
                h.action().run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
