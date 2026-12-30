package com.ch.rpgcore.net;

import com.ch.rpgcore.CHRPGCore;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 모드 검사: 치킨월드 클라 모드가 보낸 모드 목록(mods|id,id,...)을 허용 목록과 비교해요.
 *  - 정해진 시간 안에 목록이 안 오면 (모드 없음 · 옛 모드) 내보내요.
 *  - 허용 목록에 없는 모드가 있으면 그 이름을 알려 주고 내보내요.
 *  - OP · chrpg.modguard.bypass 권한은 검사하지 않아요.
 */
public final class ModGuard implements Listener {

    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.legacyAmpersand();

    private final CHRPGCore plugin;
    private final Set<UUID> passed = ConcurrentHashMap.newKeySet();

    public ModGuard(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    private ConfigurationSection cfg() {
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("mod-guard");
        return c != null ? c : new YamlConfiguration();
    }

    private boolean enabled() { return cfg().getBoolean("enabled", true); }

    private boolean bypass(Player p) {
        return (cfg().getBoolean("op-bypass", true) && p.isOp()) || p.hasPermission("chrpg.modguard.bypass");
    }

    private void kick(Player p, String path, String def, String extra) {
        String msg = cfg().getString(path, def).replace("{mods}", extra == null ? "" : extra).replace("\\n", "\n");
        p.kick(AMP.deserialize(msg));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        passed.remove(p.getUniqueId());
        if (!enabled() || bypass(p)) return;
        long ticks = Math.max(5, cfg().getInt("timeout-seconds", 20)) * 20L;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || passed.contains(p.getUniqueId()) || !enabled() || bypass(p)) return;
            plugin.getLogger().info("[모드 검사] " + p.getName() + " : 치킨월드 모드 신호 없음 → 내보냄");
            kick(p, "kick-no-mod", "&c치킨월드 런처로 접속해 주세요!\n\n&7치킨월드 전용 모드가 없거나 오래된 버전이에요.\n&7치킨월드 런처를 실행해서 플레이를 눌러 주세요.", null);
        }, ticks);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        passed.remove(e.getPlayer().getUniqueId());
    }

    /** 클라 → 서버: mods|id,id,... */
    public void handle(Player p, String text) {
        String body = text.length() > 5 ? text.substring(5) : "";
        Set<String> ids = new LinkedHashSet<>();
        for (String s : body.split(",")) {
            String id = s.trim().toLowerCase(Locale.ROOT);
            if (!id.isEmpty()) ids.add(id);
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            if (!enabled() || bypass(p)) {
                passed.add(p.getUniqueId());
                return;
            }
            Set<String> allowed = new HashSet<>();
            for (String s : cfg().getStringList("allowed")) allowed.add(s.trim().toLowerCase(Locale.ROOT));
            List<String> prefixes = new ArrayList<>();
            for (String s : cfg().getStringList("allowed-prefixes")) prefixes.add(s.trim().toLowerCase(Locale.ROOT));
            List<String> bad = new ArrayList<>();
            for (String id : ids) {
                if (allowed.contains(id)) continue;
                boolean ok = false;
                for (String pre : prefixes) if (!pre.isEmpty() && id.startsWith(pre)) { ok = true; break; }
                if (!ok) bad.add(id);
            }
            if (bad.isEmpty()) {
                passed.add(p.getUniqueId());
                return;
            }
            plugin.getLogger().warning("[모드 검사] " + p.getName() + " : 허용되지 않은 모드 " + bad + " → 내보냄 (허용하려면 config mod-guard.allowed 에 추가)");
            String shown = String.join(", ", bad.subList(0, Math.min(8, bad.size()))) + (bad.size() > 8 ? " 외 " + (bad.size() - 8) + "개" : "");
            kick(p, "kick-bad-mod", "&c허용되지 않은 모드가 있어요!\n\n&f{mods}\n\n&7mods 폴더에서 이 모드를 지우거나, 치킨월드 런처로 접속해 주세요.", shown);
        });
    }
}
