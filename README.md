# AutoFarm

A client-side Minecraft mod that automates sword combat, eating, and fishing.
Forge and NeoForge support Minecraft **26.2**; the separate Fabric target supports **26.4.1**.

## Features

### Auto Fishing
- Automatically casts the fishing rod, detects bites, reels in the catch, and re-casts
- **Enabled by default** — just hold a fishing rod in your main hand
- Toggle with `!fish` in chat

### Auto Attack
- Automatically selects a sword from the hotbar and attacks the entity in your crosshair
- Manages food: if hunger drops to a critical level, eats food from the hotbar before resuming attacks
- Toggle with `!attack` in chat
- On Fabric, manual food-slot/stack changes or a held use binding during eating
  cancel auto-attack without restoring over your selection; use `!attack` to resume.

## Chat Commands

| Command | Description |
|---|---|
| `!fish` | Toggle auto-fishing on/off |
| `!fish on` / `!fish off` | Explicitly enable/disable auto-fishing |
| `!attack` | Toggle auto-attack on/off |
| `!attack on` / `!attack off` | Explicitly enable/disable auto-attack |

Commands are intercepted client-side and never sent to the server.

## Requirements and installation

Use **one** matching loader/artifact in your client instance, not all three:

| Client Minecraft | Loader tested/pinned for build | Additional dependency | Artifact |
|---|---|---|---|
| 26.2 | Forge 65.0.0 | None | `forge/build/libs/autofarm-forge-1.0.0.jar` |
| 26.2 | NeoForge 26.2.0.6-beta | None | `neoforge/build/libs/autofarm-neoforge-1.0.0.jar` |
| 26.4.1 | Fabric Loader 0.20.1 | Fabric API 0.170.1+26.4.1 | `fabric/build/libs/autofarm-fabric-1.0.0.jar` |

All targets require **Java 25**. Install the appropriate loader profile, then copy
the matching AutoFarm jar into that profile's `mods/`. Fabric also needs the
matching Fabric API jar in `mods/`. Do not install the `-sources.jar`.
AutoFarm is a **client mod**, not a server deployment. See [Fabric compatibility
and verification](docs/fabric.md) before using it on a multiplayer server.

## Building

```bash
./gradlew build
```

Build one loader:

```bash
./gradlew :forge:build
./gradlew :neoforge:build
./gradlew :fabric:build
```

Run in development:

```bash
./gradlew :forge:runClient
./gradlew :neoforge:runClient
./gradlew :fabric:runClient
```

## Configuration

On first launch Forge/NeoForge generate `config/autofarm-client.toml`. Fabric
generates **`config/autofarm-fabric-client.properties`** instead; restart the
Fabric client after editing it. Existing TOML files are never modified by Fabric.

| Key | Default | Description |
|---|---|---|
| `attack_interval_seconds` | `10` | Seconds between each auto-attack swing |
| `critical_food_level` | `3` | Food level at or below which the player eats before attacking |

Valid ranges: `attack_interval_seconds` 1–600; `critical_food_level` 1–19.
Fabric falls back to defaults for invalid values and logs a warning without
rewriting existing user configuration.

Fabric behavior tests: `./gradlew :fabric:test`. Reports: `fabric/build/reports/tests/test/index.html`.
