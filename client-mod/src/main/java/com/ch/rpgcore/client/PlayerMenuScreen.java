package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 플레이어 메뉴 (CH-Play): 상대를 마우스 휠 클릭
 *  서버: pm|uuid|이름|별명|칭호|레벨|체력|최대체력|마을|커플|내돈|돈됨|전투력|인기도|남은횟수|하루횟수 · pm_msg|글|ok/fail
 *        pm_pop|uuid|인기도|남은횟수|하루횟수
 *  클라: pm_open|uuid · pm_money|uuid|금액 · pm_items|uuid · pm_party|uuid · pm_pop|uuid|up/down
 */
public final class PlayerMenuScreen extends Screen {

    private static final int W = 340, H = 214;
    private static final int TEXT = 0xFFEDE7FF, GRAY = 0xFF9A90B8, FAINT = 0xFF5E5578;
    private static final int GOLD = 0xFFF2C86B, BLUE = 0xFF7CC8FF, GREEN = 0xFF7BD88F, RED = 0xFFFF7A6B, PINK = 0xFFFF9AD5;
    private static final int EDGE = 0xFF4B5A8A, EDGE_SOFT = 0xFF232B48;

    private enum Mode { MENU, TRADE, INFO, MONEY }

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private UUID target;
    private String name = "", nick = "", title = "", village = "", partner = "";
    private int level, hp, maxHp;
    private long power = -1;
    private int pop, popLeft, popMax;
    private long popAt;
    private int popDelta;
    private long popClick;
    private long balance;
    private boolean eco;
    private Mode mode = Mode.MENU;
    private String amount = "";
    private boolean confirm;
    private String message = "";
    private boolean messageOk;
    private long messageAt;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();
    private final long openedAt = System.currentTimeMillis();

    private PlayerMenuScreen() {
        super(Component.literal("플레이어"));
    }

    // ------------------------------------------------------------------ 휠 클릭

