package com.ch.rpgcore.item;

import net.kyori.adventure.text.format.TextColor;

/** 장비 등급 6종. 클라 모드는 key 로 툴팁 테두리를 바꿔요 (chrpg:tooltip/<key>_frame). */
public enum Grade {

    COMMON("커먼", "common", 0xB4B9C0),
    UNCOMMON("언커먼", "uncommon", 0x5CC46A),
    RARE("레어", "rare", 0x4A90FF),
    EPIC("에픽", "epic", 0xB06CF5),
    LEGENDARY("레전더리", "legendary", 0xF5A524),
    MYTHIC("미식", "mythic", 0xFF4D6D);

    private final String korean;
    private final String key;
    private final int rgb;

    Grade(String korean, String key, int rgb) {
        this.korean = korean;
        this.key = key;
        this.rgb = rgb;
    }

    public String korean() { return korean; }
    public String key() { return key; }
    public TextColor color() { return TextColor.color(rgb); }
    /** 로어용 &#RRGGBB 형식이 아니라 Adventure 색으로 직접 써요. */
    public int rgb() { return rgb; }

    public static Grade parse(String text) {
        if (text == null) return null;
        String t = text.trim();
        for (Grade g : values()) {
            if (g.korean.equals(t) || g.key.equalsIgnoreCase(t) || g.name().equalsIgnoreCase(t)) return g;
        }
        return switch (t) {
            case "일반", "노말" -> COMMON;
            case "고급" -> UNCOMMON;
            case "희귀" -> RARE;
            case "영웅" -> EPIC;
            case "전설", "레전드" -> LEGENDARY;
            case "신화", "미시크", "미스틱" -> MYTHIC;
            default -> null;
        };
    }
}
