package com.autofarm.fabric.smoke;

import com.autofarm.fabric.mixin.FishingHookAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.projectile.FishingHook;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;

/** Development-only startup probe. Never packaged in AutoFarm's release jar. */
public final class AutoFarmSmokeClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            require(java.util.Arrays.stream(client.getClass().getDeclaredMethods())
                    .anyMatch(method -> method.getName().contains("autofarm$keepOwnedFoodUse")), "food-use release wrapper mixin");
            require(java.util.Arrays.stream(net.minecraft.world.entity.LivingEntity.class.getDeclaredMethods())
                    .anyMatch(method -> method.getName().contains("autofarm$completedFoodUse")), "food completion wrapper mixin");
            require(java.util.Arrays.stream(net.minecraft.client.multiplayer.ClientPacketListener.class.getDeclaredMethods())
                    .anyMatch(method -> method.getName().contains("autofarm$authoritativeFoodSlot")), "food inventory packet wrapper mixin");
            require(FishingHookAccessor.class.isAssignableFrom(FishingHook.class), "FishingHook accessor mixin");
            var chat = ClientSendMessageEvents.ALLOW_CHAT.invoker();
            for (String command : new String[]{"!fish", "!fish on", "!fish off", "!attack",
                    "!attack on", "!attack off", "  !FISH ON  "}) {
                require(!chat.allowSendChatMessage(command), "local cancellation: " + command);
            }
            for (String command : new String[]{"hello", "!afk", "!safe"}) {
                require(chat.allowSendChatMessage(command), "normal chat passthrough: " + command);
            }
            require(Files.isRegularFile(FabricLoader.getInstance().getConfigDir()
                    .resolve("autofarm-fabric-client.properties")), "Fabric config initialization");
            require(client.level == null && client.getConnection() == null, "no world/server connection");
            LoggerFactory.getLogger("autofarm-smoke").info(
                    "AUTOFARM_SMOKE_PASS: client startup, bite, food-input, completion and inventory-packet mixins, real chat cancellation/passthrough, config; no server connection");
            client.stop();
        });
    }

    private static void require(boolean condition, String check) {
        if (!condition) throw new IllegalStateException("AUTOFARM_SMOKE_FAIL: " + check);
    }
}
