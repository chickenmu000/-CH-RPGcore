package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.EffectSettings;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 새로 생긴 이펙트 엔티티의 주인 짐작 (/설정 다른 플레이어 이펙트) */
@Mixin(ClientLevel.class)
public class EffectSpawnMixin {
    @Inject(method = "addEntity", at = @At("TAIL"), require = 0)
    private void chrpg$fxSpawn(Entity entity, CallbackInfo ci) {
        EffectSettings.onEntityAdded(entity);
    }
}
