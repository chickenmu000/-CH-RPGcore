package com.ch.rpgcore.stat;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.equip.EquipSlot;
import com.ch.rpgcore.item.RpgItems;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/**
 * 오버밸런스: 무기와 방어구 강화 차이가 크면 피해량 · 치유량 감소.
 *  장비 점수 = 등급 순서 × 20 + 강화 (도전자 0 · 숙련자 20 · 장인 40 · 초월자 60)
 *  차이 = |무기 점수 − 방어구 4부위 평균 점수| (빈 칸은 0점)
 *  허용 차이(3)를 넘는 1점마다 5% 감소, 최대 50%
 *  실제 적용은 CH-Play 레이드에서 해요. 여기서는 계산 · 표시만.
 */
public final class Overbalance {
    private static final NamespacedKey TIER = NamespacedKey.fromString("ch-upgrade:tier");
    private static final EquipSlot[] ARMOR = {EquipSlot.HAT, EquipSlot.TOP, EquipSlot.BOTTOM, EquipSlot.SHOES};

    private Overbalance() {
    }

    public record Info(double weapon, double armor, double gap, double penalty) {}

    private static ConfigurationSection cfg() {
        return CHRPGCore.get().getConfig().getConfigurationSection("overbalance");
    }

    private static List<String> tiers() {
        ConfigurationSection c = cfg();
        List<String> l = c == null ? List.of() : c.getStringList("tiers");
        return l.isEmpty() ? List.of("도전자", "숙련자", "장인", "초월자") : l;
    }

    private static double score(ItemStack it, List<String> tiers) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return 0;
        String t = it.getItemMeta().getPersistentDataContainer().get(TIER, PersistentDataType.STRING);
        int idx = t == null ? -1 : tiers.indexOf(t);
        if (idx < 0) return 0;
        return idx * 20 + RpgItems.getEnhance(it);
    }

    public static Info info(Player p) {
        ConfigurationSection c = cfg();
        boolean on = c == null || c.getBoolean("enabled", true);
        double allow = c == null ? 3 : c.getDouble("allow", 3);
        double per = c == null ? 5 : c.getDouble("per-point", 5);
        double max = c == null ? 50 : c.getDouble("max", 50);
        List<String> tiers = tiers();
        var eq = CHRPGCore.get().equipment();
        ItemStack weapon = eq.get(p.getUniqueId(), EquipSlot.WEAPON);
        double w = score(weapon, tiers);
        double a = 0;
        for (EquipSlot s : ARMOR) a += score(eq.get(p.getUniqueId(), s), tiers);
        a /= ARMOR.length;
        double gap = Math.abs(w - a);
        boolean hasWeapon = weapon != null && !weapon.getType().isAir();
        double pen = !on || !hasWeapon ? 0 : Math.min(max, Math.max(0, gap - allow) * per);
        return new Info(w, a, gap, pen);
    }

    /** 감소 % (0 = 없음) */
    public static double penalty(Player p) {
        try {
            return info(p).penalty();
        } catch (Throwable t) {
            return 0;
        }
    }

    /** "숙련자 +10" */
    public static String text(double score) {
        List<String> tiers = tiers();
        int s = (int) Math.floor(score + 1e-6);
        int idx = Math.max(0, Math.min(s / 20, tiers.size() - 1));
        return tiers.get(idx) + " +" + Math.max(0, s - idx * 20);
    }

    /** 채팅 · 툴팁용 한 줄 (없으면 null) */
    public static String line(Player p) {
        Info i;
        try {
            i = info(p);
        } catch (Throwable t) {
            return null;
        }
        if (i.penalty() <= 0) return null;
        String need = i.weapon() > i.armor() ? "방어구 강화 필요" : "무기 강화 필요";
        return "&c⚠ 오버밸런스 -" + Math.round(i.penalty()) + "% &7(무기 " + text(i.weapon()) + " / 방어구 평균 "
                + text(i.armor()) + ", " + need + ")";
    }
}
