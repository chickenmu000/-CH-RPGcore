package com.ch.rpgcore.client.mixin;

import com.ch.rpgcore.client.ClientState;
import com.ch.rpgcore.client.EquipmentScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 서버가 "장비창" 이라고 알려준 6줄 상자만 커스텀 화면으로 열어요. 나머지 상자는 그대로. */
@Mixin(MenuScreens.class)
public abstract class MenuScreensMixin {

    @Inject(method = "create", at = @At("HEAD"), cancellable = true)
    private static void chrpg$openEquipment(MenuType<?> type, Minecraft mc, int containerId,
                                            Component title, CallbackInfo ci) {
        if (type != MenuType.GENERIC_9x6 || mc.player == null) return;
        if (!ClientState.consumePendingEquipment()) return;

        ChestMenu menu = ChestMenu.sixRows(containerId, mc.player.getInventory());
        net.minecraft.client.gui.screens.Screen screen = switch (ClientState.pendingKind) {
            case "upgrade" -> new com.ch.rpgcore.client.UpgradeScreen(menu, mc.player.getInventory(), title);
            case "appraise" -> new com.ch.rpgcore.client.AppraiseScreen(menu, mc.player.getInventory(), title);
            case "forge" -> new com.ch.rpgcore.client.ForgeScreen(menu, mc.player.getInventory(), title);
            default -> new EquipmentScreen(menu, mc.player.getInventory(), title,
                    ClientState.pendingReadOnly, ClientState.pendingOwner);
        };
        mc.player.containerMenu = menu;
        mc.setScreen(screen);
        ci.cancel();
    }
}
