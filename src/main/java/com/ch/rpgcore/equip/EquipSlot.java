package com.ch.rpgcore.equip;

/**
 * 장비창의 칸 8개와 GUI 위치 (54칸 상자 기준).
 *
 *   . . . . . . . . .
 *   . . . . 모 . . . .
 *   . . 목 . 상 . 반 . .
 *   . . 무 . 하 . 반 . .
 *   . . . . 신 . . . .
 *   . . . . 스탯 . . . .
 */
public enum EquipSlot {

    HAT(ItemType.HAT, 13, "모자"),
    NECKLACE(ItemType.NECKLACE, 20, "목걸이"),
    TOP(ItemType.TOP, 22, "상의"),
    RING1(ItemType.RING, 24, "반지 1"),
    WEAPON(ItemType.WEAPON, 29, "무기"),
    BOTTOM(ItemType.BOTTOM, 31, "하의"),
    RING2(ItemType.RING, 33, "반지 2"),
    SHOES(ItemType.SHOES, 40, "신발");

    private final ItemType type;
    private final int guiSlot;
    private final String label;

    EquipSlot(ItemType type, int guiSlot, String label) {
        this.type = type;
        this.guiSlot = guiSlot;
        this.label = label;
    }

    public ItemType type() { return type; }
    public int guiSlot() { return guiSlot; }
    public String label() { return label; }

    public static EquipSlot byGuiSlot(int raw) {
        for (EquipSlot s : values()) if (s.guiSlot == raw) return s;
        return null;
    }
}
