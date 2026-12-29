package com.ch.rpgcore.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;

import java.util.List;
import java.util.Map;

/**
 * 어두운 톤의 장비창.
 * 칸과 클릭은 서버의 6줄 상자를 그대로 쓰고 (판정은 서버), 그리는 것만 바꿔요.
 *
 *  ┌──────────── 장비 ───────────┬──── 스탯 ────┐
 *  │            [모자]           │ 공격력    12 │
 *  │   [목걸이] [상의] [반지1]    │ 마력       3 │
 *  │   [무기]   [하의] [반지2]    │ ...          │
 *  │            [신발]           │              │
 *  ├──────────── 인벤토리 ───────┤              │
 *  │  □□□□□□□□□                  │              │
 *  └─────────────────────────────┴──────────────┘
 */
public final class EquipmentScreen extends AbstractContainerScreen<ChestMenu> {

    private static final int MAIN_W = 176;
    private static final int SIDE_W = 112;

    // 색 (ARGB)
    private static final int BG = 0xF2111115;
    private static final int BORDER = 0xFF2A2A33;
    private static final int LINE = 0xFF22222A;
    private static final int SLOT_BORDER = 0xFF383844;
    private static final int SLOT_BORDER_EQUIP = 0xFF4A4A58;
    private static final int SLOT_IN = 0xFF0B0B0E;
    private static final int TEXT = 0xFFE6E6EA;
    private static final int TEXT_DIM = 0xFF8A8A96;
    private static final int TEXT_FAINT = 0xFF55555F;
    private static final int ACCENT = 0xFFC9A45C;

    /** 서버 상자 칸 번호 -> 빈 칸에 보일 이름 */
    private static final Map<Integer, String> EQUIP = Map.of(
            13, "모자",
            20, "목걸이",
            22, "상의",
            24, "반지",
            29, "무기",
            31, "하의",
            33, "반지",
            40, "신발");

    private final boolean readOnly;
    private final String owner;

    public EquipmentScreen(ChestMenu menu, Inventory inventory, Component title,
                           boolean readOnly, String owner) {
        super(menu, inventory, title);
        this.readOnly = readOnly;
        this.owner = owner;
        this.imageWidth = MAIN_W + SIDE_W;
        this.imageHeight = 222;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        this.renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        int w = imageWidth;
        int h = imageHeight;

        // 바탕 + 테두리
        g.fill(x, y, x + w, y + h, BG);
        outline(g, x, y, w, h, BORDER);

        // 세로 구분선 (장비 | 스탯)
        g.fill(x + MAIN_W, y + 1, x + MAIN_W + 1, y + h - 1, LINE);

        // 제목
        g.drawString(font, "장비", x + 9, y + 7, TEXT, false);
        g.fill(x + 9, y + 17, x + 21, y + 18, ACCENT);
        if (readOnly) {
            String sub = owner + " · 보기 전용";
            g.drawString(font, sub, x + MAIN_W - 8 - font.width(sub), y + 7, TEXT_DIM, false);
        }

        // 가운데 세로 연결선 (모자-상의-하의-신발) — 캐릭터 실루엣 느낌
        Slot hat = menu.slots.get(13);
        Slot shoes = menu.slots.get(40);
        int lineX = x + hat.x + 8;
        g.fill(lineX, y + hat.y + 17, lineX + 1, y + shoes.y - 1, LINE);
        // 가로 연결선 (목걸이-상의-반지1, 무기-하의-반지2)
        hLine(g, menu.slots.get(20), menu.slots.get(24));
        hLine(g, menu.slots.get(29), menu.slots.get(33));

        // 장비 칸
        for (Map.Entry<Integer, String> e : EQUIP.entrySet()) {
            Slot s = menu.slots.get(e.getKey());
            int sx = x + s.x;
            int sy = y + s.y;
            slotFrame(g, sx, sy, SLOT_BORDER_EQUIP);
            if (!s.hasItem()) small(g, e.getValue(), sx + 8, sy + 6, TEXT_FAINT);
        }

        // 인벤토리 구분선 + 라벨
        int invTop = y + menu.slots.get(54).y;
        g.fill(x + 8, invTop - 9, x + MAIN_W - 8, invTop - 8, LINE);
        small(g, "인벤토리", x + 8 + 12, invTop - 15, TEXT_FAINT);

        // 인벤토리 칸 (상자 54칸 다음부터)
        for (int i = 54; i < menu.slots.size(); i++) {
            Slot s = menu.slots.get(i);
            slotFrame(g, x + s.x, y + s.y, SLOT_BORDER);
        }

        drawStats(g, x + MAIN_W + 1, y);
    }

