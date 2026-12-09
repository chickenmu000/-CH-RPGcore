package com.ch.rpgcore.combat;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.item.RpgItems;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 전투 모드 중 막기: 손 바꾸기, 버리기, 인벤토리 열기·조작. 그리고 종료·사망 처리. */
public final class CombatListener implements Listener {

    private final CHRPGCore plugin;
    /** keepInventory 로 죽었을 때 리스폰 후 돌려줄 아이템 */
    private final Map<UUID, ItemStack> returnOnRespawn = new HashMap<>();

    public CombatListener(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    private boolean active(Player p) {
        return plugin.combat().isActive(p);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent e) {
        if (active(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (active(e.getPlayer()) || RpgItems.isCombatCopy(e.getItemDrop().getItemStack())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (active(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (e.getPlayer() instanceof Player p && active(p)) {
            e.setCancelled(true);
            plugin.actionBar(p, "&c전투 모드에서는 열 수 없어요. &7(` 키로 해제)");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && (active(p) || RpgItems.isCombatCopy(e.getCurrentItem())
                || RpgItems.isCombatCopy(e.getCursor()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (e.getWhoClicked() instanceof Player p && active(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        plugin.combat().recoverOnJoin(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        plugin.combat().exit(e.getPlayer(), false);
        returnOnRespawn.remove(e.getPlayer().getUniqueId());
    }

    /** 다른 리스너(거래 불가 보호)보다 먼저: 복제본은 없애고, 보관한 원래 아이템은 평소처럼 처리. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        e.getDrops().removeIf(RpgItems::isCombatCopy);
        e.getItemsToKeep().removeIf(RpgItems::isCombatCopy);
        if (!active(p)) return;
        ItemStack original = plugin.combat().takeStashForDeath(p);
        if (original == null) return;
        if (e.getKeepInventory()) returnOnRespawn.put(p.getUniqueId(), original);
        else e.getDrops().add(original);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            CombatMode.removeCopies(p);
            ItemStack back = returnOnRespawn.remove(p.getUniqueId());
            if (back != null) {
                p.getInventory().addItem(back).values()
                        .forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
            }
        });
    }
}
