package com.ch.rpgcore.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 치킨월드 ESC 메뉴: 왼쪽 어두운 판 + 오른쪽은 게임 화면 그대로 (흐림 없음)
 *  게임 계속하기 · 게임 설정 · 소리 설정 · 조작키 설정 · 언어 설정 · 게임 나가기(한 번 더 확인)
 */
public final class ChickenPauseScreen extends Screen {

    private enum Icon { PLAY, GEAR, NOTE, KEY, GLOBE, EXIT }

    private record Item(String label, Icon icon, Runnable action, boolean gapBefore) {}

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private static final int TEXT = 0xFFE6EAF0, DIM = 0xFFA9B2C0, FAINT = 0xFF6C7484, LINE = 0x22FFFFFF;

    private final List<Item> items = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final long openedAt = System.currentTimeMillis();
    private final float[] hoverAnim = new float[8];
    private String version = "";

    public ChickenPauseScreen() {
        super(Component.literal("메뉴"));
    }

    @Override
    protected void init() {
        items.clear();
        Minecraft mc = Minecraft.getInstance();
        items.add(new Item("게임 계속하기", Icon.PLAY, this::onClose, false));
        items.add(new Item("게임 설정", Icon.GEAR, () -> mc.setScreen(new OptionsScreen(this, mc.options)), true));
        items.add(new Item("소리 설정", Icon.NOTE, () -> mc.setScreen(new SoundOptionsScreen(this, mc.options)), false));
        items.add(new Item("조작키 설정", Icon.KEY, () -> mc.setScreen(new KeyBindsScreen(this, mc.options)), false));
        items.add(new Item("언어 설정", Icon.GLOBE, () -> mc.setScreen(new LanguageSelectScreen(this, mc.options, mc.getLanguageManager())), false));
        items.add(new Item("게임 나가기", Icon.EXIT, this::askExit, true));
        version = FabricLoader.getInstance().getModContainer("ch_rpgcore_client")
                .map(c -> "v" + c.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    private void askExit() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ConfirmScreen(yes -> {
            if (yes) exit();
            else mc.setScreen(this);
        }, Component.literal("게임에서 나갈까요?"), Component.literal("치킨월드 서버와 연결이 끊겨요.")));
    }

    private void exit() {
        Minecraft mc = Minecraft.getInstance();
        boolean local = mc.isLocalServer();
        if (mc.level != null) mc.level.disconnect(Component.translatable("multiplayer.status.quitting"));
        if (local) mc.disconnectWithSavingScreen();
        else mc.disconnectWithProgressScreen();
        TitleScreen title = new TitleScreen();
        mc.setScreen(local ? title : new JoinMultiplayerScreen(title));
    }

    // ------------------------------------------------------------------ 그리기

    private int panelWidth() {
        return Math.max(150, Math.min(260, (int) (width * 0.32)));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 기본 배경(흐림 · 어둡게) 안 써요. 판은 render 에서 그려요
    }

