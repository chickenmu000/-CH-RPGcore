package com.ch.rpgcore.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * CH-upgrade 강화 화면 (클라 모드)
 *
 *  ┌ 전체 무기 ──────┐┌──────── 강화 ────────┐┌ 세부 능력치 ────┐
 *  │ [🔫] 피스톨 +4  ││        ◇[🔫]◇        ││ 강화 전 능력치  │
 *  │ [🗡] 검 +2    ││    투박한 피스톨 +4    ││  레벨 140 ...   │
 *  │                 ││     4강 → 5강          ││       ↓         │
 *  │                 ││  강화 성공 확률 60%    ││ 강화 후 능력치  │
 *  │                 ││  ▬▬▬ 대장장이의 의지   ││  레벨 150 ...   │
 *  │                 ││  [재료]  135 / 6       ││                 │
 *  │                 ││  소모 골드  14,700     ││                 │
 *  │                 ││     [ 강화 하기 ]      ││                 │
 *  └─────────────────┘└───────────────────────┘└─────────────────┘
 *
 * 판정은 서버(CH-upgrade 상자)가 해요. 클릭은 그 상자 칸을 누른 것으로 보내요.
 */
public final class UpgradeScreen extends AbstractContainerScreen<ChestMenu> {

    private static final int[] LIST = {0, 1, 2, 9, 10, 11, 18, 19, 20, 27, 28, 29, 36, 37, 38, 45, 46, 47};
    private static final int SELECTED = 13, BUTTON = 49;

    private static final int LW = 116, CW = 156, RW = 116, GAP = 4, H = 214, HEAD = 16, ROW = 20;

    private static final int GOLD = 0xFFF5A524;
    private static final int CYAN = 0xFF5BC0EB;
    private static final int GREEN = 0xFF5CC46A;
    private static final int RED = 0xFFE5534B;

    private int scroll = 0;

