package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * 화면 왼쪽 위: 🕒 19:47   🪙 300
 *  - 시간 = 지금 있는 마크 월드의 시간 (아침 6시 = 0틱)
 *  - 소지금 = 서버(Vault) 값, 1,000 단위 콤마, 소수점이 있으면 소수점까지
 */
public final class InfoHud {

    /** 서버가 보낸 소지금 (NaN = 아직 없음 / 경제 플러그인 없음) */
    public static volatile double money = Double.NaN;

    private static final int TEXT = 0xFFE6E6E6;
    private static final int ICON = 0xFFDADADA;
    private static final int GOLD = 0xFFF2C14E;
    private static final int GOLD_DARK = 0xFFB8862B;
    private static final int GOLD_LIGHT = 0xFFFFE9A8;

    private InfoHud() {}

    public static void handle(String[] p) {
        try {
            money = Double.parseDouble(p[1]);
        } catch (RuntimeException ignored) {
        }
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("chrpg", "info_hud"), InfoHud::render);
    }

    /** 100000 -> 100,000 / 1234.5 -> 1,234.5 / 0.25 -> 0.25 */
    public static String formatMoney(double v) {
        BigDecimal bd = BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
        DecimalFormat df = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
        if (bd.scale() <= 0) df = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.ROOT));
        return df.format(bd);
    }

    private static String clock(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        int hours = (int) ((t / 1000 + 6) % 24);
        int minutes = (int) (t % 1000 * 60 / 1000);
        return String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        Font font = mc.font;
        int x = 6, y = 6;

        // 시계
        clockIcon(g, x, y);
        String time = clock(mc.level.getDayTime());
        g.drawString(font, time, x + 12, y + 1, TEXT, true);
        x += 12 + font.width(time) + 10;

        // 소지금
        double m = money;
        if (!Double.isNaN(m)) {
            coinIcon(g, x, y);
            g.drawString(font, formatMoney(m), x + 12, y + 1, TEXT, true);
        }

        // 개척 레벨 (둘째 줄)
        if (ResearchScreen.known()) {
            int px = 6, py = y + 12;
            int lv = ResearchScreen.level();
            // 작은 다이아
            for (int dy = -4; dy <= 4; dy++) {
                int dx = 4 - Math.abs(dy);
                g.fill(px + 4 - dx, py + 4 + dy, px + 5 + dx, py + 5 + dy, 0xFF5FD4F0);
            }
            String s = "Lv." + lv;
            g.drawString(font, s, px + 12, py + 1, TEXT, true);
            int bx = px + 12 + font.width(s) + 4, bw = 50;
            long need = ResearchScreen.need();
            double r = need <= 0 ? 1 : Math.min(1, (double) ResearchScreen.exp() / need);
            g.fill(bx, py + 3, bx + bw, py + 6, 0x90000000);
            g.fill(bx, py + 3, bx + (int) (bw * r), py + 6, need <= 0 ? GOLD : 0xFF5FD4F0);
            if (ResearchScreen.points() > 0) {
                String pt = "★" + ResearchScreen.points();
                g.drawString(font, pt, bx + bw + 4, py + 1, GOLD, true);
            }
        }
    }

    /** 9x9 시계: 동그란 테두리 + 바늘 */
    private static void clockIcon(GuiGraphics g, int x, int y) {
        ring(g, x, y, ICON);
        g.fill(x + 4, y + 2, x + 5, y + 5, ICON); // 분침 (위)
        g.fill(x + 5, y + 4, x + 7, y + 5, ICON); // 시침 (오른쪽)
    }

    /** 9x9 금화 */
    private static void coinIcon(GuiGraphics g, int x, int y) {
        // 속 채우기
        g.fill(x + 2, y + 1, x + 7, y + 8, GOLD);
        g.fill(x + 1, y + 2, x + 8, y + 7, GOLD);
        ring(g, x, y, GOLD_DARK);
        // 가운데 무늬 + 반짝임
        g.fill(x + 4, y + 3, x + 5, y + 6, GOLD_DARK);
        g.fill(x + 3, y + 4, x + 6, y + 5, GOLD_DARK);
        g.fill(x + 2, y + 2, x + 3, y + 3, GOLD_LIGHT);
    }

    /** 9x9 원 테두리 (1픽셀) */
    private static void ring(GuiGraphics g, int x, int y, int c) {
        g.fill(x + 2, y, x + 7, y + 1, c);
        g.fill(x + 2, y + 8, x + 7, y + 9, c);
        g.fill(x, y + 2, x + 1, y + 7, c);
        g.fill(x + 8, y + 2, x + 9, y + 7, c);
        g.fill(x + 1, y + 1, x + 2, y + 2, c);
        g.fill(x + 7, y + 1, x + 8, y + 2, c);
        g.fill(x + 1, y + 7, x + 2, y + 8, c);
        g.fill(x + 7, y + 7, x + 8, y + 8, c);
    }
}
