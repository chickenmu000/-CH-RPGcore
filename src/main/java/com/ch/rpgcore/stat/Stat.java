package com.ch.rpgcore.stat;

import java.util.Locale;

/** RPG 스탯 8종. */
public enum Stat {

    ATTACK("공격력", "attack", false, "&c"),
    MAGIC("마력", "magic", false, "&d"),
    HEALTH("체력", "health", false, "&a"),
    DEFENSE("방어력", "defense", false, "&7"),
    CRIT_CHANCE("치명타확률", "crit_chance", true, "&e"),
    CRIT_DAMAGE("치명타피해", "crit_damage", true, "&6"),
    SPEED("이동속도", "speed", true, "&b"),
    EVASION("회피", "evasion", true, "&3");

    private final String korean;
    private final String key;
    private final boolean percent;
    private final String color;

    Stat(String korean, String key, boolean percent, String color) {
        this.korean = korean;
        this.key = key;
        this.percent = percent;
        this.color = color;
    }

    /** 설정·명령어에 쓰는 한글 이름 (띄어쓰기 없음). */
    public String korean() { return korean; }

    /** 화면에 보일 이름 (띄어쓰기 있음). */
    public String display() {
        return switch (this) {
            case CRIT_CHANCE -> "치명타 확률";
            case CRIT_DAMAGE -> "치명타 피해량";
            default -> korean;
        };
    }

    /** 아이템 데이터 저장용 영문 키. */
    public String key() { return key; }
    public boolean percent() { return percent; }
    public String color() { return color; }

    public String format(double value) {
        String num = (Math.abs(value - Math.rint(value)) < 1e-9)
                ? String.valueOf((long) Math.rint(value))
                : String.format(Locale.ROOT, "%.1f", value);
        return percent ? num + "%" : num;
    }

    /** 한글 이름(띄어쓰기 무시), 영문 키, enum 이름 모두 받아요. 못 찾으면 null. */
    public static Stat parse(String text) {
        if (text == null) return null;
        String t = text.replace(" ", "").trim();
        for (Stat s : values()) {
            if (s.korean.equals(t) || s.key.equalsIgnoreCase(t) || s.name().equalsIgnoreCase(t)) return s;
        }
        if (t.equals("치명타피해량")) return CRIT_DAMAGE;
        if (t.equals("치확")) return CRIT_CHANCE;
        if (t.equals("치피")) return CRIT_DAMAGE;
        if (t.equals("이속")) return SPEED;
        return null;
    }
}
