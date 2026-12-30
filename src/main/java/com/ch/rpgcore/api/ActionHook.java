package com.ch.rpgcore.api;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

/**
 * 플레이어가 무언가를 했을 때 다른 플러그인(CH-Play 가이드 등)에 알리는 자리.
 * 종류: "skill" (스킬 사용, 평타 제외) · "upgrade" (강화 시도) · "appraise" (감정)
 */
public final class ActionHook {
    private static final List<BiConsumer<Player, String>> LISTENERS = new CopyOnWriteArrayList<>();

    private ActionHook() {
    }

    public static void listen(BiConsumer<Player, String> l) {
        if (l != null) LISTENERS.add(l);
    }

    public static void unlisten(BiConsumer<Player, String> l) {
        LISTENERS.remove(l);
    }

    public static void fire(Player p, String kind) {
        for (BiConsumer<Player, String> l : LISTENERS) {
            try {
                l.accept(p, kind);
            } catch (Throwable ignored) {
            }
        }
    }
}