    private void panel(GuiGraphics g) {
        // 흐림 없이 왼쪽만 어둡게 (가로 그라데이션)
        float open = Math.min(1f, (System.currentTimeMillis() - openedAt) / 160f);
        int pw = panelWidth();
        int full = (int) (pw * 1.15f);
        int step = 2;
        for (int x = 0; x < full; x += step) {
            float k = x < pw * 0.55f ? 1f : 1f - (x - pw * 0.55f) / (full - pw * 0.55f);
            int a = (int) (0xE8 * Math.max(0, k) * open);
            g.fill(x, 0, Math.min(full, x + step), height, (a << 24) | 0x0B1018);
        }
        // 아래쪽 살짝 더 어둡게
        g.fillGradient(0, height - 70, full, height, 0x00000000, (int) (0x66 * open) << 24);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        panel(g);
        hits.clear();
        float open = Math.min(1f, (System.currentTimeMillis() - openedAt) / 200f);
        float ease = 1f - (1f - open) * (1f - open);
        int slide = (int) ((1f - ease) * -30);
        int pw = panelWidth();
        int left = 22 + slide;
        int rowH = 24;
        int total = items.size() * rowH + 2 * 14;
        int y = Math.max(20, (height - total) / 2 - 20);
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (it.gapBefore()) {
                y += 6;
                g.fill(left - 4, y, pw - 30, y + 1, LINE);
                y += 8;
            }
            boolean hv = mx >= 0 && mx < pw && my >= y - 4 && my < y + rowH - 4;
            hoverAnim[i] += ((hv ? 1f : 0f) - hoverAnim[i]) * 0.35f;
            float h = hoverAnim[i];
            if (h > 0.01f) {
                int a = (int) (0x38 * h);
                for (int x = 0; x < pw - 20; x += 2) {
                    float k = 1f - (float) x / (pw - 20);
                    g.fill(x, y - 4, x + 2, y + rowH - 4, ((int) (a * k) << 24) | 0xFFFFFF);
                }
                g.fill(0, y - 4, 2, y + rowH - 4, ((int) (0xFF * h) << 24) | 0xF5A524);
            }
            int ox = left + (int) (4 * h);
            int col = hv ? TEXT : DIM;
            if (it.icon() == Icon.EXIT && hv) col = 0xFFFF8A80;
            icon(g, it.icon(), ox, y + 3, col);
            g.pose().pushMatrix();
            g.pose().translate(ox + 14, y + 1);
            g.pose().scale(1.35f, 1.35f);
            g.drawString(font, it.label(), 0, 0, col, true);
            g.pose().popMatrix();
            hits.add(new Hit(0, y - 4, pw, rowH, it.action()));
            y += rowH;
        }
        g.drawString(font, "ESC 닫기", left, height - 26, FAINT, false);
        if (!version.isEmpty()) g.drawString(font, version, left, height - 14, 0xFF4A5160, false);
    }

    /** 9x9 작은 그림 (글꼴에 없는 기호 대신) */
    private static void icon(GuiGraphics g, Icon ic, int x, int y, int c) {
        switch (ic) {
            case PLAY -> {
                for (int i = 0; i < 4; i++) g.fill(x + 2 + i, y + 1 + i, x + 3 + i, y + 8 - i, c);
            }
            case GEAR -> {
                g.fill(x + 3, y + 1, x + 6, y + 8, c);
                g.fill(x + 1, y + 3, x + 8, y + 6, c);
                g.fill(x + 4, y + 4, x + 5, y + 5, 0xFF0B1018);
            }
            case NOTE -> {
                g.fill(x + 5, y, x + 6, y + 7, c);
                g.fill(x + 6, y, x + 8, y + 2, c);
                g.fill(x + 2, y + 5, x + 6, y + 8, c);
            }
            case KEY -> {
                g.fill(x, y + 2, x + 9, y + 7, c);
                g.fill(x + 1, y + 3, x + 8, y + 6, 0xFF0B1018);
                g.fill(x + 2, y + 4, x + 3, y + 5, c);
                g.fill(x + 4, y + 4, x + 5, y + 5, c);
                g.fill(x + 6, y + 4, x + 7, y + 5, c);
            }
            case GLOBE -> {
                g.fill(x + 2, y + 1, x + 7, y + 2, c);
                g.fill(x + 2, y + 7, x + 7, y + 8, c);
                g.fill(x + 1, y + 2, x + 2, y + 7, c);
                g.fill(x + 7, y + 2, x + 8, y + 7, c);
                g.fill(x + 4, y + 1, x + 5, y + 8, c);
                g.fill(x + 1, y + 4, x + 8, y + 5, c);
            }
            case EXIT -> {
                for (int i = 0; i < 7; i++) {
                    g.fill(x + 1 + i, y + 1 + i, x + 2 + i, y + 2 + i, c);
                    g.fill(x + 7 - i, y + 1 + i, x + 8 - i, y + 2 + i, c);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 입력

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (Hit h : new ArrayList<>(hits)) {
            if (h.in(event.x(), event.y())) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null) mc.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.2f, 1.2f);
                h.action().run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
