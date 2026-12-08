package com.ch.rpgcore.client;

import com.ch.rpgcore.client.mixin.ContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** 인벤토리·상자 화면을 장비창과 같은 어두운 테마로 그려요. */
public final class ThemeRenderer {

    private ThemeRenderer() {}

    public static void renderBackground(AbstractContainerScreen<?> screen, GuiGraphics g, int mouseX, int mouseY) {
        ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
        int x = acc.chrpg$leftPos();
        int y = acc.chrpg$topPos();
        int w = acc.chrpg$imageWidth();
        int h = acc.chrpg$imageHeight();

        Theme.panel(g, x, y, w, h);

        // 내 인벤토리 위 구분선
        int invTop = Integer.MAX_VALUE;
        for (Slot s : screen.getMenu().slots) {
            if (s.container instanceof Inventory && s.getContainerSlot() < 36) invTop = Math.min(invTop, s.y);
        }
        if (invTop != Integer.MAX_VALUE && invTop > 20) {
            g.fill(x + 7, y + invTop - 5, x + w - 7, y + invTop - 4, Theme.LINE);
        }

        // 칸 테두리
        for (Slot s : screen.getMenu().slots) {
            if (!s.isActive()) continue;
            boolean mine = s.container instanceof Inventory;
            Theme.slot(g, x + s.x, y + s.y, mine ? Theme.SLOT_BORDER : Theme.SLOT_BORDER_STRONG);
        }

        Minecraft mc = Minecraft.getInstance();
        if (screen instanceof InventoryScreen && mc.player != null) {
            // 캐릭터 상자
            g.fill(x + 26, y + 8, x + 75, y + 78, Theme.SLOT_IN);
            Theme.outline(g, x + 25, y + 7, 51, 72, Theme.SLOT_BORDER);
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 26, y + 8, x + 75, y + 78,
                    30, 0.0625F, mouseX, mouseY, mc.player);
            // 2x2 제작 -> 결과 화살표
            Theme.arrow(g, x + 135, y + 37, 14, Theme.TEXT_FAINT);
        } else if (screen instanceof CraftingScreen) {
            Theme.arrow(g, x + 90, y + 43, 24, Theme.TEXT_FAINT);
        }
    }

    /** 상자 계열이면 제목을 밝게 그리고 true. 다른 화면이면 false (기본대로). */
    public static boolean renderLabels(AbstractContainerScreen<?> screen, GuiGraphics g) {
        if (!(screen instanceof ContainerScreen || screen instanceof ShulkerBoxScreen
                || screen instanceof HopperScreen || screen instanceof DispenserScreen
                || screen instanceof CraftingScreen)) return false;
        ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
        Font font = Minecraft.getInstance().font;
        g.drawString(font, screen.getTitle(), acc.chrpg$titleLabelX(), acc.chrpg$titleLabelY(), Theme.TEXT, false);
        g.drawString(font, acc.chrpg$playerInventoryTitle(), acc.chrpg$inventoryLabelX(), acc.chrpg$inventoryLabelY(),
                Theme.TEXT_DIM, false);
        return true;
    }

    public static void renderInventoryLabels(InventoryScreen screen, GuiGraphics g) {
        ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
        Font font = Minecraft.getInstance().font;
        g.drawString(font, screen.getTitle(), acc.chrpg$titleLabelX(), acc.chrpg$titleLabelY(), Theme.TEXT_DIM, false);
    }
}
