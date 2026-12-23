# Project Unified: Monorepo Architecture

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Structure approved by the Product Owner on 2026-11-26 (monorepo foundation
brief).

## Products

Since R1 (2026-12-08; [consolidation discovery](../discovery/unified-consolidation-java-rust.md)
Q-R1, Q-R2) the client is **one product**. The former mods are its components;
the per-mod table approved on 2026-11-26 is superseded and kept in Git history.

| Product | Mod / plugin id | Gradle projects | State |
| --- | --- | --- | --- |
| **Unified** (Unified Client) | `unified_client` | `:client:common`, `:client:fabric`, `:client:neoforge` (interim) | Fabric production JAR; components QoL (11 features, Inventory Tabs experimental), Optimizations (Fast IP Ping, FastQuit), Settings |
| Unified Server Fabric | `unified_server` | `:mods:server` | Optional companion; unchanged until server consolidation |
| Unified Server Paper | `UnifiedServer` | `:plugins:paper` | Optional companion; unchanged |
| Unified: Graphics | — | not created | Future component of the client; [discovery](../discovery/unified-graphics-rust-vulkan.md) |

All Gradle projects (`settings.gradle.kts`, 2026-12-08, after R1: 9 leaf projects, was 11):

| Project | Artifact | Runtime | Language | Main dependencies | Distributed |
| --- | --- | --- | --- | --- | --- |
| `:client:common` | none (sources and classes for the adapters) | Client | Java | Vanilla Minecraft only (Loom, client-only JAR) | Never on its own |
| `:client:fabric` | `unified-client-<v>.jar`, Fabric mod `unified_client` | Client | Java | Fabric API; compiles `:client:common` and `:libs:core` sources; nests `:libs:protocol` | `dist/` |
| `:client:neoforge` | `unified-client-neoforge-<v>.jar`, NeoForge mod `unified_client` (Settings only) | Client | Java + the common classes | NeoForge (ModDevGradle) | Never (interim, R1–R3) |
| `:libs:protocol` | `unified-protocol-<v>.jar`, plain JAR | Any JVM | Java | JDK only | Never on its own (nested or bundled) |
| `:libs:core` (MV1) | none (sources compiled into the products that use them: the client compiles them like `:client:common`) | Any Minecraft target, Java 21 floor | Java (`--release 21`) | Gson, SLF4J and JSpecify at the versions Minecraft 1.21.11 ships (compile-only) | Never on its own |
| `:libs:release` (UPD1) | none (maintainer tool, `installDist`) | Release metadata, signing, verification ([procedure](../development/release-metadata.md)) | Java (`--release 21`) | `:libs:core`, Gson | Never |
| `:server:common` | `unified-server-common-<v>.jar`, library mod `unified_server_common` (SC8) | Integrated and dedicated servers | Java | Vanilla Minecraft (server-only JAR) and the protocol; no Fabric API, no Mixin | Never on its own: nested in the client and Unified Server Fabric (one copy at run time) |
| `:mods:server` | `unified-server-fabric-<v>.jar` (distributed as the fallback `unified-server-<v>-fabric.jar`; R4-S1 universal `unified-server-<v>.jar` from `:server:universal`), Fabric mod `unified_server` (`environment: "*"`) | Fabric server, integrated server | Java | Fabric networking and lifecycle APIs; nests `:libs:protocol` | `dist/server/` |
| `:plugins:paper` | `unified-server-paper-<v>.jar` (distributed as the fallback `unified-server-<v>-paper.jar`), Paper plugin `UnifiedServer` | Paper server | Java | `paper-api` (compile-only); bundles `:libs:protocol` classes | `dist/server/` |
| `:tests:settings-runtime` | none | Development client | Java | Fabric client game-test API; the real client JAR | Never |
| `:tests:recipe-viewers` (RV2, RV3) | none | Development client, local only: no workflow builds it | Java | Fabric client game-test API; the real client JAR; `compileOnly` JEI and REI API artifacts. The `rv3` acceptance cases ([record](../discovery/rm3-recipe-viewers.md)) | Never |
| `:tests:settings-neoforge-runtime` | none (test mod with a synthetic Settings provider) | NeoForge development or packaged client | Java | NeoForge, `:client:neoforge` | Never |
| `:tests:server-runtime` | none | Development client (+ a downloaded Paper server for the Paper scenarios) | Java | Fabric client game-test API; client, Fabric companion and Paper plugin JARs | Never |

