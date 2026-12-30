package com.ch.rpgcore.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 대장장이 (클라 모드): 강화하기 / 감정하기 카드 두 장
 * 클릭은 서버 상자 칸(20 · 24)을 누른 것으로 보내요.
 */
public final class ForgeScreen extends AbstractContainerScreen<ChestMenu> {

    private static final int UPGRADE = 20, APPRAISE = 24;
    private static final int CARD_W = 150, CARD_H = 140, GAP = 10, HEAD = 18;
    private static final int GOLD = 0xFFF5A524, PURPLE = 0xFFB07CE8;

    public ForgeScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = CARD_W * 2 + GAP;
        this.imageHeight = CARD_H + HEAD;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    }

    private ItemStack slotItem(int i) {
        return i < menu.slots.size() ? menu.slots.get(i).getItem() : ItemStack.EMPTY;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        String t = "대장장이";
        g.drawString(font, t, leftPos + imageWidth / 2 - font.width(t) / 2, topPos + 2, Theme.TEXT, true);
        card(g, leftPos, topPos + HEAD, UPGRADE, "강화하기", GOLD, 0xFF2A2418,
                List.of("무기·방어구 강화", "+20 이 되면 다음 등급으로", "승급할 수 있어요"), mouseX, mouseY);
        card(g, leftPos + CARD_W + GAP, topPos + HEAD, APPRAISE, "감정하기", PURPLE, 0xFF241A30,
                List.of("장비에 무작위 옵션", "등급이 높을수록 더 좋게", "원하는 줄은 잠그고 다시!"), mouseX, mouseY);
    }

    private boolean inCard(int x, int y, double mx, double my) {
        return mx >= x && mx < x + CARD_W && my >= y && my < y + CARD_H;
    }

    private void card(GuiGraphics g, int x, int y, int slot, String title, int color, int bgHover, List<String> desc, int mx, int my) {
        boolean hover = inCard(x, y, mx, my);
        Theme.panel(g, x, y, CARD_W, CARD_H);
        if (hover) g.fill(x + 1, y + 1, x + CARD_W - 1, y + CARD_H - 1, bgHover);
        Theme.outline(g, x, y, CARD_W, CARD_H, hover ? color : Theme.BORDER);
        int mid = x + CARD_W / 2;
        int box = 40, iy = y + 14 - (hover ? 2 : 0);
        g.fill(mid - box / 2 - 1, iy - 1, mid + box / 2 + 1, iy + box + 1, color);
        g.fill(mid - box / 2, iy, mid + box / 2, iy + box, 0xFF0B0B0E);
        g.pose().pushMatrix();
        g.pose().translate(mid - 16, iy + 4);
        g.pose().scale(2f, 2f);
        g.renderItem(slotItem(slot), 0, 0);
        g.pose().popMatrix();
        int ty = iy + box + 10;
        g.pose().pushMatrix();
        g.pose().translate(mid, ty);
        g.pose().scale(1.3f, 1.3f);
        g.drawString(font, title, -font.width(title) / 2, 0, color, true);
        g.pose().popMatrix();
        ty += 18;
        for (String d : desc) {
            g.drawString(font, d, mid - font.width(d) / 2, ty, Theme.TEXT_DIM, false);
            ty += 11;
        }
    }

    private void clickSlot(int slot) {
        if (slot < menu.slots.size()) this.slotClicked(menu.slots.get(slot), slot, 0, ClickType.PICKUP);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (inCard(leftPos, topPos + HEAD, mx, my)) {
            clickSlot(UPGRADE);
            return true;
        }
        if (inCard(leftPos + CARD_W + GAP, topPos + HEAD, mx, my)) {
            clickSlot(APPRAISE);
            return true;
        }
        return true;
    }
}
