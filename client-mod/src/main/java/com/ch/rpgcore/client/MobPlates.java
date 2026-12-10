package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.*;

/**
 * 몬스터 머리 위 이름 + Lv + 체력바 (CH-MOB 서버가 보내준 몹만).
 *
 *            늪자라
 *   Lv.23 [██████████░░░░░]
 *
 * 몹 위치를 화면 좌표로 바꿔서 HUD 에 그려요. 벽 뒤 몹은 안 보여요.
 */
public final class MobPlates {

    public record Info(float hp, float max, int level, float height, String name, long at) {}

    public static final Map<Integer, Info> mobs = new HashMap<>();
    /** 마지막으로 월드를 그린 FOV (FovCaptureMixin) */
    public static volatile float lastFov = 70f;

    private static final double MAX_DIST = 32;
    private static final int BAR_W = 64, BAR_H = 5;

    private MobPlates() {}

    public static void handle(String[] p) {
        try {
            switch (p[0]) {
                case "mob" -> {
                    int id = Integer.parseInt(p[1]);
                    mobs.put(id, new Info(Float.parseFloat(p[2]), Math.max(1f, Float.parseFloat(p[3])),
                            Integer.parseInt(p[4]), Float.parseFloat(p[5]), p.length > 6 ? p[6] : "",
                            System.currentTimeMillis()));
                }
                case "mobx" -> mobs.remove(Integer.parseInt(p[1]));
                default -> { }
            }
        } catch (RuntimeException ignored) {
        }
    }

    public static void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("chrpg", "mob_plates"), MobPlates::render);
    }

    private record Draw(double dist, float sx, float sy, float scale, Entity entity, Info info) {}

    private static void render(GuiGraphics g, DeltaTracker delta) {
        if (mobs.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui) return;
        Camera camera = mc.gameRenderer.getMainCamera();
        if (!camera.isInitialized()) return;

        float pt = delta.getGameTimeDeltaPartialTick(true);
        Vec3 cam = camera.position();
        Quaternionf view = new Quaternionf(camera.rotation()).conjugate();
        Matrix4f proj = new Matrix4f(mc.gameRenderer.getProjectionMatrix(lastFov));
        int sw = g.guiWidth(), sh = g.guiHeight();

        List<Draw> draws = new ArrayList<>();
        Iterator<Map.Entry<Integer, Info>> it = mobs.entrySet().iterator();
        long now = System.currentTimeMillis();
        while (it.hasNext()) {
            Map.Entry<Integer, Info> en = it.next();
            Entity e = mc.level.getEntity(en.getKey());
            if (e == null || !e.isAlive()) {
                if (now - en.getValue().at() > 5000) it.remove();
                continue;
            }
            Info info = en.getValue();
            Vec3 pos = e.getPosition(pt).add(0, info.height() + 0.45, 0);
            double dist = pos.distanceTo(cam);
            if (dist > MAX_DIST) continue;
            if (!mc.player.hasLineOfSight(e)) continue;

            Vector3f rel = new Vector3f((float) (pos.x - cam.x), (float) (pos.y - cam.y), (float) (pos.z - cam.z));
            view.transform(rel);
            Vector4f clip = new Vector4f(rel, 1f);
            proj.transform(clip);
            if (clip.w <= 0.05f) continue; // 카메라 뒤
            float nx = clip.x / clip.w, ny = clip.y / clip.w;
            if (nx < -1.2f || nx > 1.2f || ny < -1.2f || ny > 1.2f) continue;
            float sx = (nx * 0.5f + 0.5f) * sw;
            float sy = (1f - (ny * 0.5f + 0.5f)) * sh;
            float scale = (float) Math.max(0.55, Math.min(1.0, 1.15 - dist / 32.0));
            draws.add(new Draw(dist, sx, sy, scale, e, info));
        }
        // 먼 것부터 그려서 가까운 몹이 위에
        draws.sort((a, b) -> Double.compare(b.dist(), a.dist()));
        Font font = mc.font;
        for (Draw d : draws) drawPlate(g, font, d);
    }

    private static void drawPlate(GuiGraphics g, Font font, Draw d) {
        Info info = d.info();
        String name = info.name().isEmpty() ? d.entity().getType().getDescription().getString() : info.name();
        float ratio = Math.max(0f, Math.min(1f, info.hp() / info.max()));

        g.pose().pushMatrix();
        g.pose().translate(d.sx(), d.sy());
        g.pose().scale(d.scale(), d.scale());

        int half = BAR_W / 2;
        // 이름 (바 위 가운데)
        g.drawString(font, name, -font.width(name) / 2, -BAR_H - 11, 0xFFFFFFFF, true);

        // 체력바: 밝은 테두리 + 어두운 바탕 + 빨간 체력
        g.fill(-half - 1, -1, half + 1, BAR_H + 1, 0xFFE6E6E6);
        g.fill(-half, 0, half, BAR_H, 0xFF2B2B2B);
        int fw = Math.round(BAR_W * ratio);
        if (info.hp() > 0 && fw == 0) fw = 1;
        if (fw > 0) {
            g.fill(-half, 0, -half + fw, BAR_H, 0xFFD32F2F);
            g.fill(-half, 0, -half + fw, 1, 0x50FFFFFF); // 윗줄 광택
        }

        // 레벨 (바 왼쪽)
        if (info.level() > 0) {
            String lv = "Lv." + info.level();
            g.drawString(font, lv, -half - 4 - font.width(lv), -1, 0xFFE8E6A0, true);
        }
        g.pose().popMatrix();
    }
}
