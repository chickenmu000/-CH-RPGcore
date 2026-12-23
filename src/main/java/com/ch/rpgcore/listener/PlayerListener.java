package com.ch.rpgcore.listener;

import com.ch.rpgcore.CHRPGCore;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/** 접속/종료/리스폰 때 장비 불러오기·저장과 스탯 적용. */
public final class PlayerListener implements Listener {

    private final CHRPGCore plugin;

    public PlayerListener(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    /** 월드를 옮기면: 장비 스탯 다시 계산, 전투 모드 못 쓰는 곳이면 끄기 */
    @EventHandler
    public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (plugin.combat().isActive(p) && !plugin.combat().allowed(p.getWorld().getName())) plugin.combat().exit(p, true);
        plugin.stats().recalc(p);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        plugin.stats().recalc(e.getPlayer());
        if (plugin.getConfig().getBoolean("disable-hunger", true)) {
            e.getPlayer().setFoodLevel(20);
            e.getPlayer().setSaturation(5f);
        }
        // 모드 사용자: 인사(hello)가 빠져도 스킬 칸을 보내줘요 (2초 · 5초 뒤)
        org.bukkit.entity.Player p = e.getPlayer();
        // 예전 '피스톨' 무기 설명을 '활' 로 다시 쓰기
        for (org.bukkit.inventory.ItemStack it : p.getInventory().getContents()) {
            if (it != null && com.ch.rpgcore.item.RpgItems.getWeaponType(it) == com.ch.rpgcore.equip.WeaponType.PISTOL) {
                com.ch.rpgcore.item.RpgItems.refresh(it);
            }
        }
        for (long delay : new long[]{40L, 100L}) {
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && plugin.clientChannel().isModded(p)) {
                    plugin.skillEngine().sendSlots(p);
                    plugin.stats().resendHpScale(p);
                }
            }, delay);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        plugin.equipment().unload(e.getPlayer().getUniqueId());
        plugin.stats().forget(e.getPlayer().getUniqueId());
        if (plugin.buffs() != null) plugin.buffs().clear(e.getPlayer().getUniqueId());
        plugin.clientChannel().forget(e.getPlayer().getUniqueId());
        plugin.skills().unload(e.getPlayer().getUniqueId());
        plugin.skillEngine().forget(e.getPlayer().getUniqueId());
    }

    // ── RPG 체력 (1024 초과) ────────────────────────────────────────────

    /** 체력 배율이 1 보다 크면 받는 피해를 나눠요 (방어력 계산 뒤 마지막에). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDamage(org.bukkit.event.entity.EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        double k = plugin.stats().hpScale(p);
        if (k > 1) e.setDamage(e.getDamage() / k);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRegain(org.bukkit.event.entity.EntityRegainHealthEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        double k = plugin.stats().hpScale(p);
        if (k > 1) e.setAmount(e.getAmount() / k);
    }

    // ── 배고픔 끄기 ─────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFood(org.bukkit.event.entity.FoodLevelChangeEvent e) {
        if (!plugin.getConfig().getBoolean("disable-hunger", true)) return;
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getFoodLevel() < p.getFoodLevel()) e.setCancelled(true);
        else e.setFoodLevel(20);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            plugin.stats().recalc(p);
            double max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
            p.setHealth(max);
        });
    }
}
