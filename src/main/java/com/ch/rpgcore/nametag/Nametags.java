package com.ch.rpgcore.nametag;

import com.ch.rpgcore.CHRPGCore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.*;

/**
 * 머리 위 이름표 (UnlimitedNametags 대신, 직접 만든 가벼운 버전)
 *   글자 이름표(TextDisplay)를 매 틱 플레이어 머리 위로 옮겨요 (태우지 않아요 - 태우면 월드 이동 순간이동이 막혀요).
 *   바닐라 이름은 숨겨요.
 *   config nametag.lines 의 줄을 위에서부터 보여줘요. PlaceholderAPI 가 있으면 %..% 를 바꿔요.
 *   빈 줄은 빼요 (예: 마을이 없으면 마을 줄이 없어져요).
 *   자기 이름표는 자기한테 안 보여요. 웅크리면 흐려지고, 투명 · 관전자면 숨겨요.
 */
public final class Nametags implements Listener {

    private static final String TAG = "chrpg_nametag";
    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.builder()
            .character('&').hexColors().useUnusualXRepeatedCharacterHexFormat().build();

    private final CHRPGCore plugin;
    private final Map<UUID, TextDisplay> tags = new HashMap<>();
    private final Map<UUID, String> lastText = new HashMap<>();
    /** 모드 있는 사람: 내 이름표 보이기 (3인칭에서만, 모드가 처리) */
    private final Set<UUID> selfShown = new HashSet<>();
    private org.bukkit.scheduler.BukkitTask task, follow;
    private boolean papi;

    public Nametags(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    private ConfigurationSection cfg() {
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("nametag");
        return c != null ? c : new org.bukkit.configuration.file.YamlConfiguration();
    }

    public boolean enabled() {
        return cfg().getBoolean("enabled", true);
    }

    public void start() {
        stop();
        if (!enabled()) return;
        papi = Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null;
        // 남아 있던 이름표 정리
        for (var w : Bukkit.getWorlds()) for (TextDisplay td : w.getEntitiesByClass(TextDisplay.class)) {
            if (td.getScoreboardTags().contains(TAG)) td.remove();
        }
        for (Player p : Bukkit.getOnlinePlayers()) attach(p);
        int every = Math.max(5, cfg().getInt("update-ticks", 20));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::update, every, every);
        follow = Bukkit.getScheduler().runTaskTimer(plugin, this::follow, 1L, 1L);
    }

    private org.bukkit.Location spot(Player p) {
        return p.getLocation().add(0, p.getHeight(), 0);
    }

