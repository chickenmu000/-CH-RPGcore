package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 가구 상점 (CH-Play)
 *  서버: fs|열기|골드|카테고리들 · fs_items|카테고리|쪽|쪽수|검색어|목록 · fs_gold|골드 · fs_msg|글
 *  클라: fs_cat|카테고리|쪽|검색어 · fs_buy|id|개수 · fs_close
 */
public final class FurnitureScreen extends Screen {

    private static final int BG = 0xF0141A24;
    private static final int PANEL = 0xFF1A212C;
    private static final int CELL = 0xFF1C2431;
    private static final int CELL_HI = 0xFF263246;
    private static final int CELL_SEL = 0xFF2C3A52;
    private static final int LINE = 0xFF34404F;
    private static final int HEAD = 0xFF222C3B;
    private static final int SLOT = 0xFF10151E;
    private static final int TEXT = 0xFFE8ECF2;
    private static final int GRAY = 0xFF8A94A3;
    private static final int GOLD = 0xFFF2C14E;
    private static final int ACCENT = 0xFFC8A06A;
    private static final int GREEN = 0xFF7BD88F;
    private static final String L = "¦", F = "¤";
    private static final int W = 460, H = 262;
    private static final int COLS = 8, ROWS = 4, CS = 30;

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private record Cat(String name, int count) {}

    private record Item(String id, String name, long price, ItemStack stack) {}

    private long gold;
    private final List<Cat> cats = new ArrayList<>();
    private String cat = "";
    private int page, pages = 1;
    private String query = "";
    private final List<Item> items = new ArrayList<>();
    private Item sel;
    private String toast = "";
    private long toastAt;
    private EditBox search;

    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();

