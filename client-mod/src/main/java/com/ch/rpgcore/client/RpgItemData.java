package com.ch.rpgcore.client;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 서버(CH-RPGcore)가 아이템에 넣은 데이터 읽기 (PublicBukkitValues -> ch-rpgcore:*). */
public final class RpgItemData {

    /** 서버 Stat 과 같은 순서·키 */
    public record StatDef(String key, String name, int rgb, boolean percent) {}

    public static final List<StatDef> STATS = List.of(
            new StatDef("attack", "공격력", 0xE5534B, false),
            new StatDef("magic", "마력", 0xB07CE8, false),
            new StatDef("health", "체력", 0x5CC46A, false),
            new StatDef("defense", "방어력", 0x9AA4B0, false),
            new StatDef("crit_chance", "치명타 확률", 0xE8C547, true),
            new StatDef("crit_damage", "치명타 피해량", 0xE8913A, true),
            new StatDef("speed", "이동속도", 0x5BC0EB, true),
            new StatDef("evasion", "회피", 0x3FA7A0, true),
            new StatDef("cooldown_reduction", "쿨타임 감소", 0x6C8CFF, true),
            new StatDef("boss_damage", "보스 피해", 0xC2403A, true),
            new StatDef("warn_reduce", "장판 피해 감소", 0x4FA36B, true));

    public record StatValue(StatDef def, double value) {}

    public String type = "";        // HAT, TOP, ..., WEAPON
    public String grade = "";       // common ~ mythic
    public String weapon = "";      // PISTOL(활) ...
    public int levelReq;
    public int enhance;
    public boolean untradeable;
    public final List<StatValue> stats = new ArrayList<>();
    public final List<String> desc = new ArrayList<>();
    /** 감정 옵션 (%), 감정 안 했으면 비어 있음 */
    public final List<StatValue> options = new ArrayList<>();
    /** 감정 옵션 아래 안내 (예: 다시 감정하면 더 좋아져요) */
    public String optNote = "";

    private RpgItemData() {}

    private static CompoundTag bukkit(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag pbv = data.copyTag().getCompoundOrEmpty("PublicBukkitValues");
        return pbv.isEmpty() ? null : pbv;
    }

    /** 부위가 있는 RPG 장비인지. */
    public static boolean isRpg(ItemStack stack) {
        CompoundTag t = bukkit(stack);
        return t != null && !t.getStringOr("ch-rpgcore:type", "").isEmpty();
    }

    public static RpgItemData read(ItemStack stack) {
        CompoundTag t = bukkit(stack);
        RpgItemData d = new RpgItemData();
        if (t == null) return d;
        d.type = t.getStringOr("ch-rpgcore:type", "");
        d.grade = t.getStringOr("ch-rpgcore:grade", "");
        d.weapon = t.getStringOr("ch-rpgcore:weapon_type", "");
        d.levelReq = 0; // 착용 레벨 제한은 없앴어요
        d.enhance = t.getIntOr("ch-rpgcore:enhance", 0);
        d.untradeable = t.getByteOr("ch-rpgcore:untradeable", (byte) 0) == 1;
        for (StatDef def : STATS) {
            if (def.key().equals("defense")) continue; // 방어력은 없앴어요
            double v = t.getDoubleOr("ch-rpgcore:stat_" + def.key(), 0);
            if (v != 0) d.stats.add(new StatValue(def, v));
        }
        String opt = t.getStringOr("ch-rpgcore:opt", "");
        if (!opt.isEmpty()) {
            for (String part : opt.split(";")) {
                String[] kv = part.split(":");
                if (kv.length != 2) continue;
                StatDef def = byEnum(kv[0]);
                if (def == null || def.key().equals("defense")) continue;
                try {
                    d.options.add(new StatValue(def, Double.parseDouble(kv[1])));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        d.optNote = t.getStringOr("ch-rpgcore:opt_note", "").replace('&', '§');
        String desc = t.getStringOr("ch-rpgcore:desc", "");
        if (!desc.isEmpty()) {
            for (String line : desc.split("\n", -1)) d.desc.add(line.replace('&', '§'));
        }
        return d;
    }

    /** 서버 Stat enum 이름 -> 정의 */
    private static StatDef byEnum(String name) {
        return switch (name) {
            case "ATTACK" -> STATS.get(0);
            case "MAGIC" -> STATS.get(1);
            case "HEALTH" -> STATS.get(2);
            case "DEFENSE" -> STATS.get(3);
            case "CRIT_CHANCE" -> STATS.get(4);
            case "CRIT_DAMAGE" -> STATS.get(5);
            case "SPEED" -> STATS.get(6);
            case "EVASION" -> STATS.get(7);
            case "COOLDOWN" -> STATS.get(8);
            case "BOSS_DAMAGE" -> STATS.get(9);
            case "WARN_REDUCE" -> STATS.get(10);
            default -> null;
        };
    }

    // ── 표시용 ────────────────────────────────────────────────────────

    public String gradeName() {
        return switch (grade) {
            case "common" -> "커먼";
            case "uncommon" -> "언커먼";
            case "rare" -> "레어";
            case "epic" -> "에픽";
            case "legendary" -> "레전더리";
            case "mythic" -> "미식";
            default -> "";
        };
    }

    public int gradeColor() {
        return switch (grade) {
            case "uncommon" -> 0xFF5CC46A;
            case "rare" -> 0xFF4A90FF;
            case "epic" -> 0xFFB06CF5;
            case "legendary" -> 0xFFF5A524;
            case "mythic" -> 0xFFFF4D6D;
            default -> 0xFFB4B9C0;
        };
    }

    public String partName() {
        String part = switch (type) {
            case "HAT" -> "모자";
            case "TOP" -> "상의";
            case "BOTTOM" -> "하의";
            case "SHOES" -> "신발";
            case "RING" -> "반지";
            case "NECKLACE" -> "목걸이";
            case "WEAPON" -> "무기";
            default -> type;
        };
        String w = switch (weapon) {
            case "PISTOL", "BOW" -> "활";
            case "SWORD", "DAGGER", "GREATSWORD" -> "검";
            case "STAFF" -> "스태프";
            case "HARP" -> "힐링 스태프";
            default -> "";
        };
        return w.isEmpty() ? part : part + " · " + w;
    }

    /** 대표 스탯: 무기는 공격력(없으면 마력), 방어구는 방어력, 나머지는 첫 스탯. */
    public StatValue mainStat() {
        if (stats.isEmpty()) return null;
        String want = switch (type) {
            case "WEAPON" -> has("attack") ? "attack" : "magic";
            case "HAT", "TOP", "BOTTOM", "SHOES" -> "health";
            default -> "";
        };
        for (StatValue s : stats) if (s.def().key().equals(want)) return s;
        return stats.get(0);
    }

    private boolean has(String key) {
        for (StatValue s : stats) if (s.def().key().equals(key)) return true;
        return false;
    }

    public static String num(double v, boolean percent) {
        String s = new java.math.BigDecimal(String.format(Locale.ROOT, "%.2f", v)).stripTrailingZeros().toPlainString();
        if (s.equals("-0")) s = "0";
        return percent ? s + "%" : s;
    }
}
