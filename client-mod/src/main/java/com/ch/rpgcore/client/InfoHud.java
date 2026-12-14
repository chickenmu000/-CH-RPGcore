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

    private static final int BOX = 0xB0121418;
    private static final int BOX_EDGE = 0x40FFFFFF;

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        Font font = mc.font;
        int pad = 5, ox = 4, oy = 4;

        String time = clock(mc.level.getDayTime());
        double m = money;
        String moneyText = Double.isNaN(m) ? null : formatMoney(m);
        boolean lvLine = ResearchScreen.known();
        String lv = "Lv." + ResearchScreen.level();
        String pt = ResearchScreen.points() > 0 ? "★" + ResearchScreen.points() : null;
        int bw = 50;

        // 박스 크기
        int w1 = 12 + font.width(time) + (moneyText == null ? 0 : 10 + 12 + font.width(moneyText));
        int w2 = lvLine ? 12 + font.width(lv) + 4 + bw + (pt == null ? 0 : 4 + font.width(pt)) : 0;
        int w = Math.max(w1, w2) + pad * 2;
        int h = (lvLine ? 21 : 9) + pad * 2;
        roundBox(g, ox, oy, w, h);

        int x = ox + pad, y = oy + pad;
        // 시계
        clockIcon(g, x, y);
        g.drawString(font, time, x + 12, y + 1, TEXT, true);
        x += 12 + font.width(time) + 10;

        // 소지금
        if (moneyText != null) {
            coinIcon(g, x, y);
            g.drawString(font, moneyText, x + 12, y + 1, TEXT, true);
        }

        // 개척 레벨 (둘째 줄)
        if (lvLine) {
            int px = ox + pad, py = y + 12;
            for (int dy = -4; dy <= 4; dy++) {
                int dx = 4 - Math.abs(dy);
                g.fill(px + 4 - dx, py + 4 + dy, px + 5 + dx, py + 5 + dy, 0xFF5FD4F0);
            }
            g.drawString(font, lv, px + 12, py + 1, TEXT, true);
            int bx = px + 12 + font.width(lv) + 4;
            long need = ResearchScreen.need();
            double r = need <= 0 ? 1 : Math.min(1, (double) ResearchScreen.exp() / need);
            g.fill(bx, py + 3, bx + bw, py + 6, 0x90000000);
            g.fill(bx, py + 3, bx + (int) (bw * r), py + 6, need <= 0 ? GOLD : 0xFF5FD4F0);
            if (pt != null) g.drawString(font, pt, bx + bw + 4, py + 1, GOLD, true);
        }
    }

    /** 둥근 모서리 반투명 박스 (모서리 2픽셀 깎기) + 얇은 테두리 */
    private static void roundBox(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 2, y, x + w - 2, y + h, BOX);
        g.fill(x, y + 2, x + 2, y + h - 2, BOX);
        g.fill(x + w - 2, y + 2, x + w, y + h - 2, BOX);
        g.fill(x + 1, y + 1, x + 2, y + 2, BOX);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 2, BOX);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, BOX);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, BOX);
        // 테두리
        g.fill(x + 2, y, x + w - 2, y + 1, BOX_EDGE);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, BOX_EDGE);
        g.fill(x, y + 2, x + 1, y + h - 2, BOX_EDGE);
        g.fill(x + w - 1, y + 2, x + w, y + h - 2, BOX_EDGE);
        g.fill(x + 1, y + 1, x + 2, y + 2, BOX_EDGE);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 2, BOX_EDGE);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, BOX_EDGE);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, BOX_EDGE);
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
