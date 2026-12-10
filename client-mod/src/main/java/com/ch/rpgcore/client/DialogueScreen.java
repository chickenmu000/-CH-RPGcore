package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * NPC 대화창 (CH-Quest). 화면 아래 어두운 띠에 이름 · 장식선 · 대사.
 *
 *            리나
 *   ◆━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *   펫 창고를 레벨업한다면 보관 페이지를 더 늘리실 수 있습니다.
 *
 * 선택지는 대화창 오른쪽 위에 쌓여요. 키보드 1~4 또는 클릭.
 * 선택지가 없으면 클릭 / 스페이스 / 엔터로 다음 장. ESC 는 대화 종료.
 */
public final class DialogueScreen extends Screen {

    private static final int GOLD = 0xFFE3B567;
    private static final int GOLD_DIM = 0xFF8A6D3B;
    private static final int TEXT = 0xFFF2F2F2;
    private static final long CHAR_MS = 22;

    private String speaker = "";
    private String text = "";
    private List<String> choices = List.of();
    private long shownAt;
    private boolean closedByServer;
    private int hovered = -1;

    private DialogueScreen() {
        super(Component.empty());
    }

    /** 서버: dlg|<이름>|<대사>|<선택지>... */
    public static void show(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        DialogueScreen s = mc.screen instanceof DialogueScreen d ? d : new DialogueScreen();
        s.speaker = p.length > 1 ? p[1] : "";
        s.text = p.length > 2 ? p[2] : "";
        List<String> ch = new ArrayList<>();
        for (int i = 3; i < p.length && ch.size() < 4; i++) ch.add(p[i]);
        s.choices = ch;
        s.shownAt = System.currentTimeMillis();
        s.hovered = -1;
        if (mc.screen != s) {
            if (mc.screen != null && !(mc.screen instanceof DialogueScreen)) mc.screen.onClose();
            mc.setScreen(s);
        }
    }

