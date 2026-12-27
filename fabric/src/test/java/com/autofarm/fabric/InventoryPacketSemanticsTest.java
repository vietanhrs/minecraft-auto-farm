package com.autofarm.fabric;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Actual 26.4.1 packet/Slot/Inventory semantics without creating a world or network. */
class InventoryPacketSemanticsTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // 26.4.1 normally binds these during data loading; this no-world fixture
        // supplies minimal components explicitly, without loading a server/world.
        var components = net.minecraft.core.component.DataComponentMap.builder()
                .set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 64)
                .set(net.minecraft.core.component.DataComponents.FOOD,
                        new net.minecraft.world.food.FoodProperties(4, 2.4f, false))
                .set(net.minecraft.core.component.DataComponents.CONSUMABLE,
                        new net.minecraft.world.item.component.Consumable(1.6f,
                                net.minecraft.world.item.ItemUseAnimation.EAT,
                                java.util.Optional.empty(), false, java.util.List.of()))
                .build();
        Items.APPLE.builtInRegistryHolder().bindComponents(components);
        Items.STONE.builtInRegistryHolder().bindComponents(net.minecraft.core.component.DataComponentMap.EMPTY);
    }

    @Test void ordinaryPacketCopiesAndReplacesRatherThanMutatingOldFoodReference() {
        var inventory = new Inventory(null, new EntityEquipment());
        var slot = new Slot(inventory, 1, 0, 0, Slot.Section.HOTBAR);
        var old = new ItemStack(Items.APPLE, 64);
        slot.set(old);
        var lease = new FoodUseLease();
        Object world = new Object();
        lease.claim(world, 1, old);
        old.shrink(1); // Completed vanilla food use; observed by the completion wrapper.
        lease.completedConsumption(64, old.getCount());
        var packet = new ClientboundContainerSetSlotPacket(0, 1, 37, old);
        ItemStack decoded = packet.getItem();
        assertNotSame(old, decoded, "packet constructor copies the stack");
        assertTrue(ItemStack.isSameItemSameComponents(old, decoded));
        assertTrue(lease.validate(world, 1, slot.getItem(), true, false, false));
        assertTrue(lease.authoritativeReplacement(decoded, decoded.getCount(),
                ItemStack.isSameItemSameComponents(old, decoded)));
        slot.set(decoded); // InventoryMenu.setItem -> Slot.set -> Inventory.setItem.
        assertSame(decoded, inventory.getItem(1));
        assertNotSame(old, inventory.getItem(1));
        assertTrue(lease.validate(world, 1, inventory.getItem(1), true, false, false));
    }

    @Test void lastItemEmptyPacketCanRebindButNonfoodPacketCannot() {
        var inventory = new Inventory(null, new EntityEquipment());
        var slot = new Slot(inventory, 1, 0, 0, Slot.Section.HOTBAR);
        var old = new ItemStack(Items.APPLE, 1);
        slot.set(old);
        var lease = new FoodUseLease();
        Object world = new Object();
        lease.claim(world, 1, old);
        old.shrink(1);
        lease.completedConsumption(1, 0);
        var packet = new ClientboundContainerSetSlotPacket(0, 2, 37, ItemStack.EMPTY);
        assertTrue(lease.authoritativeReplacement(packet.getItem(), 0, true));
        slot.set(packet.getItem());
        assertTrue(lease.validate(world, 1, slot.getItem(), true, true, false));
        lease.claim(world, 1, old);
        lease.completedConsumption(2, 1);
        var nonfood = new ClientboundContainerSetSlotPacket(0, 3, 37, new ItemStack(Items.STONE));
        assertFalse(lease.authoritativeReplacement(nonfood.getItem(), 1, false));
    }
}
