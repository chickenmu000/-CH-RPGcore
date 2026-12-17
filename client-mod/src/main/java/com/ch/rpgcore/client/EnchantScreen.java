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
import java.util.Random;

/**
 * 소켓 인챈트 (CH-Play)
 *  서버: ench|열기|spec|이름|소켓수(-1 = 장비 아님)|소켓줄|개방비용|부여비용|결과|결과종류|빈칸수
 *    소켓줄: 종류¤이름¤색코드¤희귀도¤설명 (e 빈칸 · v 바닐라 · c 커스텀) 를 ¦ 로
 *    비용줄: 글¤됨 을 ¦ 로
 *  클라: ench_open · ench_apply · ench_close
 */
public final class EnchantScreen extends Screen {

    private static final int BG_TOP = 0xF41A1230, BG_BOT = 0xF40C0A16;
    private static final int EDGE = 0xFF6B4BA8, EDGE_SOFT = 0xFF3A2C5C;
    private static final int CARD = 0xFF1B1630, CARD_HI = 0xFF2A2248;
    private static final int TEXT = 0xFFEDE7FF, GRAY = 0xFF9A90B8, FAINT = 0xFF5E5578;
    private static final int PURPLE = 0xFFB98CFF, GOLD = 0xFFF2C86B, GREEN = 0xFF7BD88F, RED = 0xFFFF7A6B, BLUE = 0xFF7CC8FF;
    private static final String L = "¦", F = "¤";
    private static final int W = 340, H = 236;
    private static final String RUNES = "ᔑʖᓵ↸ᒷ⎓⊣⍑╎⋮ꖌꖎᒲリᑑ∷ᓭℸ⚍⍊∴⨅";

    private record Sock(char kind, String name, int color, String rarity, String desc, boolean locked) {}

    private record Cost(String text, boolean ok) {}

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private String name = "";
    private int sockets = -1, empty;
    private final List<Sock> socks = new ArrayList<>();
    private final List<Cost> openCost = new ArrayList<>(), applyCost = new ArrayList<>(), rerollCost = new ArrayList<>();
    private int locks, rerollable;
    private String result = "";
    private int resultColor = PURPLE;
    private long resultAt, burstAt;
    private boolean busy;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();
    private final long openedAt = System.currentTimeMillis();

