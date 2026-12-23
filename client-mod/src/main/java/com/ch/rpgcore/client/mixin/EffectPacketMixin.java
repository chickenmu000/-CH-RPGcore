package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.EffectSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** /설정 에 따라 다른 플레이어 근처 파티클 · 스킬 소리를 줄이거나 꺼요 (메인 스레드에서만 판단) */
@Mixin(ClientPacketListener.class)
public class EffectPacketMixin {

    @Inject(method = "handleParticleEvent", at = @At("HEAD"), cancellable = true, require = 0)
    private void chrpg$particles(ClientboundLevelParticlesPacket pk, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (!EffectSettings.keepParticle(pk.getX(), pk.getY(), pk.getZ())) ci.cancel();
    }

    @Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true, require = 0)
    private void chrpg$sounds(ClientboundSoundPacket pk, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.level == null) return;
        String ns = pk.getSound().value().location().getNamespace();
        float k = EffectSettings.soundScale(ns, pk.getX(), pk.getY(), pk.getZ());
        if (k >= 1f) return;
        ci.cancel();
        if (k <= 0f) return;
        mc.level.playLocalSound(pk.getX(), pk.getY(), pk.getZ(), pk.getSound().value(), pk.getSource(),
                pk.getVolume() * k, pk.getPitch(), false);
    }
}
