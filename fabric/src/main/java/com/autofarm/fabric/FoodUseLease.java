package com.autofarm.fabric;

/** A revocable selection lease; never writes a shared/physical key state. */
final class FoodUseLease {
    private Object world;
    private Object stack;
    private int slot;
    private boolean active;
    private int expectedPacketCount = -1;

    void claim(Object world, int slot, Object stack) {
        // Keep a late completion packet credit when continuing the same selection.
        if (!active || this.world != world || this.slot != slot || this.stack != stack) {
            expectedPacketCount = -1;
        }
        this.world = world;
        this.slot = slot;
        this.stack = stack;
        active = true;
    }

    boolean validate(Object world, int slot, Object stack, boolean expectedContents,
                     boolean consumedEmpty, boolean manualUse) {
        if (active && (this.world != world || this.slot != slot || manualUse
                || !expectedContents || (this.stack != stack && !consumedEmpty))) {
            active = false;
        }
        return active;
    }

    /** Called only after vanilla finishes an existing, validated owned food use. */
    void completedConsumption(int before, int after) {
        expectedPacketCount = active && before > 0 && after == before - 1 ? after : -1;
    }

    boolean authoritativeReplacement(Object replacement, int count, boolean expectedContents) {
        boolean accept = active && expectedPacketCount >= 0
                && count == expectedPacketCount && expectedContents;
        expectedPacketCount = -1; // A completion grants one update, not an identity exemption.
        if (accept) stack = replacement;
        else active = false;
        return accept;
    }

    boolean keepUsing(boolean validSelection, boolean usingOwnedFood) {
        // Only maintain an existing consumption. Never cause vanilla startUseItem.
        return active && validSelection && usingOwnedFood;
    }

    void clear() {
        active = false;
        world = stack = null;
        expectedPacketCount = -1;
    }
}