    private FurnitureScreen() {
        super(Component.literal("가구 상점"));
    }

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static long num(String s) {
        try { return Long.parseLong(s.trim()); } catch (RuntimeException e) { return 0; }
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    private static FurnitureScreen current() {
        return Minecraft.getInstance().screen instanceof FurnitureScreen s ? s : null;
    }

    public static void handle(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        switch (p[0]) {
            case "fs" -> {
                FurnitureScreen s = current();
                if (s == null && !get(p, 1).equals("1")) return;
                if (s == null) s = new FurnitureScreen();
                s.gold = num(get(p, 2));
                s.cats.clear();
                for (String r : get(p, 3).split(L, -1)) {
                    String[] f = r.split(F, -1);
                    if (f.length >= 2) s.cats.add(new Cat(f[0], (int) num(f[1])));
                }
                if (s.cat.isEmpty() && !s.cats.isEmpty()) s.cat = s.cats.get(0).name();
                if (mc.screen != s) mc.setScreen(s);
            }
            case "fs_items" -> {
                FurnitureScreen s = current();
                if (s != null) s.readItems(p);
            }
            case "fs_gold" -> {
                FurnitureScreen s = current();
                if (s != null) s.gold = num(get(p, 1));
            }
            case "fs_msg" -> {
                FurnitureScreen s = current();
                if (s != null) {
                    s.toast = strip(get(p, 1));
                    s.toastAt = System.currentTimeMillis();
                }
            }
            default -> { }
        }
    }

    private void readItems(String[] p) {
        if (get(p, 4).isEmpty()) cat = get(p, 1);
        page = (int) num(get(p, 2));
        pages = Math.max(1, (int) num(get(p, 3)));
        items.clear();
        String body = get(p, 5);
        if (!body.isEmpty()) for (String r : body.split(L, -1)) {
            String[] f = r.split(F, -1);
            if (f.length < 4) continue;
            try {
                items.add(new Item(f[0], strip(f[1]), num(f[2]), ClientState.itemOf(f[3]).copy()));
            } catch (RuntimeException ignored) { }
        }
        if (sel != null) {
            Item keep = null;
            for (Item it : items) if (it.id().equals(sel.id())) keep = it;
            sel = keep;
        }
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    private void request(String c, int pg, String q) {
        send("fs_cat|" + c + "|" + pg + "|" + q.replace("|", " "));
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        String keep = search == null ? query : search.getValue();
        search = new EditBox(font, x + 96, y + 28, 150, 14, Component.literal("검색"));
        search.setMaxLength(30);
        search.setValue(keep);
        search.setHint(Component.literal("가구 이름 검색").withColor(0x6A7380));
        search.setResponder(s -> {
            if (s.equals(query)) return;
            query = s;
            sel = null;
            request(cat, 0, query);
        });
        addRenderableWidget(search);
    }

    @Override
    public void onClose() {
        send("fs_close");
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
        chair(g, x + 11, y + 9);
        g.drawString(font, "가구 상점", x + 24, y + 10, TEXT, true);
        String gs = String.format("%,d", gold);
        g.drawString(font, gs, x + W - 12 - font.width(gs), y + 10, GOLD, true);
        coin(g, x + W - 24 - font.width(gs), y + 10);

        // 왼쪽 카테고리
        int tx = x + 8, ty = y + 28, tw = 80, th = 24;
        boolean searching = !query.isBlank();
        for (int i = 0; i < cats.size(); i++) {
            Cat c = cats.get(i);
            int cy = ty + i * (th + 2);
            boolean on = !searching && c.name().equals(cat);
            boolean hover = mx >= tx && mx < tx + tw && my >= cy && my < cy + th;
            g.fill(tx, cy, tx + tw, cy + th, on ? CELL_SEL : hover ? CELL_HI : CELL);
            if (on) g.fill(tx, cy, tx + 2, cy + th, ACCENT);
            g.drawString(font, c.name(), tx + 8, cy + 5, on ? TEXT : 0xFFB8C0CC, false);
            small(g, c.count() + "종", tx + 8, cy + 16, GRAY);
            String name = c.name();
            hits.add(new Hit(tx, cy, tw, th, () -> {
                cat = name;
                sel = null;
                if (!query.isEmpty()) {
                    query = "";
                    search.setValue("");
                }
                request(cat, 0, "");
            }));
        }

        // 검색창 옆 제목
        int gx = x + 96, gy = y + 46;
        String head = searching ? "\"" + query + "\" 검색 결과" : cat;
        g.drawString(font, head, gx + 156, y + 31, GRAY, false);
        search.render(g, mx, my, pt);

        // 가구 격자
        int gw = COLS * CS, gh = ROWS * CS;
        g.fill(gx - 2, gy - 2, gx + gw + 2, gy + gh + 2, PANEL);
        border(g, gx - 2, gy - 2, gw + 4, gh + 4, LINE);
        if (items.isEmpty()) centered(g, searching ? "찾는 가구가 없어요" : "가구가 없어요", gx + gw / 2, gy + gh / 2 - 4, GRAY);
        for (int i = 0; i < items.size() && i < COLS * ROWS; i++) {
            Item it = items.get(i);
            int cx = gx + (i % COLS) * CS, cy = gy + (i / COLS) * CS;
            boolean hover = mx >= cx && mx < cx + CS - 2 && my >= cy && my < cy + CS - 2;
            boolean on = sel != null && sel.id().equals(it.id());
            g.fill(cx, cy, cx + CS - 2, cy + CS - 2, on ? CELL_SEL : hover ? CELL_HI : CELL);
            if (on) border(g, cx, cy, CS - 2, CS - 2, ACCENT);
            g.renderItem(it.stack(), cx + (CS - 2) / 2 - 8, cy + (CS - 2) / 2 - 8);
            if (hover) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                tip.add(Component.literal(it.name()).getVisualOrderText());
                tip.add(Component.literal(String.format("%,d", it.price()) + "원").withColor(0xF2C14E).getVisualOrderText());
                tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
            }
            hits.add(new Hit(cx, cy, CS - 2, CS - 2, () -> sel = it));
        }

        // 페이지
        int py = gy + gh + 8;
        String c0 = cat, q0 = query;
        button(g, gx, py, 56, 14, "◀ 이전", page > 0 ? TEXT : 0xFF555D6A, mx, my, page > 0 ? () -> request(c0, page - 1, q0) : null);
        centered(g, (page + 1) + " / " + pages, gx + gw / 2, py + 3, GRAY);
        button(g, gx + gw - 56, py, 56, 14, "다음 ▶", page < pages - 1 ? TEXT : 0xFF555D6A, mx, my,
                page < pages - 1 ? () -> request(c0, page + 1, q0) : null);

        // 오른쪽 미리보기
        int rx = gx + gw + 10, ry = y + 28, rw = x + W - 8 - rx, rh = H - 36;
        g.fill(rx, ry, rx + rw, ry + rh, PANEL);
        border(g, rx, ry, rw, rh, LINE);
        if (sel == null) {
            centered(g, "가구를 골라요", rx + rw / 2, ry + rh / 2 - 4, GRAY);
        } else {
            int bx = rx + rw / 2 - 30, by = ry + 10;
            g.fill(bx, by, bx + 60, by + 60, SLOT);
            border(g, bx, by, 60, 60, LINE);
            float t = (System.currentTimeMillis() % 4000) / 4000f;
            float bob = (float) Math.sin(t * Math.PI * 2) * 1.5f;
            g.pose().pushMatrix();
            g.pose().translate(bx + 6, by + 6 + bob);
            g.pose().scale(3f, 3f);
            g.renderItem(sel.stack(), 0, 0);
            g.pose().popMatrix();
            int ny = by + 66;
            for (FormattedCharSequence seq : font.split(Component.literal(sel.name()), rw - 10)) {
                g.drawString(font, seq, rx + rw / 2 - font.width(seq) / 2, ny, TEXT, true);
                ny += 10;
                if (ny > by + 96) break;
            }
            ny += 4;
            String price = String.format("%,d", sel.price()) + "원";
            centered(g, price, rx + rw / 2, ny, GOLD);
            ny += 14;
            String id = sel.id();
            int bw = rw - 16;
            button(g, rx + 8, ry + rh - 54, bw, 15, "1개 사기", gold >= sel.price() ? GREEN : 0xFFFF7A6B, mx, my, () -> send("fs_buy|" + id + "|1"));
            String eight = "8개  " + String.format("%,d", sel.price() * 8);
            button(g, rx + 8, ry + rh - 36, bw, 15, eight, gold >= sel.price() * 8 ? TEXT : 0xFFFF7A6B, mx, my, () -> send("fs_buy|" + id + "|8"));
            small(g, "꽉 차면 우편함으로 와요", rx + 8, ry + rh - 14, GRAY);
        }

        // 알림
        if (!toast.isEmpty() && System.currentTimeMillis() - toastAt < 2500) {
            int tw2 = font.width(toast) + 16;
            int tx2 = x + (W - tw2) / 2, ty2 = y + H - 26;
            g.fill(tx2, ty2, tx2 + tw2, ty2 + 16, 0xF0201820);
            border(g, tx2, ty2, tw2, 16, ACCENT);
            g.drawString(font, toast, tx2 + 8, ty2 + 4, TEXT, true);
        }
        for (Runnable r : tips) r.run();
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

    /** 작은 의자 (10x10) */
    private static void chair(GuiGraphics g, int x, int y) {
        int c = 0xFFC8A06A, d = 0xFF8A6A40;
        g.fill(x + 1, y, x + 3, y + 10, d);
        g.fill(x + 1, y, x + 8, y + 2, c);
        g.fill(x + 1, y + 5, x + 9, y + 7, c);
        g.fill(x + 7, y + 7, x + 9, y + 10, d);
        g.fill(x + 1, y + 7, x + 3, y + 10, d);
    }

    private static void coin(GuiGraphics g, int x, int y) {
        g.fill(x + 2, y, x + 6, y + 8, 0xFFB98A1E);
        g.fill(x, y + 2, x + 8, y + 6, 0xFFB98A1E);
        g.fill(x + 2, y + 1, x + 6, y + 7, GOLD);
        g.fill(x + 1, y + 2, x + 7, y + 6, GOLD);
        g.fill(x + 3, y + 2, x + 5, y + 6, 0xFFFFE08A);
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
                if (search != null) search.setFocused(false);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy > 0 && page > 0) request(cat, page - 1, query);
        else if (sy < 0 && page < pages - 1) request(cat, page + 1, query);
        return true;
    }
}