The client components keep their former mod ids as **component ids**
(`qol_unified`, `unified_optimizations`), and with them their configuration
directories, translation keys, asset namespaces, Mixin configuration names
and key-binding names, so no preference changes
([client README](../../client/README.md#upgrading-from-the-separate-unified-mods)).

## Layout

```text
Unified/
├── client/               Unified Client (README.md, CHANGELOG.md, gradle.properties: the client version)
│   ├── common/           bootstrap (unified.client) and Settings (unified.settings); no loader API
│   ├── fabric/           production JAR: Fabric adapter, QoL, Optimizations (src/main, src/test, src/devFixtures, src/gametest, src/dnsprobe)
│   ├── neoforge/         interim NeoForge adapter (Settings only, not distributed)
│   └── history/          frozen QoL, Optimizations and Settings changelogs
├── mods/
│   └── server/           Unified Server Fabric, optional server companion (src/main, src/test, src/gametest)
├── plugins/
│   └── paper/            Unified Server Paper, optional server companion as a Paper plugin (src/main, src/test; dev-only src/benchmark, src/adapterBenchmark)
├── server/
│   └── common/           Unified Server Common (SC8): vanilla-only companion core shared by the client's integrated-server host and Unified Server Fabric
├── libs/
│   ├── core/             Unified Core: configuration, versions and shared rules, compiled into the client
│   ├── protocol/         Unified Protocol (Library), plain Java; optional server companion wire contract
│   ├── updates/          Unified Updates (Library), UPD2: signed manifest verification and the opt-in update check
│   └── release/          release metadata signing and the maintainer's tool (UPD1), never distributed
├── tests/
│   ├── settings-runtime/ development-only Settings game test with the real client JAR
│   ├── recipe-viewers/   development-only JEI and REI acceptance cases (RV3)
│   ├── settings-neoforge-runtime/ development-only NeoForge Settings smoke test mod
│   ├── packaged/         local packaged-install runners (real loader installers, offline launcher)
│   └── server-runtime/   development-only companion runtime tests (client and server JARs)
├── spikes/               disposable experiments, separate Gradle builds
├── docs/                 documentation (index: docs/README.md)
├── gradle/verification/  packaging guard (ArchiveVerifier, negative tests)
├── .github/workflows/    client, protocol, server, paper, dist, spikes, ci-triggers
├── .github/scripts/      check_workflow_triggers.py (trigger matrix, standard-library Python)
├── settings.gradle.kts   includes the projects
├── build.gradle.kts      declares the plugins once; collects and verifies dist/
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
>
> **R1 implemented (2026-12-08):** the client part is done: one client mod,
> `unified_client`. The **Independence** and **One shared library** rules
> below no longer apply to the client: QoL and Optimizations are packages of
> one mod (their import direction is enforced by `ComponentBoundariesTest`),
> and Settings is an internal system, not a nested library. The Kotlin rules
> stay until R2.
>
> **R2 complete (R2.1–R2.4, 2026-12-09):** every Unified source is Java
> (Optimizations, QoL, Settings); no production project applies the Kotlin
> Gradle plugin; the client requires neither Fabric Language Kotlin nor
> Kotlin for Forge, and the production client JAR contains no Kotlin class,
> reference, module file or Kotlin dependency declaration (enforced by
> `verifyDist`). The **Languages** and **Kotlin runtime** rules below are
> historical (superseded). Do not add Kotlin.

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
- **Versions.** Each product's `gradle.properties` sets its own `mod_version`
  and `archives_base_name` (`client/gradle.properties` for the client). The
  root has no mod version. Tags are namespaced (`client/v…`, `server/v…`,
  Q-R4); see [versioning](../development/versioning.md).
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
- **Languages (superseded by MDA-R0 and R2; current policy: Java 25 and
  Rust, Gradle Kotlin DSL for build scripts).** *Historical:* [Approved
  2026-11-26, M2.0.2] Kotlin is preferred for new
  feature logic, configuration models and UI code. Java stays for Mixins
  (Mixin classes must be Java) and for low-level integrations where it is
  simpler. Existing Java code is not converted automatically. Both languages
  share one Java 25 toolchain and call each other freely. Sources:
  `src/<set>/java/` and `src/<set>/kotlin/` in the same packages.
- **Kotlin runtime (superseded by R2.4, 2026-12-09: no Unified project
  compiles Kotlin or needs its runtime; the historical spikes under
  `spikes/` pin their own Kotlin).** *Historical:* Kotlin `2.4.21` compiles the Kotlin modules (QoL,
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
| The client | `./gradlew :client:common:build :client:fabric:build :client:neoforge:build` |
| Client unit tests only | `./gradlew :client:common:test :client:fabric:test` |
| A client game test | `./gradlew :client:fabric:runGameTestZoom` (any `runGameTest<Scenario>`, also `Fastquit`, `Fastipping`) |
| Development client | `./gradlew :client:fabric:runClient` |
| Settings on NeoForge (interim) | `./gradlew :tests:settings-neoforge-runtime:runClient` (development client); `tests/packaged/settings.sh` (real installs) |
| Unified Protocol library | `./gradlew :libs:protocol:build` |
| Settings with the production client JAR | `./gradlew :tests:settings-runtime:runGameTestClient` |
| Unified Server Common | `./gradlew :server:common:build` |
| Unified Server Fabric | `./gradlew :mods:server:build`, server game tests `./gradlew :mods:server:runGameTestServer` |
| Unified Server Paper | `./gradlew :plugins:paper:build` |
| Unified Server Paper benchmarks (SC4.1, development only) | `./gradlew :plugins:paper:runAdapterBenchmark` (offline, no server); `./gradlew :tests:server-runtime:runPaperBenchmark` (real Paper server, only where a person accepted the EULA in `tests/server-runtime/build/run-paper/`) |
| Server companion runtime tests | `./gradlew :tests:server-runtime:runGameTestCompanion` (also `QolOnly`, `ServerOnly`; `Paper`, `PaperNoQol` start a real Paper server and run only where a person accepted the EULA in `tests/server-runtime/build/run-paper/`) |

JARs: `<module>/build/libs/`; production JARs are collected in `dist/` and
`dist/server/` by `./gradlew build` or `collectJars` ([README](../../README.md#dist)).

Every game run above obeys the development resource limits
([AGENTS.md](../../AGENTS.md#development-resource-limits-approved-2026-12-08)):
one game at a time per build (`-Punified.test.maxInstances=2|3` for more),
at most 3 test instances on the machine (the launch waits), 30 FPS for
clients, orphaned test instances stopped before a launch, and automated runs
time out after 30 minutes (`-Punified.test.timeoutMinutes=N`).

## CI

One workflow per product or library. Each runs only its projects' `build`
(compile and unit tests), uploads the JAR and test reports, and never publishes.
Game tests need a desktop session and run locally, as before. `protocol.yml`
uploads only test reports: the protocol library is not a deliverable on its
own. `server.yml` also runs the companion's headless server game tests (no
display needed). `paper.yml` (SC4) builds and unit-tests the Paper plugin and
compiles its development-only benchmarks. `client.yml` (R1, replacing
`qol.yml`, `optimizations.yml` and `settings.yml` with the same coverage)
builds and unit-tests `:client:common`, `:client:fabric` (including its
development source sets) and `:client:neoforge`, compiles
`tests/settings-runtime` and builds the NeoForge test mod. No workflow runs a
test that needs the Minecraft EULA. On push and pull request no workflow opens
a game window. This is the Quick profile of the
[local-first validation profiles](autonomous-acceptance.md#local-first-validation-profiles-po-direction-2026-12-12)
(PO direction, 2026-12-12). `client.yml` also has AT2/AT3 Linux (Xvfb) and
Windows acceptance jobs that run only from `workflow_dispatch`, and the
trigger checker rejects any acceptance job that would run on push. The R1
evaluation of an optional Xvfb smoke job (Q-R12) is in the
[consolidation discovery](../discovery/unified-consolidation-java-rust.md#20-r1-implementation-record).

### Triggers (2026-12-08, R1)

Every module workflow runs on `push` to `main`, on `pull_request` and on
`workflow_dispatch`, with the same positive `paths` list for both events:

| Workflow | Own paths | Library and runtime-test paths |
| --- | --- | --- |
| `client.yml` | `client/**` | `libs/protocol/**`, `libs/core/**`, `libs/updates/**`, `libs/release/**`, `server/common/**`, `tests/settings-runtime/**`, `tests/settings-neoforge-runtime/**`, `tests/server-runtime/**` |
| `protocol.yml` | `libs/protocol/**` | none |
| `server.yml` | `mods/server/**`, `server/common/**` | `libs/protocol/**`, `libs/updates/**`, `libs/core/**`, `tests/server-runtime/**` |
| `paper.yml` | `plugins/paper/**` | `libs/protocol/**`, `libs/updates/**`, `libs/core/**`, `tests/server-runtime/**` |

Each list also contains the shared build files (`settings.gradle.kts`, root
`build.gradle.kts`, root `gradle.properties`, `gradle/**`, `gradlew`,
`gradlew.bat`), so a change to any of them runs all four, and the workflow's
own file. The list ends with `'!**/*.md'`.

`dist.yml` (R1a, 2026-12-08) is not a module workflow: it collects and
verifies `dist/` with the [packaging guard](../development/packaging-guard.md)
and runs its negative tests. It watches every module that ships in `dist/`
(`client` except `client/neoforge`, `mods/server`, `plugins/paper`,
`libs/protocol`, `libs/core`, `libs/updates` with the trusted release keys,
`server/common`), the
shared build files (including the guard in `gradle/verification/`) and its
own file, and ends with `'!**/*.md'`. `spike-multiloader.yml` also watches
`gradle/verification/**`, because the universal spike reuses the guard.

- **Why libraries propagate.** The lists follow the Gradle declarations: the
  client and Unified Server Fabric nest, and Unified Server Paper bundles,
  Unified Protocol. A library change can break a consumer's compilation or
  tests, so it runs the library's workflow and every consumer's; a
  server-only change never builds the client. `tests/settings-runtime`
  exercises the client JAR; `tests/server-runtime` exercises the client,
  Unified Server Fabric and Unified Server Paper. Both are configured by every build, so their changes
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
  choose the workflow, *Run workflow*, or `gh workflow run client.yml --ref main`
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

### Actions (CI1, 2026-12-11)

Build workflows pin actions by major tag, use GitHub-hosted runners and
grant `contents: read`. After the CI1 audit Java and Gradle workflow
actions run on Node.js 24, with no runtime override:

| Action | Version | Notes |
| --- | --- | --- |
| `actions/checkout` | `@v7` (v7.0.1) | Unchanged |
| `actions/setup-java` | `@v6` (v6.3.0) | Unchanged; Java 25 |
| `gradle/actions/setup-gradle` | `@v6` (v6.4.1) | Unchanged; caching as before |
| `actions/upload-artifact` | `@v7` (v7.0.2), from `@v4` | `@v4` ran on Node.js 20 (deprecated, forced onto Node.js 24 with a warning). v5–v7: Node.js 24, runner ≥ 2.327.1, ESM, new `archive` input (default `true`, so zipped uploads are unchanged). Names, paths, `if-no-files-found` and the repository's default retention (90 days) are unchanged |

No workflow downloads artifacts (`actions/download-artifact` is not used).
The Mod Menu dependency resolves only from the Terraformers repository
(`exclusiveContent` in `client/fabric/build.gradle.kts`, FR1.1), so a Maven
Central rate limit cannot fail a build that configures the client.

### Website (RM1)

The path-aware [website workflow](../../.github/workflows/website.yml)
uses `checkout@v7`, `setup-node@v7` with Node 24,
`upload-pages-artifact@v5` (composite with Node 24 upload-artifact) and
`deploy-pages@v5` (Node 24). Website validation is independent of Gradle.
The Pages deployment job runs only on public canonical `main`, uses the
`github-pages` environment and grants `pages: write` and `id-token: write`.
See the [website guide](../../website/README.md#deployment).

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

On 2026-12-08 (R1) `mods/qol`, `mods/optimizations` and `libs/settings` moved
into `client/` (one product, `unified_client`) with their history: the
sources with `git mv`, so `git log --follow` still finds them.

## RM3 / MV0 / AT0 (2026-12-11)

The module table describes the default 26.3 build. [MV2.1](multi-version-client.md#mv21-fabric-client-approved-2026-12-12)
also builds the Fabric client for 26.4 with `-Punified.mc=26.4`;
[MV2.2](multi-version-client.md#mv22-adapter-consolidation-approved-2026-12-12)
adds Unified Server Fabric to that target. Version-specific adapter
classes live in `targets/mc26_3/` and `targets/mc26_4/` (`client/java`,
`client/test-java`, `server/java`); the build compiles the selected
target's directory.
[RM3](../development/release-plan.md#2-first-release-scope) expands the
client target. [MV0](multi-version-client.md) proposes shared feature
sources with version and loader adapters. [AT0](autonomous-acceptance.md)
proposes a shared scenario contract and isolated runtime adapters.
Production layouts and commands require an approved implementation brief.


### AT1 runner

The [acceptance runner guide](../../tests/acceptance/README.md) documents
the manifest, real production Settings JAR test, Sound Control test and
runner probes. The shared Java evidence helper compiles only into the
Fabric development fixtures and Settings runtime test source sets.
