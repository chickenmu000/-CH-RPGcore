package com.ch.rpgcore.buff;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.stat.Stat;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * 아군 버프 (스킬로 거는 공격력·마력 n% 증가 등).
 *   같은 능력치 버프가 이미 걸려 있으면 새 버프는 무시돼요 (중첩 · 시간 연장 없음).
 *   클라 모드 왼쪽 아래 표시: buffs|이름~능력치~퍼센트~남은ms~총ms~아이콘;...
 */
public final class BuffManager {

    public record Buff(String name, Stat stat, double pct, long endAt, long total, String icon) {}

    private final CHRPGCore plugin;
    private final Map<UUID, Map<Stat, Buff>> buffs = new HashMap<>();

    public BuffManager(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::expire, 10L, 5L);
    }

    /** @return 걸렸으면 true (같은 능력치 버프가 이미 있으면 false) */
    public boolean add(Player p, Stat stat, double pct, long ms, String name, String icon) {
        Map<Stat, Buff> m = buffs.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Stat.class));
        long now = System.currentTimeMillis();
        Buff old = m.get(stat);
        if (old != null && old.endAt() > now) return false;
        m.put(stat, new Buff(name, stat, pct, now + ms, ms, icon == null ? "" : icon));
        plugin.stats().recalc(p);
        send(p);
        return true;
    }

    public double percent(Player p, Stat stat) {
        Map<Stat, Buff> m = buffs.get(p.getUniqueId());
        if (m == null) return 0;
        Buff b = m.get(stat);
        return b == null || b.endAt() <= System.currentTimeMillis() ? 0 : b.pct();
    }

    public void clear(UUID id) {
        buffs.remove(id);
    }

    private void expire() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Map<Stat, Buff>>> it = buffs.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Map<Stat, Buff>> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            if (e.getValue().values().removeIf(b -> b.endAt() <= now)) {
                plugin.stats().recalc(p);
                send(p);
            }
            if (e.getValue().isEmpty()) it.remove();
        }
    }

    public void send(Player p) {
        StringJoiner j = new StringJoiner(";");
        long now = System.currentTimeMillis();
        Map<Stat, Buff> m = buffs.get(p.getUniqueId());
        if (m != null) for (Buff b : m.values()) {
            if (b.endAt() <= now) continue;
            j.add(String.join("~", b.name().replaceAll("[|~;]", " "), b.stat().display().replaceAll("[|~;]", " "),
                    String.valueOf(Math.round(b.pct())), String.valueOf(b.endAt() - now), String.valueOf(b.total()), b.icon()));
        }
        plugin.clientChannel().send(p, "buffs|" + j);
    }
}