    private EnchantScreen() {
        super(Component.literal("인챈트 테이블"));
    }

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static int num(String s) {
        try { return Integer.parseInt(s.trim()); } catch (RuntimeException e) { return 0; }
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    /** &코드 첫 색 */
    private static int colorOf(String code, int def) {
        if (code == null) return def;
        for (int i = 0; i + 1 < code.length(); i++) {
            if (code.charAt(i) != '&' && code.charAt(i) != '§') continue;
            return switch (Character.toLowerCase(code.charAt(i + 1))) {
                case '0' -> 0xFF000000; case '1' -> 0xFF0000AA; case '2' -> 0xFF00AA00; case '3' -> 0xFF00AAAA;
                case '4' -> 0xFFAA0000; case '5' -> 0xFFAA00AA; case '6' -> 0xFFFFAA00; case '7' -> 0xFFAAAAAA;
                case '8' -> 0xFF555555; case '9' -> 0xFF5555FF; case 'a' -> 0xFF55FF55; case 'b' -> 0xFF55FFFF;
                case 'c' -> 0xFFFF5555; case 'd' -> 0xFFFF55FF; case 'e' -> 0xFFFFFF55; case 'f' -> 0xFFFFFFFF;
                default -> def;
            };
        }
        return def;
    }

    public static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof EnchantScreen) && !get(p, 1).equals("1")) return;
        EnchantScreen s = mc.screen instanceof EnchantScreen x ? x : new EnchantScreen();
        try {
            s.busy = false;
            s.name = strip(get(p, 3));
            s.sockets = num(get(p, 4));
            s.socks.clear();
            String body = get(p, 5);
            if (!body.isEmpty()) for (String r : body.split(L, -1)) {
                String[] f = r.split(F, -1);
                if (f.length < 5 || f[0].isEmpty()) continue;
                s.socks.add(new Sock(f[0].charAt(0), strip(f[1]), colorOf(f[2], TEXT), f[3], strip(f[4]), f.length > 5 && f[5].equals("1")));
            }
            parseCost(get(p, 6), s.openCost);
            parseCost(get(p, 7), s.applyCost);
            String res = get(p, 8);
            if (!res.isEmpty()) {
                s.result = strip(res);
                boolean ok = get(p, 9).equals("ok");
                // 결과 글의 인챈트 색 (희귀도) 을 따라가요
                int c = PURPLE;
                int idx = res.indexOf("소켓에 ");
                if (ok && idx >= 0) c = colorOf(res.substring(idx), PURPLE);
                s.resultColor = ok ? c : RED;
                s.resultAt = System.currentTimeMillis();
                if (ok) s.burstAt = s.resultAt;
            }
            s.empty = num(get(p, 10));
            parseCost(get(p, 11), s.rerollCost);
            s.locks = num(get(p, 12));
            s.rerollable = num(get(p, 13));
        } catch (RuntimeException ignored) {
        }
        if (mc.screen != s) mc.setScreen(s);
    }

    private static void parseCost(String body, List<Cost> out) {
        out.clear();
        if (body.isEmpty()) return;
        for (String r : body.split(L, -1)) {
            String[] f = r.split(F, -1);
            if (f.length >= 2) out.add(new Cost(strip(f[0]), f[1].equals("1")));
        }
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    @Override
    public void onClose() {
        send("ench_close");
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private int tick;

    @Override
    public void tick() {
        // 손에 든 장비를 바꾸면 다시 받아요
        if (++tick % 10 == 0) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                int h = ItemStack.hashItemAndComponents(mc.player.getMainHandItem());
                if (h != lastHand) {
                    lastHand = h;
                    if (tick > 10) send("ench_refresh");
                }
            }
        }
    }

    private int lastHand = Integer.MIN_VALUE;

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        tips.clear();
        long now = System.currentTimeMillis();
        float t = (now - openedAt) / 1000f;
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x99000000);

        // 판
        g.fillGradient(x, y, x + W, y + H, BG_TOP, BG_BOT);
        border(g, x, y, W, H, EDGE);
        border(g, x + 2, y + 2, W - 4, H - 4, EDGE_SOFT);
        corner(g, x, y);
        corner(g, x + W - 6, y);
        corner(g, x, y + H - 6);
        corner(g, x + W - 6, y + H - 6);

        // 제목
        String title = "✦ 인챈트 테이블 ✦";
        int glow = lerp(PURPLE, GOLD, (float) (0.5 + 0.5 * Math.sin(t * 2)));
        g.drawString(font, title, x + W / 2 - font.width(title) / 2, y + 9, glow, true);
        small(g, "장비에 소켓을 열고, 소켓에 인챈트를 새겨요", x + W / 2, y + 21, GRAY, true);
        g.fill(x + 12, y + 29, x + W - 12, y + 30, EDGE_SOFT);

        Minecraft mc = Minecraft.getInstance();
        ItemStack hand = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();

        // ---------------- 왼쪽: 제단
        int ax = x + 14, ay = y + 38, aw = 112, ah = 112;
        g.fill(ax, ay, ax + aw, ay + ah, 0x66000000);
        border(g, ax, ay, aw, ah, EDGE_SOFT);
        int cx = ax + aw / 2, cy = ay + ah / 2 - 4;
        // 도는 룬 문자
        for (int i = 0; i < 12; i++) {
            double ang = t * 0.6 + i * Math.PI * 2 / 12;
            int rx = cx + (int) (Math.cos(ang) * 42) - 3, ry = cy + (int) (Math.sin(ang) * 42) - 4;
            int a = (int) (110 + 100 * Math.sin(t * 1.7 + i));
            String rune = String.valueOf(RUNES.charAt(i % RUNES.length()));
            g.drawString(font, rune, rx, ry, (a << 24) | 0xB98CFF, false);
        }
        // 빛 고리
        int pulse = (int) (40 + 30 * Math.sin(t * 3));
        g.fill(cx - 28, cy - 28, cx + 28, cy + 28, (pulse << 24) | 0x6B4BA8);
        g.fill(cx - 22, cy - 22, cx + 22, cy + 22, 0xCC120E22);
        border(g, cx - 22, cy - 22, 44, 44, EDGE);
        if (sockets >= 0 && !hand.isEmpty()) {
            float bob = (float) Math.sin(t * 2.2) * 2;
            g.pose().pushMatrix();
            g.pose().translate(cx - 18, cy - 18 + bob);
            g.pose().scale(2.25f, 2.25f);
            g.renderItem(hand, 0, 0);
            g.pose().popMatrix();
            if (mx >= cx - 22 && mx < cx + 22 && my >= cy - 22 && my < cy + 22) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                for (Component c : Screen.getTooltipFromItem(mc, hand)) tip.add(c.getVisualOrderText());
                tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
            }
        } else {
            g.drawString(font, "?", cx - font.width("?") / 2, cy - 4, FAINT, false);
        }
        // 성공 반짝이
        if (burstAt > 0 && now - burstAt < 1200) {
            float k = (now - burstAt) / 1200f;
            Random r = new Random(burstAt);
            for (int i = 0; i < 26; i++) {
                double ang = r.nextDouble() * Math.PI * 2;
                double sp = 20 + r.nextDouble() * 40;
                int px = cx + (int) (Math.cos(ang) * sp * k), py = cy + (int) (Math.sin(ang) * sp * k);
                int a = (int) (255 * (1 - k));
                int sz = r.nextBoolean() ? 2 : 1;
                g.fill(px, py, px + sz, py + sz, (a << 24) | (resultColor & 0xFFFFFF));
            }
        }
        String nm = sockets >= 0 ? clip(name, aw - 8) : "장비를 손에 드세요";
        g.drawString(font, nm, cx - font.width(nm) / 2, ay + ah - 20, sockets >= 0 ? TEXT : RED, true);
        String sub = sockets < 0 ? "무기 · 방어구 · 도구" : sockets == 0 ? "소켓 없음" : "소켓 " + sockets + "줄 · 빈칸 " + empty;
        small(g, sub, cx, ay + ah - 9, GRAY, true);

        // ---------------- 오른쪽: 소켓
        int sx = x + 136, sy = y + 38, sw = W - 136 - 14;
        g.drawString(font, "소켓", sx, sy, GOLD, true);
        small(g, "최대 5줄", sx + sw, sy + 2, FAINT, false, true);
        int ry = sy + 12;
        if (sockets <= 0) {
            g.fill(sx, ry, sx + sw, ry + 100, 0x44000000);
            border(g, sx, ry, sw, 100, EDGE_SOFT);
            String m = sockets < 0 ? "장비를 손에 든 채로 열어 주세요" : "아직 소켓이 없어요";
            g.drawString(font, m, sx + sw / 2 - font.width(m) / 2, ry + 40, GRAY, false);
            if (sockets == 0) small(g, "아래 '소켓 개방'으로 2~5줄을 열어요", sx + sw / 2, ry + 54, FAINT, true);
        } else {
            for (int i = 0; i < socks.size() && i < 5; i++) {
                drawSock(g, socks.get(i), i, sx, ry + i * 21, sw, mx, my, t);
            }
            // 아직 안 열린 줄
            for (int i = socks.size(); i < 5; i++) {
                int yy = ry + i * 21;
                g.fill(sx, yy, sx + sw, yy + 19, 0x33000000);
                dashed(g, sx, yy, sw, 19, 0xFF2A2440);
                small(g, "잠긴 소켓", sx + sw / 2, yy + 7, 0xFF3E3656, true);
            }
        }

        // ---------------- 아래: 버튼
        int by = y + H - 68, bw = (W - 28 - 12) / 3, bh = 58;
        boolean maxed = sockets >= 5;
        button(g, x + 14, by, bw, bh, "소켓 개방", maxed ? "이미 최대 (5줄)" : sockets <= 0 ? "2~5줄 랜덤" : "더 많은 줄 도전",
                openCost, EDGE, PURPLE, sockets >= 0 && !maxed, mx, my, () -> act("ench_open"));
        button(g, x + 14 + bw + 6, by, bw, bh, "인챈트 부여", sockets <= 0 ? "먼저 소켓을 여세요" : empty <= 0 ? "빈 소켓이 없어요" : "빈 소켓에 랜덤",
                applyCost, 0xFF3F6FA8, BLUE, sockets > 0 && empty > 0, mx, my, () -> act("ench_apply"));
        button(g, x + 14 + (bw + 6) * 2, by, bw, bh, "재부여", rerollable <= 0 ? "다시 뽑을 인챈트 없음" : "잠금 " + locks + "개 · " + rerollable + "줄 다시 뽑기",
                rerollCost, 0xFFA8823F, GOLD, sockets > 0 && rerollable > 0, mx, my, () -> act("ench_reroll"));

        // 결과 알림
        if (!result.isEmpty() && now - resultAt < 3500) {
            float k = Math.min(1, (now - resultAt) / 180f);
            float fade = now - resultAt > 2800 ? 1 - (now - resultAt - 2800) / 700f : 1;
            int a = (int) (230 * fade);
            String msg = clip(result, W - 40);
            int mw = font.width(msg) + 20;
            int mxp = x + W / 2, myp = y + 36;
            g.pose().pushMatrix();
            g.pose().translate(mxp, myp);
            float sc = 0.85f + 0.15f * k;
            g.pose().scale(sc, sc);
            g.fill(-mw / 2, -2, mw / 2, 12, (a << 24) | 0x0C0A16);
            border(g, -mw / 2, -2, mw, 14, (a << 24) | (resultColor & 0xFFFFFF));
            g.drawString(font, msg, -font.width(msg) / 2, 1, (Math.max(8, a) << 24) | (resultColor & 0xFFFFFF), true);
            g.pose().popMatrix();
        }

        for (Runnable r : tips) r.run();
    }

    private void act(String msg) {
        if (busy) return;
        busy = true;
        send(msg);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.2f, 1.2f);
    }

    private void drawSock(GuiGraphics g, Sock s, int i, int x, int y, int w, int mx, int my, float t) {
        boolean hover = mx >= x && mx < x + w - 18 && my >= y && my < y + 19;
        boolean filled = s.kind() != 'e';
        g.fill(x, y, x + w, y + 19, hover ? CARD_HI : CARD);
        border(g, x, y, w, 19, s.locked() ? GOLD : filled ? mix(s.color(), 0xFF000000, 0.45f) : EDGE_SOFT);
        g.fill(x, y, x + 2, y + 19, filled ? s.color() : FAINT);
        // 보석
        int gx = x + 7, gy = y + 4;
        gem(g, gx, gy, filled ? s.color() : 0xFF3E3656, filled, t + i);
        if (filled) {
            // 잠금 버튼
            int lx = x + w - 16, ly = y + 3;
            boolean lh = mx >= lx && mx < lx + 13 && my >= ly && my < ly + 13;
            g.fill(lx, ly, lx + 13, ly + 13, s.locked() ? 0xFF4A3A12 : lh ? 0xFF2E2848 : 0xFF141024);
            border(g, lx, ly, 13, 13, s.locked() ? GOLD : lh ? PURPLE : EDGE_SOFT);
            lock(g, lx + 3, ly + 2, s.locked() ? GOLD : lh ? TEXT : FAINT, s.locked());
            int idx = i;
            hits.add(new Hit(lx, ly, 13, 13, () -> send("ench_lock|" + idx)));
            if (lh) {
                List<FormattedCharSequence> lt = List.of(Component.literal(s.locked() ? "잠금 풀기" : "잠그기 (재부여 때 안 바뀌어요)").withColor(0xF2C86B).getVisualOrderText(),
                        Component.literal("잠글수록 재부여가 비싸져요").withColor(0x9A90B8).getVisualOrderText());
                int mx3 = mx, my3 = my;
                tips.add(() -> g.setTooltipForNextFrame(font, lt, mx3, my3));
            }
            g.drawString(font, clip(s.name(), w - 90), x + 22, y + 2, s.color(), true);
            small(g, clip(s.desc().isEmpty() ? "바닐라 인챈트" : s.desc(), (w - 26) * 2), x + 22, y + 12, GRAY, false);
            String tag = s.rarity();
            if (!tag.isEmpty()) {
                int tw = font.width(tag) / 2 + 6;
                int tx = x + w - tw - 20;
                g.fill(tx, y + 4, tx + tw, y + 11, mix(s.color(), 0xFF000000, 0.75f));
                small(g, tag, tx + tw / 2, y + 5, s.color(), true);
            }
        } else {
            g.drawString(font, "빈 소켓", x + 22, y + 6, FAINT, false);
        }
        if (hover && filled) {
            List<FormattedCharSequence> tip = new ArrayList<>();
            tip.add(Component.literal(s.name()).withColor(s.color() & 0xFFFFFF).getVisualOrderText());
            if (!s.rarity().isEmpty()) tip.add(Component.literal(s.rarity()).withColor(0x9A90B8).getVisualOrderText());
            if (!s.desc().isEmpty()) tip.add(Component.literal(s.desc()).withColor(0xEDE7FF).getVisualOrderText());
            int mx2 = mx, my2 = my;
            tips.add(() -> g.setTooltipForNextFrame(font, tip, mx2, my2));
        }
    }

    /** 작은 자물쇠 (7x9) */
    private static void lock(GuiGraphics g, int x, int y, int c, boolean closed) {
        // 고리
        g.fill(x + 1, y, x + 6, y + 1, c);
        g.fill(x + 1, y, x + 2, y + 4, c);
        if (closed) g.fill(x + 5, y, x + 6, y + 4, c);
        else g.fill(x + 5, y, x + 6, y + 2, c);
        // 몸통
        g.fill(x, y + 4, x + 7, y + 9, c);
        g.fill(x + 3, y + 5, x + 4, y + 7, 0xFF141024);
    }

    /** 작은 마름모 보석 */
    private static void gem(GuiGraphics g, int x, int y, int color, boolean filled, float t) {
        int dark = mix(color, 0xFF000000, 0.5f);
        for (int r = 0; r < 11; r++) {
            int half = r <= 5 ? r : 10 - r;
            if (filled) g.fill(x + 5 - half, y + r, x + 6 + half, y + r + 1, r < 5 ? color : dark);
            else {
                g.fill(x + 5 - half, y + r, x + 6 - half, y + r + 1, color);
                g.fill(x + 5 + half, y + r, x + 6 + half, y + r + 1, color);
            }
        }
        if (filled) {
            int a = (int) (120 + 120 * Math.sin(t * 3));
            g.fill(x + 4, y + 2, x + 5, y + 4, (Math.max(0, Math.min(255, a)) << 24) | 0xFFFFFF);
        }
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, String hint, List<Cost> cost,
                        int edge, int color, boolean enabled, int mx, int my, Runnable r) {
        boolean afford = cost.stream().allMatch(Cost::ok);
        boolean on = enabled && afford && !busy;
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        int bgTop = on ? (hover ? mix(edge, 0xFF000000, 0.35f) : mix(edge, 0xFF000000, 0.6f)) : 0xFF1A1726;
        g.fillGradient(x, y, x + w, y + h, bgTop, 0xFF0E0C18);
        border(g, x, y, w, h, on ? (hover ? color : edge) : 0xFF2E2A40);
        g.drawString(font, label, x + 8, y + 5, on ? color : FAINT, true);
        small(g, hint, x + 8, y + 15, enabled ? GRAY : RED, false);
        int cy = y + 23;
        int col = 0;
        for (Cost c : cost) {
            if (col >= 5) break;
            small(g, (c.ok() ? "✔ " : "✘ ") + clip(c.text(), (w - 14) * 2), x + 8, cy + col * 7, c.ok() ? GREEN : RED, false);
            col++;
        }
        if (on) hits.add(new Hit(x, y, w, h, r));
        else if (hover && enabled && !afford) {
            List<FormattedCharSequence> tip = List.of(Component.literal("비용이 모자라요").withColor(0xFF7A6B).getVisualOrderText());
            tips.add(() -> g.setTooltipForNextFrame(font, tip, mx, my));
        }
    }

    // ------------------------------------------------------------------ 도구

    private static void corner(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 6, y + 6, EDGE);
        g.fill(x + 2, y + 2, x + 4, y + 4, GOLD);
    }

    private static void dashed(GuiGraphics g, int x, int y, int w, int h, int c) {
        for (int i = 0; i < w; i += 4) {
            g.fill(x + i, y, x + Math.min(w, i + 2), y + 1, c);
            g.fill(x + i, y + h - 1, x + Math.min(w, i + 2), y + h, c);
        }
        for (int i = 0; i < h; i += 4) {
            g.fill(x, y + i, x + 1, y + Math.min(h, i + 2), c);
            g.fill(x + w - 1, y + i, x + w, y + Math.min(h, i + 2), c);
        }
    }

    private static int mix(int a, int b, float k) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        int r = (int) (ar + (br - ar) * k), gg = (int) (ag + (bg - ag) * k), bl = (int) (ab + (bb - ab) * k);
        return 0xFF000000 | (r << 16) | (gg << 8) | bl;
    }

    private static int lerp(int a, int b, float k) {
        return mix(a, b, Math.max(0, Math.min(1, k)));
    }

    private void small(GuiGraphics g, String s, int x, int y, int color, boolean center) {
        small(g, s, x, y, color, center, false);
    }

    private void small(GuiGraphics g, String s, int x, int y, int color, boolean center, boolean right) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f, 0.5f);
        int off = center ? -font.width(s) / 2 : right ? -font.width(s) : 0;
        g.drawString(font, s, off, 0, color, false);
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
}
