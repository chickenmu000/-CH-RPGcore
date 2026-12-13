package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 연구소 (CH-Play /연구소)
 *
 *  ┌ 연구소 ── ◆12 개척 레벨 [■■■■■□□] 340/4157 ── 연구 포인트 9 ┐
 *  │ ◆1  [작][작][제]          │  (큰 아이콘)              │
 *  │ ◆3  [작][음]              │  하급 벌목장               │
 *  │ ◆5  [🔒][🔒]             │  설명...                   │
 *  │ ...                       │  필요: 참나무 원목 20/32   │
 *  │                           │  [ 연구 시작 (2포인트) ]   │
 *  └──────────────────────────────────────────────────────┘
 *
 * 서버: res|레벨|경험치|필요|포인트|최대레벨|항목...
 *   항목 = id~이름~필요레벨~포인트~상태(0 잠김 · 1 연구가능 · 2 연구함)~아이콘~재료(이름^필요^가진;..)~골드~설명~만든적
 *       res_msg|글
 * 클라: res_unlock|id · res_build|id
 */
public final class ResearchScreen extends Screen {

    private static final int BG = 0xF0121822;
    private static final int PANEL = 0xFF19212D;
    private static final int CARD = 0xFF1F2836;
    private static final int CARD_HI = 0xFF2A3547;
    private static final int LINE = 0xFF34404F;
    private static final int GOLD = 0xFFE3B567;
    private static final int CYAN = 0xFF5FD4F0;
    private static final int GREEN = 0xFF7BD88F;
    private static final int RED = 0xFFFF7A6B;
    private static final int TEXT = 0xFFE8ECF2;
    private static final int GRAY = 0xFF6B7584;

    private static final int W = 372, H = 236;
    private static final int LEFT_W = 214, CELL = 22, PER_ROW = 7, ROW_H = 28;

    private record Mat(String name, int need, int have) {}

    private record Entry(String id, String name, int level, int cost, int state, ItemStack icon, List<Mat> mats,
                         String gold, String desc, boolean built) {}

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private static int level = 1, maxLevel = 50, points;
    private static long exp, need = 1;
    private static boolean got;
    private final List<Entry> entries = new ArrayList<>();
    private String selected;
    private int scroll;
    private String msg = "";
    private long msgAt;
    private long openedAt = System.currentTimeMillis();
    private final List<Hit> hits = new ArrayList<>();

    private ResearchScreen() {
        super(Component.literal("연구소"));
    }

    // ------------------------------------------------------------------ 받기

