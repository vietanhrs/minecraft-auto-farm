package com.autofarm.fabric.mixin;

import com.autofarm.fabric.AutoFarmFabricClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class MinecraftFoodUseMixin {
    // 26.4.1 processes hotbar input BEFORE this release call. Validate here, not
    // only at END_CLIENT_TICK. No key state or startUseItem path is modified.
    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;releaseUsingItem(Lnet/minecraft/world/entity/player/Player;)V"),
            require = 1, expect = 1)
    private void autofarm$keepOwnedFoodUse(MultiPlayerGameMode gameMode, Player player, Operation<Void> original) {
        if (!AutoFarmFabricClient.keepUsingOwnedFood()) original.call(gameMode, player);
    }
}
