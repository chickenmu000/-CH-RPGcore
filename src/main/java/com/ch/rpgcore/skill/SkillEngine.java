package com.ch.rpgcore.skill;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.stat.Stat;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.entity.*;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** 스킬 시전: 쿨타임 확인 -> 타수만큼 전방 범위 공격. */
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

    /** 쿨타임 감소 스탯을 적용한 쿨타임 (ms). */
    public long cooldownOf(Player p, Skill s) {
        double cdr = Math.max(0, Math.min(95, plugin.stats().get(p, Stat.COOLDOWN)));
        return Math.round(s.cooldownMillis() * (1 - cdr / 100.0));
    }

    public Skill lastCast(Player p) {
        return lastCast.get(p.getUniqueId());
    }

    public void forget(UUID uuid) {
        lastCast.remove(uuid);
    }

    /** 칸 번호 0~7 (SkillKind 주석 참고). */
    public void cast(Player p, int slot) {
        if (slot < 0 || slot >= SkillManager.SLOTS || !p.isOnline() || p.isDead()) return;
        SkillManager.Data d = plugin.skills().data(p);
        Skill s = plugin.skills().slotSkill(d, slot);
        if (s == null) {
            // 좌클릭·우클릭은 비어 있으면 조용히 (실수로 누르는 일이 많아서)
            if (slot < 6) plugin.actionBar(p, "&7" + SkillKind.SLOT_LABELS[slot] + " 칸에 스킬이 없어요.");
            return;
        }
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
        if (remain > 0) {
            if (slot != 6) { // 기본공격(좌클릭)은 연타가 많아서 쿨타임 알림 생략
                plugin.actionBar(p, "&7" + s.name() + " 쿨타임 " + String.format(Locale.ROOT, "%.1f", remain / 1000.0) + "초");
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.7f);
            }
            plugin.clientChannel().send(p, "fail|" + slot);
            return;
        }

        // MythicMobs 스킬로 연결된 스킬
        if (s.usesMythic()) {
            if (!plugin.mythic().available()) {
                plugin.actionBar(p, "&cMythicMobs 가 없어서 이 스킬을 쓸 수 없어요.");
                plugin.getLogger().warning("'" + s.name() + "' 은 MythicMobs 스킬(" + s.mythicSkill() + ")을 쓰는데 MythicMobs 가 없어요.");
                return;
            }
            lastCast.put(p.getUniqueId(), s);
            if (!plugin.mythic().cast(p, s.mythicSkill())) {
                plugin.actionBar(p, "&c스킬을 실행하지 못했어요.");
                plugin.getLogger().warning("MythicMobs 스킬 '" + s.mythicSkill() + "' 을(를) 찾지 못했어요. (스킬: " + s.name() + ")");
                return;
            }
            long cd = cooldownOf(p, s);
            d.cooldownEnds.put(SkillManager.key(s.name()), now + cd);
            sendCooldown(p, slot, cd, cd);
            return;
        }

        lastCast.put(p.getUniqueId(), s);
        long cd = cooldownOf(p, s);
        d.cooldownEnds.put(SkillManager.key(s.name()), now + cd);
        sendCooldown(p, slot, cd, cd);

        List<Double> hits = new ArrayList<>(s.hits());
        int interval = Math.max(1, s.interval());
        new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                if (i >= hits.size() || !p.isOnline() || p.isDead()) {
                    cancel();
                    return;
                }
                hit(p, s, hits.get(i));
                i++;
                if (i >= hits.size()) cancel();
            }
        }.runTaskTimer(plugin, 0L, interval);
    }

    private void hit(Player p, Skill s, double ratio) {

        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        double cosLimit = Math.cos(Math.toRadians(Math.max(1, Math.min(360, s.angle())) / 2.0));

        List<LivingEntity> targets = new ArrayList<>();
        for (Entity e : p.getWorld().getNearbyEntities(eye, s.range() + 1, s.range() + 1, s.range() + 1)) {
            if (!(e instanceof LivingEntity le) || e.equals(p) || e instanceof Player
                    || e instanceof ArmorStand || le.isDead() || le.isInvulnerable()) continue;
            Location c = le.getLocation().add(0, le.getHeight() / 2, 0);
            Vector to = c.toVector().subtract(eye.toVector());
            double dist = to.length();
            if (dist > s.range() + le.getWidth() / 2) continue;
            if (dist > 0.6 && s.angle() < 360 && to.normalize().dot(look) < cosLimit) continue;
            targets.add(le);
        }
        targets.sort(Comparator.comparingDouble(t -> t.getLocation().distanceSquared(eye)));
        if (targets.size() > s.maxTargets()) targets = targets.subList(0, Math.max(0, s.maxTargets()));

        // 연출 (대상이 없어도 휘두르는 느낌)
        Location fx = eye.clone().add(look.clone().multiply(Math.min(2, s.range())));
        spawnParticle(fx, s.particle());
        playSound(p, s.sound());

        Stat stat = damageStat(p, s);
        for (LivingEntity t : targets) {
            dealDamage(p, t, stat, s.baseDamage(), ratio);
            spawnParticle(t.getLocation().add(0, t.getHeight() * 0.5, 0), s.particle());
        }
    }

    /**
     * 스킬 피해 한 번. (기본피해 + 기준 스탯) × 비율% , 치명타 적용.
     * MythicMobs 의 chrpgdamage 메카닉도 이걸 불러요.
     * @return 실제로 준 피해 (회피·무적 등은 모름)
     */
    public double dealDamage(Player p, LivingEntity t, Stat baseStat, double baseDamage, double ratio) {
        if (t.equals(p) || t.isDead() || t instanceof ArmorStand) return 0;
        double dmg = (baseDamage + plugin.stats().get(p, baseStat)) * ratio / 100.0;
        return applyDamage(p, t, dmg);
    }

    /**
     * 스킬 피해 기준 스탯
     *   1. 스킬에 공격력/마력을 정했으면 그것 (/스킬설정 기준 공격력|마력)
     *   2. "무기" 면 낀 무기 종류: 피스톨·단검·대검 = 공격력, 스태프·하프 = 마력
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

    private void spawnParticle(Location at, String name) {
        Particle particle = Registry.PARTICLE_TYPE.get(NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT)));
        if (particle == null || particle.getDataType() != Void.class) particle = Particle.CRIT;
        at.getWorld().spawnParticle(particle, at, 3, 0.2, 0.2, 0.2, 0);
    }

    private void playSound(Player p, String sound) {
        if (sound == null || sound.isEmpty() || sound.equals("-")) return;
        p.getWorld().playSound(p.getLocation(), sound.toLowerCase(Locale.ROOT), 0.8f, 1.0f);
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
            else sb.append('|').append(clean(s.name())).append('~').append(s.icon().getKey())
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
