package com.ch.rpgcore.skill;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.stat.Stat;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.*;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** 스킬 시전: 쿨타임·직업 확인 -> MythicMobs 스킬 실행. 피해는 chrpgdamage 메카닉이 dealDamage 로. */
public final class SkillEngine {

    /** 스킬 피해를 주는 중이면 true (CombatListener 가 공격력·치명타를 또 더하지 않게). */
    private static boolean applying = false;

    public static boolean isApplying() {
        return applying;
    }

    private final CHRPGCore plugin;
    /** 플레이어별 마지막으로 쓴 스킬 (MythicMobs 의 chrpgdamage 가 기준 스탯·기본피해를 가져가요) */
    private final Map<UUID, Skill> lastCast = new HashMap<>();

    public SkillEngine(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    private final Map<UUID, Long> lastAnnounce = new HashMap<>();

    /**
     * 근처 모드 유저에게 "이 플레이어가 방금 스킬을 썼어요" (fxcast|uuid).
     * 모드가 바로 뒤에 생기는 이펙트를 이 플레이어 것으로 봐요 (/설정 다른 플레이어 이펙트).
     */
    public void announceCast(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastAnnounce.get(p.getUniqueId());
        if (last != null && now - last < 400) return;
        lastAnnounce.put(p.getUniqueId(), now);
        String msg = "fxcast|" + p.getUniqueId();
        for (Player o : p.getWorld().getPlayers()) {
            if (o.getLocation().distanceSquared(p.getLocation()) <= 96 * 96) plugin.clientChannel().send(o, msg);
        }
    }

    /** 쿨타임 감소 스탯을 적용한 쿨타임 (ms). */
    public long cooldownOf(Player p, Skill s) {
        double cdr = Math.max(0, Math.min(95, plugin.stats().get(p, Stat.COOLDOWN)));
        double up = Math.min(60, plugin.skills().data(p.getUniqueId()).level(s) * s.upCooldown());
        return Math.round(s.cooldownMillis() * (1 - cdr / 100.0) * (1 - up / 100.0));
    }

    /** 지금 계수 % (기본 계수 + 단계 × 단계당 %p) */
    public double coefficientOf(Player p, Skill s) {
        if (s == null) return 100;
        return s.coefficient() + plugin.skills().data(p.getUniqueId()).level(s) * s.upDamage();
    }

    /** 스킬에 쿨타임 걸기 (baseMs 에 쿨감 적용). 그 스킬이 꽂힌 칸에 쿨타임 표시도 보내요 */
    public void forceCooldown(Player p, Skill s, long baseMs) {
        double cdr = Math.max(0, Math.min(95, plugin.stats().get(p, Stat.COOLDOWN)));
        double up = Math.min(60, plugin.skills().data(p.getUniqueId()).level(s) * s.upCooldown());
        long cd = Math.round(baseMs * (1 - cdr / 100.0) * (1 - up / 100.0));
        SkillManager.Data d = plugin.skills().data(p);
        long now = System.currentTimeMillis();
        String key = SkillManager.key(s.name());
        if (d.remaining(key, now) >= cd) return;
        d.cooldownEnds.put(key, now + cd);
        for (int i = 0; i < SkillManager.SLOTS; i++) if (plugin.skills().slotSkill(d, i) == s) sendCooldown(p, i, cd, cd);
    }

    /** 강화로 늘어난 비율 (회복량 등에 써요) */
    public double upgradeMul(Player p, Skill s) {
        if (s == null) return 1;
        // 피해 없는 회복 스킬: 단계마다 회복량 +단계당%
        if (s.coefficient() <= 0) return 1 + plugin.skills().data(p.getUniqueId()).level(s) * s.upDamage() / 100.0;
        return coefficientOf(p, s) / s.coefficient();
    }

    public Skill lastCast(Player p) {
        return lastCast.get(p.getUniqueId());
    }

    private final Map<UUID, Long> lastCastAt = new HashMap<>();
    /** 쿨타임 끝나면 쓰려고 예약한 칸 (uuid:칸) */
    private final Set<String> buffered = new HashSet<>();

    /** 20초 안에 쓴 스킬 (MythicMobs 스킬의 damage 를 스탯 피해로 바꿀 때) */
    public Skill recentSkill(Player p) {
        Long at = lastCastAt.get(p.getUniqueId());
        if (at == null || System.currentTimeMillis() - at > 20_000) return null;
        return lastCast.get(p.getUniqueId());
    }

    public void forget(UUID uuid) {
        lastCast.remove(uuid);
        lastCastAt.remove(uuid);
    }

    /** 칸 번호 0~7 (SkillKind 주석 참고). */
    public void cast(Player p, int slot) {
        if (slot < 0 || slot >= SkillManager.SLOTS || !p.isOnline() || p.isDead()) return;
        if (com.ch.rpgcore.api.Suppress.on(p)) {
            plugin.actionBar(p, "&7지금은 스킬을 쓸 수 없어요.");
            return;
        }
        SkillManager.Data d = plugin.skills().data(p);
        Skill s = plugin.skills().slotSkill(d, slot);
        if (s == null) {
            // 좌클릭·우클릭은 비어 있으면 조용히 (실수로 누르는 일이 많아서)
            if (slot < 6) plugin.actionBar(p, "&7" + SkillKind.SLOT_LABELS[slot] + " 칸에 스킬이 없어요.");
            return;
        }
        if (s.kind() == SkillKind.PASSIVE) return;
        if (!s.kind().allows(slot)) {
            plugin.actionBar(p, "&c" + s.kind().korean() + " 스킬은 이 칸에서 쓸 수 없어요.");
            return;
        }
        com.ch.rpgcore.equip.WeaponType job = plugin.job(p);
        if (!s.usableBy(job)) {
            plugin.actionBar(p, "&c" + s.name() + " &7은(는) &f" + s.jobsText() + " &7전용이에요"
                    + (job == null ? " (무기 없음)" : " (현재: " + job.korean() + ")"));
            plugin.clientChannel().send(p, "fail|" + slot);
            return;
        }
        if (!plugin.skills().knows(d, s)) {
            plugin.actionBar(p, "&c배우지 않은 스킬이에요.");
            return;
        }
        long now = System.currentTimeMillis();
        long remain = d.remaining(SkillManager.key(s.name()), now);
        if (remain > 0 && remain <= 300) {
            // 쿨타임이 곧 끝나면 버리지 않고 끝나는 순간 써요 (통신 지연으로 씹히는 것 방지)
            String k = p.getUniqueId() + ":" + slot;
            if (buffered.add(k)) {
                org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    buffered.remove(k);
                    cast(p, slot);
                }, Math.max(1, (remain + 49) / 50));
            }
            return;
        }
        if (remain > 0) {
            if (slot != 6) { // 기본공격(좌클릭)은 연타가 많아서 쿨타임 알림 생략
                plugin.actionBar(p, "&7" + s.name() + " 쿨타임 " + String.format(Locale.ROOT, "%.1f", remain / 1000.0) + "초");
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.7f);
            }
            plugin.clientChannel().send(p, "fail|" + slot);
            return;
        }

        // 모든 스킬은 MythicMobs 스킬로 실행돼요
        if (!s.usesMythic()) {
            plugin.actionBar(p, "&c" + s.name() + " 에 MythicMobs 스킬이 연결되지 않았어요.");
            plugin.getLogger().warning("'" + s.name() + "' 스킬에 MythicMobs 스킬이 없어요. (/스킬설정 미식스킬 <이름>)");
            plugin.clientChannel().send(p, "fail|" + slot);
            return;
        }
        if (!plugin.mythic().available()) {
            plugin.actionBar(p, "&cMythicMobs 가 없어서 스킬을 쓸 수 없어요.");
            plugin.getLogger().warning("'" + s.name() + "' 은 MythicMobs 스킬(" + s.mythicSkill() + ")을 쓰는데 MythicMobs 가 없어요.");
            return;
        }
        lastCast.put(p.getUniqueId(), s);
        lastCastAt.put(p.getUniqueId(), now);
        boolean ok;
        if (plugin.mythic().isSkill(s.mythicSkill())) {
            ok = plugin.mythic().cast(p, s.mythicSkill());
        } else if (plugin.mythic().isMob(s.mythicSkill())) {
            ok = launchMob(p, s);
        } else {
            ok = false;
        }
        if (!ok) {
            plugin.actionBar(p, "&c스킬을 실행하지 못했어요.");
            plugin.getLogger().warning("MythicMobs 스킬·몹 '" + s.mythicSkill() + "' 을(를) 찾지 못했어요. (스킬: " + s.name() + ")");
            return;
        }
        long cd = cooldownOf(p, s);
        d.cooldownEnds.put(SkillManager.key(s.name()), now + cd);
        announceCast(p);
        sendCooldown(p, slot, cd, cd);
        if (slot == 6) playAttackMotion(p, job);
        else com.ch.rpgcore.api.ActionHook.fire(p, "skill");
    }

    /** 좌클릭 평타 모션: 근처 모드 사용자에게 (나 포함, 3인칭에서 보여요) */
    private void playAttackMotion(Player p, com.ch.rpgcore.equip.WeaponType job) {
        if (job == null) return;
        String anim = switch (job) {
            case SWORD -> "sword_swing";
            case PISTOL -> "bow_shoot";
            case STAFF -> "staff_cast";
            case HARP -> "heal_raise";
            default -> null;
        };
        if (anim == null) return;
        String msg = "anim|" + p.getUniqueId() + "|" + anim;
        double r2 = 64 * 64;
        for (Player o : p.getWorld().getPlayers())
            if (o.getLocation().distanceSquared(p.getLocation()) <= r2) plugin.clientChannel().send(o, msg);
    }

    /**
     * MythicMobs 몹을 스킬로: 플레이어 앞에 플레이어가 보는 방향으로 소환만 해요.
     * 움직임·피해·사라지기는 전부 그 몹 파일(MythicMobs)이 정해요.
     * 몹이 주는 피해(damage{a=150} 등)는 비율%로 보고 플레이어 스탯으로 바꿔요 (SummonDamageListener).
     */
    private boolean launchMob(Player p, Skill s) {
        org.bukkit.Location at = p.getLocation();
        org.bukkit.util.Vector flat = at.getDirection().setY(0);
        if (flat.lengthSquared() > 1.0E-4) at.add(flat.normalize().multiply(0.8));
        at.setYaw(p.getLocation().getYaw());
        at.setPitch(p.getLocation().getPitch());
        Entity mob = plugin.mythic().spawn(p, s.mythicSkill(), at);
        if (mob == null) return false;
        SummonDamageListener.track(mob, p, s); // 몹이 주는 피해 = 플레이어 스탯 피해
        return true;
    }

    /**
     * 스킬 피해 한 번. (기본피해 + 기준 스탯) × 비율% , 치명타 적용.
     * MythicMobs 의 chrpgdamage 메카닉도 이걸 불러요.
     * @return 실제로 준 피해 (회피·무적 등은 모름)
     */
    public double dealDamage(Player p, LivingEntity t, Stat baseStat, double baseDamage, double ratio) {
        return dealDamage(p, t, baseStat, baseDamage, ratio, null);
    }

    /** skill 을 주면 그 스킬 강화 단계만큼 피해가 늘어요 */
    public double dealDamage(Player p, LivingEntity t, Stat baseStat, double baseDamage, double ratio, Skill skill) {
        if (t.equals(p) || t.isDead() || t instanceof ArmorStand) return 0;
        // 스킬이 있으면: (스탯 × 계수% + 기본피해) × 이 타의 몫%   (한 스킬의 모든 타 몫을 더하면 100%)
        double dmg = skill == null
                ? (baseDamage + plugin.stats().get(p, baseStat)) * ratio / 100.0
                : (plugin.stats().get(p, baseStat) * coefficientOf(p, skill) / 100.0 + baseDamage) * ratio / 100.0;
        return applyDamage(p, t, dmg);
    }

    /**
     * 스킬 피해 기준 스탯
     *   1. 스킬에 공격력/마력을 정했으면 그것 (/스킬설정 기준 공격력|마력)
     *   2. "무기" 면 낀 무기 종류: 활·검 = 공격력, 스태프·하프 = 마력
     *   3. 무기도 없으면 공격력
     */
    public Stat damageStat(Player p, Skill skill) {
        if (skill != null && skill.scaling() != null) return skill.scaling();
        com.ch.rpgcore.equip.WeaponType job = plugin.job(p);
        return job != null ? job.damageStat() : Stat.ATTACK;
    }

    private double applyDamage(Player p, LivingEntity t, double dmg) {
        double critChance = plugin.stats().get(p, Stat.CRIT_CHANCE);
        if (critChance > 0 && ThreadLocalRandom.current().nextDouble() * 100 < critChance) {
            dmg *= Math.max(100, plugin.stats().get(p, Stat.CRIT_DAMAGE)) / 100.0;
            t.getWorld().spawnParticle(Particle.CRIT, t.getLocation().add(0, t.getHeight() * 0.6, 0),
                    10, 0.3, 0.3, 0.3, 0.2);
        }
        dmg = Math.max(0, dmg);
        t.setNoDamageTicks(0);
        applying = true;
        try {
            t.damage(dmg, p);
        } finally {
            applying = false;
        }
        t.setNoDamageTicks(0);
        return dmg;
    }

    // ── 클라 모드로 보내기 ────────────────────────────────────────────

    public void sendCooldown(Player p, int slot, long remainMs, long totalMs) {
        plugin.clientChannel().send(p, "cd|" + slot + "|" + remainMs + "|" + totalMs);
    }

    /** 스킬 칸 8개 (이름, 아이콘, 사용 가능 여부) + 진행 중인 쿨타임 전송. */
    public void sendSlots(Player p) {
        SkillManager.Data d = plugin.skills().data(p);
        com.ch.rpgcore.equip.WeaponType job = plugin.job(p);
        StringBuilder sb = new StringBuilder("skills");
        for (int i = 0; i < SkillManager.SLOTS; i++) {
            Skill s = plugin.skills().slotSkill(d, i);
            if (s == null || !plugin.skills().knows(d, s)) sb.append("|-");
            else sb.append('|').append(clean(s.name())).append('~').append(s.iconSpec())
                    .append('~').append(s.usableBy(job) && s.kind().allows(i) ? '1' : '0');
        }
        plugin.clientChannel().send(p, sb.toString());
        long now = System.currentTimeMillis();
        for (int i = 0; i < SkillManager.SLOTS; i++) {
            Skill s = plugin.skills().slotSkill(d, i);
            if (s == null) continue;
            long remain = d.remaining(SkillManager.key(s.name()), now);
            if (remain > 0) sendCooldown(p, i, remain, Math.max(remain, cooldownOf(p, s)));
        }
    }

    private static String clean(String s) {
        return s.replace("|", "").replace("~", "");
    }
}
