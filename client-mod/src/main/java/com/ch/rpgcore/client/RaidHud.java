package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * 레이드 화면 (CH-Play)
 *  위: 여러 줄 보스 체력바 (로스트아크 식) + 남은 시간
 *  오른쪽: 파티원 목록 (직업 아이콘 · 이름 · 체력)
 *  서버: raid_hud|단계|보스|체력|최대|줄|남은초|이름~체력%~직업~상태;.. · raid_end
 */
public final class RaidHud {

    private RaidHud() {}

    record Mate(String name, int pct, String job, int state) {}

    private static volatile boolean active;
    private static String stage = "", boss = "";
    private static long hp, max = 1, lastHud;
    private static int lines = 1;
    private static long secLeft;
    private static long secAt;
    private static List<Mate> mates = new ArrayList<>();
    private static String gimmick = "";
    /** 체력바가 잠깐 버텼다가 줄어드는 연출: 보여주는 체력, 마지막으로 맞은 시각, 이번에 들어간 딜 */
    private static double shown = -1;
    private static long shownAt, hitAt, lastHp = -1, dealt;
    private static final long HOLD = 400;

    /** 줄이 하나 깎일 때마다 빨강 → 보라 → 주황 순서로 돌아요 */
    private static final int[] COLORS = {0xFFC81E2B, 0xFF8E2DD6, 0xFFE0861F};

    public static boolean active() {
        return active && System.currentTimeMillis() - lastHud < 5000;
    }

    /** 레이드 밖 파티원 목록: party_hud|이름~체력%~직업~상태;..  (상태 0 보통 · 1 쓰러짐 · 3 다른 곳) · party_hud| = 없음 */
    private static volatile List<Mate> partyMates = new ArrayList<>();
    private static volatile long partyAt;

    static void handleParty(String[] p) {
        partyMates = parse(p.length > 1 ? p[1] : "");
        partyAt = System.currentTimeMillis();
    }

    private static List<Mate> parse(String s0) {
        List<Mate> l = new ArrayList<>();
        if (s0 != null && !s0.isEmpty()) for (String s : s0.split(";")) {
            String[] a = s.split("~", -1);
            if (a.length < 4) continue;
            try {
                l.add(new Mate(a[0], Integer.parseInt(a[1]), a[2], Integer.parseInt(a[3])));
            } catch (NumberFormatException ignored) {
            }
        }
        return l;
    }

    static void handle(String[] p) {
        if (p[0].equals("raid_end")) {
            active = false;
            shown = -1;
            lastHp = -1;
            dealt = 0;
            return;
        }
        if (p.length < 8) return;
        stage = p[1];
        boss = p[2];
        try {
            hp = Long.parseLong(p[3]);
            max = Math.max(1, Long.parseLong(p[4]));
            lines = Math.max(1, Integer.parseInt(p[5]));
            secLeft = Long.parseLong(p[6]);
            secAt = System.currentTimeMillis();
        } catch (NumberFormatException ignored) {
        }
        mates = parse(p.length > 7 ? p[7] : "");
        gimmick = p.length > 8 ? p[8] : "";
        long now = System.currentTimeMillis();
        if (lastHp >= 0 && hp < lastHp) {
            if (now - hitAt > 1200) dealt = 0;
            dealt += lastHp - hp;
            hitAt = now;
        }
        lastHp = hp;
        if (shown < 0 || hp > shown) shown = hp;
        active = true;
        lastHud = System.currentTimeMillis();
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Identifier.fromNamespaceAndPath("chrpg", "raid_hud"), RaidHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        Font f = mc.font;
        if (!active()) {
            if (EffectSettings.partyHud == 0 && System.currentTimeMillis() - partyAt < 3000)
                party(g, f, partyMates, "파티", "");
            return;
        }
        bossBar(g, f);
        party(g, f, mates, stage, "/레이드 떠나기");
    }

    // ------------------------------------------------------------------ 보스 체력바

    /** 남은 줄 수 → 색. 깎인 줄 수 기준이라 첫 줄은 항상 빨강 */
    private static int color(int rem) {
        return COLORS[Math.floorMod(lines - rem, COLORS.length)];
    }

