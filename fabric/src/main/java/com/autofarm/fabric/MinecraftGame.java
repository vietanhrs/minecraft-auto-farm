package com.autofarm.fabric;

import com.autofarm.fabric.mixin.FishingHookAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;

/** Minecraft 26.4.1 client adapter; no dependency on Forge/NeoForge source sets. */
final class MinecraftGame implements AutoFarmController.Game {
    private final Minecraft client;
    private final FoodUseLease foodLease = new FoodUseLease();
    private LocalPlayer useOwner;
    private ItemStack ownedFood;
    private ItemStack foodSnapshot;
    private ItemStack useStack;
    private LocalPlayer lastPlayer;
    private ClientLevel lastLevel;
    private Object worldIdentity;

    MinecraftGame(Minecraft client) { this.client = client; }

    @Override public boolean ready() {
        return client.player != null && client.level != null && client.gameMode != null
                && client.player.isAlive() && !client.player.isSpectator();
    }
    @Override public boolean paused() { return client.isPaused() || client.gui.screen() != null; }
    @Override public Object worldIdentity() {
        if (client.level != lastLevel || client.player != lastPlayer) {
            lastLevel = client.level;
            lastPlayer = client.player;
            worldIdentity = new Object();
        }
        return worldIdentity;
    }
    @Override public int foodLevel() { return client.player.getFoodData().getFoodLevel(); }
    @Override public int selectedSlot() { return client.player.getInventory().getSelectedSlot(); }
    @Override public void selectSlot(int slot) { client.player.getInventory().setSelectedSlot(slot); }

    @Override public int findSwordSlot() {
        for (int slot = 0; slot < 9; slot++) {
            if (client.player.getInventory().getItem(slot).is(ItemTags.SWORDS)) return slot;
        }
        return -1;
    }

    @Override public int findFoodSlot() {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = client.player.getInventory().getItem(slot);
            var food = stack.get(DataComponents.FOOD);
            if (!stack.isEmpty() && food != null && food.nutrition() > 0
                    && stack.has(DataComponents.CONSUMABLE)) return slot;
        }
        return -1;
    }

    @Override public boolean holdingRod() {
        return client.player.getMainHandItem().getItem() instanceof FishingRodItem;
    }
    @Override public boolean hasHook() { return client.player.fishing != null; }
    @Override public boolean biting() {
        return ((FishingHookAccessor) client.player.fishing).autofarm$isBiting();
    }
    @Override public boolean usingItem() { return client.player.isUsingItem(); }
    @Override public boolean manualUse() { return client.options.keyUse.isDown(); }
    @Override public void useItem() { client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND); }

    @Override public void beginEating() {
        useOwner = client.player;
        ownedFood = client.player.getMainHandItem();
        foodSnapshot = ownedFood.copy();
        foodLease.claim(worldIdentity(), selectedSlot(), ownedFood);
    }

    @Override public boolean ownsEatingSelection() {
        if (!ready() || client.player != useOwner || ownedFood == null) {
            foodLease.clear();
            return false;
        }
        ItemStack current = client.player.getMainHandItem();
        // Vanilla may replace the last consumed, now-empty stack with EMPTY.
        boolean consumedEmpty = ownedFood.isEmpty() && current.isEmpty();
        boolean expected = consumedEmpty || (isFood(current)
                && ItemStack.isSameItemSameComponents(foodSnapshot, current)
                && current.getCount() <= foodSnapshot.getCount());
        return foodLease.validate(worldIdentity(), selectedSlot(), current, expected, consumedEmpty, manualUse());
    }

    @Override public boolean useFood() {
        // No deferred unchecked use of whichever item happens to be selected.
        if (!ownsEatingSelection() || !isFood(client.player.getMainHandItem())) return false;
        useItem();
        useStack = client.player.getUseItem();
        return true;
    }

    boolean keepUsingOwnedFood() {
        return foodLease.keepUsing(ownsEatingSelection() && !paused(), usingOwnedFood());
    }

    private boolean usingOwnedFood() {
        return client.player != null && client.player == useOwner && ownedFood != null
                && client.player.isUsingItem() && client.player.getUsedItemHand() == InteractionHand.MAIN_HAND
                && (client.player.getUseItem() == ownedFood || client.player.getUseItem() == useStack)
                && isFood(client.player.getUseItem());
    }

    boolean ownsConsumption(LivingEntity entity, ItemStack stack) {
        return entity == useOwner && ownsEatingSelection() && usingOwnedFood()
                && stack == ownedFood && !paused();
    }

    void completedConsumption(LivingEntity entity, ItemStack stack, int before, ItemStack result) {
        if (entity != useOwner || !ownsEatingSelection() || paused()) return;
        // Returned containers or changed components are not routine count synchronization.
        boolean expected = result.isEmpty() || (isFood(result)
                && ItemStack.isSameItemSameComponents(foodSnapshot, result));
        if (stack == ownedFood && expected) foodLease.completedConsumption(before, result.getCount());
    }

    void authoritativeFoodSlot(InventoryMenu menu, int slot, ItemStack replacement) {
        if (!ready() || menu != client.player.inventoryMenu || !InventoryMenu.isHotbarSlot(slot)
                || menu.getSlot(slot).getContainerSlot() != selectedSlot()) return;
        // Called BEFORE vanilla replaces the inventory entry; validate the old reference first.
        if (!ownsEatingSelection() || paused()) return;
        boolean expected = replacement.isEmpty() || (isFood(replacement)
                && ItemStack.isSameItemSameComponents(foodSnapshot, replacement));
        if (foodLease.authoritativeReplacement(replacement, replacement.getCount(), expected)) {
            ownedFood = replacement;
        }
    }

    private static boolean isFood(ItemStack stack) {
        var food = stack.get(DataComponents.FOOD);
        return !stack.isEmpty() && food != null && food.nutrition() > 0 && stack.has(DataComponents.CONSUMABLE);
    }

    @Override public void releaseUse() {
        // Physical takeover retains both the key mapping and the ongoing manual use.
        if (!manualUse() && usingOwnedFood() && client.gameMode != null) {
            client.gameMode.releaseUsingItem(client.player);
        }
        foodLease.clear();
        useOwner = null;
        ownedFood = foodSnapshot = useStack = null;
    }
    @Override public void attackAndSwing() {
        if (client.crosshairPickEntity != null) client.gameMode.attack(client.player, client.crosshairPickEntity);
        client.player.swing(InteractionHand.MAIN_HAND, client.player.getMainHandItem().getAttackAnimation(), false);
        // 26.4.1 separates the visual swing from its normal server notification.
        client.player.connection.send(ServerboundPunchPacket.INSTANCE);
    }
    @Override public void notifyUser(String message) {
        if (client.player != null) client.player.sendSystemMessage(Component.literal("[AutoFarm] " + message));
    }
}
