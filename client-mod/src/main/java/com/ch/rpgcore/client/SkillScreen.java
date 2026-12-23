package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 직업 스킬창 (CH-RPGcore 1.22+)
 *  왼쪽: 직업 스킬 목록 / 오른쪽 위: 스킬 칸 8개 + 프리셋 1·2·3 / 오른쪽 아래: 고른 스킬 정보 + 강화
 *  목록에서 칸으로 끌어다 놓거나, 스킬을 고르고 칸을 눌러서 장착. 칸끼리 끌면 자리 바꾸기, 밖으로 끌거나 우클릭하면 빼기.
 *
 *  skui|열기|직업키|직업이름|프리셋|스톤|골드|최대단계|칸8(~)|스킬들(;)
 */
public final class SkillScreen extends Screen {

    private record Sk(String name, char kind, int lv, String cd, String baseCd, String spec, List<String> desc,
                      String upD, String upC, String chance, int stone, long gold, String stat, String mul) {}

    private static final String[] LABELS = {"1", "2", "3", "4", "R", "F", "좌클릭", "우클릭"};
    private static final int TEXT = 0xFFE9E6EF, DIM = 0xFF9A96A6, FAINT = 0xFF5E5A6A, GOLD = 0xFFE8C27A,
            GREEN = 0xFF7BD88F, RED = 0xFFFF7A6B, BLUE = 0xFF7FB2FF, PURPLE = 0xFFC79BFF;

    // 서버가 보낸 값 (화면을 다시 열어도 남아 있게 static)
    private static String job = "NONE", jobName = "";
    private static int preset, stones, maxLv = 30;
    private static long gold;
    private static final String[] slots = new String[8];
    private static final List<Sk> list = new ArrayList<>();
    private static String selected;
    private static String flash = "";
    private static int flashColor = TEXT;
    private static long flashAt;

    private int scroll;
    // 그린 위치 (클릭 판정)
    private int lx, ly, lw, lh, rowH = 24;
    private final int[] sx = new int[8];
    private int sy, ss = 24;
    private final int[] tabX = new int[3];
    private int tabY, tabW = 30, tabH = 13;
    private int ubx, uby, ubw, ubh;
    // 끌기
    private String drag;
    private int dragFrom = -1;
    private double pressX, pressY;
    private boolean dragging;
    private long upSentAt;

    private SkillScreen() {
        super(Component.literal("스킬"));
    }

