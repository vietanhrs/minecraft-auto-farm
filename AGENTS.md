# Repository development notes

- Preserve the existing Forge and NeoForge implementations unless explicitly
  tasked to change them: both consume `src/common` and target Minecraft 26.2.
- Fabric targets Minecraft 26.4.1 and owns `fabric/src/`. Do not add Fabric-only
  imports to common sources or globally bump `minecraft_version`. Use the
  independent `fabric_*` properties.
- Build with Java 25 and the checked-in wrappers. Root Gradle 9.3.1 invokes
  Fabric's isolated Gradle 9.9.4 via `fabric/bridge.gradle`; do not apply modern
  Loom to the root or upgrade the existing loader plugins as a side effect.
  CI builds each loader separately;
  root `build` builds all three. No server code/deployment belongs in this repo.
- The Fabric controller is pure Java and unit tested. Keep Minecraft calls in
  its adapter. Local `!fish...`/`!attack...` chat must cancel before sending; other
  messages, notably `!afk`/`!safe`, must pass unchanged.
- On disconnect/world swaps, release synthetic input and drop old slot/timer
  state. Never carry an inventory slot restoration into a different world.
- Food selection ownership must be checked before explicit use and at vanilla's
  release-use call after hotbar handling. Never mutate the shared KeyMapping to
  hold food use; manual selection/stack/use takeover must retain user input and
  disable auto-attack until an explicit resume. Preserve the input-order tests.
- Routine authoritative consumption updates replace ItemStack objects. Rebind only
  at the client-thread inventory-packet application boundary, with a one-use credit
  from actual owned consumption and exact expected count/item/components. Keep
  controller/lease and actual-packet regressions for repeated eating/refill/resume.
- Config migrations must preserve other loaders' TOML and existing user edits.
- Validate with `./gradlew :fabric:build :neoforge:build :forge:build`,
  `git diff --check`, and the manual checklist in `docs/fabric.md` as appropriate.
  Do not claim live gameplay compatibility from unit tests alone.
