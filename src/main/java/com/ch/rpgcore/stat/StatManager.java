package com.ch.rpgcore.stat;

import com.ch.rpgcore.equip.EquipSlot;
import com.ch.rpgcore.equip.EquipmentStore;
import com.ch.rpgcore.item.RpgItems;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

/** 기본 스탯 + 장비 스탯 합계 계산과 적용 (체력, 이동속도). */
public final class StatManager {

    private final JavaPlugin plugin;
    private final EquipmentStore store;
    private final Map<UUID, EnumMap<Stat, Double>> totals = new HashMap<>();
    private final EnumMap<Stat, Double> base = new EnumMap<>(Stat.class);
    private final EnumMap<Stat, Double> caps = new EnumMap<>(Stat.class);

    private final NamespacedKey healthKey;
    private final NamespacedKey speedKey;

    private boolean healthScale;
    private double hearts;

    public StatManager(JavaPlugin plugin, EquipmentStore store) {
        this.plugin = plugin;
        this.store = store;
        this.healthKey = new NamespacedKey(plugin, "health");
        this.speedKey = new NamespacedKey(plugin, "speed");
    }

    public void loadConfig() {
        base.clear();
        caps.clear();
        ConfigurationSection b = plugin.getConfig().getConfigurationSection("base-stats");
        if (b != null) {
            for (String k : b.getKeys(false)) {
                Stat s = Stat.parse(k);
                if (s != null) base.put(s, b.getDouble(k));
            }
        }
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("caps");
        if (c != null) {
            for (String k : c.getKeys(false)) {
                Stat s = Stat.parse(k);
                if (s != null) caps.put(s, c.getDouble(k));
            }
        }
        healthScale = plugin.getConfig().getBoolean("health-scale.enabled", true);
        hearts = plugin.getConfig().getDouble("health-scale.hearts", 10);
    }

    /** 스탯 합계 (캡 적용 전). */
    public EnumMap<Stat, Double> rawTotals(Player p) {
        EnumMap<Stat, Double> sum = new EnumMap<>(Stat.class);
        for (Stat s : Stat.values()) sum.put(s, base.getOrDefault(s, 0.0));
        for (Map.Entry<EquipSlot, ItemStack> e : store.get(p.getUniqueId()).entrySet()) {
            ItemStack item = e.getValue();
            // 칸에 맞지 않는 아이템은 무시 (아이템 부위를 나중에 바꾼 경우)
            if (RpgItems.getType(item) != e.getKey().type()) continue;
            for (Map.Entry<Stat, Double> st : RpgItems.getStats(item).entrySet()) {
                sum.merge(st.getKey(), st.getValue(), Double::sum);
            }
        }
        return sum;
    }

    /** 실제로 적용되는 값 (캡 적용). */
    public double get(Player p, Stat stat) {
        EnumMap<Stat, Double> t = totals.get(p.getUniqueId());
        if (t == null) t = recalc(p);
        return t.getOrDefault(stat, 0.0);
    }

    public EnumMap<Stat, Double> all(Player p) {
        EnumMap<Stat, Double> t = totals.get(p.getUniqueId());
        if (t == null) t = recalc(p);
        return new EnumMap<>(t);
    }

    /** 다시 계산하고 체력/이동속도에 적용. 장비가 바뀔 때마다 불러요. */
    public EnumMap<Stat, Double> recalc(Player p) {
        EnumMap<Stat, Double> raw = rawTotals(p);
        EnumMap<Stat, Double> t = new EnumMap<>(Stat.class);
        for (Map.Entry<Stat, Double> e : raw.entrySet()) {
            double v = e.getValue();
            Double cap = caps.get(e.getKey());
            if (cap != null) v = Math.min(v, cap);
            t.put(e.getKey(), v);
        }
        totals.put(p.getUniqueId(), t);
        apply(p, t);
        return t;
    }

    public void forget(UUID uuid) {
        totals.remove(uuid);
    }

    private void apply(Player p, EnumMap<Stat, Double> t) {
        // 최대 체력
        AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
        if (hp != null) {
            hp.removeModifier(healthKey);
            double add = t.getOrDefault(Stat.HEALTH, 0.0);
            if (add != 0) {
                hp.addModifier(new AttributeModifier(healthKey, add,
                        AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
            }
            double max = hp.getValue();
            if (p.getHealth() > max) p.setHealth(Math.max(0.5, max));
        }
        if (healthScale) {
            p.setHealthScale(hearts * 2);
            p.setHealthScaled(true);
        } else {
            p.setHealthScaled(false);
        }

        // 이동속도 (%)
        AttributeInstance sp = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (sp != null) {
            sp.removeModifier(speedKey);
            double pct = t.getOrDefault(Stat.SPEED, 0.0);
            if (pct != 0) {
                sp.addModifier(new AttributeModifier(speedKey, pct / 100.0,
                        AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.ANY));
            }
        }
    }

    /** 플러그인 꺼질 때 붙인 효과를 떼요 (다른 플러그인과 꼬이지 않게). */
    public void clear(Player p) {
        AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
        if (hp != null) hp.removeModifier(healthKey);
        AttributeInstance sp = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (sp != null) sp.removeModifier(speedKey);
        totals.remove(p.getUniqueId());
    }
}
