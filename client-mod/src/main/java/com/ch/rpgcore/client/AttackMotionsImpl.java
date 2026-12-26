package com.ch.rpgcore.client;

import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.enums.PlayState;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** Player Animation Library 를 쓰는 부분 (라이브러리가 있을 때만 불려요) */
final class AttackMotionsImpl {
    static final Identifier LAYER = Identifier.fromNamespaceAndPath("chrpg", "attack_motion");

    private AttackMotionsImpl() {
    }

    static void init() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1500,
                avatar -> new PlayerAnimationController(avatar, (controller, state, setter) -> PlayState.STOP));
    }

    static void play(UUID uuid, String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Player pl = mc.level.getPlayerByUUID(uuid);
        if (!(pl instanceof Avatar avatar)) return;
        if (PlayerAnimationAccess.getPlayerAnimationLayer(avatar, LAYER) instanceof PlayerAnimationController c)
            c.triggerAnimation(Identifier.fromNamespaceAndPath("chrpg", name));
    }
}
