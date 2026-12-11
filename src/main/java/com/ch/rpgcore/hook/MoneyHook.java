package com.ch.rpgcore.hook;

import com.ch.rpgcore.CHRPGCore;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 소지금 (Vault) -> 클라 모드 왼쪽 위 표시.  money|<금액>
 * 바뀔 때만 보내요. Vault 나 경제 플러그인이 없으면 아무것도 안 해요.
 */
public final class MoneyHook {

    private final CHRPGCore plugin;
    private final Map<UUID, Double> last = new HashMap<>();
    private Object economy;
    private boolean checked;

    public MoneyHook(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    private Object economy() {
        if (economy == null && (!checked || Bukkit.getCurrentTick() % 200 == 0)) {
            checked = true;
            if (Bukkit.getPluginManager().isPluginEnabled("Vault")) {
                try {
                    economy = Vault.get();
                } catch (Throwable t) {
                    economy = null;
                }
            }
        }
        return economy;
    }

    public void sync() {
        Object eco = economy();
        if (eco == null) return;
        last.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!plugin.clientChannel().isModded(p)) continue;
            double bal;
            try {
                bal = Vault.balance(eco, p);
            } catch (Throwable t) {
                return;
            }
            Double prev = last.get(p.getUniqueId());
            if (prev != null && prev == bal) continue;
            last.put(p.getUniqueId(), bal);
            plugin.clientChannel().send(p, "money|" + java.math.BigDecimal.valueOf(bal).toPlainString());
        }
    }

    private static final class Vault {
        static Object get() {
            RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
            return rsp == null ? null : rsp.getProvider();
        }

        static double balance(Object eco, Player p) {
            return ((Economy) eco).getBalance(p);
        }
    }
}
