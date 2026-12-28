package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Set;

/**
 * 월드 이동 엠블럼 (서버: zone|월드|이름)
 * 화면 위쪽 가운데에 섬 그림 + 이름표가 스르륵 나타났다가 사라져요.
 */
public final class ZoneBanner {
    private static final Set<String> ART = Set.of("town", "world", "adventure", "world_nether", "world_the_end", "tuto");
    private static final long IN = 450, HOLD = 3000, OUT = 700;
    private static String world = "", name = "";
    private static long start;

    private ZoneBanner() {
    }

    public static void handle(String[] p) {
        if (p.length < 3) return;
        world = p[1];
        name = p[2];
        start = System.currentTimeMillis();
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("chrpg", "zone_banner"), ZoneBanner::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        if (name.isEmpty()) return;
        long t = System.currentTimeMillis() - start;
        if (t < 0 || t > IN + HOLD + OUT) return;
        if (RaidCutscene.active()) return;
        float a;
        if (t < IN) a = t / (float) IN;
        else if (t < IN + HOLD) a = 1f;
        else a = 1f - (t - IN - HOLD) / (float) OUT;
        a = Math.max(0f, Math.min(1f, a));
        if (a < 0.02f) return;
        int alpha = (int) (a * 255) << 24;
        // 나타날 때 위에서 살짝 내려와요
        float ease = t < IN ? 1f - (float) Math.pow(1 - t / (float) IN, 3) : 1f;
        int slide = (int) ((1 - ease) * -10);
        var font = Minecraft.getInstance().font;
        int cx = g.guiWidth() / 2;
        int size = 64;
        int y = 6 + slide;
        if (ART.contains(world)) {
            g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("chrpg", "textures/gui/zone/" + world + ".png"),
                    cx - size / 2, y, 0f, 0f, size, size, size, size, 0x00FFFFFF | alpha);
            y += size - 6;
        }
        // 이름표 (글씨를 상자 가운데에)
        int tw = font.width(name);
        int bw = tw + 16, bh = 13;
        int bx = cx - bw / 2;
        int bgA = (int) (a * 0xC8) << 24, lineA = (int) (a * 0xFF) << 24;
        g.fill(bx, y, bx + bw, y + bh, bgA | 0x141828);
        g.fill(bx, y, bx + bw, y + 1, lineA | 0xE6C878);
        g.fill(bx, y + bh - 1, bx + bw, y + bh, lineA | 0xE6C878);
        g.fill(bx, y, bx + 1, y + bh, lineA | 0xE6C878);
        g.fill(bx + bw - 1, y, bx + bw, y + bh, lineA | 0xE6C878);
        g.drawString(font, name, cx - tw / 2, y + (bh - 7) / 2, 0x00FFE8AA | Math.max(0x05000000, alpha), true);
    }
}
