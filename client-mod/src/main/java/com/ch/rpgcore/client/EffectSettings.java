package com.ch.rpgcore.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 스킬 이펙트 설정 (/설정). 내 컴퓨터 config/chrpg-effects.properties 에 저장돼요.
 *
 *  다른 플레이어 이펙트: 0 켜기 / 1 줄이기(파티클 30%) / 2 끄기
 *  파티원 이펙트:        0 다른 플레이어 설정 따라감 / 1 항상 보이기
 *  다른 플레이어 스킬 소리: 0 켜기 / 1 작게(30%) / 2 끄기
 *
 * 이펙트 주인은 서버가 알려 줘요 (fxo). 파티클 · 소리는 주인 정보가 없어서 "가장 가까운 플레이어" 것으로 봐요.
 */
public final class EffectSettings {

    public static int others = 0, party = 1, sound = 0, partyHud = 0;
    /** 플레이어 UUID → 마지막으로 스킬 쓴 시각 (서버 fxcast) */
    private static final Map<UUID, Long> castAt = new ConcurrentHashMap<>();

    /** 엔티티 번호 → [주인 UUID, 받은 시각] */
    private static final Map<Integer, Object[]> owners = new ConcurrentHashMap<>();
    /** 같은 파티 UUID (CH-Play 가 보내요) */
    private static volatile Set<UUID> partyIds = Set.of();

    private EffectSettings() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("chrpg-effects.properties");
    }

    public static void load() {
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(f)) {
                p.load(r);
            }
            others = clamp(Integer.parseInt(p.getProperty("others", "0")), 0, 2);
            party = clamp(Integer.parseInt(p.getProperty("party", "1")), 0, 1);
            sound = clamp(Integer.parseInt(p.getProperty("sound", "0")), 0, 2);
            partyHud = clamp(Integer.parseInt(p.getProperty("partyHud", "0")), 0, 1);
        } catch (Exception ignored) {
        }
    }

    public static void save() {
        try {
            Properties p = new Properties();
            p.setProperty("others", String.valueOf(others));
            p.setProperty("party", String.valueOf(party));
            p.setProperty("sound", String.valueOf(sound));
            p.setProperty("partyHud", String.valueOf(partyHud));
            Files.createDirectories(file().getParent());
            try (Writer w = Files.newBufferedWriter(file())) {
                p.store(w, "CH-RPGcore skill effect settings");
            }
        } catch (Exception ignored) {
        }
    }

    private static int clamp(int v, int a, int b) {
        return Math.max(a, Math.min(b, v));
    }

    // ── 서버 메시지 ───────────────────────────────────────────────────

    static void handle(String[] p) {
        try {
            switch (p[0]) {
                case "fxcast" -> castAt.put(UUID.fromString(p[1]), System.currentTimeMillis());
                case "fxo" -> owners.put(Integer.parseInt(p[1]), new Object[]{UUID.fromString(p[2]), System.currentTimeMillis()});
                case "party" -> {
                    Set<UUID> s = new HashSet<>();
                    if (p.length > 1 && !p[1].isEmpty()) for (String x : p[1].split(",")) s.add(UUID.fromString(x.trim()));
                    partyIds = s;
                }
                default -> { }
            }
        } catch (RuntimeException ignored) {
        }
        if (owners.size() > 2000) {
            long now = System.currentTimeMillis();
            owners.values().removeIf(o -> now - (long) o[1] > 120_000);
        }
    }

    // ── 판정 ──────────────────────────────────────────────────────────

    /** 0 = 내 것, 1 = 파티원(항상 보이기 켠 경우), 2 = 다른 사람, -1 = 모름 */
    private static int whose(UUID owner) {
        Minecraft mc = Minecraft.getInstance();
        if (owner == null || mc.player == null) return -1;
        if (owner.equals(mc.player.getUUID())) return 0;
        if (party == 1 && partyIds.contains(owner)) return 1;
        return 2;
    }

    /**
     * 클라에 새 엔티티가 생기면: 방금(2.5초 안) 스킬을 쓴 근처(10칸) 플레이어의 이펙트로 봐요.
     * ModelEngine 모델 조각(아이템 디스플레이) · 투명 갑옷거치대 같은 이펙트용 엔티티만.
     * (레이드 경고 장판은 블록 디스플레이라 제외)
     */
    public static void onEntityAdded(Entity e) {
        if (castAt.isEmpty() || e instanceof Player || owners.containsKey(e.getId())) return;
        boolean fx = e instanceof net.minecraft.world.entity.Display.ItemDisplay
                || e instanceof net.minecraft.world.entity.decoration.ArmorStand
                || (e instanceof net.minecraft.world.entity.LivingEntity && e.isInvisible());
        if (!fx) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = System.currentTimeMillis();
        Player best = null;
        double bd = 10 * 10;
        for (Player p : mc.level.players()) {
            Long t = castAt.get(p.getUUID());
            if (t == null || now - t > 2500) continue;
            double d = p.distanceToSqr(e);
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        if (best != null) owners.put(e.getId(), new Object[]{best.getUUID(), now});
    }

    /** 이 엔티티(이펙트 모델)를 그릴지 */
    public static boolean shouldRender(Entity e) {
        if (owners.isEmpty() || e instanceof Player) return true;
        Object[] o = owners.get(e.getId());
        if (o == null) {
            Entity root = e.getRootVehicle();
            if (root != e) o = owners.get(root.getId());
        }
        if (o == null) return true;
        return switch (whose((UUID) o[0])) {
            case 2 -> others != 2;
            default -> true;
        };
    }

    /** 이 위치에서 생기는 파티클 · 소리가 누구 것인지 (가장 가까운 플레이어, 12칸 안) */
    private static int nearest(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return -1;
        Player best = null;
        double bd = 12 * 12;
        for (Player p : mc.level.players()) {
            double d = p.distanceToSqr(x, y, z);
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        return best == null ? -1 : whose(best.getUUID());
    }

    /** 파티클을 남길지 (확률로 줄여요) */
    public static boolean keepParticle(double x, double y, double z) {
        if (others == 0) return true;
        double keep = switch (nearest(x, y, z)) {
            case 2 -> others == 1 ? 0.3 : 0;
            default -> 1;
        };
        return keep >= 1 || ThreadLocalRandom.current().nextDouble() < keep;
    }

    /** 소리 크기 배율 (1 = 그대로, 0 = 끔). 마인크래프트 기본 소리는 건드리지 않아요 */
    public static float soundScale(String namespace, double x, double y, double z) {
        if (sound == 0 || "minecraft".equals(namespace)) return 1f;
        if (nearest(x, y, z) != 2) return 1f;
        return sound == 1 ? 0.3f : 0f;
    }
}
