package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 경매장 (CH-Play)
 *  서버: ah|열기|골드|내 등록 수|최대|수수료% · ah_list|분류|정렬|쪽|쪽수|검색어|행... · ah_mine|행... · ah_msg|글
 *        행: id¤이름¤가격¤판매자¤spec¤남은 분¤내것
 *  클라: ah_list|분류|정렬|쪽|검색어 · ah_buy|id|가격 · ah_cancel|id · ah_mine · ah_sell|슬롯|가격|재료|개수 · ah_close
 */
public final class AuctionScreen extends Screen {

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
    private static final int RED = 0xFFFF7A6B;
    private static final String L = "¦", F = "¤";
    private static final String[] CATS = {"전체", "장비", "펠", "재료", "블록", "기타"};
    private static final String[] SORTS = {"최신순", "싼 순", "비싼 순"};
    private static final String[] TABS = {"사기", "내 물건", "올리기"};
    private static final int W = 480, H = 272;
    private static final int COLS = 8, ROWS = 4, CS = 30;

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private record Row(long id, String name, long price, String seller, ItemStack stack, long minutes, boolean mine) {}

    private long gold;
    private int myCount, maxCount, feePct;
    private int tab;
    private String cat = "전체";
    private int sort, page, pages = 1;
    private String query = "";
    private final List<Row> rows = new ArrayList<>();
    private final List<Row> mineRows = new ArrayList<>();
    private Row sel;
    private int sellSlot = -1;
    private long confirmUntil;
    private long confirmId = -1;
    private String toast = "";
    private long toastAt;
    private EditBox search, priceBox;

    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();

