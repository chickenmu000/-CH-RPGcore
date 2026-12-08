package com.ch.rpgcore.hook;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

/** MythicMobs 연동. 없어도 CH-RPGcore 는 정상 동작 (기본 스킬 방식만). */
public final class MythicHook {

    private final JavaPlugin plugin;
    private boolean available = false;

    public MythicHook(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void init() {
        if (!Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) {
            plugin.getLogger().info("MythicMobs 없음 - 기본 스킬 방식만 사용해요.");
            return;
        }
        try {
            MythicBridge.register(plugin);
            available = true;
            plugin.getLogger().info("MythicMobs 연동 완료 - chrpgdamage 메카닉 사용 가능");
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "MythicMobs 연동 실패 (버전 확인 필요)", t);
        }
    }

    public boolean available() {
        return available;
    }

    public boolean cast(Player player, String skill) {
        if (!available) return false;
        try {
            return MythicBridge.cast(player, skill);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "MythicMobs 스킬 실행 오류: " + skill, t);
            return false;
        }
    }
}
