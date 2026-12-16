package com.ch.rpgcore.social;

import com.ch.rpgcore.CHRPGCore;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/** %chrpg_nick% · %chrpg_title% · %chrpg_name% (별명, 없으면 마크닉) · %chrpg_display% (별명(마크닉)) */
public final class SocialExpansion extends PlaceholderExpansion {
    private final CHRPGCore plugin;

    public SocialExpansion(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    @Override public String getIdentifier() { return "chrpg"; }
    @Override public String getAuthor() { return "chickenmu"; }
    @Override public String getVersion() { return plugin.getPluginMeta().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer op, String id) {
        if (op == null || plugin.social() == null) return "";
        SocialService s = plugin.social();
        switch (id) {
            case "nick": return s.nick(op.getUniqueId());
            default: break;
        }
        if (!(op instanceof Player p)) return "";
        return switch (id) {
            case "title" -> s.titleText(p);
            case "name" -> s.shortName(p);
            case "display" -> s.displayName(p);
            default -> null;
        };
    }
}
