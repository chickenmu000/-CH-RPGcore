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
}
