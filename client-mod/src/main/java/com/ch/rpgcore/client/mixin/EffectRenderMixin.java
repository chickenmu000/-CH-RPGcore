package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.EffectSettings;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** /설정 에서 끈 스킬 이펙트 모델은 안 그려요 */
@Mixin(EntityRenderDispatcher.class)
public class EffectRenderMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private void chrpg$hideEffects(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (!EffectSettings.shouldRender(entity)) cir.setReturnValue(false);
    }
}
