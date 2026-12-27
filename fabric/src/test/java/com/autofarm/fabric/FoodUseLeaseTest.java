package com.autofarm.fabric;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FoodUseLeaseTest {
    private final FoodUseLease lease = new FoodUseLease();
    private final Object world = new Object();
    private final Object food = new Object();

    @Test void onlyAnExistingOwnedConsumptionCanBeKeptAlive() {
        lease.claim(world, 1, food);
        boolean valid = lease.validate(world, 1, food, true, false, false);
        assertTrue(lease.keepUsing(valid, true));
        assertFalse(lease.keepUsing(valid, false));
    }

    @Test void selectionChangeBeforeVanillaReleaseRevokesLeasePermanently() {
        lease.claim(world, 1, food);
        // Actual vanilla ordering is independently checked against MC bytecode.
        boolean valid = lease.validate(world, 7, new Object(), false, false, false);
        assertFalse(lease.keepUsing(valid, true));
        assertFalse(lease.validate(world, 1, food, true, false, false));
    }

    @Test void replacingStackWithIdenticalFoodStillRevokesOwnership() {
        lease.claim(world, 1, food);
        assertFalse(lease.validate(world, 1, new Object(), true, false, false));
    }

    @Test void mutatingItemComponentsRevokesOwnership() {
        lease.claim(world, 1, food);
        assertFalse(lease.validate(world, 1, food, false, false, false));
    }

    @Test void physicalTakeoverRevokesSyntheticContributionWithoutOwningTheKey() {
        lease.claim(world, 1, food);
        assertFalse(lease.validate(world, 1, food, true, false, true));
        lease.clear();
        assertFalse(lease.keepUsing(true, true));
    }

    @Test void consumedEmptyStackAllowsControllerToRefillButCannotMaintainUse() {
        lease.claim(world, 1, food);
        boolean valid = lease.validate(world, 1, new Object(), true, true, false);
        assertTrue(valid);
        assertFalse(lease.keepUsing(valid, false));
        Object nextFood = new Object();
        lease.claim(world, 2, nextFood);
        assertTrue(lease.validate(world, 2, nextFood, true, false, false));
    }

    @Test void completedUseAuthorizesExactlyOneExpectedCountPacket() {
        lease.claim(world, 1, food);
        lease.completedConsumption(64, 63);
        Object decoded = new Object();
        assertTrue(lease.authoritativeReplacement(decoded, 63, true));
        assertTrue(lease.validate(world, 1, decoded, true, false, false));
        assertFalse(lease.authoritativeReplacement(new Object(), 63, true));
    }

    @Test void aPacketWithoutCompletedUseCannotAdoptEquivalentFood() {
        lease.claim(world, 1, food);
        assertFalse(lease.authoritativeReplacement(new Object(), 64, true));
    }

    @Test void unexpectedCountAndComponentsCannotSpendConsumptionCredit() {
        for (int count : new int[]{0, 62, 64, 65}) {
            lease.claim(world, 1, food);
            lease.completedConsumption(64, 63);
            assertFalse(lease.authoritativeReplacement(new Object(), count, true));
        }
        lease.claim(world, 1, food);
        lease.completedConsumption(64, 63);
        assertFalse(lease.authoritativeReplacement(new Object(), 63, false));
    }

    @Test void nonConsumptionCountChangesDoNotGrantCredit() {
        for (int after : new int[]{0, 62, 64, 65}) {
            lease.claim(world, 1, food);
            lease.completedConsumption(64, after);
            assertFalse(lease.authoritativeReplacement(new Object(), after, true));
        }
    }

    @Test void manualSlotPhysicalOrWorldTakeoverCannotBeResurrectedByPacket() {
        for (int cause = 0; cause < 3; cause++) {
            lease.claim(world, 1, food);
            lease.completedConsumption(64, 63);
            assertFalse(lease.validate(cause == 2 ? new Object() : world,
                    cause == 0 ? 7 : 1, food, true, false, cause == 1));
            assertFalse(lease.authoritativeReplacement(new Object(), 63, true));
        }
    }

    @Test void latePacketCreditSurvivesSameSelectionContinuationButNotAnotherSlot() {
        lease.claim(world, 1, food);
        lease.completedConsumption(64, 63);
        lease.claim(world, 1, food);
        assertTrue(lease.authoritativeReplacement(new Object(), 63, true));
        lease.claim(world, 1, food);
        lease.completedConsumption(64, 63);
        lease.claim(world, 2, food);
        assertFalse(lease.authoritativeReplacement(new Object(), 63, true));
    }

    @Test void worldChangeAndExplicitCleanupInvalidateLease() {
        lease.claim(world, 1, food);
        assertFalse(lease.validate(new Object(), 1, food, true, false, false));
        lease.claim(world, 1, food);
        lease.clear();
        assertFalse(lease.validate(world, 1, food, true, false, false));
    }
}
