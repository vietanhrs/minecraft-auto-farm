package com.autofarm.fabric;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Production controller + lease, with packet delivery at the vanilla setItem boundary. */
class ConsumptionSyncTest {
    static final class Game implements AutoFarmController.Game {
        final Object world = new Object();
        final FoodUseLease lease = new FoodUseLease();
        final Object[] stacks = {new Object(), new Object()};
        final int[] counts = {2, 2};
        int slot = 4, hunger = 3, uses, attacks;
        boolean using, manual;
        public boolean ready() { return true; }
        public boolean paused() { return false; }
        public Object worldIdentity() { return world; }
        public int foodLevel() { return hunger; }
        public int selectedSlot() { return slot; }
        public void selectSlot(int value) { slot = value; }
        public int findSwordSlot() { return 4; }
        public int findFoodSlot() { return counts[0] > 0 ? 0 : counts[1] > 0 ? 1 : -1; }
        public boolean holdingRod() { return false; }
        public boolean hasHook() { return false; }
        public boolean biting() { return false; }
        public boolean usingItem() { return using; }
        public boolean manualUse() { return manual; }
        public void useItem() { uses++; using = true; }
        public void beginEating() { lease.claim(world, slot, stacks[slot]); }
        public boolean ownsEatingSelection() {
            return lease.validate(world, slot, slot < 2 ? stacks[slot] : null, slot < 2, false, manual);
        }
        public boolean useFood() {
            if (!ownsEatingSelection() || counts[slot] <= 0) return false;
            useItem(); return true;
        }
        public void releaseUse() { using = false; lease.clear(); }
        public void attackAndSwing() { attacks++; }
        public void notifyUser(String message) { }
        void completeAndReceivePacket() {
            assertTrue(using);
            assertTrue(ownsEatingSelection());
            int before = counts[slot]--;
            using = false;
            hunger = Math.min(20, hunger + 5);
            lease.completedConsumption(before, counts[slot]);
            Object decoded = new Object();
            assertTrue(ownsEatingSelection());
            lease.authoritativeReplacement(decoded, counts[slot], true);
            stacks[slot] = decoded;
        }
    }

    @Test void routinePacketsPermitRepeatedEatingRefillRestoreAndAttackResume() {
        Game game = new Game();
        var controller = new AutoFarmController(FabricAutoFarmConfig.DEFAULT);
        controller.interceptChat("!attack on", game);
        controller.tick(game);
        controller.tick(game);
        for (int item = 0; item < 4; item++) {
            game.completeAndReceivePacket();
            for (int tick = 0; tick < 7; tick++) controller.tick(game);
            assertTrue(controller.attackEnabled(), "routine consumption must not cancel attack");
        }
        assertEquals(4, game.uses);
        assertEquals(4, game.slot, "restore pre-food selection at full hunger");
        for (int tick = 0; tick < 20; tick++) controller.tick(game);
        assertTrue(game.attacks > 0, "resume attacks without a second command");
    }

    @Test void equivalentManualReplacementWithoutPacketProvenanceStillCancels() {
        Game game = new Game();
        var controller = new AutoFarmController(FabricAutoFarmConfig.DEFAULT);
        controller.interceptChat("!attack on", game);
        controller.tick(game); controller.tick(game);
        game.lease.completedConsumption(2, 1);
        game.stacks[0] = new Object();
        controller.tick(game);
        assertFalse(controller.attackEnabled());
        assertEquals(1, game.uses);
        assertEquals(0, game.slot);
    }
}
