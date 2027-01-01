package com.ch.rpgcore.api;

import org.bukkit.entity.Player;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 다른 플러그인(CH-Play 미니게임 등)이 잠깐 RPG 기능을 끄는 자리.
 * 켜져 있는 동안: 스킬 · 평타 못 씀, 장비 이동속도 0.
 */
public final class Suppress {
    private static volatile Predicate<Player> test = p -> false;
    /** RPGcore 가 채워요: 능력치 다시 계산 */
    public static volatile Consumer<Player> refresher = p -> {};

    private Suppress() {
    }

    public static void set(Predicate<Player> t) {
        test = t == null ? p -> false : t;
    }

    public static boolean on(Player p) {
        try {
            return p != null && test.test(p);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 켜고 끈 뒤에 부르면 이동속도가 바로 바뀌어요 */
    public static void refresh(Player p) {
        try {
            refresher.accept(p);
        } catch (Throwable ignored) {
        }
    }
}
