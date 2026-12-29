package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 도구 스킨 (CH-Play)
 *  서버: ts|열기|도구들|스킨들 (도구: ref¤종류¤이름¤spec¤바른스킨id · 스킨: id¤종류¤이름¤등급¤spec) · ts_msg|글
 *  클라: ts_apply|ref|skin · ts_reset|ref · ts_close
 *  왼쪽 내 도구 고르기 → 가운데 스킨 고르기(두 번 누르면 바로 바르기) → 오른쪽 바르기 / 원래 모습으로
 */
public final class ToolSkinScreen extends Screen {

    private static final int BG = 0xF0141A24;
    private static final int PANEL = 0xFF1A212C;
    private static final int ROW = 0xFF1C2431;
    private static final int ROW_HI = 0xFF263246;
    private static final int ROW_SEL = 0xFF2C3A52;
    private static final int LINE = 0xFF34404F;
    private static final int HEAD = 0xFF222C3B;
    private static final int SLOT = 0xFF10151E;
    private static final int TEXT = 0xFFE8ECF2;
    private static final int GRAY = 0xFF8A94A3;
    private static final int DIM = 0xFF555D6A;
    private static final int ACCENT = 0xFFE3B567;
    private static final int GREEN = 0xFF7BD88F;
    private static final int[] GC = {0xFFE8ECF2, 0xFF6EC6FF, 0xFFF2C14E};
    private static final int[] GBG = {0xFF2A313D, 0xFF1D3550, 0xFF4A3A14};
    private static final String[] GN = {"일반", "희귀", "전설"};
    private static final String L = "¦", F = "¤";
    private static final int W = 470, H = 262;
    private static final int COLS = 7, ROWS = 5, CS = 30;

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private record Tool(String ref, String kind, String name, ItemStack stack, String skin) {}

    private record Skin(String id, String kind, String name, int grade, ItemStack stack) {}

    private final List<Tool> tools = new ArrayList<>();
    private final List<Skin> skins = new ArrayList<>();
    private String selTool, selSkin, filter = "전체";
    private int toolScroll, skinPage;
    private String toast = "";
    private long toastAt;
    private String lastClickSkin;
    private long lastClickAt;

    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();

    private ToolSkinScreen() {
        super(Component.literal("도구 스킨"));
    }

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    private static ToolSkinScreen current() {
        return Minecraft.getInstance().screen instanceof ToolSkinScreen s ? s : null;
    }

    public static void handle(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        switch (p[0]) {
            case "ts" -> {
                ToolSkinScreen s = current();
                if (s == null && !get(p, 1).equals("1")) return;
                if (s == null) s = new ToolSkinScreen();
                s.read(p);
                if (mc.screen != s) mc.setScreen(s);
            }
            case "ts_msg" -> {
                ToolSkinScreen s = current();
                if (s != null) {
                    s.toast = strip(get(p, 1));
                    s.toastAt = System.currentTimeMillis();
                }
            }
            default -> { }
        }
    }

    private void read(String[] p) {
        tools.clear();
        skins.clear();
        String tb = get(p, 2), sb = get(p, 3);
        if (!tb.isEmpty()) for (String r : tb.split(L, -1)) {
            String[] f = r.split(F, -1);
            if (f.length < 5) continue;
            try { tools.add(new Tool(f[0], f[1], strip(f[2]), ClientState.itemOf(f[3]).copy(), f[4])); } catch (RuntimeException ignored) { }
        }
        if (!sb.isEmpty()) for (String r : sb.split(L, -1)) {
            String[] f = r.split(F, -1);
            if (f.length < 5) continue;
            int g;
            try { g = Math.max(0, Math.min(2, Integer.parseInt(f[3]))); } catch (RuntimeException e) { g = 0; }
            try { skins.add(new Skin(f[0], f[1], strip(f[2]), g, ClientState.itemOf(f[4]).copy())); } catch (RuntimeException ignored) { }
        }
        if (tool(selTool) == null) selTool = tools.isEmpty() ? null : tools.get(0).ref();
        if (skin(selSkin) == null) selSkin = null;
    }

    private Tool tool(String ref) {
        if (ref == null) return null;
        for (Tool t : tools) if (t.ref().equals(ref)) return t;
        return null;
    }

