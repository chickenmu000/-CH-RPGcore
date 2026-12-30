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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 펠 교배장 (CH-Play)
 *  서버: br|열기|idle|펠먹이|필요|쉬는 시간|물려받기%|돌연변이%|최대 특성|펠 행...
 *        br|열기|run|종류 이름|spec|남은 ms|전체 ms|시작한 사람|내가 시작|알 특성들|부모A|부모B
 *        br_msg|글
 *  클라: br_start|idA|idB · br_collect · br_close
 */
public final class BreedScreen extends Screen {

    private static final int BG = 0xF0141A24;
    private static final int PANEL = 0xFF1A212C;
    private static final int CELL = 0xFF1C2431;
    private static final int CELL_HI = 0xFF263246;
    private static final int CELL_SEL = 0xFF3A2A3E;
    private static final int LINE = 0xFF34404F;
    private static final int HEAD = 0xFF222C3B;
    private static final int SLOT = 0xFF10151E;
    private static final int TEXT = 0xFFE8ECF2;
    private static final int GRAY = 0xFF8A94A3;
    private static final int PINK = 0xFFFF8FB8;
    private static final int GOLD = 0xFFF2C14E;
    private static final int GREEN = 0xFF7BD88F;
    private static final int RED = 0xFFFF7A6B;
    private static final int W = 470, H = 272;
    private static final int COLS = 6, ROWS = 6, CS = 30;

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    record Trait(String name, int color, String effects) {}

    record Pal(String id, String name, String type, String typeName, ItemStack icon, int level, List<Trait> traits,
               boolean ok, String why, long minutes, double mul) {}

    private boolean running;
    // idle
    private int feed, feedNeed, cooldownH, inheritPct, mutationPct, maxTraits;
    private final List<Pal> pals = new ArrayList<>();
    private String selA, selB;
    private int scroll;
    // run
    private String runName = "", runStarter = "", parentA = "", parentB = "";
    private ItemStack runIcon = ItemStack.EMPTY;
    private long remain, total, receivedAt;
    private boolean mine, serverDone, refreshSent;
    private final List<Trait> eggTraits = new ArrayList<>();

    private String toast = "";
    private long toastAt;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();

    private BreedScreen() {
        super(Component.literal("펠 교배장"));
    }

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static long num(String s) {
        try { return Long.parseLong(s.trim()); } catch (RuntimeException e) { return 0; }
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    private static BreedScreen current() {
        return Minecraft.getInstance().screen instanceof BreedScreen s ? s : null;
    }

    static List<Trait> traits(String s) {
        List<Trait> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String r : s.split("\\^")) {
            String[] f = r.split("~", -1);
            if (f.length < 3) continue;
            int c;
            try { c = 0xFF000000 | Integer.parseInt(f[1], 16); } catch (RuntimeException e) { c = 0xFFE8ECF2; }
            out.add(new Trait(f[0], c, f[2]));
        }
        return out;
    }

    public static void handle(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        if (p[0].equals("br_msg")) {
            BreedScreen s = current();
            if (s != null) {
                s.toast = strip(get(p, 1));
                s.toastAt = System.currentTimeMillis();
            }
            return;
        }
        BreedScreen s = current();
        if (s == null && !get(p, 1).equals("1")) return;
        if (s == null) s = new BreedScreen();
        if (get(p, 2).equals("run")) {
            s.running = true;
            s.runName = get(p, 3);
            s.runIcon = get(p, 4).isEmpty() ? new ItemStack(Items.SNIFFER_EGG) : ClientState.itemOf(get(p, 4)).copy();
            s.remain = num(get(p, 5));
            s.total = Math.max(1, num(get(p, 6)));
            s.receivedAt = System.currentTimeMillis();
            s.serverDone = s.remain <= 0;
            s.refreshSent = false;
            s.runStarter = get(p, 7);
            s.mine = get(p, 8).equals("1");
            s.eggTraits.clear();
            s.eggTraits.addAll(traits(get(p, 9)));
            s.parentA = get(p, 10);
            s.parentB = get(p, 11);
        } else {
            s.running = false;
            s.feed = (int) num(get(p, 3));
            s.feedNeed = (int) num(get(p, 4));
            s.cooldownH = (int) num(get(p, 5));
            s.inheritPct = (int) num(get(p, 6));
            s.mutationPct = (int) num(get(p, 7));
            s.maxTraits = (int) num(get(p, 8));
            s.pals.clear();
            String body = get(p, 9);
            if (!body.isEmpty()) for (String r : body.split("¦", -1)) {
                String[] f = r.split("¤", -1);
                if (f.length < 11) continue;
                try {
                    double mul;
                    try { mul = Double.parseDouble(f[10]); } catch (RuntimeException e) { mul = 1; }
                    s.pals.add(new Pal(f[0], strip(f[1]), f[2], strip(f[3]), ClientState.itemOf(f[4]).copy(), (int) num(f[5]),
                            traits(f[6]), f[7].equals("1"), f[8], num(f[9]), mul));
                } catch (RuntimeException ignored) { }
            }
            if (s.find(s.selA) == null || !s.find(s.selA).ok()) s.selA = null;
            if (s.find(s.selB) == null || !s.find(s.selB).ok()) s.selB = null;
        }
        if (mc.screen != s) mc.setScreen(s);
    }