    /** 시작 틱: 다른 플레이어를 보고 휠 클릭하면 메뉴 */
    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.screen != null) return;
        if (!(mc.hitResult instanceof EntityHitResult eh) || !(eh.getEntity() instanceof Player other) || other == mc.player) return;
        if (!mc.options.keyPickItem.consumeClick()) return;
        while (mc.options.keyPickItem.consumeClick()) { }
        send("pm_open|" + other.getUUID());
    }

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static int num(String s) {
        try { return Integer.parseInt(s.trim()); } catch (RuntimeException e) { return 0; }
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    public static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        PlayerMenuScreen s = new PlayerMenuScreen();
        try {
            s.target = UUID.fromString(get(p, 1));
        } catch (IllegalArgumentException e) {
            return;
        }
        s.name = get(p, 2);
        s.nick = strip(get(p, 3));
        s.title = strip(get(p, 4));
        s.level = num(get(p, 5));
        s.hp = num(get(p, 6));
        s.maxHp = Math.max(1, num(get(p, 7)));
        s.village = strip(get(p, 8));
        s.partner = strip(get(p, 9));
        try { s.balance = Long.parseLong(get(p, 10).trim()); } catch (RuntimeException ignored) {}
        s.eco = get(p, 11).equals("1");
        try { s.power = Long.parseLong(get(p, 12).trim()); } catch (RuntimeException ignored) { s.power = -1; }
        s.pop = num(get(p, 13));
        s.popLeft = num(get(p, 14));
        s.popMax = num(get(p, 15));
        mc.setScreen(s);
    }

    /** 인기도 바뀜 */
    public static void popUpdate(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof PlayerMenuScreen s)) return;
        if (!get(p, 1).equals(String.valueOf(s.target))) return;
        int np = num(get(p, 2));
        s.popDelta = np - s.pop;
        s.pop = np;
        s.popLeft = num(get(p, 3));
        s.popMax = num(get(p, 4));
        s.popAt = System.currentTimeMillis();
    }

    public static void message(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof PlayerMenuScreen s)) return;
        s.message = strip(get(p, 1));
        s.messageOk = get(p, 2).equals("ok");
        s.messageAt = System.currentTimeMillis();
        if (s.messageOk && s.mode == Mode.MONEY) {
            long a = 0;
            try { a = Long.parseLong(s.amount); } catch (RuntimeException ignored) {}
            s.balance = Math.max(0, s.balance - a);
            s.amount = "";
        }
        s.confirm = false;
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private String shown() {
        return nick.isEmpty() || nick.equalsIgnoreCase(name) ? name : nick;
    }

    private Player entity() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? null : mc.level.getPlayerByUUID(target);
    }

    private static String money(long v) {
        return NumberFormat.getIntegerInstance(java.util.Locale.KOREA).format(v);
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        tips.clear();
        long now = System.currentTimeMillis();
        float t = (now - openedAt) / 1000f;
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x99000000);
        g.fillGradient(x, y, x + W, y + H, 0xF4161C30, 0xF40A0D18);
        border(g, x, y, W, H, EDGE);
        border(g, x + 2, y + 2, W - 4, H - 4, EDGE_SOFT);

        // ---------------- 왼쪽: 캐릭터
        int lx = x + 10, ly = y + 10, lw = 110, lh = H - 20;
        g.fillGradient(lx, ly, lx + lw, ly + lh, 0xAA1E2744, 0xAA0E1222);
        border(g, lx, ly, lw, lh, EDGE_SOFT);
        // 발밑 빛
        int glow = (int) (50 + 30 * Math.sin(t * 2));
        g.fill(lx + 20, ly + lh - 52, lx + lw - 20, ly + lh - 49, (glow << 24) | 0x7CC8FF);
        Player e = entity();
        if (e != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, lx + 4, ly + 18, lx + lw - 4, ly + lh - 48,
                    52, 0.0625F, mx, my, e);
        } else {
            small(g, "멀리 있어서 안 보여요", lx + lw / 2, ly + 70, FAINT, true);
        }
        String nm = clip(shown(), lw - 8);
        g.drawString(font, nm, lx + lw / 2 - font.width(nm) / 2, ly + lh - 40, TEXT, true);
        if (!nick.isEmpty() && !nick.equalsIgnoreCase(name)) small(g, name, lx + lw / 2, ly + lh - 29, GRAY, true);
        if (!title.isEmpty()) {
            String tt = clip("[" + title + "]", (lw - 8) * 2);
            small(g, tt, lx + lw / 2, ly + lh - 21, GOLD, true);
        }
        small(g, "Lv." + level, lx + lw / 2, ly + lh - 12, BLUE, true);

        // ---------------- 오른쪽
        int rx = x + 130, ry = y + 10, rw = W - 140, rh = H - 20;
        switch (mode) {
            case MENU -> drawMenu(g, rx, ry, rw, rh, mx, my, t);
            case TRADE -> drawTrade(g, rx, ry, rw, rh, mx, my, t);
            case INFO -> drawInfo(g, rx, ry, rw, rh, mx, my, e);
            case MONEY -> drawMoney(g, rx, ry, rw, rh, mx, my, t);
        }

        // 알림
        if (!message.isEmpty() && now - messageAt < 3000) {
            float fade = now - messageAt > 2400 ? 1 - (now - messageAt - 2400) / 600f : 1;
            int a = (int) (230 * fade);
            String m = clip(message, W - 40);
            int mw = font.width(m) + 16, cx = x + W / 2, cy = y + H + 6;
            int col = messageOk ? GREEN : RED;
            g.fill(cx - mw / 2, cy, cx + mw / 2, cy + 14, (a << 24) | 0x0A0D18);
            border(g, cx - mw / 2, cy, mw, 14, (a << 24) | (col & 0xFFFFFF));
            g.drawString(font, m, cx - font.width(m) / 2, cy + 3, (Math.max(8, a) << 24) | (col & 0xFFFFFF), false);
        }
        for (Runnable r : tips) r.run();
    }

    private void header(GuiGraphics g, int x, int y, int w, String title, int color, boolean back, int mx, int my) {
        if (back) {
            boolean h = mx >= x && mx < x + 14 && my >= y && my < y + 12;
            g.drawString(font, "◀", x + 2, y + 2, h ? TEXT : GRAY, false);
            hits.add(new Hit(x, y, 14, 12, () -> {
                mode = mode == Mode.MONEY ? Mode.TRADE : Mode.MENU;
                confirm = false;
            }));
            g.drawString(font, title, x + 16, y + 2, color, true);
        } else g.drawString(font, title, x, y + 2, color, true);
        g.fill(x, y + 14, x + w, y + 15, EDGE_SOFT);
    }

    private void drawMenu(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float t) {
        header(g, x, y, w, "무엇을 할까요?", TEXT, false, mx, my);
        drawPop(g, x, y + 20, w, mx, my, t);
        y += 34;
        h -= 34;
        int ch = (h - 22 - 12) / 3;
        bigCard(g, x, y + 22, w, ch, new ItemStack(Items.EMERALD), "거래하기", "수락하면 둘 다 거래창 · 아이템 + 돈", GOLD, 0xFF4A3A16, mx, my, t,
                () -> send("pm_trade|" + target));
        bigCard(g, x, y + 22 + ch + 6, w, ch, new ItemStack(Items.SPYGLASS), "정보 보기", "레벨 · 장비 · 마을 · 커플", BLUE, 0xFF183A4A, mx, my, t,
                () -> mode = Mode.INFO);
        bigCard(g, x, y + 22 + (ch + 6) * 2, w, ch, new ItemStack(Items.TOTEM_OF_UNDYING), "파티 초대", "같이 사냥하고 레이드 가요 (최대 4명)", GREEN, 0xFF1A4A28, mx, my, t,
                () -> send("pm_party|" + target));
    }

    /** 인기도 줄: ♥ 점수 · 오늘 남은 횟수 · ▲ ▼ */
    private void drawPop(GuiGraphics g, int x, int y, int w, int mx, int my, float t) {
        int h = 28;
        g.fillGradient(x, y, x + w, y + h, 0xE03A1830, 0xE00A0D18);
        border(g, x, y, w, h, mix(PINK, 0xFF000000, 0.55f));
        long since = System.currentTimeMillis() - popAt;
        float pulse = since < 500 ? 1 + 0.35f * (1 - since / 500f) : 1;
        int col = pop > 0 ? PINK : pop < 0 ? 0xFF8A8494 : GRAY;
        g.pose().pushMatrix();
        g.pose().translate(x + 10, y + 7);
        g.pose().scale(1.4f * pulse, 1.4f * pulse);
        g.drawString(font, "♥", 0, 0, col, true);
        g.pose().popMatrix();
        g.drawString(font, String.valueOf(pop), x + 24, y + 6, col, true);
        small(g, "인기도", x + 24, y + 17, GRAY, false);
        if (since < 1200 && popDelta != 0) {
            int a = (int) (255 * (1 - since / 1200f));
            String d = popDelta > 0 ? "+" + popDelta : String.valueOf(popDelta);
            g.drawString(font, d, x + 30 + font.width(String.valueOf(pop)), y + 6 - (int) (since / 120), (Math.max(8, a) << 24) | ((popDelta > 0 ? GREEN : RED) & 0xFFFFFF), true);
        }
        // 남은 횟수 점
        int dx = x + 74;
        small(g, "오늘", dx, y + 6, FAINT, false);
        for (int i = 0; i < popMax; i++) {
            int cx = dx + i * 7, cy = y + 13;
            g.fill(cx, cy, cx + 5, cy + 5, i < popLeft ? PINK : 0xFF2A2438);
        }
        // 버튼
        int bw = 30, bh = 20, by = y + 4;
        int ux = x + w - bw * 2 - 8, dxb = x + w - bw - 4;
        popButton(g, ux, by, bw, bh, "▲", GREEN, 0xFF1A4A28, mx, my, "up");
        popButton(g, dxb, by, bw, bh, "▼", RED, 0xFF4A1A1E, mx, my, "down");
    }

    private void popButton(GuiGraphics g, int x, int y, int w, int h, String label, int color, int bg, int mx, int my, String dir) {
        boolean can = popLeft > 0;
        boolean hv = can && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fillGradient(x, y, x + w, y + h, can ? (hv ? mix(bg, color, 0.25f) : bg) : 0xFF1A1E26, 0xFF0A0D18);
        border(g, x, y, w, h, can ? (hv ? color : mix(color, 0xFF000000, 0.5f)) : 0xFF2A2E38);
        g.drawString(font, label, x + w / 2 - font.width(label) / 2, y + 6, can ? color : FAINT, true);
        if (hv) {
            String tip = dir.equals("up") ? "인기도 올리기" : "인기도 내리기";
            tips.add(() -> g.setTooltipForNextFrame(font, List.of(Component.literal(tip).getVisualOrderText(),
                    Component.literal("오늘 " + popLeft + "번 남았어요 · 익명이에요").getVisualOrderText()), mx, my));
        }
        if (can) hits.add(new Hit(x, y, w, h, () -> {
            long now = System.currentTimeMillis();
            if (now - popClick < 400) return;
            popClick = now;
            send("pm_pop|" + target + "|" + dir);
        }));
    }

    private void drawTrade(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float t) {
        header(g, x, y, w, "거래하기", GOLD, true, mx, my);
        int ch = (h - 30) / 2 - 4;
        if (eco) bigCard(g, x, y + 22, w, ch, new ItemStack(Items.EMERALD), "돈 보내기", "가진 돈 " + money(balance) + "원", GREEN, 0xFF1A4A28, mx, my, t,
                () -> {
                    mode = Mode.MONEY;
                    amount = "";
                    confirm = false;
                });
        else bigCard(g, x, y + 22, w, ch, new ItemStack(Items.BARRIER), "돈 보내기", "돈 기능이 꺼져 있어요", FAINT, 0xFF202028, mx, my, t, null);
        bigCard(g, x, y + 22 + ch + 8, w, ch, new ItemStack(Items.CHEST), "아이템 보내기", "상자에 넣고 보내요", PINK, 0xFF4A1A3A, mx, my, t,
                () -> send("pm_items|" + target));
    }

    private void drawInfo(GuiGraphics g, int x, int y, int w, int h, int mx, int my, Player e) {
        header(g, x, y, w, "정보", BLUE, true, mx, my);
        int yy = y + 22;
        row(g, x, yy, w, "레벨", String.valueOf(level), BLUE);
        yy += 16;
        if (power >= 0) {
            row(g, x, yy, w, "전투력", String.format("%,d", power), GOLD);
            yy += 16;
        }
        // 체력 막대
        g.drawString(font, "체력", x + 6, yy + 2, GRAY, false);
        int bx = x + 50, bw = w - 60;
        g.fill(bx, yy + 3, bx + bw, yy + 9, 0xFF2A1416);
        g.fill(bx, yy + 3, bx + (int) (bw * Math.min(1, hp / (double) maxHp)), yy + 9, 0xFFE0485A);
        small(g, hp + " / " + maxHp, bx + bw / 2, yy + 4, TEXT, true);
        yy += 16;
        row(g, x, yy, w, "인기도", "♥ " + pop, pop > 0 ? PINK : pop < 0 ? 0xFF8A8494 : GRAY);
        yy += 16;
        row(g, x, yy, w, "마을", village.isEmpty() ? "없음" : village, village.isEmpty() ? FAINT : GOLD);
        yy += 16;
        row(g, x, yy, w, "커플", partner.isEmpty() ? "없음" : partner, partner.isEmpty() ? FAINT : PINK);
        yy += 16;
        row(g, x, yy, w, "칭호", title.isEmpty() ? "없음" : title, title.isEmpty() ? FAINT : GOLD);
        yy += 22;
        g.drawString(font, "장비", x + 6, yy, GRAY, false);
        yy += 12;
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
        for (int i = 0; i < slots.length; i++) {
            int sx = x + 6 + i * 31, sy = yy;
            g.fill(sx, sy, sx + 26, sy + 26, 0xFF141A2C);
            border(g, sx, sy, 26, 26, EDGE_SOFT);
            ItemStack it = e == null ? ItemStack.EMPTY : e.getItemBySlot(slots[i]);
            if (!it.isEmpty()) {
                g.renderItem(it, sx + 5, sy + 5);
                g.renderItemDecorations(font, it, sx + 5, sy + 5);
                if (mx >= sx && mx < sx + 26 && my >= sy && my < sy + 26) {
                    Minecraft mc = Minecraft.getInstance();
                    List<FormattedCharSequence> tip = new ArrayList<>();
                    for (Component c : Screen.getTooltipFromItem(mc, it)) tip.add(c.getVisualOrderText());
                    tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
                }
            }
        }
    }

    private void row(GuiGraphics g, int x, int y, int w, String k, String v, int color) {
        g.fill(x, y, x + w, y + 13, 0x44000000);
        g.drawString(font, k, x + 6, y + 3, GRAY, false);
        String vv = clip(v, w - 60);
        g.drawString(font, vv, x + w - 6 - font.width(vv), y + 3, color, false);
    }

    private static final long[] QUICK = {100, 1000, 10000, 100000};

    private void drawMoney(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float t) {
        header(g, x, y, w, "돈 보내기", GREEN, true, mx, my);
        small(g, "받는 사람 " + shown(), x + 4, y + 20, GRAY, false);
        small(g, "가진 돈 " + money(balance) + "원", x + w - 4 - font.width("가진 돈 " + money(balance) + "원") / 2, y + 20, GOLD, false);
        // 금액 칸
        int fx = x, fy = y + 30, fw = w, fh = 26;
        g.fill(fx, fy, fx + fw, fy + fh, 0xFF0C1020);
        border(g, fx, fy, fw, fh, GREEN);
        long a = parse();
        String shownAmt = amount.isEmpty() ? "0" : money(a);
        boolean caret = ((System.currentTimeMillis() / 500) % 2) == 0;
        g.pose().pushMatrix();
        g.pose().translate(fx + fw - 26, fy + 8);
        g.pose().scale(1.5f, 1.5f);
        String amt = shownAmt + (caret ? "_" : " ");
        g.drawString(font, amt, -font.width(amt), 0, amount.isEmpty() ? FAINT : TEXT, true);
        g.pose().popMatrix();
        g.drawString(font, "원", fx + fw - 14, fy + 10, GRAY, false);
        small(g, "숫자 키로 입력 · ← 지우기", fx + 4, fy + fh + 3, FAINT, false);

        // 빠른 버튼
        int qy = fy + fh + 12, qw = (w - 3 * 4) / 4;
        for (int i = 0; i < QUICK.length; i++) {
            long q = QUICK[i];
            int qx = x + i * (qw + 4);
            boolean hv = mx >= qx && mx < qx + qw && my >= qy && my < qy + 16;
            g.fill(qx, qy, qx + qw, qy + 16, hv ? 0xFF22304A : 0xFF141A2C);
            border(g, qx, qy, qw, 16, hv ? GREEN : EDGE_SOFT);
            String lbl = "+" + (q >= 10000 ? (q / 10000) + "만" : money(q));
            g.drawString(font, lbl, qx + qw / 2 - font.width(lbl) / 2, qy + 4, hv ? GREEN : TEXT, false);
            hits.add(new Hit(qx, qy, qw, 16, () -> {
                amount = String.valueOf(Math.min(999_999_999_999L, parse() + q));
                confirm = false;
            }));
        }
        int ay = qy + 20;
        int hw = (w - 4) / 2;
        smallButton(g, x, ay, hw, 14, "전부", mx, my, () -> {
            amount = String.valueOf(balance);
            confirm = false;
        });
        smallButton(g, x + hw + 4, ay, hw, 14, "지우기", mx, my, () -> {
            amount = "";
            confirm = false;
        });

        // 보내기
        int sy = y + h - 34;
        boolean can = a > 0 && a <= balance;
        boolean hv = can && mx >= x && mx < x + w && my >= sy && my < sy + 30;
        int col = confirm ? GOLD : GREEN;
        g.fillGradient(x, sy, x + w, sy + 30, can ? (hv ? 0xFF2E6A3E : 0xFF1E4A2A) : 0xFF1A1E26, 0xFF0C1410);
        border(g, x, sy, w, 30, can ? (hv ? col : 0xFF3A7A4A) : 0xFF2A2E38);
        String lbl = !can ? (a > balance ? "돈이 모자라요" : "금액을 입력하세요")
                : confirm ? "정말 " + money(a) + "원을 보낼까요? (한 번 더)" : money(a) + "원 보내기";
        g.drawString(font, lbl, x + w / 2 - font.width(lbl) / 2, sy + 11, can ? col : FAINT, true);
        if (can) hits.add(new Hit(x, sy, w, 30, this::submit));
    }

    private void submit() {
        long a = parse();
        if (a <= 0 || a > balance) return;
        if (!confirm) {
            confirm = true;
            return;
        }
        confirm = false;
        send("pm_money|" + target + "|" + a);
    }

    private long parse() {
        try { return amount.isEmpty() ? 0 : Long.parseLong(amount); } catch (RuntimeException e) { return 0; }
    }

    private void bigCard(GuiGraphics g, int x, int y, int w, int h, ItemStack icon, String title, String sub,
                         int color, int bg, int mx, int my, float t, Runnable r) {
        boolean hv = r != null && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fillGradient(x, y, x + w, y + h, (0xE0 << 24) | (bg & 0xFFFFFF), 0xE00A0D18);
        border(g, x, y, w, h, hv ? color : mix(color, 0xFF000000, 0.55f));
        if (hv) {
            int sweep = (int) ((t * 60) % (w + 30)) - 15;
            for (int i = 0; i < 12; i++) {
                int sx = x + sweep + i;
                if (sx > x && sx < x + w - 1) g.fill(sx, y + 1, sx + 1, y + 2, ((int) (120 * (1 - i / 12f)) << 24) | 0xFFFFFF);
            }
        }
        float bob = hv ? (float) Math.sin(t * 5) * 1.5f : 0;
        g.pose().pushMatrix();
        g.pose().translate(x + 12, y + h / 2f - 12 + bob);
        g.pose().scale(1.5f, 1.5f);
        g.renderItem(icon, 0, 0);
        g.pose().popMatrix();
        g.drawString(font, title, x + 44, y + h / 2 - 9, r == null ? FAINT : color, true);
        small(g, sub, x + 44, y + h / 2 + 3, r == null ? FAINT : GRAY, false);
        if (hv) g.drawString(font, "➜", x + w - 14 + (int) (Math.sin(t * 6) * 2), y + h / 2 - 4, color, false);
        if (r != null) hits.add(new Hit(x, y, w, h, r));
    }

    private void smallButton(GuiGraphics g, int x, int y, int w, int h, String label, int mx, int my, Runnable r) {
        boolean hv = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hv ? 0xFF22304A : 0xFF141A2C);
        border(g, x, y, w, h, hv ? TEXT : EDGE_SOFT);
        small(g, label, x + w / 2, y + 4, hv ? TEXT : GRAY, true);
        hits.add(new Hit(x, y, w, h, r));
    }

    // ------------------------------------------------------------------ 입력

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (mode == Mode.MONEY) {
            int k = event.key();
            int d = -1;
            if (k >= GLFW.GLFW_KEY_0 && k <= GLFW.GLFW_KEY_9) d = k - GLFW.GLFW_KEY_0;
            else if (k >= GLFW.GLFW_KEY_KP_0 && k <= GLFW.GLFW_KEY_KP_9) d = k - GLFW.GLFW_KEY_KP_0;
            if (d >= 0) {
                if (amount.length() < 12 && !(amount.isEmpty() && d == 0)) amount += d;
                confirm = false;
                return true;
            }
            if (k == GLFW.GLFW_KEY_BACKSPACE) {
                if (!amount.isEmpty()) amount = amount.substring(0, amount.length() - 1);
                confirm = false;
                return true;
            }
            if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
                submit();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (Hit h : new ArrayList<>(hits)) {
            if (h.in(event.x(), event.y())) {
                h.action().run();
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null) mc.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.2f, 1.3f);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    // ------------------------------------------------------------------ 도구

    private static int mix(int a, int b, float k) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * k) << 16) | ((int) (ag + (bg - ag) * k) << 8) | (int) (ab + (bb - ab) * k);
    }

    private void small(GuiGraphics g, String s, int x, int y, int color, boolean center) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f, 0.5f);
        g.drawString(font, s, center ? -font.width(s) / 2 : 0, 0, color, false);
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
}
