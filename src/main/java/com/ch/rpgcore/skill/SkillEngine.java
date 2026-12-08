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

    public SkillEngine(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    /** 칸 번호는 0~3. */
    public void cast(Player p, int slot) {
        if (slot < 0 || slot >= SkillManager.SLOTS || !p.isOnline() || p.isDead()) return;
        SkillManager.Data d = plugin.skills().data(p);
        Skill s = plugin.skills().slotSkill(d, slot);
        if (s == null) {
            plugin.actionBar(p, "&7" + (slot + 1) + "번 칸에 스킬이 없어요.");
            return;
        }
        if (!plugin.skills().knows(d, s)) {
            plugin.actionBar(p, "&c배우지 않은 스킬이에요.");
            return;
        }
        long now = System.currentTimeMillis();
        long remain = d.remaining(SkillManager.key(s.name()), now);
        if (remain > 0) {
            plugin.actionBar(p, "&7" + s.name() + " 쿨타임 " + String.format(Locale.ROOT, "%.1f", remain / 1000.0) + "초");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.7f);
            plugin.clientChannel().send(p, "fail|" + slot);
            return;
        }

        d.cooldownEnds.put(SkillManager.key(s.name()), now + s.cooldownMillis());
        sendCooldown(p, slot, s.cooldownMillis(), s.cooldownMillis());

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
        double stat = plugin.stats().get(p, s.baseStat());
        double base = (s.baseDamage() + stat) * ratio / 100.0;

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

        double critChance = plugin.stats().get(p, Stat.CRIT_CHANCE);
        double critDamage = Math.max(100, plugin.stats().get(p, Stat.CRIT_DAMAGE));
        for (LivingEntity t : targets) {
            double dmg = base;
            boolean crit = critChance > 0 && ThreadLocalRandom.current().nextDouble() * 100 < critChance;
            if (crit) {
                dmg *= critDamage / 100.0;
                t.getWorld().spawnParticle(Particle.CRIT, t.getLocation().add(0, t.getHeight() * 0.6, 0),
                        10, 0.3, 0.3, 0.3, 0.2);
            }
            t.setNoDamageTicks(0);
            applying = true;
            try {
                t.damage(Math.max(0, dmg), p);
            } finally {
                applying = false;
            }
            t.setNoDamageTicks(0);
            spawnParticle(t.getLocation().add(0, t.getHeight() * 0.5, 0), s.particle());
        }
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

    /** 스킬 칸 4개 (이름, 아이콘) + 진행 중인 쿨타임 전송. */
    public void sendSlots(Player p) {
        SkillManager.Data d = plugin.skills().data(p);
        StringBuilder sb = new StringBuilder("skills");
        for (int i = 0; i < SkillManager.SLOTS; i++) {
            Skill s = plugin.skills().slotSkill(d, i);
            if (s == null || !plugin.skills().knows(d, s)) sb.append("|-");
            else sb.append('|').append(clean(s.name())).append('~').append(s.icon().getKey());
        }
        plugin.clientChannel().send(p, sb.toString());
        long now = System.currentTimeMillis();
        for (int i = 0; i < SkillManager.SLOTS; i++) {
            Skill s = plugin.skills().slotSkill(d, i);
            if (s == null) continue;
            long remain = d.remaining(SkillManager.key(s.name()), now);
            if (remain > 0) sendCooldown(p, i, remain, s.cooldownMillis());
        }
    }

    private static String clean(String s) {
        return s.replace("|", "").replace("~", "");
    }
}
