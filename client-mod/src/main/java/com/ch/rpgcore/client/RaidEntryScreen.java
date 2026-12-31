package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 입장 화면 (CH-Play)
 *  raid_open|ID|단계|보스|권장레벨|파티장?|오늘|최대|이름~uuid~상태;..|아이템,..|안내|제한초|페이지|전체|잠김|잠김글
 *  보스 그림: 리소스팩 assets/chplay/textures/gui/raid/<ID>.png (16:9, 없으면 기본 배경)
 */
public final class RaidEntryScreen extends Screen {

    private static final int GOLD = 0xFFE8C27A, TEXT = 0xFFEDE9F2, GRAY = 0xFF8D8798, FAINT = 0xFF5C5768, RED = 0xFFFF7A6B;

    private record Mate(String name, UUID id, String status) {}

    private String id = "", stage = "", boss = "", note = "", message = "";
    private int level, today, dailyMax, timeLimit, page = 1, pages = 1;
    private boolean locked;
    private String lockText = "";
    private String gearRec = "", gearMine = "";
    private int gearPenalty, overPenalty;
    private int lx, ly, lw2, lh2; // 왼쪽 그림 칸 (화살표 판정용)
    private boolean leader, sent, closing;
    private long messageAt;
    private final List<Mate> mates = new ArrayList<>();
    private record Rew(ItemStack stack, String name, String chance) {}

    private final List<Rew> rewards = new ArrayList<>();
    private int bx, by, bw, bh;
    private final long openedAt = System.currentTimeMillis();

    private RaidEntryScreen() {
        super(Component.literal("레이드"));
    }

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    private static int num(String s) {
        try { return Integer.parseInt(s.trim()); } catch (RuntimeException e) { return 0; }
    }

