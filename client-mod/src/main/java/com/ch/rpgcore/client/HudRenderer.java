package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * 화면 아래 (CH-RPGcore 서버)
 *
 *   [████████ 1,234 / 2,048 ████]   긴 체력바
 *   ───────── 경험치 (얇은 줄) ───   Lv
 *    1  2  3  4  R   F   좌 우      ← 전투 모드 OFF: 스킬 바가 핫바 뒤에 숨어서 키 글자만 살짝 보임
 *   [핫바 9칸]                       ← 전투 모드 ON : 핫바가 아래로 내려가고 스킬 바로 교체
 *
 * 다른 서버에서는 어두운 핫바만 바뀌고 나머지는 기본 그대로.
 */
public final class HudRenderer {

    private static final int CELL = 20;
    private static final int HP_H = 10;
    private static final long ANIM_MS = 160;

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
            if (!rpg()) {
                renderHotbar(g, mc, mc.player, 0);
                return;
            }
            float e = modeProgress();
            renderSkillBar(g, mc, e);                                         // 뒤
            if (e < 1f) renderHotbar(g, mc, mc.player, Math.round(e * 30)); // 앞 (켜지면 아래로 사라짐)
        });

        // RPG 서버: 하트·배고픔·방어·산소·경험치 바는 숨기고 직접 그려요
        hideOnRpg(VanillaHudElements.HEALTH_BAR);
        hideOnRpg(VanillaHudElements.FOOD_BAR);
        hideOnRpg(VanillaHudElements.ARMOR_BAR);
        hideOnRpg(VanillaHudElements.AIR_BAR);
        hideOnRpg(VanillaHudElements.INFO_BAR);
        hideOnRpg(VanillaHudElements.EXPERIENCE_LEVEL);

        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("chrpg", "rpg_hud"), (g, delta) -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (!rpg() || mc.player == null || mc.player.isSpectator()) return;
                    if (mc.gameMode != null && mc.gameMode.canHurtPlayer()) renderHealth(g, mc, mc.player);
                });
    }

    private static void hideOnRpg(Identifier id) {
        HudElementRegistry.replaceElement(id, original -> (HudElement) (g, delta) -> {
            if (!rpg()) original.render(g, delta);
        });
    }

    /** 0 = 일반(핫바), 1 = 전투 모드(스킬 바). 부드럽게 바뀌어요. */
    private static float modeProgress() {
        float t = Math.min(1f, (System.currentTimeMillis() - ClientState.modeChangedAt) / (float) ANIM_MS);
        float p = ClientState.skillMode ? t : 1f - t;
        return p * p * (3f - 2f * p);
    }

    // ── 핫바 ────────────────────────────────────────────────────────────

    private static void renderHotbar(GuiGraphics g, Minecraft mc, LocalPlayer player, int down) {
        Font font = mc.font;
        int cx = g.guiWidth() / 2;
        int sh = g.guiHeight();
        int left = cx - 91;
        int top = sh - 22 + down;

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

    // ── 스킬 바 (핫바 자리) ──────────────────────────────────────────────

    /** 칸 x 위치: [1][2][3][4][R]  [F]  [좌][우] */
    private static int slotX(int x0, int i) {
        return x0 + 3 + i * CELL + (i >= 5 ? 5 : 0) + (i >= 6 ? 5 : 0);
    }

    private static void renderSkillBar(GuiGraphics g, Minecraft mc, float e) {
        Font font = mc.font;
        int cx = g.guiWidth() / 2;
        int sh = g.guiHeight();
        int n = ClientState.SKILL_SLOTS;
        int barW = n * CELL + 10 + 2;
        int x0 = cx - barW / 2;
        // 패널: 위 7px = 키 글자 줄, 아래 = 칸. OFF 일 때 핫바 위로 글자 줄만 보여요.
        int panelTop = sh - 30 + Math.round(e);
        int iy = panelTop + 9;

        Theme.panel(g, x0 - 1, panelTop, barW + 1, 30);
        if (e > 0.99f) Theme.outline(g, x0 - 1, panelTop, barW + 1, 30, Theme.ACCENT);

        long now = System.currentTimeMillis();
        for (int i = 0; i < n; i++) {
            ClientState.SkillSlot s = ClientState.skills[i];
            int ix = slotX(x0, i);
            boolean flash = now < s.flashEnd;
            int border = flash ? 0xFFE5534B
                    : i == 5 ? 0xFF8A6A2E   // F: 궁극기 (금색)
                    : i == 6 ? 0xFF2E5A8A   // 좌클릭: 기본공격 (파랑)
                    : Theme.SLOT_BORDER;
            g.fill(ix - 2, iy - 2, ix + 18, iy + 18, border);
            g.fill(ix - 1, iy - 1, ix + 17, iy + 17, Theme.SLOT_IN);

            if (!s.empty()) {
                g.renderItem(s.icon, ix, iy);
                if (!s.usable) {
                    // 지금 무기(직업)로 못 쓰는 스킬: 어둡게 + 잠김
                    g.fill(ix - 1, iy - 1, ix + 17, iy + 17, 0xC0101014);
                    Theme.small(g, font, "잠김", ix + 8, iy + 6, 0xFFE5534B);
                    Theme.small(g, font, ClientState.SLOT_LABELS[i], ix + 8, panelTop + 2, Theme.TEXT_FAINT);
                    continue;
                }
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
            // 키 글자 (칸 위 줄)
            int labelColor = e > 0.5f ? Theme.ACCENT : (s.empty() ? Theme.TEXT_FAINT : Theme.TEXT_DIM);
            Theme.small(g, font, ClientState.SLOT_LABELS[i], ix + 8, panelTop + 2, labelColor);
        }
    }

    // ── 긴 체력바 + 경험치 ───────────────────────────────────────────────

    private static void renderHealth(GuiGraphics g, Minecraft mc, LocalPlayer player) {
        Font font = mc.font;
        int cx = g.guiWidth() / 2;
        int sh = g.guiHeight();
        int x = cx - 91;
        int w = 182;
        int xpY = sh - 34;          // 경험치 줄 (2px)
        int y = xpY - 2 - HP_H;     // 체력바

        double hp, max, absorb;
        if (ClientState.hasServerHp) {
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

        g.fill(x - 1, y - 1, x + w + 1, y + HP_H + 1, Theme.BORDER);
        g.fill(x, y, x + w, y + HP_H, 0xFF1A0E10);

        int fillW = Math.round(w * ratio);
        boolean low = ratio < 0.25f && (System.currentTimeMillis() / 300) % 2 == 0;
        int main = low ? 0xFFFF5A5A : 0xFFC0392B;
        if (fillW > 0) {
            g.fill(x, y, x + fillW, y + HP_H, main);
            g.fill(x, y, x + fillW, y + 3, 0x40FFFFFF);
            g.fill(x, y + HP_H - 2, x + fillW, y + HP_H, 0x30000000);
        }
        if (absorb > 0) {
            int aw = Math.round((float) Math.min(1, absorb / max) * w);
            g.fill(x, y + HP_H - 3, x + aw, y + HP_H, 0xFFF1C40F);
        }

        // 산소 (물속, 체력바 바로 위)
        int air = player.getAirSupply();
        int maxAir = Math.max(1, player.getMaxAirSupply());
        if (air < maxAir) {
            int aw = Math.round(w * Math.max(0, air) / (float) maxAir);
            g.fill(x, y - 4, x + w, y - 2, 0xFF0E1A26);
            g.fill(x, y - 4, x + aw, y - 2, 0xFF5DADE2);
        }

        String text = number(Math.ceil(hp)) + " / " + number(Math.round(max));
        if (absorb >= 1) text += "  +" + number(Math.floor(absorb));
        g.drawString(font, text, cx - font.width(text) / 2, y + 1, Theme.TEXT, true);

        // 경험치 (얇은 줄) + 레벨 (체력바 오른쪽)
        g.fill(x, xpY, x + w, xpY + 2, 0xFF141A10);
        // 개척 레벨이 오면 그걸로 (CH-Play), 아니면 마인크래프트 레벨
        float prog = player.experienceProgress;
        int level = player.experienceLevel;
        if (ResearchScreen.known()) {
            level = ResearchScreen.level();
            prog = ResearchScreen.need() <= 0 ? 1f : (float) Math.min(1.0, (double) ResearchScreen.exp() / ResearchScreen.need());
        }
        int xw = Math.round(w * Math.max(0f, Math.min(1f, prog)));
        if (xw > 0) g.fill(x, xpY, x + xw, xpY + 2, 0xFF7FD13B);
        String lv = "Lv " + level;
        Theme.small(g, font, lv, x + w + 4 + font.width(lv) / 4, y + 3, 0xFF7FD13B);
    }

    /** 1,234 / 12,345,678 처럼 쉼표. 1조 이상은 1.2조 처럼 줄여요. */
    static String number(double v) {
        if (v >= 1_000_000_000_000d) return String.format(Locale.ROOT, "%.1f조", v / 1_000_000_000_000d);
        return String.format(Locale.ROOT, "%,d", (long) v);
    }
}
