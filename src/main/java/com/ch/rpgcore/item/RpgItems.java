package com.ch.rpgcore.item;

import com.ch.rpgcore.equip.ItemType;
import com.ch.rpgcore.equip.WeaponType;
import com.ch.rpgcore.stat.Stat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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
 *   ch-rpgcore:type          부위 (HAT, TOP, ... , WEAPON)
 *   ch-rpgcore:grade         등급 (common ~ mythic)  ← 클라 모드가 이걸 보고 툴팁 테두리를 바꿔요
 *   ch-rpgcore:untradeable   1 이면 거래 불가
 *   ch-rpgcore:stat_<키>     스탯 값 (double)
 *   ch-rpgcore:desc          설명 줄 (줄바꿈으로 구분, & 색코드)
 *
 * 로어와 이름 색은 이 데이터로 매번 새로 만들어요.
 */
public final class RpgItems {

    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.legacyAmpersand();

    private static NamespacedKey typeKey;
    private static NamespacedKey descKey;
    private static NamespacedKey gradeKey;
    private static NamespacedKey untradeableKey;
    private static NamespacedKey bindKey;
    private static NamespacedKey combatKey;
    private static NamespacedKey weaponKey;
    private static NamespacedKey levelKey;
    private static NamespacedKey enhanceKey;
    private static NamespacedKey baseNameKey;
    private static NamespacedKey optKey;
    /** 감정 옵션 아래에 붙는 안내 한 줄 (예: 승급해서 다시 감정하면 더 좋아져요) */
    private static NamespacedKey optNoteKey;
    private static final Map<Stat, NamespacedKey> statKeys = new EnumMap<>(Stat.class);

    private RpgItems() {}