    public static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        ResearchScreen s = mc.screen instanceof ResearchScreen r ? r : new ResearchScreen();
        try {
            level = Integer.parseInt(p[1]);
            exp = Long.parseLong(p[2]);
            need = Math.max(0, Long.parseLong(p[3]));
            points = Integer.parseInt(p[4]);
            got = true;
            maxLevel = Integer.parseInt(p[5]);
            s.entries.clear();
            for (int i = 6; i < p.length; i++) {
                String[] f = p[i].split("~", -1);
                if (f.length < 10) continue;
                List<Mat> mats = new ArrayList<>();
                if (!f[6].isEmpty()) {
                    for (String m : f[6].split(";")) {
                        String[] a = m.split("\\^", -1);
                        if (a.length == 3) mats.add(new Mat(a[0], parse(a[1], 0), parse(a[2], 0)));
                    }
                }
                ItemStack icon = f[5].isEmpty() ? new ItemStack(Items.CRAFTING_TABLE) : ClientState.itemOf(f[5]);
                s.entries.add(new Entry(f[0], f[1], parse(f[2], 1), parse(f[3], 0), parse(f[4], 0), icon, mats, f[7], f[8],
                        f[9].equals("1")));
            }
        } catch (RuntimeException ignored) {
        }
        if (s.find(s.selected) == null) s.selected = s.firstOpen();
        if (mc.screen != s) mc.setScreen(s);
    }

    /** plv|레벨|경험치|필요|포인트 (HUD와 같이 써요) */
    public static void level(String[] p) {
        try {
            level = Integer.parseInt(p[1]);
            exp = Long.parseLong(p[2]);
            need = Long.parseLong(p[3]);
            points = Integer.parseInt(p[4]);
            got = true;
        } catch (RuntimeException ignored) {
        }
    }

    public static void message(String[] p) {
        if (Minecraft.getInstance().screen instanceof ResearchScreen s && p.length > 1) {
            s.msg = p[1];
            s.msgAt = System.currentTimeMillis();
        }
    }

    public static int level() { return level; }
    public static long exp() { return exp; }
    public static long need() { return need; }
    public static int points() { return points; }
    public static boolean known() { return got; }

    private static int parse(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (RuntimeException e) {
            return def;
        }
    }

    private Entry find(String id) {
        if (id == null) return null;
        for (Entry e : entries) if (e.id().equals(id)) return e;
        return null;
    }

    private String firstOpen() {
        for (Entry e : entries) if (e.state() == 1) return e.id();
        return entries.isEmpty() ? null : entries.get(0).id();
    }

    private static void send(String m) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(m));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x99000000);
        g.fill(x, y, x + W, y + H, BG);
        border(g, x, y, W, H, LINE);
        g.fill(x + 1, y + 1, x + W - 1, y + 2, 0x30FFFFFF);

        drawTop(g, x, y);
        drawTree(g, x + 8, y + 34, mx, my);
        drawDetail(g, find(selected), x + LEFT_W + 14, y + 34, W - LEFT_W - 22, H - 42, mx, my);

        if (!msg.isEmpty() && System.currentTimeMillis() - msgAt < 3000) {
            int mw = font.width(msg) + 12;
            int bx = x + (W - mw) / 2, by = y + H - 22;
            g.fill(bx, by, bx + mw, by + 14, 0xE0301A1A);
            border(g, bx, by, mw, 14, RED);
            g.drawString(font, msg, bx + 6, by + 3, TEXT, true);
        }
    }

    private void drawTop(GuiGraphics g, int x, int y) {
        g.drawString(font, "연구소", x + 10, y + 9, TEXT, true);
        // 레벨 다이아
        int dx = x + 64, dy = y + 13;
        diamond(g, dx, dy, 10, CYAN);
        diamond(g, dx, dy, 8, 0xFF16304A);
        String lv = String.valueOf(level);
        g.drawString(font, lv, dx - font.width(lv) / 2 + 1, dy - 3, TEXT, true);
        small(g, "개척 레벨", x + 78, y + 6, GRAY);

        // 경험치 막대
        int bx = x + 78, by = y + 14, bw = 150;
        g.fill(bx, by, bx + bw, by + 6, 0xFF0E141C);
        border(g, bx - 1, by - 1, bw + 2, 8, LINE);
        boolean max = level >= maxLevel || need <= 0;
        double ratio = max ? 1 : Math.min(1, (double) exp / need);
        int fw = (int) (bw * ratio);
        g.fill(bx, by, bx + fw, by + 6, max ? GOLD : CYAN);
        g.fill(bx, by, bx + fw, by + 2, 0x40FFFFFF);
        String e = max ? "MAX" : exp + " / " + need;
        small(g, e, bx + bw - font.width(e) / 2, y + 6, max ? GOLD : TEXT);

        // 포인트
        String pts = String.valueOf(points);
        int px = x + W - 12 - font.width(pts);
        g.drawString(font, pts, px, y + 9, GOLD, true);
        star(g, px - 12, y + 9, GOLD);
        small(g, "연구 포인트", px - 12 - font.width("연구 포인트") / 2 - 4, y + 11, GRAY);
        g.fill(x + 8, y + 26, x + W - 8, y + 27, LINE);
    }

    private void drawTree(GuiGraphics g, int x, int y, int mx, int my) {
        int h = H - 42;
        g.fill(x, y, x + LEFT_W, y + h, PANEL);
        border(g, x, y, LEFT_W, h, LINE);

        // 레벨별 줄 (한 줄에 7개까지, 넘으면 다음 줄)
        Map<Integer, List<Entry>> byLevel = new TreeMap<>();
        for (Entry e : entries) byLevel.computeIfAbsent(e.level(), k -> new ArrayList<>()).add(e);
        List<Map.Entry<Integer, List<Entry>>> rows = new ArrayList<>();
        for (Map.Entry<Integer, List<Entry>> en : byLevel.entrySet()) {
            List<Entry> l = en.getValue();
            for (int i = 0; i < l.size(); i += PER_ROW) {
                rows.add(Map.entry(i == 0 ? en.getKey() : -1, l.subList(i, Math.min(l.size(), i + PER_ROW))));
            }
        }
        int visible = (h - 6) / ROW_H;
        int maxScroll = Math.max(0, rows.size() - visible);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        if (rows.isEmpty()) {
            String s = "연구할 게 아직 없어요";
            g.drawString(font, s, x + (LEFT_W - font.width(s)) / 2, y + h / 2 - 4, GRAY, true);
        }

        // 세로 연결선
        int lineX = x + 16;
        g.fill(lineX, y + 4, lineX + 1, y + h - 4, 0xFF2A3442);

        for (int r = 0; r < visible && r + scroll < rows.size(); r++) {
            Map.Entry<Integer, List<Entry>> row = rows.get(r + scroll);
            int ry = y + 4 + r * ROW_H;
            int lv = row.getKey();
            if (lv > 0) {
                boolean reached = level >= lv;
                int c = reached ? CYAN : 0xFF3C4858;
                diamond(g, lineX, ry + CELL / 2, 9, c);
                diamond(g, lineX, ry + CELL / 2, 7, reached ? 0xFF16304A : 0xFF161C26);
                String s = String.valueOf(lv);
                g.drawString(font, s, lineX - font.width(s) / 2 + 1, ry + CELL / 2 - 3, reached ? TEXT : GRAY, true);
            }
            int cx = x + 32;
            for (Entry e : row.getValue()) {
                drawCell(g, e, cx, ry, mx, my);
                cx += CELL + 4;
            }
        }

        // 스크롤 막대
        if (maxScroll > 0) {
            int sh = Math.max(12, (h - 8) * visible / rows.size());
            int sy = y + 4 + (h - 8 - sh) * scroll / maxScroll;
            g.fill(x + LEFT_W - 5, y + 4, x + LEFT_W - 3, y + h - 4, 0xFF222B38);
            g.fill(x + LEFT_W - 5, sy, x + LEFT_W - 3, sy + sh, 0xFF56637A);
        }
    }

    private void drawCell(GuiGraphics g, Entry e, int x, int y, int mx, int my) {
        boolean sel = e.id().equals(selected);
        boolean hover = mx >= x && mx < x + CELL && my >= y && my < y + CELL;
        int edge = sel ? GOLD : e.state() == 2 ? GREEN : e.state() == 1 ? (points >= e.cost() ? CYAN : 0xFF4E6A80) : 0xFF2E3846;
        if (hover && !sel) edge = 0xFFB8C2D0;
        g.fill(x, y, x + CELL, y + CELL, e.state() == 2 ? 0xFF1E3326 : e.state() == 1 ? CARD_HI : 0xFF151B24);
        border(g, x, y, CELL, CELL, edge);
        if (sel) border(g, x - 1, y - 1, CELL + 2, CELL + 2, 0x80E3B567);
        g.renderItem(e.icon(), x + 3, y + 3);
        if (e.state() == 0) {
            g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 0xB0101520);
            lock(g, x + CELL / 2, y + CELL / 2, 0xFF7A8494);
        } else if (e.state() == 2) {
            check(g, x + CELL - 7, y + 2, GREEN);
        } else if (points >= e.cost() && (System.currentTimeMillis() / 500) % 2 == 0) {
            g.fill(x + CELL - 4, y + 2, x + CELL - 2, y + 4, CYAN); // 연구 가능 반짝
        }
        hits.add(new Hit(x, y, CELL, CELL, () -> selected = e.id()));
    }

    private void drawDetail(GuiGraphics g, Entry e, int x, int y, int w, int h, int mx, int my) {
        g.fill(x, y, x + w, y + h, PANEL);
        border(g, x, y, w, h, LINE);
        if (e == null) {
            center(g, "왼쪽에서 골라요", x + w / 2, y + h / 2 - 4, GRAY);
            return;
        }
        // 큰 아이콘 (빛나는 원)
        int cx = x + w / 2, cy = y + 28;
        long t = System.currentTimeMillis() - openedAt;
        int glow = e.state() == 2 ? 0x205CC46A : e.state() == 1 ? 0x2060D4F0 : 0x10FFFFFF;
        circle(g, cx, cy, 23 + (int) (Math.sin(t / 400.0) * 1.5), glow);
        circle(g, cx, cy, 20, LINE);
        circle(g, cx, cy, 19, 0xFF121822);
        g.pose().pushMatrix();
        g.pose().translate(cx - 16, cy - 16);
        g.pose().scale(2f, 2f);
        g.renderItem(e.icon(), 0, 0);
        g.pose().popMatrix();
        if (e.state() == 0) lock(g, cx + 14, cy + 13, 0xFFB8C2D0);

        int ty = y + 54;
        center(g, clip(e.name(), w - 8), cx, ty, TEXT);
        ty += 11;
        String st = e.state() == 2 ? (e.built() ? "연구 완료 · 만든 적 있어요" : "연구 완료") : e.state() == 1 ? "연구 가능" : "개척 레벨 " + e.level() + " 필요";
        smallCenter(g, st, cx, ty, e.state() == 2 ? GREEN : e.state() == 1 ? CYAN : RED);
        ty += 8;

        if (!e.desc().isEmpty()) {
            List<FormattedCharSequence> lines = font.split(Component.literal(e.desc()), (w - 10) * 2);
            for (int i = 0; i < Math.min(4, lines.size()); i++) {
                g.pose().pushMatrix();
                g.pose().translate(x + 5, ty + i * 6);
                g.pose().scale(0.5f, 0.5f);
                g.drawString(font, lines.get(i), 0, 0, 0xFFB8C2D0, false);
                g.pose().popMatrix();
            }
            ty += Math.min(4, lines.size()) * 6 + 3;
        }

        // 필요한 것
        g.fill(x + 4, ty, x + w - 4, ty + 1, LINE);
        ty += 3;
        if (e.state() < 2) {
            row(g, x, w, ty, "연구 포인트", points + " / " + e.cost(), points >= e.cost());
        } else {
            smallLeft(g, "만들기 재료", x + 6, ty, GRAY);
        }
        ty += 7;
        for (int i = 0; i < Math.min(5, e.mats().size()); i++) {
            Mat m = e.mats().get(i);
            row(g, x, w, ty, m.name(), m.have() + " / " + m.need(), m.have() >= m.need());
            ty += 7;
        }
        if (!e.gold().isEmpty() && !e.gold().equals("0")) {
            row(g, x, w, ty, "골드", e.gold() + "G", true);
        }

        // 버튼
        int by = y + h - 22;
        if (e.state() == 1) {
            boolean ok = points >= e.cost();
            button(g, x + 4, by, w - 8, 18, ok ? "연구 시작  (" + e.cost() + "P)" : "포인트가 부족해요", ok ? CYAN : GRAY, mx, my,
                    () -> { if (ok) send("res_unlock|" + e.id()); });
        } else if (e.state() == 2) {
            boolean ok = e.mats().stream().allMatch(m -> m.have() >= m.need());
            button(g, x + 4, by, w - 8, 18, ok ? "만들기" : "재료가 부족해요", ok ? GREEN : GRAY, mx, my,
                    () -> send("res_build|" + e.id()));
        } else {
            g.fill(x + 4, by, x + w - 4, by + 18, 0xFF161C26);
            border(g, x + 4, by, w - 8, 18, 0xFF2E3846);
            center(g, "잠김", x + w / 2, by + 5, GRAY);
        }
    }

    private void row(GuiGraphics g, int x, int w, int y, String l, String r, boolean ok) {
        smallLeft(g, clip2(l, (w - 40) * 2), x + 6, y, 0xFFB8C2D0);
        g.pose().pushMatrix();
        g.pose().translate(x + w - 6, y);
        g.pose().scale(0.5f, 0.5f);
        g.drawString(font, r, -font.width(r), 0, ok ? GREEN : RED, false);
        g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ 도구

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int mx, int my, Runnable r) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF2E3B50 : CARD);
        g.fill(x, y, x + w, y + 1, 0x30FFFFFF);
        border(g, x, y, w, h, hover ? color : LINE);
        center(g, label, x + w / 2, y + (h - 8) / 2, color);
        hits.add(new Hit(x, y, w, h, r));
    }

    private void center(GuiGraphics g, String s, int cx, int y, int c) {
        g.drawString(font, s, cx - font.width(s) / 2, y, c, true);
    }

    private void small(GuiGraphics g, String s, int cx, int y, int c) {
        smallCenter(g, s, cx, y, c);
    }

    private void smallCenter(GuiGraphics g, String s, int cx, int y, int c) {
        g.pose().pushMatrix();
        g.pose().translate(cx, y);
        g.pose().scale(0.5f, 0.5f);
        g.drawString(font, s, -font.width(s) / 2, 0, c, false);
        g.pose().popMatrix();
    }

    private void smallLeft(GuiGraphics g, String s, int x, int y, int c) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f, 0.5f);
        g.drawString(font, s, 0, 0, c, false);
        g.pose().popMatrix();
    }

    private String clip(String s, int w) {
        if (font.width(s) <= w) return s;
        while (!s.isEmpty() && font.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private String clip2(String s, int w) {
        return clip(s, w);
    }

    private static void border(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y, x + 1, y + h, c);
        g.fill(x + w - 1, y, x + w, y + h, c);
    }

    private static void diamond(GuiGraphics g, int cx, int cy, int r, int c) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = r - Math.abs(dy);
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, c);
        }
    }

    private static void circle(GuiGraphics g, int cx, int cy, int r, int c) {
        for (int dy = -r; dy < r; dy++) {
            double yy = dy + 0.5;
            int dx = (int) Math.round(Math.sqrt(Math.max(0, r * r - yy * yy)));
            g.fill(cx - dx, cy + dy, cx + dx, cy + dy + 1, c);
        }
    }

    private static void lock(GuiGraphics g, int cx, int cy, int c) {
        g.fill(cx - 2, cy - 5, cx + 2, cy - 4, c);
        g.fill(cx - 3, cy - 4, cx - 2, cy - 1, c);
        g.fill(cx + 2, cy - 4, cx + 3, cy - 1, c);
        g.fill(cx - 4, cy - 1, cx + 4, cy + 4, c);
        g.fill(cx, cy, cx + 1, cy + 2, 0xFF10151E);
    }

    private static void check(GuiGraphics g, int x, int y, int c) {
        g.fill(x, y + 2, x + 1, y + 4, c);
        g.fill(x + 1, y + 3, x + 2, y + 5, c);
        g.fill(x + 2, y + 2, x + 3, y + 4, c);
        g.fill(x + 3, y + 1, x + 4, y + 3, c);
        g.fill(x + 4, y, x + 5, y + 2, c);
    }

    private static void star(GuiGraphics g, int x, int y, int c) {
        g.fill(x + 3, y, x + 5, y + 8, c);
        g.fill(x, y + 3, x + 8, y + 5, c);
        g.fill(x + 1, y + 1, x + 7, y + 7, c & 0x60FFFFFF);
    }

    // ------------------------------------------------------------------ 입력

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (Hit h : new ArrayList<>(hits)) {
            if (h.in(event.x(), event.y())) {
                h.action().run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy > 0) scroll--;
        else if (sy < 0) scroll++;
        return true;
    }
}
