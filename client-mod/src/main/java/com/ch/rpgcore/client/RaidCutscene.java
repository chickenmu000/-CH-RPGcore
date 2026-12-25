package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * 레이드 입장 컷씬 (서버: raid_cut|x|y|z|키|ms , raid_shake|ms|세기)
 * 카메라가 보스 주위를 천천히 돌며 비추고, 위아래 검은 띠를 그려요.
 */
public final class RaidCutscene {
    private static long start, end;
    private static double cx, cy, cz, height;
    private static float startYaw;
    private static long shakeUntil, shakeStart;
    private static float shakePower;

    private RaidCutscene() {
    }

    public static boolean active() {
        return System.currentTimeMillis() < end;
    }

    public static void handle(String[] p) {
        try {
            if (p[0].equals("raid_shake")) {
                long ms = Long.parseLong(p[1]);
                shakeStart = System.currentTimeMillis();
                shakeUntil = shakeStart + ms;
                shakePower = p.length > 2 ? Float.parseFloat(p[2]) : 1f;
                return;
            }
            cx = Double.parseDouble(p[1]);
            cy = Double.parseDouble(p[2]);
            cz = Double.parseDouble(p[3]);
            height = Math.max(1.5, Double.parseDouble(p[4]));
            long ms = Long.parseLong(p[5]);
            start = System.currentTimeMillis();
            end = start + ms;
            var pl = Minecraft.getInstance().player;
            // 플레이어 쪽에서 보스를 바라보는 방향부터 시작
            startYaw = pl == null ? 0f : (float) Math.toDegrees(Math.atan2(pl.getZ() - cz, pl.getX() - cx));
        } catch (RuntimeException ignored) {
        }
    }

    /** 컷씬 중 카메라 위치 (없으면 null) */
    public static Vec3 position() {
        if (!active()) return null;
        double t = progress();
        double radius = Math.max(7, height * 2.4) * (1.15 - 0.25 * t); // 천천히 다가가요
        double ang = Math.toRadians(startYaw + 110 * ease(t));            // 110도 돌아요
        double y = cy + height * 0.55 + 2.5 - 1.5 * t;
        return new Vec3(cx + Math.cos(ang) * radius, y, cz + Math.sin(ang) * radius);
    }

    /** [yaw, pitch] 보스 몸 가운데를 바라봐요 */
    public static float[] rotation(Vec3 cam) {
        double tx = cx, ty = cy + height * 0.6, tz = cz;
        double dx = tx - cam.x, dy = ty - cam.y, dz = tz - cam.z;
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        float[] s = shake();
        return new float[]{yaw + s[0], pitch + s[1]};
    }

    /** 화면 흔들림 (컷씬 아니어도 써요) */
    public static float[] shake() {
        long now = System.currentTimeMillis();
        if (now >= shakeUntil) return new float[]{0, 0};
        float left = (shakeUntil - now) / (float) Math.max(1, shakeUntil - shakeStart);
        float a = shakePower * 1.6f * left;
        double t = now / 18.0;
        return new float[]{(float) (Math.sin(t * 1.7) * a), (float) (Math.cos(t * 2.3) * a)};
    }

    public static boolean shaking() {
        return System.currentTimeMillis() < shakeUntil;
    }

    private static double progress() {
        return Math.max(0, Math.min(1, (System.currentTimeMillis() - start) / (double) Math.max(1, end - start)));
    }

    private static double ease(double t) {
        return t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
    }

    /** 카메라 대역: 보이지 않는 갑옷 거치대를 카메라로 써요 (믹스인 없이) */
    private static net.minecraft.world.entity.decoration.ArmorStand dummy;
    private static boolean usingDummy;

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("chrpg", "raid_cutscene"), RaidCutscene::render);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            dummy = null;
            usingDummy = false;
            return;
        }
        Vec3 cam = position();
        if (cam == null) {
            if (usingDummy) {
                mc.setCameraEntity(mc.player);
                usingDummy = false;
            }
            return;
        }
        if (dummy == null || dummy.level() != mc.level) {
            dummy = new net.minecraft.world.entity.decoration.ArmorStand(net.minecraft.world.entity.EntityType.ARMOR_STAND, mc.level);
            dummy.setInvisible(true);
            dummy.setNoGravity(true);
            dummy.setPos(cam.x, cam.y - dummy.getEyeHeight(), cam.z);
            dummy.xo = dummy.getX();
            dummy.yo = dummy.getY();
            dummy.zo = dummy.getZ();
            float[] r0 = rotation(cam);
            dummy.setYRot(r0[0]);
            dummy.setXRot(r0[1]);
        }
        float[] r = rotation(cam);
        r[0] = dummy.getYRot() + net.minecraft.util.Mth.wrapDegrees(r[0] - dummy.getYRot()); // 180도 넘을 때 안 튀게
        double eye = dummy.getEyeHeight();
        // 한 틱 전 값을 남겨 두면 화면은 그 사이를 부드럽게 이어 그려요
        dummy.xo = dummy.getX();
        dummy.yo = dummy.getY();
        dummy.zo = dummy.getZ();
        dummy.yRotO = dummy.getYRot();
        dummy.xRotO = dummy.getXRot();
        dummy.setPos(cam.x, cam.y - eye, cam.z);
        dummy.setYRot(r[0]);
        dummy.setXRot(r[1]);
        dummy.setYHeadRot(r[0]);
        dummy.yHeadRotO = dummy.yRotO;
        if (!usingDummy || mc.getCameraEntity() != dummy) {
            mc.setCameraEntity(dummy);
            usingDummy = true;
        }
    }

    /** 매 프레임 카메라 대역 위치를 바로 맞춰요 (틱 사이 보간 없이 → 뚝뚝 끊기지 않게) */
    private static void frame() {
        if (dummy == null || !usingDummy) return;
        Vec3 cam = position();
        if (cam == null) return;
        float[] r = rotation(cam);
        r[0] = dummy.getYRot() + net.minecraft.util.Mth.wrapDegrees(r[0] - dummy.getYRot());
        double y = cam.y - dummy.getEyeHeight();
        dummy.setPos(cam.x, y, cam.z);
        dummy.xo = cam.x;
        dummy.yo = y;
        dummy.zo = cam.z;
        dummy.xOld = cam.x;
        dummy.yOld = y;
        dummy.zOld = cam.z;
        dummy.setYRot(r[0]);
        dummy.setXRot(r[1]);
        dummy.yRotO = r[0];
        dummy.xRotO = r[1];
        dummy.setYHeadRot(r[0]);
        dummy.yHeadRotO = r[0];
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        frame();
        if (!active()) return;
        long now = System.currentTimeMillis();
        // 띠가 0.4초 동안 들어왔다가 끝나기 0.4초 전부터 나가요
        double in = Math.min(1, (now - start) / 400.0), out = Math.min(1, (end - now) / 400.0);
        int bar = (int) (g.guiHeight() * 0.13 * Math.min(in, out));
        if (bar <= 0) return;
        g.fill(0, 0, g.guiWidth(), bar, 0xFF000000);
        g.fill(0, g.guiHeight() - bar, g.guiWidth(), g.guiHeight(), 0xFF000000);
    }
}