    private static void bossBar(GuiGraphics g, Font f) {
        int W = Math.min(300, g.guiWidth() - 80), H = 11;
        int x = (g.guiWidth() - W) / 2, y = 22;
        long now = System.currentTimeMillis();
        // 맞으면 0.4초 동안은 바가 그대로고 들어간 딜만 하얗게 보여줘요. 그 뒤에 쭉 줄어들어요
        double dt = Math.min(0.2, (now - shownAt) / 1000.0);
        shownAt = now;
        if (shown > hp && now - hitAt > HOLD)
            shown = Math.max(hp, shown - Math.max(max * 0.002, (shown - hp) * 8 * dt));
        double per = (double) max / lines;
        double v = Math.max(0, shown);
        int rem = v <= 0 ? 0 : (int) Math.ceil(v / per - 1e-9);
        double cur = v <= 0 ? 0 : (v - (rem - 1) * per) / per;
        int col = color(rem);
        int under = rem > 1 ? color(rem - 1) : 0xFF1A1418;

        // 이름 (왼쪽 위)
        g.drawString(f, boss, x + 2, y - 11, 0xFFF2EEE6, true);
        // 테두리 · 양 끝 장식
        g.fill(x - 3, y - 3, x + W + 3, y + H + 3, 0xFF0B0A0E);
        g.fill(x - 2, y - 2, x + W + 2, y + H + 2, 0xFF5A4A68);
        g.fill(x - 1, y - 1, x + W + 1, y + H + 1, 0xFF120F16);
        diamond(g, x - 5, y + H / 2, 0xFF8C7AA8);
        diamond(g, x + W + 5, y + H / 2, 0xFF8C7AA8);
        // 아래 줄 색 → 현재 줄
        g.fill(x, y, x + W, y + H, under);
        int fw = (int) Math.round(W * cur);
        g.fill(x, y, x + fw, y + H, col);
        if (shown > hp) {
            // 이번 줄 안에서 들어간 딜 구간
            double from = Math.max(0, (hp - (rem - 1) * per) / per);
            int hw = (int) Math.round(W * from);
            if (fw > hw) g.fill(x + hw, y, x + fw, y + H, now - hitAt <= HOLD ? 0xEEF4EEF4 : 0x99F4EEF4);
        }
        // 윤기
        g.fill(x, y, x + fw, y + 2, 0x40FFFFFF);
        g.fill(x, y + H - 2, x + W, y + H, 0x30000000);
        // 숫자 · 줄 수
        String num = Math.round(v) + "/" + max;
        g.drawString(f, num, x + W / 2 - f.width(num) / 2, y + 2, 0xFFFFFFFF, true);
        String xl = "x" + rem;
        g.drawString(f, xl, x + W - f.width(xl) - 3, y + 2, 0xFFFFFFFF, true);
        // 남은 시간
        long left = Math.max(0, secLeft - (now - secAt) / 1000);
        String t = String.format("%d:%02d", left / 60, left % 60);
        int tw = f.width(t) + 14, tx = x + W / 2 - tw / 2, ty = y + H + 5;
        g.fill(tx, ty, tx + tw, ty + 12, 0xD0101014);
        g.fill(tx, ty, tx + tw, ty + 1, 0xFF4A4458);
        g.fill(tx, ty + 11, tx + tw, ty + 12, 0xFF4A4458);
        g.drawString(f, t, tx + 7, ty + 2, left <= 60 ? 0xFFFF6B6B : 0xFFE8E4F0, true);
        // 기믹 안내
        if (!gimmick.isEmpty()) {
            String gm = "◆ " + gimmick + " ◆";
            int gw = f.width(gm) + 16, gx = x + W / 2 - gw / 2, gy = ty + 16;
            boolean blink = (now / 400) % 2 == 0;
            g.fill(gx, gy, gx + gw, gy + 13, 0xC0140E06);
            g.fill(gx, gy, gx + gw, gy + 1, 0xFFC9A25A);
            g.fill(gx, gy + 12, gx + gw, gy + 13, 0xFFC9A25A);
            g.drawString(f, gm, gx + 8, gy + 3, blink ? 0xFFFFE08A : 0xFFE8C27A, true);
        }
    }

    private static void diamond(GuiGraphics g, int cx, int cy, int c) {
        for (int i = 0; i < 4; i++) g.fill(cx - i, cy - 3 + i, cx + i + 1, cy - 2 + i, c);
        for (int i = 0; i < 3; i++) g.fill(cx - 2 + i, cy + 1 + i, cx + 3 - i, cy + 2 + i, c);
    }

    // ------------------------------------------------------------------ 파티원 (오른쪽)

    private static ItemStack icon(String job) {
        return switch (job) {
            case "PISTOL" -> new ItemStack(Items.BOW);
            case "SWORD" -> new ItemStack(Items.IRON_SWORD);
            case "STAFF" -> new ItemStack(Items.BLAZE_ROD);
            case "HARP" -> new ItemStack(Items.NOTE_BLOCK);
            default -> new ItemStack(Items.PLAYER_HEAD);
        };
    }

    private static void party(GuiGraphics g, Font f, List<Mate> l, String title, String hint) {
        if (l.isEmpty()) return;
        int W = 112, row = 24;
        int x = g.guiWidth() - W - 6, y = g.guiHeight() / 2 - (20 + l.size() * row) / 2;
        int h = 18 + l.size() * row + 10;
        g.fill(x, y, x + W, y + h, 0xB0101014);
        g.fill(x, y, x + W, y + 1, 0xFF4A4458);
        g.fill(x, y + h - 1, x + W, y + h, 0xFF4A4458);
        g.drawString(f, title, x + W / 2 - f.width(title) / 2, y + 5, 0xFFE8D7A8, true);
        g.fill(x + 6, y + 15, x + W - 6, y + 16, 0x60FFFFFF);
        int ry = y + 19;
        for (Mate m : l) {
            boolean dead = m.state != 0;
            g.fill(x + 4, ry, x + 22, ry + 18, 0xFF1C1A22);
            g.renderItem(icon(m.job), x + 5, ry + 1);
            if (dead) g.fill(x + 4, ry, x + 22, ry + 18, 0xA0000000);
            String n = m.name + (m.state == 1 ? " ☠" : m.state == 2 ? " (떠남)" : m.state == 3 ? " (다른 곳)" : "");
            g.drawString(f, n, x + 26, ry + 1, dead ? 0xFF6E6A78 : 0xFFF0ECF4, true);
            int bw = W - 32, bx = x + 26, by = ry + 12;
            g.fill(bx, by, bx + bw, by + 4, 0xFF2A0E10);
            if (!dead) g.fill(bx, by, bx + Math.max(1, bw * Math.max(0, Math.min(100, m.pct)) / 100), by + 4, 0xFFD42A2A);
            ry += row;
        }
        if (hint.isEmpty()) return;
        g.pose().pushMatrix();
        g.pose().translate(x + W / 2f, y + h - 8);
        g.pose().scale(0.5f, 0.5f);
        g.drawString(f, hint, -f.width(hint) / 2, 0, 0xFF6E6A78, false);
        g.pose().popMatrix();
    }
}
