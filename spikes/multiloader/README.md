# Multi-loader spike (MDA1a): shared code, Fabric and NeoForge adapters

A disposable, development-only experiment for
[MDA1a](../../docs/discovery/multiloader-rust-first.md#19-mda1a-neoforge-build-and-runtime-feasibility-2026-12-08).
It is a separate Gradle build: not part of the root `settings.gradle.kts`,
any production JAR or `dist/`. Its mod id is `unified_mlspike` (never a
product id), it never opens or creates a world, and it never runs in the PO's
own Minecraft instance: every game run uses `fabric/run/` or `neoforge/run/`
(ignored by Git). Its own narrow workflow, `.github/workflows/spike-multiloader.yml`,
builds it when this directory changes; no game runs in CI.

| Project | Purpose |
| --- | --- |
| `common/src/main/` | Shared sources only (not a project): the `SpikePlatform` / `SpikeClientHooks` seam, `SpikeCommon` (Kotlin, side-independent), `client/SpikeClient` (Kotlin, client), two harmless Mixins (`TitleScreen#init` tail, `Screen#init(II)` head) and `unified_mlspike.mixins.json` |
| `common-mdg` | Compiles `common/` against vanilla 26.3 with ModDevGradle's NeoForm-only mode (default) |
| `common-loom` | Compiles the same `common/` against vanilla 26.3 with Fabric Loom and only the `minecraft` dependency |
| `plain` | Loader-independent Kotlin (`FeatureFlags`), no Minecraft: the `libs/protocol` style; unit tests |
| `fabric` | Fabric adapter: `ModInitializer`, `ClientModInitializer`, `FabricPlatform`, `fabric.mod.json` |
| `neoforge` | NeoForge adapter: `@Mod` and `@Mod(dist = CLIENT)`, `NeoForgePlatform`, `neoforge.mods.toml`; Kotlin for Forge |
| `settings-probe` | Read-only: compiles the production Unified Settings sources that do not reach a Fabric API against vanilla 26.3 |

Both adapters consume the class directories of the chosen common project
(`spike_common=mdg|loom` in `gradle.properties` or `-Pspike_common=…`) and of
`plain`, group them into the `unified_mlspike` mod for dev runs and copy them
into their JAR. The Kotlin runtime is never bundled: Fabric Language Kotlin
and Kotlin for Forge provide it.

## Commands

From the repository root (Java 25; the Gradle wrapper is the root one):

```sh
./gradlew -p spikes/multiloader build                       # everything, common compiled by ModDevGradle
./gradlew -p spikes/multiloader -Pspike_common=loom build   # common compiled by Loom instead
spikes/multiloader/check-server-safe.sh                     # static dedicated-server check (no server, no EULA)
./gradlew -p spikes/multiloader :neoforge:runClient         # NeoForge dev client, closes itself
./gradlew -p spikes/multiloader :fabric:runClient           # Fabric dev client, closes itself
```

Each client run sets `-Dunified_mlspike.autoExit=true`: the client stops
itself once no new screen has initialized for 60 ticks (normally on the title
screen) and writes `run/unified_mlspike-report.txt` (loader, Kotlin version,
configuration values read, module and class loader of the shared code,
native-access state, screens seen, Mixin result, shutdown). The spike's
configuration file is `run/config/unified_mlspike.properties` (created with
defaults on first start; edit `label=` to see the value in the report).

First run in a new game directory: vanilla shows its accessibility
onboarding screen before the title screen; set `onboardAccessibility:false`
in `run/options.txt` (or click through) to reach the title screen. The
NeoForge run passes `-Dneoforge.warnings.logofile.hide=true`, because Kotlin
for Forge 6.5.0 still declares `logoFile` and NeoForge turns that into a
loading-warning screen in development only.

Results and conclusions are recorded in the discovery
([§19](../../docs/discovery/multiloader-rust-first.md#19-mda1a-neoforge-build-and-runtime-feasibility-2026-12-08)),
not here.
