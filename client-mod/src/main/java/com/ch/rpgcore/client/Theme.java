package com.ch.rpgcore.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** 장비창·인벤토리·핫바 공통 어두운 테마 색과 그리기 도구. */
public final class Theme {

    public static final int BG = 0xF2111115;
    public static final int BORDER = 0xFF2A2A33;
    public static final int LINE = 0xFF22222A;
    public static final int SLOT_BORDER = 0xFF383844;
    public static final int SLOT_BORDER_STRONG = 0xFF4A4A58;
    public static final int SLOT_IN = 0xFF0B0B0E;
    public static final int TEXT = 0xFFE6E6EA;
    public static final int TEXT_DIM = 0xFF8A8A96;
    public static final int TEXT_FAINT = 0xFF55555F;
    public static final int ACCENT = 0xFFC9A45C;

    private Theme() {}

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, BG);
        outline(g, x, y, w, h, BORDER);
    }

    public static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    /** 16x16 칸 바깥에 18x18 테두리 */
    public static void slot(GuiGraphics g, int sx, int sy, int border) {
        g.fill(sx - 1, sy - 1, sx + 17, sy + 17, border);
        g.fill(sx, sy, sx + 16, sy + 16, SLOT_IN);
    }

    /** 오른쪽 화살표 (제작 결과 쪽) */
    public static void arrow(GuiGraphics g, int x, int centerY, int length, int color) {
        g.fill(x, centerY - 1, x + length - 4, centerY + 1, color);
        for (int i = 0; i < 4; i++) {
            g.fill(x + length - 4 + i, centerY - 3 + i, x + length - 3 + i, centerY + 3 - i, color);
        }
    }

    /** 작은 글씨 (0.5배), centerX 기준 가운데 정렬 */
    public static void small(GuiGraphics g, Font font, String text, int centerX, int y, int color) {
        g.pose().pushMatrix();
        g.pose().translate(centerX, y);
        g.pose().scale(0.5f, 0.5f);
        g.drawString(font, text, -font.width(text) / 2, 0, color, false);
        g.pose().popMatrix();
    }
}