    private static void send(String m) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(m));
    }

    private static String get(String[] p, int i) {
        return i < p.length ? p[i] : "";
    }

    private static int num(String s) {
        try { return Integer.parseInt(s.trim()); } catch (RuntimeException e) { return 0; }
    }

    private static long lnum(String s) {
        try { return Long.parseLong(s.trim()); } catch (RuntimeException e) { return 0; }
    }

    static void show(String[] p) {
        boolean open = get(p, 1).equals("1");
        job = get(p, 2);
        jobName = get(p, 3);
        preset = num(get(p, 4));
        stones = num(get(p, 5));
        gold = lnum(get(p, 6));
        maxLv = Math.max(1, num(get(p, 7)));
        String[] sl = get(p, 8).split("~", -1);
        for (int i = 0; i < 8; i++) slots[i] = i < sl.length && !sl[i].equals("-") && !sl[i].isEmpty() ? sl[i] : null;
        list.clear();
        String all = get(p, 9);
        if (!all.isEmpty()) for (String e : all.split(";")) {
            String[] f = e.split("~", -1);
            if (f.length < 14) continue;
            List<String> desc = new ArrayList<>();
            for (String d : f[6].split("/")) if (!d.isBlank()) desc.add(d.trim());
            list.add(new Sk(f[0], f[1].isEmpty() ? 'N' : f[1].charAt(0), num(f[2]), f[3], f[4], f[5], desc,
                    f[7], f[8], f[9], num(f[10]), lnum(f[11]), f[12], f[13]));
        }
        if (selected == null || list.stream().noneMatch(s -> s.name.equals(selected)))
            selected = list.isEmpty() ? null : list.get(0).name;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof SkillScreen) return; // 열려 있으면 값만 바뀌어요
        if (open) mc.setScreen(new SkillScreen());
    }

    static void result(String[] p) {
        String r = get(p, 2);
        int lv = num(get(p, 3));
        switch (r) {
            case "ok" -> setFlash("강화 성공!  +" + lv, GREEN);
            case "fail" -> setFlash("강화 실패... 재료만 사라졌어요", RED);
            case "max" -> setFlash("이미 최대 단계예요", GOLD);
            case "stone" -> setFlash("어빌리티 스톤이 모자라요", RED);
            case "gold" -> setFlash("골드가 모자라요", RED);
            case "noeco" -> setFlash("서버에 골드(경제) 플러그인이 없어요", RED);
            default -> setFlash("지금 직업으로는 강화할 수 없어요", RED);
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            if (r.equals("ok")) mc.player.playSound(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 0.2f, 1.6f);
            else if (r.equals("fail")) mc.player.playSound(net.minecraft.sounds.SoundEvents.ITEM_BREAK.value(), 0.2f, 0.8f);
        }
    }

    static void message(String[] p) {
        setFlash(get(p, 1), RED);
    }

    private static void setFlash(String s, int c) {
        flash = s;
        flashColor = c;
        flashAt = System.currentTimeMillis();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ── 색 ────────────────────────────────────────────────────────────

    private static int jobColor() {
        return switch (job) {
            case "SWORD" -> 0xFFE0524A;
            case "PISTOL" -> 0xFF5FBF6A;
            case "STAFF" -> 0xFF5A8FE8;
            case "HARP" -> 0xFFE07AB8;
            default -> 0xFF8A8A96;
        };
    }

    private static int mix(int a, int b, float k) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * k) << 16) | ((int) (ag + (bg - ag) * k) << 8) | (int) (ab + (bb - ab) * k);
    }

    private static int kindColor(char k) {
        return switch (k) {
            case 'B' -> BLUE;
            case 'U' -> GOLD;
            case 'P' -> PURPLE;
            default -> DIM;
        };
    }

    private static String kindName(char k) {
        return switch (k) {
            case 'B' -> "기본공격";
            case 'U' -> "궁극기";
            case 'P' -> "패시브";
            default -> "일반";
        };
    }

    private static boolean allows(char kind, int slot) {
        return switch (kind) {
            case 'B' -> slot == 6;
            case 'U' -> slot == 5;
            case 'P' -> false;
            default -> slot <= 4 || slot == 7;
        };
    }

    private static Sk find(String name) {
        if (name == null) return null;
        for (Sk s : list) if (s.name.equals(name)) return s;
        return null;
    }

    private static String money(long v) {
        return String.format(Locale.ROOT, "%,d", v);
    }

    // ── 그리기 ────────────────────────────────────────────────────────

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xA0000000);
        int W = Math.min(width - 16, 460), H = Math.min(height - 16, 276);
        int x = (width - W) / 2, y = (height - H) / 2;
        int jc = jobColor();

        // 판
        g.fill(x - 2, y - 2, x + W + 2, y + H + 2, 0xFF0A090D);
        g.fill(x - 1, y - 1, x + W + 1, y + H + 1, mix(0xFF2A2633, jc, 0.35f));
        g.fillGradient(x, y, x + W, y + H, 0xFF17151D, 0xFF0E0D12);
        // 머리띠
        g.fillGradient(x, y, x + W, y + 22, mix(0xFF17151D, jc, 0.35f), 0xFF17151D);
        g.fill(x, y + 22, x + W, y + 23, mix(0xFF2A2633, jc, 0.5f));
        g.drawString(font, "스킬", x + 8, y + 7, TEXT, true);
        String jn = job.equals("NONE") ? "무기를 장비창에 껴 주세요" : jobName;
        g.drawString(font, jn, x + 8 + font.width("스킬") + 8, y + 7, job.equals("NONE") ? FAINT : jc, true);

        // 프리셋 탭
        tabY = y + 5;
        for (int i = 2; i >= 0; i--) {
            int tx = x + W - 8 - (3 - i) * (tabW + 3);
            tabX[i] = tx;
            boolean on = preset == i, hover = in(mx, my, tx, tabY, tabW, tabH);
            g.fill(tx, tabY, tx + tabW, tabY + tabH, on ? mix(0xFF1E1B26, jc, 0.55f) : hover ? 0xFF2A2633 : 0xFF1E1B26);
            border(g, tx, tabY, tabW, tabH, on ? jc : 0xFF3A3546);
            String t = "프리셋 " + (i + 1);
            small(g, t, tx + tabW / 2, tabY + 4, on ? 0xFFFFFFFF : DIM, true);
        }
        small(g, "직업마다 따로 저장", x + W - 8 - 3 * (tabW + 3) - 4 - font.width("직업마다 따로 저장") / 2, tabY + 4, FAINT, false);

        // ── 왼쪽: 스킬 목록
        lx = x + 6;
        ly = y + 28;
        lw = Math.min(190, (int) (W * 0.43));
        lh = H - 34;
        g.fill(lx, ly, lx + lw, ly + lh, 0xFF100F14);
        border(g, lx, ly, lw, lh, 0xFF26232E);
        int maxScroll = Math.max(0, list.size() * rowH - (lh - 4));
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        g.enableScissor(lx + 1, ly + 1, lx + lw - 1, ly + lh - 1);
        for (int i = 0; i < list.size(); i++) {
            Sk s = list.get(i);
            int ry = ly + 2 + i * rowH - scroll;
            if (ry + rowH < ly || ry > ly + lh) continue;
            boolean sel = s.name.equals(selected), hover = in(mx, my, lx, ry, lw, rowH) && my >= ly && my < ly + lh;
            boolean equipped = false;
            for (String n : slots) if (s.name.equals(n)) equipped = true;
            if (sel) g.fill(lx + 2, ry, lx + lw - 2, ry + rowH - 2, mix(0xFF100F14, jc, 0.28f));
            else if (hover) g.fill(lx + 2, ry, lx + lw - 2, ry + rowH - 2, 0xFF1C1A23);
            if (sel) g.fill(lx + 2, ry, lx + 4, ry + rowH - 2, jc);
            g.fill(lx + 7, ry + 1, lx + 27, ry + 21, kindColor(s.kind));
            g.fill(lx + 8, ry + 2, lx + 26, ry + 20, 0xFF0B0A0E);
            SkillIcons.draw(g, s.spec, lx + 9, ry + 3, 16);
            String nm = s.name + (s.lv > 0 ? "  +" + s.lv : "");
            g.drawString(font, clip(nm, lw - 44), lx + 31, ry + 3, equipped ? GREEN : TEXT, false);
            small(g, kindName(s.kind) + (s.kind == 'P' ? "  · 늘 켜져 있어요" : "  · " + s.cd + "초")
                    + (s.mul.equals("0") ? "" : "  · " + s.mul + "%"), lx + 31, ry + 14, kindColor(s.kind), false);
            if (equipped) small(g, "장착", lx + lw - 16, ry + 4, GREEN, true);
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int bh = Math.max(16, (lh - 4) * (lh - 4) / (list.size() * rowH));
            int by = ly + 2 + (int) ((lh - 4 - bh) * (scroll / (float) maxScroll));
            g.fill(lx + lw - 3, by, lx + lw - 1, by + bh, 0xFF4A4458);
        }
        if (list.isEmpty()) {
            small(g, "장비창에 무기를 끼면", lx + lw / 2, ly + lh / 2 - 8, DIM, true);
            small(g, "그 직업 스킬이 여기에 나와요", lx + lw / 2, ly + lh / 2, DIM, true);
        }

        // ── 오른쪽 위: 스킬 칸
        int rx = lx + lw + 8, rw = x + W - 6 - rx;
        int gap = Math.max(2, Math.min(6, (rw - 8 * ss) / 7));
        int barW = 8 * ss + 7 * gap;
        int bx = rx + (rw - barW) / 2;
        sy = ly + 12;
        small(g, "스킬 칸  ·  끌어다 놓거나, 스킬을 고르고 칸을 눌러요  ·  우클릭: 빼기", rx + rw / 2, ly + 1, FAINT, true);
        Sk dragSk = dragging ? find(drag) : null;
        for (int i = 0; i < 8; i++) {
            int cx = bx + i * (ss + gap);
            sx[i] = cx;
            int frame = i == 5 ? 0xFF8A6A2E : i == 6 ? 0xFF2E5A8A : 0xFF3A3546;
            boolean can = dragSk != null && allows(dragSk.kind, i);
            boolean hover = in(mx, my, cx, sy, ss, ss);
            if (can) frame = hover ? GREEN : mix(frame, GREEN, 0.5f);
            else if (hover) frame = mix(frame, 0xFFFFFFFF, 0.3f);
            g.fill(cx - 1, sy - 1, cx + ss + 1, sy + ss + 1, frame);
            g.fill(cx, sy, cx + ss, sy + ss, 0xFF0B0A0E);
            Sk s = find(slots[i]);
            if (s != null && !(dragging && dragFrom == i)) {
                SkillIcons.draw(g, s.spec, cx + 2, sy + 2, ss - 4);
                if (s.lv > 0) small(g, "+" + s.lv, cx + ss - 2 - font.width("+" + s.lv) / 2, sy + ss - 6, GOLD, false);
            } else if (slots[i] != null && s == null) {
                small(g, "?", cx + ss / 2, sy + ss / 2 - 2, RED, true);
            }
            small(g, LABELS[i], cx + ss / 2, sy + ss + 3, i == 5 ? GOLD : i == 6 ? BLUE : DIM, true);
        }

        // ── 오른쪽 아래: 고른 스킬
        int dy = sy + ss + 14;
        int dh = y + H - 6 - dy;
        g.fill(rx, dy, rx + rw, dy + dh, 0xFF100F14);
        border(g, rx, dy, rw, dh, 0xFF26232E);
        Sk s = find(selected);
        ubw = 0;
        if (s != null) {
            int ix = rx + 8, iy = dy + 8;
            g.fill(ix - 1, iy - 1, ix + 33, iy + 33, kindColor(s.kind));
            g.fill(ix, iy, ix + 32, iy + 32, 0xFF0B0A0E);
            SkillIcons.draw(g, s.spec, ix, iy, 32);
            g.drawString(font, s.name, ix + 40, iy + 2, TEXT, true);
            String lvText = "+" + s.lv + " / " + maxLv;
            g.drawString(font, lvText, rx + rw - 8 - font.width(lvText), iy + 2, s.lv >= maxLv ? GOLD : jc, true);
            small(g, kindName(s.kind)
                    + (s.kind == 'P' ? "" : "   쿨타임 " + s.cd + "초" + (s.cd.equals(s.baseCd) ? "" : " (기본 " + s.baseCd + "초)")),
                    ix + 40, iy + 16, kindColor(s.kind), false);
            boolean dmg = !s.mul.equals("0");
            small(g, (dmg ? s.stat + " 계수 " + s.mul + "%" + (s.upD.equals("0") ? "" : "  (단계마다 +" + s.upD + "%p)") : "피해 없음")
                    + (s.upC.equals("0") ? "" : "   쿨타임 단계마다 -" + s.upC + "%"), ix + 40, iy + 24, dmg ? 0xFFFFB86B : DIM, false);

            // 설명
            int ty = iy + 40;
            for (String d : s.desc) {
                for (FormattedCharSequence line : font.split(Component.literal(d), rw - 16)) {
                    if (ty > dy + dh - 62) break;
                    g.drawString(font, line, rx + 8, ty, 0xFFC9C5D3, false);
                    ty += 10;
                }
            }

            // 강화
            int by = dy + dh - 46;
            g.fill(rx + 6, by - 4, rx + rw - 6, by - 3, 0xFF26232E);
            boolean max = s.lv >= maxLv;
            if (max) {
                g.drawString(font, "최대 단계예요", rx + 8, by + 4, GOLD, true);
            } else {
                double ch;
                try { ch = Double.parseDouble(s.chance); } catch (RuntimeException e) { ch = 0; }
                int cc = ch >= 50 ? GREEN : ch >= 5 ? GOLD : RED;
                g.drawString(font, "+" + s.lv + " → +" + (s.lv + 1), rx + 8, by, TEXT, false);
                g.drawString(font, "성공 " + s.chance + "%", rx + 8 + font.width("+" + s.lv + " → +" + (s.lv + 1)) + 8, by, cc, false);
                boolean okStone = stones >= s.stone, okGold = gold >= s.gold;
                small(g, "어빌리티 스톤 " + s.stone + "개  (보유 " + stones + ")", rx + 8, by + 13, okStone ? DIM : RED, false);
                small(g, "골드 " + money(s.gold) + "  (보유 " + money(gold) + ")", rx + 8, by + 21, okGold ? DIM : RED, false);
                small(g, "실패하면 재료만 사라지고 단계는 그대로예요", rx + 8, by + 30, FAINT, false);
                // 버튼
                ubw = 64;
                ubh = 22;
                ubx = rx + rw - 8 - ubw;
                uby = by + 4;
                boolean can = okStone && okGold && System.currentTimeMillis() - upSentAt > 400;
                boolean hover = in(mx, my, ubx, uby, ubw, ubh);
                int c1 = can ? (hover ? 0xFFF0CF83 : 0xFFD9B260) : 0xFF3A3546;
                int c2 = can ? (hover ? 0xFFB68A3A : 0xFF9C7430) : 0xFF2A2633;
                g.fill(ubx - 1, uby - 1, ubx + ubw + 1, uby + ubh + 1, can ? 0xFF5A4318 : 0xFF1E1B26);
                g.fillGradient(ubx, uby, ubx + ubw, uby + ubh, c1, c2);
                g.drawString(font, "강화", ubx + ubw / 2 - font.width("강화") / 2, uby + 7, can ? 0xFF2A1C06 : FAINT, false);
            }
        } else {
            small(g, "스킬을 고르면 정보와 강화가 여기에 나와요", rx + rw / 2, dy + dh / 2, FAINT, true);
        }

        // 알림
        long age = System.currentTimeMillis() - flashAt;
        if (!flash.isEmpty() && age < 2200) {
            int a = age < 1700 ? 255 : (int) (255 * (2200 - age) / 500.0);
            int fw = font.width(flash) + 16;
            int fx = x + W / 2 - fw / 2, fy = y + H - 22;
            g.fill(fx, fy, fx + fw, fy + 16, (Math.max(8, a * 3 / 4) << 24) | 0x0B0A0E);
            g.drawString(font, flash, fx + 8, fy + 4, (Math.max(8, a) << 24) | (flashColor & 0xFFFFFF), false);
        }

        // 끌고 있는 아이콘
        if (dragging && dragSk != null) {
            SkillIcons.draw(g, dragSk.spec, mx - 10, my - 10, 20);
        }
        super.render(g, mx, my, pt);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static void border(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y, x + 1, y + h, c);
        g.fill(x + w - 1, y, x + w, y + h, c);
    }

    private void small(GuiGraphics g, String s, int x, int y, int color, boolean center) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.75f, 0.75f);
        g.drawString(font, s, center ? -font.width(s) / 2 : 0, 0, color, false);
        g.pose().popMatrix();
    }

    private String clip(String s, int w) {
        if (font.width(s) <= w) return s;
        while (!s.isEmpty() && font.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    // ── 입력 ──────────────────────────────────────────────────────────

    private int rowAt(double mx, double my) {
        if (!in(mx, my, lx, ly, lw, lh)) return -1;
        int i = (int) ((my - ly - 2 + scroll) / rowH);
        return i >= 0 && i < list.size() ? i : -1;
    }

    private int slotAt(double mx, double my) {
        for (int i = 0; i < 8; i++) if (in(mx, my, sx[i], sy, ss, ss)) return i;
        return -1;
    }

    private void click() {
        if (minecraft != null && minecraft.player != null)
            minecraft.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.2f, 1.2f);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        double mx = e.x(), my = e.y();
        int button = e.button();
        for (int i = 0; i < 3; i++) {
            if (in(mx, my, tabX[i], tabY, tabW, tabH)) {
                if (i != preset) {
                    send("sk_preset|" + i);
                    click();
                }
                return true;
            }
        }
        int slot = slotAt(mx, my);
        if (slot >= 0) {
            if (button == 1) {
                if (slots[slot] != null) {
                    send("sk_clear|" + slot);
                    click();
                }
                return true;
            }
            pressX = mx;
            pressY = my;
            drag = slots[slot];
            dragFrom = slot;
            dragging = false;
            return true;
        }
        int row = rowAt(mx, my);
        if (row >= 0) {
            Sk s = list.get(row);
            selected = s.name;
            pressX = mx;
            pressY = my;
            drag = s.kind == 'P' ? null : s.name;
            dragFrom = -1;
            dragging = false;
            return true;
        }
        if (ubw > 0 && in(mx, my, ubx, uby, ubw, ubh)) {
            Sk s = find(selected);
            if (s != null && System.currentTimeMillis() - upSentAt > 400 && stones >= s.stone && gold >= s.gold) {
                upSentAt = System.currentTimeMillis();
                send("sk_up|" + s.name);
                click();
            }
            return true;
        }
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (drag != null && !dragging && Math.abs(e.x() - pressX) + Math.abs(e.y() - pressY) > 4) dragging = true;
        return drag != null || super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        double mx = e.x(), my = e.y();
        int slot = slotAt(mx, my);
        if (dragging && drag != null) {
            Sk s = find(drag);
            if (slot >= 0 && dragFrom < 0) {
                if (s != null && allows(s.kind, slot)) {
                    send("sk_set|" + slot + "|" + drag);
                    click();
                } else if (s != null) setFlash(kindName(s.kind) + " 스킬은 그 칸에 넣을 수 없어요", RED);
            } else if (slot >= 0 && slot != dragFrom) {
                send("sk_swap|" + dragFrom + "|" + slot);
                click();
            } else if (slot < 0 && dragFrom >= 0) {
                send("sk_clear|" + dragFrom);
                click();
            }
        } else if (!dragging && dragFrom >= 0 && slot == dragFrom) {
            // 칸 클릭: 고른 스킬을 이 칸에, 아니면 칸의 스킬을 고르기
            Sk sel = find(selected);
            boolean inSlot = false;
            for (String n : slots) if (sel != null && sel.name.equals(n)) inSlot = true;
            if (sel != null && sel.kind != 'P' && !inSlot && allows(sel.kind, slot)) {
                send("sk_set|" + slot + "|" + sel.name);
                click();
            } else if (slots[slot] != null) {
                selected = slots[slot];
            } else if (sel != null && !allows(sel.kind, slot)) {
                setFlash(kindName(sel.kind) + " 스킬은 그 칸에 넣을 수 없어요", RED);
            }
        }
        boolean had = drag != null || dragFrom >= 0;
        drag = null;
        dragFrom = -1;
        dragging = false;
        return had || super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (in(mx, my, lx, ly, lw, lh)) {
            scroll -= (int) (sy * rowH);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }
}
