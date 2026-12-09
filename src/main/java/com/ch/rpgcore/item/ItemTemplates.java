package com.ch.rpgcore.item;

import com.ch.rpgcore.equip.ItemType;
import com.ch.rpgcore.stat.Stat;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.*;

/** items.yml 의 장비 템플릿. */
public final class ItemTemplates {

    private final JavaPlugin plugin;
    private final Map<String, ConfigurationSection> templates = new LinkedHashMap<>();

    public ItemTemplates(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "items.yml");
        if (!file.exists()) plugin.saveResource("items.yml", false);
        templates.clear();
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection items = yml.getConfigurationSection("items");
        if (items == null) return;
        for (String id : items.getKeys(false)) {
            ConfigurationSection sec = items.getConfigurationSection(id);
            if (sec == null) continue;
            if (ItemType.parse(sec.getString("type")) == null) {
                plugin.getLogger().warning("items.yml: '" + id + "' 의 type 이 잘못됐어요: " + sec.getString("type"));
                continue;
            }
            templates.put(id, sec);
        }
    }

    public Set<String> ids() {
        return templates.keySet();
    }

    /** 없는 ID 면 null. */
    public ItemStack create(String id, int amount) {
        ConfigurationSection sec = templates.get(id);
        if (sec == null) return null;

        Material mat = Material.matchMaterial(sec.getString("material", "PAPER"));
        if (mat == null || !mat.isItem() || mat.isAir()) {
            plugin.getLogger().warning("items.yml: '" + id + "' 의 material 이 잘못됐어요. PAPER 로 대신해요.");
            mat = Material.PAPER;
        }
        ItemStack item = new ItemStack(mat, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(RpgItems.color(sec.getString("name", id)));
        int cmd = sec.getInt("custom-model-data", 0);
        if (cmd != 0) meta.setCustomModelData(cmd);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        meta.setUnbreakable(sec.getBoolean("unbreakable", true));
        meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        item.setItemMeta(meta);

        RpgItems.setDescription(item, sec.getStringList("description"));
        RpgItems.setType(item, ItemType.parse(sec.getString("type")));
        Grade grade = Grade.parse(sec.getString("grade", "커먼"));
        if (grade == null) {
            plugin.getLogger().warning("items.yml: '" + id + "' 의 grade 가 잘못됐어요. 커먼으로 해요.");
            grade = Grade.COMMON;
        }
        RpgItems.setGrade(item, grade);
        if (ItemType.parse(sec.getString("type")) == ItemType.WEAPON) {
            com.ch.rpgcore.equip.WeaponType wt = com.ch.rpgcore.equip.WeaponType.parse(sec.getString("weapon", ""));
            if (wt == null) {
                plugin.getLogger().warning("items.yml: 무기 '" + id + "' 에 weapon(무기 종류)이 없어요. ("
                        + com.ch.rpgcore.equip.WeaponType.allKorean() + ")");
            } else {
                RpgItems.setWeaponType(item, wt);
            }
        }
        if (sec.getBoolean("untradeable", false)) RpgItems.setUntradeable(item, true);
        if (sec.getInt("level", 0) > 0) RpgItems.setLevelReq(item, sec.getInt("level"));
        if (sec.getInt("enhance", 0) > 0) RpgItems.setEnhance(item, sec.getInt("enhance"));

        ConfigurationSection stats = sec.getConfigurationSection("stats");
        if (stats != null) {
            for (String key : stats.getKeys(false)) {
                Stat s = Stat.parse(key);
                if (s == null) {
                    plugin.getLogger().warning("items.yml: '" + id + "' 에 모르는 스탯이 있어요: " + key);
                    continue;
                }
                RpgItems.setStat(item, s, stats.getDouble(key));
            }
        }
        return item;
    }
}
