package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.ThemeRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 인벤토리·상자 등 배경을 어두운 테마로 그려요 (기본 텍스처 대신). */
@Mixin({InventoryScreen.class, ContainerScreen.class, ShulkerBoxScreen.class,
        HopperScreen.class, DispenserScreen.class, CraftingScreen.class})
public abstract class ThemedBackgroundMixin {

    @Inject(method = "renderBg", at = @At("HEAD"), cancellable = true)
    private void chrpg$renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY, CallbackInfo ci) {
        ThemeRenderer.renderBackground((AbstractContainerScreen<?>) (Object) this, g, mouseX, mouseY);
        ci.cancel();
    }
}
