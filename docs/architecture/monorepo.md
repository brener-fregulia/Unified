# Project Unified: Monorepo Architecture

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Structure approved by the Product Owner on 2026-11-26 (monorepo foundation
brief).

## Mods [Approved 2026-11-26]

| Public name | Mod id | Gradle module | State |
| --- | --- | --- | --- |
| Unified: QoL | `qol_unified` | `:mods:qol` | Eleven features implemented (Inventory Tabs experimental) |
| Unified: Optimizations | `unified_optimizations` | `:mods:optimizations` | Fast IP Ping and FastQuit implemented |
| Unified: Graphics | not chosen | not created | Future; discovery in [unified-graphics-rust-vulkan.md](../discovery/unified-graphics-rust-vulkan.md) |

All Gradle modules (`settings.gradle.kts`, verified 2026-12-05):

| Module | Artifact | Runtime | Language | Main dependencies | Distributed |
| --- | --- | --- | --- | --- | --- |
| `:mods:qol` | `unified-qol-<v>.jar`, Fabric mod `qol_unified` | Client | Java + Kotlin | Fabric API, Fabric Language Kotlin; nests `:libs:settings`, `:libs:protocol` | `dist/` |
| `:mods:optimizations` | `unified-optimizations-<v>.jar`, Fabric mod `unified_optimizations` | Client | Java + Kotlin | Fabric lifecycle events, Fabric Language Kotlin; nests `:libs:settings` | `dist/` |
| `:libs:settings` | `unified-settings-<v>.jar`, Fabric mod `unified_settings` | Client | Kotlin | Fabric key-mapping, screen and lifecycle APIs, Fabric Language Kotlin | Nested; inspection copy in `dist/` |
| `:libs:protocol` | `unified-protocol-<v>.jar`, plain JAR | Any JVM | Java | JDK only | Never on its own (nested or bundled) |
| `:mods:server` | `unified-server-fabric-<v>.jar`, Fabric mod `unified_server` (`environment: "*"`) | Fabric server, integrated server | Java | Fabric networking and lifecycle APIs; nests `:libs:protocol` | `dist/server/` |
| `:plugins:paper` | `unified-server-paper-<v>.jar`, Paper plugin `UnifiedServer` | Paper server | Java | `paper-api` (compile-only); bundles `:libs:protocol` classes | `dist/server/` |
| `:tests:settings-runtime` | none | Development client | Java | Fabric client game-test API; the real client JARs | Never |
| `:tests:server-runtime` | none | Development client (+ a downloaded Paper server for the Paper scenarios) | Java | Fabric client game-test API; QoL, Fabric companion and Paper plugin JARs | Never |

Unified: QoL keeps the mod id, packages, configuration file, keybindings and
feature ids it had as "QoL: Unified", so existing configurations keep working.

## Layout

```text
Unified/
├── mods/
│   ├── qol/              Unified: QoL (src/main, src/test, src/devFixtures)
│   ├── optimizations/    Unified: Optimizations (src/main, src/test)
│   └── server/           Unified Server Fabric, optional server companion (src/main, src/test, src/gametest)
├── plugins/
│   └── paper/            Unified Server Paper, optional server companion as a Paper plugin (src/main, src/test; dev-only src/benchmark, src/adapterBenchmark)
├── libs/
│   ├── settings/         Unified Settings (Library), nested into each mod (src/main, src/test)
│   └── protocol/         Unified Protocol (Library), plain Java; optional server companion wire contract
├── tests/
│   ├── settings-runtime/ development-only runtime game tests with the real JARs
│   └── server-runtime/   development-only companion runtime tests (QoL and server JARs)
├── spikes/               disposable experiments, separate Gradle builds
├── docs/
│   ├── README.md         documentation index
│   ├── architecture/     project-wide architecture (this file)
│   ├── specifications/   project-wide specifications (server protocol V1)
│   ├── development/      shared setup, versioning, technical backlog, audits
│   ├── discovery/        project-wide discoveries (Rust/AOT, Graphics, GUI, Target Info, server companion)
│   ├── qa/               pending manual QA for every module
│   ├── benchmarks/       measured benchmark campaigns
│   ├── qol/              Unified: QoL product, architecture, design, specs
│   └── optimizations/    Unified: Optimizations catalog and specs
├── .github/workflows/    one workflow per module
├── settings.gradle.kts   includes the modules
├── build.gradle.kts      aggregator only: declares Loom once
├── gradle.properties     shared Minecraft, Loader, Loom, Fabric API, JUnit versions
└── gradlew, gradle/      the single Gradle wrapper
```

