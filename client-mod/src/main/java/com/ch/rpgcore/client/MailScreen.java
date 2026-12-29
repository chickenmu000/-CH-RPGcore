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
import java.util.List;

/**
 * 우편함 (CH-Play)
 *  서버: mail|열기|쪽|쪽수|안읽음|전체|목록 · mail_detail|id|제목|보낸이|시간|골드|내용|물건들 · mail_msg|글
 *  클라: mail_page|쪽 · mail_view|id · mail_take|id · mail_all · mail_close
 */
public final class MailScreen extends Screen {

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
    private static final int GOLD = 0xFFF2C14E;
    private static final int ACCENT = 0xFFE3B567;
    private static final int UNREAD = 0xFFFF7A6B;
    private static final int GREEN = 0xFF7BD88F;
    private static final String L = "¦", F = "¤";
    private static final int W = 440, H = 252;

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private record Entry(String id, String title, String from, String time, boolean read, long money, int count, ItemStack icon) {}

    private record Attach(ItemStack stack, int amount, String name) {}

    private int page, pages = 1, unread, total;
    private final List<Entry> entries = new ArrayList<>();
    private String selId;
    private String dTitle = "", dFrom = "", dTime = "", dBody = "";
    private long dMoney;
    private final List<Attach> dItems = new ArrayList<>();
    private String toast = "";
    private long toastAt;

    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();

    private MailScreen() {
        super(Component.literal("우편함"));
    }

