package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * 어두운 핫바 + 스킬 바 4칸.
 * 스킬 바는 핫바 오른쪽 (화면이 좁으면 핫바 위).
 */
public final class HudRenderer {

    private static final int CELL = 20;

    private HudRenderer() {}

    public static void register() {
        HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (HudElement) (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.player.isSpectator()) {
                original.render(g, delta);
                return;
            }
            renderHotbar(g, delta, mc, mc.player);
            renderSkillBar(g, mc);
        });
    }

    private static void renderHotbar(GuiGraphics g, DeltaTracker delta, Minecraft mc, LocalPlayer player) {
        Font font = mc.font;
        int cx = g.guiWidth() / 2;
        int sh = g.guiHeight();
        int left = cx - 91;
        int top = sh - 22;

        // 바탕
        Theme.panel(g, left - 1, top - 1, 184, 23);

        int selected = player.getInventory().getSelectedSlot();
        for (int i = 0; i < 9; i++) {
            int ix = left + 3 + i * 20;
            int iy = top + 3;
            boolean sel = i == selected;
            g.fill(ix - 2, iy - 2, ix + 18, iy + 18, sel ? Theme.ACCENT : Theme.SLOT_BORDER);
            g.fill(ix - 1, iy - 1, ix + 17, iy + 17, Theme.SLOT_IN);
            if (sel) g.fill(ix - 1, iy + 15, ix + 17, iy + 17, 0x40C9A45C);
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty()) {
                g.renderItem(stack, ix, iy);
                g.renderItemDecorations(font, stack, ix, iy);
            }
        }

        // 왼손
        ItemStack off = player.getOffhandItem();
        if (!off.isEmpty()) {
            int ox = left - 26;
            Theme.panel(g, ox - 1, top - 1, 23, 23);
            g.fill(ox + 1, top + 1, ox + 21, top + 21, Theme.SLOT_BORDER);
            g.fill(ox + 2, top + 2, ox + 20, top + 20, Theme.SLOT_IN);
            g.renderItem(off, ox + 3, top + 3);
            g.renderItemDecorations(font, off, ox + 3, top + 3);
        }
    }

    private static void renderSkillBar(GuiGraphics g, Minecraft mc) {
        if (!ClientState.skillsReady) return;
        Font font = mc.font;
        int sw = g.guiWidth();
        int sh = g.guiHeight();
        int cx = sw / 2;
        int n = ClientState.SKILL_SLOTS;
        int barW = n * CELL + 2;

        int x0 = cx + 91 + 8;
        int y0 = sh - 22;
        if (x0 + barW > sw - 2) { // 화면이 좁으면 핫바 위 가운데
            x0 = cx - barW / 2;
            y0 = sh - 22 - 66;
        }

        boolean mode = ClientState.skillMode;
        Theme.panel(g, x0 - 1, y0 - 1, barW + 1, 23);
        if (mode) Theme.outline(g, x0 - 1, y0 - 1, barW + 1, 23, Theme.ACCENT);

        long now = System.currentTimeMillis();
        for (int i = 0; i < n; i++) {
            ClientState.SkillSlot s = ClientState.skills[i];
            int ix = x0 + 3 + i * CELL;
            int iy = y0 + 3;
            boolean flash = now < s.flashEnd;
            g.fill(ix - 2, iy - 2, ix + 18, iy + 18, flash ? 0xFFE5534B : Theme.SLOT_BORDER);
            g.fill(ix - 1, iy - 1, ix + 17, iy + 17, Theme.SLOT_IN);

            if (!s.empty()) {
                g.renderItem(s.icon, ix, iy);
                long remain = s.cooldownEnd - now;
                if (remain > 0 && s.cooldownTotal > 0) {
                    float r = Math.min(1f, remain / (float) s.cooldownTotal);
                    int hgt = Math.round(18 * r);
                    g.fill(ix - 1, iy + 17 - hgt, ix + 17, iy + 17, 0xB0000000);
                    String t = remain >= 1000 ? String.valueOf((remain + 999) / 1000)
                            : String.format(Locale.ROOT, "%.1f", remain / 1000.0);
                    g.drawString(font, t, ix + 8 - font.width(t) / 2, iy + 4, Theme.TEXT, true);
                }
            }
            // 숫자 (스킬 모드일 때 강조)
            Theme.small(g, font, String.valueOf(i + 1), ix + 15, iy + 12, mode ? Theme.ACCENT : Theme.TEXT_FAINT);
        }

        Theme.small(g, font, mode ? "스킬 모드 ON" : "스킬 [" + RpgCoreClient.skillModeKeyName() + "]",
                x0 + barW / 2, y0 - 6, mode ? Theme.ACCENT : Theme.TEXT_FAINT);
    }
}
