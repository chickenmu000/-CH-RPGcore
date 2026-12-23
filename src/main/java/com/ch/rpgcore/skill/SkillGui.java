package com.ch.rpgcore.skill;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.item.RpgItems;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * 스킬창 (54칸)
 *   위 4줄: 배운 스킬 (최대 36개)
 *   맨 아래: 스킬 칸 8개 (45~52) = 1, 2, 3, 4, R, F, 좌클릭, 우클릭
 *
 * 사용법: 아래 칸을 눌러 고른 뒤 위의 스킬을 누르면 그 칸에 장착.
 *         칸을 안 고르고 스킬을 누르면 빈 칸에 장착. 장착된 칸을 우클릭하면 해제.
 */
public final class SkillGui implements InventoryHolder {

    public static final int[] SLOT_POS = {45, 46, 47, 48, 49, 50, 51, 52};
    public static final int LIST_SIZE = 36;

    private final CHRPGCore plugin;
    private final UUID owner;
    private final boolean modded;
    private final Inventory inventory;
    /** 위쪽 칸 번호 -> 스킬 이름 */
    private final Map<Integer, String> listed = new HashMap<>();

    public SkillGui(CHRPGCore plugin, Player owner, boolean modded) {
        this.plugin = plugin;
        this.owner = owner.getUniqueId();
        this.modded = modded;
        this.inventory = Bukkit.createInventory(this, 54,
                RpgItems.color(plugin.getConfig().getString("skill-gui-title", "&8스킬")));
        render();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public UUID owner() { return owner; }

    public String skillAt(int raw) {
        return listed.get(raw);
    }

    public static int slotIndex(int raw) {
        for (int i = 0; i < SLOT_POS.length; i++) if (SLOT_POS[i] == raw) return i;
        return -1;
    }

    public void render() {
        inventory.clear();
        listed.clear();
        SkillManager sm = plugin.skills();
        Player dp = Bukkit.getPlayer(owner);
        SkillManager.Data d = dp != null ? sm.data(dp) : sm.data(owner);

        if (!modded) {
            ItemStack filler = simple(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
            for (int i = 36; i < 54; i++) inventory.setItem(i, filler);
        }

        int pos = 0;
        Player op = Bukkit.getPlayer(owner);
        for (Skill s : sm.jobSkills(op == null ? null : plugin.job(op))) {
            if (s.kind() == SkillKind.PASSIVE || pos >= LIST_SIZE) continue;
            listed.put(pos, s.name());
            boolean equipped = false;
            for (int i = 0; i < SkillManager.SLOTS; i++) {
                if (d.slots[i] != null && SkillManager.key(d.slots[i]).equals(SkillManager.key(s.name()))) equipped = true;
            }
            List<String> extra = new ArrayList<>();
            extra.add("");
            boolean usable = s.usableBy(plugin.job(Bukkit.getPlayer(owner)));
            if (!usable) extra.add("&c지금 무기로는 쓸 수 없어요");
            extra.add(equipped ? "&a장착 중" : (usable ? "&8클릭: 장착" : "&8" + s.jobsText() + " 무기 필요"));
            inventory.setItem(pos, skillItem(s, equipped ? "&a" : (usable ? "&f" : "&8"), extra));
            pos++;
        }

        for (int i = 0; i < SkillManager.SLOTS; i++) {
            Skill s = sm.slotSkill(d, i);
            boolean selected = d.selectedSlot == i;
            String prefix = selected ? "&6▶ " : "";
            String label = SkillKind.SLOT_LABELS[i];
            if (s == null || !sm.knows(d, s)) {
                Material pane = selected ? Material.YELLOW_STAINED_GLASS_PANE
                        : i == 5 ? Material.ORANGE_STAINED_GLASS_PANE
                        : i == 6 ? Material.LIGHT_BLUE_STAINED_GLASS_PANE
                        : Material.GRAY_STAINED_GLASS_PANE;
                inventory.setItem(SLOT_POS[i], simple(pane,
                        prefix + "&7[" + label + "] &8(비어 있음)",
                        List.of("&8장착 가능: &7" + SkillKind.kindForSlot(i) + " 스킬",
                                "&8클릭해서 고른 뒤 위에서 스킬을 누르세요.")));
            } else {
                inventory.setItem(SLOT_POS[i], skillItem(s, prefix + "&e[" + label + "] &f",
                        List.of("", "&8좌클릭: 이 칸 고르기", "&8우클릭: 해제")));
            }
        }
    }

    private ItemStack skillItem(Skill s, String namePrefix, List<String> extra) {
        List<String> lore = new ArrayList<>();
        String kindColor = switch (s.kind()) {
            case ULTIMATE -> "&6";
            case BASIC -> "&b";
            default -> "&7";
        };
        lore.add(kindColor + "[" + s.kind().korean() + "]  &7직업: &f" + s.jobsText());
        lore.add("&7피해: &f" + s.scalingText() + "  &7기본피해: &f" + Skill.fmt(s.baseDamage()));
        lore.add("&7쿨타임: &f" + Skill.fmt(s.cooldown()) + "초");
        if (!s.description().isEmpty()) {
            lore.add("");
            lore.addAll(s.description());
        }
        lore.addAll(extra);
        return styled(s.iconStack(), namePrefix + s.name(), lore);
    }

    /** 아이템(커스텀 모델 유지)에 이름·설명만 바꿔 씌우기 */
    static ItemStack styled(ItemStack item, String name, List<String> lore) {
        ItemMeta meta = item.getItemMeta();
        meta.displayName(RpgItems.color(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(RpgItems.color(s));
        meta.lore(l);
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    static ItemStack simple(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(RpgItems.color(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(RpgItems.color(s));
        meta.lore(l);
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }
}
