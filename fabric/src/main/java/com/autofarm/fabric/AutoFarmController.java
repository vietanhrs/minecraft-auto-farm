package com.autofarm.fabric;

import java.util.Locale;

/** Pure state machine: Minecraft-dependent operations live in MinecraftGame. */
public final class AutoFarmController {
    public interface Game {
        boolean ready();
        boolean paused();
        Object worldIdentity();
        int foodLevel();
        int selectedSlot();
        void selectSlot(int slot);
        int findSwordSlot();
        int findFoodSlot();
        boolean holdingRod();
        boolean hasHook();
        boolean biting();
        boolean usingItem();
        boolean manualUse();
        void useItem();
        void beginEating();
        boolean ownsEatingSelection();
        boolean useFood();
        void releaseUse();
        void attackAndSwing();
        void notifyUser(String message);
    }

    private final FabricAutoFarmConfig config;
    private boolean attackEnabled;
    private boolean fishingEnabled = true;
    private Object world;
    private int attackCooldown;
    private int fishCooldown;
    private int preFoodSlot = -1;
    private int eatTimeout;
    private boolean eating;
    private boolean eatStarted;

    public AutoFarmController(FabricAutoFarmConfig config) { this.config = config; }

    /** true means cancel this message before Fabric sends it to the server. */
    public boolean interceptChat(String message, Game game) {
        String command = message.trim().toLowerCase(Locale.ROOT);
        // Match legacy prefix behavior; unknown !fish... / !attack... variants toggle.
        if (command.startsWith("!attack")) {
            attackEnabled = enabled(command, "!attack", attackEnabled);
            if (!attackEnabled) {
                finishEating(game);
                attackCooldown = 0;
            }
            game.notifyUser("Auto-attack " + (attackEnabled ? "ENABLED" : "DISABLED"));
            return true;
        }
        if (command.startsWith("!fish")) {
            fishingEnabled = enabled(command, "!fish", fishingEnabled);
            fishCooldown = 0;
            game.notifyUser("Auto-fishing " + (fishingEnabled ? "ENABLED" : "DISABLED"));
            return true;
        }
        return false;
    }

    private static boolean enabled(String command, String name, boolean current) {
        if (command.equals(name + " on")) return true;
        if (command.equals(name + " off")) return false;
        return !current;
    }

    public void tick(Game game) {
        if (!game.ready()) { reset(game); return; }
        if (world != game.worldIdentity()) {
            reset(game);
            world = game.worldIdentity();
        }
        if (eating && !game.ownsEatingSelection()) {
            cancelEating(game);
            return;
        }
        if (game.paused()) {
            if (eating) finishEating(game);
            return;
        }
        if (game.manualUse()) return;
        if (attackEnabled) {
            if (eating) tickEating(game);
            else tickAttack(game);
        }
        // Eating and fishing must not issue competing use-item actions.
        if (fishingEnabled && !eating && !game.usingItem()) tickFishing(game);
    }

    /** Disconnect/world swaps discard slots and timers, but preserve explicit toggles. */
    public void reset(Game game) {
        game.releaseUse();
        world = null;
        attackCooldown = fishCooldown = eatTimeout = 0;
        preFoodSlot = -1;
        eating = eatStarted = false;
    }

    private void tickAttack(Game game) {
        if (game.usingItem()) return;
        if (game.foodLevel() <= config.criticalFoodLevel()) {
            int food = game.findFoodSlot();
            if (food >= 0) {
                preFoodSlot = game.selectedSlot();
                game.selectSlot(food);
                game.beginEating();
                eating = true;
                eatStarted = false;
                eatTimeout = 50;
                game.notifyUser("Food low (" + game.foodLevel() + "). Eating...");
                return;
            }
        }
        int sword = game.findSwordSlot();
        if (sword >= 0 && sword != game.selectedSlot()) game.selectSlot(sword);
        if (attackCooldown > 0) { attackCooldown--; return; }
        attackCooldown = config.attackIntervalSeconds() * 20;
        game.attackAndSwing();
    }

    private void tickEating(Game game) {
        if (eatTimeout <= 0 || game.foodLevel() >= 20) { finishEating(game); return; }
        eatTimeout--;
        if (!eatStarted) {
            if (!game.useFood()) { cancelEating(game); return; }
            eatStarted = true;
        } else if (!game.usingItem() && eatTimeout < 45) {
            int food = game.findFoodSlot();
            if (food < 0) { finishEating(game); return; }
            game.selectSlot(food);
            game.beginEating();
            if (!game.useFood()) { cancelEating(game); return; }
            eatTimeout = 50;
        }
    }

    private void finishEating(Game game) {
        boolean restore = eating && game.ready() && world == game.worldIdentity()
                && preFoodSlot >= 0 && game.ownsEatingSelection();
        game.releaseUse();
        if (restore) game.selectSlot(preFoodSlot);
        eating = eatStarted = false;
        eatTimeout = 0;
        preFoodSlot = -1;
        attackCooldown = 10;
    }

    private void cancelEating(Game game) {
        preFoodSlot = -1;
        finishEating(game);
        // Do not immediately reselect food/a sword over the user's intervention.
        attackEnabled = false;
        game.notifyUser("Auto-attack DISABLED: food selection/input changed. Use !attack to resume.");
    }

    private void tickFishing(Game game) {
        if (fishCooldown > 0) { fishCooldown--; return; }
        if (!game.holdingRod()) return;
        if (!game.hasHook()) { game.useItem(); fishCooldown = 20; }
        else if (game.biting()) { game.useItem(); fishCooldown = 60; }
    }

    public boolean attackEnabled() { return attackEnabled; }
    public boolean fishingEnabled() { return fishingEnabled; }
}
