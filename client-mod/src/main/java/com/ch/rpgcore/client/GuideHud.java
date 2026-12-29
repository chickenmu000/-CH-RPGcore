package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * 가이드 퀘스트 (CH-Play)
 *  - 화면 오른쪽 위: 가이드 단계 · 설명 · 목표
 *  - 목표 위치: 화면에 마커 + 남은 거리 (화면 밖이면 가장자리에 화살표)
 *  서버: gd|제목|단계|전체|설명|목표\u001F현재\u001F필요...  ·  gd = 끄기
 *        wp|x|y|z|이름  ·  wp = 끄기
 */
public final class GuideHud {

    public record Goal(String text, boolean done) {}

    record Guide(String title, int step, int total, String desc, List<Goal> goals) {}

    record Point(double x, double y, double z, String name) {}

    private static volatile Guide guide;
    private static volatile Point point;
    private static long changedAt;

    private static final int W = 150;
    private static final int GOLD = 0xFFE3B567;
    private static final int DIM = 0xFFB8BCC6;
    private static final int GREEN = 0xFF7FD67F;
    private static final int MARK = 0xFFFFC94A;

    /** 오른쪽 위 가이드 칸 높이 (퀘스트 칸을 그만큼 아래로) */
    public static volatile int height;

    private GuideHud() {}

