package com.ch.rpgcore.api;

import org.bukkit.entity.Player;

import java.util.function.BiFunction;

/**
 * 다른 플러그인(CH-Play 레이드 등)이 치유량을 바꿀 수 있는 자리.
 * (힐 주는 사람, 받는 사람) → 배율 (1 = 그대로)
 */
public final class HealHook {
    public static volatile BiFunction<Player, Player, Double> multiplier;

    private HealHook() {
    }

    public static double of(Player caster, Player target) {
        BiFunction<Player, Player, Double> f = multiplier;
        if (f == null) return 1;
        try {
            Double v = f.apply(caster, target);
            return v == null ? 1 : Math.max(0, v);
        } catch (Throwable t) {
            return 1;
        }
    }
}
