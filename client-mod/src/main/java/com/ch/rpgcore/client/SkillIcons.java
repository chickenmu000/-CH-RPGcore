package com.ch.rpgcore.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * 스킬 아이콘 그리기.
 *  아이콘 spec = 아이템ID#아이템모델#커스텀모델숫자#커스텀모델문자#그림이름
 *  그림이름이 있으면 모드 안 chrpg:textures/gui/skill/<그림이름>.png, 없으면 아이템.
 */
public final class SkillIcons {

    private static final Map<String, ItemStack> ITEMS = new HashMap<>();
    private static final Map<String, Boolean> HAS = new HashMap<>();

    private SkillIcons() {}

    public static String tex(String spec) {
        if (spec == null) return "";
        String[] f = spec.split("#", -1);
        return f.length > 4 ? f[4].trim() : "";
    }

    private static Identifier texId(String tex) {
        return Identifier.fromNamespaceAndPath("chrpg", "textures/gui/skill/" + tex + ".png");
    }

    private static boolean has(String tex) {
        return HAS.computeIfAbsent(tex, t -> {
            Minecraft mc = Minecraft.getInstance();
            return mc.getResourceManager().getResource(texId(t)).isPresent();
        });
    }

    /** (x, y) 에 size × size 로 */
    public static void draw(GuiGraphics g, String spec, int x, int y, int size) {
        String tex = tex(spec);
        if (!tex.isEmpty() && has(tex)) {
            g.blit(RenderPipelines.GUI_TEXTURED, texId(tex), x, y, 0f, 0f, size, size, size, size);
            return;
        }
        ItemStack it = ITEMS.computeIfAbsent(spec == null ? "" : spec, ClientState::itemOf);
        if (size == 16) {
            g.renderItem(it, x, y);
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size / 16f, size / 16f);
        g.renderItem(it, 0, 0);
        g.pose().popMatrix();
    }
}
