package com.ch.rpgcore.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/**
 * RPG 장비 카드형 툴팁
 *
 *  ┌──┐ +7 용왕의 관
 *  │🪖│ 미식
 *  └──┘ 모자 · Lv.100
 *  ──────────────────────
 *  ▌방어력               15
 *   체력                +20
 *   마력              +12.5
 *  ──────────────────────
 *   설명
 *  ──────────────────────
 *   거래 불가
 */
public final class RpgTooltip implements ClientTooltipComponent {

    /** 서버 아이템을 들고 다니는 툴팁 데이터 */
    public record Data(ItemStack stack) implements TooltipComponent {}

    private static final int MIN_W = 150;
    private static final int HEAD_H = 28;
    private static final int ROW = 11;

    private final ItemStack stack;
    private final RpgItemData d;

    public RpgTooltip(Data data) {
        this.stack = data.stack();
        this.d = RpgItemData.read(stack);
    }

    @Override
    public int getHeight(Font font) {
        int h = HEAD_H + 6;                       // 머리 + 구분선
        if (!d.stats.isEmpty()) h += 3 + d.stats.size() * ROW + 2;
        if (!d.options.isEmpty()) h += 6 + 11 + d.options.size() * ROW + (d.optNote.isEmpty() ? 0 : 11);
        if (!d.desc.isEmpty()) h += 6 + d.desc.size() * 10;
        if (d.untradeable) h += 6 + 10;
        return h + 2;
    }

    @Override
    public int getWidth(Font font) {
        int w = Math.max(MIN_W, 28 + font.width(stack.getHoverName()) + 4);
        w = Math.max(w, 28 + font.width(d.partName() + "  Lv." + d.levelReq) + 4);
        for (String line : d.desc) w = Math.max(w, font.width(line) + 8);
        if (!d.options.isEmpty() && !d.optNote.isEmpty()) w = Math.max(w, font.width(d.optNote) + 8);
        return w;
    }

    @Override
    public void renderImage(Font font, int x, int y, int width, int height, GuiGraphics g) {
        int color = d.gradeColor();
        int right = x + width;

        // 등급색 윗줄
        g.fill(x - 3, y - 3, right + 3, y - 2, color);

        // 아이콘 상자
        g.fill(x, y, x + 24, y + 24, 0xFF2A2A33);
        g.fill(x + 1, y + 1, x + 23, y + 23, 0xFF0B0B0E);
        g.renderItem(stack, x + 4, y + 4);

        // 이름 / 등급 / 부위·레벨
        Component name = stack.getHoverName();
        g.drawString(font, name, x + 29, y, 0xFFFFFFFF, true);
        g.drawString(font, d.gradeName(), x + 29, y + 10, color, false);
        String part = d.partName();
        g.drawString(font, part, x + 29, y + 20, Theme.TEXT_DIM, false);
        if (d.levelReq > 0) {
            int lv = ResearchScreen.known() ? ResearchScreen.level()
                    : Minecraft.getInstance().player == null ? 0 : Minecraft.getInstance().player.experienceLevel;
            int lvColor = lv >= d.levelReq ? Theme.TEXT_DIM : 0xFFE5534B;
            g.drawString(font, "Lv." + d.levelReq, x + 29 + font.width(part) + 8, y + 20, lvColor, false);
        }

        int cy = y + HEAD_H + 2;
        g.fill(x, cy, right, cy + 1, Theme.LINE);
        cy += 5;

        // 스탯: 대표 스탯은 강조 막대 + 금색 값, 나머지는 +값
        if (!d.stats.isEmpty()) {
            RpgItemData.StatValue main = d.mainStat();
            for (RpgItemData.StatValue s : d.stats) {
                boolean isMain = s == main;
                String value = (isMain ? "" : (s.value() > 0 ? "+" : "")) + RpgItemData.num(s.value(), s.def().percent());
                if (isMain) {
                    g.fill(x, cy - 1, x + 2, cy + 9, Theme.ACCENT);
                    g.drawString(font, s.def().name(), x + 6, cy, Theme.TEXT, false);
                    g.drawString(font, value, right - font.width(value), cy, 0xFFF5D76E, true);
                } else {
                    g.drawString(font, s.def().name(), x + 6, cy, Theme.TEXT_DIM, false);
                    g.drawString(font, value, right - font.width(value), cy, 0xFF000000 | s.def().rgb(), false);
                }
                cy += ROW;
            }
            cy += 2;
        }

        // 감정 옵션
        if (!d.options.isEmpty()) {
            g.fill(x, cy, right, cy + 1, Theme.LINE);
            cy += 5;
            g.drawString(font, "감정 옵션", x + 2, cy, 0xFF7FD3E8, false);
            cy += 11;
            for (RpgItemData.StatValue o : d.options) {
                String value = (o.value() >= 0 ? "+" : "") + RpgItemData.num(o.value(), true);
                g.fill(x + 3, cy + 3, x + 6, cy + 6, 0xFF4FA8C0);
                g.drawString(font, o.def().name(), x + 10, cy, Theme.TEXT_DIM, false);
                g.drawString(font, value, right - font.width(value), cy, 0xFF000000 | o.def().rgb(), false);
                cy += ROW;
            }
            if (!d.optNote.isEmpty()) {
                g.drawString(font, d.optNote, x + 2, cy, 0xFFF5D76E, false);
                cy += 11;
            }
        }

        // 설명
        if (!d.desc.isEmpty()) {
            g.fill(x, cy, right, cy + 1, Theme.LINE);
            cy += 5;
            for (String line : d.desc) {
                g.drawString(font, line, x + 2, cy, Theme.TEXT_DIM, false);
                cy += 10;
            }
        }

        // 거래 불가
        if (d.untradeable) {
            g.fill(x, cy, right, cy + 1, Theme.LINE);
            cy += 5;
            g.drawString(font, "거래 불가", x + 2, cy, 0xFFE5534B, false);
        }
    }
}