    public static void init(Plugin plugin) {
        typeKey = new NamespacedKey(plugin, "type");
        descKey = new NamespacedKey(plugin, "desc");
        gradeKey = new NamespacedKey(plugin, "grade");
        untradeableKey = new NamespacedKey(plugin, "untradeable");
        bindKey = new NamespacedKey(plugin, "bind_on_equip");
        combatKey = new NamespacedKey(plugin, "combat_weapon");
        weaponKey = new NamespacedKey(plugin, "weapon_type");
        levelKey = new NamespacedKey(plugin, "level_req");
        enhanceKey = new NamespacedKey(plugin, "enhance");
        baseNameKey = new NamespacedKey(plugin, "base_name");
        optKey = new NamespacedKey(plugin, "opt");
        optNoteKey = new NamespacedKey(plugin, "opt_note");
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
        String raw = getString(item, typeKey);
        if (raw == null) return null;
        try {
            return ItemType.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 무기 종류 (무기가 아니거나 안 정했으면 null). */
    public static WeaponType getWeaponType(ItemStack item) {
        String raw = getString(item, weaponKey);
        if (raw == null) return null;
        return WeaponType.parse(raw); // 예전 DAGGER·GREATSWORD 도 검으로
    }

    public static void setWeaponType(ItemStack item, WeaponType type) {
        ItemMeta meta = item.getItemMeta();
        if (type == null) meta.getPersistentDataContainer().remove(weaponKey);
        else meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        refresh(item);
    }

    /** 착용 레벨 제한 (0 = 없음). */
    public static int getLevelReq(ItemStack item) {
        return getInt(item, levelKey);
    }

    public static void setLevelReq(ItemStack item, int level) {
        setInt(item, levelKey, Math.max(0, level));
    }

    /** 강화 수치 (+N, 0 = 없음). */
    public static int getEnhance(ItemStack item) {
        return getInt(item, enhanceKey);
    }

    public static void setEnhance(ItemStack item, int enhance) {
        setInt(item, enhanceKey, Math.max(0, enhance));
    }

    private static int getInt(ItemStack item, NamespacedKey key) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return 0;
        Integer v = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    private static void setInt(ItemStack item, NamespacedKey key, int value) {
        ItemMeta meta = item.getItemMeta();
        if (value == 0) meta.getPersistentDataContainer().remove(key);
        else meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, value);
        item.setItemMeta(meta);
        refresh(item);
    }

    /** 등급이 없으면 null. */
    public static Grade getGrade(ItemStack item) {
        String raw = getString(item, gradeKey);
        return raw == null ? null : Grade.parse(raw);
    }

    public static boolean isUntradeable(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        Byte b = item.getItemMeta().getPersistentDataContainer().get(untradeableKey, PersistentDataType.BYTE);
        return b != null && b == 1;
    }

    /** 장착하면 거래 불가가 되는 장비인지 (아직 장착 안 함) */
    public static boolean isBindOnEquip(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(bindKey, PersistentDataType.BYTE);
    }

    public static void setBindOnEquip(ItemStack item, boolean value) {
        ItemMeta meta = item.getItemMeta();
        if (value) meta.getPersistentDataContainer().set(bindKey, PersistentDataType.BYTE, (byte) 1);
        else meta.getPersistentDataContainer().remove(bindKey);
        item.setItemMeta(meta);
        refresh(item);
    }

    /** 장착 귀속: 거래 불가로 바꾸고 표시를 없애요 */
    public static void bind(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().remove(bindKey);
        meta.getPersistentDataContainer().set(untradeableKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        refresh(item);
    }

    /** 전투 모드에서 손에 쥐여 준 무기 복제본인지. */
    public static boolean isCombatCopy(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(combatKey, PersistentDataType.BYTE);
    }

    /** 장비 무기로 전투 모드용 복제본을 만들어요 (거래 불가 표시도 같이). */
    public static ItemStack makeCombatCopy(ItemStack weapon) {
        ItemStack copy = weapon.clone();
        copy.setAmount(1);
        ItemMeta meta = copy.getItemMeta();
        meta.getPersistentDataContainer().set(combatKey, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(untradeableKey, PersistentDataType.BYTE, (byte) 1);
        copy.setItemMeta(meta);
        return copy;
    }

    private static String stripColor(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]", "");
    }

    /** 장비 이름 바꾸기 (/장비이름). & 색 코드 가능 */
    public static void rename(ItemStack item, String name) {
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(baseNameKey, PersistentDataType.STRING, name);
        meta.displayName(color(name).decoration(TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
        refresh(item);
    }

    public static Map<Stat, Double> getStats(ItemStack item) {
        Map<Stat, Double> out = new EnumMap<>(Stat.class);
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return out;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        for (Stat s : Stat.values()) {
            if (s.hidden()) continue;
            Double v = pdc.get(statKeys.get(s), PersistentDataType.DOUBLE);
            if (v != null && v != 0) out.put(s, v);
        }
        return out;
    }

    // ── 감정 옵션 (CH-upgrade) ─────────────────────────────────────────

    /** 감정 옵션 한 줄: 스탯 +pct% */
    public record Option(Stat stat, double pct) {}

    /** 감정했는지 (옵션이 0줄이어도 감정했으면 true) */
    public static boolean isAppraised(ItemStack item) {
        return getString(item, optKey) != null;
    }

    /** 감정 옵션 (저장 형식: ATTACK:3.5;CRIT_CHANCE:2) */
    public static List<Option> getOptions(ItemStack item) {
        List<Option> out = new ArrayList<>();
        String raw = getString(item, optKey);
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split(";")) {
            String[] kv = part.split(":");
            if (kv.length != 2) continue;
            Stat st = Stat.parse(kv[0]);
            if (st == null || st.hidden()) continue;
            try {
                out.add(new Option(st, Double.parseDouble(kv[1])));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static void setOptions(ItemStack item, List<Option> options) {
        ItemMeta meta = item.getItemMeta();
        if (options == null) {
            meta.getPersistentDataContainer().remove(optKey);
        } else {
            StringJoiner j = new StringJoiner(";");
            for (Option o : options) j.add(o.stat().name() + ":" + Stat.number(o.pct()));
            meta.getPersistentDataContainer().set(optKey, PersistentDataType.STRING, j.toString());
        }
        item.setItemMeta(meta);
        refresh(item);
    }

    /** 감정 옵션 안내 (null 이면 지워요) */
    public static void setOptionNote(ItemStack item, String note) {
        ItemMeta meta = item.getItemMeta();
        if (note == null || note.isEmpty()) meta.getPersistentDataContainer().remove(optNoteKey);
        else meta.getPersistentDataContainer().set(optNoteKey, PersistentDataType.STRING, note);
        item.setItemMeta(meta);
        refresh(item);
    }

    public static String getOptionNote(ItemStack item) {
        return getString(item, optNoteKey);
    }

    private static String getString(ItemStack item, NamespacedKey key) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    // ── 쓰기 ──────────────────────────────────────────────────────────

    /** 아이템을 장비로 지정 (처음이면 기존 로어를 설명으로 옮기고, 등급이 없으면 커먼). */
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
        if (!pdc.has(gradeKey, PersistentDataType.STRING)) pdc.set(gradeKey, PersistentDataType.STRING, Grade.COMMON.key());
        item.setItemMeta(meta);
        refresh(item);
    }

    public static void setGrade(ItemStack item, Grade grade) {
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(gradeKey, PersistentDataType.STRING, grade.key());
        item.setItemMeta(meta);
        refresh(item);
    }

    public static void setUntradeable(ItemStack item, boolean value) {
        ItemMeta meta = item.getItemMeta();
        if (value) meta.getPersistentDataContainer().set(untradeableKey, PersistentDataType.BYTE, (byte) 1);
        else meta.getPersistentDataContainer().remove(untradeableKey);
        item.setItemMeta(meta);
        refresh(item);
    }

    public static void setStat(ItemStack item, Stat stat, double value) {
        ItemMeta meta = item.getItemMeta();
        if (value == 0) meta.getPersistentDataContainer().remove(statKeys.get(stat));
        else meta.getPersistentDataContainer().set(statKeys.get(stat), PersistentDataType.DOUBLE, value);
        item.setItemMeta(meta);
        refresh(item);
    }

    public static void setDescription(ItemStack item, List<String> lines) {
        ItemMeta meta = item.getItemMeta();
        if (lines == null || lines.isEmpty()) meta.getPersistentDataContainer().remove(descKey);
        else meta.getPersistentDataContainer().set(descKey, PersistentDataType.STRING, String.join("\n", lines));
        item.setItemMeta(meta);
        refresh(item);
    }

    /** 예전 이름 호환용. */
    public static void refreshLore(ItemStack item) {
        refresh(item);
    }

    /**
     * 이름 색(등급색)과 로어를 데이터로 다시 만들어요.
     *
     *   ◆ 레전더리 · 무기
     *
     *   공격력 +12.5
     *   치명타 확률 +3%
     *
     *   (설명)
     *
     *   거래 불가
     */
    public static void refresh(ItemStack item) {
        ItemType type = getType(item);
        Grade grade = getGrade(item);
        boolean untradeable = isUntradeable(item);
        if (type == null && grade == null && !untradeable && getEnhance(item) == 0) return;

        ItemMeta meta = item.getItemMeta();

        // 이름: 원래 이름(처음 한 번 저장) + 강화 수치, 색은 등급색
        int enhance = getEnhance(item);
        if (grade != null || enhance > 0) {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            String baseName = pdc.get(baseNameKey, PersistentDataType.STRING);
            if (baseName != null && meta.displayName() != null) {
                String now = PlainTextComponentSerializer.plainText().serialize(meta.displayName())
                        .replaceFirst("^\\+\\d+\\s+", "");
                // 이름이 바뀌었으면 (모루 등) 그 이름을 기억해요
                if (!now.isBlank() && !now.equals(baseName) && !now.equals(stripColor(baseName))) {
                    baseName = now;
                    pdc.set(baseNameKey, PersistentDataType.STRING, baseName);
                }
            }
            if (baseName == null && meta.displayName() != null) {
                baseName = PlainTextComponentSerializer.plainText().serialize(meta.displayName())
                        .replaceFirst("^\\+\\d+\\s+", "");
                pdc.set(baseNameKey, PersistentDataType.STRING, baseName);
            }
            Component name = baseName != null ? (baseName.indexOf('&') >= 0 ? color(baseName) : Component.text(baseName))
                    : Component.translatable(item.translationKey());
            if (grade != null && (baseName == null || baseName.indexOf('&') < 0)) name = name.color(grade.color());
            if (enhance > 0) {
                name = Component.text("+" + enhance + " ").color(TextColor.color(0xF5D76E)).append(name);
            }
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        }

        List<Component> lore = new ArrayList<>();
        if (grade != null || type != null) {
            Component head = Component.empty().decoration(TextDecoration.ITALIC, false);
            if (grade != null) head = head.append(Component.text("◆ " + grade.korean()).color(grade.color()));
            if (type != null) {
                WeaponType wt = type == ItemType.WEAPON ? getWeaponType(item) : null;
                String label = type.korean() + (wt != null ? " · " + wt.korean() : "");
                head = head.append(Component.text((grade != null ? " · " : "") + label)
                        .color(TextColor.color(0x8A8A96)));
            }
            lore.add(head);
        }

        Map<Stat, Double> stats = getStats(item);
        if (!stats.isEmpty()) {
            lore.add(Component.empty());
            for (Map.Entry<Stat, Double> e : stats.entrySet()) {
                Stat s = e.getKey();
                double v = e.getValue();
                lore.add(color(s.color() + s.display() + " " + (v > 0 ? "+" : "") + s.format(v)));
            }
        }

        List<Option> opts = getOptions(item);
        if (!opts.isEmpty()) {
            lore.add(Component.empty());
            lore.add(color("&b감정 옵션"));
            for (Option o : opts) {
                lore.add(color("&3◇ " + o.stat().color() + o.stat().display() + " " + (o.pct() >= 0 ? "+" : "")
                        + Stat.number(o.pct()) + "%"));
            }
            String note = meta.getPersistentDataContainer().get(optNoteKey, PersistentDataType.STRING);
            if (note != null && !note.isEmpty()) lore.add(color(note));
        }

        String desc = meta.getPersistentDataContainer().get(descKey, PersistentDataType.STRING);
        if (desc != null && !desc.isEmpty()) {
            lore.add(Component.empty());
            for (String line : desc.split("\n", -1)) lore.add(color(line));
        }

        if (type == ItemType.WEAPON && getWeaponType(item) == null) {
            lore.add(Component.empty());
            lore.add(color("&c무기 종류 없음 &8(/rpg 무기종류 <종류>)"));
        }
        if (untradeable) {
            lore.add(Component.empty());
            lore.add(color("&c거래 불가"));
        } else if (isBindOnEquip(item)) {
            lore.add(Component.empty());
            lore.add(color("&e장착하면 거래 불가"));
        }
        meta.lore(lore);
        item.setItemMeta(meta);
    }
}
