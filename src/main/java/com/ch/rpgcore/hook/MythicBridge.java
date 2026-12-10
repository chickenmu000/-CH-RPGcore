package com.ch.rpgcore.hook;

import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.CustomComponentRegistry;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** MythicMobs 클래스를 직접 쓰는 부분. MythicMobs 가 있을 때만 불려요. */
final class MythicBridge {

    private MythicBridge() {}

    static void register(JavaPlugin plugin) {
        // com.ch.rpgcore.mythic 안의 @MythicMechanic (chrpgdamage) 등록
        new CustomComponentRegistry(plugin, "com.ch.rpgcore.mythic");
    }

    static boolean cast(Player player, String skill) {
        return MythicBukkit.inst().getAPIHelper().castSkill(player, skill);
    }

    static boolean isSkill(String name) {
        return MythicBukkit.inst().getSkillManager().getSkill(name).isPresent();
    }

    static boolean isMob(String name) {
        return MythicBukkit.inst().getMobManager().getMythicMob(name).isPresent();
    }

    /** MythicMobs 몹 소환, 주인 = 플레이어 (몹 스킬 안의 chrpgdamage 가 주인 스탯으로) */
    static org.bukkit.entity.Entity spawn(Player owner, String name, org.bukkit.Location at) {
        var mm = MythicBukkit.inst().getMobManager().getMythicMob(name).orElse(null);
        if (mm == null) return null;
        io.lumine.mythic.core.mobs.ActiveMob am = mm.spawn(io.lumine.mythic.bukkit.BukkitAdapter.adapt(at), 1);
        if (am == null) return null;
        am.setOwner(owner.getUniqueId());
        return am.getEntity().getBukkitEntity();
    }

    /** 몹의 주인 플레이어 UUID (없으면 null) */
    static java.util.UUID owner(org.bukkit.entity.Entity e) {
        var am = MythicBukkit.inst().getMobManager().getActiveMob(e.getUniqueId()).orElse(null);
        return am == null ? null : am.getOwner().orElse(null);
    }
}
