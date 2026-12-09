package com.ch.rpgcore.skill;

import com.ch.rpgcore.CHRPGCore;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

/** 스킬창 조작. 모든 클릭은 취소하고 직접 처리해요. */
public final class SkillGuiListener implements Listener {

    private final CHRPGCore plugin;

    public SkillGuiListener(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof SkillGui gui)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || !p.getUniqueId().equals(gui.owner())) return;
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(e.getView().getTopInventory())) return;
        ClickType click = e.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT
                && click != ClickType.SHIFT_LEFT && click != ClickType.SHIFT_RIGHT) return;

        SkillManager sm = plugin.skills();
        SkillManager.Data d = sm.data(p);
        int raw = e.getRawSlot();

        // 아래 스킬 칸
        int slot = SkillGui.slotIndex(raw);
        if (slot >= 0) {
            if (click.isRightClick()) {
                if (d.slots[slot] != null) {
                    d.slots[slot] = null;
                    d.selectedSlot = -1;
                    sm.saveData(p.getUniqueId());
                    p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 0.8f);
                    changed(p, gui);
                }
            } else {
                d.selectedSlot = d.selectedSlot == slot ? -1 : slot;
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
                gui.render();
            }
            return;
        }

        // 위 스킬 목록
        String name = gui.skillAt(raw);
        Skill s = sm.get(name);
        if (s == null) return;

        com.ch.rpgcore.equip.WeaponType job = plugin.job(p);
        if (!s.usableBy(job)) {
            plugin.actionBar(p, "&c" + s.name() + " &7은(는) &f" + s.jobsText() + " &7무기를 끼고 있어야 장착할 수 있어요"
                    + (job == null ? " (지금 무기 없음)" : " (지금: " + job.korean() + ")"));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.5f, 1.2f);
            return;
        }

        int target = d.selectedSlot;
        if (target >= 0 && !s.kind().allows(target)) {
            plugin.actionBar(p, "&c" + s.kind().korean() + " 스킬은 [" + SkillKind.SLOT_LABELS[target]
                    + "] 칸에 넣을 수 없어요.");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.5f, 1.2f);
            return;
        }
        if (target < 0) {
            int allowedCount = 0, lastAllowed = -1;
            for (int i = 0; i < SkillManager.SLOTS; i++) {
                if (!s.kind().allows(i)) continue;
                allowedCount++;
                lastAllowed = i;
                if (target < 0 && sm.slotSkill(d, i) == null) target = i;
            }
            // 궁극기(F)·기본공격(좌클릭)처럼 칸이 하나뿐이면 바로 교체
            if (target < 0 && allowedCount == 1) target = lastAllowed;
        }
        if (target < 0) {
            plugin.actionBar(p, "&7빈 칸이 없어요. 아래 칸을 먼저 골라 주세요.");
            return;
        }
        // 같은 스킬이 다른 칸에 있으면 비우기
        for (int i = 0; i < SkillManager.SLOTS; i++) {
            if (d.slots[i] != null && SkillManager.key(d.slots[i]).equals(SkillManager.key(s.name()))) d.slots[i] = null;
        }
        d.slots[target] = s.name();
        d.selectedSlot = -1;
        sm.saveData(p.getUniqueId());
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.2f);
        changed(p, gui);
    }

    private void changed(Player p, SkillGui gui) {
        gui.render();
        plugin.skillEngine().sendSlots(p);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof SkillGui) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof SkillGui
                && e.getPlayer() instanceof Player p) {
            plugin.skills().data(p).selectedSlot = -1;
        }
    }
}
