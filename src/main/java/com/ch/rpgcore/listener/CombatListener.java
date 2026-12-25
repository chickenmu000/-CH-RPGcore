package com.ch.rpgcore.listener;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.stat.Stat;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 전투 계산
 *   때릴 때: 데미지 + 공격력 -> 치명타 확률로 x 치명타 피해량%
 *   맞을 때: 회피 확률로 완전 회피 -> 아니면 x 100 / (100 + 방어력)
 */
public final class CombatListener implements Listener {

    private final CHRPGCore plugin;

    public CombatListener(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        // 스킬 피해는 SkillEngine 이 이미 스탯·치명타를 계산했어요
        if (com.ch.rpgcore.skill.SkillEngine.isApplying()) return;
        Entity victim = e.getEntity();
        Player attacker = attackerOf(e.getDamager());
        if (attacker != null && attacker.equals(victim)) attacker = null; // 자해는 계산 안 함

        // 전투 모드에서 MythicMobs 스킬의 damage{a=N} -> N% 스탯 피해 (chrpgdamage 안 써도 돼요)
        //   전투 모드에서는 좌클릭이 스킬이라 맨손·무기 평타가 없어서, 플레이어가 준 피해 = 스킬 피해
        if (attacker != null && e.getDamager() == attacker && victim instanceof Player
                && plugin.combat().isActive(attacker) && plugin.skillEngine().recentSkill(attacker) != null) {
            e.setCancelled(true); // 스킬은 플레이어를 맞히지 않아요
            return;
        }
        if (attacker != null && e.getDamager() == attacker && victim instanceof LivingEntity target
                && !(victim instanceof Player) && plugin.combat().isActive(attacker)) {
            com.ch.rpgcore.skill.Skill skill = plugin.skillEngine().recentSkill(attacker);
            if (skill != null) {
                double ratio = e.getDamage();
                e.setCancelled(true);
                plugin.skillEngine().dealDamage(attacker, target,
                        plugin.skillEngine().damageStat(attacker, skill), skill.baseDamage(), ratio);
                return;
            }
        }

        // 장비 스탯 월드(레이드)에서는 스킬 피해만 들어가요: 맨손 · 바닐라 아이템 · 일반 평타 · 화살은 0
        if (attacker != null && victim instanceof LivingEntity && !(victim instanceof Player)
                && plugin.stats().equipWorld(attacker.getWorld().getName())
                && plugin.getConfig().getBoolean("raid-skill-damage-only", true)) {
            e.setCancelled(true);
            return;
        }

        // 1) 회피
        if (victim instanceof Player pv) {
            double evasion = plugin.stats().get(pv, Stat.EVASION);
            if (evasion > 0 && ThreadLocalRandom.current().nextDouble() * 100 < evasion) {
                e.setCancelled(true);
                String msg = plugin.getConfig().getString("effects.evade-message", "&b회피!");
                if (msg != null && !msg.isEmpty()) plugin.actionBar(pv, msg);
                pv.playSound(pv.getLocation(), Sound.ENTITY_PLAYER_ATTACK_NODAMAGE, 0.8f, 1.6f);
                return;
            }
        }

        double damage = e.getDamage();

        // 2) 공격력 + 치명타 (휩쓸기 공격은 제외)
        if (attacker != null && victim instanceof LivingEntity
                && e.getCause() != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) {
            damage += plugin.stats().get(attacker, Stat.ATTACK);

            double critChance = plugin.stats().get(attacker, Stat.CRIT_CHANCE);
            if (critChance > 0 && ThreadLocalRandom.current().nextDouble() * 100 < critChance) {
                double critDamage = plugin.stats().get(attacker, Stat.CRIT_DAMAGE);
                damage *= Math.max(100, critDamage) / 100.0;
                critEffect(attacker, victim);
            }
        }

        // (방어력은 없앴어요)

        e.setDamage(Math.max(0, damage));
    }

    private void critEffect(Player attacker, Entity victim) {
        if (plugin.getConfig().getBoolean("effects.crit-sound", true)) {
            attacker.playSound(attacker.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1.1f);
        }
        if (plugin.getConfig().getBoolean("effects.crit-particle", true)) {
            victim.getWorld().spawnParticle(Particle.CRIT, victim.getLocation().add(0, victim.getHeight() * 0.6, 0),
                    15, 0.3, 0.3, 0.3, 0.2);
        }
        String msg = plugin.getConfig().getString("effects.crit-message", "");
        if (msg != null && !msg.isEmpty()) plugin.actionBar(attacker, msg);
    }

    private static Player attackerOf(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }
}
