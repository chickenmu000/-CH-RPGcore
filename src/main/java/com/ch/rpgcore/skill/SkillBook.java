package com.ch.rpgcore.skill;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.item.RpgItems;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * 스킬북: 들고 웅크리기 + 우클릭하면 스킬창에 등록 (1개 소모, 이미 있으면 등록 안 됨).
 * 누구나 배울 수 있고, 장착·사용할 때 직업(무기 종류)을 확인해요.
 */
public final class SkillBook implements Listener {

    private static NamespacedKey key;

    private final CHRPGCore plugin;

    public SkillBook(CHRPGCore plugin) {
        this.plugin = plugin;
        key = new NamespacedKey(plugin, "skill_book");
    }

    public static ItemStack create(Skill s, int amount) {
        // 스킬 아이콘 아이템을 그대로 스킬북으로 (아이콘이 없으면 마법 부여된 책)
        ItemStack book = s.hasIconItem() ? s.iconStack() : new ItemStack(Material.ENCHANTED_BOOK);
        book.setAmount(1);
        ItemMeta meta = book.getItemMeta();
        meta.displayName(RpgItems.color("&d스킬북: &f" + s.name()));
        List<Component> lore = new ArrayList<>();
        lore.add(RpgItems.color("&7[" + s.kind().korean() + "]  &7직업: &f" + s.jobsText()));
        String scaleColor = s.scaling() == com.ch.rpgcore.stat.Stat.MAGIC ? "&d"
                : s.scaling() == com.ch.rpgcore.stat.Stat.ATTACK ? "&c" : "&f";
        lore.add(RpgItems.color("&7피해: " + scaleColor + s.scalingText() + "  &7쿨타임: &f" + Skill.fmt(s.cooldown()) + "초"));
        if (!s.description().isEmpty()) {
            lore.add(Component.empty());
            for (String line : s.description()) lore.add(RpgItems.color(line));
        }
        lore.add(Component.empty());
        lore.add(RpgItems.color("&e웅크리고 우클릭: 스킬창에 등록"));
        lore.add(RpgItems.color("&8" + s.jobsText() + " 무기를 끼고 있어야 장착·사용할 수 있어요"));
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.values());
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, s.name());
        meta.setMaxStackSize(1); // 스킬북은 한 칸에 한 권씩 (겹치지 않음)
        book.setItemMeta(meta);
        return book;
    }

    private static String skillOf(ItemStack item) {
        if (key == null || item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        ItemStack item = p.getInventory().getItemInMainHand();
        String name = skillOf(item);
        if (name == null) return;
        e.setCancelled(true);
        if (!p.isSneaking()) {
            plugin.actionBar(p, "&e웅크리고 우클릭하면 스킬창에 등록돼요.");
            return;
        }

        Skill s = plugin.skills().get(name);
        if (s == null) {
            plugin.msg(p, "&c이 스킬북의 스킬(" + name + ")이 더 이상 없어요.");
            return;
        }
        SkillManager.Data d = plugin.skills().data(p);
        if (plugin.skills().knows(d, s)) {
            plugin.actionBar(p, "&c이미 스킬창에 등록된 스킬이에요.");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
            return;
        }
        plugin.skills().learn(p.getUniqueId(), s);
        item.setAmount(item.getAmount() - 1);
        p.getInventory().setItemInMainHand(item.getAmount() > 0 ? item : null);
        plugin.skillEngine().sendSlots(p);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        plugin.msg(p, "&a스킬창에 등록했어요: &f" + s.name() + " &7[" + s.jobsText() + "] (Y키로 스킬창)");
        if (!s.usableBy(plugin.job(p))) {
            plugin.msg(p, "&7이 스킬은 &f" + s.jobsText() + " &7무기를 끼고 있어야 장착·사용할 수 있어요.");
        }
    }
}
