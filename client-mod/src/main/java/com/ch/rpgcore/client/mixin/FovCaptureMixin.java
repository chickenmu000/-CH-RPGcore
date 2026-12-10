package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.MobPlates;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 월드를 그릴 때 쓴 시야각(FOV)을 저장해요. 몹 체력바를 화면 좌표로 옮길 때 써요. */
@Mixin(GameRenderer.class)
public abstract class FovCaptureMixin {

    @Inject(method = "getFov", at = @At("RETURN"), require = 0)
    private void chrpg$captureFov(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
        if (useFovSetting) MobPlates.lastFov = cir.getReturnValue();
    }
}
