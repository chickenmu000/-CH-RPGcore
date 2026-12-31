package com.ch.rpgcore.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 매일 추첨 룰렛 (서버 → lottery_spin|회차|총회차|상품|당첨칸|이름;이름;..|돌아가는ms)
 * 화면 가운데 원판에 접속자 이름이 다 적혀 있고, 돌다가 천천히 멈춰서 당첨자를 가리켜요.
 * 같은 화면에서 회차가 이어지고, 마지막 회차가 끝나면 몇 초 뒤 닫혀요.
 */
public final class LotteryScreen extends Screen {

    private static final int TEXT = 0xFFE8ECF4, DIM = 0xFF9AA6BC, GOLD = 0xFFF2C14E;
    private static final int[] COLORS = {0xFFE45B6B, 0xFFF29B4B, 0xFFF2C94E, 0xFF6CCB7A, 0xFF4FB3D9, 0xFF7C7CE8, 0xFFC27BE0, 0xFFE87BB0};
    private static final double TAU = Math.PI * 2;
    /** 바늘 방향 (위) */
    private static final double POINTER = -Math.PI / 2;

    static LotteryScreen current;

    private final List<String> history = new ArrayList<>();
    private List<String> names = List.of();
    private int round, total, winner;
    private String prize = "";
    private long spinStart, spinMs, closeAt;
    private double from, delta;
    private int lastSeg = -1;
    private boolean landed;

    private LotteryScreen() {
        super(Component.literal("추첨"));
    }

