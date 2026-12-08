package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.ThemeRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 상자 계열 화면의 제목 글자를 밝은 색으로. */
@Mixin(AbstractContainerScreen.class)
public abstract class ThemedLabelsMixin {

    @Inject(method = "renderLabels", at = @At("HEAD"), cancellable = true)
    private void chrpg$renderLabels(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) {
        if (ThemeRenderer.renderLabels((AbstractContainerScreen<?>) (Object) this, g)) ci.cancel();
    }
}
