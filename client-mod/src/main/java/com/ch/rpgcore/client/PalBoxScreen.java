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

/**
 * 펠 보관함 (CH-Play /펠)
 *
 *  ┌ 펠 인벤토리 ─────────────────── 보관함 3/6 ┐
 *  │ ┌──────────────┐  ┌ 벌목      Lv 2 ┐ │
 *  │ │[등급] 레어    │  │ 채광            │ │
 *  │ │       촉새    │  │ ...             │ │
 *  │ │     (아이콘)   │  └────────────────┘ │
 *  │ │   귀엽습니다. │  [이름 바꾸기][놓아주기]│
 *  │ └──────────────┘                     │
 *  │ (펠)(펠)( )(🔒1,000)(🔒2,000) ...     │
 *  └──────────────────────────────────────┘
 *
 * 서버: palbox|칸|최대칸|잠긴칸가격,..|펠1|펠2|...
 *   펠 = id~이름~종류~희귀도(1~6)~희귀도이름~설명~포획일~배고픔~일하는곳~필요스피어~작업(이름:레벨,..)~아이콘~등급
 * 클라: palbox_buy · palbox_rename|id · palbox_release|id
 */
public final class PalBoxScreen extends Screen {

    private static final int BG = 0xF0141A24;
    private static final int CARD = 0xFF1C2431;
    private static final int CARD_HI = 0xFF243042;
    private static final int LINE = 0xFF34404F;
    private static final int GOLD = 0xFFE3B567;
    private static final int TEXT = 0xFFE8ECF2;
    private static final int GRAY = 0xFF6B7584;
    private static final int[] RARITY = {0xFFE8ECF2, 0xFFE8ECF2, 0xFF7BD88F, 0xFF6EC6FF, 0xFF7C8CFF, 0xFFC77DFF, 0xFFFFB347};
    private static final ItemStack[] WORK_ICON = {
            new ItemStack(Items.IRON_AXE), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.SWEET_BERRIES),
            new ItemStack(Items.WHEAT), new ItemStack(Items.FISHING_ROD), new ItemStack(Items.CRAFTING_TABLE)};

    private static final int W = 320, H = 246;
    private static final int PER_ROW = 8, ROWS = 2, SLOT = 28;

    private record Pal(String id, String name, String type, int rarity, String rarityName, String desc, String caught,
                       int hunger, String working, String need, List<String[]> works, ItemStack icon, int grade,
                       boolean mount, int speed, int level, String hungerCut, List<String[]> traits,
                       boolean walking, int affinity, int affinityPct, int fatigue, boolean sleeping) {}

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private int cap, max;
    private List<String> prices = List.of();
    private final List<Pal> pals = new ArrayList<>();
    private String selected;
    private int page;
    private String releaseArmed;
    private long releaseAt;
    private final List<Hit> hits = new ArrayList<>();

    private PalBoxScreen() {
        super(Component.literal("펠 인벤토리"));
    }

    /** 서버: palbox|... (열려 있으면 내용만 바꿔요) */
    public static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        PalBoxScreen s = mc.screen instanceof PalBoxScreen b ? b : new PalBoxScreen();
        try {
            s.cap = Integer.parseInt(p[1]);
            s.max = Integer.parseInt(p[2]);
            s.prices = p[3].isEmpty() ? List.of() : List.of(p[3].split(","));
            s.pals.clear();
            for (int i = 4; i < p.length; i++) {
                String[] f = p[i].split("~", -1);
                if (f.length < 13) continue;
                List<String[]> works = new ArrayList<>();
                for (String w : f[10].split(",")) {
                    String[] kv = w.split(":", -1);
                    if (kv.length == 2) works.add(kv);
                }
                ItemStack icon = f[11].isEmpty() ? new ItemStack(Items.NAME_TAG) : ClientState.itemOf(f[11]);
                boolean mount = f.length > 13 && f[13].equals("1");
                int speed = f.length > 14 ? parse(f[14], 0) : 0;
                int lv = f.length > 15 ? parse(f[15], 1) : 1;
                String cut = f.length > 16 ? f[16] : "0";
                List<String[]> traits = new ArrayList<>();
                if (f.length > 17 && !f[17].isEmpty()) for (String t : f[17].split(",")) {
                    String[] kv = t.split("\\^", -1);
                    if (kv.length >= 3) traits.add(kv);
                }
                s.pals.add(new Pal(f[0], f[1], f[2], parse(f[3], 1), f[4], f[5], f[6], parse(f[7], 100), f[8], f[9], works, icon,
                        parse(f[12], 1), mount, speed, lv, cut, traits,
                        f.length > 18 && f[18].equals("1"), f.length > 19 ? parse(f[19], 0) : 0, f.length > 20 ? parse(f[20], 0) : 0,
                        f.length > 21 ? parse(f[21], 0) : 0, f.length > 22 && f[22].equals("1")));
            }
        } catch (RuntimeException ignored) {
        }
        if (s.find(s.selected) == null) s.selected = s.pals.isEmpty() ? null : s.pals.get(0).id();
        if (mc.screen != s) mc.setScreen(s);
    }

    private static int parse(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (RuntimeException e) {
            return def;
        }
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
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x88000000);
        g.fill(x, y, x + W, y + H, BG);
        border(g, x, y, W, H, LINE);

        // 제목
        g.drawString(font, "펠 인벤토리", x + 10, y + 8, TEXT, true);
        String count = "보관함 " + pals.size() + "/" + cap;
        g.drawString(font, count, x + W - 10 - font.width(count), y + 8, pals.size() >= cap ? 0xFFFF7A6B : GOLD, true);
        g.fill(x + 8, y + 20, x + W - 8, y + 21, LINE);

        Pal sel = find(selected);
        drawCard(g, sel, x + 8, y + 26, 152, 142, mouseX, mouseY);
        drawWorks(g, sel, x + 166, y + 26, 146, mouseX, mouseY);

        // 구분선 + 보관함 칸
        int sy = y + 174;
        g.fill(x + 8, sy, x + W - 8, sy + 1, LINE);
        drawSlots(g, x, sy + 5, mouseX, mouseY);
    }

    private void drawCard(GuiGraphics g, Pal p, int x, int y, int w, int h, int mx, int my) {
        g.fill(x, y, x + w, y + h, CARD);
        border(g, x, y, w, h, LINE);
        if (p == null) {
            center(g, "잡은 펠이 없어요", x + w / 2, y + h / 2 - 10, GRAY);
            center(g, "야생 펠을 보고 Q 꾹", x + w / 2, y + h / 2 + 4, GRAY);
            return;
        }
        // 등급 칸 + 희귀도 · 이름 칸
        g.fill(x + 4, y + 4, x + 34, y + 30, CARD_HI);
        center(g, String.valueOf(p.grade()), x + 19, y + 9, TEXT);
        g.pose().pushMatrix();
        g.pose().translate(x + 19, y + 21);
        g.pose().scale(0.5f, 0.5f);
        String gl = "필요 스피어 등급";
        g.drawString(font, gl, -font.width(gl) / 2, 0, GRAY, false);
        g.pose().popMatrix();

        g.fill(x + 36, y + 4, x + w - 4, y + 30, CARD_HI);
        int rc = RARITY[Math.max(0, Math.min(6, p.rarity()))];
        g.drawString(font, p.rarityName(), x + 40, y + 6, rc, true);
        if (p.mount()) {
            String sp = "탑승 " + p.speed();
            g.drawString(font, sp, x + w - 6 - font.width(sp), y + 6, p.speed() >= 80 ? 0xFFFFB347 : p.speed() >= 50 ? 0xFF6EC6FF : GRAY, true);
        }
        g.fill(x + 38, y + 16, x + w - 6, y + 17, LINE);
        String lvs = "Lv." + p.level();
        g.drawString(font, Component.literal(clip(p.name(), w - 50 - font.width(lvs))), x + 40, y + 19, TEXT, true);
        g.drawString(font, lvs, x + w - 6 - font.width(lvs), y + 19, 0xFF6EC6FF, true);

        // 아이콘 (원 안에 크게)
        int cx = x + w / 2, cy = y + 66, r = 26;
        circle(g, cx, cy, r + 2, LINE);
        circle(g, cx, cy, r, 0xFF151C27);
        g.pose().pushMatrix();
        g.pose().translate(cx - 24, cy - 24);
        g.pose().scale(3f, 3f);
        g.renderItem(p.icon(), 0, 0);
        g.pose().popMatrix();

        // 설명 · 포획일 · 배고픔
        int ty = y + 98;
        // 특성 (작은 태그, 마우스를 올리면 효과)
        if (!p.traits().isEmpty()) {
            int tx = x + 6, tyy = ty;
            for (String[] t : p.traits()) {
                int col;
                try {
                    col = 0xFF000000 | Integer.parseInt(t[1], 16);
                } catch (RuntimeException e) {
                    col = TEXT;
                }
                int tw = font.width(t[0]) + 6;
                if (tx + tw > x + w - 4) break;
                g.fill(tx, tyy, tx + tw, tyy + 10, 0xCC10151E);
                g.fill(tx, tyy + 9, tx + tw, tyy + 10, col);
                g.drawString(font, t[0], tx + 3, tyy + 1, col, false);
                if (mx >= tx && mx < tx + tw && my >= tyy && my < tyy + 10) {
                    List<FormattedCharSequence> tip = new ArrayList<>();
                    tip.add(Component.literal(t[0]).withColor(col & 0xFFFFFF).getVisualOrderText());
                    tip.addAll(font.split(Component.literal(t[2]), 180));
                    g.setTooltipForNextFrame(font, tip, mx, my);
                }
                tx += tw + 3;
            }
        }
        if (!p.desc().isEmpty()) {
            List<FormattedCharSequence> lines = font.split(Component.literal(p.desc()), w - 12);
            for (int i = 0; i < Math.min(p.traits().isEmpty() ? 2 : 1, lines.size()); i++) {
                FormattedCharSequence l = lines.get(i);
                g.drawString(font, l, x + w - 6 - font.width(l), ty + (p.traits().isEmpty() ? 0 : 11) + i * 10, GOLD, true);
            }
        }
        ty += 21;
        small(g, "포획일: " + p.caught(), x + w - 6, ty, GRAY, true);
        String heart = "♥ " + p.affinity() + (p.affinity() >= 10 ? " MAX" : " (" + p.affinityPct() + "%)") + (p.walking() ? " · 산책 중" : "");
        small(g, heart, x + 6 + font.width(heart) / 4, ty, 0xFFFF8FC8, false);
        ty += 7;
        // 배고픔 막대
        int bx = x + 6, bw = w - 12;
        g.fill(bx, ty + 2, bx + bw, ty + 6, 0xFF2A3342);
        int fillW = bw * Math.max(0, Math.min(100, p.hunger())) / 100;
        g.fill(bx, ty + 2, bx + fillW, ty + 6, p.hunger() <= 20 ? 0xFFE5534B : p.hunger() <= 50 ? 0xFFF2C14E : 0xFF5CC46A);
        small(g, "배고픔 " + p.hunger() + "/100" + (p.hungerCut().equals("0") ? "" : " (-" + p.hungerCut() + "%)")
                + " · " + (p.sleeping() ? "zZ 자는 중" : "피로도 " + p.fatigue())
                + (p.working().isEmpty() ? "" : " · " + p.working()), x + w - 6, ty + 8, GRAY, true);
    }

    private void drawWorks(GuiGraphics g, Pal p, int x, int y, int w, int mx, int my) {
        for (int i = 0; i < 6; i++) {
            int ry = y + i * 17;
            String name = p != null && i < p.works().size() ? p.works().get(i)[0] : "-";
            int lv = p != null && i < p.works().size() ? parse(p.works().get(i)[1], 0) : 0;
            boolean on = lv > 0;
            g.fill(x, ry, x + w, ry + 16, on ? CARD_HI : CARD);
            g.renderItem(WORK_ICON[i], x + 3, ry);
            if (!on) g.fill(x + 3, ry, x + 19, ry + 16, 0xB01C2431);
            g.drawString(font, name, x + 24, ry + 4, on ? TEXT : GRAY, on);
            if (on) {
                String l = "Lv " + lv;
                g.drawString(font, l, x + w - 6 - font.width(l), ry + 4, TEXT, true);
            }
        }
        if (p == null) return;
        int by = y + 6 * 17 + 3;
        int bw = (w - 4) / 2;
        button(g, x, by, bw, 18, "이름 바꾸기", TEXT, mx, my, () -> send("palbox_rename|" + p.id()));
        boolean armed = p.id().equals(releaseArmed) && System.currentTimeMillis() - releaseAt < 3000;
        boolean busy = !p.working().isEmpty();
        int ww = p.mount() ? bw : w;
        int wx = p.mount() ? x + bw + 4 : x;
        if (p.mount()) {
            button(g, x, by + 21, bw, 18, busy ? "탈 수 없어요" : "탑승 (" + p.speed() + ")", busy ? GRAY : 0xFF7BD88F, mx, my, () -> {
                if (busy) return;
                send("palbox_ride|" + p.id());
                Minecraft.getInstance().setScreen(null);
            });
        }
        button(g, wx, by + 21, ww, 18, busy ? "일하는 중" : p.walking() ? "산책 끝내기" : "함께 산책", busy ? GRAY : 0xFFFF8FC8, mx, my, () -> {
            if (busy) return;
            send("palbox_walk|" + p.id());
            if (!p.walking()) Minecraft.getInstance().setScreen(null);
        });
        button(g, x + bw + 4, by, bw, 18, armed ? "한 번 더!" : "놓아주기", busy ? GRAY : 0xFFFF7A6B, mx, my, () -> {
            if (busy) return;
            if (armed) {
                send("palbox_release|" + p.id());
                releaseArmed = null;
            } else {
                releaseArmed = p.id();
                releaseAt = System.currentTimeMillis();
            }
        });
    }

    private void drawSlots(GuiGraphics g, int x, int y, int mx, int my) {
        int shown = Math.max(Math.min(max, cap + Math.max(1, Math.min(4, max - cap))), pals.size());
        int per = PER_ROW * ROWS;
        int pages = Math.max(1, (shown + per - 1) / per);
        page = Math.max(0, Math.min(page, pages - 1));
        int gap = 8;
        int rowW = PER_ROW * SLOT + (PER_ROW - 1) * gap;
        int x0 = x + (W - rowW) / 2;
        for (int i = 0; i < per; i++) {
            int idx = page * per + i;
            if (idx >= shown) break;
            int sx = x0 + (i % PER_ROW) * (SLOT + gap);
            int sy = y + (i / PER_ROW) * (SLOT + 8);
            int cx = sx + SLOT / 2, cy = sy + SLOT / 2;
            boolean hover = mx >= sx && mx < sx + SLOT && my >= sy && my < sy + SLOT;
            if (idx < pals.size()) {
                Pal p = pals.get(idx);
                boolean on = p.id().equals(selected);
                circle(g, cx, cy, SLOT / 2, on ? GOLD : hover ? 0xFF5A6678 : LINE);
                circle(g, cx, cy, SLOT / 2 - 2, on ? 0xFF2C3A50 : 0xFF151C27);
                g.renderItem(p.icon(), cx - 8, cy - 8);
                hits.add(new Hit(sx, sy, SLOT, SLOT, () -> selected = p.id()));
            } else if (idx < cap) {
                circle(g, cx, cy, SLOT / 2, LINE);
                circle(g, cx, cy, SLOT / 2 - 2, 0xFF151C27);
            } else {
                boolean next = idx == cap;
                circle(g, cx, cy, SLOT / 2, next && hover ? GOLD : LINE);
                circle(g, cx, cy, SLOT / 2 - 2, 0xFF10151E);
                lock(g, cx, cy, next ? 0xFFB8C2D0 : 0xFF566070);
                int pi = idx - cap;
                if (pi < prices.size()) small(g, prices.get(pi) + "G", cx, sy + SLOT + 1, next ? GOLD : GRAY, false);
                if (next) hits.add(new Hit(sx, sy, SLOT, SLOT, () -> send("palbox_buy")));
            }
        }
        if (pages > 1) {
            int ay = y + SLOT;
            if (page > 0) button(g, x + 6, ay - 8, 14, 16, "<", TEXT, mx, my, () -> page--);
            if (page < pages - 1) button(g, x + W - 20, ay - 8, 14, 16, ">", TEXT, mx, my, () -> page++);
        }
    }

    // ------------------------------------------------------------------ 도구

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int mx, int my, Runnable r) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF2E3B50 : CARD_HI);
        border(g, x, y, w, h, hover ? GOLD : LINE);
        center(g, label, x + w / 2, y + (h - 8) / 2, color);
        hits.add(new Hit(x, y, w, h, r));
    }

    private void center(GuiGraphics g, String s, int cx, int y, int color) {
        g.drawString(font, s, cx - font.width(s) / 2, y, color, true);
    }

    /** 반 크기 글씨. right = 오른쪽 맞춤, 아니면 가운데 */
    private void small(GuiGraphics g, String s, int x, int y, int color, boolean right) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f, 0.5f);
        int w = font.width(s);
        g.drawString(font, s, right ? -w : -w / 2, 0, color, false);
        g.pose().popMatrix();
    }

    private String clip(String s, int w) {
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

    private static void circle(GuiGraphics g, int cx, int cy, int r, int c) {
        for (int dy = -r; dy < r; dy++) {
            double yy = dy + 0.5;
            int dx = (int) Math.round(Math.sqrt(Math.max(0, r * r - yy * yy)));
            g.fill(cx - dx, cy + dy, cx + dx, cy + dy + 1, c);
        }
    }

    private static void lock(GuiGraphics g, int cx, int cy, int c) {
        // 고리
        g.fill(cx - 3, cy - 6, cx + 3, cy - 5, c);
        g.fill(cx - 4, cy - 5, cx - 2, cy - 1, c);
        g.fill(cx + 2, cy - 5, cx + 4, cy - 1, c);
        // 몸통
        g.fill(cx - 5, cy - 1, cx + 5, cy + 6, c);
        g.fill(cx - 1, cy + 1, cx + 1, cy + 4, 0xFF10151E);
    }

    // ------------------------------------------------------------------ 입력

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
        if (sy > 0 && page > 0) page--;
        else if (sy < 0) page++;
        return true;
    }
}