    public static void handle(String[] p) {
        if (p[0].equals("wp")) {
            if (p.length < 5) {
                point = null;
                return;
            }
            try {
                point = new Point(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]), p[4]);
            } catch (NumberFormatException e) {
                point = null;
            }
            return;
        }
        if (p.length < 5) {
            guide = null;
            point = null;
            height = 0;
            return;
        }
        List<Goal> goals = new ArrayList<>();
        for (int i = 5; i < p.length; i++) {
            String[] g = p[i].split("\u001F", -1);
            if (g.length < 3) continue;
            try {
                goals.add(new Goal(g[0], Integer.parseInt(g[1]) >= Integer.parseInt(g[2])));
            } catch (NumberFormatException ignored) {
            }
        }
        int step, total;
        try {
            step = Integer.parseInt(p[2]);
            total = Integer.parseInt(p[3]);
        } catch (NumberFormatException e) {
            return;
        }
        Guide old = guide;
        if (old == null || old.step() != step) changedAt = System.currentTimeMillis();
        guide = new Guide(p[1], step, total, p[4], List.copyOf(goals));
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("chrpg", "guide_hud"), GuideHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Guide gd = guide;
        if (gd == null || mc.player == null) {
            height = 0;
            return;
        }
        if (mc.options.hideGui || mc.screen instanceof DialogueScreen || RaidHud.active()) {
            height = 0;
            return;
        }
        Font font = mc.font;
        drawMarker(g, mc, font, delta);

        int x = g.guiWidth() - W - 6;
        int top = Math.max(20, g.guiHeight() / 3 - 20);
        List<String> desc = wrap(font, gd.desc(), W - 8);
        int h = 14 + 12 + desc.size() * 10 + 2 + gd.goals().size() * 10 + 6;
        // 단계가 바뀌면 잠깐 반짝
        long since = System.currentTimeMillis() - changedAt;
        int bg = since < 1200 ? blend(0x88E3B567, 0x77000000, since / 1200f) : 0x77000000;
        g.fill(x - 4, top - 4, x + W + 4, top + h - 2, bg);
        g.fill(x - 4, top - 4, x - 2, top + h - 2, GOLD);

        String head = "가이드 " + gd.step() + "/" + gd.total();
        g.drawString(font, head, x, top, GOLD, true);
        // 진행 막대
        int bx = x + font.width(head) + 6, bw = W - font.width(head) - 6;
        g.fill(bx, top + 3, bx + bw, top + 6, 0x55FFFFFF);
        g.fill(bx, top + 3, bx + Math.round(bw * (gd.step() - 1f) / Math.max(1, gd.total())), top + 6, GOLD);
        int y = top + 14;
        g.drawString(font, Component.literal(clip(font, gd.title(), W)), x, y, 0xFFFFFFFF, true);
        y += 12;
        for (String line : desc) {
            g.drawString(font, line, x + 2, y, 0xFF9CA3AF, false);
            y += 10;
        }
        y += 2;
        for (Goal goal : gd.goals()) {
            g.drawString(font, (goal.done() ? "✔ " : "· ") + clip(font, goal.text(), W - 12), x + 2, y, goal.done() ? GREEN : DIM, true);
            y += 10;
        }
        height = h + 6;
    }

    // ------------------------------------------------------------------ 목표 마커

    private static void drawMarker(GuiGraphics g, Minecraft mc, Font font, DeltaTracker delta) {
        Point pt = point;
        if (pt == null || mc.level == null) return;
        Camera camera = mc.gameRenderer.getMainCamera();
        if (!camera.isInitialized()) return;
        Vec3 cam = camera.position();
        Vec3 pos = new Vec3(pt.x(), pt.y(), pt.z());
        double dist = mc.player.position().distanceTo(pos);
        int sw = g.guiWidth(), sh = g.guiHeight();

        Quaternionf view = new Quaternionf(camera.rotation()).conjugate();
        Matrix4f proj = new Matrix4f(mc.gameRenderer.getProjectionMatrix(MobPlates.lastFov));
        Vector3f rel = new Vector3f((float) (pos.x - cam.x), (float) (pos.y - cam.y), (float) (pos.z - cam.z));
        view.transform(rel);
        Vector4f clip = new Vector4f(rel, 1f);
        proj.transform(clip);

        String dtxt = dist < 1000 ? Math.round(dist) + "m" : String.format("%.1fkm", dist / 1000);
        boolean behind = clip.w <= 0.05f;
        float nx = behind ? 0 : clip.x / clip.w, ny = behind ? 0 : clip.y / clip.w;
        boolean onScreen = !behind && nx > -0.95f && nx < 0.95f && ny > -0.9f && ny < 0.9f;
        int pulse = (int) (Math.sin(System.currentTimeMillis() / 250.0) * 2);

        if (onScreen) {
            int sx = Math.round((nx * 0.5f + 0.5f) * sw);
            int sy = Math.round((1f - (ny * 0.5f + 0.5f)) * sh);
            if (dist < 3) return;
            diamond(g, sx, sy - pulse, 5, MARK);
            String name = pt.name();
            int nw = font.width(name), dw = font.width(dtxt);
            int bw = Math.max(nw, dw) + 8;
            g.fill(sx - bw / 2, sy - 34 - pulse, sx + bw / 2, sy - 10 - pulse, 0x99000000);
            g.drawString(font, name, sx - nw / 2, sy - 32 - pulse, 0xFFFFFFFF, true);
            g.drawString(font, dtxt, sx - dw / 2, sy - 21 - pulse, MARK, true);
            return;
        }
        // 화면 밖: 방향만 가장자리에
        float dx = rel.x, dy = rel.y;
        if (Math.abs(dx) < 1e-3 && Math.abs(dy) < 1e-3) dy = -1;
        double ang = Math.atan2(-dy, dx);
        float cx = sw / 2f, cy = sh / 2f;
        float rx = cx - 24, ry = cy - 24;
        double cos = Math.cos(ang), sin = Math.sin(ang);
        double t = Math.min(Math.abs(rx / (cos == 0 ? 1e-6 : cos)), Math.abs(ry / (sin == 0 ? 1e-6 : sin)));
        int ex = (int) (cx + cos * t), ey = (int) (cy + sin * t);
        diamond(g, ex, ey, 6, MARK);
        String label = pt.name() + " " + dtxt;
        int lw = font.width(label);
        int lx = (int) Math.max(4, Math.min(sw - lw - 4, ex - cos * 26 - lw / 2.0));
        int ly = (int) Math.max(4, Math.min(sh - 14, ey - sin * 20 - 4));
        g.fill(lx - 3, ly - 2, lx + lw + 3, ly + 10, 0x99000000);
        g.drawString(font, label, lx, ly, MARK, true);
    }

    private static void diamond(GuiGraphics g, int x, int y, int r, int color) {
        for (int i = -r - 1; i <= r + 1; i++) {
            int w = r + 1 - Math.abs(i);
            g.fill(x - w, y + i, x + w + 1, y + i + 1, 0xCC000000);
        }
        for (int i = -r; i <= r; i++) {
            int w = r - Math.abs(i);
            g.fill(x - w, y + i, x + w + 1, y + i + 1, color);
        }
    }

    // ------------------------------------------------------------------ 글자

    private static int blend(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = 0;
        for (int s = 0; s < 32; s += 8) {
            int ca = (a >>> s) & 0xFF, cb = (b >>> s) & 0xFF;
            r |= (Math.round(ca + (cb - ca) * t) & 0xFF) << s;
        }
        return r;
    }

    private static List<String> wrap(Font font, String s, int w) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (font.width(next) <= w) {
                line = new StringBuilder(next);
                continue;
            }
            if (line.length() > 0) out.add(line.toString());
            line = new StringBuilder(word);
            while (font.width(line.toString()) > w && line.length() > 1) {
                int cut = line.length() - 1;
                while (cut > 1 && font.width(line.substring(0, cut)) > w) cut--;
                out.add(line.substring(0, cut));
                line = new StringBuilder(line.substring(cut));
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out.size() > 4 ? out.subList(0, 4) : out;
    }

    private static String clip(Font font, String s, int w) {
        if (font.width(s) <= w) return s;
        while (!s.isEmpty() && font.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }
}
