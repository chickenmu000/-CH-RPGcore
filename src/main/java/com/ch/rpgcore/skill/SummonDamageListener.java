package com.ch.rpgcore.skill;

import com.ch.rpgcore.CHRPGCore;
import org.bukkit.Bukkit;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 스킬로 소환한 MythicMobs 몹이 주는 피해를 플레이어 스탯으로 바꿔요.
 *
 * 몹 파일에서 평범하게 damage{a=150} 을 쓰면
 *   -> 150 을 비율(%)로 보고 (기본피해 + 기준 스탯) × 150% , 치명타 적용, 플레이어가 준 피해로 처리
 *   (그래서 처치·퀘스트·체력바도 플레이어 것으로 잡혀요)
 * 플레이어는 맞지 않아요. chrpgdamage 를 쓰지 않아도 돼요.
 */
public final class SummonDamageListener implements Listener {

    private record Summon(UUID player, Skill skill) {}

    private static final Map<UUID, Summon> summons = new HashMap<>();

    private final CHRPGCore plugin;

    public SummonDamageListener(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    /** 스킬로 소환한 몹 등록 */
    public static void track(Entity mob, Player owner, Skill skill) {
        summons.entrySet().removeIf(en -> {
            Entity e = Bukkit.getEntity(en.getKey());
            return e == null || !e.isValid();
        });
        summons.put(mob.getUniqueId(), new Summon(owner.getUniqueId(), skill));
    }

    private static Summon summonOf(Entity damager) {
        Summon s = summons.get(damager.getUniqueId());
        if (s == null && damager instanceof Projectile pr && pr.getShooter() instanceof Entity shooter) {
            s = summons.get(shooter.getUniqueId());
        }
        return s;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (SkillEngine.isApplying()) return;
        Summon s = summonOf(e.getDamager());
        if (s == null) return;
        e.setCancelled(true);
        if (!(e.getEntity() instanceof LivingEntity target) || target instanceof Player
                || target instanceof ArmorStand || summons.containsKey(target.getUniqueId())) return;
        Player p = Bukkit.getPlayer(s.player());
        if (p == null || !p.isOnline()) return;
        double ratio = e.getDamage(); // damage{a=150} -> 150%
        plugin.skillEngine().dealDamage(p, target, plugin.skillEngine().damageStat(p, s.skill()),
                s.skill().baseDamage(), ratio);
    }
}
