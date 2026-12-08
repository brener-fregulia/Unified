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

All Gradle modules (`settings.gradle.kts`, verified 2026-12-08):

| Module | Artifact | Runtime | Language | Main dependencies | Distributed |
| --- | --- | --- | --- | --- | --- |
| `:mods:qol` | `unified-qol-<v>.jar`, Fabric mod `qol_unified` | Client | Java + Kotlin | Fabric API, Fabric Language Kotlin; nests `:libs:settings`, `:libs:protocol` | `dist/` |
| `:mods:optimizations` | `unified-optimizations-<v>.jar`, Fabric mod `unified_optimizations` | Client | Java + Kotlin | Fabric lifecycle events, Fabric Language Kotlin; nests `:libs:settings` | `dist/` |
| `:libs:settings:common` | none (sources and classes for the adapters) | Client | Kotlin | Vanilla Minecraft only (Loom, client-only JAR) | Never on its own |
| `:libs:settings:fabric` | `unified-settings-<v>.jar`, Fabric mod `unified_settings` | Client | Kotlin | Fabric key-mapping, screen and lifecycle APIs, Fabric Language Kotlin | Nested; inspection copy in `dist/` |
| `:libs:settings:neoforge` | `unified-settings-neoforge-<v>.jar`, NeoForge mod `unified_settings` | Client | Java + the common Kotlin classes | NeoForge (ModDevGradle), Kotlin for Forge | Not yet (MDA1c; nested by a future NeoForge mod) |
| `:libs:protocol` | `unified-protocol-<v>.jar`, plain JAR | Any JVM | Java | JDK only | Never on its own (nested or bundled) |
| `:mods:server` | `unified-server-fabric-<v>.jar`, Fabric mod `unified_server` (`environment: "*"`) | Fabric server, integrated server | Java | Fabric networking and lifecycle APIs; nests `:libs:protocol` | `dist/server/` |
| `:plugins:paper` | `unified-server-paper-<v>.jar`, Paper plugin `UnifiedServer` | Paper server | Java | `paper-api` (compile-only); bundles `:libs:protocol` classes | `dist/server/` |
| `:tests:settings-runtime` | none | Development client | Java | Fabric client game-test API; the real client JARs | Never |
| `:tests:settings-neoforge-runtime` | none (test mod nesting the NeoForge Settings JAR) | NeoForge development or packaged client | Java | NeoForge, Kotlin for Forge | Never |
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
│   ├── settings/         Unified Settings (Library), nested into each mod: common/, fabric/, neoforge/ (README.md)
│   └── protocol/         Unified Protocol (Library), plain Java; optional server companion wire contract
├── tests/
│   ├── settings-runtime/ development-only runtime game tests with the real JARs
│   ├── settings-neoforge-runtime/ development-only NeoForge Settings smoke test mod
│   ├── packaged/         local packaged-install runners (real loader installers, offline launcher)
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
├── .github/workflows/    one workflow per module, plus ci-triggers (path-filter check)
├── .github/scripts/      check_workflow_triggers.py (trigger matrix, standard-library Python)
├── settings.gradle.kts   includes the modules
├── build.gradle.kts      aggregator only: declares Loom once
├── gradle.properties     shared Minecraft, Loader, Loom, Fabric API, JUnit versions
└── gradlew, gradle/      the single Gradle wrapper
```

## Rules [Approved 2026-11-26]

> **Direction changed by MDA-R0 [Approved 2026-12-08]:** one Unified client
> JAR per loader (QoL, Optimizations, Graphics as internal components,
> Settings as an internal system) and one optional server JAR per platform;
> **Java 25 is the only long-term JVM language** and new JVM code is written
> in Java; existing Kotlin is legacy migration work. The rules below still
> describe the current build until each migration step is approved
> ([consolidation discovery](../discovery/unified-consolidation-java-rust.md),
> affected rules in its §18).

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
| Unified Settings library | `./gradlew :libs:settings:build` (common, Fabric and NeoForge projects) |
| Unified Settings on NeoForge | `./gradlew :tests:settings-neoforge-runtime:runClient` (development client); `tests/packaged/settings.sh` (real installs, [README](../../libs/settings/README.md#build-and-test)) |
| Unified Protocol library | `./gradlew :libs:protocol:build` |
| Installation-scenario runtime tests | `./gradlew :tests:settings-runtime:runGameTestQolOnly` (also `OptimizationsOnly`, `Both`) |
| Unified Server Fabric | `./gradlew :mods:server:build`, server game tests `./gradlew :mods:server:runGameTestServer` |
| Unified Server Paper | `./gradlew :plugins:paper:build` |
| Unified Server Paper benchmarks (SC4.1, development only) | `./gradlew :plugins:paper:runAdapterBenchmark` (offline, no server); `./gradlew :tests:server-runtime:runPaperBenchmark` (real Paper server, only where a person accepted the EULA in `tests/server-runtime/build/run-paper/`) |
| Server companion runtime tests | `./gradlew :tests:server-runtime:runGameTestCompanion` (also `QolOnly`, `ServerOnly`; `Paper`, `PaperNoQol` start a real Paper server and run only where a person accepted the EULA in `tests/server-runtime/build/run-paper/`) |

JARs: `<module>/build/libs/`; production JARs are collected in `dist/` and
`dist/server/` by `./gradlew build` or `collectJars` ([README](../../README.md#dist)).

## CI

One workflow per module. Each runs only its module's `build` (compile and
unit tests), uploads that module's JAR and test reports, and never publishes.
Game tests need a desktop session and run locally, as before. `protocol.yml`
uploads only test reports: the protocol library is not a deliverable on its
own. `server.yml` also runs the companion's headless server game tests (no
display needed). `paper.yml` (SC4) builds and unit-tests the Paper plugin and
compiles its development-only benchmarks. `settings.yml` builds the settings
library (common, Fabric, NeoForge), compiles `tests/settings-runtime` and
builds the NeoForge test mod. No workflow runs a test that
needs the Minecraft EULA.

### Triggers (2026-12-07)

Every module workflow runs on `push` to `main`, on `pull_request` and on
`workflow_dispatch`, with the same positive `paths` list for both events:

| Workflow | Own paths | Library and runtime-test paths |
| --- | --- | --- |
| `qol.yml` | `mods/qol/**` | `libs/settings/**` except `libs/settings/neoforge/**`, `libs/protocol/**`, `tests/settings-runtime/**`, `tests/server-runtime/**` |
| `optimizations.yml` | `mods/optimizations/**` | `libs/settings/**` except `libs/settings/neoforge/**`, `tests/settings-runtime/**` |
| `settings.yml` | `libs/settings/**` | `tests/settings-runtime/**`, `tests/settings-neoforge-runtime/**` |
| `protocol.yml` | `libs/protocol/**` | none |
| `server.yml` | `mods/server/**` | `libs/protocol/**`, `tests/server-runtime/**` |
| `paper.yml` | `plugins/paper/**` | `libs/protocol/**`, `tests/server-runtime/**` |

Each list also contains the shared build files (`settings.gradle.kts`, root
`build.gradle.kts`, root `gradle.properties`, `gradle/**`, `gradlew`,
`gradlew.bat`), so a change to any of them runs all six, and the workflow's
own file. The list ends with `'!**/*.md'`.

