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
    /** 플레이어별 체력 배율 (RPG 최대체력 / 실제 최대체력). 1024 를 넘을 때만 1 보다 커요. */
    private final Map<UUID, Double> hpScale = new HashMap<>();
    /** 서버 최대 체력 한계 (spigot.yml settings.attribute.maxHealth.max, 없으면 1024) */
    private double hpLimit = 1024;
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
        try {
            hpLimit = Math.max(1, org.bukkit.Bukkit.spigot().getConfig()
                    .getDouble("settings.attribute.maxHealth.max", 1024));
        } catch (Throwable t) {
            hpLimit = 1024;
        }
        plugin.getLogger().info("최대 체력 한계: " + Stat.number(hpLimit) + " (spigot.yml)");
        hearts = plugin.getConfig().getDouble("health-scale.hearts", 10);
    }

    /** 스탯 합계 (캡 적용 전). */
    public EnumMap<Stat, Double> rawTotals(Player p) {
        return rawTotals(p, false);
    }

    /** raid = true 면 지금 월드와 상관없이 레이드 월드 기준 (장비 스탯 포함) */
    public EnumMap<Stat, Double> rawTotals(Player p, boolean raid) {
        EnumMap<Stat, Double> sum = new EnumMap<>(Stat.class);
        for (Stat s : Stat.values()) sum.put(s, s.hidden() ? 0.0 : base.getOrDefault(s, 0.0));
        EnumMap<Stat, Double> pct = new EnumMap<>(Stat.class);
        // 장비 스탯은 정해진 월드에서만 (config equipment-worlds, 기본 raid)
        if (raid || equipWorld(p.getWorld().getName())) for (Map.Entry<EquipSlot, ItemStack> e : store.get(p.getUniqueId()).entrySet()) {
            ItemStack item = e.getValue();
            // 칸에 맞지 않는 아이템은 무시 (아이템 부위를 나중에 바꾼 경우)
            if (RpgItems.getType(item) != e.getKey().type()) continue;
            for (Map.Entry<Stat, Double> st : RpgItems.getStats(item).entrySet()) {
                sum.merge(st.getKey(), st.getValue(), Double::sum);
            }
            for (RpgItems.Option o : RpgItems.getOptions(item)) pct.merge(o.stat(), o.pct(), Double::sum);
        }
        // 감정 옵션: 공격력·마력·체력·방어력은 합계의 %만큼, 확률·% 스탯은 그대로 +%
        for (Map.Entry<Stat, Double> e : pct.entrySet()) {
            Stat st = e.getKey();
            double v = sum.getOrDefault(st, 0.0);
            sum.put(st, st.percent() ? v + e.getValue() : v * (1 + e.getValue() / 100.0));
        }
        return sum;
    }

    /** 이 월드에서 장비 스탯이 적용되는지 */
    public boolean equipWorld(String world) {
        java.util.List<String> l = plugin.getConfig().getStringList("equipment-worlds");
        if (l.isEmpty()) l = java.util.List.of("raid");
        for (String w : l) if (w.equalsIgnoreCase(world) || w.equals("*")) return true;
        return false;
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
            // 아군 버프 (공격력 +15% 등)
            com.ch.rpgcore.CHRPGCore core = com.ch.rpgcore.CHRPGCore.get();
            if (core != null && core.buffs() != null) v *= 1 + core.buffs().percent(p, e.getKey()) / 100.0;
            Double cap = caps.get(e.getKey());
            if (cap != null) v = Math.min(v, cap);
            t.put(e.getKey(), v);
        }
        totals.put(p.getUniqueId(), t);
        apply(p, t);
        return t;
    }

    /** 레이드 월드에서 적용될 스탯 (장비창 표시 · 전투력용, 실제 적용은 안 해요) */
    public EnumMap<Stat, Double> raidStats(Player p) {
        EnumMap<Stat, Double> t = new EnumMap<>(Stat.class);
        for (Map.Entry<Stat, Double> e : rawTotals(p, true).entrySet()) {
            double v = e.getValue();
            Double cap = caps.get(e.getKey());
            if (cap != null) v = Math.min(v, cap);
            t.put(e.getKey(), v);
        }
        return t;
    }

    /**
     * 전투력 (레이드 기준 스탯)
     * = ((공격력 + 마력) × 3 + 체력 × 0.5) × (1 + 치명타확률% × 치명타피해% + 회피% + 이동속도%)
     */
    public long power(Player p) {
        return power(raidStats(p));
    }

    public static long power(Map<Stat, Double> t) {
        double atk = t.getOrDefault(Stat.ATTACK, 0.0), mag = t.getOrDefault(Stat.MAGIC, 0.0), hp = t.getOrDefault(Stat.HEALTH, 0.0);
        double cc = Math.max(0, Math.min(100, t.getOrDefault(Stat.CRIT_CHANCE, 0.0))) / 100.0;
        double cd = Math.max(0, t.getOrDefault(Stat.CRIT_DAMAGE, 0.0)) / 100.0;
        double ev = Math.max(0, t.getOrDefault(Stat.EVASION, 0.0)) / 100.0;
        double sp = Math.max(0, t.getOrDefault(Stat.SPEED, 0.0)) / 100.0;
        return Math.round(((atk + mag) * 3 + hp * 0.5) * (1 + cc * cd + ev + sp));
    }

    public void forget(UUID uuid) {
        totals.remove(uuid);
        hpScale.remove(uuid);
    }

    /** RPG 체력 배율 (1 이상). */
    public double hpScale(Player p) {
        return hpScale.getOrDefault(p.getUniqueId(), 1.0);
    }

    /** 다시 보내기 (모드가 hello 를 보냈을 때). */
    public void resendHpScale(Player p) {
        CHRPGCoreBridge.sendHpScale(p, hpScale(p));
    }

    /** RPG 최대 체력 (표시용). */
    public double rpgMaxHealth(Player p) {
        AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
        return (hp == null ? 20 : hp.getValue()) * hpScale(p);
    }

    /** StatManager 가 CHRPGCore 를 직접 몰라도 되게 하는 작은 연결. */
    private static final class CHRPGCoreBridge {
        static void sendHpScale(Player p, double scale) {
            com.ch.rpgcore.CHRPGCore core = com.ch.rpgcore.CHRPGCore.get();
            if (core != null && core.clientChannel() != null) {
                core.clientChannel().send(p, "hp|" + scale);
            }
        }
    }

    private void apply(Player p, EnumMap<Stat, Double> t) {
        // 최대 체력 (RPG 최대체력 = 기본 20 + 체력 스탯)
        // 마인크래프트는 최대 체력이 1024 까지라서, 넘으면 실제 체력은 1024 로 두고
        // 받는 피해·회복을 배율만큼 나눠서 "RPG 체력" 처럼 동작하게 해요.
        AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
        double scale = 1;
        if (hp != null) {
            hp.removeModifier(healthKey);
            double base = hp.getValue();
            double rpgMax = Math.max(1, base + t.getOrDefault(Stat.HEALTH, 0.0));
            double realMax = Math.min(rpgMax, hpLimit);
            double add = realMax - base;
            if (add != 0) {
                hp.addModifier(new AttributeModifier(healthKey, add,
                        AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
            }
            scale = rpgMax / realMax;
            double max = hp.getValue();
            if (p.getHealth() > max) p.setHealth(Math.max(0.5, max));
        }
        Double old = hpScale.put(p.getUniqueId(), scale);
        if (old == null || Math.abs(old - scale) > 1e-9) {
            CHRPGCoreBridge.sendHpScale(p, scale);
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
            double pct = com.ch.rpgcore.api.Suppress.on(p) ? 0 : t.getOrDefault(Stat.SPEED, 0.0);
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
