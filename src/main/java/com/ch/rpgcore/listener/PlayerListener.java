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

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        plugin.stats().recalc(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        plugin.equipment().unload(e.getPlayer().getUniqueId());
        plugin.stats().forget(e.getPlayer().getUniqueId());
        plugin.clientChannel().forget(e.getPlayer().getUniqueId());
        plugin.skills().unload(e.getPlayer().getUniqueId());
        plugin.skillEngine().forget(e.getPlayer().getUniqueId());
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
