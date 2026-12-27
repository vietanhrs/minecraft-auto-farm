package com.autofarm.fabric;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.Consumer;

/** Fabric-only config; never reads or rewrites the other loaders' TOML. */
public record FabricAutoFarmConfig(int attackIntervalSeconds, int criticalFoodLevel) {
    public static final FabricAutoFarmConfig DEFAULT = new FabricAutoFarmConfig(10, 3);

    public FabricAutoFarmConfig {
        if (attackIntervalSeconds < 1 || attackIntervalSeconds > 600
                || criticalFoodLevel < 1 || criticalFoodLevel > 19) {
            throw new IllegalArgumentException("AutoFarm configuration outside supported range");
        }
    }

    public static FabricAutoFarmConfig load(Path path, Consumer<String> warning) {
        Properties properties = new Properties();
        try {
            if (!Files.exists(path)) {
                Files.createDirectories(path.toAbsolutePath().getParent());
                properties.setProperty("attack_interval_seconds", "10");
                properties.setProperty("critical_food_level", "3");
                try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                    properties.store(writer, "AutoFarm Fabric client: interval 1..600 seconds; food 1..19. Restart to reload.");
                }
                return DEFAULT;
            }
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            return new FabricAutoFarmConfig(
                    value(properties, "attack_interval_seconds", 10, 1, 600, warning),
                    value(properties, "critical_food_level", 3, 1, 19, warning));
        } catch (IOException | IllegalArgumentException exception) {
            warning.accept("Could not read/write " + path + "; using defaults: " + exception.getMessage());
            return DEFAULT;
        }
    }

    private static int value(Properties properties, String key, int fallback, int min, int max,
                             Consumer<String> warning) {
        String raw = properties.getProperty(key);
        if (raw == null) return fallback;
        try {
            int parsed = Integer.parseInt(raw.trim());
            if (parsed >= min && parsed <= max) return parsed;
        } catch (NumberFormatException ignored) {
            // Invalid values do not prevent the client starting. Preserve the user's file.
        }
        warning.accept("Invalid " + key + "; expected " + min + ".." + max + ". Using " + fallback);
        return fallback;
    }
}