    private void drawStats(GuiGraphics g, int x, int y) {
        g.drawString(font, "스탯", x + 9, y + 7, TEXT, false);
        g.fill(x + 9, y + 17, x + 21, y + 18, ACCENT);

        List<ClientState.StatLine> lines = ClientState.stats;
        int rowY = y + 24;
        // 전투력 (레이드 기준)
        long pw = ClientState.power;
        if (pw >= 0) {
            g.fill(x + 7, rowY - 2, x + SIDE_W - 8, rowY + 19, 0x30E8C27A);
            g.drawString(font, "전투력", x + 11, rowY + 1, 0xFFE8C27A, false);
            String pv = String.format("%,d", pw);
            g.pose().pushMatrix();
            g.pose().translate(x + SIDE_W - 11, rowY);
            g.pose().scale(1.25f, 1.25f);
            g.drawString(font, pv, -font.width(pv), 0, 0xFFFFD86B, true);
            g.pose().popMatrix();
            small(g, "레이드 월드 기준", x + 11 + 30, rowY + 12, TEXT_FAINT);
            rowY += 24;
        }
        // 오버밸런스 (무기 · 방어구 강화 차이)
        int ob = ClientState.over;
        if (ob > 0) {
            g.fill(x + 7, rowY - 2, x + SIDE_W - 8, rowY + 19, 0x40E05555);
            g.drawString(font, "⚠ 오버밸런스", x + 11, rowY + 1, 0xFFFF6B6B, false);
            String ov = "-" + ob + "%";
            g.drawString(font, ov, x + SIDE_W - 11 - font.width(ov), rowY + 1, 0xFFFF6B6B, true);
            small(g, "피해 · 치유 감소 · " + ClientState.overNeed, x + SIDE_W / 2, rowY + 12, 0xFFE8A0A0);
            rowY += 24;
        }
        for (ClientState.StatLine line : lines) {
            g.fill(x + 9, rowY, x + 11, rowY + 8, 0xFF000000 | line.rgb());
            g.drawString(font, line.name(), x + 15, rowY, TEXT_DIM, false);
            g.drawString(font, line.value(), x + SIDE_W - 10 - font.width(line.value()), rowY, TEXT, false);
            rowY += 13;
        }
        if (lines.isEmpty()) {
            g.drawString(font, "불러오는 중…", x + 9, rowY, TEXT_FAINT, false);
        }

        // 아래쪽 도움말
        int helpY = y + imageHeight - 30;
        g.fill(x + 9, helpY - 6, x + SIDE_W - 10, helpY - 5, LINE);
        if (readOnly) {
            small(g, "다른 사람의 장비예요", x + SIDE_W / 2, helpY, TEXT_FAINT);
        } else {
            small(g, "인벤토리 장비 클릭: 장착", x + SIDE_W / 2, helpY, TEXT_FAINT);
            small(g, "장착한 장비 클릭: 해제", x + SIDE_W / 2, helpY + 9, TEXT_FAINT);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // 기본 "제목 / 인벤토리" 글자는 그리지 않아요 (renderBg 에서 직접 그림)
    }

    // ── 그리기 도구 ────────────────────────────────────────────────────

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    /** 16x16 칸 바깥에 18x18 테두리 */
    private static void slotFrame(GuiGraphics g, int sx, int sy, int border) {
        g.fill(sx - 1, sy - 1, sx + 17, sy + 17, border);
        g.fill(sx, sy, sx + 16, sy + 16, SLOT_IN);
    }

    private void hLine(GuiGraphics g, Slot from, Slot to) {
        int yy = topPos + from.y + 8;
        g.fill(leftPos + from.x + 17, yy, leftPos + to.x - 1, yy + 1, LINE);
    }

    /** 작은 글씨 (0.5배), centerX 기준 가운데 정렬 */
    private void small(GuiGraphics g, String text, int centerX, int y, int color) {
        g.pose().pushMatrix();
        g.pose().translate(centerX, y);
        g.pose().scale(0.5f, 0.5f);
        g.drawString(font, text, -font.width(text) / 2, 0, color, false);
        g.pose().popMatrix();
    }
}
