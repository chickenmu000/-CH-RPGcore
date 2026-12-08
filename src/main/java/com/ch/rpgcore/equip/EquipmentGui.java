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
    private final Inventory inventory;

    public EquipmentGui(CHRPGCore plugin, Player owner, boolean readOnly) {
        this.plugin = plugin;
        this.owner = owner.getUniqueId();
        this.readOnly = readOnly;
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

    public void render() {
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
        EnumMap<Stat, Double> t = plugin.stats().all(p);
        List<String> lore = new ArrayList<>();
        lore.add("");
        for (Stat s : Stat.values()) {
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
