package com.ch.rpgcore.equip;

import java.util.*;

/** 무기 종류 = 직업. 장비창에 낀 무기의 종류가 그 플레이어의 직업이에요. */
public enum WeaponType {

    PISTOL("피스톨"),
    DAGGER("단검"),
    GREATSWORD("대검"),
    STAFF("스태프"),
    HARP("하프");

    private final String korean;

    WeaponType(String korean) {
        this.korean = korean;
    }

    public String korean() { return korean; }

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
