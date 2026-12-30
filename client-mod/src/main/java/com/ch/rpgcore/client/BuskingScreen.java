package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** 버스킹 메뉴 (B키): 관객 = 박수 · 팁 / 공연자 = 나가기 · 끝내기 */
public final class BuskingScreen extends Screen {

    private static final int W = 220, H = 150;
    private static final int PINK = 0xFFFF8FB8, GOLD = 0xFFF2C14E, TEXT = 0xFFE8ECF2, GRAY = 0xFF8A94A3, RED = 0xFFFF7A6B, LINE = 0xFF4A3A5A;

    private record Hit(int x, int y, int w, int h, Runnable r) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private final List<Hit> hits = new ArrayList<>();
    private EditBox amount;
    private long armedAt;
    private long opened = System.currentTimeMillis();

    public BuskingScreen() {
        super(Component.literal("버스킹"));
    }

    public static void open() {
        if (BuskingHud.state == null) return;
        Minecraft.getInstance().setScreen(new BuskingScreen());
    }

    private static void send(String m) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(m));
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        String old = amount == null ? "" : amount.getValue();
        amount = new EditBox(font, x + 12, y + 104, 110, 16, Component.literal("금액"));
        amount.setMaxLength(9);
        amount.setFilter(s -> s.chars().allMatch(Character::isDigit));
        amount.setHint(Component.literal("직접 입력 (원)").withColor(0x6A7380));
        amount.setValue(old);
        addRenderableWidget(amount);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        BuskingHud.State s = BuskingHud.state;
        if (s == null) {
            onClose();
            return;
        }
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x66000000);
        g.fillGradient(x, y, x + W, y + H, 0xF0201428, 0xF00C0A14);
        border(g, x, y, W, H, LINE);
        g.drawString(font, "♪ " + s.stage(), x + 10, y + 8, PINK, true);
        String t = (s.left() / 60) + ":" + String.format("%02d", s.left() % 60);
        g.drawString(font, t, x + W - 10 - font.width(t), y + 8, GRAY, false);
        g.drawString(font, clip(s.names(), W - 20), x + 10, y + 20, TEXT, false);
        g.fill(x + 8, y + 32, x + W - 8, y + 33, LINE);
        amount.visible = s.role() == 0;
        if (s.role() == 0) {
            // 박수
            boolean can = s.clap() == 1;
            String clapLabel = s.clap() == 2 ? "박수 완료 ✔" : can ? "✋ 박수 치기" : "박수까지 " + s.clapIn() + "초";
            float pulse = can ? (float) (0.5 + 0.5 * Math.sin((System.currentTimeMillis() - opened) / 200.0)) : 0;
            int bg = can ? mix(0xFF4A1A3A, 0xFF7A2A5A, pulse) : 0xFF1A1E26;
            button(g, x + 10, y + 40, W - 20, 26, clapLabel, can ? PINK : GRAY, bg, mx, my, can ? () -> send("bk_clap") : null);
            g.drawString(font, "팁 (공연자끼리 나눠요)", x + 10, y + 72, GRAY, false);
            long[] q = {1000, 10000, 100000};
            int bw = (W - 20 - 8) / 3;
            for (int i = 0; i < q.length; i++) {
                long v = q[i];
                button(g, x + 10 + i * (bw + 4), y + 84, bw, 16, BuskingHud.money(v) + "원", GOLD, 0xFF2A2416, mx, my, () -> send("bk_tip|" + v));
            }
            amount.setX(x + 10);
            amount.setY(y + 106);
            amount.setWidth(W - 80);
            String a = amount.getValue();
            button(g, x + W - 66, y + 106, 56, 16, "보내기", GOLD, 0xFF2A2416, mx, my, a.isEmpty() ? null : () -> {
                send("bk_tip|" + a);
                amount.setValue("");
            });
        } else {
            boolean leader = s.role() == 2;
            boolean armed = System.currentTimeMillis() - armedAt < 3000;
            g.drawString(font, "관객 " + s.audience() + "명 · ✋ " + s.claps() + " · ✦ " + BuskingHud.money(s.tips()) + "원", x + 10, y + 42, TEXT, false);
            small(g, "박수 10개마다 인기도 +1 (최대 +5)", x + 10, y + 56, GRAY);
            if (leader) button(g, x + 10, y + 70, W - 20, 22, armed ? "한 번 더 누르면 공연 끝!" : "공연 끝내기", RED, 0xFF3A1416, mx, my, () -> {
                if (System.currentTimeMillis() - armedAt < 3000) send("bk_end");
                else armedAt = System.currentTimeMillis();
            });
            button(g, x + 10, y + (leader ? 98 : 70), W - 20, 22, "공연에서 빠지기", GRAY, 0xFF1A1E26, mx, my, () -> send("bk_leave"));
        }
        super.render(g, mx, my, pt);
        if (!BuskingHud.toast.isEmpty() && System.currentTimeMillis() - BuskingHud.toastAt < 2500) {
            String m = clip(BuskingHud.toast, W);
            int tw = font.width(m) + 12;
            g.fill(x + W / 2 - tw / 2, y + H + 4, x + W / 2 + tw / 2, y + H + 18, 0xF0141020);
            g.drawString(font, m, x + W / 2 - font.width(m) / 2, y + H + 7, TEXT, true);
        }
        small(g, "B 또는 ESC로 닫기", x + W - 70, y + H - 10, 0xFF5A5468);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int bg, int mx, int my, Runnable r) {
        boolean hv = r != null && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hv ? mix(bg, 0xFFFFFFFF, 0.12f) : bg);
        border(g, x, y, w, h, hv ? color : LINE);
        g.drawString(font, label, x + w / 2 - font.width(label) / 2, y + (h - 8) / 2, r == null ? GRAY : color, true);
        if (r != null) hits.add(new Hit(x, y, w, h, r));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        for (Hit h : new ArrayList<>(hits)) {
            if (h.in(e.x(), e.y())) {
                h.r().run();
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null) mc.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.2f, 1.3f);
                return true;
            }
        }
        return super.mouseClicked(e, dbl);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (!amount.isFocused() && RpgCoreClient.isBuskingKey(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private static int mix(int a, int b, float k) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * k) << 16) | ((int) (ag + (bg - ag) * k) << 8) | (int) (ab + (bb - ab) * k);
    }

    private void small(GuiGraphics g, String s, int x, int y, int c) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.75f, 0.75f);
        g.drawString(font, s, 0, 0, c, false);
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
}