`dist.yml` (R1a, 2026-12-08) is not a module workflow: it collects and
verifies `dist/` with the [packaging guard](../development/packaging-guard.md)
and runs its negative tests. It watches every module that ships in `dist/`
(`mods/qol`, `mods/optimizations`, `mods/server`, `plugins/paper`,
`libs/settings` except `libs/settings/neoforge`, `libs/protocol`), the
shared build files (including the guard in `gradle/verification/`) and its
own file, and ends with `'!**/*.md'`. `spike-multiloader.yml` also watches
`gradle/verification/**`, because the universal spike reuses the guard.

- **Why libraries propagate.** The lists follow the Gradle declarations: QoL
  nests Unified Settings and Unified Protocol (`include`), Optimizations
  nests Unified Settings, Unified Server Fabric nests and Unified Server Paper
  bundles Unified Protocol, and both mods read `libs/settings/gradle.properties`
  for their dependency range. A library change can break a consumer's
  compilation or tests, so it runs the library's workflow and every
  consumer's. `tests/settings-runtime` exercises the QoL and Optimizations
  JARs; `tests/server-runtime` exercises QoL, Unified Server Fabric and
  Unified Server Paper. Both are configured by every build, so their changes
  run the workflows of the modules they exercise.
- **Why Markdown is skipped.** GitHub applies path patterns in order and the
  last match decides, so the final `'!**/*.md'` removes every Markdown file
  (README, AGENTS, `docs/**`, module READMEs and changelogs) after the
  inclusions. A workflow still runs when the same push or pull request also
  changes a non-Markdown file it watches: the exclusion only drops the
  Markdown files from the decision. Files under `docs/` that are not Markdown
  (for example benchmark data) are not in any list, so they never trigger a
  build either. Resources, translations, `fabric.mod.json`, Mixin
  configurations, test fixtures and module `gradle.properties` are not
  Markdown and keep triggering their module.