    private Skin skin(String id) {
        if (id == null) return null;
        for (Skin s : skins) if (s.id().equals(id)) return s;
        return null;
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    @Override
    public void onClose() {
        send("ts_close");
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private List<Skin> filtered() {
        List<Skin> l = new ArrayList<>();
        for (Skin s : skins) if (filter.equals("전체") || s.kind().equals(filter)) l.add(s);
        return l;
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        tips.clear();
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x88000000);
        g.fill(x, y, x + W, y + H, BG);
        border(g, x, y, W, H, LINE);
        g.fill(x + 6, y + 6, x + W - 6, y + 22, HEAD);
        border(g, x + 6, y + 6, W - 12, 16, LINE);
        brush(g, x + 11, y + 9);
        g.drawString(font, "도구 스킨", x + 24, y + 10, TEXT, true);
        String cnt = "보유 스킨 " + skins.size() + "종";
        g.drawString(font, cnt, x + W - 12 - font.width(cnt), y + 10, GRAY, true);

        Tool st = tool(selTool);

        // ── 왼쪽: 내 도구
        int lx = x + 8, ly = y + 28, lw = 128, rowH = 24, vis = 9;
        g.drawString(font, "내 도구", lx + 2, ly, GRAY, false);
        int listY = ly + 11;
        g.fill(lx, listY, lx + lw, listY + rowH * vis + 2, PANEL);
        border(g, lx, listY, lw, rowH * vis + 2, LINE);
        toolScroll = Math.max(0, Math.min(toolScroll, Math.max(0, tools.size() - vis)));
        if (tools.isEmpty()) {
            centeredSmall(g, "스킨을 바를 수 있는 도구가", lx + lw / 2, listY + 90, GRAY);
            centeredSmall(g, "인벤토리에 없어요", lx + lw / 2, listY + 98, GRAY);
        }
        for (int i = 0; i < vis && toolScroll + i < tools.size(); i++) {
            Tool t = tools.get(toolScroll + i);
            int ry = listY + 1 + i * rowH;
            boolean on = t.ref().equals(selTool);
            boolean hover = mx >= lx + 1 && mx < lx + lw - 1 && my >= ry && my < ry + rowH - 1;
            g.fill(lx + 1, ry, lx + lw - 1, ry + rowH - 1, on ? ROW_SEL : hover ? ROW_HI : ROW);
            if (on) g.fill(lx + 1, ry, lx + 3, ry + rowH - 1, ACCENT);
            g.renderItem(t.stack(), lx + 6, ry + 3);
            g.drawString(font, clip(t.name(), lw - 34), lx + 26, ry + 3, TEXT, false);
            String sub = t.kind() + (t.ref().equals("eq") ? " · 장착 무기" : "");
            Skin cur = skin(t.skin());
            if (cur != null) sub += " · " + cur.name();
            small(g, clipSmall(sub, (lw - 30) * 2), lx + 26, ry + 14, cur != null ? GREEN : GRAY);
            String ref = t.ref();
            hits.add(new Hit(lx + 1, ry, lw - 2, rowH - 1, () -> {
                selTool = ref;
                Skin ss = skin(selSkin);
                if (ss != null && !ss.kind().equals(t.kind())) selSkin = null;
            }));
        }

        // ── 가운데: 종류 필터 + 스킨 격자
        int cx = lx + lw + 8, cy = y + 28;
        Set<String> kinds = new LinkedHashSet<>();
        kinds.add("전체");
        for (Skin s : skins) kinds.add(s.kind());
        int fx = cx;
        for (String k : kinds) {
            int w = font.width(k) + 10;
            if (fx + w > cx + COLS * CS) break;
            boolean on = k.equals(filter);
            boolean hover = mx >= fx && mx < fx + w && my >= cy && my < cy + 13;
            g.fill(fx, cy, fx + w, cy + 13, on ? ROW_SEL : hover ? ROW_HI : ROW);
            border(g, fx, cy, w, 13, on ? ACCENT : LINE);
            g.drawString(font, k, fx + 5, cy + 3, on ? TEXT : GRAY, false);
            String kk = k;
            hits.add(new Hit(fx, cy, w, 13, () -> {
                filter = kk;
                skinPage = 0;
            }));
            fx += w + 3;
        }
        int gx = cx, gy = cy + 18, gw = COLS * CS, gh = ROWS * CS;
        g.fill(gx - 2, gy - 2, gx + gw + 2, gy + gh + 2, PANEL);
        border(g, gx - 2, gy - 2, gw + 4, gh + 4, LINE);
        List<Skin> fl = filtered();
        int per = COLS * ROWS, pages = Math.max(1, (fl.size() + per - 1) / per);
        skinPage = Math.max(0, Math.min(skinPage, pages - 1));
        if (skins.isEmpty()) {
            centered(g, "가진 도구 스킨이 없어요", gx + gw / 2, gy + gh / 2 - 10, GRAY);
            centeredSmall(g, "치장 상점의 도구 스킨 박스에서 뽑아 보세요 (/치장상점)", gx + gw / 2, gy + gh / 2 + 4, GRAY);
        }
        for (int i = 0; i < per && skinPage * per + i < fl.size(); i++) {
            Skin s = fl.get(skinPage * per + i);
            int sx = gx + (i % COLS) * CS, sy = gy + (i / COLS) * CS;
            boolean fit = st == null || st.kind().equals(s.kind());
            boolean on = s.id().equals(selSkin);
            boolean hover = mx >= sx && mx < sx + CS - 2 && my >= sy && my < sy + CS - 2;
            g.fill(sx, sy, sx + CS - 2, sy + CS - 2, hover ? ROW_HI : GBG[s.grade()]);
            border(g, sx, sy, CS - 2, CS - 2, on ? 0xFFFFFFFF : GC[s.grade()]);
            g.renderItem(s.stack(), sx + 6, sy + 6);
            if (!fit) g.fill(sx + 1, sy + 1, sx + CS - 3, sy + CS - 3, 0x99000000);
            if (st != null && s.id().equals(st.skin())) check(g, sx + CS - 9, sy + 1);
            if (hover) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                tip.add(Component.literal(s.name()).withColor(GC[s.grade()] & 0xFFFFFF).getVisualOrderText());
                tip.add(Component.literal("[" + GN[s.grade()] + "] " + s.kind() + " 스킨").withColor(0x8A94A3).getVisualOrderText());
                if (!fit) tip.add(Component.literal(s.kind() + "에만 바를 수 있어요").withColor(0xFF7A6B).getVisualOrderText());
                else tip.add(Component.literal("두 번 누르면 바로 발라요").withColor(0xF2C14E).getVisualOrderText());
                tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
            }
            hits.add(new Hit(sx, sy, CS - 2, CS - 2, () -> clickSkin(s)));
        }
        int py = gy + gh + 6;
        button(g, gx, py, 50, 14, "◀", skinPage > 0 ? TEXT : DIM, mx, my, skinPage > 0 ? () -> skinPage-- : null);
        centered(g, (skinPage + 1) + " / " + pages, gx + gw / 2, py + 3, GRAY);
        int pg = pages;
        button(g, gx + gw - 50, py, 50, 14, "▶", skinPage < pages - 1 ? TEXT : DIM, mx, my, skinPage < pg - 1 ? () -> skinPage++ : null);

        // ── 오른쪽: 미리보기 + 바르기
        int rx = gx + gw + 10, ry = y + 28, rw = x + W - 8 - rx, rh = H - 36;
        g.fill(rx, ry, rx + rw, ry + rh, PANEL);
        border(g, rx, ry, rw, rh, LINE);
        Skin ss = skin(selSkin);
        int bx = rx + rw / 2 - 30, by = ry + 8;
        g.fill(bx, by, bx + 60, by + 60, SLOT);
        border(g, bx, by, 60, 60, ss != null ? GC[ss.grade()] : LINE);
        ItemStack show = ss != null ? ss.stack() : st != null ? st.stack() : null;
        if (show != null) {
            float bob = (float) Math.sin((System.currentTimeMillis() % 4000) / 4000.0 * Math.PI * 2) * 1.5f;
            g.pose().pushMatrix();
            g.pose().translate(bx + 6, by + 6 + bob);
            g.pose().scale(3f, 3f);
            g.renderItem(show, 0, 0);
            g.pose().popMatrix();
        }
        int ty = by + 66;
        if (ss != null) {
            for (FormattedCharSequence seq : font.split(Component.literal(ss.name()), rw - 8)) {
                g.drawString(font, seq, rx + rw / 2 - font.width(seq) / 2, ty, GC[ss.grade()], true);
                ty += 10;
            }
            centeredSmall(g, "[" + GN[ss.grade()] + "] " + ss.kind() + " 스킨", rx + rw / 2, ty + 1, GRAY);
            ty += 10;
        } else {
            centeredSmall(g, "스킨을 골라요", rx + rw / 2, ty + 2, GRAY);
            ty += 10;
        }
        ty += 6;
        if (st != null) {
            centeredSmall(g, "바를 도구", rx + rw / 2, ty, GRAY);
            ty += 7;
            g.renderItem(st.stack(), rx + 6, ty);
            g.drawString(font, clip(st.name(), rw - 30), rx + 26, ty + 4, TEXT, false);
            ty += 20;
        }
        boolean can = st != null && ss != null && ss.kind().equals(st.kind()) && !ss.id().equals(st.skin());
        String applyLabel = st != null && ss != null && ss.id().equals(st.skin()) ? "✔ 발라져 있어요" : "바르기";
        String tref = st == null ? "" : st.ref(), sid = ss == null ? "" : ss.id();
        button(g, rx + 6, ry + rh - 40, rw - 12, 15, applyLabel, can ? GREEN : DIM, mx, my, can ? () -> send("ts_apply|" + tref + "|" + sid) : null);
        boolean canReset = st != null && st.skin() != null && !st.skin().isEmpty();
        button(g, rx + 6, ry + rh - 21, rw - 12, 15, "원래 모습으로", canReset ? TEXT : DIM, mx, my, canReset ? () -> send("ts_reset|" + tref) : null);

        if (!toast.isEmpty() && System.currentTimeMillis() - toastAt < 2500) {
            int tw = font.width(toast) + 16;
            int tx = x + (W - tw) / 2, tty = y + H - 26;
            g.fill(tx, tty, tx + tw, tty + 16, 0xF0201820);
            border(g, tx, tty, tw, 16, ACCENT);
            g.drawString(font, toast, tx + 8, tty + 4, TEXT, true);
        }
        for (Runnable r : tips) r.run();
    }