    private Pal find(String id) {
        if (id == null) return null;
        for (Pal p : pals) if (p.id().equals(id)) return p;
        return null;
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    @Override
    public void onClose() {
        send("br_close");
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        tips.clear();
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x88000000);
        g.fill(x, y, x + W, y + H, BG);
        border(g, x, y, W, H, LINE);
        // 제목
        g.fill(x + 6, y + 6, x + W - 6, y + 22, HEAD);
        border(g, x + 6, y + 6, W - 12, 16, LINE);
        heart(g, x + 11, y + 10, PINK, 1);
        g.drawString(font, "펠 교배장", x + 24, y + 10, TEXT, true);
        if (!running) {
            String f = "펠먹이 " + feed + " / " + feedNeed;
            g.drawString(font, f, x + W - 12 - font.width(f), y + 10, feed >= feedNeed ? GREEN : RED, true);
        }
        if (running) renderRun(g, x, y, mx, my);
        else renderIdle(g, x, y, mx, my);
        // 알림
        if (!toast.isEmpty() && System.currentTimeMillis() - toastAt < 2800) {
            int tw = font.width(toast) + 16;
            int tx = x + (W - tw) / 2, ty = y + H - 24;
            g.fill(tx, ty, tx + tw, ty + 16, 0xF0201820);
            border(g, tx, ty, tw, 16, PINK);
            g.drawString(font, toast, tx + 8, ty + 4, TEXT, true);
        }
        for (Runnable r : tips) r.run();
    }

    private void renderIdle(GuiGraphics g, int x, int y, int mx, int my) {
        // 왼쪽: 내 펠
        int lx = x + 8, ly = y + 28;
        g.drawString(font, "내 펠", lx, ly, GRAY, false);
        String hint = selA == null && selB == null ? "두 마리를 골라요" : "같은 종류만";
        small(g, hint, lx + COLS * CS - (int) (font.width(hint) * 0.5f) - 2, ly + 2, GRAY);
        int gx = lx, gy = ly + 12, gw = COLS * CS, gh = ROWS * CS;
        g.fill(gx - 2, gy - 2, gx + gw + 2, gy + gh + 2, PANEL);
        border(g, gx - 2, gy - 2, gw + 4, gh + 4, LINE);
        Pal a = find(selA), b = find(selB);
        String lockType = a != null ? a.type() : b != null ? b.type() : null;
        int maxScroll = Math.max(0, (pals.size() + COLS - 1) / COLS - ROWS);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        if (pals.isEmpty()) centered(g, "펠이 없어요", gx + gw / 2, gy + gh / 2 - 4, GRAY);
        for (int i = 0; i < COLS * ROWS; i++) {
            int idx = scroll * COLS + i;
            if (idx >= pals.size()) break;
            Pal p = pals.get(idx);
            int cx = gx + (i % COLS) * CS, cy = gy + (i / COLS) * CS;
            boolean sel = p.id().equals(selA) || p.id().equals(selB);
            boolean compatible = lockType == null || lockType.equals(p.type());
            boolean usable = p.ok() && compatible;
            boolean hover = mx >= cx && mx < cx + CS - 2 && my >= cy && my < cy + CS - 2;
            g.fill(cx, cy, cx + CS - 2, cy + CS - 2, sel ? CELL_SEL : hover && usable ? CELL_HI : CELL);
            if (sel) border(g, cx, cy, CS - 2, CS - 2, PINK);
            g.renderItem(p.icon(), cx + 6, cy + 6);
            if (!usable && !sel) g.fill(cx, cy, cx + CS - 2, cy + CS - 2, 0xA0101520);
            if (p.id().equals(selA)) badge(g, cx + 1, cy + 1, "1");
            if (p.id().equals(selB)) badge(g, cx + 1, cy + 1, "2");
            if (!p.traits().isEmpty()) {
                int dx = cx + CS - 6;
                for (int t = 0; t < Math.min(3, p.traits().size()); t++) {
                    g.fill(dx, cy + 2 + t * 4, dx + 3, cy + 5 + t * 4, p.traits().get(t).color());
                }
            }
            if (hover) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                tip.add(Component.literal(p.name() + "  Lv " + p.level()).getVisualOrderText());
                if (!p.name().equals(p.typeName())) tip.add(Component.literal(p.typeName()).withColor(0x8A94A3).getVisualOrderText());
                if (p.traits().isEmpty()) tip.add(Component.literal("특성 없음").withColor(0x6A7380).getVisualOrderText());
                for (Trait t : p.traits())
                    tip.add(Component.literal("◆ " + t.name() + "  ").withColor(t.color() & 0xFFFFFF)
                            .append(Component.literal(t.effects()).withColor(0x8A94A3)).getVisualOrderText());
                if (!p.ok()) tip.add(Component.literal(p.why()).withColor(0xFF7A6B).getVisualOrderText());
                else if (!compatible) tip.add(Component.literal("다른 종류라 교배할 수 없어요").withColor(0xFF7A6B).getVisualOrderText());
                tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
            }
            hits.add(new Hit(cx, cy, CS - 2, CS - 2, () -> {
                if (p.id().equals(selA)) selA = null;
                else if (p.id().equals(selB)) selB = null;
                else if (!usable) return;
                else if (selA == null) selA = p.id();
                else if (selB == null) selB = p.id();
                else selB = p.id();
            }));
        }
        if (maxScroll > 0) {
            int bh = Math.max(12, gh * ROWS / ((pals.size() + COLS - 1) / COLS));
            int by = gy + (gh - bh) * scroll / maxScroll;
            g.fill(gx + gw + 3, by, gx + gw + 5, by + bh, 0xFF55607A);
        }

