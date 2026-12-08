package com.ch.rpgcore;

import com.ch.rpgcore.command.Commands;
import com.ch.rpgcore.equip.EquipmentGui;
import com.ch.rpgcore.equip.EquipmentStore;
import com.ch.rpgcore.item.ItemTemplates;
import com.ch.rpgcore.item.RpgItems;
import com.ch.rpgcore.listener.CombatListener;
import com.ch.rpgcore.listener.EquipmentGuiListener;
import com.ch.rpgcore.listener.PlayerListener;
import com.ch.rpgcore.net.ClientChannel;
import com.ch.rpgcore.stat.Stat;
import com.ch.rpgcore.stat.StatManager;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * CH-RPGcore: RPG 스탯 + 부위별 장비창.
 *
 * 다른 플러그인에서 스탯 가져오기:
 *   CHRPGCore.get().stat(player, Stat.MAGIC)
 */
public final class CHRPGCore extends JavaPlugin {

    private static CHRPGCore instance;

    private EquipmentStore equipment;
    private StatManager stats;
    private ItemTemplates templates;
    private ClientChannel clientChannel;
    private String channelName;

    public static CHRPGCore get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        RpgItems.init(this);

        equipment = new EquipmentStore(this);
        stats = new StatManager(this, equipment);
        stats.loadConfig();
        templates = new ItemTemplates(this);
        templates.load();

        getServer().getPluginManager().registerEvents(new EquipmentGuiListener(this), this);
        getServer().getPluginManager().registerEvents(new CombatListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);

        Commands cmd = new Commands(this);
        for (String name : new String[]{"장비", "스탯", "rpg"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(cmd);
                pc.setTabCompleter(cmd);
            }
        }

        clientChannel = new ClientChannel(this);
        channelName = getConfig().getString("client-channel", "chrpg:main");
        getServer().getMessenger().registerIncomingPluginChannel(this, channelName, clientChannel);

        // /reload 대비
        for (Player p : Bukkit.getOnlinePlayers()) stats.recalc(p);

        getLogger().info("CH-RPGcore 켜짐 (장비 템플릿 " + templates.ids().size() + "개)");
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof EquipmentGui) p.closeInventory();
            stats.clear(p);
        }
        if (equipment != null) equipment.saveAll();
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        instance = null;
    }

    public void reloadEverything() {
        reloadConfig();
        stats.loadConfig();
        templates.load();
        for (Player p : Bukkit.getOnlinePlayers()) stats.recalc(p);
    }

    // ── 접근자 ────────────────────────────────────────────────────────

    public EquipmentStore equipment() { return equipment; }
    public StatManager stats() { return stats; }
    public ItemTemplates templates() { return templates; }
    public ClientChannel clientChannel() { return clientChannel; }

    /** 다른 플러그인용: 플레이어의 최종 스탯 값. */
    public double stat(Player player, Stat stat) {
        return stats.get(player, stat);
    }

    public void openEquipment(Player p) {
        p.openInventory(new EquipmentGui(this, p, false).getInventory());
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.6f, 1.0f);
    }

    // ── 메시지 ────────────────────────────────────────────────────────

    public void msg(CommandSender to, String text) {
        to.sendMessage(RpgItems.color("&6[RPG] &f" + text));
    }

    public void actionBar(Player p, String text) {
        p.sendActionBar(RpgItems.color(text));
    }
}
