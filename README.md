# Project Unified

A family of independent mods for Minecraft Java Edition **26.3**, developed
in one repository: two client-side Fabric mods, a shared settings library
they carry inside them, and two **optional** server companions (one for
Fabric servers, one for Paper servers). Install only the parts you want;
no client mod requires another, and no client ever requires a server
companion.

> **Status:** pre-release. Every module is `26.3.0-alpha.1-SNAPSHOT` (the
> settings library is `1.3.0`, the protocol library `0.1.0-SNAPSHOT`).
> **Nothing has been released**, and several features still have pending
> manual QA ([backlog](docs/qa/pending-manual-tests.md)).

## What is in the project

| Module | Who installs it | Where | What it does | State |
| --- | --- | --- | --- | --- |
| **Unified: QoL** (`mods/qol`, mod id `qol_unified`) | Players | Client `mods/` folder | Quality-of-life features: Food HUD, Chat Heads, Keyboard Map, Target Info, Sound Control, Shulker Preview, Zoom, Inventory Mouse Tweaks, Inventory Search, Enhanced Statistics and Inventory Tabs (**experimental**, see below) | 11 features implemented; manual QA partly pending ([catalog](docs/qol/product/feature-catalog.md)) |
| **Unified: Optimizations** (`mods/optimizations`, `unified_optimizations`) | Players | Client `mods/` folder | Client-side optimizations: Fast IP Ping, FastQuit | 2 features implemented; manual QA passed on Windows 11 (one FastQuit conflict case blocked) ([catalog](docs/optimizations/README.md)) |
| **Unified Settings (Library)** (`libs/settings`, `unified_settings`) | Nobody directly | Nested inside QoL and Optimizations | One shared **Unified Settings** screen (`U` key, or **Options → Unified Settings…**) for whichever Unified mods are installed; the global "Enable experimental features" switch | Implemented, version `1.3.0` |
| **Unified Protocol (Library)** (`libs/protocol`) | Nobody directly | Nested in QoL and Unified Server Fabric; bundled in Unified Server Paper | Plain-Java wire contract between QoL and a server companion ([protocol V1](docs/specifications/unified-server-protocol-v1.md)) | Implemented; not a download |
| **Unified Server Fabric** (`mods/server`, `unified_server`) | Server administrators (optional) | Fabric server `mods/` folder, or a singleplayer client profile | Answers Target Info questions a vanilla client cannot see. Today one capability: the exact Trial Spawner cooldown | Implemented, **experimental**; tested on a game-test server and over the in-memory singleplayer connection, **not yet over a real network** |
| **Unified Server Paper** (`plugins/paper`, plugin `UnifiedServer`) | Server administrators (optional) | Paper server `plugins/` folder | Same capability and protocol as Unified Server Fabric, as an ordinary Paper plugin | Implemented, **experimental**; unit-tested and benchmarked offline. **Real Fabric client ↔ Paper networking is unverified** |
| **Unified: Graphics** | — | — | Visual and rendering features | Planned; not created ([discovery](docs/discovery/unified-graphics-rust-vulkan.md)) |

Development-only modules, never distributed: `tests/settings-runtime`
(installation scenarios with the real client JARs),
`tests/settings-neoforge-runtime` (Unified Settings smoke test on NeoForge) and
`tests/server-runtime` (QoL ↔ companion scenarios). `spikes/` holds
disposable experiments outside the main build.

### Experimental features

