package com.ch.rpgcore.stat;

import java.util.Locale;

/** RPG 스탯 8종. */
public enum Stat {

    ATTACK("공격력", "attack", false, "&c", 0xE5534B),
    MAGIC("마력", "magic", false, "&d", 0xB07CE8),
    HEALTH("체력", "health", false, "&a", 0x5CC46A),
    DEFENSE("방어력", "defense", false, "&7", 0x9AA4B0),
    CRIT_CHANCE("치명타확률", "crit_chance", true, "&e", 0xE8C547),
    CRIT_DAMAGE("치명타피해", "crit_damage", true, "&6", 0xE8913A),
    SPEED("이동속도", "speed", true, "&b", 0x5BC0EB),
    EVASION("회피", "evasion", true, "&3", 0x3FA7A0),
    COOLDOWN("쿨타임감소", "cooldown_reduction", true, "&9", 0x6C8CFF),
    /** 레이드 보스에게 주는 피해 +% (감정 옵션) */
    BOSS_DAMAGE("보스피해", "boss_damage", true, "&4", 0xC2403A),
    /** 레이드 장판(raidwarn) 피해 -% (감정 옵션) */
    WARN_REDUCE("장판피해감소", "warn_reduce", true, "&2", 0x4FA36B);

    private final String korean;
    private final String key;
    private final boolean percent;
    private final String color;
    private final int rgb;

    Stat(String korean, String key, boolean percent, String color, int rgb) {
        this.korean = korean;
        this.key = key;
        this.percent = percent;
        this.color = color;
        this.rgb = rgb;
    }

    /** 숨긴 스탯 (방어력은 없앴어요: 계산 · 표시에서 빠져요) */
    public boolean hidden() { return this == DEFENSE; }

    /** 보이는 스탯만 */
    public static Stat[] shown() {
        return java.util.Arrays.stream(values()).filter(s -> !s.hidden()).toArray(Stat[]::new);
    }

    /** 클라 모드 화면용 색 (RGB). */
    public int rgb() { return rgb; }

    /** 설정·명령어에 쓰는 한글 이름 (띄어쓰기 없음). */
    public String korean() { return korean; }

    /** 화면에 보일 이름 (띄어쓰기 있음). */
    public String display() {
        return switch (this) {
            case CRIT_CHANCE -> "치명타 확률";
            case CRIT_DAMAGE -> "치명타 피해량";
            case COOLDOWN -> "쿨타임 감소";
            case BOSS_DAMAGE -> "보스 피해";
            case WARN_REDUCE -> "장판 피해 감소";
            default -> korean;
        };
    }

    /** 아이템 데이터 저장용 영문 키. */
    public String key() { return key; }
    public boolean percent() { return percent; }
    public String color() { return color; }

    /** 소수점 둘째 자리까지 (뒤의 0 은 지움): 12, 12.5, 2.25 */
    public String format(double value) {
        String num = number(value);
        return percent ? num + "%" : num;
    }

    public static String number(double value) {
        String s = new java.math.BigDecimal(String.format(Locale.ROOT, "%.2f", value))
                .stripTrailingZeros().toPlainString();
        return s.equals("-0") ? "0" : s;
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
        if (t.equals("쿨감") || t.equals("쿨타임") || t.equals("쿨타임감소율")) return COOLDOWN;
        return null;
    }
}
