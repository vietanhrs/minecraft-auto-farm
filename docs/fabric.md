# Fabric 26.4.1 client support

## Supported profile

- Minecraft **26.4.1**, Java **25**
- Fabric Loader **0.20.1**
- Fabric API **0.170.1+26.4.1**
- AutoFarm Fabric jar, not a Forge/NeoForge jar

The jar declares exact Minecraft 26.4.1 compatibility and minimum tested Loader/API
versions. Newer loader/API releases are not a claim of tested compatibility. Keep
the above profile for reproducible results. Fabric is marked `environment: client`
and has only a client initializer. Nothing needs installing in the server's mods.

The target [minecraft-server repository](https://github.com/mrminht2000/minecraft-server)
was reviewed at `bda84072e21068d36d1aa74585316563fb5cd400`. Its configuration uses
Minecraft 26.4.1 / Java 25, with Fabric loader `LATEST` and an unpinned Fabric API
download. Those server dependencies can drift independently of the tested client
profile. Its Velocity/PicoLimbo/AFK routing does not require AutoFarm on the server.
Use only where server rules allow automation. No bypass of AFK/anti-cheat policies
is provided or implied.

## Build and install

Set `JAVA_HOME` to a Java 25 JDK and use the repository wrapper:

```sh
./gradlew :fabric:build
./gradlew :fabric:test
./gradlew :fabric:runClient
```

Copy `fabric/build/libs/autofarm-fabric-1.0.0.jar` and Fabric API
`0.170.1+26.4.1` to the **Minecraft 26.4.1 Fabric** client profile's `mods/`.
Do not copy a sources jar or mix loader variants. Java 27 as the Gradle runtime
is not the supported build setup for the pinned Gradle 9.3.1 wrapper.

The Fabric module uses the unobfuscated `net.fabricmc.fabric-loom` plugin and
ordinary `implementation` dependencies. Minecraft 26.1+ needs no Yarn/mappings
dependency. Loom 1.20.2 requires Gradle 9.9+, so Fabric owns a separate 9.9.4
wrapper. The root `:fabric:build`, `:fabric:test`, and `:fabric:runClient` tasks
launch this isolated build; direct commands also work: `cd fabric && ./gradlew build`.
The bridge delegates the named task; use Fabric's wrapper directly for extra
Fabric-specific flags such as `--offline`, `--rerun-tasks`, or `-PsmokeTest=true`.
The root wrapper remains 9.3.1 for Forge/NeoForge. Older Loom 1.15.5 was tested
but fails parsing Minecraft 26.4.1's `3-mojang` library version suffix. Do not
downgrade Loom or silently upgrade the existing loaders' build tools.
All Fabric sources/resources
live under `fabric/src/`; existing `src/common`, `src/forge`, `src/neoforge`, and
both loader build files are unchanged.

## Behavior and configuration

- Fishing starts enabled. Hold a fishing rod in the main hand; it casts, waits
  for the server-synchronized bite flag, reels, and waits 60 ticks to recast.
- Attack starts disabled. `!attack` enables sword selection and periodic attacks
  on the crosshair entity; it swings even with no target, like the existing mod.
- At/below the configured hunger threshold, edible hotbar food is selected and
  consumed until full or exhausted, then the previous hotbar slot is restored.
- `!fish`, `!fish on`, `!fish off`, `!attack`, `!attack on`, `!attack off` are
  intercepted by Fabric's cancellable **outgoing chat** event. Nothing is sent
  to the server for these messages. Matching is case-insensitive and trims
  whitespace; legacy `!fish...` / `!attack...` variants also remain local/toggle.
  Normal chat and server commands such as `!afk` and `!safe` pass unchanged.
- Toggles are session-only, not saved in the config. They survive reconnects;
  transient eating state, old hotbar slots, and cooldowns do not. Fishing starts
  enabled / attack disabled again on a fresh client launch.
- Fabric pauses automation while a screen is open, the game is paused, or the
  player is dead/spectating. It does not interrupt manual item use. Eating has
  priority over fishing. Its sword selector uses `ItemTags.SWORDS` and its food
  selector requires both FOOD and CONSUMABLE components (Fabric-only adapters).
- During auto-eating, changing the selected hotbar slot, replacing the owned
  food stack/changing its components, or holding the use binding manually cancels
  auto-attack. The user's selection/use is retained; use `!attack` to resume.
  Previous-slot restoration happens only while AutoFarm still owns the food
  selection. Ordinary authoritative post-consumption hotbar packets preserve
  ownership: an observed completed owned use grants exactly one same-item/component
  update at the expected decremented count (including empty). This supports repeated
  eating, depleted-slot refill, previous-slot restoration and attack resumption.
  Arbitrary equivalent replacements are not accepted: packets without a matching
  completion, unexpected counts/components, and nonempty returned containers (for
  example, a bowl) still cancel conservatively. This is not a general resync bypass.
- AutoFarm never sets or clears the shared use-key state. A client mixin validates
  the owned food at vanilla's release-existing-use call (after hotbar handling),
  suppressing that release only while the same food is still being consumed.
  It does not synthesize clicks or enter vanilla's start-use path. Every explicit
  automatic food use separately checks ownership and edible components.

`config/autofarm-fabric-client.properties` is generated on first launch:

```properties
attack_interval_seconds=10
critical_food_level=3
```

Restart to reload. Ranges/defaults match existing loaders: interval 1–600 seconds
(10 default), hunger 1–19 (3 default). Invalid values fall back individually and
log warnings. Existing TOML and custom/unknown properties are preserved.

## Verification boundaries

`AutoFarmControllerTest` runs the production Fabric controller against a fake
game adapter: command cancellation decisions, default/toggled states, timing,
eating/refill/exhaustion, reset/cleanup, fishing cast/bite/reel, and interaction
priority. `FabricAutoFarmConfigTest` checks first launch, ranges, invalid data,
and non-destructive persistence. These tests do not simulate Minecraft networking
or prove a multiplayer server permits automation. Compilation checks the real
Minecraft/Fabric API signatures; client launch is needed to validate mixin wiring.

An opt-in development smoke probe is available (requires a graphics-capable
display/compositor supported by Minecraft's bundled SDL):

```sh
cd fabric
./gradlew -PsmokeTest=true runSmokeClient
```

It checks actual Fabric outgoing-chat cancellation/passthrough, config creation,
and that the accessor mixin transformed `FishingHook`, then exits at client
startup without opening a world/server connection. Success is the log marker
`AUTOFARM_SMOKE_PASS`. The probe lives in `src/smoke`, is opt-in, and is not
packaged in release jars or enabled in normal `runClient`. To reuse a prepared
non-audio asset cache, append `-x downloadAssets`; missing audio is harmless for
this startup-only probe. This is not a fishing/combat gameplay test.
The startup probe passed on Linux with an isolated Xvfb display, explicitly
forced `SDL_VIDEO_DRIVER=x11`, and the existing Vulkan driver. Wait until the
virtual display is ready before launch and unset inherited `WAYLAND_DISPLAY`
to avoid accidentally using the desktop compositor. This verifies startup,
not software-only rendering or gameplay. Non-audio assets were sufficient.

Remaining manual gameplay checklist (use a local test world first):

- [ ] Launch the exact profile; confirm AutoFarm initialization and config file.
- [ ] Verify `!fish` / `!attack` never appear in server chat; ordinary chat does.
- [ ] Catch/recast multiple fish; turn fishing off while a hook is active.
- [ ] Attack a local test mob at the configured interval; confirm sword selection.
- [ ] Reduce hunger; eat multiple items; stop during eating; exhaust food; verify
      hotbar restoration and no stuck use key.
- [ ] Open menus, die/respawn, change dimensions, disconnect/reconnect; check that
      old inventory slots are not restored across a new world.
- [ ] Only with server-owner approval, verify lobby/AFK transitions and normal
      `!afk` / `!safe` behavior on the target server.

No live-server connection or deployment is part of the implementation verification.

## Authoritative dependency references

- [Minecraft release manifest](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json)
- [26.4.1 version metadata](https://piston-meta.mojang.com/v1/packages/2e78ccd27d8b41f8450ba452a9d47689ee544578/26.4.1.json)
- [Fabric Loader 0.20.1 POM](https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.pom)
- [Fabric API 0.170.1+26.4.1 POM](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.170.1+26.4.1/fabric-api-0.170.1+26.4.1.pom)
- [Loom 1.20.2 metadata](https://maven.fabricmc.net/net/fabricmc/fabric-loom/1.20.2/fabric-loom-1.20.2.module)
- [Fabric Loom plugin IDs](https://docs.fabricmc.net/develop/loom/#plugin-ids)