**Inventory Tabs** is classified experimental: it runs only after the player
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
| [Fabric API](https://modrinth.com/mod/fabric-api) (built against `0.166.2+26.3`) | Required by every Unified mod |
| [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) `1.14.2+kotlin.2.4.21` or newer | Required by every Unified client mod |
| `unified-qol-<version>.jar` | Optional: install for the QoL features |
| `unified-optimizations-<version>.jar` | Optional: install for the optimizations |

Each Unified client mod carries Unified Settings and (QoL) the protocol
library inside its JAR; never install `unified-settings-<version>.jar`
yourself. Java 25 is required by the game version.

### Fabric server administrators (optional)

Put `unified-server-fabric-<version>.jar` in the Fabric server's `mods/`
folder, next to Fabric API (the companion needs its networking and
lifecycle modules). It is Java only: Fabric Language Kotlin is **not**
needed on the server. Its policy file is `config/unified-server.json`
(written with defaults on first start; `"enabled": false` turns it off).

**Singleplayer:** to see exact Trial Spawner cooldowns in your own worlds,
add the same JAR to your client profile next to QoL. It then runs inside the
integrated server. It is never bundled into QoL.

### Paper server administrators (optional, unverified)

Put `unified-server-paper-<version>.jar` in the Paper 26.3 server's
`plugins/` folder (built against `paper-api 26.3.build.273-stable`). The
protocol library is inside it; no other plugin or library is needed. Its
policy file is `plugins/UnifiedServer/config.json`. **Real interoperability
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
| One module | `./gradlew :mods:qol:build` (also `:mods:optimizations`, `:mods:server`, `:plugins:paper`, `:libs:settings` (common, Fabric and NeoForge), `:libs:protocol`) |
| Refresh `dist/` only | `./gradlew collectJars` (runs `verifyDist` afterwards) |
| Development client | `./gradlew :mods:qol:runClient` (or `:mods:optimizations:runClient`) |

Module JARs are written to `<module>/build/libs/`. Building a single module
does not touch `dist/`.

### `dist/`

After a root `./gradlew build` (or `collectJars`), `dist/` (ignored by Git)
holds exactly the current production JARs; older versions are removed and
`verifyDist` checks the contents:

```text
dist/
├── unified-qol-<version>.jar             client: install
├── unified-optimizations-<version>.jar   client: install
├── unified-settings-<version>.jar        do not install: inspection copy of the nested library
└── server/
    ├── unified-server-fabric-<version>.jar   Fabric server mods/ (optional)
    └── unified-server-paper-<version>.jar    Paper server plugins/ (optional)
```

The protocol library is never in `dist/`: it travels inside QoL and both
companions.

`verifyDist` checks every JAR against an explicit contract: each file comes
from the module's production source sets (no test, game-test, fixture or
benchmark class), entry points, Mixin configurations and nested libraries
are consistent, and no platform or Kotlin runtime class is bundled.
`./gradlew verifyDistNegative` proves it rejects broken copies; the
`dist.yml` workflow runs both ([packaging guard](docs/development/packaging-guard.md)).
The approved target layout is `dist/unified-client-<version>.jar` and
`dist/unified-server-<version>.jar` (Q-U3); it arrives with R1, not before.

## Testing

| Kind | Command | Notes |
| --- | --- | --- |
| Unit tests | `./gradlew :<module>:test` | Run by CI, one workflow per module (`.github/workflows/`) |
| QoL client game tests | `./gradlew :mods:qol:runGameTest<Scenario>` (e.g. `Zoom`, `Targetinfo`, `Inventorytabs`) | Open a real game window; disposable folders under `mods/qol/build/run-gametest*` |
| Optimizations game tests | `./gradlew :mods:optimizations:runGameTestFastquit` (also `Fastipping`) | Real window |
| Settings installation scenarios | `./gradlew :tests:settings-runtime:runGameTestQolOnly` (also `OptimizationsOnly`, `Both`) | Real window, production JARs |
| Settings on NeoForge (development only) | `./gradlew :tests:settings-neoforge-runtime:runClient`; packaged installs: `tests/packaged/settings.sh` ([Settings README](libs/settings/README.md#build-and-test)) | Real window; no NeoForge artifact is distributed yet |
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

Start at the **[documentation index](docs/README.md)**: getting started,
architecture, specifications, research, backlogs, QA, benchmarks and
changelogs. Contributors and agents read **[AGENTS.md](AGENTS.md)** first.
The project follows Spec-Driven Development: behavior is specified and
approved before it is implemented.

## License

Not yet selected. Until a license is added, no rights are granted to use,
copy or redistribute this code.
