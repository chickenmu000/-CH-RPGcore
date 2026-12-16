package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * 상점 (CH-Play)
 *  서버: shop|id|제목|골드|리셋까지초|시세까지초|줄들|열기 · shop_gone
 *    줄: 슬롯¤spec¤개수¤이름¤구매가¤구매제한¤구매함¤결제spec¤결제개수¤결제이름¤판매가¤원가¤일일판매제한¤오늘판매¤보유¤결제보유
 *  클라: shop_buy|슬롯|개수 · shop_sell|슬롯|개수(-1 전부) · shop_close
 */
public final class ShopScreen extends Screen {

    private static final int BG = 0xF0141A24;
    private static final int PANEL = 0xFF18202C;
    private static final int CARD = 0xFF1C2431;
    private static final int CARD_HI = 0xFF263246;
    private static final int LINE = 0xFF34404F;
    private static final int HEAD = 0xFF222C3B;
    private static final int PRICE_BG = 0xFF111721;
    private static final int GOLD = 0xFFE3B567;
    private static final int COIN = 0xFFF2C14E;
    private static final int COIN_DARK = 0xFFB98A1E;
    private static final int TEXT = 0xFFE8ECF2;
    private static final int GRAY = 0xFF8A94A3;
    private static final int GREEN = 0xFF7BD88F;
    private static final int RED = 0xFFFF7A6B;
    private static final int BLUE = 0xFF6EC6FF;
    private static final String L = "¦", F = "¤";

    private static final int W = 424, H = 240, LW = 268, ROW = 26;