    private AuctionScreen() {
        super(Component.literal("경매장"));
    }

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static long num(String s) {
        try { return Long.parseLong(s.trim()); } catch (RuntimeException e) { return 0; }
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    private static AuctionScreen current() {
        return Minecraft.getInstance().screen instanceof AuctionScreen s ? s : null;
    }

    public static void handle(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        switch (p[0]) {
            case "ah" -> {
                AuctionScreen s = current();
                if (s == null && !get(p, 1).equals("1")) return;
                if (s == null) s = new AuctionScreen();
                s.gold = num(get(p, 2));
                s.myCount = (int) num(get(p, 3));
                s.maxCount = (int) num(get(p, 4));
                s.feePct = (int) num(get(p, 5));
                if (mc.screen != s) mc.setScreen(s);
            }
            case "ah_list" -> {
                AuctionScreen s = current();
                if (s == null) return;
                if (get(p, 5).isEmpty()) s.cat = get(p, 1);
                s.sort = (int) num(get(p, 2));
                s.page = (int) num(get(p, 3));
                s.pages = Math.max(1, (int) num(get(p, 4)));
                s.rows.clear();
                s.rows.addAll(read(get(p, 6)));
                s.keepSel();
            }
            case "ah_mine" -> {
                AuctionScreen s = current();
                if (s == null) return;
                s.mineRows.clear();
                s.mineRows.addAll(read(get(p, 1)));
                s.keepSel();
            }
            case "ah_msg" -> {
                AuctionScreen s = current();
                if (s != null) {
                    s.toast = strip(get(p, 1));
                    s.toastAt = System.currentTimeMillis();
                }
            }
            default -> { }
        }
    }

    private static List<Row> read(String body) {
        List<Row> out = new ArrayList<>();
        if (body.isEmpty()) return out;
        for (String r : body.split(L, -1)) {
            String[] f = r.split(F, -1);
            if (f.length < 7) continue;
            try {
                out.add(new Row(num(f[0]), strip(f[1]), num(f[2]), f[3], ClientState.itemOf(f[4]).copy(), num(f[5]), f[6].equals("1")));
            } catch (RuntimeException ignored) { }
        }
        return out;
    }

    private void keepSel() {
        if (sel == null) return;
        Row keep = null;
        for (Row r : tab == 1 ? mineRows : rows) if (r.id() == sel.id()) keep = r;
        sel = keep;
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    private void request(String c, int s, int pg, String q) {
        send("ah_list|" + c + "|" + s + "|" + pg + "|" + q.replace("|", " "));
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        String keep = search == null ? query : search.getValue();
        search = new EditBox(font, x + 96, y + 46, 140, 14, Component.literal("검색"));
        search.setMaxLength(30);
        search.setValue(keep);
        search.setHint(Component.literal("물건 이름 검색").withColor(0x6A7380));
        search.setResponder(s -> {
            if (s.equals(query)) return;
            query = s;
            sel = null;
            request(cat, sort, 0, query);
        });
        addRenderableWidget(search);
        String pk = priceBox == null ? "" : priceBox.getValue();
        priceBox = new EditBox(font, x + W - 128, y + 150, 112, 14, Component.literal("가격"));
        priceBox.setMaxLength(10);
        priceBox.setFilter(s -> s.chars().allMatch(Character::isDigit));
        priceBox.setValue(pk);
        priceBox.setHint(Component.literal("가격 (G)").withColor(0x6A7380));
        addRenderableWidget(priceBox);
        applyTab();
    }

    private void applyTab() {
        if (search != null) search.visible = tab == 0;
        if (priceBox != null) priceBox.visible = tab == 2 && sellSlot >= 0;
    }

    @Override
    public void onClose() {
        send("ah_close");
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        tips.clear();
        applyTab();
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x88000000);
        g.fill(x, y, x + W, y + H, BG);
        border(g, x, y, W, H, LINE);

        // 제목줄
        g.fill(x + 6, y + 6, x + W - 6, y + 22, HEAD);
        border(g, x + 6, y + 6, W - 12, 16, LINE);
        hammer(g, x + 11, y + 9);
        g.drawString(font, "경매장", x + 24, y + 10, TEXT, true);
        String gs = String.format("%,d", gold);
        g.drawString(font, gs, x + W - 12 - font.width(gs), y + 10, GOLD, true);
        coin(g, x + W - 24 - font.width(gs), y + 10);

        // 탭
        int tx0 = x + 8;
        for (int i = 0; i < TABS.length; i++) {
            String label = i == 1 ? TABS[i] + " " + myCount + "/" + maxCount : TABS[i];
            int tw = font.width(label) + 16;
            boolean on = tab == i;
            boolean hover = mx >= tx0 && mx < tx0 + tw && my >= y + 26 && my < y + 41;
            g.fill(tx0, y + 26, tx0 + tw, y + 41, on ? CELL_SEL : hover ? CELL_HI : CELL);
            if (on) g.fill(tx0, y + 39, tx0 + tw, y + 41, ACCENT);
            g.drawString(font, label, tx0 + 8, y + 30, on ? TEXT : 0xFFB8C0CC, false);
            int ti = i;
            hits.add(new Hit(tx0, y + 26, tw, 15, () -> {
                tab = ti;
                sel = null;
                confirmId = -1;
                if (ti == 1) send("ah_mine");
                applyTab();
            }));
            tx0 += tw + 4;
        }

        if (tab == 0) renderBuy(g, x, y, mx, my, pt);
        else if (tab == 1) renderMine(g, x, y, mx, my);
        else renderSell(g, x, y, mx, my, pt);

        // 알림
        if (!toast.isEmpty() && System.currentTimeMillis() - toastAt < 2800) {
            int tw2 = font.width(toast) + 16;
            int tx2 = x + (W - tw2) / 2, ty2 = y + H - 24;
            g.fill(tx2, ty2, tx2 + tw2, ty2 + 16, 0xF0201820);
            border(g, tx2, ty2, tw2, 16, ACCENT);
            g.drawString(font, toast, tx2 + 8, ty2 + 4, TEXT, true);
        }
        for (Runnable r : tips) r.run();
    }

    private void renderBuy(GuiGraphics g, int x, int y, int mx, int my, float pt) {
        // 왼쪽 분류
        int tx = x + 8, ty = y + 46, tw = 80, th = 20;
        boolean searching = !query.isBlank();
        for (int i = 0; i < CATS.length; i++) {
            String c = CATS[i];
            int cy = ty + i * (th + 2);
            boolean on = !searching && c.equals(cat);
            boolean hover = mx >= tx && mx < tx + tw && my >= cy && my < cy + th;
            g.fill(tx, cy, tx + tw, cy + th, on ? CELL_SEL : hover ? CELL_HI : CELL);
            if (on) g.fill(tx, cy, tx + 2, cy + th, ACCENT);
            g.drawString(font, c, tx + 8, cy + 6, on ? TEXT : 0xFFB8C0CC, false);
            hits.add(new Hit(tx, cy, tw, th, () -> {
                cat = c;
                sel = null;
                if (!query.isEmpty()) {
                    query = "";
                    search.setValue("");
                }
                request(cat, sort, 0, "");
            }));
        }
        // 정렬
        int sx = x + 96 + 146;
        String sl = "정렬: " + SORTS[Math.max(0, Math.min(2, sort))];
        int c0s = sort;
        button(g, sx, y + 46, font.width(sl) + 14, 14, sl, TEXT, mx, my, () -> request(cat, (c0s + 1) % 3, 0, query));
        search.render(g, mx, my, pt);

        int gx = x + 96, gy = y + 64;
        grid(g, gx, gy, mx, my, rows, searching ? "찾는 물건이 없어요" : "올라온 물건이 없어요");
        // 페이지
        int gw = COLS * CS, py = gy + ROWS * CS + 8;
        String c1 = cat, q1 = query;
        int s1 = sort;
        button(g, gx, py, 56, 14, "◀ 이전", page > 0 ? TEXT : 0xFF555D6A, mx, my, page > 0 ? () -> request(c1, s1, page - 1, q1) : null);
        centered(g, (page + 1) + " / " + pages, gx + gw / 2, py + 3, GRAY);
        button(g, gx + gw - 56, py, 56, 14, "다음 ▶", page < pages - 1 ? TEXT : 0xFF555D6A, mx, my,
                page < pages - 1 ? () -> request(c1, s1, page + 1, q1) : null);

        // 오른쪽
        int rx = gx + gw + 10, ry = y + 46, rw = x + W - 8 - rx, rh = H - 54;
        panel(g, rx, ry, rw, rh);
        if (sel == null) {
            centered(g, "물건을 골라요", rx + rw / 2, ry + rh / 2 - 4, GRAY);
            return;
        }
        int ny = preview(g, rx, ry, rw, sel.stack(), sel.name());
        info(g, rx, ny, rw, sel);
        Row r = sel;
        if (r.mine()) {
            small(g, "내가 올린 물건이에요", rx + 8, ry + rh - 14, GRAY);
            return;
        }
        boolean confirming = confirmId == r.id() && System.currentTimeMillis() < confirmUntil;
        String label = confirming ? "한 번 더 눌러서 사기" : "사기  " + String.format("%,d", r.price()) + "G";
        int color = gold >= r.price() ? (confirming ? GOLD : GREEN) : RED;
        button(g, rx + 8, ry + rh - 36, rw - 16, 16, label, color, mx, my, () -> {
            if (confirmId == r.id() && System.currentTimeMillis() < confirmUntil) {
                confirmId = -1;
                send("ah_buy|" + r.id() + "|" + r.price());
            } else {
                confirmId = r.id();
                confirmUntil = System.currentTimeMillis() + 3000;
            }
        });
        small(g, "꽉 차면 우편함으로 와요", rx + 8, ry + rh - 14, GRAY);
    }

    private void renderMine(GuiGraphics g, int x, int y, int mx, int my) {
        int gx = x + 8, gy = y + 50;
        g.drawString(font, "올린 물건 " + mineRows.size() + "/" + maxCount + "  ·  팔리면 수수료 " + feePct + "% 빼고 우편으로 와요", gx, y + 46 - 2, GRAY, false);
        grid(g, gx, gy + 8, mx, my, mineRows, "올린 물건이 없어요");
        int gw = COLS * CS;
        int rx = gx + gw + 10, ry = y + 46, rw = x + W - 8 - rx, rh = H - 54;
        panel(g, rx, ry, rw, rh);
        if (sel == null) {
            centered(g, "물건을 골라요", rx + rw / 2, ry + rh / 2 - 4, GRAY);
            return;
        }
        int ny = preview(g, rx, ry, rw, sel.stack(), sel.name());
        info(g, rx, ny, rw, sel);
        Row r = sel;
        boolean confirming = confirmId == r.id() && System.currentTimeMillis() < confirmUntil;
        button(g, rx + 8, ry + rh - 36, rw - 16, 16, confirming ? "한 번 더 눌러서 내리기" : "내리기", confirming ? GOLD : RED, mx, my, () -> {
            if (confirmId == r.id() && System.currentTimeMillis() < confirmUntil) {
                confirmId = -1;
                sel = null;
                send("ah_cancel|" + r.id());
            } else {
                confirmId = r.id();
                confirmUntil = System.currentTimeMillis() + 3000;
            }
        });
        small(g, "내린 물건은 가방(꽉 차면 우편함)으로", rx + 8, ry + rh - 14, GRAY);
    }

    private void renderSell(GuiGraphics g, int x, int y, int mx, int my, float pt) {
        Minecraft mc = Minecraft.getInstance();
        int gx = x + 8, gy = y + 58;
        g.drawString(font, "올릴 아이템을 골라요 (묶음 통째로)", gx, y + 46, GRAY, false);
        // 9 x 4 인벤토리
        int cs = 26;
        for (int i = 0; i < 36; i++) {
            int slot = i < 27 ? i + 9 : i - 27; // 위 3줄 = 가방, 아래 1줄 = 핫바
            int cx = gx + (i % 9) * cs, cy = gy + (i / 9) * cs + (i >= 27 ? 6 : 0);
            ItemStack st = mc.player == null ? ItemStack.EMPTY : mc.player.getInventory().getItem(slot);
            boolean hover = mx >= cx && mx < cx + cs - 2 && my >= cy && my < cy + cs - 2;
            boolean on = sellSlot == slot;
            g.fill(cx, cy, cx + cs - 2, cy + cs - 2, on ? CELL_SEL : hover && !st.isEmpty() ? CELL_HI : SLOT);
            if (on) border(g, cx, cy, cs - 2, cs - 2, ACCENT);
            if (!st.isEmpty()) {
                g.renderItem(st, cx + (cs - 2) / 2 - 8, cy + (cs - 2) / 2 - 8);
                g.renderItemDecorations(font, st, cx + (cs - 2) / 2 - 8, cy + (cs - 2) / 2 - 8);
                if (hover) tips.add(() -> g.setTooltipForNextFrame(font, st, mx, my));
                hits.add(new Hit(cx, cy, cs - 2, cs - 2, () -> {
                    sellSlot = slot;
                    applyTab();
                }));
            }
        }
        int rx = gx + 9 * cs + 8, ry = y + 46, rw = x + W - 8 - rx, rh = H - 54;
        panel(g, rx, ry, rw, rh);
        ItemStack st = sellSlot < 0 || mc.player == null ? ItemStack.EMPTY : mc.player.getInventory().getItem(sellSlot);
        if (st.isEmpty()) {
            sellSlot = -1;
            centered(g, "왼쪽에서 골라요", rx + rw / 2, ry + rh / 2 - 4, GRAY);
            return;
        }
        int ny = preview(g, rx, ry, rw, st, st.getHoverName().getString());
        centered(g, "×" + st.getCount(), rx + rw / 2, ny, GRAY);
        // 가격칸 위치를 패널에 맞춰요
        priceBox.setX(rx + 8);
        priceBox.setY(ry + 116);
        priceBox.setWidth(rw - 16);
        priceBox.render(g, mx, my, pt);
        long price = num(priceBox.getValue());
        if (price > 0) {
            long get = Math.round(price * (1 - feePct / 100.0));
            small(g, "팔리면 받는 돈: " + String.format("%,d", get) + "G (수수료 " + feePct + "%)", rx + 8, ry + 134, GOLD);
        }
        boolean full = myCount >= maxCount;
        String label = full ? "더 못 올려요 (" + maxCount + "개)" : "올리기";
        int slot = sellSlot;
        String mat = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().toUpperCase(Locale.ROOT);
        int count = st.getCount();
        button(g, rx + 8, ry + rh - 36, rw - 16, 16, label, price > 0 && !full ? GREEN : 0xFF555D6A, mx, my,
                price > 0 && !full ? () -> {
                    send("ah_sell|" + slot + "|" + price + "|" + mat + "|" + count);
                    sellSlot = -1;
                    priceBox.setValue("");
                } : null);
        small(g, "48시간 안에 안 팔리면 우편함으로 돌아와요", rx + 8, ry + rh - 14, GRAY);
    }

    // ------------------------------------------------------------------ 조각

    private void grid(GuiGraphics g, int gx, int gy, int mx, int my, List<Row> list, String empty) {
        int gw = COLS * CS, gh = ROWS * CS;
        g.fill(gx - 2, gy - 2, gx + gw + 2, gy + gh + 2, PANEL);
        border(g, gx - 2, gy - 2, gw + 4, gh + 4, LINE);
        if (list.isEmpty()) centered(g, empty, gx + gw / 2, gy + gh / 2 - 4, GRAY);
        for (int i = 0; i < list.size() && i < COLS * ROWS; i++) {
            Row it = list.get(i);
            int cx = gx + (i % COLS) * CS, cy = gy + (i / COLS) * CS;
            boolean hover = mx >= cx && mx < cx + CS - 2 && my >= cy && my < cy + CS - 2;
            boolean on = sel != null && sel.id() == it.id();
            g.fill(cx, cy, cx + CS - 2, cy + CS - 2, on ? CELL_SEL : hover ? CELL_HI : CELL);
            if (on) border(g, cx, cy, CS - 2, CS - 2, ACCENT);
            if (it.mine()) g.fill(cx + CS - 6, cy + 1, cx + CS - 3, cy + 4, ACCENT);
            g.renderItem(it.stack(), cx + (CS - 2) / 2 - 8, cy + (CS - 2) / 2 - 8);
            g.renderItemDecorations(font, it.stack(), cx + (CS - 2) / 2 - 8, cy + (CS - 2) / 2 - 8);
            if (hover) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                tip.add(Component.literal(it.name()).getVisualOrderText());
                tip.add(Component.literal(String.format("%,d", it.price()) + "G").withColor(0xF2C14E).getVisualOrderText());
                tip.add(Component.literal(it.seller()).withColor(0x8A94A3).getVisualOrderText());
                tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
            }
            hits.add(new Hit(cx, cy, CS - 2, CS - 2, () -> {
                if (sel == null || sel.id() != it.id()) confirmId = -1;
                sel = it;
            }));
        }
    }

