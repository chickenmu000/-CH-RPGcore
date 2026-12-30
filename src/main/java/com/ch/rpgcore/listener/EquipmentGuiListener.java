package com.ch.rpgcore.listener;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.equip.EquipSlot;
import com.ch.rpgcore.equip.EquipmentGui;
import com.ch.rpgcore.equip.ItemType;
import com.ch.rpgcore.item.RpgItems;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.UUID;

/**
 * 장비창 조작.
 * - 아래(내 인벤토리)에서 장비 클릭 -> 맞는 칸에 장착 (원래 있던 장비는 그 자리로)
 * - 위(장비창)에서 장비 클릭 -> 해제해서 인벤토리로
 * 아이템 복사를 막기 위해 모든 클릭은 취소하고, 플러그인이 직접 옮겨요.
 */
public final class EquipmentGuiListener implements Listener {

    private final CHRPGCore plugin;

    public EquipmentGuiListener(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof EquipmentGui gui)) return;
        e.setCancelled(true);
        if (gui.readOnly()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!p.getUniqueId().equals(gui.owner())) return;

        ClickType click = e.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT
                && click != ClickType.SHIFT_LEFT && click != ClickType.SHIFT_RIGHT) return;
        if (p.getItemOnCursor() != null && !p.getItemOnCursor().getType().isAir()) return;

        Inventory clicked = e.getClickedInventory();
        if (clicked == null) return;

        if (clicked.equals(e.getView().getTopInventory())) {
            EquipSlot slot = EquipSlot.byGuiSlot(e.getRawSlot());
            if (slot != null) unequip(p, gui, slot);
        } else if (clicked instanceof PlayerInventory inv) {
            equip(p, gui, inv, e.getSlot());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof EquipmentGui) e.setCancelled(true);
    }

    /** 레이드 월드 등에서는 장비를 바꿀 수 없어요 (config equip-lock-worlds) */
    private boolean locked(Player p) {
        java.util.List<String> l = plugin.getConfig().isSet("equip-lock-worlds")
                ? plugin.getConfig().getStringList("equip-lock-worlds") : java.util.List.of("raid");
        String w = p.getWorld().getName();
        for (String n : l) {
            if (n.equalsIgnoreCase(w)) {
                plugin.actionBar(p, "&c레이드 월드에서는 장비를 바꿀 수 없어요.");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.2f, 1f);
                return true;
            }
        }
        return false;
    }

    private void unequip(Player p, EquipmentGui gui, EquipSlot slot) {
        if (locked(p)) return;
        UUID id = p.getUniqueId();
        ItemStack item = plugin.equipment().get(id, slot);
        if (item == null) return;
        // 빈 칸이 있어야 해제 (아이템이 사라지거나 반만 들어가는 일 방지)
        int empty = p.getInventory().firstEmpty();
        if (empty == -1) {
            plugin.msg(p, "&c인벤토리가 가득 차서 해제할 수 없어요.");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            return;
        }
        plugin.equipment().set(id, slot, null);
        p.getInventory().setItem(empty, item);
        plugin.stats().recalc(p);
        gui.render();
        if (gui.modded()) plugin.sendStats(p, p);
        plugin.skillEngine().sendSlots(p); // 무기(직업)가 바뀌면 스킬 잠김 표시도 바뀌어요
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 0.7f, 0.8f);
    }

    /** 확인 창에서 '확인' 을 누른 뒤: 귀속하고 바로 장착 */
    public void confirmBind(Player p, int invSlot, ItemStack expected) {
        if (locked(p)) return;
        PlayerInventory inv = p.getInventory();
        ItemStack now = inv.getItem(invSlot);
        if (now == null || !now.isSimilar(expected)) {
            plugin.msg(p, "&7아이템이 바뀌어서 장착을 취소했어요.");
            plugin.openEquipment(p, p, false);
            return;
        }
        RpgItems.bind(now);
        inv.setItem(invSlot, now);
        plugin.openEquipment(p, p, false);
        if (p.getOpenInventory().getTopInventory().getHolder() instanceof EquipmentGui gui) equip(p, gui, inv, invSlot);
        plugin.msg(p, "&e장착했어요. &7이제 이 장비는 거래할 수 없어요.");
    }

    private void equip(Player p, EquipmentGui gui, PlayerInventory inv, int invSlot) {
        if (locked(p)) return;
        ItemStack clicked = inv.getItem(invSlot);
        if (clicked == null || clicked.getType().isAir()) return;
        ItemType type = RpgItems.getType(clicked);
        if (type == null) {
            plugin.actionBar(p, "&7장비 아이템이 아니에요.");
            return;
        }

        if (type == ItemType.WEAPON && RpgItems.getWeaponType(clicked) == null) {
            plugin.actionBar(p, "&c무기 종류가 없는 무기예요. &7(관리자: /rpg 무기종류 <종류>)");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            return;
        }

        // 착용 레벨 제한은 없앴어요

        // 장착 귀속 장비: 확인 창 (확인하면 거래 불가가 되고 장착)
        if (RpgItems.isBindOnEquip(clicked) && !RpgItems.isUntradeable(clicked)) {
            BindConfirmGui.open(plugin, p, invSlot, clicked, gui.modded());
            return;
        }

        UUID id = p.getUniqueId();
        EquipSlot target = pickSlot(id, type);
        ItemStack old = plugin.equipment().get(id, target);

        ItemStack one = clicked.clone();
        one.setAmount(1);

        if (clicked.getAmount() == 1) {
            // 같은 자리로 맞바꾸기
            inv.setItem(invSlot, old);
        } else {
            if (old != null && inv.firstEmpty() == -1) {
                plugin.msg(p, "&c인벤토리가 가득 차서 바꿔 낄 수 없어요.");
                return;
            }
            clicked.setAmount(clicked.getAmount() - 1);
            inv.setItem(invSlot, clicked);
            if (old != null) inv.addItem(old);
        }

        plugin.equipment().set(id, target, one);
        plugin.stats().recalc(p);
        gui.render();
        if (gui.modded()) plugin.sendStats(p, p);
        plugin.skillEngine().sendSlots(p); // 무기(직업)가 바뀌면 스킬 잠김 표시도 바뀌어요
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.8f, 1.2f);
    }

    /** 반지는 빈 칸 먼저, 둘 다 차 있으면 1번 칸과 교체. */
    private EquipSlot pickSlot(UUID id, ItemType type) {
        if (type == ItemType.RING) {
            if (plugin.equipment().get(id, EquipSlot.RING1) == null) return EquipSlot.RING1;
            if (plugin.equipment().get(id, EquipSlot.RING2) == null) return EquipSlot.RING2;
            return EquipSlot.RING1;
        }
        for (EquipSlot s : EquipSlot.values()) if (s.type() == type) return s;
        throw new IllegalStateException("부위에 맞는 칸이 없어요: " + type);
    }

    /** 착용 레벨 = CH-Play 개척 레벨 (CH-Play 가 없으면 마인크래프트 레벨) */
    public static int playerLevel(org.bukkit.entity.Player p) {
        var cp = org.bukkit.Bukkit.getPluginManager().getPlugin("CH-Play");
        if (cp != null && cp.isEnabled()) {
            try {
                Class<?> c = Class.forName("com.ch.play.tech.PioneerService", true, cp.getClass().getClassLoader());
                Object r = c.getMethod("level", org.bukkit.entity.Player.class).invoke(null, p);
                if (r instanceof Integer i && i >= 0) return i;
            } catch (ReflectiveOperationException | LinkageError ignored) {
            }
        }
        return p.getLevel();
    }
}
