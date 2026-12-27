package com.autofarm.fabric.mixin;

import com.autofarm.fabric.AutoFarmFabricClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The ordinary container-zero slot packet, after vanilla's client-thread gate. */
@Mixin(ClientPacketListener.class)
abstract class FoodInventoryPacketMixin {
    @WrapOperation(method = "handleContainerSetSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/InventoryMenu;setItem(IILnet/minecraft/world/item/ItemStack;)V"),
            require = 1, expect = 1)
    private void autofarm$authoritativeFoodSlot(InventoryMenu menu, int slot, int state,
                                              ItemStack stack, Operation<Void> original) {
        AutoFarmFabricClient.authoritativeFoodSlot(menu, slot, stack);
        original.call(menu, slot, state, stack);
    }
}