    /** 매 틱 머리 위로 (부드럽게 이어지게 teleport-duration) */
    private void follow() {
        for (Map.Entry<UUID, TextDisplay> en : new ArrayList<>(tags.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            TextDisplay td = en.getValue();
            if (p == null || !td.isValid()) continue;
            if (td.getWorld() != p.getWorld()) {
                attach(p);
                continue;
            }
            org.bukkit.Location to = spot(p);
            if (td.getLocation().distanceSquared(to) > 0.0004) {
                if (td.getLocation().distanceSquared(to) > 64) td.setTeleportDuration(0);
                else td.setTeleportDuration(2);
                td.teleport(to);
            }
        }
    }

    public void stop() {
        if (task != null) task.cancel();
        if (follow != null) follow.cancel();
        task = follow = null;
        for (TextDisplay td : tags.values()) if (td.isValid()) td.remove();
        tags.clear();
        lastText.clear();
    }

    // ------------------------------------------------------------------ 글자

    private String fill(Player p, String line) {
        String s = line.replace("%player_name%", p.getName());
        if (plugin.social() != null) {
            s = s.replace("%chrpg_title%", plugin.social().titleText(p))
                    .replace("%chrpg_nick%", plugin.social().nick(p.getUniqueId()))
                    .replace("%chrpg_name%", plugin.social().shortName(p))
                    .replace("%chrpg_display%", plugin.social().displayName(p));
        }
        if (papi) {
            try {
                s = me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(p, s);
            } catch (Throwable ignored) {
            }
        }
        return s;
    }

    private String text(Player p) {
        StringJoiner j = new StringJoiner("\n");
        for (String line : cfg().getStringList("lines").isEmpty() ? List.of("&a%chplay_village%", "&f%player_name%") : cfg().getStringList("lines")) {
            String s = fill(p, line);
            // 색 코드만 남았으면 빈 줄
            String plain = s.replaceAll("(?i)&[0-9a-fk-or]|&#[0-9a-f]{6}|§.", "").trim();
            if (plain.isEmpty() || plain.contains("%")) continue;
            j.add(s);
        }
        return j.toString();
    }

    private boolean hidden(Player p) {
        return p.getGameMode() == GameMode.SPECTATOR || p.hasPotionEffect(PotionEffectType.INVISIBILITY) || p.isDead()
                || p.isInvisible();
    }

    // ------------------------------------------------------------------ 붙이기

    private void attach(Player p) {
        if (!enabled() || !p.isOnline()) return;
        detach(p);
        hideVanilla(p);
        if (hidden(p)) return;
        String t = text(p);
        TextDisplay td = p.getWorld().spawn(spot(p), TextDisplay.class, d -> {
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.text(AMP.deserialize(t));
            d.setBillboard(Display.Billboard.CENTER);
            d.setAlignment(TextDisplay.TextAlignment.CENTER);
            d.setShadowed(cfg().getBoolean("shadow", true));
            d.setSeeThrough(false);
            String bg = cfg().getString("background", "#40000000");
            d.setDefaultBackground(false);
            d.setBackgroundColor(argb(bg));
            float y = (float) cfg().getDouble("y-offset", 0.25);
            float scale = (float) cfg().getDouble("scale", 1.0);
            d.setTransformation(new Transformation(new Vector3f(0, y, 0), new AxisAngle4f(),
                    new Vector3f(scale, scale, scale), new AxisAngle4f()));
            d.setViewRange((float) (cfg().getDouble("view-distance", 32) / 64.0));
            d.setTeleportDuration(2);
        });
        p.hideEntity(plugin, td); // 자기 이름표는 안 보이게 (모드가 있으면 아래 update 에서 3인칭용으로 보여줘요)
        selfShown.remove(p.getUniqueId());
        tags.put(p.getUniqueId(), td);
        lastText.put(p.getUniqueId(), t);
    }

    /** 글자 바로 새로고침 (칭호 · 별명 바뀔 때) */
    public void refresh(Player p) {
        lastText.remove(p.getUniqueId());
        TextDisplay td = tags.get(p.getUniqueId());
        if (td != null && td.isValid()) {
            String t = text(p);
            td.text(AMP.deserialize(t));
            lastText.put(p.getUniqueId(), t);
        }
    }

    private void detach(Player p) {
        TextDisplay td = tags.remove(p.getUniqueId());
        lastText.remove(p.getUniqueId());
        if (td != null && td.isValid()) td.remove();
    }

    private static Color argb(String s) {
        try {
            String h = s.replace("#", "");
            long v = Long.parseLong(h, 16);
            if (h.length() <= 6) v |= 0xFF000000L;
            return Color.fromARGB((int) v);
        } catch (RuntimeException e) {
            return Color.fromARGB(0x40, 0, 0, 0);
        }
    }

    /** 바닐라 이름 숨기기 (메인 스코어보드 팀) */
    private void hideVanilla(Player p) {
        if (!cfg().getBoolean("hide-vanilla", true)) return;
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = sb.getTeam("chrpg_nt");
        if (team == null) {
            team = sb.registerNewTeam("chrpg_nt");
            team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        }
        if (sb.getEntryTeam(p.getName()) == null) team.addEntry(p.getName());
    }

    private void update() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            TextDisplay td = tags.get(p.getUniqueId());
            boolean hide = hidden(p);
            if (hide) {
                if (td != null) detach(p);
                continue;
            }
            if (td == null || !td.isValid()) {
                attach(p);
                continue;
            }
            String t = text(p);
            if (!t.equals(lastText.get(p.getUniqueId()))) {
                td.text(AMP.deserialize(t));
                lastText.put(p.getUniqueId(), t);
            }
            td.setTextOpacity(p.isSneaking() ? (byte) 0x60 : (byte) -1);
            if (cfg().getBoolean("self-third-person", true) && plugin.clientChannel() != null
                    && plugin.clientChannel().isModded(p) && selfShown.add(p.getUniqueId())) {
                p.showEntity(plugin, td);
                plugin.clientChannel().send(p, "mytag|" + td.getEntityId());
            }
        }
    }

    // ------------------------------------------------------------------ 이벤트

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> attach(e.getPlayer()), 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        detach(e.getPlayer());
    }

    /** 멀리 순간이동하면 이름표도 바로 옮겨요 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (!tags.containsKey(e.getPlayer().getUniqueId())) return;
        reattach(e.getPlayer(), 2L);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        reattach(e.getPlayer(), 5L);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        detach(e.getEntity());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        reattach(e.getPlayer(), 5L);
    }

    @EventHandler
    public void onGameMode(PlayerGameModeChangeEvent e) {
        reattach(e.getPlayer(), 2L);
    }

    private void reattach(Player p, long delay) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) attach(p);
        }, delay);
    }

    /** 다른 플레이어가 들어오면 그 사람에게도 내 이름표가 보이게 (숨김은 자기 것만) */
    public void reload() {
        start();
    }
}
