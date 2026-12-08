package com.ch.rpgcore.net;

import com.ch.rpgcore.CHRPGCore;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 클라 모드(CH-RPGcore 클라)에서 오는 요청.
 * 채널: chrpg:main (config 의 client-channel)
 * 형식: 마인크래프트 문자열 하나 (VarInt 길이 + UTF-8)
 *   open_equipment   -> 장비창 열기 (G키)
 */
public final class ClientChannel implements PluginMessageListener {

    private final CHRPGCore plugin;
    private final Map<UUID, Long> last = new HashMap<>();

    public ClientChannel(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        String text = decode(message);
        if (text == null) return;

        long now = System.currentTimeMillis();
        Long prev = last.get(player.getUniqueId());
        if (prev != null && now - prev < 250) return; // 연타 방지
        last.put(player.getUniqueId(), now);

        if (text.equals("open_equipment")) {
            Runnable open = () -> {
                if (player.isOnline() && !player.isDead()) plugin.openEquipment(player);
            };
            if (Bukkit.isPrimaryThread()) open.run();
            else Bukkit.getScheduler().runTask(plugin, open);
        }
    }

    public void forget(UUID uuid) {
        last.remove(uuid);
    }

    static String decode(byte[] bytes) {
        int pos = 0, len = 0, shift = 0;
        while (true) {
            if (pos >= bytes.length || shift > 28) return null;
            int b = bytes[pos++] & 0xFF;
            len |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) break;
            shift += 7;
        }
        if (len < 0 || len > 256 || pos + len > bytes.length) return null;
        return new String(bytes, pos, len, StandardCharsets.UTF_8);
    }
}
