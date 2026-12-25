package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * 작업장 · 제작대 · 목장 (CH-Play)
 *  서버: st|key|이름|부제|상태|속도|근처|진행%|가득|종류(0 작업 1 제작 2 목장)|칸|초|펠들|보관함|생산품|레시피|재료|재료칸|블록
 *        stpick|펠들 · strec|레시피들 · st_gone
 *  클라: st_goal|개수 · st_take|i · st_takeall · st_out|i · st_pick · st_assign|id · st_recipes · st_recipe|id · st_fill · st_in|i · st_close
 */
public final class StationScreen extends Screen {

    private static final int BG = 0xF0141A24;
    private static final int CARD = 0xFF1C2431;
    private static final int CARD_HI = 0xFF243042;
    private static final int LINE = 0xFF34404F;
    private static final int GOLD = 0xFFE3B567;
    private static final int TEXT = 0xFFE8ECF2;
    private static final int GRAY = 0xFF6B7584;
    private static final int GREEN = 0xFF7BD88F;
    private static final int RED = 0xFFFF7A6B;
    private static final int BLUE = 0xFF6EC6FF;
    private static final String L = "¦", F = "¤";

    private static final int W = 320, H = 236;

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private record Item(ItemStack stack, String name) {}

    private record Worker(String id, String name, ItemStack icon, String sub, int hunger, int fatigue, String state, boolean pet, boolean food) {}

    private record Pick(String id, String name, ItemStack icon, String sub, int fatigue, String traits) {}

    private record Recipe(String id, Item result, int state, List<Item> ings, int seconds, String tier) {}

    // 상태
    private String name = "", sub = "", status = "", rate = "0";
    private boolean active, full;
    private int pct, kind, slots, seconds;
    private ItemStack block = new ItemStack(Items.CRAFTING_TABLE);
    private final List<Worker> workers = new ArrayList<>();
    private final List<Item> storage = new ArrayList<>();
    private final List<String> infoText = new ArrayList<>();
    private final List<Item> products = new ArrayList<>();
    private final List<String> productChance = new ArrayList<>();
    private Item recipe;
    private String recipeId = "";
    private int recipeSec;
    // 만들 개수 (0 = 계속) · 만든 개수
    private int goal, made;
    private final List<Item> ings = new ArrayList<>();
    private final List<Integer> ingHave = new ArrayList<>();
    private final List<Item> inputs = new ArrayList<>();

    // 겹창: 0 없음 · 1 펠 고르기 · 2 레시피 고르기
    private int overlay;
    private final List<Pick> picks = new ArrayList<>();
    private final List<Recipe> recipes = new ArrayList<>();
    private int scroll;

    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();

    private StationScreen() {
        super(Component.literal("작업장"));
    }

    // ------------------------------------------------------------------ 받기

    private static String get(String[] p, int i) {
        return i < p.length ? p[i] : "";
    }

