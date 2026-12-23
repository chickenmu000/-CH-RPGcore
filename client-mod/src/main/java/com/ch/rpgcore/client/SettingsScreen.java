package com.ch.rpgcore.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** /설정 — 스킬 이펙트 · 소리 설정 (내 화면에만 적용, 내 컴퓨터에 저장) */
public final class SettingsScreen extends Screen {

    private static final String[] OTHERS = {"켜기", "줄이기", "끄기"};
    private static final String[] PARTY = {"다른 플레이어 설정 따라감", "항상 보이기"};
    private static final int[] MINE = {100, 75, 50, 25, 0};
    private static final String[] SOUND = {"켜기", "작게", "끄기"};

    private SettingsScreen() {
        super(Component.literal("설정"));
    }

    static void open() {
        Minecraft.getInstance().setScreen(new SettingsScreen());
    }

    @Override
    protected void init() {
        int w = 200, x = width / 2 + 10, y = height / 2 - 52;
        addRenderableWidget(Button.builder(label(OTHERS[EffectSettings.others]), b -> {
            EffectSettings.others = (EffectSettings.others + 1) % 3;
            b.setMessage(label(OTHERS[EffectSettings.others]));
            EffectSettings.save();
        }).bounds(x, y, w, 20).build());
        addRenderableWidget(Button.builder(label(PARTY[EffectSettings.party]), b -> {
            EffectSettings.party = (EffectSettings.party + 1) % 2;
            b.setMessage(label(PARTY[EffectSettings.party]));
            EffectSettings.save();
        }).bounds(x, y + 26, w, 20).build());
        addRenderableWidget(Button.builder(label(mineText()), b -> {
            int i = 0;
            for (int k = 0; k < MINE.length; k++) if (MINE[k] == EffectSettings.mine) i = k;
            EffectSettings.mine = MINE[(i + 1) % MINE.length];
            b.setMessage(label(mineText()));
            EffectSettings.save();
        }).bounds(x, y + 52, w, 20).build());
        addRenderableWidget(Button.builder(label(SOUND[EffectSettings.sound]), b -> {
            EffectSettings.sound = (EffectSettings.sound + 1) % 3;
            b.setMessage(label(SOUND[EffectSettings.sound]));
            EffectSettings.save();
        }).bounds(x, y + 78, w, 20).build());
        addRenderableWidget(Button.builder(Component.literal("닫기"), b -> onClose())
                .bounds(width / 2 - 50, y + 116, 100, 20).build());
    }

    private static String mineText() {
        return EffectSettings.mine == 0 ? "끄기" : EffectSettings.mine + "%";
    }

    private static Component label(String s) {
        return Component.literal(s);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xA0000000);
        int px = width / 2 - 230, py = height / 2 - 82, pw = 460, ph = 172;
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, 0xFF3A3546);
        g.fill(px, py, px + pw, py + ph, 0xF0141218);
        g.drawString(font, "스킬 이펙트 설정", px + 10, py + 9, 0xFFE8C27A, true);
        g.drawString(font, "내 화면에만 적용돼요 · 레이드 보스 경고 장판은 항상 보여요", px + 10, py + 21, 0xFF8D8798, false);
        int y = height / 2 - 52, lx = width / 2 - 220;
        String[] names = {"다른 플레이어 스킬 이펙트", "파티원 스킬 이펙트", "내 스킬 이펙트 양", "다른 플레이어 스킬 소리"};
        String[] tips = {"줄이기 = 파티클 30%", "", "25% 이하는 3D 이펙트도 숨겨요", "작게 = 30%"};
        for (int i = 0; i < 4; i++) {
            g.drawString(font, names[i], lx, y + i * 26 + 3, 0xFFEDE9F2, false);
            if (!tips[i].isEmpty()) {
                g.pose().pushMatrix();
                g.pose().translate(lx, y + i * 26 + 13);
                g.pose().scale(0.75f, 0.75f);
                g.drawString(font, tips[i], 0, 0, 0xFF6E6A78, false);
                g.pose().popMatrix();
            }
        }
        super.render(g, mx, my, pt);
    }
}