    // ------------------------------------------------------------------ 받기

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static long num(String s) {
        try { return Long.parseLong(s.trim()); } catch (RuntimeException e) { return 0; }
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    private static MailScreen current() {
        return Minecraft.getInstance().screen instanceof MailScreen s ? s : null;
    }

    public static void handle(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        switch (p[0]) {
            case "mail" -> {
                MailScreen s = current();
                if (s == null && !get(p, 1).equals("1")) return;
                if (s == null) s = new MailScreen();
                s.readList(p);
                if (mc.screen != s) mc.setScreen(s);
            }
            case "mail_detail" -> {
                MailScreen s = current();
                if (s != null) s.readDetail(p);
            }
            case "mail_msg" -> {
                MailScreen s = current();
                if (s != null) {
                    s.toast = strip(get(p, 1));
                    s.toastAt = System.currentTimeMillis();
                }
            }
            default -> { }
        }
    }

    private void readList(String[] p) {
        page = (int) num(get(p, 2));
        pages = Math.max(1, (int) num(get(p, 3)));
        unread = (int) num(get(p, 4));
        total = (int) num(get(p, 5));
        entries.clear();
        String body = get(p, 6);
        if (!body.isEmpty()) for (String r : body.split(L, -1)) {
            String[] f = r.split(F, -1);
            if (f.length < 8) continue;
            try {
                entries.add(new Entry(f[0], strip(f[1]), strip(f[2]), f[3], f[4].equals("1"), num(f[5]), (int) num(f[6]),
                        ClientState.itemOf(f[7]).copy()));
            } catch (RuntimeException ignored) { }
        }
        boolean still = false;
        for (Entry e : entries) if (e.id().equals(selId)) still = true;
        if (!still) {
            selId = null;
            dItems.clear();
        }
    }

    private void readDetail(String[] p) {
        selId = get(p, 1);
        dTitle = strip(get(p, 2));
        dFrom = strip(get(p, 3));
        dTime = get(p, 4);
        dMoney = num(get(p, 5));
        dBody = strip(get(p, 6));
        dItems.clear();
        String items = get(p, 7);
        if (!items.isEmpty()) for (String r : items.split(L, -1)) {
            String[] f = r.split(F, -1);
            if (f.length < 3) continue;
            try {
                dItems.add(new Attach(ClientState.itemOf(f[0]).copy(), (int) Math.max(1, num(f[1])), strip(f[2])));
            } catch (RuntimeException ignored) { }
        }
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    @Override
    public void onClose() {
        send("mail_close");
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

        // 제목줄
        g.fill(x + 6, y + 6, x + W - 6, y + 22, HEAD);
        border(g, x + 6, y + 6, W - 12, 16, LINE);
        envelope(g, x + 11, y + 10, unread > 0 ? ACCENT : GRAY);
        g.drawString(font, "우편함", x + 24, y + 10, TEXT, true);
        String info = (unread > 0 ? "안 읽음 " + unread + " · " : "") + "전체 " + total + "통";
        g.drawString(font, info, x + W - 12 - font.width(info), y + 10, unread > 0 ? ACCENT : GRAY, true);

        // 왼쪽 목록
        int lx = x + 8, ly = y + 28, lw = 176, rowH = 23;
        g.fill(lx, ly, lx + lw, ly + rowH * 8 + 2, PANEL);
        border(g, lx, ly, lw, rowH * 8 + 2, LINE);
        if (entries.isEmpty()) {
            centered(g, "받은 우편이 없어요", lx + lw / 2, ly + rowH * 4 - 4, GRAY, false);
        }
        for (int i = 0; i < entries.size() && i < 8; i++) {
            Entry e = entries.get(i);
            int ry = ly + 1 + i * rowH;
            boolean hover = mx >= lx + 1 && mx < lx + lw - 1 && my >= ry && my < ry + rowH - 1;
            boolean sel = e.id().equals(selId);
            g.fill(lx + 1, ry, lx + lw - 1, ry + rowH - 1, sel ? ROW_SEL : hover ? ROW_HI : ROW);
            if (sel) g.fill(lx + 1, ry, lx + 3, ry + rowH - 1, ACCENT);
            g.fill(lx + 5, ry + 2, lx + 23, ry + 20, SLOT);
            g.renderItem(e.icon(), lx + 6, ry + 3);
            int tx = lx + 27;
            String title = clip(e.title(), lw - 40);
            g.drawString(font, title, tx, ry + 3, e.read() ? TEXT : ACCENT, false);
            String sub = e.from() + " · " + e.time();
            small(g, sub, tx, ry + 14, GRAY);
            // 오른쪽: 안 읽음 점 · 내용물 수
            if (!e.read()) g.fill(lx + lw - 8, ry + 4, lx + lw - 4, ry + 8, UNREAD);
            String c = (e.money() > 0 ? "₩" : "") + (e.count() > 0 ? e.count() + "개" : "");
            if (!c.isEmpty()) small(g, c, lx + lw - 6 - font.width(c) / 2, ry + 14, GOLD);
            String id = e.id();
            hits.add(new Hit(lx + 1, ry, lw - 2, rowH - 1, () -> send("mail_view|" + id)));
        }

        // 오른쪽 내용
        int rx = lx + lw + 6, rw = x + W - 8 - rx, rh = rowH * 8 + 2;
        g.fill(rx, ly, rx + rw, ly + rh, PANEL);
        border(g, rx, ly, rw, rh, LINE);
        if (selId == null) {
            envelope(g, rx + rw / 2 - 6, ly + rh / 2 - 18, GRAY);
            centered(g, "왼쪽에서 우편을 골라요", rx + rw / 2, ly + rh / 2, GRAY, false);
        } else drawDetail(g, rx, ly, rw, rh, mx, my);

        // 아래 버튼
        int by = y + H - 22;
        button(g, x + 8, by, 60, 15, "◀ 이전", page > 0 ? TEXT : 0xFF555D6A, mx, my, page > 0 ? () -> send("mail_page|" + (page - 1)) : null);
        String pg = (page + 1) + " / " + pages;
        centered(g, pg, x + 8 + 60 + 28, by + 4, GRAY, false);
        button(g, x + 8 + 60 + 56, by, 60, 15, "다음 ▶", page < pages - 1 ? TEXT : 0xFF555D6A, mx, my,
                page < pages - 1 ? () -> send("mail_page|" + (page + 1)) : null);
        button(g, x + W - 8 - 90, by, 90, 15, "모두 받기", total > 0 ? GREEN : 0xFF555D6A, mx, my, total > 0 ? () -> send("mail_all") : null);

        // 알림
        if (!toast.isEmpty() && System.currentTimeMillis() - toastAt < 2500) {
            int tw = font.width(toast) + 16;
            int tx = x + (W - tw) / 2, ty = by - 20;
            g.fill(tx, ty, tx + tw, ty + 16, 0xF0201820);
            border(g, tx, ty, tw, 16, ACCENT);
            g.drawString(font, toast, tx + 8, ty + 4, TEXT, true);
        }
        for (Runnable t : tips) t.run();
    }

    private void drawDetail(GuiGraphics g, int rx, int ry, int rw, int rh, int mx, int my) {
        int px = rx + 8, py = ry + 7;
        g.drawString(font, clip(dTitle, rw - 16), px, py, TEXT, true);
        py += 11;
        small(g, "보낸 사람 " + dFrom + "  ·  " + dTime, px, py, GRAY);
        py += 7;
        g.fill(px, py, rx + rw - 8, py + 1, LINE);
        py += 5;
        // 내용 (줄바꿈 \n · 자동 줄넘김, 최대 4줄)
        int lines = 0;
        if (!dBody.isEmpty()) {
            for (String para : dBody.split("\\\\n")) {
                for (FormattedCharSequence seq : font.split(Component.literal(para), rw - 16)) {
                    if (lines >= 4) break;
                    g.drawString(font, seq, px, py, 0xFFD0D6DE, false);
                    py += 10;
                    lines++;
                }
            }
            py += 3;
        }
        if (dMoney > 0) {
            coin(g, px, py);
            g.drawString(font, String.format("%,d", dMoney) + "원", px + 11, py, GOLD, false);
            py += 12;
        }
        // 첨부 물건 (9칸씩, 최대 54칸)
        int cell = 18, cols = 9;
        int gx = px, gy = py;
        int rows = Math.max(1, (dItems.size() + cols - 1) / cols);
        int maxRows = Math.max(1, (ry + rh - 30 - gy) / cell);
        rows = Math.min(rows, maxRows);
        for (int i = 0; i < Math.min(dItems.size(), rows * cols); i++) {
            Attach a = dItems.get(i);
            int sx = gx + (i % cols) * cell, sy = gy + (i / cols) * cell;
            g.fill(sx, sy, sx + cell - 1, sy + cell - 1, SLOT);
            border(g, sx, sy, cell - 1, cell - 1, 0xFF262F3D);
            g.renderItem(a.stack(), sx + 1, sy + 1);
            if (a.amount() > 1) {
                String n = String.valueOf(a.amount());
                g.drawString(font, n, sx + cell - 2 - font.width(n), sy + cell - 9, TEXT, true);
            }
            if (mx >= sx && mx < sx + cell - 1 && my >= sy && my < sy + cell - 1) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                tip.add(Component.literal(a.name()).getVisualOrderText());
                tip.add(Component.literal("x" + a.amount()).withColor(0x8A94A3).getVisualOrderText());
                tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
            }
        }
        if (dItems.size() > rows * cols) small(g, "... 외 " + (dItems.size() - rows * cols) + "칸 (받으면 모두 들어와요)", gx, gy + rows * cell + 2, GRAY);
        if (dItems.isEmpty() && dMoney <= 0) small(g, "첨부된 물건이 없어요", px, py + 2, GRAY);

        String id = selId;
        button(g, rx + rw - 8 - 70, ry + rh - 22, 70, 15, "받기", GREEN, mx, my, () -> send("mail_take|" + id));
    }

    // ------------------------------------------------------------------ 도구

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int mx, int my, Runnable r) {
        boolean hover = r != null && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF2E3B50 : 0xFF161D28);
        border(g, x, y, w, h, hover ? ACCENT : LINE);
        g.drawString(font, label, x + w / 2 - font.width(label) / 2, y + (h - 8) / 2, color, false);
        if (r != null) hits.add(new Hit(x, y, w, h, r));
    }

    /** 작은 편지 봉투 (12x8) */
    private static void envelope(GuiGraphics g, int x, int y, int c) {
        g.fill(x, y, x + 12, y + 8, c);
        g.fill(x + 1, y + 1, x + 11, y + 7, 0xFF1C2431);
        // 뚜껑 V 모양
        for (int i = 0; i < 5; i++) {
            g.fill(x + 1 + i, y + 1 + i, x + 2 + i, y + 2 + i, c);
            g.fill(x + 10 - i, y + 1 + i, x + 11 - i, y + 2 + i, c);
        }
    }

    private static void coin(GuiGraphics g, int x, int y) {
        g.fill(x + 2, y, x + 6, y + 8, 0xFFB98A1E);
        g.fill(x, y + 2, x + 8, y + 6, 0xFFB98A1E);
        g.fill(x + 2, y + 1, x + 6, y + 7, GOLD);
        g.fill(x + 1, y + 2, x + 7, y + 6, GOLD);
        g.fill(x + 3, y + 2, x + 5, y + 6, 0xFFFFE08A);
    }

    private void centered(GuiGraphics g, String s, int cx, int y, int color, boolean shadow) {
        g.drawString(font, s, cx - font.width(s) / 2, y, color, shadow);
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
        if (sy > 0 && page > 0) send("mail_page|" + (page - 1));
        else if (sy < 0 && page < pages - 1) send("mail_page|" + (page + 1));
        return true;
    }
}
