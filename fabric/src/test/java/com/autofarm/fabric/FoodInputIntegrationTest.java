package com.autofarm.fabric;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Checks the actual dependency/adapter bytecode without opening a world. */
class FoodInputIntegrationTest {
    @Test void vanillaProcessesHotbarSelectionBeforeItsSingleReleaseUseSite() throws IOException {
        var calls = calls("net/minecraft/client/Minecraft", "handleKeybinds");
        int selection = find(calls, "Inventory.setSelectedSlot");
        int release = find(calls, "MultiPlayerGameMode.releaseUsingItem");
        int start = find(calls, "Minecraft.startUseItem");
        assertTrue(selection >= 0 && selection < release && release < start, calls.toString());
        assertEquals(1, calls.stream().filter(x -> x.contains("MultiPlayerGameMode.releaseUsingItem")).count());
    }

    @Test void productionAdapterNeverWritesOrSynthesizesSharedKeyState() throws IOException {
        var calls = calls("com/autofarm/fabric/MinecraftGame", null);
        assertFalse(calls.stream().anyMatch(x -> x.contains("KeyMapping.setDown")
                || x.contains("KeyMapping.set(") || x.contains("KeyMapping.click")), calls.toString());
        var release = calls("com/autofarm/fabric/MinecraftGame", "releaseUse");
        assertTrue(find(release, "MinecraftGame.manualUse") < find(release, "MultiPlayerGameMode.releaseUsingItem"));
    }

    @Test void explicitFoodUseValidatesOwnershipAndEdibilityFirst() throws IOException {
        var calls = calls("com/autofarm/fabric/MinecraftGame", "useFood");
        int use = find(calls, "MinecraftGame.useItem");
        assertTrue(find(calls, "MinecraftGame.ownsEatingSelection") < use);
        assertTrue(find(calls, "MinecraftGame.isFood") < use);
    }

    @Test void ordinaryPacketAppliesNewStackOnlyAfterClientThreadGate() throws IOException {
        var calls = calls("net/minecraft/client/multiplayer/ClientPacketListener", "handleContainerSetSlot");
        assertTrue(find(calls, "PacketUtils.ensureRunningOnSameThread") < find(calls, "InventoryMenu.setItem"));
        assertTrue(find(calls, "ClientboundContainerSetSlotPacket.getItem") < find(calls, "InventoryMenu.setItem"));
        assertEquals(1, calls.stream().filter(x -> x.contains("InventoryMenu.setItem")).count());
        assertTrue(find(calls("net/minecraft/world/inventory/AbstractContainerMenu", "setItem"), "Slot.set") >= 0);
        assertTrue(find(calls("net/minecraft/world/inventory/Slot", "set"), "Container.setItem") >= 0);
    }

    @Test void ownedCompletionWrapsActualFinishAndPacketGuardPrecedesReplacement() throws IOException {
        var completion = calls("net/minecraft/world/entity/LivingEntity", "completeUsingItem");
        assertEquals(1, completion.stream().filter(x -> x.contains("ItemStack.finishUsingItem")).count());
        assertTrue(find(completion, "ItemStack.finishUsingItem") < find(completion, "stopUsingItem"));
        var wrapper = calls("com/autofarm/fabric/mixin/FoodConsumptionMixin", "autofarm$completedFoodUse");
        assertTrue(find(wrapper, "AutoFarmFabricClient.ownsConsumption") < find(wrapper, "Operation.call"));
        assertTrue(find(wrapper, "Operation.call") < find(wrapper, "AutoFarmFabricClient.completedConsumption"));
        var packet = calls("com/autofarm/fabric/mixin/FoodInventoryPacketMixin", "autofarm$authoritativeFoodSlot");
        assertTrue(find(packet, "AutoFarmFabricClient.authoritativeFoodSlot") < find(packet, "Operation.call"));
    }

    private static int find(List<String> calls, String fragment) {
        for (int i = 0; i < calls.size(); i++) if (calls.get(i).contains(fragment)) return i;
        fail("Missing call " + fragment + " in " + calls);
        return -1;
    }

    private static List<String> calls(String type, String method) throws IOException {
        var calls = new ArrayList<String>();
        try (var input = FoodInputIntegrationTest.class.getClassLoader().getResourceAsStream(type + ".class")) {
            assertNotNull(input, type);
            new ClassReader(input).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (method != null && !method.equals(name)) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                            calls.add(owner + "." + name + descriptor);
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return calls;
    }
}
