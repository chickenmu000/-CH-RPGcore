package com.ch.rpgcore.client;

import net.fabricmc.loader.api.FabricLoader;

/**
 * 무기 평타 모션 (서버: anim|uuid|이름).
 * Player Animation Library 가 설치돼 있을 때만 켜져요 (없으면 아무것도 안 해요).
 */
public final class AttackMotions {
    private static boolean on;

    private AttackMotions() {
    }

    public static void init() {
        if (!FabricLoader.getInstance().isModLoaded("player_animation_library")) return;
        try {
            AttackMotionsImpl.init();
            on = true;
        } catch (Throwable t) {
            System.err.println("[CH-RPGcore] 무기 모션을 켜지 못했어요: " + t);
        }
    }

    public static void handle(String[] p) {
        if (!on || p.length < 3) return;
        try {
            AttackMotionsImpl.play(java.util.UUID.fromString(p[1]), p[2]);
        } catch (Throwable ignored) {
        }
    }
}