    static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        RaidEntryScreen s = mc.screen instanceof RaidEntryScreen x ? x : new RaidEntryScreen();
        s.id = get(p, 1);
        s.stage = strip(get(p, 2));
        s.boss = strip(get(p, 3));
        s.level = num(get(p, 4));
        s.leader = get(p, 5).equals("1");
        s.today = num(get(p, 6));
        s.dailyMax = num(get(p, 7));
        s.mates.clear();
        for (String m : get(p, 8).split(";")) {
            String[] a = m.split("~", -1);
            if (a.length < 3) continue;
            UUID u = null;
            try { u = UUID.fromString(a[1]); } catch (RuntimeException ignored) {}
            s.mates.add(new Mate(a[0], u, strip(a[2])));
        }
        s.rewards.clear();
        String rs = get(p, 9);
        if (rs.contains("~")) {
            // 새 형식: 모양~이름~확률 ¦ ...
            for (String e : rs.split("¦")) {
                String[] f = e.split("~", -1);
                if (f.length < 1 || f[0].isBlank()) continue;
                s.rewards.add(new Rew(ClientState.itemOf(f[0]), f.length > 1 ? f[1] : "", f.length > 2 ? f[2] : ""));
            }
        } else for (String k : rs.split(",")) {
            if (k.isBlank()) continue;
            Identifier rid = Identifier.tryParse(k.trim());
            Item it = rid == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(rid);
            if (it != Items.AIR) s.rewards.add(new Rew(new ItemStack(it), "", ""));
        }
        s.note = strip(get(p, 10));
        s.timeLimit = num(get(p, 11));
        s.page = Math.max(1, num(get(p, 12)));
        s.pages = Math.max(1, num(get(p, 13)));
        s.locked = get(p, 14).equals("1");
        s.lockText = strip(get(p, 15));
        s.gearRec = strip(get(p, 16));
        s.gearMine = strip(get(p, 17));
        s.gearPenalty = num(get(p, 18));
        s.overPenalty = num(get(p, 19));
        s.sent = false;
        if (mc.screen != s) mc.setScreen(s);
    }

    static void message(String[] p) {
        if (Minecraft.getInstance().screen instanceof RaidEntryScreen s) {
            s.message = strip(get(p, 1));
            s.messageAt = System.currentTimeMillis();
            s.sent = false;
        }
    }

    static void closeNow() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof RaidEntryScreen s) {
            s.closing = true;
            mc.setScreen(null);
        }
    }

    private static void send(String m) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(m));
    }

    @Override
    public void onClose() {
        if (!closing) send("raid_close");
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        long now = System.currentTimeMillis();
        float t = (now - openedAt) / 1000f;
        g.fill(0, 0, width, height, 0xB0000000);
        int W = Math.min(width - 24, 460), H = Math.min(height - 24, 260);
        int x = (width - W) / 2, y = (height - H) / 2;
        int lw = (int) (W * 0.70), rx = x + lw + 4, rw = W - lw - 4;

        // ---------- 왼쪽: 보스 그림
        g.fill(x - 1, y - 1, x + lw + 1, y + H + 1, 0xFF2A2633);
        Identifier img = Identifier.fromNamespaceAndPath("chplay", "textures/gui/raid/" + id + ".png");
        boolean hasImg = minecraft != null && minecraft.getResourceManager().getResource(img).isPresent();
        if (hasImg) {
            g.blit(RenderPipelines.GUI_TEXTURED, img, x, y, 0f, 0f, lw, H, lw, H);
        } else {
            g.fillGradient(x, y, x + lw, y + H, 0xFF0F1A22, 0xFF05070A);
            // 은은한 안개
            for (int i = 0; i < 40; i++) {
                double k = i / 40.0;
                int px = x + (int) ((Math.sin(t * 0.3 + i * 1.7) * 0.5 + 0.5) * lw);
                int py = y + (int) (H * 0.35 + Math.cos(t * 0.2 + i) * H * 0.15);
                g.fill(px, py, px + 30, py + 2, ((int) (18 * (1 - k)) << 24) | 0x6FD6E8);
            }
            String b = boss;
            g.pose().pushMatrix();
            g.pose().translate(x + lw / 2f, y + H * 0.36f);
            g.pose().scale(2f, 2f);
            g.drawString(font, b, -font.width(b) / 2, 0, 0x60D8E8F0, false);
            g.pose().popMatrix();
        }
        if (locked) {
            g.fill(x, y, x + lw, y + H, 0xB0000000);
            String lk = lockText.isEmpty() ? "🔒 잠김" : lockText;
            g.pose().pushMatrix();
            g.pose().translate(x + lw / 2f, y + H * 0.38f);
            g.pose().scale(1.4f, 1.4f);
            g.drawString(font, lk, -font.width(lk) / 2, 0, 0xFFFFB07A, true);
            g.pose().popMatrix();
        }
        // 아래 어둡게
        g.fillGradient(x, y + H - 90, x + lw, y + H, 0x00000000, 0xF0000000);
        // 페이지 · 화살표
        lx = x;
        ly = y;
        lw2 = lw;
        lh2 = H;
        String pg = page + " / " + pages;
        int pw = font.width(pg) + 12;
        g.fill(x + 6, y + 6, x + 6 + pw, y + 18, 0xB0000000);
        g.drawString(font, pg, x + 12, y + 8, 0xFFE8C27A, false);
        if (pages > 1) {
            arrow(g, x + 4, y + H / 2 - 14, true, mx, my);
            arrow(g, x + lw - 24, y + H / 2 - 14, false, mx, my);
        }
        int cy = y + H - 62;
        g.pose().pushMatrix();
        g.pose().translate(x + lw / 2f, cy);
        g.pose().scale(1.5f, 1.5f);
        g.drawString(font, stage, -font.width(stage) / 2, 0, GOLD, true);
        g.pose().popMatrix();
        small(g, boss + " · 기대 보상", x + lw / 2, cy + 15, GRAY, true);
        // 금줄
        g.fill(x + 10, cy + 22, x + lw - 10, cy + 23, 0xA0C9A25A);
        int dx = x + lw / 2;
        for (int i = 0; i < 3; i++) g.fill(dx - 3 + i, cy + 23 + i, dx + 4 - i, cy + 24 + i, 0xFFC9A25A);
        // 보상 칸
        int rx0 = x + 10, ry0 = cy + 30;
        for (int i = 0; i < rewards.size() && i < 10; i++) {
            int sx = rx0 + i * 24;
            g.fill(sx, ry0, sx + 22, ry0 + 22, 0xFF1A1820);
            g.fill(sx, ry0, sx + 22, ry0 + 1, 0xFF3A3546);
            Rew rew = rewards.get(i);
            g.renderItem(rew.stack(), sx + 3, ry0 + 3);
            if (mx >= sx && mx < sx + 22 && my >= ry0 && my < ry0 + 22 && !rew.name().isEmpty()) {
                String tip = rew.name() + (rew.chance().isEmpty() || rew.chance().equals("100") ? "" : "  ·  확률 " + rew.chance() + "%");
                g.setTooltipForNextFrame(font, Component.literal(tip), mx, my);
            }
        }

        // ---------- 오른쪽: 정보 · 파티원
        g.fillGradient(rx, y, rx + rw, y + H, 0xF01A1820, 0xF00E0D12);
        border(g, rx, y, rw, H, 0xFF2E2A38);
        // 문장 (동그라미)
        int ex = rx + rw / 2, ey = y + 30;
        ring(g, ex, ey, 22, 0xFF3A3546);
        ring(g, ex, ey, 18, 0xFF5A5070);
        ring(g, ex, ey, 14, 0xFF26222F);
        for (int r = 13; r >= 0; r--) ring(g, ex, ey, r, mix(0xFF2A2840, 0xFF14131C, r / 13f));
        g.fill(rx + 8, ey, ex - 26, ey + 1, 0xFF3A3546);
        g.fill(ex + 26, ey, rx + rw - 8, ey + 1, 0xFF3A3546);

        int iy = y + 62;
        g.fill(rx, iy, rx + rw, iy + 16, 0xFF201E28);
        if (!gearRec.isEmpty()) {
            g.drawString(font, "권장 장비", rx + 6, iy + 4, GRAY, false);
            g.drawString(font, gearRec, rx + rw - 6 - font.width(gearRec), iy + 4, TEXT, false);
            iy += 18;
            g.fill(rx, iy, rx + rw, iy + 16, 0xFF201E28);
            g.drawString(font, "내 장비", rx + 6, iy + 4, GRAY, false);
            String mine = gearMine + (gearPenalty > 0 ? " -" + gearPenalty + "%" : "");
            int col = gearPenalty > 0 ? 0xFFE05555 : 0xFF6FD67A;
            g.drawString(font, mine, rx + rw - 6 - font.width(mine), iy + 4, col, false);
            iy += 18;
            if (overPenalty > 0) {
                g.fill(rx, iy, rx + rw, iy + 16, 0xFF2A1A1E);
                g.drawString(font, "⚠ 오버밸런스", rx + 6, iy + 4, 0xFFFF6B6B, false);
                String ov = "-" + overPenalty + "%";
                g.drawString(font, ov, rx + rw - 6 - font.width(ov), iy + 4, 0xFFFF6B6B, false);
                iy += 18;
            }
        } else {
            g.drawString(font, "권장 장비 레벨", rx + 6, iy + 4, GRAY, false);
            String lv = String.valueOf(level);
            g.drawString(font, lv, rx + rw - 6 - font.width(lv), iy + 4, TEXT, false);
            iy += 18;
        }
        g.fill(rx, iy, rx + rw, iy + 16, 0xFF201E28);
        g.drawString(font, "파티원", rx + 6, iy + 4, GRAY, false);
        String cnt = mates.size() + "/4";
        g.drawString(font, cnt, rx + rw - 6 - font.width(cnt), iy + 4, TEXT, false);
        iy += 20;
        for (Mate m : mates) {
            face(g, m.id, rx + 6, iy, 18);
            g.drawString(font, clip(m.name, rw - 34), rx + 28, iy + 1, TEXT, false);
            small(g, clip(m.status, (rw - 34) * 2), rx + 28, iy + 11, GRAY, false);
            iy += 22;
        }

        // 안내
        int footY = y + H - 44;
        String info = "제한 " + (timeLimit / 60) + "분" + (dailyMax > 0 ? " · 오늘 클리어 " + today + "/" + dailyMax : "");
        small(g, info, rx + rw / 2, footY - 10, FAINT, true);
        boolean queueNote = note.contains("대기열");
        if (!note.isEmpty()) small(g, clip(note, (rw - 8) * 2), rx + rw / 2, footY - 2, queueNote ? GOLD : RED, true);

        // 입장 버튼
        bx = rx + 6;
        by = y + H - 34;
        bw = rw - 12;
        bh = 26;
        boolean on = leader && !sent && !locked;
        boolean hover = on && mx >= bx && mx < bx + bw && my >= by && my < by + bh;
        int top = on ? (hover ? 0xFFE0B86A : 0xFFC99A48) : 0xFF3A3640, bot = on ? (hover ? 0xFFA87830 : 0xFF8A6024) : 0xFF26232C;
        g.fillGradient(bx, by, bx + bw, by + bh, top, bot);
        border(g, bx, by, bw, bh, on ? 0xFFF2D08A : 0xFF4A4654);
        String label = locked ? "🔒 잠김" : sent ? "입장 중..." : !leader ? "파티장만 입장"
                : note.startsWith("대기열:") ? "곧 입장" : note.startsWith("대기열 ") ? "대기 중" : note.contains("대기열에 등록") ? "대기열 등록" : "입장하기";
        g.drawString(font, label, bx + bw / 2 - font.width(label) / 2, by + 9, on ? 0xFF2A1A08 : GRAY, false);

        // 알림
        if (!message.isEmpty() && now - messageAt < 3500) {
            String m = clip(message, W - 40);
            int mw = font.width(m) + 16, mxp = x + W / 2, myp = y + 8;
            g.fill(mxp - mw / 2, myp, mxp + mw / 2, myp + 14, 0xF0140C0C);
            border(g, mxp - mw / 2, myp, mw, 14, RED);
            g.drawString(font, m, mxp - font.width(m) / 2, myp + 3, 0xFFFFD6D0, false);
        }
        small(g, "◀ ▶ 또는 A · D 로 넘기기  ·  ESC 로 닫기", x + lw / 2, y + H - 8, FAINT, true);
    }

    private void arrow(GuiGraphics g, int ax, int ay, boolean left, int mx, int my) {
        boolean hv = mx >= ax && mx < ax + 20 && my >= ay && my < ay + 28;
        g.fill(ax, ay, ax + 20, ay + 28, hv ? 0xC0302A20 : 0x90000000);
        String t = left ? "◀" : "▶";
        g.drawString(font, t, ax + 10 - font.width(t) / 2, ay + 10, hv ? 0xFFFFE08A : 0xFFE8C27A, true);
    }

    private void flip(int dir) {
        if (pages <= 1) return;
        send("raid_page|" + (dir > 0 ? "+1" : "-1"));
        if (minecraft != null && minecraft.player != null)
            minecraft.player.playSound(net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, 0.3f, 1f);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        if (e.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT || e.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_A) {
            flip(-1);
            return true;
        }
        if (e.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT || e.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_D) {
            flip(1);
            return true;
        }
        return super.keyPressed(e);
    }

    private void face(GuiGraphics g, UUID id, int x, int y, int size) {
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF3A3546);
        PlayerInfo info = id == null || minecraft == null || minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(id);
        if (info != null) PlayerFaceRenderer.draw(g, info.getSkin(), x, y, size);
        else g.fill(x, y, x + size, y + size, 0xFF6A5A4A);
    }

    private static void ring(GuiGraphics g, int cx, int cy, int r, int c) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.round(Math.sqrt(r * r - dy * dy));
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, c);
        }
    }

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

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (pages > 1 && e.y() >= ly + lh2 / 2 - 14 && e.y() < ly + lh2 / 2 + 14) {
            if (e.x() >= lx + 4 && e.x() < lx + 24) {
                flip(-1);
                return true;
            }
            if (e.x() >= lx + lw2 - 24 && e.x() < lx + lw2 - 4) {
                flip(1);
                return true;
            }
        }
        if (leader && !sent && !locked && e.x() >= bx && e.x() < bx + bw && e.y() >= by && e.y() < by + bh) {
            sent = true;
            send("raid_enter|" + id);
            if (minecraft != null && minecraft.player != null)
                minecraft.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.2f, 1f);
            return true;
        }
        return super.mouseClicked(e, doubleClick);
    }
}
