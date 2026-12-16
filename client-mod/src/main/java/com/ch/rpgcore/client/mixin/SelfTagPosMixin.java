package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.SelfTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 내 이름표는 서버 위치 대신 내 몸 위에 바로 그려요 (안 밀리게) */
@Mixin(EntityRenderer.class)
public class SelfTagPosMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void chrpg$selfTagPos(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
        if (SelfTag.id < 0 || entity.getId() != SelfTag.id) return;
        Player p = Minecraft.getInstance().player;
        if (p == null) return;
        state.x = Mth.lerp(partialTick, p.xo, p.getX());
        state.y = Mth.lerp(partialTick, p.yo, p.getY()) + p.getBbHeight();
        state.z = Mth.lerp(partialTick, p.zo, p.getZ());
    }
}
