package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 펠 포획 (CH-Play).
 *   야생 펠을 보고 Q 꾹 (0.25초) -> 조준: 화면 가운데 아래에 포획 확률
 *   우클릭 -> 취소 / Q 한 번 더 -> 스피어 던지기
 *   조준 중 다른 펠을 보면 그 펠로, 안 보고 있으면 마지막 펠의 확률이 계속 보여요
 * 펠을 보고 있지 않을 때 Q 는 원래대로 아이템 버리기예요.
 *
 *   서버 -> 클라  palw|id,id,...                 근처 야생 펠
 *                 cap_chance|id|확률|이름|스피어(0/1)  (확률 -1 = 못 잡음)
 *   클라 -> 서버  cap_aim|id / cap_throw|id
 */
public final class PalCapture {

    private static final Set<Integer> wild = ConcurrentHashMap.newKeySet();
    private static final double RANGE = 25;
    private static final long HOLD_MS = 250;

    private static boolean aiming;
    private static int aimId = -1;
    private static int hoverId = -1;
    private static long qSince;
    private static boolean waitRelease;
    private static boolean lockDrop;
    private static boolean prevQ;
    private static int ticks;

    private static volatile String chance = "";
    private static volatile String name = "";
    private static volatile boolean hasSphere = true;
    private static volatile boolean invalid;
    private static volatile String need = "";
    private static volatile net.minecraft.world.item.ItemStack icon = net.minecraft.world.item.ItemStack.EMPTY;

    private PalCapture() {}

    public static void handle(String[] p) {
        if (p[0].equals("palw")) {
            wild.clear();
            if (p.length > 1 && !p[1].isEmpty()) {
                for (String s : p[1].split(",")) {
                    try {
                        wild.add(Integer.parseInt(s));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        } else if (p[0].equals("cap_chance") && p.length >= 3) {
            int id;
            try {
                id = Integer.parseInt(p[1]);
            } catch (NumberFormatException e) {
                return;
            }
            if (id != aimId) return;
            invalid = p[2].equals("-1");
            chance = p[2];
            name = p.length > 3 ? p[3] : "";
            hasSphere = p.length <= 4 || p[4].equals("1");
            need = p.length > 6 ? p[6] : "";
            icon = p.length > 5 && !p[5].isEmpty() ? ClientState.itemOf(p[5]) : net.minecraft.world.item.ItemStack.EMPTY;
        }
    }

    public static void reset() {
        icon = net.minecraft.world.item.ItemStack.EMPTY;
        aiming = false;
        aimId = -1;
        waitRelease = false;
        qSince = 0;
    }

    public static void clear() {
        reset();
        wild.clear();
        hoverId = -1;
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    /** 펠의 상자: 클라에 몸이 있으면 그 몸, ModelEngine 모델이면 서버가 보낸 위치로 (없으면 null) */
    private static AABB box(Minecraft mc, int id) {
        Entity e = mc.level.getEntity(id);
        if (e != null && e.isAlive()) return e.getBoundingBox();
        return MobPlates.modelBox(id);
    }

    /** 바라보는 야생 펠 번호 (조준선 근처, 25칸), 없으면 -1 */
    private static int target(Minecraft mc) {
        if (wild.isEmpty() || mc.level == null || mc.player == null) return -1;
        Vec3 eye = mc.player.getEyePosition(1f);
        Vec3 look = mc.player.getViewVector(1f);
        Vec3 end = eye.add(look.scale(RANGE));
        int best = -1;
        double bestScore = Double.MAX_VALUE;
        for (int id : wild) {
            AABB box = box(mc, id);
            if (box == null) continue;
            Vec3 center = box.getCenter();
            Vec3 to = center.subtract(eye);
            double dist = to.length();
            if (dist > RANGE + 1) continue;
            boolean hit = box.inflate(0.4).clip(eye, end).isPresent();
            double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(look)))));
            if (!hit && angle > 5) continue;
            double score = angle + dist * 0.05;
            if (score < bestScore) {
                bestScore = score;
                best = id;
            }
        }
        return best;
    }

