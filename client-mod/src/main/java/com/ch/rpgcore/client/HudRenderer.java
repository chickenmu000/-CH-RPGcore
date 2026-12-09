package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * 화면 아래 (위에서부터)
 *   (액션바 메시지 · 들고 있는 아이템 이름 — 위로 올려서 안 겹치게)
 *   [1][2][3][4][R][F][좌][우]   스킬 바 8칸
 *   [████████ 1,234 / 2,048 ████]  긴 체력바 (하트·배고픔·방어 대신)
 *   경험치 바 (기본)
 *   [핫바 9칸] (어두운 테마)
 *
 * 체력바·스킬 바는 CH-RPGcore 서버에서만 나와요. 다른 서버에서는 기본 하트·배고픔 그대로.
 */
public final class HudRenderer {

    private static final int CELL = 20;
    private static final int HP_H = 10;

    private HudRenderer() {}

    private static boolean rpg() {
        return ClientState.skillsReady;
    }

    public static void register() {
        HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (HudElement) (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.player.isSpectator()) {
                original.render(g, delta);
                return;
            }
            renderHotbar(g, mc, mc.player);
        });

        // RPG 서버에서는 하트·배고픔·방어를 숨기고 긴 체력바로
        hideOnRpg(VanillaHudElements.HEALTH_BAR);
        hideOnRpg(VanillaHudElements.FOOD_BAR);
        hideOnRpg(VanillaHudElements.ARMOR_BAR);
        hideOnRpg(VanillaHudElements.AIR_BAR); // 산소는 체력바 위 파란 줄로

        // 액션바 메시지와 아이템 이름은 스킬 바 위로 올리기
        liftOnRpg(VanillaHudElements.OVERLAY_MESSAGE, 14);
        liftOnRpg(VanillaHudElements.HELD_ITEM_TOOLTIP, 34);

        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("chrpg", "rpg_hud"), (g, delta) -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (!rpg() || mc.player == null || mc.player.isSpectator()) return;
                    if (mc.gameMode != null && mc.gameMode.canHurtPlayer()) renderHealth(g, mc, mc.player);
                    renderSkillBar(g, mc);
                });
    }

    private static void hideOnRpg(Identifier id) {
        HudElementRegistry.replaceElement(id, original -> (HudElement) (g, delta) -> {
            if (!rpg()) original.render(g, delta);
        });
    }

    private static void liftOnRpg(Identifier id, int up) {
        HudElementRegistry.replaceElement(id, original -> (HudElement) (g, delta) -> {
            if (!rpg()) {
                original.render(g, delta);
                return;
            }
            g.pose().pushMatrix();
            g.pose().translate(0, -up);
            original.render(g, delta);
            g.pose().popMatrix();
        });
    }

    // ── 핫바 ────────────────────────────────────────────────────────────

    private static void renderHotbar(GuiGraphics g, Minecraft mc, LocalPlayer player) {
        Font font = mc.font;
        int cx = g.guiWidth() / 2;
        int sh = g.guiHeight();
        int left = cx - 91;
        int top = sh - 22;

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

    // ── 긴 체력바 ───────────────────────────────────────────────────────

    private static void renderHealth(GuiGraphics g, Minecraft mc, LocalPlayer player) {
        Font font = mc.font;
        int cx = g.guiWidth() / 2;
        int sh = g.guiHeight();
        int x = cx - 91;
        int w = 182;
        int y = sh - 30 - HP_H; // 경험치 바 바로 위

        double hp, max, absorb;
        if (ClientState.hasServerHp) {
            // 서버가 보낸 실제 값 (1024 넘는 체력도 정확)
            hp = Math.max(0, ClientState.serverHp);
            max = Math.max(1, ClientState.serverMaxHp);
            absorb = Math.max(0, ClientState.serverAbsorb);
            if (player.isDeadOrDying()) hp = 0;
        } else {
            double k = ClientState.hpScale;
            hp = Math.max(0, player.getHealth()) * k;
            max = Math.max(1, player.getMaxHealth()) * k;
            absorb = Math.max(0, player.getAbsorptionAmount()) * k;
        }
        float ratio = (float) Math.min(1, hp / max);

        // 테두리 + 바탕
        g.fill(x - 1, y - 1, x + w + 1, y + HP_H + 1, Theme.BORDER);
        g.fill(x, y, x + w, y + HP_H, 0xFF1A0E10);

        // 체력 (낮으면 깜빡임)
        int fillW = Math.round(w * ratio);
        boolean low = ratio < 0.25f && (System.currentTimeMillis() / 300) % 2 == 0;
        int main = low ? 0xFFFF5A5A : 0xFFC0392B;
        if (fillW > 0) {
            g.fill(x, y, x + fillW, y + HP_H, main);
            g.fill(x, y, x + fillW, y + 3, 0x40FFFFFF);          // 윗부분 광택
            g.fill(x, y + HP_H - 2, x + fillW, y + HP_H, 0x30000000); // 아랫부분 그림자
        }
        // 흡수 (노란 줄)
        if (absorb > 0) {
            int aw = Math.round((float) Math.min(1, absorb / max) * w);
            g.fill(x, y + HP_H - 3, x + aw, y + HP_H, 0xFFF1C40F);
        }

        // 산소 (물속에서만, 체력바 바로 위 파란 줄)
        int air = player.getAirSupply();
        int maxAir = Math.max(1, player.getMaxAirSupply());
        if (air < maxAir) {
            int aw = Math.round(w * Math.max(0, air) / (float) maxAir);
            g.fill(x, y - 3, x + w, y - 1, 0xFF0E1A26);
            g.fill(x, y - 3, x + aw, y - 1, 0xFF5DADE2);
        }

        String text = number(Math.ceil(hp)) + " / " + number(Math.round(max));
        if (absorb >= 1) text += "  +" + number(Math.floor(absorb));
        g.drawString(font, text, cx - font.width(text) / 2, y + 1, Theme.TEXT, true);
    }

    /** 1,234 / 12,345,678 처럼 쉼표. 1조 이상은 1.2조 처럼 줄여요. */
    static String number(double v) {
        if (v >= 1_000_000_000_000d) return String.format(Locale.ROOT, "%.1f조", v / 1_000_000_000_000d);
        return String.format(Locale.ROOT, "%,d", (long) v);
    }

    // ── 스킬 바 (체력바 위) ──────────────────────────────────────────────

    private static void renderSkillBar(GuiGraphics g, Minecraft mc) {
        Font font = mc.font;
        int cx = g.guiWidth() / 2;
        int sh = g.guiHeight();
        int n = ClientState.SKILL_SLOTS;
        int barW = n * CELL + 2;
        int x0 = cx - barW / 2;
        int y0 = sh - 30 - HP_H - 3 - 22; // 체력바 위

        boolean mode = ClientState.skillMode;
        Theme.panel(g, x0 - 1, y0 - 1, barW + 1, 23);
        if (mode) Theme.outline(g, x0 - 1, y0 - 1, barW + 1, 23, Theme.ACCENT);

        long now = System.currentTimeMillis();
        for (int i = 0; i < n; i++) {
            ClientState.SkillSlot s = ClientState.skills[i];
            int ix = x0 + 3 + i * CELL;
            int iy = y0 + 3;
            boolean flash = now < s.flashEnd;
            int border = flash ? 0xFFE5534B
                    : i == 5 ? 0xFF8A6A2E   // F: 궁극기 (금색)
                    : i == 6 ? 0xFF2E5A8A   // 좌클릭: 기본공격 (파랑)
                    : Theme.SLOT_BORDER;
            g.fill(ix - 2, iy - 2, ix + 18, iy + 18, border);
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
            Theme.small(g, font, ClientState.SLOT_LABELS[i], ix + 14, iy + 12, mode ? Theme.ACCENT : Theme.TEXT_FAINT);
        }

        Theme.small(g, font, mode ? "스킬 모드 ON" : "스킬 모드 [" + RpgCoreClient.skillModeKeyName() + "]",
                x0 + barW / 2, y0 - 6, mode ? Theme.ACCENT : Theme.TEXT_FAINT);
    }
}
