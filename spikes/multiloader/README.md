# Multi-loader spike (MDA1a, MDA1b): shared code, Fabric and NeoForge adapters

A disposable, development-only experiment for
[MDA1a](../../docs/discovery/multiloader-rust-first.md#19-mda1a-neoforge-build-and-runtime-feasibility-2026-12-08)
and [MDA1b](../../docs/discovery/multiloader-rust-first.md#20-mda1b-production-style-neoforge-validation-2026-12-08).
It is a separate Gradle build: not part of the root `settings.gradle.kts`,
any production JAR or `dist/`. Its mod id is `unified_mlspike` (never a
product id), it never opens or creates a world, and it never runs in the PO's
own Minecraft instance: every game run uses `fabric/run/`, `neoforge/run/` or
`packaged/run/<loader>/` (all ignored by Git). Its own narrow workflow, `.github/workflows/spike-multiloader.yml`,
builds it when this directory changes; no game runs in CI.

| Project | Purpose |
| --- | --- |
| `common/src/main/` | Shared sources only (not a project): the `SpikePlatform` / `SpikeClientHooks` seam, `SpikeCommon` (Kotlin, side-independent), `client/SpikeClient` (Kotlin, client), two harmless Mixins (`TitleScreen#init` tail, `Screen#init(II)` head) and `unified_mlspike.mixins.json`; MDA1b: the Mixin config plugin `mixinplugin/SpikeMixinPlugin`, `client/MixinVerifier` and three deliberately broken Mixins in `selftest/` (`unified_mlspike.selftest.mixins.json`, applied only with `-Dunified_mlspike.mixinSelfTest=true`) |
| `common-mdg` | Compiles `common/` against vanilla 26.3 with ModDevGradle's NeoForm-only mode (default) |
| `common-loom` | Compiles the same `common/` against vanilla 26.3 with Fabric Loom and only the `minecraft` dependency |
| `plain` | Loader-independent Kotlin (`FeatureFlags`), no Minecraft: the `libs/protocol` style; unit tests |
| `fabric` | Fabric adapter: `ModInitializer`, `ClientModInitializer`, `FabricPlatform`, `fabric.mod.json` |
| `neoforge` | NeoForge adapter: `@Mod` and `@Mod(dist = CLIENT)`, `NeoForgePlatform`, `neoforge.mods.toml`; Kotlin for Forge |
| `universal/` | R0.1: one universal client JAR (Fabric + NeoForge) and one universal server JAR (Fabric + NeoForge + Paper), Java only, assembled from separately compiled adapters; own [README](universal/README.md) |
| `packaged/` | MDA1b: `run.sh` installs real loaders into `packaged/run/<loader>/` and starts the packaged JARs; the minimal offline launcher it uses (standard library only) moved to [`tests/packaged/mclaunch.py`](../../tests/packaged/mclaunch.py) in MDA1c |

The MDA1a/MDA1b Settings prototypes (`settings-probe`, `settings-seams` and
the NeoForge Settings demo) were retired in MDA1c: `libs/settings` now has
the common, Fabric and NeoForge projects they prototyped, validated in
packaged installs ([discovery §21](../../docs/discovery/multiloader-rust-first.md#21-mda1c-settings-multi-loader-foundation-2026-12-08)).

Both adapters consume the class directories of the chosen common project
(`spike_common=loom|mdg` in `gradle.properties` or `-Pspike_common=…`;
`loom` by default since MDA1b, Q-MDA3) and of
`plain`, group them into the `unified_mlspike` mod for dev runs and copy them
into their JAR. The Kotlin runtime is never bundled: Fabric Language Kotlin
and Kotlin for Forge provide it.

## Commands

From the repository root (Java 25; the Gradle wrapper is the root one):

```sh
./gradlew -p spikes/multiloader build                       # everything, common compiled by Loom
./gradlew -p spikes/multiloader -Pspike_common=mdg build    # common compiled by ModDevGradle instead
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

## Packaged installs (MDA1b)

`packaged/run.sh` tests the distributable JARs the way a player installs
them, in disposable directories under `packaged/run/` (never `~/.minecraft`
or a launcher profile). It downloads only pinned files and checks their
SHA-1: the official NeoForge 26.3.0.119 and Fabric 1.1.2 installers, Kotlin
for Forge 6.5.0, Fabric API 0.166.2+26.3 and Fabric Language Kotlin. The
client needs no EULA; nothing asks for a licence or for elevated
privileges. `tests/packaged/mclaunch.py` starts the installed version offline (no account,
no token).

```sh
./gradlew -p spikes/multiloader build
spikes/multiloader/packaged/run.sh install neoforge          # official installer, --install-client <dir>
spikes/multiloader/packaged/run.sh install fabric
spikes/multiloader/packaged/run.sh start neoforge [normal|selftest|no-kotlin]
spikes/multiloader/packaged/run.sh start fabric [normal|selftest|no-kotlin|flk-latest]
```

`normal` must end with `exit 0`, `mixin.verify.verdict=PASS` and
`shutdown=clean`; `selftest` must also list the three broken Mixins under
`mixin.verify.selftest.detected`; `no-kotlin` leaves the Kotlin runtime mod
out and must stop at the loader's missing-dependency screen (closed by the
90-second timeout, `exit 124`). On KDE Plasma (Wayland) the game window is sent to the output in
`GAME_OUTPUT` (default `HDMI-A-1`) through a temporary KWin script and does
not take focus; elsewhere it opens normally. Logs: `packaged/run/<loader>/launch.log`
and `logs/latest.log`; report: `unified_mlspike-report.txt`.

Results and conclusions are recorded in the discovery
([§19](../../docs/discovery/multiloader-rust-first.md#19-mda1a-neoforge-build-and-runtime-feasibility-2026-12-08),
[§20](../../docs/discovery/multiloader-rust-first.md#20-mda1b-production-style-neoforge-validation-2026-12-08)),
not here.
