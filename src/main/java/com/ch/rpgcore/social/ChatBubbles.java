package com.ch.rpgcore.social;

import com.ch.rpgcore.CHRPGCore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.*;

/**
 * 말풍선 채팅: 채팅을 치면 머리 위(이름표 위)에 몇 초 동안 말풍선이 떠요.
 * config.yml chat.bubble.*
 */
public final class ChatBubbles implements Listener {

    private static final String TAG = "chrpg_bubble";

    private static final class Bubble {
        TextDisplay td;
        long until;
        float y;
    }

    private final CHRPGCore plugin;
    private final Map<UUID, Bubble> bubbles = new HashMap<>();
    private BukkitTask task;

    public ChatBubbles(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    private ConfigurationSection cfg() {
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("chat.bubble");
        return c != null ? c : new YamlConfiguration();
    }

    public boolean enabled() {
        return cfg().getBoolean("enabled", true);
    }

    public void start() {
        stop();
        for (var w : Bukkit.getWorlds()) for (TextDisplay td : w.getEntitiesByClass(TextDisplay.class)) {
            if (td.getScoreboardTags().contains(TAG)) td.remove();
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        for (Bubble b : bubbles.values()) if (b.td != null && b.td.isValid()) b.td.remove();
        bubbles.clear();
    }

    private static Location spot(Player p) {
        return p.getLocation().add(0, p.getHeight(), 0);
    }

    /** 이름표 줄 수만큼 위로 */
    private float height() {
        ConfigurationSection nt = plugin.getConfig().getConfigurationSection("nametag");
        int lines = nt == null ? 2 : Math.max(1, nt.getStringList("lines").isEmpty() ? 2 : nt.getStringList("lines").size());
        double scale = nt == null ? 1 : nt.getDouble("scale", 1);
        double base = nt == null ? 0.25 : nt.getDouble("y-offset", 0.25);
        boolean tags = nt == null || nt.getBoolean("enabled", true);
        return (float) ((tags ? base + lines * 0.27 * scale : 0.2) + cfg().getDouble("extra-height", 0.15));
    }

    private static boolean hidden(Player p) {
        return p.getGameMode() == GameMode.SPECTATOR || p.hasPotionEffect(PotionEffectType.INVISIBILITY) || p.isInvisible() || p.isDead();
    }

    /** 채팅 (비동기에서 불러도 돼요) */
    public void say(Player p, String plain) {
        if (!enabled() || plain == null || plain.isBlank()) return;
        String text = plain.length() > cfg().getInt("max-length", 60) ? plain.substring(0, cfg().getInt("max-length", 60)) + "…" : plain;
        Bukkit.getScheduler().runTask(plugin, () -> show(p, text));
    }

    private void show(Player p, String text) {
        if (!p.isOnline() || hidden(p)) return;
        Bubble b = bubbles.computeIfAbsent(p.getUniqueId(), k -> new Bubble());
        int secs = Math.max(2, Math.min(15, cfg().getInt("seconds", 4) + text.length() / 15));
        b.until = System.currentTimeMillis() + secs * 1000L;
        b.y = height();
        Component body = Component.text(text, textColor());
        if (b.td == null || !b.td.isValid() || b.td.getWorld() != p.getWorld()) {
            if (b.td != null && b.td.isValid()) b.td.remove();
            float scale = (float) cfg().getDouble("scale", 0.9);
            float y = b.y;
            b.td = p.getWorld().spawn(spot(p), TextDisplay.class, d -> {
                d.setPersistent(false);
                d.addScoreboardTag(TAG);
                d.setBillboard(Display.Billboard.CENTER);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
                d.setShadowed(false);
                d.setSeeThrough(false);
                d.setDefaultBackground(false);
                d.setBackgroundColor(argb(cfg().getString("background", "#E6FFFFFF")));
                d.setLineWidth(cfg().getInt("line-width", 140));
                d.setViewRange((float) (cfg().getDouble("view-distance", 24) / 64.0));
                d.setTeleportDuration(2);
                d.setTransformation(new Transformation(new Vector3f(0, y, 0), new AxisAngle4f(),
                        new Vector3f(scale, scale, scale), new AxisAngle4f()));
            });
            if (!cfg().getBoolean("show-self", false)) p.hideEntity(plugin, b.td);
        }
        b.td.text(body);
        if (cfg().getBoolean("sound", true)) p.getWorld().playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_HAT, 0.2f, 1.8f);
    }

    private NamedTextColor textColor() {
        NamedTextColor c = NamedTextColor.NAMES.value(cfg().getString("text-color", "black").toLowerCase(Locale.ROOT));
        return c == null ? NamedTextColor.BLACK : c;
    }

    private static Color argb(String s) {
        try {
            String h = s.replace("#", "");
            long v = Long.parseLong(h, 16);
            if (h.length() <= 6) v |= 0xFF000000L;
            return Color.fromARGB((int) v);
        } catch (RuntimeException e) {
            return Color.fromARGB(0xE6, 255, 255, 255);
        }
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Bubble>> it = bubbles.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Bubble> en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            Bubble b = en.getValue();
            if (p == null || b.td == null || !b.td.isValid() || now > b.until || hidden(p) || b.td.getWorld() != p.getWorld()) {
                if (b.td != null && b.td.isValid()) b.td.remove();
                it.remove();
                continue;
            }
            Location to = spot(p);
            if (b.td.getLocation().distanceSquared(to) > 0.0004) {
                b.td.setTeleportDuration(b.td.getLocation().distanceSquared(to) > 64 ? 0 : 2);
                b.td.teleport(to);
            }
            // 사라지기 직전 흐려지기
            long left = b.until - now;
            b.td.setTextOpacity(left < 400 ? (byte) 0x40 : p.isSneaking() ? (byte) 0x80 : (byte) -1);
        }
    }

    private void drop(Player p) {
        Bubble b = bubbles.remove(p.getUniqueId());
        if (b != null && b.td != null && b.td.isValid()) b.td.remove();
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(io.papermc.paper.event.player.AsyncChatEvent e) {
        say(e.getPlayer(), net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(e.message()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        drop(e.getPlayer());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        drop(e.getPlayer());
    }

    @EventHandler
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getFrom().getWorld() != e.getTo().getWorld() || e.getFrom().distanceSquared(e.getTo()) > 64 * 64) drop(e.getPlayer());
    }
}