## Rules [Approved 2026-11-26]

- **Independence.** No mod depends on another mod at build time or runtime.
  Each has its own `fabric.mod.json`, entrypoint, Mixin configuration,
  resources, configuration directory, tests and JAR. A common need is
  duplicated until sharing demonstrably pays off and is approved.
- **One shared library [Approved 2026-11-26, Q-US1].** The only exception is
  `unified_settings` ("Unified Settings (Library)", `:libs:settings`). Every
  mod nests it with Loom's `include` and depends on
  `">=<library version compiled against> <<next major>.0.0"` (computed in
  each mod's build). Fabric Loader 0.20.1 loads one copy: the highest
  version that every range allows (runtime-verified,
  [integration §18–§19](unified-settings-integration.md)). It coordinates
  the settings entry points only; each mod keeps its own configuration. It
  has its own version and tags (`settings/v…`).
- **Second shared library [Approved 2026-12-03, Q-SC2].** `:libs:protocol`
  ("Unified Protocol (Library)"): plain Java, no Minecraft, Fabric, Paper,
  Kotlin or Unified Settings dependency, never installed on its own and not
  in `dist/`. It holds the optional server companion's wire contract
  ([protocol V1](../specifications/unified-server-protocol-v1.md)). Since
  SC2 QoL and Unified Server Fabric nest it (Loom `include`); Fabric loads
  one copy when both are installed. Since SC4 the Paper plugin bundles its
  classes unchanged (no relocation; the `paper-plugin.yml` class loader
  keeps that copy private).
- **Optional server components [Approved 2026-12-03, Q-SC1, Q-SC3].**
  Server-side modules (Unified Server Fabric, Unified Server Paper) may join
  the monorepo as their own modules; no client mod ever depends on one
  ([architecture](unified-server-companion.md)). Unified Server Fabric
  (`:mods:server`) exists since SC2; since SC3 `collectJars` puts its JAR
  in `dist/server/`, apart from the client mods [Approved 2026-12-03].
  Unified Server Paper (`:plugins:paper`, SC4) is a plain Java Paper
  plugin (no Loom): `paper-api` compile-only (Q-SC12), the protocol library
  bundled unchanged, its JAR in `dist/server/` too.
- **Versions.** Each module's `gradle.properties` sets its own `mod_version`
  and `archives_base_name`. The root has no mod version. Tags are namespaced
  (`qol/v…`, `optimizations/v…`); see [versioning](../development/versioning.md).
- **Build conventions.** The small amount of shared build setup (Java 25,
  UTF-8, resource expansion) is repeated in each module's
  `build.gradle.kts`. A `build-logic` convention plugin was judged not
  justified when there were two modules (2026-11-26); the question has not
  been revisited for the current eight. Toolchain versions are shared through the root
  `gradle.properties`, which is the one place to update them.
- **Java namespaces [Approved 2026-11-26, M2.0.1].** One root package per
  mod: `unified.qol`, `unified.optimizations`, later `unified.graphics`
  (also, as implemented: `unified.settings`, `unified.protocol`,
  `unified.server`, `unified.server.paper`). Every
  source set uses it (main, test, development fixtures), and so do Fabric
  entrypoints and Mixin packages. A package is internal to its mod; mod ids,
  configuration keys and translation keys never derive from it, so packages
  can change without a configuration migration.
- **Languages [Approved 2026-11-26, M2.0.2].** Kotlin is preferred for new
  feature logic, configuration models and UI code. Java stays for Mixins
  (Mixin classes must be Java) and for low-level integrations where it is
  simpler. Existing Java code is not converted automatically. Both languages
  share one Java 25 toolchain and call each other freely. Sources:
  `src/<set>/java/` and `src/<set>/kotlin/` in the same packages.
- **Kotlin runtime.** Kotlin `2.4.21` compiles the Kotlin modules (QoL,
  Optimizations, Settings; the protocol library and both server companions
  are plain Java and need no Kotlin runtime). Its standard
  library at runtime comes from **Fabric Language Kotlin**
  (`fabric-language-kotlin`, `1.14.2+kotlin.2.4.21`, which bundles exactly
  Kotlin 2.4.21). It is a separate mod: every Unified client mod declares
  `"fabric-language-kotlin": ">=1.14.2+kotlin.2.4.21"` in `depends`, and
  players install it next to the Unified mods (Prism Launcher: **Mods →
  Download mods → Fabric Language Kotlin**). It is never bundled into a
  Unified JAR. Versions are pinned in the root `gradle.properties`
  (`kotlin_version`, `fabric_kotlin_version`) and move together.
- **Vanilla worlds [Approved 2026-11-28].** No mod may make a world depend
  on it; see the [vanilla world compatibility contract](vanilla-world-compatibility.md).
- **Configuration directories.** `config/qol_unified/`,
  `config/unified_optimizations/` and `config/unified_settings/` (the shared
  workspace preferences, including the experimental gate) on clients;
  `config/unified-server.json` (Unified Server Fabric) and
  `plugins/UnifiedServer/config.json` (Unified Server Paper) on servers. A
  mod never reads another mod's files.

## Commands

| Goal | Command |
| --- | --- |
| Build and unit-test everything | `./gradlew build` |
| One module | `./gradlew :mods:qol:build`, `./gradlew :mods:optimizations:build` |
| QoL unit tests only | `./gradlew :mods:qol:test` |
| A QoL game test | `./gradlew :mods:qol:runGameTestZoom` (any `runGameTest<Scenario>`) |
| Development client | `./gradlew :mods:qol:runClient`, `./gradlew :mods:optimizations:runClient` |
| Unified Settings library | `./gradlew :libs:settings:build` |
| Unified Protocol library | `./gradlew :libs:protocol:build` |
| Installation-scenario runtime tests | `./gradlew :tests:settings-runtime:runGameTestQolOnly` (also `OptimizationsOnly`, `Both`) |
| Unified Server Fabric | `./gradlew :mods:server:build`, server game tests `./gradlew :mods:server:runGameTestServer` |
| Unified Server Paper | `./gradlew :plugins:paper:build` |
| Unified Server Paper benchmarks (SC4.1, development only) | `./gradlew :plugins:paper:runAdapterBenchmark` (offline, no server); `./gradlew :tests:server-runtime:runPaperBenchmark` (real Paper server, only where a person accepted the EULA in `tests/server-runtime/build/run-paper/`) |
| Server companion runtime tests | `./gradlew :tests:server-runtime:runGameTestCompanion` (also `QolOnly`, `ServerOnly`; `Paper`, `PaperNoQol` start a real Paper server and run only where a person accepted the EULA in `tests/server-runtime/build/run-paper/`) |

JARs: `<module>/build/libs/`; production JARs are collected in `dist/` and
`dist/server/` by `./gradlew build` or `collectJars` ([README](../../README.md#dist)).

## CI

One workflow per module, triggered by changes under that module or the shared
build files (`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`,
`gradle/`, `gradlew*`, the workflow itself). Each runs only its module's
`build` (compile and unit tests), uploads that module's JAR and test reports,
and never publishes. Game tests need a desktop session and run locally, as
before. `protocol.yml` uploads only test reports: the protocol library is
not a deliverable on its own. `server.yml` also runs the companion's headless
server game tests (no display needed), and `qol.yml` watches
`libs/protocol/**` too, because QoL nests the library. `paper.yml` (SC4)
builds and unit-tests the Paper plugin and compiles its development-only
benchmarks; it also watches `libs/protocol/**`. `settings.yml` builds the
settings library and compiles `tests/settings-runtime`. No workflow runs a
test that needs the Minecraft EULA.

## History

- 2026-11-26, M2.0.1: Java packages simplified from
  `io.github.brener_fregulia.qolunified` to `unified.qol` and from
  `io.github.brener_fregulia.unified.optimizations` to
  `unified.optimizations`. Mod ids, configuration, key bindings and
  translations are unchanged. The Maven group in `gradle.properties` stays
  `io.github.brener_fregulia`; it is a build coordinate, not a package.

Until 2026-11-26 the repository was `brener-fregulia/qol-unified` with a single
Gradle project. It was renamed to `brener-fregulia/Unified` (GitHub keeps
redirects), and the sources moved into `mods/qol` with their history (`git log
--follow`).
