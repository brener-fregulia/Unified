# Unified (Unified Client)

The client of [Project Unified](../README.md): quality-of-life features,
client optimizations and one settings workspace, in **one mod and one JAR**
(R1, 2026-12-08). It is client-side only; an optional
[server companion](../docs/architecture/unified-server-companion.md) adds
exact Trial Spawner cooldowns to Target Info, and the client never needs it.

| Item | Value |
| --- | --- |
| Mod id / display name | `unified_client` / **Unified** |
| Artifact | `dist/unified-client-<version>.jar` on 26.x, one JAR per loader on 1.21.x (`./gradlew collectJars`, with `-Punified.mc=<version>` for another target than 26.3) |
| Version | [`client/gradle.properties`](gradle.properties) (Q-R4: one client version; tags `client/v…`) |
| Game / Java | Minecraft Java Edition 1.21 to 26.4.1, one build for each release; Java 25 on 26.x, Java 21 on 1.21.x |
| Loaders with a development build | **Fabric** (Fabric Loader and Fabric API; no Kotlin runtime since R2.4), **NeoForge** and **Forge**. No Forge release exists for 1.21.2; NeoForge has [only beta builds](../docs/discovery/mv0-compatibility.md#every-26x-target-by-platform-2026-12-25) for eight versions. What was tested where: [ledger](../docs/development/qualification-ledger.md) |
| Languages | English, Brazilian Portuguese |

> **Status:** early development; nothing has been released. Inventory Tabs is
> **experimental**: it runs only with "Enable experimental features" on in
> the settings (off by default).

## What is inside

Components are packages of one mod, not separate mods
([consolidation discovery](../docs/discovery/unified-consolidation-java-rust.md)):

| Package | Component | Features |
| --- | --- | --- |
| `unified.client` | Bootstrap (`ClientBootstrap`, `ClientPlatform`, `ClientComponent`) and loader adapters | — |
| `unified.settings` | Settings system: workspace, Home, search, experimental gate, key and Options button | — |
| `unified.qol` | Unified: QoL | Food HUD, Chat Heads, Keyboard Map, Target Info, Sound Control, Shulker Preview, Zoom, Inventory Mouse Tweaks, Inventory Search, Unified Search, Shulker Access, Inventory Tabs (experimental), Enhanced Statistics, Enhanced Debug, Effect HUD, Armor HUD, Enhanced Item Tooltip, Light Overlay, Container Access |
| `unified.optimizations` | Unified: Optimizations | Fast IP Ping, FastQuit |

Languages: all code is Java (25, or 21 for the 1.21.x targets): Optimizations (R2.1), QoL (R2.2) and
Settings (R2.3). Since R2.4 the build applies no Kotlin compiler plugin and
the client needs no Kotlin runtime (no Fabric Language Kotlin). Migrated code
marks nullable types with JSpecify `@Nullable` (Q-R14; already on
Minecraft's class path)
([consolidation discovery §8](../docs/discovery/unified-consolidation-java-rust.md#8-java-migration-strategy)).

Start sequence (one owner, no discovery): the loader adapter calls
`ClientBootstrap.start(platform, [Optimizations, QoL])` once. The bootstrap
gives Settings its configuration directory, lets the adapter wire the
Settings key and Options button, starts the components in that order and
registers their Settings providers, which are created when the workspace
first opens. When the client stops, components stop in reverse order.

## Project layout

| Gradle project | Content |
| --- | --- |
| `:client:common` | Loader-independent code: `unified.client` (bootstrap) and `unified.settings`. Compiled alone against the client-only vanilla JAR, so a loader import fails the build. Tests: Settings and bootstrap. |
| `:client:fabric` | The production JAR: compiles `common` together with the Fabric adapter (`unified.client.fabric`), QoL and Optimizations. QoL and Optimizations still call Fabric API directly; they move to `common` when R4 puts their hooks behind `ClientPlatform`. Development source sets: `devFixtures` (QoL fixtures and game tests), `gametest` (Optimizations game tests), `dnsprobe`. |
| `:client:neoforge` | The NeoForge adapter of the whole client (mod id `unified_client`). |
| `:client:universal` | The JAR for Fabric and NeoForge on 26.x: the two adapters in one file (R4). |
| `client/forge` | The Forge adapter, a separate Gradle build. |

Previous histories: [QoL](history/qol-CHANGELOG.md),
[Optimizations](history/optimizations-CHANGELOG.md),
[Settings](history/settings-CHANGELOG.md) changelogs and the former
[Settings library README](history/settings-README.md).

## Building and testing

Requires **JDK 25** on `PATH` or in `JAVA_HOME`; the Gradle Wrapper does the rest.

| Task | Command |
| --- | --- |
| Build and unit tests (all client projects) | `./gradlew :client:common:build :client:fabric:build :client:neoforge:build` |
| Distributable JAR, verified | `./gradlew collectJars` (writes and checks `dist/`) |
| Development client | `./gradlew :client:fabric:runClient` (game files in `client/fabric/run/`) |
| Fixture client (sample features) | `./gradlew :client:fabric:runFixtureClient` |
| One QoL game test | `./gradlew :client:fabric:runGameTestZoom` (also `Main`, `Restart`, `Newer`, `Corrupt`, `Foodhud`, `Chatheads`, `Keyboardmap`, `Targetinfo`, `Soundcontrol`, `Soundcontrolrestart`, `Shulkerpreview`, `Settings`, `Settingsrestart`, `Mousetweaks`, `Inventorysearch`, `Inventorytabs`, `Enhancedstats`) |
| Optimizations game tests | `./gradlew :client:fabric:runGameTestFastipping :client:fabric:runGameTestFastquit` |
| Settings with Mod Menu (the only run that loads it) | `./gradlew :client:fabric:runGameTestModmenu` |
| Settings with the production JAR | `./gradlew :tests:settings-runtime:runGameTestClient` |
| Settings on NeoForge (interim) | `./gradlew :tests:settings-neoforge-runtime:runClient` |
| Packaged installs (fresh, upgrade, legacy JAR, missing dependency, with Mod Menu) | [`tests/packaged/settings.sh`](../tests/packaged/settings.sh) |

Game runs obey the development resource limits (one at a time per build,
at most 3 test instances on the machine, 30 FPS, orphans stopped, automated
runs time out; [AGENTS.md](../AGENTS.md#development-resource-limits-approved-2026-12-08)).

Optional comparison runs with other mods are unchanged:
`-PappleSkinJar=…`, `-PjadeJar=…`, `-PchatHeadsJar=…`, `-PcontrollingJars=…`.

A successful start logs `Unified initialized: components [unified_optimizations, qol_unified] in N ms`.

## Settings

Press **`U`** (**Open Unified Settings**, category "Unified") in game or on
the title screen, or use **Options → Unified Settings…**. With
[Mod Menu](https://modrinth.com/mod/modmenu) installed (optional, Fabric),
Unified's Configure button there opens the same workspace. QoL and
Optimizations appear as two groups in one workspace. Every valid change is
saved and applied at once.

## Upgrading from the separate Unified mods

The former JARs `unified-qol-*.jar`, `unified-optimizations-*.jar` (each with
Unified Settings nested inside) and the standalone `unified-settings-*.jar`
are replaced by `unified-client-*.jar`:

1. Close the game. Remove the old Unified JARs from `mods/`; **keep `config/`**.
2. Copy `unified-client-<version>.jar` into `mods/`. Keep Fabric API.
   Fabric Language Kotlin is no longer needed (R2.4); remove it unless
   another mod requires it — Unified runs with or without it.
3. Start the game. Nothing is converted: the client reads the same files —
   `config/qol_unified/config.json`, `config/unified_optimizations/config.json`,
   `config/unified_settings/config.json` — and the same key bindings in
   `options.txt`. Unknown keys in those files are kept.

If an old Unified JAR is left in `mods/`, Fabric refuses to start with
"Incompatible mods found" naming it (the client declares the old mod ids as
`breaks`); remove it and start again. The client never deletes or changes
your JARs. Going back to the old JARs also works: they read the same files.

## Documentation

- [Feature catalog](../docs/qol/product/feature-catalog.md) and
  [QoL specifications](../docs/qol/specifications/)
- [Optimizations](../docs/optimizations/README.md)
- [Settings integration](../docs/architecture/unified-settings-integration.md)
- [Monorepo architecture](../docs/architecture/monorepo.md),
  [packaging guard](../docs/development/packaging-guard.md),
  [versioning](../docs/development/versioning.md)
- [Changelog](CHANGELOG.md)

## License

[Apache License 2.0](../LICENSE)
([licensing](../docs/development/licensing.md)).