    /** 스킨 누르기: 고르기, 맞는 도구 자동 선택, 두 번 누르면 바로 바르기 */
    private void clickSkin(Skin s) {
        Tool st = tool(selTool);
        if (st == null || !st.kind().equals(s.kind())) {
            for (Tool t : tools) if (t.kind().equals(s.kind())) {
                selTool = t.ref();
                st = t;
                break;
            }
        }
        long now = System.currentTimeMillis();
        boolean dbl = s.id().equals(lastClickSkin) && now - lastClickAt < 400;
        lastClickSkin = s.id();
        lastClickAt = now;
        selSkin = s.id();
        if (st == null || !st.kind().equals(s.kind())) {
            toast = s.kind() + "이(가) 인벤토리에 없어요";
            toastAt = now;
            return;
        }
        if (dbl && !s.id().equals(st.skin())) send("ts_apply|" + st.ref() + "|" + s.id());
    }

    // ------------------------------------------------------------------ 도구

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int mx, int my, Runnable r) {
        boolean hover = r != null && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF2E3B50 : 0xFF161D28);
        border(g, x, y, w, h, hover ? ACCENT : LINE);
        String s = clip(label, w - 4);
        g.drawString(font, s, x + w / 2 - font.width(s) / 2, y + (h - 8) / 2, color, false);
        if (r != null) hits.add(new Hit(x, y, w, h, r));
    }

    /** 작은 붓 (10x10) */
    private static void brush(GuiGraphics g, int x, int y) {
        g.fill(x + 6, y, x + 9, y + 3, 0xFFE3B567);
        g.fill(x + 4, y + 3, x + 7, y + 6, 0xFF9A7B4F);
        g.fill(x + 1, y + 6, x + 5, y + 10, 0xFF6EC6FF);
    }

    private static void check(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 8, y + 8, 0xFF2E7D3E);
        g.fill(x + 1, y + 4, x + 2, y + 5, 0xFFFFFFFF);
        g.fill(x + 2, y + 5, x + 3, y + 6, 0xFFFFFFFF);
        g.fill(x + 3, y + 4, x + 4, y + 5, 0xFFFFFFFF);
        g.fill(x + 4, y + 3, x + 5, y + 4, 0xFFFFFFFF);
        g.fill(x + 5, y + 2, x + 6, y + 3, 0xFFFFFFFF);
    }

    private void centered(GuiGraphics g, String s, int cx, int y, int color) {
        g.drawString(font, s, cx - font.width(s) / 2, y, color, false);
    }

    private void centeredSmall(GuiGraphics g, String s, int cx, int y, int color) {
        small(g, s, cx - font.width(s) / 4, y, color);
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

    private String clipSmall(String s, int w) {
        return clip(s, w);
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
        int x = (width - W) / 2;
        if (mx < x + 8 + 128) toolScroll += sy > 0 ? -1 : 1;
        else skinPage += sy > 0 ? -1 : 1;
        return true;
    }
}
