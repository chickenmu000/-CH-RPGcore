package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 치장 랜덤박스 (CH-Play)
 *  서버: cb|열기|골드|조각|10회할인%|박스들 · cb_list|박스|번호|개수|항목들 · cb_roll|박스|채우기|결과들 · cb_msg|글
 *  클라: cb_open|박스|gold|frag|gold10|frag10|item · cb_list|박스 · cb_close
 */
public final class CosBoxScreen extends Screen {

    private static final int BG = 0xF0141A24;
    private static final int CARD = 0xFF1C2431;
    private static final int CARD_HI = 0xFF263246;
    private static final int LINE = 0xFF34404F;
    private static final int HEAD = 0xFF222C3B;
    private static final int SLOT = 0xFF10151E;
    private static final int TEXT = 0xFFE8ECF2;
    private static final int GRAY = 0xFF8A94A3;
    private static final int GREEN = 0xFF7BD88F;
    private static final int RED = 0xFFFF7A6B;
    private static final int COIN = 0xFFF2C14E;
    private static final int PINK = 0xFFD88BFF;
    private static final int[] GC = {0xFFE8ECF2, 0xFF6EC6FF, 0xFFF2C14E};
    private static final int[] GBG = {0xFF2A313D, 0xFF1D3550, 0xFF4A3A14};
    private static final String[] GN = {"일반", "희귀", "전설"};
    private static final String L = "¦", F = "¤";
    private static final int W = 424, H = 244;

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private record Box(String id, String name, ItemStack icon, long price, int frag, double[] chance, int[] count,
                       int pity, int pityMax, int owned, int total, long price10) {}

    private record Item(String kind, String id, String name, int grade, ItemStack stack, boolean owned, String slot, int frag) {}

    private enum View { MAIN, LIST, SPIN }

    private long gold;
    private int frags, discount, coupons;
    private Item pending;
    private long pendingAt;
    private final List<Box> boxes = new ArrayList<>();
    private final Map<String, List<Item>> lists = new HashMap<>();
    private final Map<String, Integer> listGot = new HashMap<>();
    private View view = View.MAIN;
    private String listBox;
    private int scroll;
    private String toast = "";
    private long toastAt;

    // 뽑기 연출
    private String spinBox;
    private final List<ItemStack> strip = new ArrayList<>();
    private final List<Integer> stripGrade = new ArrayList<>();
    private final List<Item> results = new ArrayList<>();
    private int target;
    private long spinStart;
    private int lastCell = -1;
    private boolean skipped;
    private static final long SPIN_MS = 3600;

    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();

    private CosBoxScreen() {
        super(Component.literal("치장 랜덤박스"));
    }

    // ------------------------------------------------------------------ 받기

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static long lnum(String s) {
        try { return Math.round(Double.parseDouble(s)); } catch (RuntimeException e) { return 0; }
    }

