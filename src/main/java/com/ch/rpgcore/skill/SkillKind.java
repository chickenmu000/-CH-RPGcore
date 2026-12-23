package com.ch.rpgcore.skill;

import java.util.Set;

/**
 * 스킬 종류와 장착 가능한 칸.
 *
 * 칸 번호: 0~3 = 1~4키, 4 = R, 5 = F, 6 = 좌클릭, 7 = 우클릭
 *   일반     : 1, 2, 3, 4, R, 우클릭   (좌클릭·F 제외)
 *   궁극기   : F 만
 *   기본공격 : 좌클릭 만
 */
public enum SkillKind {

    NORMAL("일반", Set.of(0, 1, 2, 3, 4, 7)),
    ULTIMATE("궁극기", Set.of(5)),
    BASIC("기본공격", Set.of(6)),
    /** 장착 없이 그 직업이면 늘 켜져 있어요 (trigger: damaged / timer:틱) */
    PASSIVE("패시브", Set.of());

    public static final String[] SLOT_LABELS = {"1", "2", "3", "4", "R", "F", "좌클릭", "우클릭"};

    private final String korean;
    private final Set<Integer> slots;

    SkillKind(String korean, Set<Integer> slots) {
        this.korean = korean;
        this.slots = slots;
    }

    public String korean() { return korean; }

    public boolean allows(int slot) {
        return slots.contains(slot);
    }

    /** 이 칸에 넣을 수 있는 종류 이름 (안내용). */
    public static String kindForSlot(int slot) {
        for (SkillKind k : values()) if (k.allows(slot)) return k.korean;
        return "?";
    }

    public static SkillKind parse(String text) {
        if (text == null) return null;
        String t = text.replace(" ", "").trim();
        for (SkillKind k : values()) {
            if (k.korean.equals(t) || k.name().equalsIgnoreCase(t)) return k;
        }
        return switch (t) {
            case "궁극", "궁", "궁극스킬", "ultimate" -> ULTIMATE;
            case "기본", "평타", "기본스킬", "basic" -> BASIC;
            case "일반스킬", "normal" -> NORMAL;
            case "패시브스킬", "passive" -> PASSIVE;
            default -> null;
        };
    }
}
