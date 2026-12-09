package com.ch.rpgcore.equip;

import java.util.*;

/**
 * 무기 종류 = 직업. 장비창에 낀 무기의 종류가 그 플레이어의 직업이에요.
 * 스킬 피해 기준 스탯: 피스톨·단검·대검 = 공격력 / 스태프·하프 = 마력
 */
public enum WeaponType {

    PISTOL("피스톨", false),
    DAGGER("단검", false),
    GREATSWORD("대검", false),
    STAFF("스태프", true),
    HARP("하프", true);

    private final String korean;
    private final boolean magic;

    WeaponType(String korean, boolean magic) {
        this.korean = korean;
        this.magic = magic;
    }

    public String korean() { return korean; }

    /** 스킬 피해에 쓰는 스탯 */
    public com.ch.rpgcore.stat.Stat damageStat() {
        return magic ? com.ch.rpgcore.stat.Stat.MAGIC : com.ch.rpgcore.stat.Stat.ATTACK;
    }

    public static WeaponType parse(String text) {
        if (text == null) return null;
        String t = text.replace(" ", "").trim();
        for (WeaponType w : values()) {
            if (w.korean.equals(t) || w.name().equalsIgnoreCase(t)) return w;
        }
        return switch (t.toLowerCase(Locale.ROOT)) {
            case "권총", "총", "건", "gun" -> PISTOL;
            case "대거", "dagger" -> DAGGER;
            case "검", "양손검", "sword" -> GREATSWORD;
            case "스태프", "지팡이", "staff" -> STAFF;
            case "하프", "harp", "악기" -> HARP;
            default -> null;
        };
    }

    public static String allKorean() {
        StringJoiner j = new StringJoiner(", ");
        for (WeaponType w : values()) j.add(w.korean);
        return j.toString();
    }

    public static String join(Collection<WeaponType> types) {
        if (types == null || types.isEmpty()) return "전체";
        StringJoiner j = new StringJoiner(", ");
        for (WeaponType w : values()) if (types.contains(w)) j.add(w.korean);
        return j.toString();
    }
}