    private static double dnum(String s) {
        try { return Double.parseDouble(s); } catch (RuntimeException e) { return 0; }
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    private static CosBoxScreen current() {
        return Minecraft.getInstance().screen instanceof CosBoxScreen s ? s : null;
    }

    public static void handle(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        switch (p[0]) {
            case "cb" -> {
                CosBoxScreen s = current();
                if (s == null && !get(p, 1).equals("1")) return;
                if (s == null) s = new CosBoxScreen();
                s.read(p);
                if (mc.screen != s) mc.setScreen(s);
            }
            case "cb_list" -> {
                CosBoxScreen s = current();
                if (s != null) s.readList(p);
            }
            case "cb_roll" -> {
                // 월드 연출이 끝나면 결과 화면을 열어요
                CosBoxScreen s = current();
                if (s == null) s = new CosBoxScreen();
                s.readRoll(p);
                if (s.view == View.SPIN && mc.screen != s) mc.setScreen(s);
            }
            case "cb_pickmode" -> {
                CosBoxScreen s = current();
                if (s != null) {
                    s.listBox = "_pick";
                    s.scroll = 0;
                    s.pending = null;
                    s.view = View.LIST;
                }
            }
            case "cb_gone" -> {
                if (mc.screen instanceof CosBoxScreen) mc.setScreen(null);
            }
            case "cb_msg" -> {
                CosBoxScreen s = current();
                if (s != null) {
                    s.toast = strip(get(p, 1));
                    s.toastAt = System.currentTimeMillis();
                }
            }
            default -> { }
        }
    }

    private void read(String[] p) {
        try {
            gold = lnum(get(p, 2));
            frags = (int) lnum(get(p, 3));
            discount = (int) lnum(get(p, 4));
            coupons = (int) lnum(get(p, 6));
            boxes.clear();
            String body = get(p, 5);
            if (!body.isEmpty()) for (String r : body.split(L, -1)) {
                String[] f = r.split(F, -1);
                if (f.length < 16) continue;
                boxes.add(new Box(f[0], strip(f[1]), ClientState.itemOf(f[2]).copy(), lnum(f[3]), (int) lnum(f[4]),
                        new double[]{dnum(f[5]), dnum(f[6]), dnum(f[7])},
                        new int[]{(int) lnum(f[8]), (int) lnum(f[9]), (int) lnum(f[10])},
                        (int) lnum(f[11]), (int) lnum(f[12]), (int) lnum(f[13]), (int) lnum(f[14]), lnum(f[15])));
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static Item item(String[] f, boolean roll) {
        ItemStack st = ClientState.itemOf(f[4]).copy();
        boolean owned = !roll && f[5].equals("1");
        int frag = roll ? (int) lnum(f[5]) : -1;
        return new Item(f[0], f[1], strip(f[2]), (int) Math.max(0, Math.min(2, lnum(f[3]))), st, owned, f.length > 6 ? f[6] : "", frag);
    }

    private void readList(String[] p) {
        String box = get(p, 1);
        int chunk = (int) lnum(get(p, 2));
        List<Item> list = chunk == 0 ? new ArrayList<>() : lists.computeIfAbsent(box, k -> new ArrayList<>());
        if (chunk == 0) lists.put(box, list);
        String body = get(p, 4);
        if (!body.isEmpty()) for (String r : body.split(L, -1)) {
            String[] f = r.split(F, -1);
            if (f.length < 6) continue;
            try { list.add(item(f, false)); } catch (RuntimeException ignored) { }
        }
        listGot.put(box, chunk + 1);
    }

    private void readRoll(String[] p) {
        spinBox = get(p, 1);
        strip.clear();
        stripGrade.clear();
        results.clear();
        for (String r : get(p, 2).split(L, -1)) {
            String[] f = r.split(F, -1);
            if (f.length < 2) continue;
            strip.add(ClientState.itemOf(f[0]).copy());
            stripGrade.add((int) lnum(f[1]));
        }
        for (String r : get(p, 3).split(L, -1)) {
            String[] f = r.split(F, -1);
            if (f.length < 6) continue;
            try { results.add(item(f, true)); } catch (RuntimeException ignored) { }
        }
        if (results.isEmpty() || strip.isEmpty()) return;
        // 가장 좋은 결과를 가운데에 세워요
        Item best = results.get(0);
        for (Item it : results) if (it.grade() > best.grade()) best = it;
        target = Math.min(34, strip.size() - 5);
        strip.set(target, best.stack());
        stripGrade.set(target, best.grade());
        spinStart = System.currentTimeMillis();
        lastCell = -1;
        skipped = get(p, 4).equals("1");
        if (skipped) lastCell = Integer.MIN_VALUE;
        view = View.SPIN;
        lists.remove(spinBox); // 보유 표시가 바뀌었으니 다시 받기
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    private static void sound(float pitch, float vol) {
        try {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), pitch, vol));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onClose() {
        send("cb_close");
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private Box box(String id) {
        for (Box b : boxes) if (b.id().equals(id)) return b;
        return null;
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

        // 제목 · 내 돈 · 조각
        g.fill(x + 6, y + 6, x + W - 6, y + 22, HEAD);
        border(g, x + 6, y + 6, W - 12, 16, LINE);
        String head = switch (view) {
            case MAIN -> "치장 랜덤박스";
            case LIST -> "_pick".equals(listBox) ? "치장 선택쿠폰 · 전체 치장" : "치장 랜덤박스 · " + (box(listBox) == null ? "" : box(listBox).name()) + " 목록";
            case SPIN -> box(spinBox) == null ? "뽑기" : box(spinBox).name();
        };
        g.drawString(font, head, x + 11, y + 10, TEXT, true);
        String fs = frags + "";
        int fx = x + W - 12 - font.width(fs);
        g.drawString(font, fs, fx, y + 10, PINK, true);
        gem(g, fx - 10, y + 10);
        String gs = won(gold);
        int gx = fx - 18 - font.width(gs);
        g.drawString(font, gs, gx, y + 10, COIN, true);
        coin(g, gx - 10, y + 10);

        switch (view) {
            case MAIN -> drawMain(g, x, y, mx, my);
            case LIST -> drawList(g, x, y, mx, my);
            case SPIN -> drawSpin(g, x, y, mx, my);
        }

        // 알림 (돈 모자람 등)
        if (!toast.isEmpty() && System.currentTimeMillis() - toastAt < 2500) {
            int tw = font.width(toast) + 16;
            int tx = x + (W - tw) / 2, ty = y + H - 30;
            g.fill(tx, ty, tx + tw, ty + 16, 0xF0201820);
            border(g, tx, ty, tw, 16, RED);
            g.drawString(font, toast, tx + 8, ty + 4, TEXT, true);
        }
        for (Runnable t : tips) t.run();
    }

    // ---------------- 메인: 박스 카드 4개

    private void drawMain(GuiGraphics g, int x, int y, int mx, int my) {
        int nb = Math.min(4, boxes.size());
        int n = nb + 1;
        int cw = n >= 5 ? 78 : 98, gap = (W - 12 - cw * n) / Math.max(1, n + 1);
        for (int i = 0; i < nb; i++) {
            Box b = boxes.get(i);
            int cx = x + 6 + gap + i * (cw + gap), cy = y + 28;
            drawCard(g, b, cx, cy, cw, H - 40, mx, my);
        }
        drawCoupon(g, x + 6 + gap + nb * (cw + gap), y + 28, cw, H - 40, mx, my);
        small(g, "이미 가진 게 나오면 조각을 받아요 · 조각으로도 박스를 열 수 있어요", x + 10, y + H - 9, GRAY);
    }

    private void drawCard(GuiGraphics g, Box b, int x, int y, int w, int h, int mx, int my) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? CARD_HI : CARD);
        border(g, x, y, w, h, hover ? 0xFFE3B567 : LINE);
        // 아이콘 (2배)
        int ix = x + w / 2 - 16, iy = y + 6;
        g.fill(ix - 2, iy - 2, ix + 34, iy + 34, SLOT);
        border(g, ix - 2, iy - 2, 36, 36, LINE);
        g.pose().pushMatrix();
        g.pose().translate(ix, iy);
        g.pose().scale(2f, 2f);
        g.renderItem(b.icon(), 0, 0);
        g.pose().popMatrix();
        centered(g, clip(b.name(), w - 6), x + w / 2, iy + 40, TEXT, true);

        // 확률
        int ly = iy + 53;
        double sum = b.chance()[0] + b.chance()[1] + b.chance()[2];
        for (int gr = 2; gr >= 0; gr--) {
            double pc = sum <= 0 ? 0 : b.chance()[gr] / sum * 100;
            small(g, GN[gr] + " " + pct(pc) + "%", x + 6, ly, GC[gr]);
            String cnt = b.count()[gr] + "종";
            small(g, cnt, x + w - 6 - font.width(cnt) / 2, ly, GRAY);
            ly += 7;
        }
        // 확률 막대
        int bx = x + 6, bw = w - 12;
        g.fill(bx, ly + 1, bx + bw, ly + 4, SLOT);
        int acc = 0;
        for (int gr = 0; gr < 3; gr++) {
            int seg = sum <= 0 ? 0 : (int) Math.round(bw * b.chance()[gr] / sum);
            if (gr == 2) seg = bw - acc;
            g.fill(bx + acc, ly + 1, bx + acc + seg, ly + 4, GC[gr]);
            acc += seg;
        }
        ly += 8;
        // 천장
        if (b.pityMax() > 0) {
            small(g, "천장 " + b.pity() + " / " + b.pityMax(), x + 6, ly, GRAY);
            ly += 6;
            g.fill(bx, ly, bx + bw, ly + 3, SLOT);
            g.fill(bx, ly, bx + (int) (bw * Math.min(1.0, b.pity() / (double) b.pityMax())), ly + 3, GC[2]);
            ly += 6;
        }
        small(g, "보유 " + b.owned() + " / " + b.total(), x + 6, ly, b.owned() >= b.total() && b.total() > 0 ? GREEN : GRAY);
        ly += 9;

        // 버튼
        int bh = 14, half = (w - 14) / 2;
        String id = b.id();
        button(g, x + 5, ly, w - 10, bh, "1회  " + won(b.price()), gold >= b.price() ? COIN : RED, mx, my, () -> send("cb_open|" + id + "|gold"));
        ly += bh + 3;
        button(g, x + 5, ly, w - 10, bh, "10회  " + won(b.price10()) + (discount > 0 ? " (-" + discount + "%)" : ""),
                gold >= b.price10() ? COIN : RED, mx, my, () -> send("cb_open|" + id + "|gold10"));
        ly += bh + 3;
        button(g, x + 5, ly, half, bh, "조각 " + b.frag(), frags >= b.frag() ? PINK : RED, mx, my, () -> send("cb_open|" + id + "|frag"));
        button(g, x + 9 + half, ly, half, bh, "목록", TEXT, mx, my, () -> openList(id));
        ly += bh + 3;
        button(g, x + 5, ly, w - 10, 11, "박스로 사기 (선물용)", GRAY, mx, my, () -> send("cb_open|" + id + "|item"));
    }

    private static final ItemStack PAPER = new ItemStack(net.minecraft.world.item.Items.PAPER);

    private void drawCoupon(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? CARD_HI : CARD);
        border(g, x, y, w, h, hover ? 0xFFE3B567 : 0xFF6B5A2A);
        int ix = x + w / 2 - 16, iy = y + 6;
        g.fill(ix - 2, iy - 2, ix + 34, iy + 34, SLOT);
        border(g, ix - 2, iy - 2, 36, 36, LINE);
        g.pose().pushMatrix();
        g.pose().translate(ix, iy);
        g.pose().scale(2f, 2f);
        g.renderItem(PAPER, 0, 0);
        g.pose().popMatrix();
        centered(g, "치장 선택쿠폰", x + w / 2, iy + 40, COIN, true);
        int ly = iy + 55;
        for (String line : new String[]{"원하는 치장을", "하나 골라요", "", "칭호 · 데미지 스킨", "코스메틱 · 도구 스킨", "(안 가진 것만)"}) {
            if (!line.isEmpty()) small(g, line, x + w / 2 - font.width(line) / 4, ly, GRAY);
            ly += 7;
        }
        ly += 4;
        String have = "보유 " + coupons + "장";
        centered(g, have, x + w / 2, ly, coupons > 0 ? GREEN : GRAY, false);
        ly += 12;
        small(g, "떠돌이 상인 · 이벤트에서 얻어요", x + w / 2 - font.width("떠돌이 상인 · 이벤트에서 얻어요") / 4, ly, GRAY);
        int by = y + h - 6 - 14 * 2 - 3;
        button(g, x + 5, by, w - 10, 14, "쿠폰 쓰기", coupons > 0 ? COIN : RED, mx, my, () -> send("cb_pickopen"));
        button(g, x + 5, by + 17, w - 10, 14, "전체 목록", TEXT, mx, my, () -> {
            listBox = "_pick";
            scroll = 0;
            pending = null;
            view = View.LIST;
            if (!lists.containsKey("_pick")) send("cb_pickopen_list");
        });
    }

    private void openList(String id) {
        listBox = id;
        scroll = 0;
        view = View.LIST;
        if (!lists.containsKey(id)) send("cb_list|" + id);
    }

    // ---------------- 목록

    private void drawList(GuiGraphics g, int x, int y, int mx, int my) {
        button(g, x + 8, y + 27, 50, 14, "← 뒤로", TEXT, mx, my, () -> view = View.MAIN);
        boolean pickMode = "_pick".equals(listBox);
        Box b = box(listBox);
        List<Item> list = lists.get(listBox);
        if ((b == null && !pickMode) || list == null) {
            centered(g, "불러오는 중...", x + W / 2, y + H / 2, GRAY, false);
            return;
        }
        int own = 0;
        for (Item it : list) if (it.owned()) own++;
        String info = pickMode ? "보유 " + own + " / " + list.size() + "  ·  쿠폰 " + coupons + "장  ·  안 가진 걸 두 번 누르면 골라져요"
                : "보유 " + own + " / " + list.size() + "  ·  마우스를 올리면 확률이 보여요";
        small(g, info, x + 64, y + 32, GRAY);

        double sum = b == null ? 0 : b.chance()[0] + b.chance()[1] + b.chance()[2];
        int[] cnt = new int[3];
        for (Item it : list) cnt[it.grade()]++;
        // 등급별 줄 만들기
        int cols = 22, cell = 18;
        List<Object> rows = new ArrayList<>(); // Integer = 등급 머리, Item[] = 한 줄
        for (int gr = 2; gr >= 0; gr--) {
            List<Item> in = new ArrayList<>();
            for (Item it : list) if (it.grade() == gr) in.add(it);
            if (in.isEmpty()) continue;
            rows.add(gr);
            for (int i = 0; i < in.size(); i += cols) rows.add(in.subList(i, Math.min(in.size(), i + cols)).toArray(new Item[0]));
        }
        int top = y + 46, areaH = H - 46 - 10, rowH = cell + 1, headH = 11;
        int visible = 0, used = 0;
        for (int i = scroll; i < rows.size(); i++) {
            int rh = rows.get(i) instanceof Integer ? headH : rowH;
            if (used + rh > areaH) break;
            used += rh;
            visible++;
        }
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() - visible)));
        int gx = x + (W - cols * cell) / 2, cy = top;
        for (int i = scroll; i < scroll + visible && i < rows.size(); i++) {
            Object r = rows.get(i);
            if (r instanceof Integer gr) {
                g.drawString(font, GN[gr], gx, cy + 2, GC[gr], true);
                if (b != null) {
                    double pc = sum <= 0 ? 0 : b.chance()[gr] / sum * 100;
                    int n = b.count()[gr];
                    small(g, pct(pc) + "% · " + n + "종 · 하나당 " + (n == 0 ? "-" : String.format("%.2f", pc / n)) + "%", gx + font.width(GN[gr]) + 6, cy + 4, GRAY);
                } else small(g, cnt[gr] + "종", gx + font.width(GN[gr]) + 6, cy + 4, GRAY);
                cy += headH;
                continue;
            }
            Item[] row = (Item[]) r;
            for (int c = 0; c < row.length; c++) {
                Item it = row[c];
                int sx = gx + c * cell, sy = cy;
                g.fill(sx, sy, sx + cell - 1, sy + cell - 1, it.owned() ? GBG[it.grade()] : SLOT);
                border(g, sx, sy, cell - 1, cell - 1, it.owned() ? GC[it.grade()] : 0xFF262F3D);
                g.renderItem(it.stack(), sx + 1, sy + 1);
                boolean sel = pending != null && pending.kind().equals(it.kind()) && pending.id().equals(it.id())
                        && System.currentTimeMillis() - pendingAt < 4000;
                if (!it.owned() && !pickMode) g.fill(sx + 1, sy + 1, sx + cell - 2, sy + cell - 2, 0x66000000);
                if (it.owned()) {
                    if (pickMode) g.fill(sx + 1, sy + 1, sx + cell - 2, sy + cell - 2, 0x99000000);
                    check(g, sx + cell - 7, sy + 1);
                }
                if (sel) border(g, sx - 1, sy - 1, cell + 1, cell + 1, 0xFFFFFFFF);
                if (pickMode && !it.owned()) {
                    Item fi = it;
                    hits.add(new Hit(sx, sy, cell - 1, cell - 1, () -> {
                        if (pending != null && pending.kind().equals(fi.kind()) && pending.id().equals(fi.id())
                                && System.currentTimeMillis() - pendingAt < 4000) {
                            pending = null;
                            if (coupons <= 0) {
                                toast = "치장 선택쿠폰이 없어요.";
                                toastAt = System.currentTimeMillis();
                            } else send("cb_pick|" + fi.kind() + "|" + fi.id());
                        } else {
                            pending = fi;
                            pendingAt = System.currentTimeMillis();
                            toast = fi.name() + " - 한 번 더 누르면 골라요";
                            toastAt = pendingAt;
                        }
                    }));
                }
                if (mx >= sx && mx < sx + cell - 1 && my >= sy && my < sy + cell - 1) {
                    List<FormattedCharSequence> tip = new ArrayList<>();
                    tip.add(Component.literal(it.name()).withColor(GC[it.grade()] & 0xFFFFFF).getVisualOrderText());
                    tip.add(Component.literal("[" + GN[it.grade()] + "] " + kindName(it)).withColor(0x8A94A3).getVisualOrderText());
                    addSkinPreview(tip, it);
                    if (b != null) {
                        double pc = sum <= 0 ? 0 : b.chance()[it.grade()] / sum * 100;
                        int n = Math.max(1, b.count()[it.grade()]);
                        tip.add(Component.literal("확률 " + String.format("%.3f", pc / n) + "%").withColor(0xE8ECF2).getVisualOrderText());
                    } else if (!it.owned()) tip.add(Component.literal("두 번 누르면 쿠폰으로 골라요").withColor(0xF2C14E).getVisualOrderText());
                    tip.add(Component.literal(it.owned() ? "✔ 보유 중" : "아직 없음").withColor(it.owned() ? 0x7BD88F : 0x8A94A3).getVisualOrderText());
                    tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
                }
            }
            cy += rowH;
        }
        // 스크롤 막대
        if (rows.size() > visible) {
            int sbx = x + W - 10, sbh = areaH;
            g.fill(sbx, top, sbx + 4, top + sbh, SLOT);
            int th = Math.max(12, sbh * visible / rows.size());
            int ty = top + (sbh - th) * scroll / Math.max(1, rows.size() - visible);
            g.fill(sbx, ty, sbx + 4, ty + th, 0xFF5A6678);
        }
    }

    /** 데미지 스킨 미리보기 (그 스킨 폰트로 쓴 숫자) */
    private static final Map<String, Component> SKIN_PREVIEW = new HashMap<>();

    private static Component skinPreview(String font) {
        return SKIN_PREVIEW.computeIfAbsent(font, f -> {
            try {
                com.google.gson.JsonObject o = new com.google.gson.JsonObject();
                o.addProperty("text", "1234567890");
                o.addProperty("font", f.contains(":") ? f : "minecraft:" + f);
                return net.minecraft.network.chat.ComponentSerialization.CODEC
                        .parse(com.mojang.serialization.JsonOps.INSTANCE, o).result().orElse(null);
            } catch (Throwable t) {
                return null;
            }
        });
    }

    private static void addSkinPreview(List<FormattedCharSequence> tip, Item it) {
        if (!"SKIN".equals(it.kind())) return;
        Component c = skinPreview(it.id());
        if (c == null) return;
        tip.add(Component.literal("").getVisualOrderText());
        tip.add(c.getVisualOrderText());
        tip.add(Component.literal("").getVisualOrderText());
    }

    private static String kindName(Item it) {
        return switch (it.kind()) {
            case "TITLE" -> "칭호";
            case "SKIN" -> "데미지 스킨";
            case "TOOL" -> "도구 스킨 · " + it.slot();
            default -> "코스메틱 · " + switch (it.slot()) {
                case "BACKPACK" -> "등";
                case "OFFHAND" -> "손";
                case "BALLOON" -> "풍선";
                default -> "모자";
            };
        };
    }

    // ---------------- 뽑기 연출

    private double progress() {
        if (skipped) return 1;
        return Math.min(1.0, (System.currentTimeMillis() - spinStart) / (double) SPIN_MS);
    }

    private void drawSpin(GuiGraphics g, int x, int y, int mx, int my) {
        double t = progress();
        boolean done = t >= 1;
        int cell = 34, vis = 9;
        int sx = x + (W - cell * vis) / 2, sy = y + 44;
        // 굴러가는 줄
        g.fill(sx - 4, sy - 4, sx + cell * vis + 4, sy + cell + 4, 0xFF0C1017);
        border(g, sx - 4, sy - 4, cell * vis + 8, cell + 8, LINE);
        double ease = 1 - Math.pow(1 - t, 4);
        double pos = ease * (target - vis / 2.0 + 0.5); // 가운데 칸의 왼쪽 끝 기준
        int first = (int) Math.floor(pos);
        double frac = pos - first;
        g.enableScissor(sx, sy - 2, sx + cell * vis, sy + cell + 2);
        for (int i = -1; i <= vis; i++) {
            int idx = first + i;
            if (idx < 0 || idx >= strip.size()) continue;
            int cx = sx + (int) Math.round((i - frac) * cell);
            int gr = stripGrade.get(idx);
            g.fill(cx + 2, sy, cx + cell - 2, sy + cell, GBG[gr]);
            g.fill(cx + 2, sy + cell - 3, cx + cell - 2, sy + cell, GC[gr]);
            g.pose().pushMatrix();
            g.pose().translate(cx + 9, sy + 7);
            g.pose().scale(1f, 1f);
            g.renderItem(strip.get(idx), 0, 0);
            g.pose().popMatrix();
        }
        g.disableScissor();
        // 가운데 표시
        int mid = sx + cell * (vis / 2);
        g.fill(mid + cell / 2 - 1, sy - 8, mid + cell / 2 + 1, sy - 2, 0xFFE3B567);
        g.fill(mid + cell / 2 - 1, sy + cell + 2, mid + cell / 2 + 1, sy + cell + 8, 0xFFE3B567);
        border(g, mid, sy - 1, cell, cell + 2, 0xFFE3B567);
        // 칸이 지날 때 딸깍
        int cellNow = (int) Math.floor(pos + vis / 2.0);
        if (cellNow != lastCell && !done) {
            lastCell = cellNow;
            sound(0.7f + (float) t, 0.3f);
        }
        if (!done) {
            centered(g, "두근두근...", x + W / 2, sy + cell + 18, GRAY, false);
            small(g, "클릭하면 바로 결과를 봐요", x + W / 2 - font.width("클릭하면 바로 결과를 봐요") / 4, sy + cell + 30, GRAY);
            hits.add(new Hit(x, y + 24, W, H - 24, () -> skipped = true));
            return;
        }
        if (lastCell != Integer.MIN_VALUE) {
            lastCell = Integer.MIN_VALUE;
            int best = 0;
            for (Item it : results) best = Math.max(best, it.grade());
            sound(best == 2 ? 2.0f : 1.5f, 0.5f);
        }

        // 결과 카드
        int ry = sy + cell + 14;
        if (results.size() == 1) {
            drawResult(g, results.get(0), x + W / 2 - 60, ry, 120, 74, mx, my, 1);
        } else {
            int cw = 78, ch = 50, per = 5;
            int bx = x + (W - (cw + 4) * per + 4) / 2;
            long since = System.currentTimeMillis() - spinStart - (skipped ? 0 : SPIN_MS);
            for (int i = 0; i < results.size(); i++) {
                float a = skipped ? 1 : (float) Math.max(0, Math.min(1, (since - i * 90) / 200.0));
                drawResult(g, results.get(i), bx + (i % per) * (cw + 4), ry + (i / per) * (ch + 4), cw, ch, mx, my, a);
            }
        }
        int by = y + H - 22;
        Box b = box(spinBox);
        if (b != null) {
            String id = b.id();
            boolean ten = results.size() > 1;
            String again = (ten ? "10회 더" : "1회 더") + "  " + won(ten ? b.price10() : b.price());
            button(g, x + W / 2 - 104, by, 100, 15, again, COIN, mx, my, () -> send("cb_open|" + id + (ten ? "|gold10" : "|gold")));
        }
        button(g, x + W / 2 + 4, by, 100, 15, "확인", TEXT, mx, my, () -> view = View.MAIN);
    }

    private void drawResult(GuiGraphics g, Item it, int x, int y, int w, int h, int mx, int my, float a) {
        if (a <= 0) return;
        int gr = it.grade();
        // 전설은 반짝반짝
        if (gr == 2) {
            double pulse = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 180.0);
            int glow = ((int) (0x50 + 0x60 * pulse) << 24) | (GC[2] & 0xFFFFFF);
            g.fill(x - 3, y - 3, x + w + 3, y + h + 3, glow);
        }
        g.fill(x, y, x + w, y + h, GBG[gr]);
        border(g, x, y, w, h, GC[gr]);
        boolean big = h >= 60;
        int s = big ? 2 : 1;
        int ix = x + w / 2 - 8 * s, iy = y + 5;
        g.pose().pushMatrix();
        g.pose().translate(ix, iy);
        g.pose().scale(s, s);
        g.renderItem(it.stack(), 0, 0);
        g.pose().popMatrix();
        int ty = iy + 16 * s + 3;
        centered(g, clip(it.name(), w - 6), x + w / 2, ty, GC[gr], true);
        String sub = it.frag() < 0 ? "NEW!" : "조각 +" + it.frag();
        small(g, "[" + GN[gr] + "] " + sub, x + w / 2 - font.width("[" + GN[gr] + "] " + sub) / 4, ty + 11, it.frag() < 0 ? GREEN : PINK);
        if (mx >= x && mx < x + w && my >= y && my < y + h) {
            List<FormattedCharSequence> tip = new ArrayList<>();
            tip.add(Component.literal(it.name()).withColor(GC[gr] & 0xFFFFFF).getVisualOrderText());
            tip.add(Component.literal("[" + GN[gr] + "] " + kindName(it)).withColor(0x8A94A3).getVisualOrderText());
            addSkinPreview(tip, it);
            tip.add(Component.literal(it.frag() < 0 ? "새로 얻었어요!" : "이미 가진 거라 조각 " + it.frag() + "개로 바꿨어요")
                    .withColor(it.frag() < 0 ? 0x7BD88F : 0xD88BFF).getVisualOrderText());
            tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
        }
    }

    // ------------------------------------------------------------------ 도구

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int mx, int my, Runnable r) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF2E3B50 : 0xFF161D28);
        border(g, x, y, w, h, hover ? 0xFFE3B567 : LINE);
        if (h < 13) small(g, label, x + w / 2 - font.width(label) / 4, y + h / 2 - 2, color);
        else g.drawString(font, clip(label, w - 4), x + w / 2 - font.width(clip(label, w - 4)) / 2, y + (h - 8) / 2, color, false);
        hits.add(new Hit(x, y, w, h, r));
    }

    private static void check(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 6, y + 6, 0xFF2E7D3E);
        g.fill(x + 1, y + 3, x + 2, y + 4, 0xFFFFFFFF);
        g.fill(x + 2, y + 4, x + 3, y + 5, 0xFFFFFFFF);
        g.fill(x + 3, y + 3, x + 4, y + 4, 0xFFFFFFFF);
        g.fill(x + 4, y + 2, x + 5, y + 3, 0xFFFFFFFF);
    }

    /** 작은 금화 (8x8) */
    private static void coin(GuiGraphics g, int x, int y) {
        g.fill(x + 2, y, x + 6, y + 8, 0xFFB98A1E);
        g.fill(x, y + 2, x + 8, y + 6, 0xFFB98A1E);
        g.fill(x + 2, y + 1, x + 6, y + 7, COIN);
        g.fill(x + 1, y + 2, x + 7, y + 6, COIN);
        g.fill(x + 3, y + 2, x + 5, y + 6, 0xFFFFE08A);
    }

    /** 작은 조각 (보석) */
    private static void gem(GuiGraphics g, int x, int y) {
        g.fill(x + 3, y, x + 5, y + 8, 0xFF9B4FD1);
        g.fill(x + 1, y + 2, x + 7, y + 6, 0xFF9B4FD1);
        g.fill(x + 3, y + 1, x + 5, y + 7, PINK);
        g.fill(x + 2, y + 3, x + 6, y + 5, PINK);
        g.fill(x + 3, y + 2, x + 4, y + 4, 0xFFF4DDFF);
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

    private static String pct(double d) {
        return Math.abs(d - Math.round(d)) < 0.05 ? String.valueOf(Math.round(d)) : String.format("%.1f", d);
    }

    private static String won(long v) { return String.format("%,d", v); }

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
        if (view != View.LIST) return true;
        if (sy > 0) scroll = Math.max(0, scroll - 1);
        else if (sy < 0) scroll++;
        return true;
    }
}