    private void panel(GuiGraphics g, int rx, int ry, int rw, int rh) {
        g.fill(rx, ry, rx + rw, ry + rh, PANEL);
        border(g, rx, ry, rw, rh, LINE);
    }

    /** 큰 아이템 + 이름. 다음 줄 y */
    private int preview(GuiGraphics g, int rx, int ry, int rw, ItemStack st, String name) {
        int bx = rx + rw / 2 - 26, by = ry + 8;
        g.fill(bx, by, bx + 52, by + 52, SLOT);
        border(g, bx, by, 52, 52, LINE);
        float t = (System.currentTimeMillis() % 4000) / 4000f;
        float bob = (float) Math.sin(t * Math.PI * 2) * 1.5f;
        g.pose().pushMatrix();
        g.pose().translate(bx + 6, by + 6 + bob);
        g.pose().scale(2.5f, 2.5f);
        g.renderItem(st, 0, 0);
        g.pose().popMatrix();
        int ny = by + 58;
        for (FormattedCharSequence seq : font.split(Component.literal(strip(name)), rw - 10)) {
            g.drawString(font, seq, rx + rw / 2 - font.width(seq) / 2, ny, TEXT, true);
            ny += 10;
            if (ny > by + 80) break;
        }
        return ny + 2;
    }

