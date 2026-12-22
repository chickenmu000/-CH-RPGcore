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
    /** 모델 몹 위치 (서버 mobp): [이전x,y,z, 지금x,y,z, 받은 시각] */
    private static final Map<Integer, double[]> positions = new HashMap<>();
    /** 마지막으로 월드를 그린 FOV (FovCaptureMixin) */
    public static volatile float lastFov = 70f;

    /** 체력이 잠깐 버텼다가 줄어드는 연출: [보여주는 체력, 맞은 시각, 마지막으로 그린 시각] */
    private static final Map<Integer, double[]> lag = new HashMap<>();
    private static final long HOLD = 400;

    private static final double MAX_DIST = 32;
    private static final int BAR_W = 64, BAR_H = 5;

    private MobPlates() {}

    public static void handle(String[] p) {
        try {
            switch (p[0]) {
                case "mob" -> {
                    int id = Integer.parseInt(p[1]);
                    float nh = Float.parseFloat(p[2]);
                    Info old = mobs.get(id);
                    double[] lg = lag.get(id);
                    long t = System.currentTimeMillis();
                    if (lg == null || nh >= lg[0]) lag.put(id, new double[]{nh, 0, t});
                    else if (old != null && nh < old.hp()) lg[1] = t;
                    mobs.put(id, new Info(Float.parseFloat(p[2]), Math.max(1f, Float.parseFloat(p[3])),
                            Integer.parseInt(p[4]), Float.parseFloat(p[5]), p.length > 6 ? p[6] : "",
                            System.currentTimeMillis()));
                }
                case "mobx" -> {
                    mobs.remove(Integer.parseInt(p[1]));
                    lag.remove(Integer.parseInt(p[1]));
                    positions.remove(Integer.parseInt(p[1]));
                }
                case "mobp" -> {
                    int id = Integer.parseInt(p[1]);
                    double x = Double.parseDouble(p[2]), y = Double.parseDouble(p[3]), z = Double.parseDouble(p[4]);
                    double[] old = positions.get(id);
                    long now = System.currentTimeMillis();
                    if (old == null || now - (long) old[6] > 1000) {
                        positions.put(id, new double[]{x, y, z, x, y, z, now});
                    } else {
                        // 지금 그리는 위치에서 새 위치로 부드럽게
                        double[] cur = lerp(old, now);
                        positions.put(id, new double[]{cur[0], cur[1], cur[2], x, y, z, now});
                    }
                }
                default -> { }
            }
        } catch (RuntimeException ignored) {
        }
    }

    public static void clearLag() {
        lag.clear();
    }

    public static void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("chrpg", "mob_plates"), MobPlates::render);
    }

    private record Draw(int id, double dist, float sx, float sy, float scale, Entity entity, Info info) {}

    /** 클라에 몸이 없는 몹(ModelEngine)의 대략적인 상자: 서버가 보낸 위치 + 높이. 없으면 null */
    public static net.minecraft.world.phys.AABB modelBox(int id) {
        double[] p = positions.get(id);
        if (p == null || System.currentTimeMillis() - (long) p[6] > 6000) return null;
        double[] c = lerp(p, System.currentTimeMillis());
        Info info = mobs.get(id);
        double h = info == null || info.height() <= 0 ? 1.5 : info.height();
        double r = Math.max(0.5, Math.min(1.5, h * 0.5));
        return new net.minecraft.world.phys.AABB(c[0] - r, c[1], c[2] - r, c[0] + r, c[1] + h, c[2] + r);
    }

    /** 서버 위치는 2틱(100ms)마다 와요 -> 그 사이를 이어서 그리기 */
    private static double[] lerp(double[] p, long now) {
        double t = Math.max(0, Math.min(1, (now - (long) p[6]) / 100.0));
        return new double[]{p[0] + (p[3] - p[0]) * t, p[1] + (p[4] - p[1]) * t, p[2] + (p[5] - p[2]) * t};
    }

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
            Info info = en.getValue();
            Vec3 pos;
            double[] mp = positions.get(en.getKey());
            if (e != null && e.isAlive()) {
                pos = e.getPosition(pt).add(0, info.height() + 0.45, 0);
            } else if (mp != null && now - (long) mp[6] < 6000) {
                // ModelEngine 모델 몹: 원래 몸이 클라에 없어서 서버가 보낸 위치로
                double[] c = lerp(mp, now);
                pos = new Vec3(c[0], c[1] + info.height() + 0.45, c[2]);
            } else {
                if (now - info.at() > 5000 && (mp == null || now - (long) mp[6] > 6000)) {
                    it.remove();
                    positions.remove(en.getKey());
                    lag.remove(en.getKey());
                }
                continue;
            }
            double dist = pos.distanceTo(cam);
            if (dist > MAX_DIST) continue;
            if (e != null && e.isAlive() ? !mc.player.hasLineOfSight(e) : !visible(mc, pos.add(0, -info.height() * 0.5 - 0.45, 0))) continue;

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
            draws.add(new Draw(en.getKey(), dist, sx, sy, scale, e != null && e.isAlive() ? e : null, info));
        }
        // 먼 것부터 그려서 가까운 몹이 위에
        draws.sort((a, b) -> Double.compare(b.dist(), a.dist()));
        Font font = mc.font;
        for (Draw d : draws) drawPlate(g, font, d);
    }

    /** 눈에서 그 위치까지 블록에 안 막혔는지 */
    private static boolean visible(Minecraft mc, Vec3 target) {
        Vec3 eye = mc.player.getEyePosition();
        var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, target,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private static void drawPlate(GuiGraphics g, Font font, Draw d) {
        Info info = d.info();
        String name = info.name().isEmpty() ? (d.entity() == null ? "" : d.entity().getType().getDescription().getString()) : info.name();
        float ratio = Math.max(0f, Math.min(1f, info.hp() / info.max()));
        // 맞으면 0.4초 동안은 바가 그대로고 깎인 부분만 하얗게, 그 뒤에 쭉 줄어들어요
        float shownRatio = ratio;
        boolean holding = false;
        double[] lg = lag.get(d.id());
        if (lg != null) {
            long now = System.currentTimeMillis();
            double dt = Math.min(0.2, (now - lg[2]) / 1000.0);
            lg[2] = now;
            holding = now - lg[1] <= HOLD;
            if (lg[0] > info.hp() && !holding)
                lg[0] = Math.max(info.hp(), lg[0] - Math.max(info.max() * 0.004, (lg[0] - info.hp()) * 8 * dt));
            if (lg[0] < info.hp()) lg[0] = info.hp();
            shownRatio = (float) Math.max(0, Math.min(1, lg[0] / info.max()));
        }

        g.pose().pushMatrix();
        g.pose().translate(d.sx(), d.sy());
        g.pose().scale(d.scale(), d.scale());

        int half = BAR_W / 2;
        // 이름 (바 위 가운데)
        g.drawString(font, name, -font.width(name) / 2, -BAR_H - 11, 0xFFFFFFFF, true);

        // 체력바: 밝은 테두리 + 어두운 바탕 + 빨간 체력
        g.fill(-half - 1, -1, half + 1, BAR_H + 1, 0xFFE6E6E6);
        g.fill(-half, 0, half, BAR_H, 0xFF2B2B2B);
        int hw = Math.round(BAR_W * ratio);
        if (info.hp() > 0 && hw == 0) hw = 1;
        int fw = Math.max(hw, Math.round(BAR_W * shownRatio));
        if (fw > 0) {
            g.fill(-half, 0, -half + fw, BAR_H, 0xFFD32F2F);
            if (fw > hw) g.fill(-half + hw, 0, -half + fw, BAR_H, holding ? 0xEEF4EEF4 : 0x99F4EEF4);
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
