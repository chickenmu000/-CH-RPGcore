package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.ChickenPauseScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 서버에서 ESC 를 누르면 치킨월드 메뉴로 (싱글 · F3+ESC 는 그대로) */
@Mixin(Minecraft.class)
public abstract class PauseMenuMixin {

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void chrpg$pauseMenu(Screen screen, CallbackInfo ci) {
        if (!(screen instanceof PauseScreen ps) || !ps.showsPauseMenu()) return;
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.isLocalServer() || mc.getConnection() == null) return;
        mc.setScreen(new ChickenPauseScreen());
        ci.cancel();
    }
}
