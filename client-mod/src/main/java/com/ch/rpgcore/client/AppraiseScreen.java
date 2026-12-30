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
import java.util.Random;

/**
 * CH-upgrade 감정 화면 (클라 모드)
 *
 *  ┌ 전체 장비 ─────┐┌──────── 감정 ─────────┐┌ 나올 수 있는 옵션 ┐
 *  │ [🗡] 검 +12    ││       ◇[🗡]◇          ││ 장인 · 2~4줄      │
 *  │ [⛑] 투구 +3   ││  [잠금] 공격력 +7.2%   ││ 공격력   5~9%     │
 *  │                ││  [    ] 치명타 +3.1%   ││ 보스 피해 4~8%    │
 *  │                ││  [    ] 빈 줄          ││ ...               │
 *  │                ││  심연 조각 3/9  골드   ││ ✦ 다시 감정하면…  │
 *  │                ││     [ 감정 하기 ]      ││                   │
 *  └────────────────┘└────────────────────────┘└───────────────────┘
 *
 * 판정은 서버(CH-upgrade 상자)가 해요. 클릭은 그 상자 칸을 누른 것으로 보내요.
 */
public final class AppraiseScreen extends AbstractContainerScreen<ChestMenu> {

    private static final int[] LIST = {0, 1, 2, 9, 10, 11, 18, 19, 20, 27, 28, 29, 36, 37, 38, 45, 46, 47};
    private static final int[] LINES = {21, 22, 23, 24, 25};
    private static final int SELECTED = 13, SHARD = 39, BUTTON = 49;

    private static final int LW = 116, CW = 168, RW = 124, GAP = 4, H = 250, HEAD = 16, ROW = 20, LINE_H = 18;

    private static final int PURPLE = 0xFFB07CE8;
    private static final int PURPLE_DARK = 0xFF3A2A52;
    private static final int GOLD = 0xFFF5A524;
    private static final int GREEN = 0xFF5CC46A;
    private static final int RED = 0xFFE5534B;

    private int scroll = 0;
    private final Random rnd = new Random();

