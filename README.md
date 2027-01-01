# Project Unified

Mods for Minecraft Java Edition **1.21 to 26.4.1**, developed in one repository: one
client mod, **Unified** (Unified Client: quality-of-life features,
optimizations and one settings workspace) for Fabric, NeoForge and Forge, and an
**optional** server companion, **Unified Server**, for Fabric, NeoForge, Forge and
Paper servers. No client ever requires the companion.

> **Status:** pre-release. The client and both companions are
> `<minecraft version>.0-alpha.1-SNAPSHOT`, one build for each of the 19 Minecraft releases from 1.21 to 26.4.1 (the protocol library `0.1.0-SNAPSHOT`).
> **Nothing has been released.** These are development targets: a build is not a support claim, and what was tested on each
> version is in the [qualification ledger](docs/development/qualification-ledger.md). Several features still have pending
> manual QA ([backlog](docs/qa/pending-manual-tests.md)). The path to the
> first official release is in the **[roadmap](ROADMAP.md)** and the
> [release plan](docs/development/release-plan.md); public changes will be
> listed in the [changelog](CHANGELOG.md).

[Official pre-release website](https://brener-fregulia.github.io/Unified/) ·
[Website source and route contract](website/README.md)

## What is in the project

| Module | Who installs it | Where | What it does | State |
| --- | --- | --- | --- | --- |
| **Unified** — Unified Client (`client/`, mod id `unified_client`) | Players | Client `mods/` folder (Fabric, NeoForge or Forge) | One mod with two components and the settings workspace (R1, 2026-12-08; [client README](client/README.md)). **Unified: QoL** (package `unified.qol`): quality-of-life features: Food HUD, Chat Heads, Keyboard Map, Target Info, Sound Control, Shulker Preview, Zoom, Inventory Mouse Tweaks, Inventory Search, Unified Search (creative and recipe-book search, implemented US2, manual QA pending), Enhanced Statistics, Enhanced Debug, Light Overlay, Container Access and Inventory Tabs (**experimental**, see below). **Unified: Optimizations** (`unified.optimizations`): Fast IP Ping, FastQuit. **Settings** (`unified.settings`): the **Unified Settings** workspace (`U` key, or **Options → Unified Settings…**) and the global "Enable experimental features" switch | QoL: manual QA partly pending ([catalog](docs/qol/product/feature-catalog.md)); Optimizations: 2 features ([catalog](docs/optimizations/README.md)). On 26.x one JAR serves Fabric and NeoForge and a second one Forge; on 1.21.x there is one JAR per loader. Forge has no release for 1.21.2, and NeoForge has [only beta builds](docs/discovery/mv0-compatibility.md#every-26x-target-by-platform-2026-12-25) for eight versions |
| **Unified Protocol (Library)** (`libs/protocol`) | Nobody directly | Nested in the client and Unified Server Fabric; bundled in Unified Server Paper | Plain-Java wire contract between the client and a server companion ([protocol V1](docs/specifications/unified-server-protocol-v1.md)) | Implemented; not a download |
| **Unified Updates (Library)** (`libs/updates`) | Nobody directly | Nested or bundled like the protocol | Verifies signed release manifests for the opt-in update check; downloads and installs nothing | Implemented; works once a release ships a signing key |
| **Unified Server Fabric** (`mods/server`, `unified_server`) | Server administrators (optional) | Fabric server `mods/` folder, or a singleplayer client profile | Answers Target Info questions a vanilla client cannot see (cooldowns, owners, progress, timers), offers remote administration and can allow Shulker Access | Implemented, **pre-release**; tested over real TCP on several versions ([ledger](docs/development/qualification-ledger.md)). Shulker Access on installed Fabric servers before 26.1 refused every storage; the correction of 2027-01-01 is not tested on servers yet ([BL-SA1](docs/development/technical-backlog.md#a15-shulker-access-on-installed-fabric-games-before-261)) |
| **Unified Server for NeoForge and Forge** (`server/neoforge`, `server/forge`) | Server administrators (optional) | Server `mods/` folder | The same companion on dedicated NeoForge and Forge servers | Implemented, **pre-release**; a real dedicated server ran on 26.3 only |
| **Unified Server Paper** (`plugins/paper`, plugin `UnifiedServer`) | Server administrators (optional) | Paper server `plugins/` folder | Same protocol and providers as Unified Server Fabric; Shulker Access only on exactly qualified builds | Implemented, **pre-release**, where a stable Paper build exists; tested over real TCP on 1.21.1, 1.21.4, 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2 and 26.3. Shulker Access only on Paper 26.3 builds 273, 277 and 278 |
| **Unified: Graphics** | — | — | Visual and rendering features: upscaling, and compatibility with Iris, Voxy and Distant Horizons rather than own LOD or shader-pack systems | Planned after the first release; not created ([discovery §15](docs/discovery/unified-graphics-rust-vulkan.md#15-revised-graphics-direction-2026-12-10-rm0)) |

Until R1 the client was three modules (Unified: QoL `qol_unified`, Unified:
Optimizations `unified_optimizations`, and the nested Unified Settings library
`unified_settings`); [upgrading](client/README.md#upgrading-from-the-separate-unified-mods)
keeps every preference. Development-only modules, never distributed:
`tests/settings-runtime` (Settings with the real client JAR),
`tests/recipe-viewers` (JEI and REI acceptance, RV3),
`tests/settings-neoforge-runtime` (Settings smoke test on NeoForge) and
`tests/server-runtime` (client ↔ companion scenarios). `spikes/` holds
disposable experiments outside the main build.

### Experimental features

**Inventory Tabs** is experimental: it runs only after the player turns on
**Enable experimental features** on the Unified Settings home page (off by
default), and then only while its own switch is on. It and Shulker Access are
candidates for the first release, not release-qualified features
([release plan](docs/development/release-plan.md#scope-revision-approved-2026-12-23-po)).
**Inventory Sort** is deferred and is not in any distributed JAR.

### Client-only by default

QoL and Optimizations work on any server, including vanilla and Paper
servers without a companion, and in singleplayer. They use only what the
server already sends to a vanilla client. QoL sends a custom packet
(`HELLO` on `unified:companion`) only when the server has registered that
channel, i.e. only when a companion is present; Optimizations never does. With no companion, Target Info
shows only its client-side lines (for a Trial Spawner in cooldown:
"Cooling down", without a time).

## Installation

### Players (client)

There are no public downloads yet; this describes development builds. Install in the client's `mods/` folder the build for
your exact Minecraft version and loader. NeoForge and Forge need nothing else. On Fabric, use Fabric Loader `0.20.1` or newer:

| JAR | Required? |
| --- | --- |
| [Fabric API](https://modrinth.com/mod/fabric-api) for your Minecraft version (`0.166.2+26.3` on 26.3) | Required on Fabric |
| `unified-client-<version>.jar` on 26.x (`-forge` for Forge); `-fabric`, `-neoforge` or `-forge` on 1.21.x | The client: QoL features, optimizations and settings |

The client carries the protocol library inside its JAR. Remove any older
`unified-qol-*`, `unified-optimizations-*` or `unified-settings-*` JAR: the
game refuses to start next to them ([upgrading](client/README.md#upgrading-from-the-separate-unified-mods)).
Minecraft 26.x requires Java 25 and 1.21.x Java 21. Fabric Language Kotlin is no longer
needed (since R2.4, Unified is Java only); keep it only if another mod needs it.

### Fabric server administrators (optional)

On 26.x the main file is one universal JAR, `unified-server-<version>.jar`, for
Fabric and NeoForge, and for Paper on 26.3, 26.2 and 26.1.2; the platform-specific JARs below are
fallbacks. Forge has its own JAR (`-forge`). On 1.21.x every platform has its own JAR.

Put `unified-server-<version>-fabric.jar` in the Fabric server's `mods/`
folder, next to Fabric API (the companion needs its networking and
lifecycle modules). It is Java only: Fabric Language Kotlin is **not**
needed on the server. Its policy file is `config/unified-server.json`
(written with defaults on first start; `"enabled": false` turns it off).
Read-only diagnostics: `/unified status`, `validate`, `stats`,
`player <name>` (console or operator level 3, or the `unified:admin`
permission; `/unified_server:unified` if another mod owns `/unified`).

**Singleplayer:** to see exact Trial Spawner cooldowns in your own worlds,
add the same JAR to your client profile next to QoL. It then runs inside the
integrated server. It is never bundled into QoL.

### Paper server administrators (optional)

Put the `unified-server-<version>-paper.jar` of the server's Minecraft version in its
`plugins/` folder (the 26.3 one is built against `paper-api 26.3.build.273-stable`). The
protocol library is inside it; no other plugin or library is needed. Its
policy file is `plugins/UnifiedServer/config.json`. Read-only diagnostics:
`/unified status`, `validate`, `stats`, `player <name>` (console or the
`unified.admin` permission, operators by default; `/unifiedserver:unified`
if another plugin owns `/unified`). `validate` checks only the server
side; it never proves a client connection. It is a
pre-release: treat it as a test build.

### Unmodded clients

A server with a companion accepts unmodded (vanilla) clients normally: the
companion only answers clients that send it a valid `HELLO`, so others are
never contacted. This is the design and is covered by automated tests (fake
players on a game-test server, and a singleplayer client without QoL); manual checks with a truly vanilla client
(SC2-02, SC4-02) are still pending.

## Building

Requirements: **JDK 25** (Temurin recommended) on `PATH` or in `JAVA_HOME`.
The Gradle Wrapper downloads the right Gradle. Pinned versions (Minecraft,
Fabric Loader, Loom, Fabric API, Kotlin, JUnit) live in the root
[`gradle.properties`](gradle.properties); each module's own version is in
its `gradle.properties`. On Windows use `.\gradlew.bat`.

| Goal | Command |
| --- | --- |
| Build and unit-test everything, then fill `dist/` | `./gradlew build` |
| One module | `./gradlew :client:fabric:build` (also `:client:common`, `:client:neoforge`, `:mods:server`, `:plugins:paper`, `:libs:protocol`) |
| Refresh `dist/` only | `./gradlew collectJars` (runs `verifyDist` afterwards) |
| Development client | `./gradlew :client:fabric:runClient` |

Module JARs are written to `<module>/build/libs/`. Building a single module
does not touch `dist/`.

### `dist/`

After a root `./gradlew build` (or `collectJars`), `dist/` (ignored by Git)
holds exactly the current production JARs for Minecraft 26.3 (add `-Punified.mc=<version>` for another one, whose files go to
`build/<version>/dist/`; on 1.21.x there is one JAR per loader or platform); older versions are removed and
`verifyDist` checks the contents:

```text
dist/
├── unified-client-<version>.jar              client (Fabric and NeoForge): install
├── forge/                                    client and server for Forge
└── server/
    ├── unified-server-<version>.jar          universal: Fabric or NeoForge mods/, or Paper plugins/
    ├── unified-server-<version>-fabric.jar   Fabric only (fallback)
    └── unified-server-<version>-paper.jar    Paper only (fallback)
```

The protocol library is never in `dist/`: it travels inside the client and
the server JARs.

`verifyDist` checks every JAR against an explicit contract: each file comes
from the module's production source sets (no test, game-test, fixture or
benchmark class), entry points, Mixin configurations and nested libraries
are consistent, and no platform or Kotlin runtime class is bundled.
`./gradlew verifyDistNegative` proves it rejects broken copies; the
`dist.yml` workflow runs both ([packaging guard](docs/development/packaging-guard.md)).

## Testing

| Kind | Command | Notes |
| --- | --- | --- |
| Unit tests | `./gradlew :<module>:test` | Run by CI (`.github/workflows/`: one `client` workflow, plus `protocol`, `server`, `paper`, `dist`) |
| QoL client game tests | `./gradlew :client:fabric:runGameTest<Scenario>` (e.g. `Zoom`, `Targetinfo`, `Inventorytabs`) | Open a real game window; disposable folders under `client/fabric/build/run-gametest*` |
| Optimizations game tests | `./gradlew :client:fabric:runGameTestFastquit` (also `Fastipping`) | Real window |
| Settings with the production client JAR | `./gradlew :tests:settings-runtime:runGameTestClient` | Real window |
| Packaged installs (fresh, upgrade, legacy JAR, missing dependency; Fabric and the interim NeoForge adapter) | `tests/packaged/settings.sh` ([client README](client/README.md#building-and-testing)) | Real window; disposable instances |
| Settings on NeoForge (development only) | `./gradlew :tests:settings-neoforge-runtime:runClient` | Real window; no NeoForge artifact is distributed |
| Fabric companion server game tests | `./gradlew :mods:server:runGameTestServer` | Headless; also run by CI |
| Companion runtime scenarios | `./gradlew :tests:server-runtime:runGameTestCompanion` (also `QolOnly`, `ServerOnly`) | Singleplayer part runs; the dedicated-server part needs the EULA (below) |
| Paper adapter benchmark | `./gradlew :plugins:paper:runAdapterBenchmark` | Offline: no server, no TPS figures |

### Dedicated-server tests

Tests that start a real dedicated Minecraft server need the Minecraft EULA
accepted **by a person, by hand**, in their own disposable directory. No test
or agent ever writes `eula.txt`. The Product Owner's fixtures cover every Fabric and
Paper target, and NeoForge and Forge on 26.3 only; the
[acceptance runner](tests/acceptance/README.md) uses them over real TCP. The in-server Paper benchmark is suspended with every
other benchmark campaign.

Details: [server companion architecture §8.4, §11–§12](docs/architecture/unified-server-companion.md#84-running-the-dedicated-server-runtime-test).

## Documentation

Start at the **[documentation index](docs/README.md)** and the
**[roadmap](ROADMAP.md)**: getting started,
architecture, specifications, research, backlogs, QA, benchmarks and
changelogs. Contributors and agents read **[AGENTS.md](AGENTS.md)** first.
The project follows Spec-Driven Development: behavior is specified and
approved before it is implemented.

## License

The original source code is licensed under the [Apache License 2.0](LICENSE)
([notice](NOTICE), [third-party notices](THIRD_PARTY_NOTICES.md)). The client JAR and the
Fabric-only server JAR use the same license. The Paper JAR and the universal
server JAR are distributed as a whole under **GPL-3.0-only**, because Paper is
([why](docs/development/licensing.md)).

**Not an official Minecraft product. Not approved by or associated with Mojang
or Microsoft.**
