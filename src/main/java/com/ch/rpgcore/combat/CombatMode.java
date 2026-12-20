package com.ch.rpgcore.combat;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.equip.EquipSlot;
import com.ch.rpgcore.item.RpgItems;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

/**
 * 전투 모드 (클라 모드의 ` 키)
 *
 * 켜면
 *   - 손에 들던 아이템은 서버가 보관 (combat-stash/<uuid>.yml 에도 저장 → 튕겨도 안 사라짐)
 *   - 그 자리에 장비창 무기의 복제본을 쥐여 줌 (없으면 빈손)
 *   - 손 바꾸기·버리기·인벤토리 열기 금지 (CombatListener)
 * 끄면
 *   - 복제본을 지우고 보관한 아이템을 원래 자리로
 */
public final class CombatMode {

    private record Stash(int slot, ItemStack item) {}

    private final CHRPGCore plugin;
    private final Set<UUID> active = new HashSet<>();
    private final Map<UUID, Stash> stash = new HashMap<>();

    public CombatMode(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    public boolean isActive(Player p) {
        return active.contains(p.getUniqueId());
    }

    public void toggle(Player p) {
        if (isActive(p)) exit(p, true);
        else enter(p);
    }

    /** 전투 모드를 켤 수 있는 월드 (config combat-worlds, 기본 world · town · raid) */
    public boolean allowed(String world) {
        List<String> l = plugin.getConfig().getStringList("combat-worlds");
        if (l.isEmpty()) l = List.of("world", "town", "raid");
        for (String w : l) if (w.equalsIgnoreCase(world) || w.equals("*")) return true;
        return false;
    }

    public void enter(Player p) {
        if (isActive(p) || p.isDead()) return;
        if (!allowed(p.getWorld().getName())) {
            plugin.actionBar(p, "&c이 월드에서는 전투 모드를 쓸 수 없어요");
            plugin.clientChannel().send(p, "mode|0");
            return;
        }
        p.closeInventory();
        PlayerInventory inv = p.getInventory();
        int slot = inv.getHeldItemSlot();
        ItemStack held = inv.getItem(slot);
        Stash s = new Stash(slot, held == null || held.getType().isAir() ? null : held.clone());
        stash.put(p.getUniqueId(), s);
        saveStash(p.getUniqueId(), s);

        ItemStack weapon = plugin.equipment().get(p.getUniqueId(), EquipSlot.WEAPON);
        inv.setItem(slot, weapon == null ? null : RpgItems.makeCombatCopy(weapon));
        active.add(p.getUniqueId());

        plugin.clientChannel().send(p, "mode|1");
        plugin.actionBar(p, "&6전투 모드 ON" + (weapon == null ? " &7(장착한 무기 없음)" : ""));
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 0.7f, 1.2f);
    }

    public void exit(Player p, boolean feedback) {
        UUID id = p.getUniqueId();
        boolean was = active.remove(id);
        Stash s = stash.remove(id);
        if (s == null) s = loadStash(id);
        restore(p, s);
        deleteStash(id);
        if (was) {
            plugin.clientChannel().send(p, "mode|0");
            if (feedback) {
                plugin.actionBar(p, "&7전투 모드 OFF");
                p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.6f, 0.9f);
            }
        }
    }

    /** 복제본을 모두 지우고 보관한 아이템을 돌려줘요. */
    private void restore(Player p, Stash s) {
        PlayerInventory inv = p.getInventory();
        removeCopies(p);
        if (s == null || s.item() == null) return;
        ItemStack at = inv.getItem(s.slot());
        if (at == null || at.getType().isAir()) {
            inv.setItem(s.slot(), s.item());
        } else {
            inv.addItem(s.item()).values().forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
        }
    }

    public static void removeCopies(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (RpgItems.isCombatCopy(contents[i])) inv.setItem(i, null);
        }
        if (RpgItems.isCombatCopy(p.getItemOnCursor())) p.setItemOnCursor(null);
    }

    /** 죽었을 때: 보관한 아이템을 돌려받을 수 있게 처리 (keepInventory 아니면 떨어뜨리는 목록에). */
    public ItemStack takeStashForDeath(Player p) {
        UUID id = p.getUniqueId();
        active.remove(id);
        Stash s = stash.remove(id);
        if (s == null) s = loadStash(id);
        deleteStash(id);
        plugin.clientChannel().send(p, "mode|0");
        return s == null ? null : s.item();
    }

    /** 접속했을 때: 튕겨서 남은 보관 아이템이 있으면 돌려줘요. */
    public void recoverOnJoin(Player p) {
        Stash s = loadStash(p.getUniqueId());
        removeCopies(p);
        if (s != null) {
            restore(p, s);
            deleteStash(p.getUniqueId());
        }
    }

    public void exitAll() {
        for (UUID id : new ArrayList<>(active)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) exit(p, false);
        }
    }

    // ── 보관 파일 ─────────────────────────────────────────────────────

    private File file(UUID id) {
        return new File(plugin.getDataFolder(), "combat-stash/" + id + ".yml");
    }

    private void saveStash(UUID id, Stash s) {
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("slot", s.slot());
        yml.set("item", s.item());
        File f = file(id);
        f.getParentFile().mkdirs();
        try {
            yml.save(f);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "전투 모드 보관 저장 실패: " + id, e);
        }
    }

    private Stash loadStash(UUID id) {
        File f = file(id);
        if (!f.exists()) return null;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(f);
        return new Stash(yml.getInt("slot", 0), yml.getItemStack("item"));
    }

    private void deleteStash(UUID id) {
        File f = file(id);
        if (f.exists() && !f.delete()) plugin.getLogger().warning("보관 파일 삭제 실패: " + f);
    }
}
