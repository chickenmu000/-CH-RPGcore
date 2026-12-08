package com.ch.rpgcore.item;

import com.ch.rpgcore.equip.ItemType;
import com.ch.rpgcore.stat.Stat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.*;

/**
 * 장비 아이템 데이터 읽기/쓰기.
 *
 * 아이템 안(PersistentDataContainer)에 저장:
 *   chrpg:type          부위 (HAT, TOP, ... , WEAPON)
 *   chrpg:stat_<키>     스탯 값 (double)
 *   chrpg:desc          설명 줄 (줄바꿈으로 구분, & 색코드)
 *
 * 로어는 이 데이터로 매번 새로 만들어요. 그래서 로어를 손으로 고쳐도 스탯은 바뀌지 않아요.
 */
public final class RpgItems {

    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.legacyAmpersand();

    private static NamespacedKey typeKey;
    private static NamespacedKey descKey;
    private static final Map<Stat, NamespacedKey> statKeys = new EnumMap<>(Stat.class);

    private RpgItems() {}

    public static void init(Plugin plugin) {
        typeKey = new NamespacedKey(plugin, "type");
        descKey = new NamespacedKey(plugin, "desc");
        for (Stat s : Stat.values()) statKeys.put(s, new NamespacedKey(plugin, "stat_" + s.key()));
    }

    public static Component color(String text) {
        return AMP.deserialize(text == null ? "" : text).decoration(TextDecoration.ITALIC, false);
    }

    // ── 읽기 ──────────────────────────────────────────────────────────

    public static boolean isEquipment(ItemStack item) {
        return getType(item) != null;
    }

    public static ItemType getType(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        String raw = item.getItemMeta().getPersistentDataContainer().get(typeKey, PersistentDataType.STRING);
        if (raw == null) return null;
        try {
            return ItemType.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static Map<Stat, Double> getStats(ItemStack item) {
        Map<Stat, Double> out = new EnumMap<>(Stat.class);
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return out;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        for (Stat s : Stat.values()) {
            Double v = pdc.get(statKeys.get(s), PersistentDataType.DOUBLE);
            if (v != null && v != 0) out.put(s, v);
        }
        return out;
    }

    // ── 쓰기 ──────────────────────────────────────────────────────────

    /** 아이템을 장비로 지정 (처음이면 기존 로어를 설명으로 옮겨요). */
    public static void setType(ItemStack item, ItemType type) {
        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (!pdc.has(typeKey, PersistentDataType.STRING) && !pdc.has(descKey, PersistentDataType.STRING)) {
            List<Component> lore = meta.lore();
            if (lore != null && !lore.isEmpty()) {
                List<String> lines = new ArrayList<>();
                for (Component c : lore) lines.add(AMP.serialize(c));
                pdc.set(descKey, PersistentDataType.STRING, String.join("\n", lines));
            }
        }
        pdc.set(typeKey, PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        refreshLore(item);
    }

    public static void setStat(ItemStack item, Stat stat, double value) {
        ItemMeta meta = item.getItemMeta();
        if (value == 0) meta.getPersistentDataContainer().remove(statKeys.get(stat));
        else meta.getPersistentDataContainer().set(statKeys.get(stat), PersistentDataType.DOUBLE, value);
        item.setItemMeta(meta);
        refreshLore(item);
    }

    public static void setDescription(ItemStack item, List<String> lines) {
        ItemMeta meta = item.getItemMeta();
        if (lines == null || lines.isEmpty()) meta.getPersistentDataContainer().remove(descKey);
        else meta.getPersistentDataContainer().set(descKey, PersistentDataType.STRING, String.join("\n", lines));
        item.setItemMeta(meta);
        refreshLore(item);
    }

    /** 데이터로 로어를 다시 만들어요. */
    public static void refreshLore(ItemStack item) {
        ItemType type = getType(item);
        if (type == null) return;
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = new ArrayList<>();
        lore.add(color("&8[ " + type.korean() + " ]"));

        Map<Stat, Double> stats = getStats(item);
        if (!stats.isEmpty()) {
            lore.add(Component.empty());
            for (Map.Entry<Stat, Double> e : stats.entrySet()) {
                Stat s = e.getKey();
                double v = e.getValue();
                lore.add(color(s.color() + s.display() + " " + (v > 0 ? "+" : "") + s.format(v)));
            }
        }

        String desc = meta.getPersistentDataContainer().get(descKey, PersistentDataType.STRING);
        if (desc != null && !desc.isEmpty()) {
            lore.add(Component.empty());
            for (String line : desc.split("\n", -1)) lore.add(color(line));
        }
        meta.lore(lore);
        item.setItemMeta(meta);
    }
}
