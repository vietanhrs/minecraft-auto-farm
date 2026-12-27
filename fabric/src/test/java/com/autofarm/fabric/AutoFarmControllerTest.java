package com.autofarm.fabric;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class AutoFarmControllerTest {
    private AutoFarmController controller;
    private FakeGame game;

    @BeforeEach void setup() {
        controller = new AutoFarmController(new FabricAutoFarmConfig(1, 3));
        game = new FakeGame();
    }

    @Test void defaultsMatchExistingLoaders() {
        assertFalse(controller.attackEnabled());
        assertTrue(controller.fishingEnabled());
        controller.tick(game);
        assertEquals(0, game.attacks);
    }

    @ParameterizedTest
    @ValueSource(strings = {"!afk", "!safe", "hello", "/help", "hello !fish", ""})
    void unrelatedMessagesReachServer(String message) {
        assertFalse(controller.interceptChat(message, game));
        assertFalse(controller.attackEnabled());
        assertTrue(controller.fishingEnabled());
    }

    @Test void chatNormalizesCaseAndWhitespaceAndExplicitStatesAreIdempotent() {
        assertTrue(controller.interceptChat("  !ATTACK ON  ", game));
        assertTrue(controller.attackEnabled());
        assertTrue(controller.interceptChat("!attack on", game));
        assertTrue(controller.attackEnabled());
        assertTrue(controller.interceptChat("!attack", game));
        assertFalse(controller.attackEnabled());
        assertTrue(controller.interceptChat("!fish off", game));
        assertFalse(controller.fishingEnabled());
        assertTrue(controller.interceptChat("!fish on", game));
        assertTrue(controller.fishingEnabled());
        assertTrue(controller.interceptChat("!fish", game));
        assertFalse(controller.fishingEnabled());
    }

    @Test void legacyPrefixedVariantsAreAlsoLocal() {
        assertTrue(controller.interceptChat("!attack invalid", game));
        assertTrue(controller.attackEnabled());
        assertTrue(controller.interceptChat("!fishwhatever", game));
        assertFalse(controller.fishingEnabled());
    }

    @Test void attackSelectsSwordAndRespectsTickInterval() {
        game.sword = 4;
        controller.interceptChat("!attack on", game);
        controller.tick(game);
        assertEquals(4, game.slot);
        assertEquals(1, game.attacks);
        ticks(20);
        assertEquals(1, game.attacks);
        controller.tick(game);
        assertEquals(2, game.attacks);
    }

    @Test void missingSwordStillSwingsLikeLegacyAndMissingFoodDoesNotBlock() {
        game.food = 2;
        game.slot = 2;
        controller.interceptChat("!attack on", game);
        controller.tick(game);
        assertEquals(1, game.attacks);
        assertEquals(2, game.slot);
    }

    @Test void criticalHungerEatsRepeatedlyThenRestoresSlot() {
        game.slot = 4;
        game.foodSlot = 1;
        game.food = 3;
        controller.interceptChat("!attack on", game);
        controller.tick(game);
        assertEquals(1, game.slot);
        assertEquals(0, game.attacks);
        controller.tick(game);
        assertEquals(1, game.uses);
        assertTrue(game.held);
        ticks(6);
        game.using = false;
        game.food = 10;
        controller.tick(game);
        assertEquals(2, game.uses);
        game.food = 20;
        controller.tick(game);
        assertFalse(game.held);
        assertEquals(4, game.slot);
        ticks(10);
        assertEquals(0, game.attacks);
        controller.tick(game);
        assertEquals(1, game.attacks);
    }

    @Test void exhaustedFoodRestoresPreviousSlotAndReleasesUse() {
        startEating();
        ticks(6);
        game.using = false;
        game.foodSlot = -1;
        controller.tick(game);
        assertFalse(game.held);
        assertEquals(4, game.slot);
    }

    @Test void eatingTimeoutReleasesUseAndRestoresSlot() {
        startEating();
        ticks(50);
        assertFalse(game.held);
        assertEquals(4, game.slot);
    }

    @Test void disablingAttackDuringEatingCleansUp() {
        startEating();
        controller.interceptChat("!attack off", game);
        assertFalse(game.held);
        assertEquals(4, game.slot);
        ticks(30);
        assertEquals(0, game.attacks);
    }

    @Test void fishingCastsWaitsForSyncedBiteReelsAndRecasts() {
        game.rod = true;
        controller.tick(game);
        assertEquals(1, game.uses);
        game.hook = true;
        game.bite = true;
        ticks(20);
        assertEquals(1, game.uses);
        controller.tick(game);
        assertEquals(2, game.uses);
        game.hook = false;
        game.bite = false;
        ticks(60);
        assertEquals(2, game.uses);
        controller.tick(game);
        assertEquals(3, game.uses);
    }

    @Test void fishingDoesNotReelWithoutBiteOrCastWithoutRod() {
        ticks(30);
        assertEquals(0, game.uses);
        game.rod = true;
        game.hook = true;
        ticks(30);
        assertEquals(0, game.uses);
    }

    @Test void disablingFishingPreventsActionsAndReenableResetsCooldown() {
        game.rod = true;
        controller.tick(game);
        controller.interceptChat("!fish off", game);
        ticks(100);
        assertEquals(1, game.uses);
        controller.interceptChat("!fish on", game);
        controller.tick(game);
        assertEquals(2, game.uses);
    }

    @Test void manualItemUseIsNotInterruptedByAutomation() {
        game.using = true;
        game.rod = true;
        controller.interceptChat("!attack on", game);
        ticks(30);
        assertEquals(0, game.attacks);
        assertEquals(0, game.uses);
    }

    @Test void eatingTakesPriorityOverFishing() {
        game.rod = true;
        startEating();
        assertEquals(1, game.uses);
        assertEquals(0, game.attacks);
    }

    @Test void screensPauseActionsAndStopSyntheticUse() {
        startEating();
        game.paused = true;
        ticks(30);
        assertFalse(game.held);
        assertEquals(4, game.slot);
        assertEquals(0, game.attacks);
        assertEquals(1, game.uses);
    }

    @Test void disconnectClearsStateWithoutRestoringStaleSlotAndPreservesToggles() {
        startEating();
        game.ready = false;
        controller.tick(game);
        assertFalse(game.held);
        assertEquals(1, game.slot);
        assertTrue(controller.attackEnabled());
        game.ready = true;
        game.food = 20;
        game.slot = 7;
        game.world = new Object();
        controller.tick(game);
        assertEquals(7, game.slot);
        assertEquals(1, game.attacks);
    }

    @Test void worldSwapDiscardsOldEatingSlotAndReleasesUse() {
        startEating();
        game.world = new Object();
        game.food = 20;
        game.slot = 6;
        controller.tick(game);
        assertFalse(game.held);
        assertEquals(6, game.slot);
        assertEquals(1, game.attacks);
    }

    @Test void disablingBeforeFirstTickInNewWorldDoesNotRestoreOldSlot() {
        startEating();
        game.world = new Object();
        game.slot = 6;
        controller.interceptChat("!attack off", game);
        assertFalse(game.held);
        assertEquals(6, game.slot);
    }

    @Test void manualSlotChangeBeforeInitialUseCancelsWithoutRestoringSelection() {
        game.food = 3; game.foodSlot = 1; game.slot = 4;
        controller.interceptChat("!attack on", game);
        controller.tick(game);
        game.slot = 7;
        controller.tick(game);
        controller.interceptChat("!attack off", game);
        assertEquals(0, game.uses);
        assertFalse(game.held);
        assertEquals(7, game.slot);
    }

    @Test void manualSlotChangeDuringEatingDisablesAttackAndKeepsUserSelection() {
        startEating();
        game.slot = 7;
        controller.tick(game);
        ticks(30);
        assertFalse(controller.attackEnabled());
        assertFalse(game.held);
        assertEquals(1, game.uses);
        assertEquals(7, game.slot);
    }

    @Test void replacementWithNonfoodBeforeInitialUseDoesNotUseIt() {
        game.food = 3; game.foodSlot = 1; game.slot = 4;
        controller.interceptChat("!attack on", game);
        controller.tick(game);
        game.foodSlot = -1;
        controller.tick(game);
        assertEquals(0, game.uses);
        assertEquals(1, game.slot);
        assertFalse(controller.attackEnabled());
    }

    @Test void replacingFoodWithAnotherStackCancelsEvenIfItIsEdible() {
        startEating();
        game.stack = new Object();
        controller.tick(game);
        assertFalse(controller.attackEnabled());
        assertEquals(1, game.slot);
        assertEquals(1, game.uses);
        assertFalse(game.held);
    }

    @Test void manualSelectionThenDisableBeforeTickDoesNotRestoreOldSlot() {
        startEating();
        game.slot = 7;
        controller.interceptChat("!attack off", game);
        assertEquals(7, game.slot);
        assertFalse(game.held);
    }

    @Test void menuAfterManualSelectionDoesNotRestoreOldSlot() {
        startEating();
        game.slot = 7; game.paused = true;
        controller.tick(game);
        assertEquals(7, game.slot);
        assertFalse(game.held);
    }

    @ParameterizedTest
    @ValueSource(strings = {"tick", "disable", "reset", "full"})
    void physicalUseTakeoverSurvivesEveryCleanupPath(String cleanup) {
        startEating();
        game.physicalUse = true;
        switch (cleanup) {
            case "disable" -> controller.interceptChat("!attack off", game);
            case "reset" -> controller.reset(game);
            case "full" -> { game.food = 20; controller.tick(game); }
            default -> controller.tick(game);
        }
        assertTrue(game.physicalUse);
        assertTrue(game.using);
        assertFalse(game.held);
        assertEquals(1, game.slot);
        assertEquals(1, game.uses);
    }

    @Test void physicalUseAlreadyHeldPreventsAutomaticFoodSelection() {
        game.food = 3; game.foodSlot = 1; game.slot = 4; game.physicalUse = true;
        controller.interceptChat("!attack on", game);
        controller.tick(game);
        assertEquals(4, game.slot);
        assertEquals(0, game.uses);
    }

    private void startEating() {
        game.food = 3; game.foodSlot = 1; game.slot = 4;
        controller.interceptChat("!attack on", game);
        controller.tick(game);
        controller.tick(game);
    }

    private void ticks(int count) { for (int tick = 0; tick < count; tick++) controller.tick(game); }

    private static final class FakeGame implements AutoFarmController.Game {
        boolean ready = true, paused, rod, hook, bite, using, held, physicalUse;
        Object world = new Object();
        Object stack = new Object();
        Object ownedStack;
        int ownedSlot = -1;
        int food = 20, slot, sword = -1, foodSlot = -1, attacks, uses;
        public boolean ready() { return ready; }
        public boolean paused() { return paused; }
        public Object worldIdentity() { return world; }
        public int foodLevel() { return food; }
        public int selectedSlot() { return slot; }
        public void selectSlot(int value) { slot = value; }
        public int findSwordSlot() { return sword; }
        public int findFoodSlot() { return foodSlot; }
        public boolean holdingRod() { return rod; }
        public boolean hasHook() { return hook; }
        public boolean biting() { return bite; }
        public boolean usingItem() { return using; }
        public boolean manualUse() { return physicalUse; }
        public void useItem() { uses++; if (held) using = true; }
        public void beginEating() { held = true; ownedSlot = slot; ownedStack = stack; }
        public boolean ownsEatingSelection() {
            return held && slot == ownedSlot && stack == ownedStack && !physicalUse
                    && (foodSlot == slot || (uses > 0 && !using && foodSlot == -1));
        }
        public boolean useFood() {
            if (!ownsEatingSelection() || foodSlot != slot) return false;
            useItem();
            return true;
        }
        public void releaseUse() { if (held && !physicalUse) using = false; held = false; }
        public void attackAndSwing() { attacks++; }
        public void notifyUser(String message) { }
    }
}