    private record Hit(int x, int y, int w, int h, java.util.function.IntConsumer action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private record Row(int slot, ItemStack stack, String name, long buy, int buyLimit, int bought,
                       ItemStack cost, int costAmt, String costName, long sell, long base, int daily, int sold,
                       int have, int haveCost) {
        boolean canBuy() { return cost != null || buy > 0; }
        boolean canSell() { return sell > 0; }
    }

    private String title = "상점";
    private long gold, resetSec, rollSec, receivedAt;
    private final List<Row> rows = new ArrayList<>();
    private boolean sellTab;
    private int scroll;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();

    private ShopScreen() {
        super(Component.literal("상점"));
    }

    // ------------------------------------------------------------------ 받기

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static long lnum(String s) {
        try { return Math.round(Double.parseDouble(s)); } catch (RuntimeException e) { return 0; }
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    public static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof ShopScreen) && !get(p, 7).equals("1")) return;
        boolean fresh = !(mc.screen instanceof ShopScreen);
        ShopScreen s = mc.screen instanceof ShopScreen x ? x : new ShopScreen();
        try {
            s.title = strip(get(p, 2));
            s.gold = lnum(get(p, 3));
            s.resetSec = lnum(get(p, 4));
            s.rollSec = lnum(get(p, 5));
            s.receivedAt = System.currentTimeMillis();
            s.rows.clear();
            String body = get(p, 6);
            if (!body.isEmpty()) for (String r : body.split(L, -1)) {
                String[] f = r.split(F, -1);
                if (f.length < 16) continue;
                ItemStack st = ClientState.itemOf(f[1]).copy();
                st.setCount((int) Math.max(1, Math.min(99, lnum(f[2]))));
                String n = strip(f[3]);
                if (n.isEmpty()) n = st.getHoverName().getString();
                ItemStack cost = f[7].isEmpty() ? null : ClientState.itemOf(f[7]).copy();
                String cn = strip(f[9]);
                if (cost != null && cn.isEmpty()) cn = cost.getHoverName().getString();
                s.rows.add(new Row((int) lnum(f[0]), st, n, lnum(f[4]), (int) lnum(f[5]), (int) lnum(f[6]),
                        cost, (int) lnum(f[8]), cn, lnum(f[10]), lnum(f[11]), (int) lnum(f[12]), (int) lnum(f[13]),
                        (int) lnum(f[14]), (int) lnum(f[15])));
            }
            if (fresh) {
                // 살 게 없고 팔 것만 있으면 판매 탭으로
                boolean anyBuy = s.rows.stream().anyMatch(Row::canBuy);
                s.sellTab = !anyBuy && s.rows.stream().anyMatch(Row::canSell);
            }
        } catch (RuntimeException ignored) {
        }
        if (mc.screen != s) mc.setScreen(s);
    }

    public static void gone() {
        if (Minecraft.getInstance().screen instanceof ShopScreen) Minecraft.getInstance().setScreen(null);
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    @Override
    public void onClose() {
        send("shop_close");
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private List<Row> visible() {
        List<Row> out = new ArrayList<>();
        for (Row r : rows) if (sellTab ? r.canSell() : r.canBuy()) out.add(r);
        return out;
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        tips.clear();
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x88000000);

        // ---------------- 왼쪽: 상점
        g.fill(x, y, x + LW, y + H, BG);
        border(g, x, y, LW, H, LINE);
        // 제목 막대
        g.fill(x + 6, y + 6, x + LW - 6, y + 22, HEAD);
        border(g, x + 6, y + 6, LW - 12, 16, LINE);
        g.drawString(font, "[" + clip(title, LW - 30) + "]", x + 11, y + 10, TEXT, true);

        // 탭
        tab(g, x + 8, y + 28, 52, "구매", !sellTab, mx, my, () -> { sellTab = false; scroll = 0; });
        tab(g, x + 62, y + 28, 52, "판매", sellTab, mx, my, () -> { sellTab = true; scroll = 0; });
        long passed = (System.currentTimeMillis() - receivedAt) / 1000;
        String timer = sellTab ? "판매 제한 리셋까지 " + hms(Math.max(0, resetSec - passed))
                : "시세 변동까지 " + hms(Math.max(0, rollSec - passed));
        g.drawString(font, timer, x + LW - 10 - font.width(timer), y + 33, GRAY, false);

        // 표 머리
        int hx = x + 8, hw = LW - 16, hy = y + 46;
        g.fill(hx, hy, hx + hw, hy + 12, HEAD);
        int colLimit = hx + 150, colPrice = hx + hw - 10;
        centered(g, "아이템 이름", hx + 70, hy + 2, GRAY);
        centered(g, sellTab ? "일일 제한" : "수량 제한", colLimit, hy + 2, GRAY);
        centered(g, "가격", hx + hw - 48, hy + 2, GRAY);

        // 줄
        List<Row> list = visible();
        int top = hy + 14, per = 6;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, list.size() - per)));
        for (int i = 0; i < per && scroll + i < list.size(); i++) {
            Row r = list.get(scroll + i);
            int ry = top + i * ROW;
            drawRow(g, r, hx, ry, hw - 8, colLimit, mx, my);
        }
        if (list.isEmpty()) {
            String e = sellTab ? "이 상점에 팔 수 있는 아이템이 없어요." : "이 상점에서 살 수 있는 아이템이 없어요.";
            centered(g, e, x + LW / 2, top + 50, GRAY);
        }
        // 스크롤 막대
        int sbx = hx + hw - 5, sby = top, sbh = per * ROW - 2;
        g.fill(sbx, sby, sbx + 4, sby + sbh, 0xFF0F141C);
        if (list.size() > per) {
            int th = Math.max(12, sbh * per / list.size());
            int ty = sby + (sbh - th) * scroll / Math.max(1, list.size() - per);
            g.fill(sbx, ty, sbx + 4, ty + th, 0xFF5A6678);
        }

        // 아래: 안내 · 보유 골드
        int fy = y + H - 16;
        g.fill(x + 6, fy - 3, x + LW - 6, fy - 2, LINE);
        small(g, sellTab ? "클릭: 1개 판매 · 쉬프트/우클릭: 전부 판매" : "클릭: 1개 구매 · 쉬프트/우클릭: 10개 구매", x + 10, fy + 3, GRAY);
        String gs = won(gold);
        int gx = x + LW - 12 - font.width(gs);
        g.drawString(font, gs, gx, fy + 1, COIN, true);
        coin(g, gx - 10, fy + 1);
        small(g, "보유 골드", gx - 12 - font.width("보유 골드") / 2, fy + 3, GRAY);

        // ---------------- 오른쪽: 내 인벤토리
        int rx = x + LW + 6, rw = W - LW - 6;
        g.fill(rx, y, rx + rw, y + H, BG);
        border(g, rx, y, rw, H, LINE);
        g.drawString(font, "내 인벤토리", rx + 8, y + 9, GOLD, true);
        drawInventory(g, rx + (rw - 144) / 2, y + 26, mx, my);
        int iy = y + 26 + 4 * 16 + 14;
        small(g, sellTab ? "판매 탭: 가진 개수가 줄마다 보여요" : "구매한 아이템은 바로 인벤토리로 들어와요", rx + 8, iy, GRAY);
        small(g, "일일 판매 제한은 매일 초기화돼요", rx + 8, iy + 8, GRAY);
        small(g, "판매가는 시세에 따라 바뀌어요 (▲ 오름 · ▼ 내림)", rx + 8, iy + 16, GRAY);

        for (Runnable t : tips) t.run();
    }

    private void drawRow(GuiGraphics g, Row r, int x, int y, int w, int colLimit, int mx, int my) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + ROW - 2;
        g.fill(x, y, x + w, y + ROW - 2, hover ? CARD_HI : CARD);
        border(g, x, y, w, ROW - 2, hover ? GOLD : LINE);
        // 아이콘 칸
        g.fill(x + 3, y + 3, x + 21, y + 21, 0xFF10151E);
        g.renderItem(r.stack(), x + 4, y + 4);
        if (r.stack().getCount() > 1) g.renderItemDecorations(font, r.stack(), x + 4, y + 4);
        g.drawString(font, clip(r.name(), 104), x + 26, y + (sellTab ? 4 : 8), TEXT, true);
        if (sellTab) small(g, "보유 " + won(r.have()) + "개", x + 26, y + 15, r.have() > 0 ? GREEN : GRAY);

        // 수량 제한
        String lim;
        int lc;
        if (sellTab) {
            if (r.daily() > 0) {
                int left = Math.max(0, r.daily() - r.sold());
                lim = left + " / " + won(r.daily());
                lc = left == 0 ? RED : TEXT;
            } else { lim = "무제한"; lc = GRAY; }
        } else {
            if (r.buyLimit() > 0) {
                int left = Math.max(0, r.buyLimit() - r.bought());
                lim = left + " / " + won(r.buyLimit());
                lc = left == 0 ? RED : TEXT;
            } else { lim = "무제한"; lc = GRAY; }
        }
        centered(g, lim, colLimit, y + 8, lc);

        // 가격 칸
        int px = x + w - 92, pw = 88;
        g.fill(px, y + 4, px + pw, y + ROW - 6, PRICE_BG);
        if (sellTab) {
            String s = won(r.sell());
            int sx = px + pw - 13 - font.width(s);
            g.drawString(font, s, sx, y + 6, TEXT, true);
            coin(g, px + pw - 10, y + 6);
            String ch = r.sell() > r.base() ? "▲" + won(r.sell() - r.base()) : r.sell() < r.base() ? "▼" + won(r.base() - r.sell()) : "-";
            small(g, ch, px + 3, y + 8, r.sell() > r.base() ? RED : r.sell() < r.base() ? BLUE : GRAY);
        } else if (r.cost() != null) {
            int cx = px + 2;
            g.pose().pushMatrix();
            g.pose().translate(cx, y + 5);
            g.pose().scale(0.75f, 0.75f);
            g.renderItem(r.cost(), 0, 0);
            g.pose().popMatrix();
            boolean enough = r.haveCost() >= r.costAmt();
            String a = "x" + r.costAmt();
            g.drawString(font, a, cx + 13, y + 7, enough ? TEXT : RED, true);
            if (r.buy() > 0) {
                String s = won(r.buy());
                small(g, "+" + s, px + pw - 13 - font.width("+" + s) / 2, y + 9, gold >= r.buy() ? COIN : RED);
                coin(g, px + pw - 10, y + 6);
            }
        } else {
            String s = won(r.buy());
            int sx = px + pw - 13 - font.width(s);
            g.drawString(font, s, sx, y + 6, gold >= r.buy() ? TEXT : RED, true);
            coin(g, px + pw - 10, y + 6);
        }

        int slot = r.slot();
        hits.add(new Hit(x, y, w, ROW - 2, many -> {
            if (sellTab) send("shop_sell|" + slot + "|" + (many == 1 ? -1 : 1));
            else send("shop_buy|" + slot + "|" + (many == 1 ? 10 : 1));
        }));

        if (hover) {
            List<FormattedCharSequence> tip = new ArrayList<>();
            tip.add(Component.literal(r.name()).withColor(0xE3B567).getVisualOrderText());
            if (sellTab) {
                tip.add(Component.literal("판매가 " + won(r.sell()) + "G  (원가 " + won(r.base()) + "G)").withColor(0xE8ECF2).getVisualOrderText());
                tip.add(Component.literal("보유 " + won(r.have()) + "개" + (r.have() > 0 ? " → 전부 팔면 " + won(r.sell() * sellable(r)) + "G" : "")).withColor(0x8A94A3).getVisualOrderText());
                if (r.daily() > 0) tip.add(Component.literal("오늘 판매 " + r.sold() + " / " + r.daily() + "개").withColor(0x8A94A3).getVisualOrderText());
                tip.add(Component.literal("클릭: 1개 · 쉬프트/우클릭: 전부").withColor(0x7BD88F).getVisualOrderText());
            } else {
                if (r.cost() != null) tip.add(Component.literal("결제: " + r.costName() + " x" + r.costAmt() + " (보유 " + r.haveCost() + ")").withColor(0xE8ECF2).getVisualOrderText());
                if (r.buy() > 0) tip.add(Component.literal("가격: " + won(r.buy()) + "G").withColor(0xE8ECF2).getVisualOrderText());
                if (r.buyLimit() > 0) tip.add(Component.literal("구매 " + r.bought() + " / " + r.buyLimit() + "개 (1인당)").withColor(0x8A94A3).getVisualOrderText());
                tip.add(Component.literal("클릭: 1개 · 쉬프트/우클릭: 10개").withColor(0x7BD88F).getVisualOrderText());
            }
            tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
        }
    }

    private static int sellable(Row r) {
        int n = r.have();
        if (r.daily() > 0) n = Math.min(n, Math.max(0, r.daily() - r.sold()));
        return n;
    }

    private void drawInventory(GuiGraphics g, int x, int y, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var inv = mc.player.getInventory();
        for (int i = 0; i < 36; i++) {
            int idx = i < 27 ? i + 9 : i - 27; // 위 3줄 = 가방, 맨 아래 = 핫바
            int col = i % 9, row = i / 9;
            int sx = x + col * 16, sy = y + row * 16 + (row == 3 ? 4 : 0);
            g.fill(sx, sy, sx + 15, sy + 15, 0xFF10151E);
            border(g, sx, sy, 15, 15, 0xFF262F3D);
            ItemStack st = inv.getItem(idx);
            if (st.isEmpty()) continue;
            g.renderItem(st, sx, sy);
            g.renderItemDecorations(font, st, sx, sy);
            if (mx >= sx && mx < sx + 15 && my >= sy && my < sy + 15) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                for (Component c : Screen.getTooltipFromItem(mc, st)) tip.add(c.getVisualOrderText());
                tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
            }
        }
    }

    // ------------------------------------------------------------------ 도구

    private void tab(GuiGraphics g, int x, int y, int w, String label, boolean on, int mx, int my, Runnable r) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + 14;
        g.fill(x, y, x + w, y + 14, on ? 0xFF2D4A6B : hover ? 0xFF2E3B50 : CARD);
        border(g, x, y, w, 14, on ? 0xFF6EA8E0 : hover ? GOLD : LINE);
        g.drawString(font, label, x + w / 2 - font.width(label) / 2, y + 3, on ? TEXT : GRAY, on);
        hits.add(new Hit(x, y, w, 14, b -> r.run()));
    }

    /** 작은 금화 (8x8) */
    private static void coin(GuiGraphics g, int x, int y) {
        g.fill(x + 2, y, x + 6, y + 8, COIN_DARK);
        g.fill(x, y + 2, x + 8, y + 6, COIN_DARK);
        g.fill(x + 1, y + 1, x + 7, y + 7, COIN_DARK);
        g.fill(x + 2, y + 1, x + 6, y + 7, COIN);
        g.fill(x + 1, y + 2, x + 7, y + 6, COIN);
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

    private static String won(long v) { return String.format("%,d", v); }

    private static String hms(long s) { return String.format("%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60); }

    private static void border(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y, x + 1, y + h, c);
        g.fill(x + w - 1, y, x + w, y + h, c);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int button = event.buttonInfo().button();
        boolean shift = (event.buttonInfo().modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
        int many = shift || button == 1 ? 1 : 0;
        for (Hit h : new ArrayList<>(hits)) {
            if (h.in(mx, my)) {
                h.action().accept(many);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy > 0) scroll = Math.max(0, scroll - 1);
        else if (sy < 0) scroll++;
        return true;
    }
}
