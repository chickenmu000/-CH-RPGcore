package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.GradeStyle;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 인벤토리에서 아이템에 마우스를 올렸을 때, 툴팁 스타일을 등급별 테두리로 바꿔요.
 * (서버가 툴팁 스타일을 직접 넣으면 모드 없는 사람에게 깨진 텍스처가 보여서, 클라에서만 바꿔요)
 */
@Mixin(AbstractContainerScreen.class)
public abstract class TooltipStyleMixin {

    @Redirect(method = "renderTooltip",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"),
            require = 0)
    private Object chrpg$gradeTooltip(ItemStack stack, DataComponentType<?> type) {
        Object value = stack.get(type);
        if (type == DataComponents.TOOLTIP_STYLE && value == null) {
            Identifier style = GradeStyle.of(stack);
            if (style != null) return style;
        }
        return value;
    }
}