    /** 서버: dlg_close */
    public static void closeFromServer() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof DialogueScreen d) {
            d.closedByServer = true;
            mc.setScreen(null);
        }
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 흐림·어둡게 하지 않아요 (월드가 그대로 보이게)
    }

    @Override
    public void onClose() {
        if (!closedByServer) send("dlg_close");
        super.onClose();
    }

    // ------------------------------------------------------------------ 배치

    private int panelH() {
        return Math.max(64, Math.min(84, height / 4));
    }

    private int panelY() {
        return height - panelH();
    }

    private int textX() {
        return Math.max(16, width / 5);
    }

    private int textW() {
        return Math.max(160, width - textX() * 2);
    }

    private static final int CH_W = 170, CH_H = 18, CH_GAP = 3;

    private int choiceX() {
        return Math.min(width - CH_W - 12, textX() + textW() - CH_W);
    }

    private int choiceY(int i) {
        int n = choices.size();
        return panelY() - 8 - (n - i) * (CH_H + CH_GAP);
    }

    // ------------------------------------------------------------------ 글자 효과

    private int visibleChars() {
        return length(text);
    }

    private boolean typing() {
        return shownCount() < visibleChars();
    }

    private int shownCount() {
        return (int) Math.min(Integer.MAX_VALUE, (System.currentTimeMillis() - shownAt) / CHAR_MS);
    }

    /** § 색코드를 빼고 센 글자 수 */
    private static int length(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '§' && i + 1 < s.length()) {
                i++;
                continue;
            }
            n++;
        }
        return n;
    }

    /** 보이는 글자 n개까지 자르기 (색코드는 유지) */
    private static String cut(String s, int n) {
        int seen = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '§' && i + 1 < s.length()) {
                i++;
                continue;
            }
            if (seen >= n) return s.substring(0, i);
            seen++;
        }
        return s;
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int py = panelY(), ph = panelH();

        // 아래 띠: 위쪽은 살짝 투명하게 번지고, 본체는 어두운 남색
        g.fillGradient(0, py - 18, width, py, 0x00070A10, 0x99070A10);
        g.fill(0, py, width, height, 0xE00A0D13);
        g.fill(0, py, width, py + 1, 0x66445060);

        int tx = textX(), tw = textW();
        int y = py + 9;

        // 이름
        Component name = Component.literal(speaker.isEmpty() ? " " : speaker);
        g.drawString(font, name, tx + 10, y, GOLD, true);
        y += 12;

        // 장식선: ◆ + 금색 선 (오른쪽으로 갈수록 흐려짐)
        int cy = y + 2;
        diamond(g, tx + 3, cy);
        g.fill(tx + 8, cy, tx + 10, cy + 1, GOLD);
        int lineW = Math.min(tw - 12, 360);
        int half = lineW / 2;
        g.fill(tx + 11, cy, tx + 11 + half, cy + 1, GOLD_DIM);
        g.fillGradient(tx + 11 + half, cy, tx + 11 + lineW, cy + 1, GOLD_DIM, 0x008A6D3B);
        y += 9;

        // 대사 (한 글자씩)
        String shown = cut(text, shownCount());
        List<FormattedCharSequence> lines = font.split(Component.literal(shown), tw - 10);
        int maxLines = Math.max(1, (height - y - 6) / 11);
        for (int i = 0; i < Math.min(lines.size(), maxLines); i++) {
            g.drawString(font, lines.get(i), tx + 10, y + i * 11, TEXT, true);
        }

        // 다음 표시 (선택지 없을 때)
        if (!typing() && choices.isEmpty()) {
            long t = System.currentTimeMillis() / 400 % 2;
            int ax = tx + tw - 4, ay = height - 12 + (int) t;
            for (int i = 0; i < 4; i++) g.fill(ax - 3 + i, ay + i, ax + 4 - i, ay + i + 1, GOLD);
        }

        // 선택지
        hovered = -1;
        if (!typing()) {
            for (int i = 0; i < choices.size(); i++) {
                int x0 = choiceX(), y0 = choiceY(i);
                boolean hover = mouseX >= x0 && mouseX < x0 + CH_W && mouseY >= y0 && mouseY < y0 + CH_H;
                if (hover) hovered = i;
                g.fill(x0, y0, x0 + CH_W, y0 + CH_H, hover ? 0xEE1E2533 : 0xDD0E121A);
                g.fill(x0, y0, x0 + 2, y0 + CH_H, hover ? GOLD : GOLD_DIM);
                // 번호 칸
                g.fill(x0 + 6, y0 + 3, x0 + 18, y0 + 15, hover ? 0xFF3A3020 : 0xFF1A1E26);
                String num = String.valueOf(i + 1);
                g.drawString(font, num, x0 + 12 - font.width(num) / 2, y0 + 5, GOLD, false);
                String label = clip(choices.get(i), CH_W - 30);
                g.drawString(font, Component.literal(label), x0 + 24, y0 + 5, TEXT, true);
            }
        }
    }

    private String clip(String s, int w) {
        if (font.width(s) <= w) return s;
        while (!s.isEmpty() && font.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static void diamond(GuiGraphics g, int cx, int cy) {
        g.fill(cx, cy - 2, cx + 1, cy + 3, GOLD);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, GOLD);
        g.fill(cx - 2, cy, cx + 3, cy + 1, GOLD);
    }

    // ------------------------------------------------------------------ 입력

    private void next() {
        if (typing()) {
            shownAt = 0; // 전부 보여주기
            return;
        }
        if (choices.isEmpty()) send("dlg_next");
    }

    private void choose(int i) {
        if (typing()) {
            shownAt = 0;
            return;
        }
        if (i >= 0 && i < choices.size()) send("dlg_choice|" + (i + 1));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_4) {
            choose(key - GLFW.GLFW_KEY_1);
            return true;
        }
        if (key >= GLFW.GLFW_KEY_KP_1 && key <= GLFW.GLFW_KEY_KP_4) {
            choose(key - GLFW.GLFW_KEY_KP_1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            next();
            return true;
        }
        return super.keyPressed(event); // ESC -> onClose
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (hovered >= 0) choose(hovered);
        else next();
        return true;
    }
}
