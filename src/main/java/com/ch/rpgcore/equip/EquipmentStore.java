package com.ch.rpgcore.equip;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/** 플레이어별 장착 장비 (plugins/CH-RPGcore/players/<uuid>.yml). */
public final class EquipmentStore {

    private final JavaPlugin plugin;
    private final Map<UUID, EnumMap<EquipSlot, ItemStack>> cache = new HashMap<>();

    public EquipmentStore(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    private File file(UUID uuid) {
        return new File(plugin.getDataFolder(), "players/" + uuid + ".yml");
    }

    public EnumMap<EquipSlot, ItemStack> get(UUID uuid) {
        return cache.computeIfAbsent(uuid, this::load);
    }

    public ItemStack get(UUID uuid, EquipSlot slot) {
        ItemStack item = get(uuid).get(slot);
        return item == null ? null : item.clone();
    }

    public void set(UUID uuid, EquipSlot slot, ItemStack item) {
        EnumMap<EquipSlot, ItemStack> map = get(uuid);
        if (item == null || item.getType().isAir()) map.remove(slot);
        else map.put(slot, item.clone());
        save(uuid);
    }

    public boolean isLoaded(UUID uuid) {
        return cache.containsKey(uuid);
    }

    private EnumMap<EquipSlot, ItemStack> load(UUID uuid) {
        EnumMap<EquipSlot, ItemStack> map = new EnumMap<>(EquipSlot.class);
        File f = file(uuid);
        if (!f.exists()) return map;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(f);
        for (EquipSlot slot : EquipSlot.values()) {
            ItemStack item = yml.getItemStack("equipment." + slot.name());
            if (item != null && !item.getType().isAir()) map.put(slot, item);
        }
        return map;
    }

    public void save(UUID uuid) {
        EnumMap<EquipSlot, ItemStack> map = cache.get(uuid);
        if (map == null) return;
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<EquipSlot, ItemStack> e : map.entrySet()) {
            yml.set("equipment." + e.getKey().name(), e.getValue());
        }
        File f = file(uuid);
        f.getParentFile().mkdirs();
        try {
            yml.save(f);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "장비 저장 실패: " + uuid, ex);
        }
    }

    /** 저장하고 메모리에서 내려요 (접속 종료 시). */
    public void unload(UUID uuid) {
        save(uuid);
        cache.remove(uuid);
    }

    public void saveAll() {
        for (UUID uuid : cache.keySet()) save(uuid);
    }
}
