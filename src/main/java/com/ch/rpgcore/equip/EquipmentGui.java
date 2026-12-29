package com.ch.rpgcore.equip;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.item.RpgItems;
import com.ch.rpgcore.stat.Stat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

/** 장비창 GUI (54칸). 실제 아이템은 EquipmentStore 에 있고, 이 창은 보여주기만 해요. */
public final class EquipmentGui implements InventoryHolder {

    public static final int STATS_SLOT = 49;

    private final CHRPGCore plugin;
    private final UUID owner;
    private final boolean readOnly;
    /** 보는 사람이 클라 모드 사용자면 장비만 넣어요 (빈 칸·스탯은 모드가 그림). */
    private final boolean modded;
    private final Inventory inventory;

    public EquipmentGui(CHRPGCore plugin, Player owner, boolean readOnly, boolean modded) {
        this.plugin = plugin;
        this.owner = owner.getUniqueId();
        this.readOnly = readOnly;
        this.modded = modded;
        String title = plugin.getConfig().getString("gui-title", "&8장비창");
        if (readOnly) title = title + " &8- " + owner.getName();
        this.inventory = Bukkit.createInventory(this, 54, RpgItems.color(title));
        render();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public UUID owner() { return owner; }
    public boolean readOnly() { return readOnly; }
    public boolean modded() { return modded; }

    public void render() {
        if (modded) {
            inventory.clear();
            EnumMap<EquipSlot, ItemStack> equip = plugin.equipment().get(owner);
            for (EquipSlot slot : EquipSlot.values()) {
                ItemStack item = equip.get(slot);
                if (item != null && !item.getType().isAir()) inventory.setItem(slot.guiSlot(), item.clone());
            }
            return;
        }

        ItemStack filler = simple(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < inventory.getSize(); i++) inventory.setItem(i, filler);

        EnumMap<EquipSlot, ItemStack> equip = plugin.equipment().get(owner);
        for (EquipSlot slot : EquipSlot.values()) {
            ItemStack item = equip.get(slot);
            if (item != null && !item.getType().isAir()) {
                inventory.setItem(slot.guiSlot(), item.clone());
            } else {
                inventory.setItem(slot.guiSlot(), simple(Material.GRAY_STAINED_GLASS_PANE,
                        "&7" + slot.label() + " &8(비어 있음)",
                        List.of("&8인벤토리에서 " + slot.type().korean() + " 장비를 클릭하면",
                                "&8이 칸에 장착돼요.")));
            }
        }

        Player p = Bukkit.getPlayer(owner);
        if (p != null) inventory.setItem(STATS_SLOT, statsItem(p));
    }

    private ItemStack statsItem(Player p) {
        EnumMap<Stat, Double> t = plugin.stats().raidStats(p);
        List<String> lore = new ArrayList<>();
        lore.add("&6전투력 &e&l" + String.format("%,d", com.ch.rpgcore.stat.StatManager.power(t)));
        lore.add("&8레이드 월드 기준");
        String ob = com.ch.rpgcore.stat.Overbalance.line(p);
        if (ob != null) lore.add(ob);
        lore.add("");
        for (Stat s : Stat.shown()) {
            lore.add(s.color() + s.display() + "&7: &f" + s.format(t.getOrDefault(s, 0.0)));
        }
        lore.add("");
        lore.add("&8장비를 클릭하면 해제돼요.");
        return simple(Material.BOOK, "&6&l내 스탯", lore);
    }

    private static ItemStack simple(Material mat, String name, List<String> lore) {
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
