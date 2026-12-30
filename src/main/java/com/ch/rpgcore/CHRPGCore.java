package com.ch.rpgcore;

import com.ch.rpgcore.combat.CombatMode;
import com.ch.rpgcore.command.Commands;
import com.ch.rpgcore.equip.EquipmentGui;
import com.ch.rpgcore.equip.EquipmentStore;
import com.ch.rpgcore.hook.MythicHook;
import com.ch.rpgcore.item.ItemTemplates;
import com.ch.rpgcore.item.RpgItems;
import com.ch.rpgcore.listener.CombatListener;
import com.ch.rpgcore.listener.EquipmentGuiListener;
import com.ch.rpgcore.listener.PlayerListener;
import com.ch.rpgcore.net.ClientChannel;
import com.ch.rpgcore.skill.SkillCommands;
import com.ch.rpgcore.skill.SkillEngine;
import com.ch.rpgcore.skill.SkillGui;
import com.ch.rpgcore.skill.SkillGuiListener;
import com.ch.rpgcore.skill.SkillManager;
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
    private SkillManager skills;
    private SkillEngine skillEngine;
    private MythicHook mythic;
    private CombatMode combat;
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
        skills = new SkillManager(this);
        skills.loadSkills();
        int installed = skills.installJobSkills(false);
        if (installed > 0) getLogger().info("기본 직업 스킬 " + installed + "개를 skills.yml 에 넣었어요.");
        skillEngine = new SkillEngine(this);
        buffs = new com.ch.rpgcore.buff.BuffManager(this);
        buffs.start();
        jobSkills = new com.ch.rpgcore.skill.JobSkillService(this);
        getServer().getPluginManager().registerEvents(jobSkills, this);
        jobSkills.start();
        if (!new java.io.File(getDataFolder(), "mythic-example.yml").exists()) saveResource("mythic-example.yml", false);
        combat = new CombatMode(this);
        mythic = new MythicHook(this);
        mythic.init();
        if (getServer().getPluginManager().getPlugin("MythicMobs") != null) {
            try {
                getServer().getPluginManager().registerEvents(new com.ch.rpgcore.fx.FxOwnerListener(this), this);
            } catch (Throwable t) {
                getLogger().warning("스킬 이펙트 주인 알림을 켜지 못했어요: " + t);
            }
        }

        EquipmentGuiListener equipListener = new EquipmentGuiListener(this);
        getServer().getPluginManager().registerEvents(equipListener, this);
        getServer().getPluginManager().registerEvents(new com.ch.rpgcore.listener.BindConfirmGui.Listen(this, equipListener), this);
        getServer().getPluginManager().registerEvents(new CombatListener(this), this);
        modGuard = new com.ch.rpgcore.net.ModGuard(this);
        getServer().getPluginManager().registerEvents(modGuard, this);
        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        getServer().getPluginManager().registerEvents(new SkillGuiListener(this), this);
        getServer().getPluginManager().registerEvents(new com.ch.rpgcore.skill.SummonDamageListener(this), this);
        getServer().getPluginManager().registerEvents(new com.ch.rpgcore.combat.CombatListener(this), this);
        getServer().getPluginManager().registerEvents(new com.ch.rpgcore.listener.TradeLockListener(this), this);

        SkillCommands skillCmd = new SkillCommands(this);
        for (String name : new String[]{"스킬", "스킬사용", "스킬생성", "스킬선택", "스킬설정",
                "스킬정보", "스킬목록", "스킬삭제", "스킬기본설치", "어빌리티스톤"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(skillCmd);
                pc.setTabCompleter(skillCmd);
            }
        }

        PluginCommand fx = getCommand("설정");
        if (fx != null) fx.setExecutor((sender, c, l, a) -> {
            if (!(sender instanceof Player p)) return true;
            if (!clientChannel.isModded(p)) {
                msg(p, "&c이 설정은 전용 런처(클라이언트 모드)에서만 쓸 수 있어요.");
                return true;
            }
            clientChannel.send(p, "fx_open");
            return true;
        });

        PluginCommand rn = getCommand("장비이름");
        if (rn != null) rn.setExecutor(new com.ch.rpgcore.command.RenameCommand(this));

        Commands cmd = new Commands(this);
        for (String name : new String[]{"장비", "장비생성", "스탯", "rpg"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(cmd);
                pc.setTabCompleter(cmd);
            }
        }

        clientChannel = new ClientChannel(this);
        channelName = getConfig().getString("client-channel", "chrpg:main");
        getServer().getMessenger().registerIncomingPluginChannel(this, channelName, clientChannel);
        getServer().getMessenger().registerOutgoingPluginChannel(this, channelName);

        // /reload 대비
        for (Player p : Bukkit.getOnlinePlayers()) stats.recalc(p);

        // 클라 모드 체력바용: 실제 체력 숫자 전송 (바뀔 때만, 0.1초마다 확인)
        Bukkit.getScheduler().runTaskTimer(this, this::syncHealth, 20L, 2L);
        // 클라 모드 왼쪽 위 소지금 (Vault, 바뀔 때만, 0.5초마다 확인)
        money = new com.ch.rpgcore.hook.MoneyHook(this);
        Bukkit.getScheduler().runTaskTimer(this, money::sync, 40L, 10L);

        // 채팅 · 별명 · 칭호
        social = new com.ch.rpgcore.social.SocialService(this);
        social.load();
        getServer().getPluginManager().registerEvents(social, this);
        for (String name : new String[]{"별명", "별명관리", "칭호", "칭호관리"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(social);
                pc.setTabCompleter(social);
            }
        }
        for (Player p : Bukkit.getOnlinePlayers()) social.applyListName(p);
        bubbles = new com.ch.rpgcore.social.ChatBubbles(this);
        getServer().getPluginManager().registerEvents(bubbles, this);
        bubbles.start();
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            try {
                new com.ch.rpgcore.social.SocialExpansion(this).register();
            } catch (Throwable t) {
                getLogger().warning("PlaceholderAPI 연결 실패: " + t.getMessage());
            }
        }

        nametags = new com.ch.rpgcore.nametag.Nametags(this);
        getServer().getPluginManager().registerEvents(nametags, this);
        Bukkit.getScheduler().runTaskLater(this, nametags::start, 40L);

        getLogger().info("CH-RPGcore 켜짐 (장비 템플릿 " + templates.ids().size() + "개)");
    }

    private com.ch.rpgcore.nametag.Nametags nametags;
    private com.ch.rpgcore.social.SocialService social;
    private com.ch.rpgcore.social.ChatBubbles bubbles;

    public com.ch.rpgcore.social.SocialService social() { return social; }

    public com.ch.rpgcore.nametag.Nametags nametags() { return nametags; }

    @Override
    public void onDisable() {
        if (nametags != null) nametags.stop();
        if (social != null) social.shutdown();
        if (bubbles != null) bubbles.stop();
        if (combat != null) combat.exitAll(); // 손에 들던 아이템 돌려주기
        for (Player p : Bukkit.getOnlinePlayers()) {
            Object holder = p.getOpenInventory().getTopInventory().getHolder();
            if (holder instanceof EquipmentGui || holder instanceof SkillGui) p.closeInventory();
            stats.clear(p);
        }
        if (equipment != null) equipment.saveAll();
        if (skills != null) skills.saveAll();
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
        instance = null;
    }

    public void reloadEverything() {
        reloadConfig();
        stats.loadConfig();
        templates.load();
        skills.loadSkills();
        for (Player p : Bukkit.getOnlinePlayers()) {
            stats.recalc(p);
            skillEngine.sendSlots(p);
        }
        if (nametags != null) nametags.reload();
        if (social != null) social.load();
    }

    // ── 접근자 ────────────────────────────────────────────────────────

    public EquipmentStore equipment() { return equipment; }
    public StatManager stats() { return stats; }
    public ItemTemplates templates() { return templates; }
    public ClientChannel clientChannel() { return clientChannel; }
    private com.ch.rpgcore.net.ModGuard modGuard;
    public com.ch.rpgcore.net.ModGuard modGuard() { return modGuard; }
    private com.ch.rpgcore.hook.MoneyHook money;
    public String channelName() { return channelName; }
    public SkillManager skills() { return skills; }
    public SkillEngine skillEngine() { return skillEngine; }
    public MythicHook mythic() { return mythic; }
    public CombatMode combat() { return combat; }

    private final java.util.Map<java.util.UUID, String> lastHp = new java.util.HashMap<>();

    /**
     * 마인크래프트 클라이언트는 최대 체력을 1024 에서 잘라서 보여줘요 (spigot.yml 로 서버 한계를 올려도).
     * 그래서 모드 사용자에게는 서버의 실제 체력(× RPG 배율)을 직접 보내요.
     *   hpv|<현재>|<최대>|<흡수>
     */
    private void syncHealth() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!clientChannel.isModded(p)) continue;
            double k = stats.hpScale(p);
            org.bukkit.attribute.AttributeInstance a = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            double max = (a == null ? 20 : a.getValue()) * k;
            String msg = "hpv|" + Stat.number(p.getHealth() * k) + "|" + Stat.number(max)
                    + "|" + Stat.number(p.getAbsorptionAmount() * k);
            if (msg.equals(lastHp.get(p.getUniqueId()))) continue;
            lastHp.put(p.getUniqueId(), msg);
            clientChannel.send(p, msg);
        }
        lastHp.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
    }

    private com.ch.rpgcore.skill.JobSkillService jobSkills;
    private com.ch.rpgcore.buff.BuffManager buffs;

    public com.ch.rpgcore.buff.BuffManager buffs() {
        return buffs;
    }

    public com.ch.rpgcore.skill.JobSkillService jobSkills() {
        return jobSkills;
    }

    public void openSkills(Player p) {
        // 클라 모드: 새 스킬창 (프리셋 · 강화)
        if (clientChannel.isModded(p)) {
            jobSkills.sendUi(p, true);
            return;
        }
        p.openInventory(new SkillGui(this, p, false).getInventory());
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1.0f);
    }

    /** 직업 = 장비창에 낀 무기의 종류 (없으면 null). */
    public com.ch.rpgcore.equip.WeaponType job(Player p) {
        return RpgItems.getWeaponType(equipment.get(p.getUniqueId(), com.ch.rpgcore.equip.EquipSlot.WEAPON));
    }

    /** 다른 플러그인용: 플레이어의 최종 스탯 값. */
    public double stat(Player player, Stat stat) {
        return stats.get(player, stat);
    }

    public void openEquipment(Player p) {
        openEquipment(p, p, false);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.6f, 1.0f);
    }

    /**
     * 장비창 열기. viewer 가 클라 모드 사용자면 커스텀 화면 표시를 먼저 알리고,
     * 상자 안에는 장비만 넣어요 (모드가 빈 칸·스탯을 직접 그려요).
     */
    public void openEquipment(Player viewer, Player owner, boolean readOnly) {
        boolean modded = clientChannel.isModded(viewer);
        if (modded) {
            clientChannel.send(viewer, "open_gui|equipment|" + (readOnly ? 1 : 0) + "|" + owner.getName());
        }
        EquipmentGui gui = new EquipmentGui(this, owner, readOnly, modded);
        viewer.openInventory(gui.getInventory());
        if (modded) sendStats(viewer, owner);
    }

    /** viewer 의 화면에 owner 의 스탯을 보내요 (클라 모드용). */
    public void sendStats(Player viewer, Player owner) {
        StringBuilder sb = new StringBuilder("stats");
        // 어느 월드에서 열든 레이드 월드 기준 스탯을 보여줘요
        java.util.EnumMap<Stat, Double> t = stats.raidStats(owner);
        for (Stat s : Stat.shown()) {
            sb.append('|').append(s.display())
              .append('~').append(s.format(t.getOrDefault(s, 0.0)))
              .append('~').append(String.format("%06X", s.rgb()));
        }
        clientChannel.send(viewer, sb.toString());
        clientChannel.send(viewer, "power|" + com.ch.rpgcore.stat.StatManager.power(t));
        try {
            var ob = com.ch.rpgcore.stat.Overbalance.info(owner);
            String need = ob.penalty() <= 0 ? "" : ob.weapon() > ob.armor() ? "방어구 강화 필요" : "무기 강화 필요";
            clientChannel.send(viewer, "over|" + Math.round(ob.penalty()) + "|" + need);
        } catch (Throwable ignored) {
        }
    }

    // ── 메시지 ────────────────────────────────────────────────────────

    public void msg(CommandSender to, String text) {
        to.sendMessage(RpgItems.color(getConfig().getString("prefix", "&6[System] &f") + text));
    }

    public void actionBar(Player p, String text) {
        p.sendActionBar(RpgItems.color(text));
    }
}
