package com.autofarm.fabric;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;

class FabricAutoFarmConfigTest {
    @TempDir Path directory;

    @Test void firstLaunchWritesOnlyFabricConfig() throws Exception {
        Path config = directory.resolve("config/autofarm-fabric-client.properties");
        assertEquals(FabricAutoFarmConfig.DEFAULT, FabricAutoFarmConfig.load(config, failWarning()));
        assertTrue(Files.readString(config).contains("attack_interval_seconds=10"));
        assertFalse(Files.exists(config.resolveSibling("autofarm-client.toml")));
    }

    @Test void acceptsBothRangeBoundaries() throws Exception {
        Path config = directory.resolve("config.properties");
        Files.writeString(config, "attack_interval_seconds=1\ncritical_food_level=1\n");
        assertEquals(new FabricAutoFarmConfig(1, 1), FabricAutoFarmConfig.load(config, failWarning()));
        Files.writeString(config, "attack_interval_seconds=600\ncritical_food_level=19\n");
        assertEquals(new FabricAutoFarmConfig(600, 19), FabricAutoFarmConfig.load(config, failWarning()));
    }

    @Test void invalidValuesFallBackIndividuallyAndPreserveUserFile() throws Exception {
        Path config = directory.resolve("config.properties");
        String input = "# user's settings\nattack_interval_seconds=601\ncritical_food_level=5\nunknown=keep\n";
        Files.writeString(config, input);
        var warnings = new ArrayList<String>();
        assertEquals(new FabricAutoFarmConfig(10, 5), FabricAutoFarmConfig.load(config, warnings::add));
        assertEquals(1, warnings.size());
        assertEquals(input, Files.readString(config));
    }

    @Test void malformedNumbersAndZeroFoodUseDefaults() throws Exception {
        Path config = directory.resolve("config.properties");
        Files.writeString(config, "attack_interval_seconds=oops\ncritical_food_level=0\n");
        var warnings = new ArrayList<String>();
        assertEquals(FabricAutoFarmConfig.DEFAULT, FabricAutoFarmConfig.load(config, warnings::add));
        assertEquals(2, warnings.size());
    }

    @Test void unreadablePathDoesNotCrashClient() {
        var warnings = new ArrayList<String>();
        assertEquals(FabricAutoFarmConfig.DEFAULT, FabricAutoFarmConfig.load(directory, warnings::add));
        assertEquals(1, warnings.size());
    }

    @Test void rejectsInvalidProgrammaticConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> new FabricAutoFarmConfig(0, 3));
        assertThrows(IllegalArgumentException.class, () -> new FabricAutoFarmConfig(10, 20));
    }

    private java.util.function.Consumer<String> failWarning() { return message -> fail(message); }
}
