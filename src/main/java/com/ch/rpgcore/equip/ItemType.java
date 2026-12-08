package com.ch.rpgcore.equip;

/** 장비 아이템의 부위 종류. */
public enum ItemType {

    HAT("모자"),
    TOP("상의"),
    BOTTOM("하의"),
    SHOES("신발"),
    RING("반지"),
    NECKLACE("목걸이"),
    WEAPON("무기");

    private final String korean;

    ItemType(String korean) {
        this.korean = korean;
    }

    public String korean() { return korean; }

    public static ItemType parse(String text) {
        if (text == null) return null;
        String t = text.trim();
        for (ItemType type : values()) {
            if (type.korean.equals(t) || type.name().equalsIgnoreCase(t)) return type;
        }
        return switch (t) {
            case "투구", "헬멧" -> HAT;
            case "갑옷", "옷" -> TOP;
            case "바지" -> BOTTOM;
            case "부츠", "신" -> SHOES;
            case "검", "지팡이" -> WEAPON;
            default -> null;
        };
    }
}