    static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            List<String> ns = new ArrayList<>();
            for (String n : get(p, 5).split(";")) if (!n.isBlank()) ns.add(n);
            int w = (int) num(get(p, 4));
            if (ns.isEmpty() || w < 0 || w >= ns.size()) return;
            LotteryScreen s = current != null && mc.screen == current ? current : null;
            if (s == null) {
                s = new LotteryScreen();
                if (current != null) s.history.addAll(current.history);
                current = s;
            }
            s.start((int) num(get(p, 1)), (int) num(get(p, 2)), strip(get(p, 3)), w, ns, Math.max(2000, num(get(p, 6))));
            if (mc.screen != s) mc.setScreen(s);
        });
    }

    private void start(int round, int total, String prize, int winner, List<String> names, long ms) {
        if (round <= 1) history.clear();
        this.round = round;
        this.total = Math.max(round, total);
        this.prize = prize;
        this.winner = winner;
        this.names = names;
        this.spinMs = ms;
        this.spinStart = System.currentTimeMillis();
        this.closeAt = 0;
        this.landed = false;
        this.lastSeg = -1;
        double seg = TAU / names.size();
        from = ThreadLocalRandom.current().nextDouble(TAU);
        double jitter = (ThreadLocalRandom.current().nextDouble() - 0.5) * seg * 0.6;
        double target = POINTER - (winner + 0.5) * seg + jitter;
        double d = ((target - from) % TAU + TAU) % TAU;
        delta = d + TAU * 6;
    }

    /** 지금 원판 각도 */
    private double angle() {
        double u = Math.min(1, (System.currentTimeMillis() - spinStart) / (double) spinMs);
        double e = 1 - Math.pow(1 - u, 4);
        return from + delta * e;
    }

    /** 바늘이 가리키는 칸 */
    static int segAt(double angle, int n) {
        double seg = TAU / n;
        double a = ((POINTER - angle) % TAU + TAU) % TAU;
        return Math.min(n - 1, (int) (a / seg));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
    }

    @Override
    public void onClose() {
        super.onClose();
        if (current == this && closeAt > 0) current = null;
    }

    @Override
    public void tick() {
        if (names.isEmpty()) return;
        int s = segAt(angle(), names.size());
        if (!landed && s != lastSeg) {
            if (lastSeg >= 0) {
                double u = Math.min(1, (System.currentTimeMillis() - spinStart) / (double) spinMs);
                sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.0f + (float) u * 0.6f);
            }
            lastSeg = s;
        }
        if (!landed && System.currentTimeMillis() - spinStart >= spinMs) {
            landed = true;
            history.add(round + "회차  " + names.get(winner) + "  ·  " + prize);
            sound(SoundEvents.PLAYER_LEVELUP, 1.2f);
            sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f);
            if (round >= total) closeAt = System.currentTimeMillis() + 4000;
        }
        if (closeAt > 0 && System.currentTimeMillis() >= closeAt) onClose();
    }

    private static void sound(SoundEvent e, float pitch) {
        try {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, 0.2f));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xC0050A14);
        if (names.isEmpty()) return;
        int n = names.size();
        int cx = width / 2;
        int R = Math.max(50, Math.min(height / 2 - 46, 130));
        int cy = height / 2 + 14;
        double ang = angle();
        double seg = TAU / n;
        boolean blink = landed && (System.currentTimeMillis() / 200) % 2 == 0;

        // 제목
        String title = "오늘의 추첨  " + round + " / " + total;
        g.pose().pushMatrix();
        g.pose().translate(cx, 8);
        g.pose().scale(1.5f, 1.5f);
        g.drawString(font, title, -font.width(title) / 2, 0, TEXT, true);
        g.pose().popMatrix();
        String pz = "상품: " + prize;
        g.drawString(font, pz, cx - font.width(pz) / 2, 24, GOLD, true);

        // 테두리 (금색 링)
        disc(g, cx, cy, R + 4, 0xFFB8862B);
        disc(g, cx, cy, R + 2, 0xFFF2C14E);

        // 원판: 줄마다 칸이 바뀌는 곳에서 끊어 칠해요
        for (int y = -R; y <= R; y++) {
            int hw = (int) Math.sqrt((double) R * R - (double) y * y);
            int runStart = -hw, runSeg = -1;
            for (int x = -hw; x <= hw + 1; x++) {
                int sgi = -2;
                if (x <= hw) {
                    double a = Math.atan2(y + 0.5, x + 0.5) - ang;
                    a = (a % TAU + TAU) % TAU;
                    sgi = Math.min(n - 1, (int) (a / seg));
                }
                if (sgi != runSeg) {
                    if (runSeg >= 0) g.fill(cx + runStart, cy + y, cx + x, cy + y + 1, color(runSeg, n, blink));
                    runSeg = sgi;
                    runStart = x;
                }
            }
        }

        // 이름 (반지름 방향)
        float arc = (float) (seg * R * 0.78);
        float scale = Math.max(0.45f, Math.min(1.1f, arc / 10f));
        int maxW = (int) ((R * 0.62f) / scale);
        for (int i = 0; i < n; i++) {
            double mid = ang + (i + 0.5) * seg;
            String nm = clip(names.get(i), maxW);
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().rotate((float) mid);
            g.pose().translate(R - 6, 0);
            g.pose().scale(scale, scale);
            int col = landed && i == winner ? 0xFFFFFFFF : 0xFF1A1420;
            g.drawString(font, nm, -font.width(nm), -4, col, false);
            g.pose().popMatrix();
        }

        // 가운데 단추
        disc(g, cx, cy, 16, 0xFF2A2234);
        disc(g, cx, cy, 13, 0xFFF2C14E);
        String num = String.valueOf(round);
        g.drawString(font, num, cx - font.width(num) / 2, cy - 4, 0xFF2A2234, false);

        // 바늘 (위에서 아래로 가리키는 삼각형)
        int py = cy - R - 10;
        for (int i = 0; i < 14; i++) {
            int hw = 8 - i * 8 / 14;
            g.fill(cx - hw - 1, py + i, cx + hw + 2, py + i + 1, 0xFF2A2234);
            g.fill(cx - hw + 1, py + i, cx + hw, py + i + 1, 0xFFFF4D5E);
        }

        // 당첨 발표
        if (landed) {
            String win = "★ " + names.get(winner) + " 당첨!";
            float pulse = 1.6f + 0.08f * (float) Math.sin(System.currentTimeMillis() / 120.0);
            int by = cy + R + 10;
            g.fill(cx - 130, by - 4, cx + 130, by + 26, 0xC0201A10);
            g.pose().pushMatrix();
            g.pose().translate(cx, by);
            g.pose().scale(pulse, pulse);
            g.drawString(font, win, -font.width(win) / 2, 0, GOLD, true);
            g.pose().popMatrix();
        }

        // 지난 회차 (왼쪽 위)
        int hy = 40;
        for (String h : history) {
            g.drawString(font, clip(h, Math.max(60, cx - R - 30)), 10, hy, DIM, false);
            hy += 11;
        }
        String esc = closeAt > 0 ? Math.max(0, (closeAt - System.currentTimeMillis() + 999) / 1000) + "초 뒤 닫혀요" : "ESC 로 닫을 수 있어요";
        g.drawString(font, esc, width - font.width(esc) - 10, height - 14, DIM, false);
    }

    private static int color(int i, int n, boolean blinkWinner) {
        int c = COLORS[i % COLORS.length];
        // 칸 수가 색 수로 나눠떨어지지 않을 때 마지막 칸이 첫 칸과 같은 색이 되지 않게
        if (n > 1 && i == n - 1 && c == COLORS[0]) c = COLORS[3];
        if (current != null && current.landed && i == current.winner && blinkWinner) return 0xFFFFF3B0;
        return c;
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int col) {
        for (int y = -r; y <= r; y++) {
            int hw = (int) Math.sqrt((double) r * r - (double) y * y);
            g.fill(cx - hw, cy + y, cx + hw + 1, cy + y + 1, col);
        }
    }

    private String clip(String s, int w) {
        if (font.width(s) <= w) return s;
        while (s.length() > 1 && font.width(s + "..") > w) s = s.substring(0, s.length() - 1);
        return s + "..";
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

    private static String strip(String s) {
        return s.replaceAll("[&§][0-9a-fk-orA-FK-OR]", "").replaceAll("&#[0-9a-fA-F]{6}", "");
    }
}