    /** 시작 틱에서 (다른 키 처리보다 먼저) */
    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.screen != null) {
            reset();
            prevQ = false;
            return;
        }
        KeyMapping drop = mc.options.keyDrop;
        boolean q = drop.isDown();
        ticks++;

        if (lockDrop) {
            while (drop.consumeClick()) { }
            if (!q) lockDrop = false;
        }

        int t = target(mc);
        hoverId = t;

        if (!aiming) {
            if (q && t >= 0 && !lockDrop) {
                while (drop.consumeClick()) { } // 펠을 보고 Q: 아이템을 버리지 않아요
                if (qSince == 0) qSince = System.currentTimeMillis();
                if (System.currentTimeMillis() - qSince >= HOLD_MS) {
                    aiming = true;
                    aimId = t;
                    waitRelease = true;
                    chance = "";
                    name = "";
                    invalid = false;
                    send("cap_aim|" + aimId);
                }
            } else if (!q) {
                qSince = 0;
            }
        } else {
            while (drop.consumeClick()) { }
            // 다른 펠을 보면 그 펠로 바꾸기 (안 보고 있으면 마지막 펠 그대로)
            if (t >= 0 && t != aimId) {
                aimId = t;
                chance = "";
                name = "";
                invalid = false;
                send("cap_aim|" + aimId);
            }
            AABB ab = box(mc, aimId);
            if (ab == null || Math.sqrt(ab.distanceToSqr(mc.player.position())) > RANGE + 5) {
                reset();
                mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.literal("§7대상이 사라졌어요"), false);
            } else {
                // 우클릭 = 취소
                boolean cancel = false;
                while (mc.options.keyUse.consumeClick()) cancel = true;
                if (cancel) {
                    mc.options.keyUse.setDown(false);
                    reset();
                    lockDrop = q;
                } else if (waitRelease) {
                    if (!q) waitRelease = false;
                } else if (q && !prevQ) {
                    send("cap_throw|" + aimId);
                    reset();
                    lockDrop = true;
                }
                if (aiming && ticks % 8 == 0) send("cap_aim|" + aimId);
            }
        }
        prevQ = q;
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("chrpg", "pal_capture"), PalCapture::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) return;
        Font font = mc.font;
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;

        if (!aiming) {
            if (hoverId >= 0) {
                String hint = "Q 꾹: 포획 확률";
                g.drawString(font, hint, cx - font.width(hint) / 2, cy + 12, 0xCCE6E6E6, true);
            }
            return;
        }

        // 조준 표시: 조준선 둘레 네 모서리
        int r = 9, c = 0xFFE3B567;
        g.fill(cx - r, cy - r, cx - r + 4, cy - r + 1, c);
        g.fill(cx - r, cy - r, cx - r + 1, cy - r + 4, c);
        g.fill(cx + r - 3, cy - r, cx + r + 1, cy - r + 1, c);
        g.fill(cx + r, cy - r, cx + r + 1, cy - r + 4, c);
        g.fill(cx - r, cy + r, cx - r + 4, cy + r + 1, c);
        g.fill(cx - r, cy + r - 3, cx - r + 1, cy + r + 1, c);
        g.fill(cx + r - 3, cy + r, cx + r + 1, cy + r + 1, c);
        g.fill(cx + r, cy + r - 3, cx + r + 1, cy + r + 1, c);

        String line1, line2;
        int color;
        if (invalid) {
            line1 = "잡을 수 없어요";
            line2 = "";
            color = 0xFFE5534B;
        } else if (chance.isEmpty()) {
            line1 = "...";
            line2 = "";
            color = 0xFFE6E6E6;
        } else {
            double v;
            try {
                v = Double.parseDouble(chance.replace(",", ""));
            } catch (NumberFormatException e) {
                v = 0;
            }
            color = v >= 60 ? 0xFF7FD67F : v >= 25 ? 0xFFF2C14E : 0xFFE5534B;
            line1 = (name.isEmpty() ? "" : name + "  ") + "포획 확률 " + chance + "%";
            line2 = hasSphere ? "Q: 던지기   우클릭: 취소" : (need.isEmpty() ? "스피어가 없어요" : need);
        }
        net.minecraft.world.item.ItemStack ic = icon;
        int iconW = ic.isEmpty() ? 0 : 20;
        int w = Math.max(font.width(line1) + iconW, font.width(line2)) + 12;
        int y = cy + 16;
        g.fill(cx - w / 2, y - 3, cx + w / 2, y + (line2.isEmpty() ? 11 : 22), 0x99000000);
        int lx = cx - (font.width(line1) + iconW) / 2;
        if (!ic.isEmpty()) g.renderItem(ic, lx, y - 4);
        g.drawString(font, line1, lx + iconW, y, color, true);
        if (!line2.isEmpty()) g.drawString(font, line2, cx - font.width(line2) / 2, y + 11, hasSphere ? 0xFFB8BCC6 : 0xFFE5534B, false);
    }
}