    private void info(GuiGraphics g, int rx, int ny, int rw, Row r) {
        centered(g, String.format("%,d", r.price()) + "G", rx + rw / 2, ny, GOLD);
        ny += 12;
        centered(g, "×" + r.stack().getCount() + "  ·  " + r.seller(), rx + rw / 2, ny, GRAY);
        ny += 11;
        long m = r.minutes();
        String left = m >= 60 ? (m / 60) + "시간 " + (m % 60) + "분 남음" : m + "분 남음";
        centered(g, left, rx + rw / 2, ny, GRAY);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int mx, int my, Runnable r) {
        boolean hover = r != null && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF2E3B50 : 0xFF161D28);
        border(g, x, y, w, h, hover ? ACCENT : LINE);
        String s = clip(label, w - 4);
        g.drawString(font, s, x + w / 2 - font.width(s) / 2, y + (h - 8) / 2, color, false);
        if (r != null) hits.add(new Hit(x, y, w, h, r));
    }

    /** 작은 망치 (10x10) */
    private static void hammer(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 7, y + 4, 0xFFC8A06A);
        g.fill(x + 1, y + 1, x + 6, y + 3, 0xFFE3C08A);
        g.fill(x + 3, y + 4, x + 5, y + 10, 0xFF8A6A40);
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
        if (tab != 0) return true;
        if (sy > 0 && page > 0) request(cat, sort, page - 1, query);
        else if (sy < 0 && page < pages - 1) request(cat, sort, page + 1, query);
        return true;
    }
}
