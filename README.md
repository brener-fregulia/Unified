# Project Unified

Mods for Minecraft Java Edition **26.3**, developed in one repository: one
client mod, **Unified** (Unified Client: quality-of-life features,
optimizations and one settings workspace), and two **optional** server
companions (one for Fabric servers, one for Paper servers). No client ever
requires a server companion.

> **Status:** pre-release. The client and both companions are
> `26.3.0-alpha.1-SNAPSHOT` (the protocol library `0.1.0-SNAPSHOT`).
> **Nothing has been released**, and several features still have pending
> manual QA ([backlog](docs/qa/pending-manual-tests.md)). The path to the
> first official release is in the **[roadmap](ROADMAP.md)** and the
> [release plan](docs/development/release-plan.md); public changes will be
> listed in the [changelog](CHANGELOG.md).

[Official pre-release website](https://brener-fregulia.github.io/Unified/) ·
[Website source and route contract](website/README.md)

## What is in the project

| Module | Who installs it | Where | What it does | State |
| --- | --- | --- | --- | --- |
| **Unified** — Unified Client (`client/`, mod id `unified_client`) | Players | Client `mods/` folder (Fabric) | One JAR with two components and the settings workspace (R1, 2026-12-08; [client README](client/README.md)). **Unified: QoL** (package `unified.qol`): quality-of-life features: Food HUD, Chat Heads, Keyboard Map, Target Info, Sound Control, Shulker Preview, Zoom, Inventory Mouse Tweaks, Inventory Search, Unified Search (creative and recipe-book search, implemented US2, manual QA pending), Enhanced Statistics and Inventory Tabs (**experimental**, see below) . **Unified: Optimizations** (`unified.optimizations`): Fast IP Ping, FastQuit. **Settings** (`unified.settings`): the **Unified Settings** workspace (`U` key, or **Options → Unified Settings…**) and the global "Enable experimental features" switch | QoL: 12 features, manual QA partly pending ([catalog](docs/qol/product/feature-catalog.md)); Optimizations: 2 features ([catalog](docs/optimizations/README.md)). Fabric only; NeoForge comes with R4 |
| **Unified Protocol (Library)** (`libs/protocol`) | Nobody directly | Nested in the client and Unified Server Fabric; bundled in Unified Server Paper | Plain-Java wire contract between the client and a server companion ([protocol V1](docs/specifications/unified-server-protocol-v1.md)) | Implemented; not a download |
| **Unified Server Fabric** (`mods/server`, `unified_server`) | Server administrators (optional) | Fabric server `mods/` folder, or a singleplayer client profile | Answers Target Info questions a vanilla client cannot see. Today one capability: the exact Trial Spawner cooldown | Implemented, **experimental**; tested on a game-test server and over the in-memory singleplayer connection, **not yet over a real network** |
| **Unified Server Paper** (`plugins/paper`, plugin `UnifiedServer`) | Server administrators (optional) | Paper server `plugins/` folder | Same capability and protocol as Unified Server Fabric, as an ordinary Paper plugin | Implemented, **experimental**; unit-tested and benchmarked offline. **Real Fabric client ↔ Paper networking is unverified** |
| **Unified: Graphics** | — | — | Visual and rendering features: upscaling, and compatibility with Iris, Voxy and Distant Horizons rather than own LOD or shader-pack systems | Planned after the first release; not created ([discovery §15](docs/discovery/unified-graphics-rust-vulkan.md#15-revised-graphics-direction-2026-12-10-rm0)) |

Until R1 the client was three modules (Unified: QoL `qol_unified`, Unified:
Optimizations `unified_optimizations`, and the nested Unified Settings library
`unified_settings`); [upgrading](client/README.md#upgrading-from-the-separate-unified-mods)
keeps every preference. Development-only modules, never distributed:
`client/neoforge` (interim NeoForge adapter, Settings only),
`tests/settings-runtime` (Settings with the real client JAR),
`tests/recipe-viewers` (JEI and REI acceptance, RV3),
`tests/settings-neoforge-runtime` (Settings smoke test on NeoForge) and
`tests/server-runtime` (client ↔ companion scenarios). `spikes/` holds
disposable experiments outside the main build.

### Experimental features

**Inventory Tabs** is excluded from the first official release: from R3 it
becomes a Development-only feature, absent from distributed JARs (decided
2026-12-10, [release plan](docs/development/release-plan.md#41-inventory-tabs-becomes-development-only-approved-2026-12-10)).
In current builds it is still classified experimental: it runs only after the player
turns on **Enable experimental features** on the Unified Settings home page
(off by default), and then only while its own switch is on. The server
companions are also experimental: their real-network behavior has not been
observed yet (see [blocked validation](#blocked-validation)).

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

Install in the client's `mods/` folder, for Minecraft 26.3 with Fabric
Loader `0.20.1` or newer:

| JAR | Required? |
| --- | --- |
| [Fabric API](https://modrinth.com/mod/fabric-api) (built against `0.166.2+26.3`) | Required |
| `unified-client-<version>.jar` | The client: QoL features, optimizations and settings |

The client carries the protocol library inside its JAR. Remove any older
`unified-qol-*`, `unified-optimizations-*` or `unified-settings-*` JAR: the
game refuses to start next to them ([upgrading](client/README.md#upgrading-from-the-separate-unified-mods)).
Java 25 is required by the game version. Fabric Language Kotlin is no longer
needed (since R2.4, Unified is Java only); keep it only if another mod needs it.

### Fabric server administrators (optional)

Put `unified-server-fabric-<version>.jar` in the Fabric server's `mods/`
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

### Paper server administrators (optional, unverified)

Put `unified-server-paper-<version>.jar` in the Paper 26.3 server's
`plugins/` folder (built against `paper-api 26.3.build.273-stable`). The
protocol library is inside it; no other plugin or library is needed. Its
policy file is `plugins/UnifiedServer/config.json`. Read-only diagnostics:
`/unified status`, `validate`, `stats`, `player <name>` (console or the
`unified.admin` permission, operators by default; `/unifiedserver:unified`
if another plugin owns `/unified`). `validate` checks only the server
side; it never proves a client connection. **Real interoperability
with a Fabric QoL client has not been observed yet**; treat it as a test
build.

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
holds exactly the current production JARs; older versions are removed and
`verifyDist` checks the contents:

```text
dist/
├── unified-client-<version>.jar          client (Fabric): install
└── server/
    ├── unified-server-fabric-<version>.jar   Fabric server mods/ (optional)
    └── unified-server-paper-<version>.jar    Paper server plugins/ (optional)
```

The protocol library is never in `dist/`: it travels inside the client and
both companions. The server layout is transitional: the flat
`dist/unified-server-<version>.jar` (Q-U3) waits for server consolidation and
dedicated-server validation (Q-U2).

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

### Blocked validation

Some tests start a real dedicated Minecraft server and therefore require the
Minecraft EULA to be accepted **by a person, by hand**, in their own
disposable run directory. No test or agent ever writes `eula.txt`.

| Validation | Command | Status |
| --- | --- | --- |
| Fabric companion over a real connection | `runGameTestCompanion`, `QolOnly`, `ServerOnly` (dedicated part) | **Blocked** (EULA in `tests/server-runtime/build/run-gametest-<scenario>/`) |
| Fabric client ↔ Paper plugin over TCP (SC4) | `./gradlew :tests:server-runtime:runGameTestPaper` (also `PaperNoQol`) | **Blocked** (EULA in `tests/server-runtime/build/run-paper/`) |
| In-server Paper benchmark (SC4.1) | `./gradlew :tests:server-runtime:runPaperBenchmark` | **Blocked** (same directory) |

Details: [server companion architecture §8.4, §11–§12](docs/architecture/unified-server-companion.md#84-running-the-dedicated-server-runtime-test).

## Documentation

Start at the **[documentation index](docs/README.md)** and the
**[roadmap](ROADMAP.md)**: getting started,
architecture, specifications, research, backlogs, QA, benchmarks and
changelogs. Contributors and agents read **[AGENTS.md](AGENTS.md)** first.
The project follows Spec-Driven Development: behavior is specified and
approved before it is implemented.

## License

Not yet selected. Until a license is added, no rights are granted to use,
copy or redistribute this code.
