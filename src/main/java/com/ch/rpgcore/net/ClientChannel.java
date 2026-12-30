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
 * 형식: 마인크래프트 문자열 하나 (VarInt 길이 + UTF-8), 필드는 '|' 로 구분
 *
 * 클라 -> 서버
 *   hello|<버전>                       모드 접속 알림 -> 스킬 칸 정보 전송
 *   open_equipment                     장비창 열기 (G키)
 *   open_skills                        스킬창 열기 (Y키)
 *   mode_toggle                        전투 모드 켜기/끄기 (` 키)
 *   cast|<0~7>                         스킬 사용 (0~3=1~4, 4=R, 5=F, 6=좌클릭, 7=우클릭)
 *
 * 서버 -> 클라 (모드가 이 채널을 등록한 경우만)
 *   open_gui|equipment|<0:내 장비, 1:보기 전용>|<주인 이름>
 *                                      바로 다음에 열리는 상자를 커스텀 장비창으로 그려 달라는 표시
 *   stats|<이름>~<값>~<RGB 16진수>|...   장비창 오른쪽 스탯 패널 내용
 *   skills|<칸1>|<칸2>|<칸3>|<칸4>        칸 = 이름~아이템ID, 빈 칸은 '-'
 *   cd|<칸>|<남은ms>|<전체ms>            쿨타임
 *   fail|<칸>                            사용 실패 (깜빡임)
 *   hp|<배율>                            RPG 체력 배율 (1.6.0 클라용, 예전 방식)
 *   mode|<0|1>                           전투 모드 상태 (서버가 정해요)
 *   hpv|<현재>|<최대>|<흡수>              체력바에 보일 실제 체력 숫자 (클라는 1024 에서 잘라서 보여서)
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

        if (!text.startsWith("hello") && !text.startsWith("cast|") && !text.startsWith("mods|")) {
            long now = System.currentTimeMillis();
            Long prev = last.get(player.getUniqueId());
            if (prev != null && now - prev < 250) return; // 연타 방지
            last.put(player.getUniqueId(), now);
        }

        // 모드에서 온 메시지면 모드 사용자로 등록 (채널 등록을 Paper 가 놓친 경우 대비)
        markModded(player);

        if (text.startsWith("mods|")) {
            if (plugin.modGuard() != null) plugin.modGuard().handle(player, text);
            return;
        }

        if (text.startsWith("hello")) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) return;
                plugin.skillEngine().sendSlots(player);
                plugin.stats().resendHpScale(player);
            });
            return;
        }

        if (text.startsWith("cast|")) {
            int slot;
            try {
                slot = Integer.parseInt(text.substring(5));
            } catch (NumberFormatException ex) {
                return;
            }
            Runnable cast = () -> plugin.skillEngine().cast(player, slot);
            if (Bukkit.isPrimaryThread()) cast.run();
            else Bukkit.getScheduler().runTask(plugin, cast);
            return;
        }

        if (text.equals("mode_toggle")) {
            Runnable t = () -> {
                if (player.isOnline() && !player.isDead()) plugin.combat().toggle(player);
            };
            if (Bukkit.isPrimaryThread()) t.run();
            else Bukkit.getScheduler().runTask(plugin, t);
            return;
        }

        if (text.startsWith("sk_")) {
            Runnable r = () -> {
                if (player.isOnline()) plugin.jobSkills().handle(player, text);
            };
            if (Bukkit.isPrimaryThread()) r.run();
            else Bukkit.getScheduler().runTask(plugin, r);
            return;
        }

        if (text.equals("open_skills")) {
            Runnable open = () -> {
                if (player.isOnline() && !player.isDead()) plugin.openSkills(player);
            };
            if (Bukkit.isPrimaryThread()) open.run();
            else Bukkit.getScheduler().runTask(plugin, open);
            return;
        }

        if (text.equals("open_equipment")) {
            Runnable open = () -> {
                if (player.isOnline() && !player.isDead()) plugin.openEquipment(player);
            };
            if (Bukkit.isPrimaryThread()) open.run();
            else Bukkit.getScheduler().runTask(plugin, open);
        }
    }

    /** 클라 모드(1.1.0 이상)를 쓰는지. 모드가 채널을 등록했거나 hello 를 보냈으면 true. */
    public boolean isModded(Player p) {
        return p.getListeningPluginChannels().contains(plugin.channelName());
    }

    /**
     * 서버 -> 클라 전송은 Paper 가 "클라가 등록한 채널" 에만 보내줘서,
     * 모드에서 메시지가 오면 채널을 직접 등록해 둬요 (CraftPlayer.addChannel).
     */
    private void markModded(Player p) {
        if (isModded(p)) return;
        try {
            p.getClass().getMethod("addChannel", String.class).invoke(p, plugin.channelName());
        } catch (ReflectiveOperationException | RuntimeException ex) {
            plugin.getLogger().warning("모드 채널 등록 실패 (" + p.getName() + "): " + ex);
        }
    }

    public void send(Player p, String message) {
        if (!isModded(p)) return;
        p.sendPluginMessage(plugin, plugin.channelName(), encode(message));
    }

    static byte[] encode(String s) {
        byte[] utf = s.getBytes(StandardCharsets.UTF_8);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(utf.length + 5);
        int v = utf.length;
        while ((v & ~0x7F) != 0) {
            out.write((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.write(v);
        out.write(utf, 0, utf.length);
        return out.toByteArray();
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
        if (len < 0 || len > 8192 || pos + len > bytes.length) return null;
        return new String(bytes, pos, len, StandardCharsets.UTF_8);
    }
}