        // 오른쪽: 부모 카드
        int rx = gx + gw + 12, rw = x + W - 8 - rx, ry = y + 28;
        int cw = (rw - 30) / 2, ch = 104;
        card(g, rx, ry, cw, ch, a, "첫 번째 펠", mx, my, () -> selA = null);
        card(g, rx + cw + 30, ry, cw, ch, b, "두 번째 펠", mx, my, () -> selB = null);
        float beat = (float) (1 + 0.15 * Math.sin(System.currentTimeMillis() / 180.0));
        int hx = rx + cw + 15, hy = ry + ch / 2;
        boolean both = a != null && b != null;
        g.pose().pushMatrix();
        g.pose().translate(hx, hy);
        g.pose().scale(both ? 2.2f * beat : 1.6f, both ? 2.2f * beat : 1.6f);
        heart(g, -4, -3, both ? PINK : 0xFF4A4F5C, 1);
        g.pose().popMatrix();

        // 물려받기 미리보기
        int py = ry + ch + 8, ph = H - (py - y) - 30;
        g.fill(rx, py, rx + rw, py + ph, PANEL);
        border(g, rx, py, rw, ph, LINE);
        g.drawString(font, "새끼가 물려받을 특성", rx + 6, py + 5, TEXT, false);
        small(g, "하나씩 " + inheritPct + "% · 돌연변이 " + mutationPct + "% · 최대 " + maxTraits + "개", rx + rw - 6 - (int) (font.width("하나씩 " + inheritPct + "% · 돌연변이 " + mutationPct + "% · 최대 " + maxTraits + "개") * 0.5f), py + 7, GRAY);
        Map<String, Trait> pool = new LinkedHashMap<>();
        if (a != null) for (Trait t : a.traits()) pool.put(t.name(), t);
        if (b != null) for (Trait t : b.traits()) pool.put(t.name(), t);
        int tx = rx + 6, ty = py + 18;
        if (pool.isEmpty()) small(g, a == null || b == null ? "펠 두 마리를 고르면 보여요" : "부모에게 특성이 없어요 (돌연변이만 기대!)", tx, ty + 2, GRAY);
        for (Trait t : pool.values()) {
            String label = t.name() + " " + inheritPct + "%";
            int w = font.width(label) + 10;
            if (tx + w > rx + rw - 6) {
                tx = rx + 6;
                ty += 14;
            }
            if (ty > py + ph - 14) break;
            g.fill(tx, ty, tx + w, ty + 12, 0xFF141A24);
            border(g, tx, ty, w, 12, t.color());
            g.drawString(font, label, tx + 5, ty + 2, t.color(), false);
            tx += w + 4;
        }

