package com.autofarm.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AutoFarmFabricClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("autofarm");
    private static MinecraftGame inputGame;

    /** Called only at vanilla's release-existing-use site, never its start-use path. */
    public static boolean keepUsingOwnedFood() {
        return inputGame != null && inputGame.keepUsingOwnedFood();
    }

    public static boolean ownsConsumption(net.minecraft.world.entity.LivingEntity entity,
                                          net.minecraft.world.item.ItemStack stack) {
        return inputGame != null && inputGame.ownsConsumption(entity, stack);
    }

    public static void completedConsumption(net.minecraft.world.entity.LivingEntity entity,
                                           net.minecraft.world.item.ItemStack stack, int before,
                                           net.minecraft.world.item.ItemStack result) {
        if (inputGame != null) inputGame.completedConsumption(entity, stack, before, result);
    }

    public static void authoritativeFoodSlot(net.minecraft.world.inventory.InventoryMenu menu,
                                             int slot, net.minecraft.world.item.ItemStack stack) {
        if (inputGame != null) inputGame.authoritativeFoodSlot(menu, slot, stack);
    }

    @Override public void onInitializeClient() {
        var config = FabricAutoFarmConfig.load(
                FabricLoader.getInstance().getConfigDir().resolve("autofarm-fabric-client.properties"), LOGGER::warn);
        var controller = new AutoFarmController(config);
        var game = new MinecraftGame(Minecraft.getInstance());
        inputGame = game;
        ClientTickEvents.END_CLIENT_TICK.register(client -> controller.tick(game));
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> !controller.interceptChat(message, game));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> controller.reset(game));
        LOGGER.info("AutoFarm Fabric initialized (Minecraft 26.4.1); fishing enabled, attack disabled");
    }
}
