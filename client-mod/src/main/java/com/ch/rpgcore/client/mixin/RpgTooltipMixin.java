package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.GradeStyle;
import com.ch.rpgcore.client.RpgItemData;
import com.ch.rpgcore.client.RpgTooltip;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Optional;

/** RPG 장비에 마우스를 올리면 기본 글자 툴팁 대신 카드형 툴팁을 띄워요. */
@Mixin(AbstractContainerScreen.class)
public abstract class RpgTooltipMixin {

    @Inject(method = "renderTooltip", at = @At("HEAD"), cancellable = true)
    private void chrpg$cardTooltip(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) {
        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
        Slot slot = ((ContainerScreenAccessor) self).chrpg$hoveredSlot();
        if (slot == null || !slot.hasItem() || !self.getMenu().getCarried().isEmpty()) return;
        ItemStack stack = slot.getItem();
        if (!RpgItemData.isRpg(stack)) return;
        g.setTooltipForNextFrame(Minecraft.getInstance().font, List.of(),
                Optional.of(new RpgTooltip.Data(stack)), mouseX, mouseY, GradeStyle.of(stack));
        ci.cancel();
    }
}
