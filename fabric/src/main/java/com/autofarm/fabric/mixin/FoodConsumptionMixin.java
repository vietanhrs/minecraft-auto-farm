package com.autofarm.fabric.mixin;

import com.autofarm.fabric.AutoFarmFabricClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Observe actual completed use, not merely a smaller/equal-looking inventory stack. */
@Mixin(LivingEntity.class)
abstract class FoodConsumptionMixin {
    @WrapOperation(method = "completeUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"),
            require = 1, expect = 1)
    private ItemStack autofarm$completedFoodUse(ItemStack stack, Level level, LivingEntity entity,
                                               Operation<ItemStack> original) {
        boolean owned = AutoFarmFabricClient.ownsConsumption(entity, stack);
        int before = stack.getCount();
        ItemStack result = original.call(stack, level, entity);
        if (owned) AutoFarmFabricClient.completedConsumption(entity, stack, before, result);
        return result;
    }
}
