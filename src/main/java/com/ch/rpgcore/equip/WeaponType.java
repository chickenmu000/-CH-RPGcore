package com.ch.rpgcore.equip;

import java.util.*;

/**
 * 무기 종류 = 직업. 장비창에 낀 무기의 종류가 그 플레이어의 직업이에요.
 * 스킬 피해 기준 스탯: 활·검 = 공격력 / 스태프·힐링 스태프 = 마력
 * (예전 단검·대검은 전부 검으로 읽어요)
 */
public enum WeaponType {

    /** 활 (예전 이름 피스톨, 저장된 값 PISTOL 은 그대로) */
    PISTOL("활", false),
    SWORD("검", false),
    STAFF("스태프", true),
    /** 힐링 스태프 (바드). 예전 이름 하프, 저장된 값 HARP 는 그대로 */
    HARP("힐링 스태프", true);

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
            case "피스톨", "권총", "총", "건", "gun", "bow", "석궁", "crossbow" -> PISTOL;
            case "단검", "대검", "대거", "양손검", "한손검", "dagger", "greatsword" -> SWORD;
            case "스태프", "지팡이", "staff" -> STAFF;
            case "힐링스태프", "힐링", "힐스태프", "힐링지팡이", "healingstaff", "하프", "harp", "악기" -> HARP;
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