        // 시작 버튼
        int bx = rx, by = y + H - 26, bw = rw;
        boolean ok = both && feed >= feedNeed;
        String timeText = "";
        if (both) {
            long mins = Math.max(1, Math.round(a.minutes() * (a.mul() + b.mul()) / 2.0));
            timeText = mins >= 60 ? (mins / 60) + "시간 " + (mins % 60 > 0 ? mins % 60 + "분" : "") : mins + "분";
        }
        String label = !both ? "펠 두 마리를 골라요" : feed < feedNeed ? "펠먹이가 " + feedNeed + "개 필요해요" : "♥ 교배 시작  ·  " + timeText.trim();
        String sa = selA, sb = selB;
        button(g, bx, by, bw, 18, label, ok ? PINK : 0xFF6A7380, mx, my, ok ? () -> send("br_start|" + sa + "|" + sb) : null);
        small(g, "부모는 " + cooldownH + "시간 쉬어요 · 알은 들고 우클릭해서 부화", bx, by - 7, GRAY);
    }

    private void card(GuiGraphics g, int x, int y, int w, int h, Pal p, String empty, int mx, int my, Runnable clear) {
        g.fill(x, y, x + w, y + h, PANEL);
        border(g, x, y, w, h, p == null ? LINE : PINK);
        if (p == null) {
            int cx = x + w / 2;
            g.fill(cx - 16, y + 18, cx + 16, y + 50, SLOT);
            border(g, cx - 16, y + 18, 32, 32, LINE);
            centered(g, "?", cx, y + 30, 0xFF4A4F5C);
            centered(g, empty, cx, y + 60, GRAY);
            small(g, "왼쪽에서 골라요", cx - (int) (font.width("왼쪽에서 골라요") * 0.25f), y + 74, 0xFF6A7380);
            return;
        }
        int cx = x + w / 2;
        float t = (System.currentTimeMillis() % 3000) / 3000f;
        float bob = (float) Math.sin(t * Math.PI * 2) * 1.5f;
        g.fill(cx - 18, y + 6, cx + 18, y + 42, SLOT);
        border(g, cx - 18, y + 6, 36, 36, LINE);
        g.pose().pushMatrix();
        g.pose().translate(cx - 16, y + 8 + bob);
        g.pose().scale(2f, 2f);
        g.renderItem(p.icon(), 0, 0);
        g.pose().popMatrix();
        centered(g, clip(p.name(), w - 6), cx, y + 46, TEXT);
        small(g, "Lv " + p.level(), cx - (int) (font.width("Lv " + p.level()) * 0.25f), y + 57, GRAY);
        int ty = y + 64;
        if (p.traits().isEmpty()) small(g, "특성 없음", cx - (int) (font.width("특성 없음") * 0.25f), ty + 2, 0xFF6A7380);
        for (Trait tr : p.traits()) {
            String s = "◆ " + tr.name();
            centered(g, clip(s, w - 6), cx, ty, tr.color());
            ty += 10;
            if (ty > y + h - 10) break;
        }
        hits.add(new Hit(x, y, w, h, clear));
        if (mx >= x && mx < x + w && my >= y && my < y + h) small(g, "클릭: 빼기", x + 3, y + h - 7, GRAY);
    }

    private void renderRun(GuiGraphics g, int x, int y, int mx, int my) {
        long left = Math.max(0, remain - (System.currentTimeMillis() - receivedAt));
        if (left <= 0 && !serverDone && !refreshSent) {
            refreshSent = true;
            send("br_refresh");
        }
        boolean done = left <= 0 && serverDone;
        int cx = x + W / 2;
        g.fill(x + 8, y + 28, x + W - 8, y + H - 8, PANEL);
        border(g, x + 8, y + 28, W - 16, H - 36, LINE);
        // 부모 이름
        String pair = parentA + "  ♥  " + parentB;
        centered(g, pair, cx, y + 36, PINK);
        small(g, runName + " · 시작한 사람 " + runStarter, cx - (int) (font.width(runName + " · 시작한 사람 " + runStarter) * 0.25f), y + 48, GRAY);
        // 알 (흔들흔들)
        double tsec = System.currentTimeMillis() / 1000.0;
        float wobble = done ? (float) Math.sin(tsec * 14) * 0.25f : (float) Math.sin(tsec * 2.2) * 0.08f;
        float jump = done ? (float) Math.abs(Math.sin(tsec * 4)) * -4f : 0;
        int ex = cx, ey = y + 102;
        g.fill(ex - 34, ey + 30, ex + 34, ey + 34, 0x40000000);
        g.pose().pushMatrix();
        g.pose().translate(ex, ey + jump);
        g.pose().rotate(wobble);
        g.pose().scale(4f, 4f);
        g.renderItem(new ItemStack(Items.SNIFFER_EGG), -8, -8);
        g.pose().popMatrix();
        // 작은 하트들
        for (int i = 0; i < 4; i++) {
            double ph = (tsec * 0.6 + i * 0.25) % 1.0;
            int hx = ex - 40 + i * 26, hy = (int) (ey + 10 - ph * 40);
            int alpha = (int) ((1 - ph) * 200);
            heart(g, hx, hy, (alpha << 24) | 0xFF8FB8, 1);
        }
        // 진행 막대
        int bw = 260, bx = cx - bw / 2, by = ey + 44;
        float pct = done ? 1f : Math.max(0, Math.min(1, 1 - left / (float) total));
        g.fill(bx, by, bx + bw, by + 10, SLOT);
        border(g, bx - 1, by - 1, bw + 2, 12, LINE);
        g.fill(bx, by, bx + Math.round(bw * pct), by + 10, done ? GOLD : PINK);
        String state = done ? "알이 나왔어요!" : "알이 생기는 중 " + Math.round(pct * 100) + "%  ·  " + fmt(left) + " 남음";
        centered(g, state, cx, by + 16, done ? GOLD : TEXT);
        if (done) {
            int ty = by + 32;
            if (eggTraits.isEmpty()) centered(g, "특성 없는 알이에요", cx, ty, GRAY);
            else {
                int total = 0;
                for (Trait t : eggTraits) total += font.width("◆ " + t.name()) + 14;
                int tx = cx - total / 2;
                for (Trait t : eggTraits) {
                    String s = "◆ " + t.name();
                    int w = font.width(s) + 10;
                    g.fill(tx, ty, tx + w, ty + 13, 0xFF141A24);
                    border(g, tx, ty, w, 13, t.color());
                    g.drawString(font, s, tx + 5, ty + 3, t.color(), false);
                    if (mx >= tx && mx < tx + w && my >= ty && my < ty + 13) {
                        Trait tt = t;
                        tips.add(() -> g.setTooltipForNextFrame(font, Component.literal(tt.effects()), mx, my));
                    }
                    tx += w + 4;
                }
            }
            if (mine) button(g, cx - 80, y + H - 30, 160, 18, "알 받기", GOLD, mx, my, () -> send("br_collect"));
            else centered(g, "교배를 시작한 사람만 알을 받을 수 있어요", cx, y + H - 26, GRAY);
        } else {
            centered(g, "알은 교배장을 다시 열어서 받아요", cx, y + H - 26, GRAY);
        }
    }

    private static String fmt(long ms) {
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return h > 0 ? h + "시간 " + m + "분" : m > 0 ? m + "분 " + sec + "초" : sec + "초";
    }

    // ------------------------------------------------------------------ 조각

    private void badge(GuiGraphics g, int x, int y, String s) {
        g.fill(x, y, x + 8, y + 9, PINK);
        g.drawString(font, s, x + 2, y + 1, 0xFF1A1020, false);
    }

    /** 작은 하트 (7x6) */
    private static void heart(GuiGraphics g, int x, int y, int c, int s) {
        g.fill(x + 1, y, x + 3, y + 1, c);
        g.fill(x + 4, y, x + 6, y + 1, c);
        g.fill(x, y + 1, x + 7, y + 3, c);
        g.fill(x + 1, y + 3, x + 6, y + 4, c);
        g.fill(x + 2, y + 4, x + 5, y + 5, c);
        g.fill(x + 3, y + 5, x + 4, y + 6, c);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int mx, int my, Runnable r) {
        boolean hover = r != null && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF3A2A3E : 0xFF161D28);
        border(g, x, y, w, h, hover ? PINK : LINE);
        String s = clip(label, w - 4);
        g.drawString(font, s, x + w / 2 - font.width(s) / 2, y + (h - 8) / 2, color, false);
        if (r != null) hits.add(new Hit(x, y, w, h, r));
    }

    private void centered(GuiGraphics g, String s, int cx, int y, int color) {
        g.drawString(font, s, cx - font.width(s) / 2, y, color, false);
    }

    private void small(GuiGraphics g, String s, int x, int y, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f, 0.5f);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private String clip(String s, int w) {
        if (s == null) return "";
        if (font.width(s) <= w) return s;
        while (!s.isEmpty() && font.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static void border(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y, x + 1, y + h, c);
        g.fill(x + w - 1, y, x + w, y + h, c);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        for (Hit h : new ArrayList<>(hits)) {
            if (h.in(mx, my)) {
                h.action().run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (!running) scroll += sy > 0 ? -1 : 1;
        return true;
    }
}
