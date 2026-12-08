package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.ThemeRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 내 인벤토리 화면의 "제작" 글자를 밝은 색으로. */
@Mixin(InventoryScreen.class)
public abstract class InventoryLabelsMixin {

    @Inject(method = "renderLabels", at = @At("HEAD"), cancellable = true)
    private void chrpg$renderLabels(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) {
        ThemeRenderer.renderInventoryLabels((InventoryScreen) (Object) this, g);
        ci.cancel();
    }
}