- **Not watched by module workflows:** `spikes/` (separate builds that are not
  part of the root build), `tests/packaged/` (local packaged-install runners
  that need a desktop session), `.gitignore`, `.gitattributes`.
- **Spike workflows (MDA1a, 2026-12-08).** Two development-only spikes have
  narrow workflows of their own, triggered only by their own directory and
  workflow file (Markdown excluded), never by root build files:
  `spike-multiloader.yml` (`spikes/multiloader/**`: compiles both common
  variants and both loader adapters, unit tests, static dedicated-server
  check, Settings seam prototype reading `libs/settings`; no game run, the
  MDA1b packaged installs are local only) and `spike-native-ffm.yml` (`spikes/native-ffm/**`:
  Rust crate tests on Linux and Windows MSVC, Java 25 FFM tests against the
  Rust and C libraries on Linux). `spikes/unified-settings-nesting` stays
  unwatched.
- **`ci-triggers.yml`** runs `python3 .github/scripts/check_workflow_triggers.py`
  (standard library only, seconds, no Gradle) when anything in
  `.github/workflows/` or `.github/scripts/` changes. The script reads the
  real workflow files, applies GitHub's path-filter semantics (`*`, `**`,
  ordered `!` exclusions) and checks a matrix of changed-file sets, including
  multi-file commits, deletions and renames, plus every tracked file in the
  repository (no Markdown file triggers a build; every other file of a module
  triggers its module). Run it locally after editing a trigger and extend its
  `MATRIX` when adding a module or a path.
- **Manual runs.** Every workflow keeps `workflow_dispatch`: Actions tab,
  choose the workflow, *Run workflow*, or `gh workflow run qol.yml --ref main`
  (likewise for the others). Path filters do not apply to manual runs.

### GitHub Actions behavior and limitations

- **Push diffs cover the whole push.** For a push GitHub compares the previous
  and the new head of the branch, so a Markdown-only commit pushed together
  with code commits runs the workflows the code commits need. Only a push (or
  pull request) whose changes are all Markdown or unwatched files runs none.
- **Deletions and renames** are changed files: deleting a watched file runs
  its workflow; a rename is assumed to count both its old and new path
  (conservative; the checker models it that way).
- **Diff limits.** GitHub evaluates at most the first 300 changed files of a
  diff, and runs path-filtered workflows unconditionally when it cannot
  compute the diff (for example more than 1,000 commits in a push). Very large
  changes can therefore run more, or, beyond 300 files, fewer workflows than
  the table says; use `workflow_dispatch` after such a change.
- **Required checks.** `main` has no branch protection or rulesets (checked
  2026-12-07), so a skipped workflow blocks nothing. If a module workflow is
  ever made a required status check, a pull request that does not touch its
  paths would wait forever in *Pending*; before requiring it, add an
  always-running gate job (no `paths` filter, decides with a changed-files
  step whether to build) or require only such a gate. That change needs the
  PO's approval.
- **Markdown inside sources.** A `.md` file placed under a module's `src/`
  would not trigger a build on its own. None exists today; if one is ever
  packaged as a resource, add an explicit inclusion after the exclusion.
- **`tests/server-runtime` sources are not compiled in CI.** Its changes run
  the server, Paper and QoL builds, which configure its build script but do
  not compile its Java sources; the scenarios run locally (pre-existing gap).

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