    public UpgradeScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = LW + CW + RW + GAP * 2;
        this.imageHeight = H;
    }

    private ItemStack slotItem(int i) {
        return i < menu.slots.size() ? menu.slots.get(i).getItem() : ItemStack.EMPTY;
    }

    /** 목록에 있는 무기들의 상자 칸 번호 (LIST 순서, 빈 칸 제외) */
    private List<Integer> weaponSlots() {
        List<Integer> out = new ArrayList<>();
        for (int s : LIST) if (!slotItem(s).isEmpty()) out.add(s);
        return out;
    }

    private int visibleRows() {
        return (H - HEAD - 8) / ROW;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        // 전부 render 에서 직접 그려요
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        ClientState.Upgrade u = ClientState.upgrade;
        int x = leftPos, y = topPos;
        int lx = x, cx = x + LW + GAP, rx = cx + CW + GAP;

        drawLeft(g, lx, y, u, mouseX, mouseY);
        drawCenter(g, cx, y, u, mouseX, mouseY);
        drawRight(g, rx, y, u);
        renderTooltip(g, mouseX, mouseY);
    }

    private void panel(GuiGraphics g, int x, int y, int w, String title) {
        Theme.panel(g, x, y, w, H);
        g.fill(x + 1, y + 1, x + w - 1, y + HEAD, 0xFF18181E);
        g.fill(x + 1, y + HEAD, x + w - 1, y + HEAD + 1, Theme.LINE);
        g.drawString(font, title, x + 7, y + 5, Theme.TEXT, false);
    }

    // ── 왼쪽: 무기 목록 ──────────────────────────────────────────────────

    private void drawLeft(GuiGraphics g, int x, int y, ClientState.Upgrade u, int mx, int my) {
        panel(g, x, y, LW, "전체 무기");
        List<Integer> weapons = weaponSlots();
        int rows = visibleRows();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, weapons.size() - rows)));
        int selectedSlot = u.selected >= 0 && u.selected < LIST.length ? LIST[u.selected] : -1;

        if (weapons.isEmpty()) {
            Theme.small(g, font, "강화할 무기가 없어요", x + LW / 2, y + HEAD + 12, Theme.TEXT_FAINT);
        }
        for (int i = 0; i < rows && i + scroll < weapons.size(); i++) {
            int slot = weapons.get(i + scroll);
            int ry = y + HEAD + 4 + i * ROW;
            boolean sel = slot == selectedSlot;
            boolean hover = mx >= x + 3 && mx < x + LW - 3 && my >= ry && my < ry + ROW - 2;
            g.fill(x + 3, ry, x + LW - 3, ry + ROW - 2, sel ? 0xFF2A2418 : hover ? 0xFF1E1E26 : 0xFF141418);
            if (sel) Theme.outline(g, x + 3, ry, LW - 6, ROW - 2, Theme.ACCENT);
            ItemStack st = slotItem(slot);
            g.renderItem(st, x + 5, ry + 1);
            String name = clip(st.getHoverName().getString(), LW - 32);
            g.drawString(font, name, x + 24, ry + 5, sel ? Theme.TEXT : Theme.TEXT_DIM, false);
        }
        if (weapons.size() > rows) {
            // 스크롤 막대
            int trackH = H - HEAD - 8;
            int barH = Math.max(10, trackH * rows / weapons.size());
            int barY = y + HEAD + 4 + (trackH - barH) * scroll / Math.max(1, weapons.size() - rows);
            g.fill(x + LW - 3, y + HEAD + 4, x + LW - 2, y + HEAD + 4 + trackH, Theme.LINE);
            g.fill(x + LW - 3, barY, x + LW - 2, barY + barH, Theme.TEXT_FAINT);
        }
    }

    // ── 가운데: 강화 ────────────────────────────────────────────────────

    private void drawCenter(GuiGraphics g, int x, int y, ClientState.Upgrade u, int mx, int my) {
        panel(g, x, y, CW, "강화");
        int mid = x + CW / 2;
        ItemStack item = slotItem(SELECTED);
        boolean has = u.selected >= 0 && !item.isEmpty();

        // 아이콘 (마름모 느낌의 금테 + 2배 아이템)
        int iy = y + HEAD + 8;
        int box = 34;
        g.fill(mid - box / 2 - 2, iy - 2, mid + box / 2 + 2, iy + box + 2, 0xFF5A4A28);
        g.fill(mid - box / 2 - 1, iy - 1, mid + box / 2 + 1, iy + box + 1, Theme.ACCENT);
        g.fill(mid - box / 2, iy, mid + box / 2, iy + box, 0xFF0B0B0E);
        // 모서리 장식
        diamond(g, mid, iy - 4);
        diamond(g, mid, iy + box + 3);
        if (has) {
            g.pose().pushMatrix();
            g.pose().translate(mid - 16, iy + 1);
            g.pose().scale(2f, 2f);
            g.renderItem(item, 0, 0);
            g.pose().popMatrix();
        }

        int ty = iy + box + 10;
        if (!has) {
            Theme.small(g, font, "왼쪽에서 무기를 고르세요", mid, ty + 4, Theme.TEXT_FAINT);
            return;
        }
        Component full = item.getHoverName();
        if (font.width(full) <= CW - 10) {
            g.drawString(font, full, mid - font.width(full) / 2, ty, Theme.TEXT, true);
        } else {
            String name = clip(full.getString(), CW - 10);
            g.drawString(font, name, mid - font.width(name) / 2, ty, Theme.TEXT, true);
        }
        ty += 11;
        String step = u.promote ? "+" + u.cur + " → 다음 등급 승급"
                : u.isMax ? "최대 강화 (+" + u.cur + ")" : u.cur + "강 → " + (u.cur + 1) + "강";
        g.drawString(font, step, mid - font.width(step) / 2, ty, Theme.TEXT_DIM, false);
        ty += 11;
        if (!u.isMax) {
            String chance = (u.promote ? "승급 성공 확률 " : "강화 성공 확률 ") + u.chance + "%";
            g.drawString(font, chance, mid - font.width(chance) / 2, ty, GOLD, true);
        }
        ty += 12;

        // 대장장이의 의지 바
        int bw = CW - 24;
        int bx = mid - bw / 2;
        g.fill(bx - 1, ty - 1, bx + bw + 1, ty + 5, Theme.BORDER);
        g.fill(bx, ty, bx + bw, ty + 4, 0xFF0E1A26);
        if (u.promote) {
            g.fill(bx, ty, bx + bw, ty + 4, GOLD);
        } else if (u.pity > 0) {
            int fw = Math.round(bw * Math.min(1f, u.fails / (float) u.pity));
            if (fw > 0) g.fill(bx, ty, bx + fw, ty + 4, CYAN);
        }
        String will = u.promote ? "승급하면 강화는 +0 부터 다시 시작해요"
                : u.isMax ? "" : u.pity <= 0 ? "대장장이의 의지 없음"
                : u.fails >= u.pity ? "대장장이의 의지 가득! 다음 강화 100%"
                : "대장장이의 의지 " + Math.min(u.fails, u.pity) + " / " + u.pity;
        Theme.small(g, font, will, mid, ty + 7, u.pity > 0 && u.fails >= u.pity ? CYAN : Theme.TEXT_FAINT);
        ty += 16;

        // 재료
        int mh = Math.max(1, u.mats.size()) * 18 + 4;
        g.fill(x + 6, ty, x + CW - 6, ty + mh, 0xFF0F0F13);
        Theme.outline(g, x + 6, ty, CW - 12, mh, Theme.LINE);
        if (u.mats.isEmpty()) {
            Theme.small(g, font, u.isMax ? "-" : "재료 없음", mid, ty + 8, Theme.TEXT_FAINT);
        }
        for (int i = 0; i < u.mats.size(); i++) {
            ClientState.UpgMat m = u.mats.get(i);
            int ry = ty + 3 + i * 18;
            ItemStack mat = slotItem(m.slot());
            g.renderItem(mat, x + 9, ry);
            g.drawString(font, clip(mat.getHoverName().getString(), CW - 80), x + 28, ry + 4, Theme.TEXT_DIM, false);
            String cnt = m.have() + " / " + m.need();
            g.drawString(font, cnt, x + CW - 10 - font.width(cnt), ry + 4, m.have() >= m.need() ? Theme.TEXT : RED, false);
        }
        ty += mh + 6;

        // 골드
        if (!u.isMax) {
            g.drawString(font, u.promote ? "승급 골드" : "소모 골드", x + 9, ty, Theme.TEXT_DIM, false);
            String gold = u.gold <= 0 ? "0" : !u.hasEconomy ? "-" : String.format(Locale.ROOT, "%,d", u.gold);
            g.drawString(font, gold, x + CW - 10 - font.width(gold) - 8, ty, u.goldOk ? GOLD : RED, false);
            g.fill(x + CW - 14, ty + 1, x + CW - 9, ty + 6, GOLD); // 동전
            g.fill(x + CW - 13, ty + 2, x + CW - 10, ty + 5, 0xFFFFE08A);
        }

        // 버튼
        int btnW = 96, btnH = 18;
        int btnX = mid - btnW / 2, btnY = y + H - btnH - 8;
        boolean can = u.canUpgrade;
        boolean hover = can && inButton(mx, my);
        g.fill(btnX - 1, btnY - 1, btnX + btnW + 1, btnY + btnH + 1, can ? Theme.ACCENT : Theme.BORDER);
        g.fill(btnX, btnY, btnX + btnW, btnY + btnH, can ? (hover ? 0xFF3A3220 : 0xFF2A2418) : 0xFF18181C);
        String label = u.promote ? "승급 하기" : u.isMax ? "최대 강화" : "강화 하기";
        g.drawString(font, label, mid - font.width(label) / 2, btnY + 5, can ? Theme.TEXT : Theme.TEXT_FAINT, false);

        // 결과 연출
        long t = System.currentTimeMillis() - ClientState.upgradeResultAt;
        if (t >= 0 && t < 1300) {
            float a = t < 900 ? 1f : 1f - (t - 900) / 400f;
            int alpha = Math.max(0, Math.min(255, Math.round(a * 255)));
            int color = (alpha << 24) | ((ClientState.upgradeSuccess ? GOLD : RED) & 0xFFFFFF);
            int flash = (Math.round(a * 60) << 24) | ((ClientState.upgradeSuccess ? GOLD : RED) & 0xFFFFFF);
            g.fill(mid - box / 2 - 2, iy - 2, mid + box / 2 + 2, iy + box + 2, flash);
            String msg = ClientState.upgradePromoted ? "승급 성공!" : ClientState.upgradeSuccess ? "강화 성공!" : "강화 실패";
            g.pose().pushMatrix();
            g.pose().translate(mid, iy + box / 2f - 6);
            g.pose().scale(1.5f, 1.5f);
            g.drawString(font, msg, -font.width(msg) / 2, 0, color, true);
            g.pose().popMatrix();
        }
    }

    private void diamond(GuiGraphics g, int cx, int cy) {
        for (int i = 0; i < 3; i++) g.fill(cx - i, cy - 2 + i, cx + i + 1, cy - 1 + i, Theme.ACCENT);
        for (int i = 0; i < 2; i++) g.fill(cx - 1 + i, cy + 1 + i, cx + 2 - i, cy + 2 + i, Theme.ACCENT);
    }

    // ── 오른쪽: 세부 능력치 ──────────────────────────────────────────────

    private void drawRight(GuiGraphics g, int x, int y, ClientState.Upgrade u) {
        panel(g, x, y, RW, "세부 능력치");
        if (u.selected < 0) return;
        int ty = y + HEAD + 6;
        ty = statBox(g, x, ty, u.promote ? "승급 전 능력치" : "강화 전 능력치", u.levelBefore, u.stats, false);
        if (!u.isMax) {
            // 화살표
            int mid = x + RW / 2;
            g.fill(mid - 1, ty + 1, mid + 1, ty + 6, Theme.TEXT_DIM);
            for (int i = 0; i < 4; i++) g.fill(mid - 3 + i, ty + 6 + i, mid + 3 - i, ty + 7 + i, Theme.TEXT_DIM);
            ty += 14;
            statBox(g, x, ty, u.promote ? "승급 후 능력치 (+0)" : "강화 후 능력치", u.levelAfter, u.stats, true);
        }
    }

    private int statBox(GuiGraphics g, int x, int y, String title, int level, List<ClientState.UpgStat> stats, boolean after) {
        int lines = 1 + stats.size();
        int h = 16 + lines * 10 + 2;
        g.fill(x + 5, y, x + RW - 5, y + h, 0xFF0F0F13);
        Theme.outline(g, x + 5, y, RW - 10, h, Theme.LINE);
        g.drawString(font, title, x + RW / 2 - font.width(title) / 2, y + 4, after ? GREEN : Theme.TEXT_DIM, false);
        int ly = y + 16;
        g.drawString(font, "레벨", x + 9, ly, Theme.TEXT_FAINT, false);
        String lv = String.valueOf(level);
        g.drawString(font, lv, x + RW - 9 - font.width(lv), ly, Theme.TEXT, false);
        for (ClientState.UpgStat s : stats) {
            ly += 10;
            g.drawString(font, clip(s.name(), RW - 50), x + 9, ly, Theme.TEXT_FAINT, false);
            String v = after ? s.after() : s.before();
            boolean up = after && !s.after().equals(s.before());
            g.drawString(font, v, x + RW - 9 - font.width(v), ly, up ? GREEN : Theme.TEXT, false);
        }
        return y + h + 2;
    }

    // ── 입력 ────────────────────────────────────────────────────────────

    private boolean inButton(double mx, double my) {
        int mid = leftPos + LW + GAP + CW / 2;
        int btnX = mid - 48, btnY = topPos + H - 18 - 8;
        return mx >= btnX && mx < btnX + 96 && my >= btnY && my < btnY + 18;
    }

    private void clickSlot(int slot) {
        if (slot < menu.slots.size()) this.slotClicked(menu.slots.get(slot), slot, 0, ClickType.PICKUP);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        // 무기 목록
        int lx = leftPos;
        if (mx >= lx + 3 && mx < lx + LW - 3 && my >= topPos + HEAD + 4) {
            int row = (int) ((my - topPos - HEAD - 4) / ROW);
            List<Integer> weapons = weaponSlots();
            if (row >= 0 && row < visibleRows() && row + scroll < weapons.size()) {
                clickSlot(weapons.get(row + scroll));
                return true;
            }
        }
        if (ClientState.upgrade.canUpgrade && inButton(mx, my)) {
            clickSlot(BUTTON);
            return true;
        }
        return true; // 그 밖의 클릭은 무시 (보이지 않는 상자 칸 클릭 방지)
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= leftPos && mx < leftPos + LW) {
            scroll = Math.max(0, scroll - (int) Math.signum(sy));
            return true;
        }
        return false;
    }

    // ── 툴팁 ────────────────────────────────────────────────────────────

    @Override
    protected void renderTooltip(GuiGraphics g, int mx, int my) {
        ItemStack hovered = hoveredStack(mx, my);
        if (hovered.isEmpty()) return;
        if (RpgItemData.isRpg(hovered)) {
            g.setTooltipForNextFrame(font, List.of(), Optional.of(new RpgTooltip.Data(hovered)), mx, my, GradeStyle.of(hovered));
        } else {
            g.setTooltipForNextFrame(font, Screen.getTooltipFromItem(minecraft, hovered), hovered.getTooltipImage(), mx, my, null);
        }
    }

    private ItemStack hoveredStack(int mx, int my) {
        // 목록
        int lx = leftPos;
        if (mx >= lx + 3 && mx < lx + LW - 3 && my >= topPos + HEAD + 4) {
            int row = (my - topPos - HEAD - 4) / ROW;
            List<Integer> weapons = weaponSlots();
            if (row >= 0 && row < visibleRows() && row + scroll < weapons.size()) return slotItem(weapons.get(row + scroll));
        }
        // 가운데 아이콘
        int mid = leftPos + LW + GAP + CW / 2;
        int iy = topPos + HEAD + 8;
        if (mx >= mid - 17 && mx < mid + 17 && my >= iy && my < iy + 34) return slotItem(SELECTED);
        return ItemStack.EMPTY;
    }

    private String clip(String s, int maxW) {
        if (font.width(s) <= maxW) return s;
        while (s.length() > 1 && font.width(s + "…") > maxW) s = s.substring(0, s.length() - 1);
        return s + "…";
    }
}