    private static int num(String s, int d) {
        try {
            return (int) Math.round(Double.parseDouble(s));
        } catch (RuntimeException e) {
            return d;
        }
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    private static List<String> list(String s) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String x : s.split(L, -1)) out.add(x);
        return out;
    }

    /** spec¤개수¤이름 */
    private static Item item(String[] f, int at) {
        if (at >= f.length || f[at].isEmpty()) return null;
        ItemStack st = ClientState.itemOf(f[at]).copy();
        st.setCount(Math.max(1, num(get(f, at + 1), 1)));
        String n = strip(get(f, at + 2));
        if (n.isEmpty()) n = st.getHoverName().getString();
        return new Item(st, n);
    }

    public static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof StationScreen) && !get(p, 19).equals("1")) return; // 닫은 뒤 늦게 온 새로고침
        StationScreen s = mc.screen instanceof StationScreen x ? x : new StationScreen();
        try {
            s.name = strip(get(p, 2));
            s.sub = get(p, 3);
            s.status = strip(get(p, 4));
            s.rate = get(p, 5);
            s.active = get(p, 6).equals("1");
            s.pct = num(get(p, 7), 0);
            s.full = get(p, 8).equals("1");
            s.kind = num(get(p, 9), 0);
            s.slots = num(get(p, 10), 1);
            s.seconds = num(get(p, 11), 1);
            s.workers.clear();
            for (String w : list(get(p, 12))) {
                String[] f = w.split(F, -1);
                if (f.length < 7) continue;
                ItemStack icon = f[2].isEmpty() ? new ItemStack(Items.NAME_TAG) : ClientState.itemOf(f[2]);
                s.workers.add(new Worker(f[0], strip(f[1]), icon, f[3], num(f[4], 100), num(f[5], 0), f[6],
                        get(f, 7).equals("1"), get(f, 8).equals("1")));
            }
            s.storage.clear();
            for (String it : list(get(p, 13))) s.storage.add(item(it.split(F, -1), 0));
            s.infoText.clear();
            s.products.clear();
            s.productChance.clear();
            for (String x : list(get(p, 14))) {
                if (x.contains(F)) {
                    String[] f = x.split(F, -1);
                    Item i = item(f, 0);
                    if (i != null) {
                        s.products.add(i);
                        s.productChance.add(get(f, 3));
                    }
                } else s.infoText.add(x);
            }
            String[] rf = get(p, 15).split(F, -1);
            s.recipe = rf.length >= 4 ? item(rf, 1) : null;
            s.recipeId = s.recipe == null ? "" : rf[0];
            s.recipeSec = num(get(rf, 4), 0);
            s.ings.clear();
            s.ingHave.clear();
            for (String x : list(get(p, 16))) {
                String[] f = x.split(F, -1);
                Item i = item(f, 0);
                if (i == null) continue;
                s.ings.add(i);
                s.ingHave.add(num(get(f, 3), 0));
            }
            s.inputs.clear();
            for (String x : list(get(p, 17))) s.inputs.add(item(x.split(F, -1), 0));
            if (!get(p, 18).isEmpty()) s.block = ClientState.itemOf(get(p, 18));
            s.goal = num(get(p, 20), 0);
            s.made = num(get(p, 21), 0);
        } catch (RuntimeException ignored) {
        }
        if (mc.screen != s) mc.setScreen(s);
    }

    public static void pick(String[] p) {
        if (!(Minecraft.getInstance().screen instanceof StationScreen s)) return;
        s.picks.clear();
        for (String x : list(get(p, 1))) {
            String[] f = x.split(F, -1);
            if (f.length < 4) continue;
            s.picks.add(new Pick(f[0], strip(f[1]), f[2].isEmpty() ? new ItemStack(Items.NAME_TAG) : ClientState.itemOf(f[2]), f[3],
                    num(get(f, 4), 0), get(f, 5)));
        }
        s.overlay = 1;
        s.scroll = 0;
    }

    public static void recipes(String[] p) {
        if (!(Minecraft.getInstance().screen instanceof StationScreen s)) return;
        s.recipes.clear();
        for (String x : list(get(p, 1))) {
            String[] f = x.split(F, -1);
            if (f.length < 5) continue;
            Item res = item(f, 1);
            if (res == null) continue;
            List<Item> ing = new ArrayList<>();
            for (String g : get(f, 5).split("¨")) {
                if (g.isEmpty()) continue;
                Item i = item(g.split("¸", -1), 0);
                if (i != null) ing.add(i);
            }
            s.recipes.add(new Recipe(f[0], res, num(get(f, 4), 0), ing, num(get(f, 6), 0), get(f, 7)));
        }
        s.overlay = 2;
        s.scroll = 0;
    }

    public static void gone() {
        if (Minecraft.getInstance().screen instanceof StationScreen) Minecraft.getInstance().setScreen(null);
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    @Override
    public void onClose() {
        send("st_close");
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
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

        // 머리: 블록 · 이름 · 부제 · 상태
        g.renderItem(block, x + 8, y + 7);
        g.drawString(font, name, x + 28, y + 6, TEXT, true);
        small(g, sub, x + 28, y + 17, GRAY, false);
        String st = clip(status, 150);
        g.drawString(font, st, x + W - 10 - font.width(st), y + 6, full ? RED : status.contains("쉬는") || status.contains("zZ") ? BLUE : GOLD, true);
        String sp = "속도 x" + rate + (active ? "" : " (멀어서 1/10)");
        small(g, sp, x + W - 10 - font.width(sp) / 2, y + 17, GRAY, false);
        // 진행 막대
        int bx = x + 8, bw = W - 16, by = y + 25;
        g.fill(bx, by, bx + bw, by + 4, 0xFF2A3342);
        g.fill(bx, by, bx + bw * Math.max(0, Math.min(100, pct)) / 100, by + 4, full ? RED : GREEN);

        int top = y + 34;
        drawWorkers(g, x + 8, top, 150, mx, my);
        if (kind == 1) drawCraft(g, x + 164, top, 148, mx, my);
        else drawProducts(g, x + 164, top, 148);
        drawStorage(g, x + 8, y + H - 34, W - 16, mx, my);

        if (overlay == 1) drawPick(g, x, y, mx, my);
        else if (overlay == 2) drawRecipes(g, x, y, mx, my);
        for (Runnable r : tips) r.run();
    }

    private void card(GuiGraphics g, int x, int y, int w, int h, boolean hi) {
        g.fill(x, y, x + w, y + h, hi ? CARD_HI : CARD);
        border(g, x, y, w, h, LINE);
    }

    private void title(GuiGraphics g, String s, int x, int y) {
        g.drawString(font, s, x, y, GOLD, true);
    }

    private void drawWorkers(GuiGraphics g, int x, int y, int w, int mx, int my) {
        title(g, "펠 " + workers.size() + "/" + slots, x, y);
        int cy = y + 11;
        for (int i = 0; i < Math.max(slots, workers.size()); i++) {
            boolean compact = Math.max(slots, workers.size()) > 3; // 4~5칸이면 카드를 줄여요
            int ch = compact ? 27 : 40;
            if (i < workers.size()) {
                Worker wk = workers.get(i);
                card(g, x, cy, w, ch, true);
                g.renderItem(wk.icon(), x + 5, cy + (compact ? 3 : 5));
                g.drawString(font, clip(wk.name(), w - 46), x + 25, cy + (compact ? 2 : 4), TEXT, true);
                if (!compact) small(g, clip(wk.sub(), (w - 30) * 2), x + 25, cy + 15, GRAY, false);
                int sc = wk.state().contains("zZ") ? BLUE : wk.state().contains("배고파") || wk.state().contains("부족") || wk.state().contains("가득") ? RED : GREEN;
                String state = wk.state() + (wk.pet() ? " ♥" : "") + (wk.food() ? " ★" : "");
                small(g, state, x + 25, cy + (compact ? 12 : 22), sc, false);
                // 배고픔 · 피로 막대
                int barY = cy + (compact ? 19 : 30);
                bar(g, x + 5, barY, (w - 10) / 2 - 2, wk.hunger(), wk.hunger() <= 20 ? RED : wk.hunger() <= 50 ? GOLD : GREEN, "배고픔 " + wk.hunger());
                bar(g, x + 5 + (w - 10) / 2 + 2, barY, (w - 10) / 2 - 2, wk.fatigue(), wk.fatigue() <= 30 ? RED : wk.fatigue() <= 60 ? GOLD : BLUE, "피로도 " + wk.fatigue());
                int idx = i;
                button(g, x + w - 18, cy + (compact ? 1 : 3), 14, compact ? 10 : 12, "✕", RED, mx, my, () -> send("st_out|" + idx));
            } else if (i < slots) {
                card(g, x, cy, w, ch, false);
                button(g, x + 4, cy + 4, w - 8, ch - 8, "+ 펠 배치하기", GREEN, mx, my, () -> send("st_pick"));
            }
            cy += ch + 3;
        }
    }

    private void bar(GuiGraphics g, int x, int y, int w, int val, int color, String label) {
        g.fill(x, y, x + w, y + 6, 0xFF2A3342);
        g.fill(x, y, x + w * Math.max(0, Math.min(100, val)) / 100, y + 6, color);
        small(g, label, x + w / 2 - font.width(label) / 4, y + 1, TEXT, false);
    }

    private void drawProducts(GuiGraphics g, int x, int y, int w) {
        title(g, kind == 2 ? "목장 생산품" : "생산품", x, y);
        small(g, seconds + "초마다 (속도 x1 기준)", x + w - font.width(seconds + "초마다 (속도 x1 기준)") / 2, y + 2, GRAY, false);
        int cy = y + 11;
        for (int i = 0; i < products.size(); i++) {
            Item it = products.get(i);
            card(g, x, cy, w, 22, false);
            g.renderItem(it.stack(), x + 4, cy + 3);
            g.renderItemDecorations(font, it.stack(), x + 4, cy + 3);
            g.drawString(font, clip(it.name(), w - 60), x + 24, cy + 7, TEXT, true);
            String c = productChance.get(i) + "%";
            g.drawString(font, c, x + w - 6 - font.width(c), cy + 7, GOLD, true);
            cy += 25;
        }
        for (String s : infoText) {
            card(g, x, cy, w, 16, false);
            small(g, clip(s, (w - 8) * 2), x + 4, cy + 6, TEXT, false);
            cy += 19;
        }
        if (products.isEmpty() && infoText.isEmpty()) small(g, "없음", x + 4, cy + 4, GRAY, false);
    }

    private void drawCraft(GuiGraphics g, int x, int y, int w, int mx, int my) {
        title(g, "만들 것", x, y);
        int cy = y + 11;
        card(g, x, cy, w, 26, true);
        if (recipe == null) {
            button(g, x + 4, cy + 4, w - 8, 18, "레시피 고르기", GOLD, mx, my, () -> send("st_recipes"));
        } else {
            g.renderItem(recipe.stack(), x + 5, cy + 5);
            g.renderItemDecorations(font, recipe.stack(), x + 5, cy + 5);
            g.drawString(font, clip(recipe.name(), w - 70), x + 25, cy + 5, TEXT, true);
            small(g, recipeSec + "초", x + 25, cy + 16, GRAY, false);
            button(g, x + w - 40, cy + 5, 36, 16, "바꾸기", GOLD, mx, my, () -> send("st_recipes"));
        }
        cy += 29;
        // 만들 개수
        if (recipe != null) {
            small(g, "만들 개수", x, cy + 5, GRAY, false);
            String v = goal <= 0 ? "계속" : made + " / " + goal;
            int bx = x + 30;
            button(g, bx, cy, 18, 14, "-10", GRAY, mx, my, () -> send("st_goal|" + Math.max(0, goal - 10)));
            button(g, bx + 20, cy, 14, 14, "-", GRAY, mx, my, () -> send("st_goal|" + Math.max(0, goal - 1)));
            int vw = 40;
            g.fill(bx + 36, cy, bx + 36 + vw, cy + 14, 0xFF10151E);
            g.drawString(font, v, bx + 36 + vw / 2 - font.width(v) / 2, cy + 3, goal > 0 && made >= goal ? GREEN : GOLD, true);
            button(g, bx + 38 + vw, cy, 14, 14, "+", GREEN, mx, my, () -> send("st_goal|" + (goal + 1)));
            button(g, bx + 54 + vw, cy, 18, 14, "+10", GREEN, mx, my, () -> send("st_goal|" + (goal + 10)));
            if (goal > 0) button(g, bx + 74 + vw, cy, x + w - (bx + 74 + vw), 14, "계속", GRAY, mx, my, () -> send("st_goal|0"));
            cy += 18;
        }
        // 재료
        for (int i = 0; i < ings.size(); i++) {
            Item it = ings.get(i);
            int left = goal > 0 ? Math.max(0, goal - made) : 1;
            int have = ingHave.get(i), need = it.stack().getCount() * Math.max(1, left);
            g.renderItem(it.stack(), x + 2, cy);
            String t = clip(it.name(), w - 70);
            g.drawString(font, t, x + 21, cy + 4, TEXT, false);
            String c = have + "/" + need;
            g.drawString(font, c, x + w - 4 - font.width(c), cy + 4, have >= need ? GREEN : RED, true);
            cy += 17;
        }
        cy += 2;
        // 재료 칸 9개
        small(g, "재료 칸 (클릭: 꺼내기)", x, cy, GRAY, false);
        cy += 6;
        int sz = 16;
        for (int i = 0; i < 9; i++) {
            int sx = x + i * sz;
            g.fill(sx, cy, sx + sz - 1, cy + sz - 1, 0xFF10151E);
            Item it = i < inputs.size() ? inputs.get(i) : null;
            if (it != null) {
                g.renderItem(it.stack(), sx, cy);
                g.renderItemDecorations(font, it.stack(), sx, cy);
                int idx = i;
                hits.add(new Hit(sx, cy, sz, sz, () -> send("st_in|" + idx)));
                if (mx >= sx && mx < sx + sz && my >= cy && my < cy + sz)
                    tips.add(() -> g.setTooltipForNextFrame(font, Component.literal(it.name() + " x" + it.stack().getCount()), mx, my));
            }
        }
        cy += sz + 3;
        button(g, x, cy, w, 16, "인벤토리에서 재료 넣기", GREEN, mx, my, () -> send("st_fill"));
    }

    private void drawStorage(GuiGraphics g, int x, int y, int w, int mx, int my) {
        int n = Math.max(5, storage.size());
        boolean big = n > 5;
        // 칸이 많으면 (낚시터) 작은 칸으로 두 줄
        int sz = big ? 17 : 24, gap = big ? 1 : 4;
        int perRow = big ? Math.max(1, (w - 70 - 76) / (sz + gap)) : 5;
        int rows = (n + perRow - 1) / perRow;
        int top = big ? y + 24 - rows * (sz + gap) : y;
        g.fill(x, top - 4, x + w, top - 3, LINE);
        g.drawString(font, full ? "보관함 가득!" : "보관함", x, top + 3, full ? RED : GOLD, true);
        if (big) small(g, n + "칸", x, top + 14, GRAY, false);
        int sx0 = x + 70;
        for (int i = 0; i < n; i++) {
            int sx = sx0 + (i % perRow) * (sz + gap), sy = top + (i / perRow) * (sz + gap);
            g.fill(sx, sy, sx + sz, sy + sz, 0xFF10151E);
            border(g, sx, sy, sz, sz, LINE);
            Item it = i < storage.size() ? storage.get(i) : null;
            if (it == null) continue;
            int off = (sz - 16) / 2;
            g.renderItem(it.stack(), sx + off, sy + off);
            g.renderItemDecorations(font, it.stack(), sx + off, sy + off);
            int idx = i;
            hits.add(new Hit(sx, sy, sz, sz, () -> send("st_take|" + idx)));
            if (mx >= sx && mx < sx + sz && my >= sy && my < sy + sz) {
                border(g, sx, sy, sz, sz, GOLD);
                tips.add(() -> g.setTooltipForNextFrame(font, Component.literal(it.name() + " x" + it.stack().getCount() + "  (클릭: 받기)"), mx, my));
            }
        }
        button(g, x + w - 70, y + 3, 70, 18, "모두 받기", GREEN, mx, my, () -> send("st_takeall"));
    }

    // ------------------------------------------------------------------ 겹창

    private void panel(GuiGraphics g, int x, int y, String t, int mx, int my) {
        g.fill(x - 1, y - 1, x + W + 1, y + H + 1, 0xC0000000);
        int px = x + 16, py = y + 14, pw = W - 32, ph = H - 28;
        g.fill(px, py, px + pw, py + ph, BG);
        border(g, px, py, pw, ph, GOLD);
        g.drawString(font, t, px + 8, py + 6, GOLD, true);
        hits.clear(); // 아래 버튼은 막기
        tips.clear();
        button(g, px + pw - 44, py + 3, 40, 14, "닫기", TEXT, mx, my, () -> overlay = 0);
    }

    private void drawPick(GuiGraphics g, int x, int y, int mx, int my) {
        panel(g, x, y, "배치할 펠 고르기", mx, my);
        int px = x + 24, py = y + 36, pw = W - 48;
        if (picks.isEmpty()) {
            g.drawString(font, "배치할 수 있는 펠이 없어요.", px, py + 4, GRAY, false);
            small(g, "이미 일하거나 원정 중인 펠, 레벨이 부족한 펠은 안 보여요.", px, py + 18, GRAY, false);
            return;
        }
        int per = 7;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, picks.size() - per)));
        for (int i = 0; i < per && scroll + i < picks.size(); i++) {
            Pick pk = picks.get(scroll + i);
            int cy = py + i * 25;
            boolean hover = mx >= px && mx < px + pw && my >= cy && my < cy + 22;
            card(g, px, cy, pw, 22, hover);
            if (hover) border(g, px, cy, pw, 22, GOLD);
            g.renderItem(pk.icon(), px + 3, cy + 3);
            g.drawString(font, clip(pk.name(), 110), px + 23, cy + 3, TEXT, true);
            small(g, clip(pk.sub(), 260), px + 23, cy + 14, GRAY, false);
            String f = "피로도 " + pk.fatigue();
            small(g, f, px + pw - 6 - font.width(f) / 2, cy + 4, pk.fatigue() <= 30 ? RED : GRAY, false);
            if (!pk.traits().isEmpty()) small(g, clip(pk.traits(), 120), px + pw - 6 - Math.min(60, font.width(pk.traits()) / 2), cy + 14, 0xFFD58CFF, false);
            String id = pk.id();
            hits.add(new Hit(px, cy, pw, 22, () -> {
                send("st_assign|" + id);
                overlay = 0;
            }));
        }
        if (picks.size() > per) small(g, "휠로 넘기기 (" + (scroll + 1) + "~" + Math.min(picks.size(), scroll + per) + " / " + picks.size() + ")", px, py + per * 25 + 2, GRAY, false);
    }

    private void drawRecipes(GuiGraphics g, int x, int y, int mx, int my) {
        panel(g, x, y, "만들 것 고르기", mx, my);
        int px = x + 24, py = y + 36, pw = W - 48;
        int cols = 2, rows = 6, cw = (pw - 4) / cols, chh = 26;
        int per = cols * rows;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, ((recipes.size() + cols - 1) / cols - rows) * cols)));
        for (int i = 0; i < per && scroll + i < recipes.size(); i++) {
            Recipe r = recipes.get(scroll + i);
            int cx = px + (i % cols) * (cw + 4), cy = py + (i / cols) * (chh + 2);
            boolean ok = r.state() == 0, on = r.id().equals(recipeId);
            boolean hover = mx >= cx && mx < cx + cw && my >= cy && my < cy + chh;
            card(g, cx, cy, cw, chh, hover && ok);
            if (on) border(g, cx, cy, cw, chh, GREEN);
            else if (hover && ok) border(g, cx, cy, cw, chh, GOLD);
            g.renderItem(r.result().stack(), cx + 4, cy + 5);
            g.renderItemDecorations(font, r.result().stack(), cx + 4, cy + 5);
            if (!ok) g.fill(cx + 4, cy + 5, cx + 20, cy + 21, 0xB01C2431);
            g.drawString(font, clip(r.result().name(), cw - 28), cx + 24, cy + 4, ok ? TEXT : GRAY, ok);
            String why = r.state() == 2 ? "연구 필요" : r.state() == 1 ? r.tier() + " 제작대 필요" : r.seconds() + "초";
            small(g, why, cx + 24, cy + 16, r.state() == 0 ? GRAY : RED, false);
            if (hover) {
                List<net.minecraft.util.FormattedCharSequence> tip = new ArrayList<>();
                tip.add(Component.literal(r.result().name()).withColor(0xE3B567).getVisualOrderText());
                for (Item ing : r.ings()) tip.add(Component.literal(" - " + ing.name() + " x" + ing.stack().getCount()).getVisualOrderText());
                tip.add(Component.literal(why).withColor(r.state() == 0 ? 0x7BD88F : 0xFF7A6B).getVisualOrderText());
                tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
            }
            if (ok) {
                String id = r.id();
                hits.add(new Hit(cx, cy, cw, chh, () -> {
                    send("st_recipe|" + id);
                    overlay = 0;
                }));
            }
        }
        if (recipes.isEmpty()) g.drawString(font, "레시피가 없어요.", px, py + 4, GRAY, false);
    }

    // ------------------------------------------------------------------ 도구

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int mx, int my, Runnable r) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF2E3B50 : CARD_HI);
        border(g, x, y, w, h, hover ? GOLD : LINE);
        g.drawString(font, label, x + w / 2 - font.width(label) / 2, y + (h - 8) / 2, color, true);
        hits.add(new Hit(x, y, w, h, r));
    }

    /** 반 크기 글씨. right = false 면 x 가 왼쪽 */
    private void small(GuiGraphics g, String s, int x, int y, int color, boolean right) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f, 0.5f);
        int w = font.width(s);
        g.drawString(font, s, right ? -w : 0, 0, color, false);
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
        if (overlay == 0) return false;
        int step = overlay == 2 ? 2 : 1;
        if (sy > 0) scroll = Math.max(0, scroll - step);
        else if (sy < 0) scroll += step;
        return true;
    }
}