    public AppraiseScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = LW + CW + RW + GAP * 2;
        this.imageHeight = H;
    }

    private ItemStack slotItem(int i) {
        return i < menu.slots.size() ? menu.slots.get(i).getItem() : ItemStack.EMPTY;
    }

    private List<Integer> itemSlots() {
        List<Integer> out = new ArrayList<>();
        for (int s : LIST) if (!slotItem(s).isEmpty()) out.add(s);
        return out;
    }

    private int visibleRows() {
        return (H - HEAD - 8) / ROW;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        ClientState.Appraise a = ClientState.appraise;
        int x = leftPos, y = topPos;
        int cx = x + LW + GAP, rx = cx + CW + GAP;
        drawLeft(g, x, y, a, mouseX, mouseY);
        drawCenter(g, cx, y, a, mouseX, mouseY);
        drawRight(g, rx, y, a);
        renderTooltip(g, mouseX, mouseY);
    }

    private void panel(GuiGraphics g, int x, int y, int w, String title) {
        Theme.panel(g, x, y, w, H);
        g.fill(x + 1, y + 1, x + w - 1, y + HEAD, 0xFF18181E);
        g.fill(x + 1, y + HEAD, x + w - 1, y + HEAD + 1, Theme.LINE);
        g.drawString(font, title, x + 7, y + 5, Theme.TEXT, false);
    }

    // ── 왼쪽: 장비 목록 ──

    private void drawLeft(GuiGraphics g, int x, int y, ClientState.Appraise a, int mx, int my) {
        panel(g, x, y, LW, "전체 장비");
        List<Integer> items = itemSlots();
        int rows = visibleRows();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, items.size() - rows)));
        int selSlot = a.selected >= 0 && a.selected < LIST.length ? LIST[a.selected] : -1;
        if (items.isEmpty()) Theme.small(g, font, "감정할 장비가 없어요", x + LW / 2, y + HEAD + 12, Theme.TEXT_FAINT);
        for (int i = 0; i < rows && i + scroll < items.size(); i++) {
            int slot = items.get(i + scroll);
            int ry = y + HEAD + 4 + i * ROW;
            boolean sel = slot == selSlot;
            boolean hover = mx >= x + 3 && mx < x + LW - 3 && my >= ry && my < ry + ROW - 2;
            g.fill(x + 3, ry, x + LW - 3, ry + ROW - 2, sel ? 0xFF241A30 : hover ? 0xFF1E1E26 : 0xFF141418);
            if (sel) Theme.outline(g, x + 3, ry, LW - 6, ROW - 2, PURPLE);
            ItemStack st = slotItem(slot);
            g.renderItem(st, x + 5, ry + 1);
            g.drawString(font, clip(st.getHoverName().getString(), LW - 32), x + 24, ry + 5, sel ? Theme.TEXT : Theme.TEXT_DIM, false);
        }
        if (items.size() > rows) {
            int trackH = H - HEAD - 8;
            int barH = Math.max(10, trackH * rows / items.size());
            int barY = y + HEAD + 4 + (trackH - barH) * scroll / Math.max(1, items.size() - rows);
            g.fill(x + LW - 3, y + HEAD + 4, x + LW - 2, y + HEAD + 4 + trackH, Theme.LINE);
            g.fill(x + LW - 3, barY, x + LW - 2, barY + barH, Theme.TEXT_FAINT);
        }
    }

    // ── 가운데: 감정 ──

    private int linesTop() {
        return topPos + HEAD + 8 + 34 + 10 + 22;
    }

    private void drawCenter(GuiGraphics g, int x, int y, ClientState.Appraise a, int mx, int my) {
        panel(g, x, y, CW, "감정");
        int mid = x + CW / 2;
        ItemStack item = slotItem(SELECTED);
        boolean has = a.selected >= 0 && !item.isEmpty();
        long t = System.currentTimeMillis() - ClientState.appraiseResultAt;
        boolean rolling = ClientState.appraiseSuccess && t >= 0 && t < 900;

        // 아이콘 (보라 테 + 반짝임)
        int iy = y + HEAD + 8, box = 34;
        int glow = rolling ? (0x80 << 24) | (PURPLE & 0xFFFFFF) : 0;
        g.fill(mid - box / 2 - 3, iy - 3, mid + box / 2 + 3, iy + box + 3, rolling ? glow : PURPLE_DARK);
        g.fill(mid - box / 2 - 1, iy - 1, mid + box / 2 + 1, iy + box + 1, PURPLE);
        g.fill(mid - box / 2, iy, mid + box / 2, iy + box, 0xFF0B0B0E);
        sparkle(g, mid - box / 2 - 6, iy + 4);
        sparkle(g, mid + box / 2 + 5, iy + box - 6);
        if (has) {
            g.pose().pushMatrix();
            g.pose().translate(mid - 16, iy + 1);
            g.pose().scale(2f, 2f);
            g.renderItem(item, 0, 0);
            g.pose().popMatrix();
        }
        int ty = iy + box + 8;
        if (!has) {
            Theme.small(g, font, "왼쪽에서 장비를 고르세요", mid, ty + 4, Theme.TEXT_FAINT);
            return;
        }
        String name = clip(item.getHoverName().getString(), CW - 10);
        g.drawString(font, name, mid - font.width(name) / 2, ty, Theme.TEXT, true);
        ty += 11;
        String sub = a.tier + " 등급 감정 · 최대 " + a.maxLines + "줄";
        g.drawString(font, sub, mid - font.width(sub) / 2, ty, PURPLE, false);

        // 옵션 줄
        int ly = linesTop();
        for (int i = 0; i < a.maxLines && i < LINES.length; i++) {
            int ry = ly + i * LINE_H;
            int rx0 = x + 8, rx1 = x + CW - 8;
            boolean exists = i < a.lines.size();
            boolean hover = exists && mx >= rx0 && mx < rx1 && my >= ry && my < ry + LINE_H - 2;
            if (!exists) {
                g.fill(rx0, ry, rx1, ry + LINE_H - 2, 0xFF101014);
                dashed(g, rx0, ry, rx1 - rx0, LINE_H - 2);
                String txt = rolling && i < Math.max(a.minLines, 1) ? "…" : "빈 줄";
                g.drawString(font, txt, rx0 + 22, ry + 5, Theme.TEXT_FAINT, false);
                continue;
            }
            ClientState.AprLine l = a.lines.get(i);
            boolean shuffle = rolling && !l.locked() && t < 750;
            g.fill(rx0, ry, rx1, ry + LINE_H - 2, l.locked() ? 0xFF13231A : hover ? 0xFF1E1A28 : 0xFF15141B);
            Theme.outline(g, rx0, ry, rx1 - rx0, LINE_H - 2, l.locked() ? GREEN : hover ? PURPLE : Theme.BORDER);
            lock(g, rx0 + 6, ry + 3, l.locked());
            String nm = l.name(), val = l.value();
            int col = 0xFF000000 | l.rgb();
            if (shuffle && !a.pool.isEmpty()) {
                ClientState.AprKind k = a.pool.get(rnd.nextInt(a.pool.size()));
                nm = k.name();
                val = "+" + (rnd.nextInt(90) / 10.0 + 1) + "%";
                col = 0xFF000000 | k.rgb();
            }
            g.drawString(font, nm, rx0 + 22, ry + 5, shuffle ? Theme.TEXT_DIM : Theme.TEXT, false);
            g.drawString(font, val, rx1 - 6 - font.width(val), ry + 5, col, false);
        }
        int after = ly + a.maxLines * LINE_H + 2;
        String lockInfo = a.lines.isEmpty() ? "처음 감정이에요" : "잠금 " + a.locks + " / " + a.maxLocks
                + (a.locks > 0 ? "  · 비용 ×" + (1 << a.locks) : "  · 줄을 눌러 잠그기");
        Theme.small(g, font, lockInfo, mid, after, a.locks > 0 ? GREEN : Theme.TEXT_FAINT);

        // 비용
        int cy = y + H - 18 - 8 - 26;
        g.fill(x + 6, cy, x + CW - 6, cy + 20, 0xFF0F0F13);
        Theme.outline(g, x + 6, cy, CW - 12, 20, Theme.LINE);
        g.renderItem(slotItem(SHARD), x + 9, cy + 2);
        String sh = a.shardHave + " / " + a.shardNeed;
        g.drawString(font, sh, x + 28, cy + 6, a.shardHave >= a.shardNeed ? Theme.TEXT : RED, false);
        String gold = !a.hasEconomy ? "-" : String.format(Locale.ROOT, "%,d", a.gold);
        g.drawString(font, gold, x + CW - 22 - font.width(gold), cy + 6, a.goldOk ? GOLD : RED, false);
        g.fill(x + CW - 18, cy + 7, x + CW - 13, cy + 12, GOLD);
        g.fill(x + CW - 17, cy + 8, x + CW - 14, cy + 11, 0xFFFFE08A);

        // 버튼
        int btnW = 104, btnH = 18;
        int btnX = mid - btnW / 2, btnY = y + H - btnH - 8;
        boolean can = a.can;
        boolean hover = can && inButton(mx, my);
        g.fill(btnX - 1, btnY - 1, btnX + btnW + 1, btnY + btnH + 1, can ? PURPLE : Theme.BORDER);
        g.fill(btnX, btnY, btnX + btnW, btnY + btnH, can ? (hover ? 0xFF4A3468 : PURPLE_DARK) : 0xFF18181C);
        String label = a.lines.isEmpty() ? "감정 하기" : a.locks > 0 ? "잠금 감정 하기" : "다시 감정 하기";
        g.drawString(font, label, mid - font.width(label) / 2, btnY + 5, can ? Theme.TEXT : Theme.TEXT_FAINT, false);

        // 결과 연출
        if (t >= 0 && t < 1400 && ClientState.appraiseResultAt > 0) {
            float al = t < 1000 ? 1f : 1f - (t - 1000) / 400f;
            int alpha = Math.max(0, Math.min(255, Math.round(al * 255)));
            if (ClientState.appraiseSuccess && t >= 750) {
                String msg = "감정 완료!";
                g.pose().pushMatrix();
                g.pose().translate(mid, iy + box / 2f - 6);
                g.pose().scale(1.5f, 1.5f);
                g.drawString(font, msg, -font.width(msg) / 2, 0, (alpha << 24) | (PURPLE & 0xFFFFFF), true);
                g.pose().popMatrix();
            }
        }
    }

    private void sparkle(GuiGraphics g, int cx, int cy) {
        g.fill(cx, cy - 2, cx + 1, cy + 3, PURPLE);
        g.fill(cx - 2, cy, cx + 3, cy + 1, PURPLE);
    }

    private void dashed(GuiGraphics g, int x, int y, int w, int h) {
        for (int i = 0; i < w; i += 4) {
            g.fill(x + i, y, x + Math.min(w, i + 2), y + 1, Theme.LINE);
            g.fill(x + i, y + h - 1, x + Math.min(w, i + 2), y + h, Theme.LINE);
        }
    }

    /** 자물쇠 (닫힘 = 초록, 열림 = 회색) */
    private void lock(GuiGraphics g, int x, int y, boolean closed) {
        int c = closed ? GREEN : Theme.TEXT_FAINT;
        // 고리
        g.fill(x + 2, y, x + 7, y + 1, c);
        g.fill(x + 2, y, x + 3, y + 5, c);
        if (closed) g.fill(x + 6, y, x + 7, y + 5, c);
        else g.fill(x + 6, y, x + 7, y + 2, c);
        // 몸통
        g.fill(x, y + 5, x + 9, y + 11, c);
        g.fill(x + 4, y + 7, x + 5, y + 9, 0xFF0B0B0E);
    }

    // ── 오른쪽: 나올 수 있는 옵션 ──

    private void drawRight(GuiGraphics g, int x, int y, ClientState.Appraise a) {
        panel(g, x, y, RW, "나올 수 있는 옵션");
        if (a.selected < 0) return;
        int ty = y + HEAD + 6;
        String head = a.tier + " · " + a.minLines + "~" + a.maxLines + "줄";
        g.drawString(font, head, x + RW / 2 - font.width(head) / 2, ty, PURPLE, false);
        ty += 13;
        g.fill(x + 5, ty, x + RW - 5, ty + 4 + a.pool.size() * 11, 0xFF0F0F13);
        Theme.outline(g, x + 5, ty, RW - 10, 4 + a.pool.size() * 11, Theme.LINE);
        ty += 3;
        for (ClientState.AprKind k : a.pool) {
            g.drawString(font, clip(k.name(), RW - 56), x + 9, ty, Theme.TEXT_DIM, false);
            String r = k.min() + "~" + k.max() + "%";
            g.drawString(font, r, x + RW - 9 - font.width(r), ty, 0xFF000000 | k.rgb(), false);
            ty += 11;
        }
        ty += 8;
        for (String line : wrap("같은 옵션이 여러 줄 나올 수도 있어요. 등급이 오를수록 줄 수와 %가 커져요.", RW - 12)) {
            g.drawString(font, line, x + 6, ty, Theme.TEXT_FAINT, false);
            ty += 10;
        }
        if (!a.note.isEmpty()) {
            ty += 6;
            int boxH = 0;
            List<String> nl = wrap(a.note.replaceAll("§.", ""), RW - 14);
            boxH = nl.size() * 10 + 6;
            g.fill(x + 5, ty, x + RW - 5, ty + boxH, 0xFF2A2418);
            Theme.outline(g, x + 5, ty, RW - 10, boxH, GOLD);
            int ny = ty + 3;
            for (String l : nl) {
                g.drawString(font, l, x + 8, ny, GOLD, false);
                ny += 10;
            }
        }
    }

    private List<String> wrap(String s, int w) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = cur.length() == 0 ? word : cur + " " + word;
            if (font.width(next) > w && cur.length() > 0) {
                out.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(next);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    // ── 입력 ──

    private boolean inButton(double mx, double my) {
        int mid = leftPos + LW + GAP + CW / 2;
        int btnX = mid - 52, btnY = topPos + H - 18 - 8;
        return mx >= btnX && mx < btnX + 104 && my >= btnY && my < btnY + 18;
    }

    private void clickSlot(int slot) {
        if (slot < menu.slots.size()) this.slotClicked(menu.slots.get(slot), slot, 0, ClickType.PICKUP);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int lx = leftPos;
        if (mx >= lx + 3 && mx < lx + LW - 3 && my >= topPos + HEAD + 4) {
            int row = (int) ((my - topPos - HEAD - 4) / ROW);
            List<Integer> items = itemSlots();
            if (row >= 0 && row < visibleRows() && row + scroll < items.size()) {
                clickSlot(items.get(row + scroll));
                return true;
            }
        }
        ClientState.Appraise a = ClientState.appraise;
        int cx = leftPos + LW + GAP;
        int ly = linesTop();
        if (mx >= cx + 8 && mx < cx + CW - 8 && my >= ly) {
            int i = (int) ((my - ly) / LINE_H);
            if (i >= 0 && i < a.lines.size() && i < LINES.length) {
                clickSlot(LINES[i]);
                return true;
            }
        }
        if (a.can && inButton(mx, my)) {
            clickSlot(BUTTON);
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= leftPos && mx < leftPos + LW) {
            scroll = Math.max(0, scroll - (int) Math.signum(sy));
            return true;
        }
        return false;
    }

    // ── 툴팁 ──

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
        int lx = leftPos;
        if (mx >= lx + 3 && mx < lx + LW - 3 && my >= topPos + HEAD + 4) {
            int row = (my - topPos - HEAD - 4) / ROW;
            List<Integer> items = itemSlots();
            if (row >= 0 && row < visibleRows() && row + scroll < items.size()) return slotItem(items.get(row + scroll));
        }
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
