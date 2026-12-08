package com.ch.rpgcore.listener;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.equip.EquipmentGui;
import com.ch.rpgcore.item.RpgItems;
import com.ch.rpgcore.skill.SkillGui;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;

/**
 * 거래 불가 아이템 보호
 *   - 버리기 금지
 *   - 상자·화로·모루 등 다른 인벤토리에 넣기 금지 (내 인벤토리 안 이동, 장비창은 OK)
 *   - 액자·갑옷 거치대·알레이에게 주기 금지
 *   - 죽어도 떨어지지 않고 그대로 남음
 * 장비(부위가 있는 아이템)는 블록이라도 설치 금지 (설치하면 스탯이 사라져서).
 */
public final class TradeLockListener implements Listener {

    private final CHRPGCore plugin;

    public TradeLockListener(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    private void deny(Player p) {
        plugin.actionBar(p, "&c거래 불가 아이템이에요.");
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.5f, 1.2f);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (RpgItems.isUntradeable(e.getItemDrop().getItemStack())) {
            e.setCancelled(true);
            deny(e.getPlayer());
        }
    }

    /** 내 인벤토리 화면·우리 GUI 가 아닌 "다른 인벤토리" 가 위에 열려 있는지. */
    private boolean foreignTop(InventoryView view) {
        Inventory top = view.getTopInventory();
        if (top.getType() == InventoryType.CRAFTING) return false; // 기본 인벤토리 화면
        Object holder = top.getHolder();
        return !(holder instanceof EquipmentGui) && !(holder instanceof SkillGui);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        InventoryView view = e.getView();
        if (!foreignTop(view)) return;
        Inventory top = view.getTopInventory();
        Inventory clicked = e.getClickedInventory();
        if (clicked == null) return;

        boolean intoTop = false;
        InventoryAction action = e.getAction();

        if (clicked.equals(top)) {
            // 커서에 든 걸 위 칸에 놓기
            switch (action) {
                case PLACE_ALL, PLACE_ONE, PLACE_SOME, SWAP_WITH_CURSOR -> intoTop = RpgItems.isUntradeable(e.getCursor());
                default -> { }
            }
            // 숫자키로 핫바 아이템을 위 칸에
            if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
                intoTop |= RpgItems.isUntradeable(p.getInventory().getItem(e.getHotbarButton()));
            }
            // F키로 왼손 아이템을 위 칸에
            if (e.getClick() == ClickType.SWAP_OFFHAND) {
                intoTop |= RpgItems.isUntradeable(p.getInventory().getItemInOffHand());
            }
        } else if (action == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            // 쉬프트 클릭으로 위로 보내기
            intoTop = RpgItems.isUntradeable(e.getCurrentItem());
        }

        if (intoTop) {
            e.setCancelled(true);
            deny(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !foreignTop(e.getView())) return;
        if (!RpgItems.isUntradeable(e.getOldCursor())) return;
        int topSize = e.getView().getTopInventory().getSize();
        for (int raw : e.getRawSlots()) {
            if (raw < topSize) {
                e.setCancelled(true);
                deny(p);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Entity t = e.getRightClicked();
        if (!(t instanceof ItemFrame) && !(t instanceof Allay)) return;
        ItemStack hand = e.getPlayer().getInventory().getItem(e.getHand());
        if (RpgItems.isUntradeable(hand)) {
            e.setCancelled(true);
            deny(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (RpgItems.isUntradeable(e.getPlayerItem())) {
            e.setCancelled(true);
            deny(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        ItemStack item = e.getItemInHand();
        if (RpgItems.isEquipment(item) || RpgItems.isUntradeable(item)) {
            e.setCancelled(true);
            plugin.actionBar(e.getPlayer(), "&c장비 아이템은 설치할 수 없어요.");
        }
    }

    /** 죽어도 거래 불가 아이템은 떨어지지 않고 인벤토리에 남아요. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        if (e.getKeepInventory() || e.getEntity().getGameMode() == GameMode.SPECTATOR) return;
        Iterator<ItemStack> it = e.getDrops().iterator();
        while (it.hasNext()) {
            ItemStack item = it.next();
            if (RpgItems.isUntradeable(item)) {
                it.remove();
                e.getItemsToKeep().add(item);
            }
        }
    }
}
