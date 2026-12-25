package com.ch.rpgcore.listener;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.item.RpgItems;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** 장착 귀속 확인 창: 확인 / 취소 */
public final class BindConfirmGui implements InventoryHolder {
    static final int CONFIRM = 11, ITEM = 13, CANCEL = 15;

    final int invSlot;
    final ItemStack expected;
    private Inventory inv;

    private BindConfirmGui(int invSlot, ItemStack expected) {
        this.invSlot = invSlot;
        this.expected = expected.clone();
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    public static void open(CHRPGCore plugin, Player p, int invSlot, ItemStack item, boolean modded) {
        BindConfirmGui g = new BindConfirmGui(invSlot, item);
        g.inv = Bukkit.createInventory(g, 27, RpgItems.color("&8장착하면 거래 불가"));
        ItemStack pane = button(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 27; i++) g.inv.setItem(i, pane);
        ItemStack show = item.clone();
        show.setAmount(1);
        g.inv.setItem(ITEM, show);
        g.inv.setItem(CONFIRM, button(Material.LIME_CONCRETE, "&a&l확인", List.of(
                "&7이 장비를 장착해요.", "", "&c장착하면 거래 불가가 돼요.", "&c(되돌릴 수 없어요)")));
        g.inv.setItem(CANCEL, button(Material.RED_CONCRETE, "&c&l취소", List.of("&7장착하지 않아요.")));
        p.openInventory(g.inv);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.2f, 1.4f);
        plugin.msg(p, "&e이 장비는 장착하면 거래할 수 없게 돼요. &7확인 / 취소를 눌러 주세요.");
    }

    private static ItemStack button(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(RpgItems.color(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(RpgItems.color(s));
        meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }

    public static final class Listen implements Listener {
        private final CHRPGCore plugin;
        private final EquipmentGuiListener equip;

        public Listen(CHRPGCore plugin, EquipmentGuiListener equip) {
            this.plugin = plugin;
            this.equip = equip;
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onClick(InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof BindConfirmGui g)) return;
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player p)) return;
            if (e.getClickedInventory() == null || !e.getClickedInventory().equals(e.getView().getTopInventory())) return;
            if (e.getRawSlot() == CONFIRM) {
                Bukkit.getScheduler().runTask(plugin, () -> equip.confirmBind(p, g.invSlot, g.expected));
            } else if (e.getRawSlot() == CANCEL) {
                Bukkit.getScheduler().runTask(plugin, () -> plugin.openEquipment(p, p, false));
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onDrag(InventoryDragEvent e) {
            if (e.getView().getTopInventory().getHolder() instanceof BindConfirmGui) e.setCancelled(true);
        }
    }
}
