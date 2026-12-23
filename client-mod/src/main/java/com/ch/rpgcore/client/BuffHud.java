package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * 받은 버프 (왼쪽 아래): 아이콘 · 이름 · +n% 능력치 · 남은 시간 막대
 *  buffs|이름~능력치~퍼센트~남은ms~총ms~아이콘;...
 */
public final class BuffHud {

    private record Buff(String name, String stat, String pct, long endAt, long total, String icon) {}

    private static List<Buff> list = new ArrayList<>();

    private BuffHud() {}

    static void handle(String[] p) {
        List<Buff> l = new ArrayList<>();
        long now = System.currentTimeMillis();
        if (p.length > 1 && !p[1].isEmpty()) for (String e : p[1].split(";")) {
            String[] f = e.split("~", -1);
            if (f.length < 5) continue;
            try {
                l.add(new Buff(f[0], f[1], f[2], now + Long.parseLong(f[3]), Math.max(1, Long.parseLong(f[4])), f.length > 5 ? f[5] : ""));
            } catch (NumberFormatException ignored) {
            }
        }
        list = l;
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("chrpg", "buff_hud"), BuffHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || list.isEmpty()) return;
        Font f = mc.font;
        long now = System.currentTimeMillis();
        int x = 4, y = g.guiHeight() - 20;
        for (Buff b : list) {
            long left = b.endAt - now;
            if (left <= 0) continue;
            String txt = b.name + "  " + b.stat + " +" + b.pct + "%";
            String sec = (left / 1000 + 1) + "초";
            int w = 22 + Math.max(f.width(txt), 40) + 6 + f.width(sec) + 4;
            g.fill(x, y, x + w, y + 18, 0xB0101014);
            g.fill(x, y, x + 1, y + 18, 0xFFE8C27A);
            SkillIcons.draw(g, "minecraft:nether_star####" + b.icon, x + 3, y + 1, 16);
            g.drawString(f, txt, x + 22, y + 2, 0xFFF2EEE6, true);
            g.drawString(f, sec, x + w - 4 - f.width(sec), y + 2, left < 3000 ? 0xFFFF7A6B : 0xFFE8C27A, true);
            // 남은 시간 막대
            int bw = w - 22 - 3;
            int fill = (int) (bw * Math.min(1.0, left / (double) b.total));
            g.fill(x + 22, y + 14, x + 22 + bw, y + 16, 0xFF2A2633);
            g.fill(x + 22, y + 14, x + 22 + fill, y + 16, 0xFF7BD88F);
            x += w + 4;
        }
    }
}
