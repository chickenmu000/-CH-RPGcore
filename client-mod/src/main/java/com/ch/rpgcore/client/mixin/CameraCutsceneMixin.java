package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.RaidCutscene;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 레이드 컷씬 · 화면 흔들림: 카메라 위치와 방향을 바꿔요 */
@Mixin(Camera.class)
public abstract class CameraCutsceneMixin {
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    public abstract float getYRot();

    @Shadow
    public abstract float getXRot();

    @Inject(method = "setup", at = @At("TAIL"))
    private void chrpg$cutscene(CallbackInfo ci) {
        Vec3 cam = RaidCutscene.position();
        if (cam != null) {
            float[] r = RaidCutscene.rotation(cam);
            setPosition(cam);
            setRotation(r[0], r[1]);
            detached = true; // 내 캐릭터도 화면에 보여요
            return;
        }
        if (RaidCutscene.shaking()) {
            float[] s = RaidCutscene.shake();
            setRotation(getYRot() + s[0], getXRot() + s[1]);
        }
    }
}
