package com.ch.rpgcore.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** AbstractContainerScreen 의 protected 값 읽기용. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
    @Accessor("leftPos") int chrpg$leftPos();
    @Accessor("topPos") int chrpg$topPos();
    @Accessor("imageWidth") int chrpg$imageWidth();
    @Accessor("imageHeight") int chrpg$imageHeight();
    @Accessor("titleLabelX") int chrpg$titleLabelX();
    @Accessor("titleLabelY") int chrpg$titleLabelY();
    @Accessor("inventoryLabelX") int chrpg$inventoryLabelX();
    @Accessor("inventoryLabelY") int chrpg$inventoryLabelY();
    @Accessor("playerInventoryTitle") Component chrpg$playerInventoryTitle();
    @Accessor("hoveredSlot") net.minecraft.world.inventory.Slot chrpg$hoveredSlot();
}
