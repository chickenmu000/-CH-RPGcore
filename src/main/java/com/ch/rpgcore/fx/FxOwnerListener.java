package com.ch.rpgcore.fx;

import com.ch.rpgcore.CHRPGCore;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.UUID;

/**
 * 스킬 이펙트 주인 알려 주기 (클라 모드 이펙트 설정용).
 *  MythicMobs 가 스킬로 소환한 이펙트 몹(주인/부모가 플레이어)이 생기면
 *  근처 모드 유저에게 fxo|엔티티번호|주인UUID 를 보내요. 모드가 /설정 에 따라 숨기거나 줄여요.
 *  MythicMobs 가 있을 때만 등록돼요.
 */
public final class FxOwnerListener implements Listener {

    private final CHRPGCore plugin;

    public FxOwnerListener(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(io.lumine.mythic.bukkit.events.MythicMobSpawnEvent e) {
        Entity ent = e.getEntity();
        if (ent == null || ent instanceof Player) return;
        // 부모·주인은 소환 직후에 정해져서 한 틱 뒤에 확인해요
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!ent.isValid()) return;
            UUID owner = plugin.mythic().owner(ent);
            if (owner == null) return;
            String msg = "fxo|" + ent.getEntityId() + "|" + owner;
            for (Player p : ent.getWorld().getPlayers()) {
                if (p.getLocation().distanceSquared(ent.getLocation()) > 96 * 96) continue;
                plugin.clientChannel().send(p, msg);
            }
        }, 1L);
    }
}
