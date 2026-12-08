package com.ch.rpgcore.client;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.Set;

/**
 * 서버(CH-RPGcore)가 아이템에 저장한 등급을 읽어 툴팁 스타일을 정해요.
 * 아이템 데이터: PublicBukkitValues -> "ch-rpgcore:grade" = common ~ mythic
 * 스타일: chrpg:<등급>  -> 스프라이트 chrpg:tooltip/<등급>_background, _frame
 */
public final class GradeStyle {

    private static final Set<String> GRADES = Set.of("common", "uncommon", "rare", "epic", "legendary", "mythic");

    private GradeStyle() {}

    /** 등급이 없는 아이템이면 null. */
    public static Identifier of(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag tag = data.copyTag();
        CompoundTag bukkit = tag.getCompoundOrEmpty("PublicBukkitValues");
        String grade = bukkit.getStringOr("ch-rpgcore:grade", "");
        if (!GRADES.contains(grade)) return null;
        return Identifier.fromNamespaceAndPath("chrpg", grade);
    }
}
