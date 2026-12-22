package com.ch.rpgcore.command;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.item.RpgItems;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** /장비이름 <이름> — 손에 든 장비 이름 바꾸기 (& 색 코드 가능, 강화 수치는 그대로 붙어요) */
public final class RenameCommand implements CommandExecutor {

    private final CHRPGCore plugin;

    public RenameCommand(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) return true;
        ItemStack it = p.getInventory().getItemInMainHand();
        if (it.getType().isAir() || RpgItems.getType(it) == null) {
            plugin.msg(p, "&c장비를 손에 들고 써 주세요.");
            return true;
        }
        if (a.length == 0) {
            plugin.msg(p, "&7/장비이름 <이름> &8(& 색 코드 가능, 예: &a초록 검)");
            return true;
        }
        String name = String.join(" ", a);
        String plain = name.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]", "");
        if (plain.isBlank() || plain.length() > 24) {
            plugin.msg(p, "&c이름은 1~24글자로 해 주세요.");
            return true;
        }
        if (!p.hasPermission("chrpg.rename.format")) name = name.replaceAll("(?i)&[k-o]", "");
        RpgItems.rename(it, name);
        p.getInventory().setItemInMainHand(it);
        plugin.msg(p, "&a장비 이름을 바꿨어요.");
        return true;
    }
}
