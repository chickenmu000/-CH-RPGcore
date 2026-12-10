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
        sendCooldown(p, slot, cd, cd);
    }

    /**
     * MythicMobs 몹을 스킬로: 눈앞에 소환해서 바라보는 방향으로 날려요.
     * 몬스터에 닿으면 (기본피해 + 기준 스탯) × 비율% 피해, 관통이 아니면 사라져요.
     * 블록에 닿거나 사거리 끝에 가면 사라져요. 속도 0 이면 소환만 (몹 스킬이 알아서).
     */
    private boolean launchMob(Player p, Skill s) {
        org.bukkit.Location eye = p.getEyeLocation();
        org.bukkit.util.Vector dir = eye.getDirection().normalize();
        org.bukkit.Location start = eye.clone().add(dir.clone().multiply(1.2));
        Entity mob = plugin.mythic().spawn(p, s.mythicSkill(), start.clone().subtract(0, 1.6, 0));
        if (mob == null) return false;
        double yOff = mob instanceof ArmorStand as ? (as.isSmall() ? 0.75 : 1.6) : mob.getHeight() / 2;
        place(mob, start, dir, yOff);
        if (s.speed() <= 0) return true;

        Stat stat = damageStat(p, s);
        double perTick = s.speed() / 20.0;
        Set<UUID> hit = new HashSet<>();
        new org.bukkit.scheduler.BukkitRunnable() {
            final org.bukkit.Location pos = start.clone();
            double moved = 0;

            @Override
            public void run() {
                if (!mob.isValid() || !p.isOnline()) {
                    end();
                    return;
                }
                // 한 틱에 여러 번 나눠 움직여서 빠른 몹도 몬스터를 지나치지 않게
                int steps = Math.max(1, (int) Math.ceil(perTick / 0.5));
                for (int k = 0; k < steps; k++) {
                    pos.add(dir.clone().multiply(perTick / steps));
                    moved += perTick / steps;
                    if (pos.getBlock().getType().isSolid() || moved >= s.distance()) {
                        place(mob, pos, dir, yOff);
                        end();
                        return;
                    }
                    for (Entity e : pos.getWorld().getNearbyEntities(pos, 1.0, 1.0, 1.0)) {
                        if (!(e instanceof LivingEntity le) || e.equals(mob) || e instanceof Player
                                || e instanceof ArmorStand || le.isDead() || !hit.add(e.getUniqueId())) continue;
                        if (s.hitRatio() > 0) dealDamage(p, le, stat, s.baseDamage(), s.hitRatio());
                        if (!s.pierce()) {
                            place(mob, pos, dir, yOff);
                            end();
                            return;
                        }
                    }
                }
                place(mob, pos, dir, yOff);
            }

            void end() {
                cancel();
                if (mob.isValid()) mob.remove();
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    private static void place(Entity mob, org.bukkit.Location center, org.bukkit.util.Vector dir, double yOff) {
        org.bukkit.Location to = center.clone().subtract(0, yOff, 0);
        to.setDirection(dir);
        mob.teleport(to);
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
