package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * 화면 오른쪽 퀘스트 목표 (CH-Quest).
 *
 *   ▌ 늑대 사냥
 *     · 늑대 처치          3/10
 *     · 가죽 가져오기      5/5
 */
public final class QuestTracker {

    public record Goal(String text, int cur, int need) {}
    public record Entry(String name, boolean ready, List<Goal> goals) {}

    public static volatile List<Entry> quests = List.of();

    private static final int W = 150;
    private static final int GOLD = 0xFFE3B567;
    private static final int DIM = 0xFFB8BCC6;
    private static final int GREEN = 0xFF7FD67F;

    private QuestTracker() {}

    /** 서버: qt|<퀘스트>|... 퀘스트 = 이름\u001E완료\u001E목표..., 목표 = 글\u001F현재\u001F필요 */
    public static void handle(String[] p) {
        List<Entry> list = new ArrayList<>();
        for (int i = 1; i < p.length; i++) {
            String[] f = p[i].split("\u001E", -1);
            if (f.length < 2) continue;
            List<Goal> goals = new ArrayList<>();
            for (int j = 2; j < f.length; j++) {
                String[] g = f[j].split("\u001F", -1);
                if (g.length < 3) continue;
                try {
                    goals.add(new Goal(g[0], Integer.parseInt(g[1]), Integer.parseInt(g[2])));
                } catch (NumberFormatException ignored) {
                }
            }
            list.add(new Entry(f[0], f[1].equals("1"), List.copyOf(goals)));
        }
        quests = List.copyOf(list);
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("chrpg", "quest_tracker"), QuestTracker::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        List<Entry> list = quests;
        if (list.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof DialogueScreen || RaidHud.active()) return;
        Font font = mc.font;
        int x = g.guiWidth() - W - 6;
        int y = Math.max(20, g.guiHeight() / 3 - 20) + GuideHud.height;

        // 높이 계산
        int h = 14;
        for (Entry e : list) h += 12 + e.goals().size() * 10 + 4;
        g.fill(x - 4, y - 4, x + W + 4, y + h - 2, 0x66000000);

        g.drawString(font, "퀘스트", x, y, GOLD, true);
        y += 14;
        for (Entry e : list) {
            g.fill(x, y, x + 2, y + 9, e.ready() ? GREEN : GOLD);
            g.drawString(font, Component.literal(clip(font, e.name(), W - 8)), x + 6, y + 1, 0xFFFFFFFF, true);
            y += 12;
            for (Goal goal : e.goals()) {
                boolean done = goal.cur() >= goal.need();
                int color = e.ready() ? GREEN : done ? 0xFF7C808A : DIM;
                String count = goal.need() > 1 ? goal.cur() + "/" + goal.need() : (done ? "✔" : "");
                int cw = font.width(count);
                g.drawString(font, "· " + clip(font, goal.text(), W - 18 - cw), x + 8, y, color, true);
                if (!count.isEmpty()) g.drawString(font, count, x + W - cw, y, done ? GREEN : 0xFFFFFFFF, true);
                y += 10;
            }
            y += 4;
        }
    }

    private static String clip(Font font, String s, int w) {
        if (font.width(s) <= w) return s;
        while (!s.isEmpty() && font.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }
}
