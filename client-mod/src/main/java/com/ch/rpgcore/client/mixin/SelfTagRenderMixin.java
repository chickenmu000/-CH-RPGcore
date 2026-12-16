package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.SelfTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1인칭에서는 내 이름표를 안 그려요 */
@Mixin(EntityRenderDispatcher.class)
public class SelfTagRenderMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private void chrpg$hideSelfTag(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (SelfTag.id < 0 || entity.getId() != SelfTag.id) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.getCameraType().isFirstPerson()) cir.setReturnValue(false);
        else cir.setReturnValue(true);
    }
}
