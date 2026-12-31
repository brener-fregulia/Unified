# Discovery MDA-R0: consolidated Unified client and server, Java 25 and Rust

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Discovery of 2026-12-08 (brief "MDA-R0: Architecture Simplification &
Java/Rust Consolidation"), started at `1347388` (= `origin/main`).
**Discovery and planning only**: no production module, build file, mod id,
`dist/` entry, version, tag or release changed. No spike was needed; two
small static checks of cached loader JARs are recorded in §6.4.

Evidence labels as in the [MDA0 discovery](multiloader-rust-first.md):
**Verified** (checked first-hand here, with the date), **Inferred**
(reasoned from verified facts, not run), **Unverified**.

This document revises, and does not repeat, the
[MDA0–MDA1c discovery](multiloader-rust-first.md) and the
[multi-loader/native proposal](../architecture/multiloader-native-architecture.md).
Those stay as historical records; §18 says which of their decisions still
hold.

> **2026-12-10 (RM0):** the official [roadmap](../../ROADMAP.md) and the
> [release plan](../development/release-plan.md) supersede the post-R2.3
> sequence of §24.10 and the Inventory Tabs classification of §10.1
> (now Internal / Development from R3). Record in §27.

## Contents

0. [Approved product direction](#0-approved-product-direction-approved-2026-12-08)
1. [Current module inventory](#1-current-module-inventory)
2. [Kotlin inventory](#2-kotlin-inventory)
3. [Runtime dependency inventory](#3-runtime-dependency-inventory)
4. [Proposed simplified architecture](#4-proposed-simplified-architecture)
5. [Client and server artifact strategy](#5-client-and-server-artifact-strategy)
6. [Mod identity migration](#6-mod-identity-migration)
7. [Settings simplification](#7-settings-simplification)
8. [Java migration strategy](#8-java-migration-strategy)
9. [Build-profile design](#9-build-profile-design)
10. [Feature maturity policy](#10-feature-maturity-policy)
11. [Production exclusion strategy](#11-production-exclusion-strategy)
12. [NeoForge implications](#12-neoforge-implications)
13. [Server implications](#13-server-implications)
14. [Native, graphics and FSR implications](#14-native-graphics-and-fsr-implications)
15. [CI simplification](#15-ci-simplification)
16. [Risks and rollback](#16-risks-and-rollback)
17. [Ordered migration milestones](#17-ordered-migration-milestones)
18. [Superseded and affected decisions](#18-superseded-and-affected-decisions)
19. [Product Owner decisions required](#19-product-owner-decisions-required)

## 0. Approved product direction [Approved 2026-12-08]

Recorded as stated in the MDA-R0 brief; not inferred. It supersedes the
strategy of separate QoL, Optimizations and Settings artifacts each migrated
to NeoForge on its own (MDA1, [§21.5](multiloader-rust-first.md#215-next-migration-proposed)).

| Area | Decision |
| --- | --- |
| Distribution | One Unified **client** JAR per mod loader (Fabric, NeoForge); one optional Unified **server** JAR per server platform (Fabric, NeoForge, Paper). QoL, Optimizations and Graphics are internal client components; Settings is an internal client system; Protocol stays internal; server companions stay optional. Internal architecture must permit a future split if genuinely necessary. |
| Languages | Rust-First, not Rust-only. **Java 25 is the only long-term JVM implementation language**; Kotlin is legacy migration work. Native code is not mandatory for any feature. Gradle Kotlin DSL scripts may stay. Shader languages and other necessary DSLs are allowed. |
| Development | CachyOS is the primary environment; Windows stays supported, with regression checks at later checkpoints; no virtualization for hypothetical testing. All existing features and user preferences are preserved. |
| Priorities | The PO is the primary user: practical installation, maintainability, low overhead and development simplicity over hypothetical external consumers. Explicit development, preview and production builds. |

Immediate consequence: **new JVM code is written in Java** from now on;
existing Kotlin is not touched until its migration step (§8).

## 1. Current module inventory

Verified at `1347388` (2026-12-08), from `settings.gradle.kts` and the
build scripts. No git tag exists, so **no artifact has ever been released**;
the only installs are the PO's own (Verified, `git tag` empty).

| Gradle project | Artifact / mod id | Side | Loader | Distributed |
| --- | --- | --- | --- | --- |
| `:mods:qol` | `unified-qol-<v>.jar`, `qol_unified` | Client | Fabric | `dist/`; nests Settings and Protocol |
| `:mods:optimizations` | `unified-optimizations-<v>.jar`, `unified_optimizations` | Client | Fabric | `dist/`; nests Settings |
| `:libs:settings:common` | none (classes for the adapters) | Client | none (Loom, client-only vanilla JAR) | no |
| `:libs:settings:fabric` | `unified-settings-1.3.0.jar`, `unified_settings` | Client | Fabric | nested; inspection copy in `dist/` |
| `:libs:settings:neoforge` | `unified-settings-neoforge-1.3.0.jar`, `unified_settings` | Client | NeoForge | no (MDA1c) |
| `:libs:protocol` | `unified-protocol-0.1.0-SNAPSHOT.jar` | any JVM | none | nested / bundled only |
| `:mods:server` | `unified-server-fabric-<v>.jar`, `unified_server` | Server + integrated | Fabric | `dist/server/` |
| `:plugins:paper` | `unified-server-paper-<v>.jar`, plugin `UnifiedServer` | Server | Paper | `dist/server/` |
| `:tests:settings-runtime`, `:tests:settings-neoforge-runtime`, `:tests:server-runtime` | none | dev clients | Fabric / NeoForge | never |
| `spikes/multiloader`, `spikes/native-ffm`, `spikes/unified-settings-nesting` | separate builds | — | — | never |

Eleven leaf projects in the root build (plus five container projects), three
client JARs, two server JARs, two nested libraries, nine CI workflows.
Entry points and loader coupling are unchanged since
[MDA0 §2](multiloader-rust-first.md#2-current-architecture-inventory):
QoL 18 files touch Fabric API, 26 client Mixins; Optimizations 5 Mixins;
server 1 accessor Mixin; Settings loader code only in its two adapters.

## 2. Kotlin inventory

Verified 2026-12-08 by counting `src/<set>/kotlin` and `src/<set>/java`
files and lines (`wc -l`, comments and blank lines included).

### 2.1 Source counts per component

| Component | Kotlin main | Kotlin test | Java main | Java other source sets |
| --- | ---: | ---: | ---: | --- |
| QoL (`mods/qol`) | 14 files / 1,162 lines | 0 | 190 / 16,663 | test 60 / 7,198; devFixtures 17 / 8,194 |
| Optimizations (`mods/optimizations`) | 9 / 616 | 6 / 401 | 7 / 186 | test 1 / 67; gametest 1 / 320; dnsprobe 1 / 50 |
| Settings common (`libs/settings/common`) | 14 / 1,921 | 4 / 436 | 0 | test 1 / 47 |
| Settings Fabric adapter | 2 / 77 | 0 | 0 | — |
| Settings NeoForge adapter | 0 | 0 | 2 / 163 | — |
| Protocol, server Fabric, Paper | 0 | 0 | 53 / 3,454 | tests, game tests, benchmarks, runtime tests: all Java |
| **Production total** | **39 / 3,776** | **10 / 837** | **252 / 20,466** | |
| Spikes (`spikes/multiloader`) | 5 files | — | — | separate build, not production |

Production Kotlin is **about 16 % of production JVM lines**, concentrated in
Settings (53 % of all Kotlin main lines). Every Mixin, every loader
entry point except Settings' Fabric adapter, the protocol and both server
companions are already Java.

### 2.2 Kotlin language features used (production main)

Counted with `grep`; "≈" marks regex counts that may include a few false
positives.

| Feature | Settings | QoL | Optimizations | Java 25 equivalent |
| --- | ---: | ---: | ---: | --- |
| Coroutines | 0 | 0 | 0 | — |
| kotlinx.serialization | 0 | 0 | 0 | — (JSON is Gson, from Minecraft) |
| Extension functions declared | 0 | 0 | 0 | — |
| Delegated properties | 1 (`by lazy`) | 0 | 0 | holder idiom or direct init |
| `lateinit` | 0 | 0 | 1 | field + explicit state check |
| Data classes | 9 | 8 | 1 | records |
| Sealed types | 0 | 1 (private `sealed interface`) | 0 | sealed interface + records + `switch` patterns |
| Enum classes | 4 | 11 | 2 | enums |
| `object` / `companion object` | ≈18 | ≈19 | ≈9 | final classes with static members; holder idiom where lazy |
| `@JvmStatic` / `@JvmField` / `@JvmOverloads` | 21 | 38 | 24 | already static from Java: call sites unchanged |
| `internal` | 0 | 5 | 0 | package-private |
| `fun interface` | 1 | 0 | 0 | `@FunctionalInterface` |
| Interface members with defaults (provider contract) | yes | — | — | default methods |
| `inline` / `reified` / `typealias` / value classes | 0 | 0 | 0 | — |
| Stdlib idioms (`listOf`, `let`, `also`, `check`, `require`, `use`, `Pair`) | common | common | common | `List.of`, plain code, explicit exceptions, try-with-resources, small records |

**No Kotlin-only runtime dependency** beyond `kotlin-stdlib` (no
coroutines, no serialization, no reflection). Everything translates
directly; nothing needs a design change except nullability contracts
(§8.2).

### 2.3 Java-facing surface and interop

- Settings API (`unified.settings.api`): implemented by QoL's Java
  `QolSettingsProvider` (`getModuleId()` style, through Kotlin properties)
  and Optimizations' Kotlin provider; referenced by 15 Java files (QoL 5
  main + 4 devFixtures, Optimizations game test 1, NeoForge adapter 2, the
  two runtime tests 3).
- QoL Kotlin types (GUI layout coordinator, search text, Enhanced
  Statistics model, Inventory Tabs logic) are called by about 30 Java main
  files; the `@Jvm*` annotations already give Java static call sites.
- Optimizations Kotlin (`Optimizations`, `OptimizationsConfig`, features)
  is called by its 5 Java main files (Mixins and entry point).
- Interop issues found: none beyond the known ones: Kotlin module names
  must be set explicitly when a source set is compiled by two projects
  (`moduleName` in both Settings projects), and `internal` mangling depends
  on that name (MDA1a §19.7).

## 3. Runtime dependency inventory

What a player installs today besides Minecraft and the loader (Verified from
`fabric.mod.json`, `neoforge.mods.toml` and build scripts):

| Artifact | Required runtime mods | Nested / bundled | Can be eliminated? |
| --- | --- | --- | --- |
| QoL (Fabric) | Fabric API, Fabric Language Kotlin ≥ 1.14.2+kotlin.2.4.21 | `unified_settings` mod, protocol JAR | FLK (after §8); nested Settings mod (§7) |
| Optimizations (Fabric) | Fabric lifecycle events (Fabric API), FLK | `unified_settings` mod | FLK; nested Settings; the separate JAR itself |
| Settings (NeoForge, not distributed) | NeoForge, Kotlin for Forge ≥ 6.5.0 | — | KFF (after §8); the separate mod |
| Unified Server Fabric | Fabric networking + lifecycle (Fabric API) | protocol JAR | nothing; stays as is |
| Unified Server Paper | Paper API (provided) | protocol classes | nothing; stays as is |

Development-only: Kotlin Gradle plugin 2.4.21 in four production projects
(QoL, Optimizations, Settings common and Fabric); `fabric_kotlin_version`,
`kotlinforforge_version`, `kotlin_version` in the root
`gradle.properties`; JUnit (all Java/Kotlin tests).

**After consolidation and the Java migration** a Fabric player installs
Fabric API and one Unified client JAR; a NeoForge player installs one
Unified client JAR. Removed: FLK (8.1 MB, MDA1b §20.11), KFF (7.3 MB), the
nested `unified_settings` mod and its version range, the separate
Optimizations download.

## 4. Proposed simplified architecture

### 4.1 Layout [Proposed]

Minimum change: one client product and one server product, each a
`common` source plus thin loader adapters (the approved Q-MDA1/Q-MDA3
pattern), components as packages, not projects.

```text
Unified/
  client/
    common/      Loom, client-only vanilla JAR: core, Settings, QoL, Optimizations, (Graphics), Mixins
    fabric/      fabric.mod.json, Fabric hooks; compiles common sources with the adapter (MDA1c model)
    neoforge/    neoforge.mods.toml, NeoForge hooks; packages common classes (R4)
  server/
    common/      Loom, server-safe vanilla JAR: payload, CompanionServer, providers, accessor Mixin
    fabric/      today's mods/server adapter part
    neoforge/    new (R4)
    paper/       today's plugins/paper, unchanged code
  libs/protocol/ plain Java, unchanged (shared by client, server, Paper)
  native/        Cargo workspace, only with MDA2b
  tests/         client-runtime (Fabric, NeoForge), server-runtime, packaged/
  spikes/        unchanged until retired (Q-MDA16)
  docs/  dist/
```

| Criterion | Today | Proposed |
| --- | --- | --- |
| Leaf Gradle projects | 11 | 11 at R4 (client 3, server 4, protocol 1, tests 3); 9 after R1 |
| Distributed JARs | 3 client + 2 server (+ inspection copy) | 2 client + 3 server |
| Mod ids on a client | up to 4 (`qol_unified`, `unified_optimizations`, `unified_settings`, `unified_server`) | 1 (+ `unified_server` when the optional companion is installed) |
| Shared code | Settings library mod, protocol library | packages inside `client/common`; protocol library |
| Loader adapters | per mod (Settings only so far) | one per product per loader |
| Minecraft dependency | Loom per mod | Loom `minecraft`-only for each `common`; Loom/MDG per adapter (unchanged rule) |
| Classloading boundaries | client-only vs server JARs per mod | client `common` on the client-only vanilla JAR; server `common` on the server-only JAR (no client class can leak into a dedicated server) |
| IDE | 11 projects, shared source dir for Settings (BL-MDA15) | same pattern, fewer independent modules |
| Native | `libs/native-bridge` planned | a package in `client/common` (§14); no extra project |

**Not proposed:** one Gradle project per feature or per component, one
Rust crate per feature, a `build-logic` convention plugin (still not
justified for two products), a dependency-injection or plugin framework.

**Why packages, not projects, for components:** QoL, Optimizations,
Settings and Graphics ship in one JAR with one Mixin environment and one
loader entry point; physical project isolation would only enforce import
direction, which a small source check can do (§4.3). Separate projects
would multiply Loom configurations and runs for no runtime benefit, and a
future split stays possible because packages and configuration stay
separate.

### 4.2 Module graph [Proposed]

```mermaid
graph TD
  protocol["libs/protocol (Java)"]
  cc["client/common: core, settings, qol, optimizations, graphics"]
  cf["client/fabric"] --> cc
  cn["client/neoforge"] --> cc
  cc --> protocol
  sc["server/common"] --> protocol
  sf["server/fabric"] --> sc
  sn["server/neoforge"] --> sc
  sp["server/paper"] --> protocol
  rust["native/ (Rust cdylib, MDA2b)"] -.loaded at run time by.-> cc
```

### 4.3 Unified Client internals [Proposed]

```mermaid
graph LR
  adapter["loader adapter (fabric / neoforge)"] --> boot["unified.client: ClientBootstrap, ClientPlatform, BuildProfile"]
  boot --> settings["unified.settings (system)"]
  boot --> qol["unified.qol"]
  boot --> opt["unified.optimizations"]
  boot -.later.-> gfx["unified.graphics"]
  qol --> settings
  opt --> settings
  gfx -.-> settings
  qol --> proto["libs/protocol (companion client)"]
```

| Concern | Design |
| --- | --- |
| Client Core | New small package `unified.client`: `ClientBootstrap` (the one start sequence), `ClientPlatform` (loader seam: config dir, `isModLoaded`, dev flag, tick, screens, keys, HUD, tooltip, payloads; MDA0 §4 list), `BuildProfile` (generated constant, §9). Nothing else moves in R1. |
| Lifecycle ownership | The adapter calls `ClientBootstrap.start(platform)` once on the client thread: Settings system, then components in fixed order (Optimizations, QoL, later Graphics), then Settings providers. Shutdown in reverse. One owner, no event bus. |
| Feature registration | Explicit lists, as today: QoL `Features.createRegistry`, Optimizations `OptimizationFeatures.ALL`; the bootstrap lists components explicitly. No discovery, no reflection, no ServiceLoader. |
| Feature identifiers | Unchanged: `food_hud`, `inventory_tabs`, `fast_quit`, … Component ids stay the old mod ids (`qol_unified`, `unified_optimizations`) because Settings stores them (`last_module`) and qualifies search results by them; they are internal and never shown. |
| Configuration ownership | Unchanged files: `config/qol_unified/config.json` (QoL), `config/unified_optimizations/config.json`, `config/unified_settings/config.json` (workspace preferences, experimental gate). A component never reads another's file. |
| Dependency direction | adapter → core → settings ← components; components never import each other; Settings never imports a component (it receives providers). Enforced by a source-scanning unit test (no new library). |
| Runtime eligibility | §10.3: build inclusion, maturity gate, player choice, conflicts, lifecycle. QoL keeps `CoreRuntime`; Optimizations keeps its runtime; unifying them is not needed for consolidation (Q-US8 revision, §18). |
| Error isolation | Each component's start is wrapped: a failure is logged with the component and feature id and disables that component only. Mixins of a failed component stay applied, so their hooks keep checking "active" state (already true: `Optimizations.isActive`, QoL lifecycle). |
| Loader integration | Only adapters import loader APIs; QoL's per-feature `*Hooks` call `ClientPlatform` instead of Fabric API in R4 (MDA0 §2.2). |
| Testability | Common unit tests unchanged (QoL 429, Optimizations 24, Settings 30; MDA1c §21.2); Fabric client game tests unchanged (dev source set); the Settings "QoL only / Optimizations only / Both" runtime scenarios collapse into one product scenario plus the legacy-artifact scenario (§6.4). |
| Protocol client | Stays in QoL (`unified.qol.core.companion`): Target Info is its only consumer. Moves to `unified.client` only when a second component needs it. |
| Compatibility | QoL's `core/compat` (conflict detection) stays in QoL; Optimizations keeps its own conflict list. Shared only when a third user appears. |
| Native Bridge (future) | `unified.client.nativebridge`, loaded on first use, never at startup (MDA0 §7–§8). |

## 5. Client and server artifact strategy

### 5.1 Client JAR options

| Option | What it is | Assessment |
| --- | --- | --- |
| A. Flattened packages and resources under one mod descriptor | One `fabric.mod.json` / `neoforge.mods.toml`, one mod id, every component's classes, assets and Mixin configs in one JAR | **Recommended.** One product identity; no version ranges between internal parts; no JarJar identity issues (MDA1c); smallest metadata. Resource namespaces and Mixin config names can stay as they are (§6). |
| B. Nested libraries | Components as plain JARs inside the client JAR | Nothing gained: a component registers Mixins, keys and screens, which plain nested JARs cannot do on their own; class sharing is already given by A. |
| C. Nested mods | Today's QoL/Optimizations/Settings mods nested in a shell mod | Rejected by the product direction (several identities); keeps version ranges, provider discovery and duplicate-install problems. |
| D. Minimal combination | A for all Unified client code **plus the protocol library nested as today** | **Recommended in practice** (§5.2). |

### 5.2 Why the protocol stays a nested library

On Fabric all mods share one class loader (Knot), and on NeoForge mods are
modules in one layer: if the client JAR and Unified Server Fabric/NeoForge
both **flattened** `unified.protocol.*`, an integrated server with both
installed would see two copies of the same packages (undefined winner on
Fabric, a split-package failure on NeoForge, **Inferred**). Nested
(Fabric `include`, NeoForge `jarJar`) it is deduplicated to one copy by the
loader, as verified for Settings (Fabric §18 spike; NeoForge MDA1c). Paper
keeps bundling its private copy (isolated plugin class loader). The
protocol library keeps its own SemVer; it is not a user download.

### 5.3 Distribution layout [Proposed; PO decision Q-R3]

> **Superseded 2026-12-08 by Q-U3 [Approved]:** the target `dist/` is
> `unified-client-<v>.jar` and `unified-server-<v>.jar`
> ([universal JAR discovery §18](universal-jar-feasibility.md#18-recommended-final-artifact-layout));
> the per-loader layout below is kept as the record and as the fallback
> should the universal server fail (Q-U2). The current production `dist/`
> is unchanged until R1. Earlier note: **R0.1 (2026-12-08) adds an
> alternative, not yet a decision.** One
> universal client JAR (Fabric + NeoForge) was verified in packaged installs
> with the same SHA-256, and a universal server JAR (Fabric + NeoForge +
> Paper) was built but its dedicated runs are blocked by the EULA
> ([universal JAR discovery](universal-jar-feasibility.md), Q-U1 to Q-U6).
> If the PO approves it, `dist/` becomes `unified-client-<v>.jar` and
> `unified-server-<v>.jar` (Q-U3). The per-loader layout below stays the
> current proposal and the fallback; Q-R3 and Q-MDA6 stay open.

```text
dist/
  fabric/    unified-client-fabric-<v>.jar    unified-server-fabric-<v>.jar
  neoforge/  unified-client-neoforge-<v>.jar  unified-server-neoforge-<v>.jar
  paper/     unified-server-paper-<v>.jar
```

The brief's layout is recommended as is: an installer of a loader copies
from one folder; the `client`/`server` word in the file name prevents
mixing them up (today that is done by `dist/server/`). The Settings
inspection copy disappears. `verifyDist` checks per folder: exactly the
expected JARs, production profile only (§11.4), one mod id per JAR, protocol
nested once, no development classes. Changing `dist/` is a contract change
(Q-MDA6), so it happens in R1 only with approval; NeoForge entries appear
in R4.

### 5.4 Versions [Proposed; Q-R4]

One version for the client product (same number on both loaders) and one
for the server product (all three platforms), in the existing scheme
`MC_MAJOR.MC_MINOR.MOD_REVISION[-PRERELEASE]`. Tags `client/v…` and
`server/v…`; protocol keeps `protocol/v…` SemVer. The old `qol/`,
`optimizations/`, `settings/`, `server-fabric/`, `server-paper/` tag
namespaces were never used (no tags exist). A loader that lags a Minecraft
update ships later under the same version line (Q-MDA5).

## 6. Mod identity migration

### 6.1 The client mod id [Proposed; Q-R1]

| Candidate | For | Against |
| --- | --- | --- |
| `unified_client` | Symmetric with `unified_server` (both can be loaded in one singleplayer client); explicit; low collision risk | Longer |
| `unified` | Short | Generic; collision with another mod's id not checked (Unverified); both loaders refuse duplicate ids |
| keep `qol_unified` | No metadata change | Misleading: the product is more than QoL; Optimizations' id would still vanish |

Recommendation: **`unified_client`**, display name "Unified" (PO decision).

### 6.2 What keeps its identifier (no migration needed)

| Item | Current value | After consolidation |
| --- | --- | --- |
| Configuration files | `config/qol_unified/config.json`, `config/unified_optimizations/config.json`, `config/unified_settings/config.json` | **Unchanged paths and schemas** (QoL schema 1, Settings schema 1, Optimizations as today) |
| Settings stored ids | `last_module` = `qol_unified` / `unified_optimizations`, `last_feature` | Unchanged (component ids = old mod ids, §4.3) |
| Experimental gate | `experimental_features_enabled` in the Settings file | Unchanged; Inventory Tabs' stored choice and default untouched |
| Key mappings (stored in `options.txt` by name) | `key.unified_settings.open` (U), `key.qol_unified.open_keyboard_map`, `qol_unified.key.zoom`; category `unified_settings:unified` | Unchanged names, so bindings survive; `LegacyKeyMigration` (old QoL settings key) kept until R2 and then reviewed |
| Translation keys and asset namespaces | `assets/qol_unified/`, `assets/unified_optimizations/`, `assets/unified_settings/` | Unchanged; a mod JAR may carry any namespace (**Inferred** for both loaders; covered by existing game tests that load QoL textures) |
| Mixin configuration names | `qol_unified.mixins.json`, `unified_optimizations.mixins.json` | Kept (a mod may declare several configs; keeping them also keeps per-component Mixin ownership); packages unchanged |
| Feature ids | 11 QoL, 2 Optimizations | Unchanged |
| Logger names | `qol_unified`, `unified_optimizations`, `unified_settings` | Kept (log greps and docs); cosmetic |
| Conflict lists | other mods' ids (`jade`, `appleskin`, `fastquit`, …) | Unchanged; none references a Unified id |
| Server companion | `unified_server`, `config/unified-server.json`, `plugins/UnifiedServer/config.json` | Unchanged; the protocol negotiates by version, never by mod id |

What changes: the mod id and name in metadata, the JAR names, the
entrypoint classes, `fabric.mod.json` dependencies (no `unified_settings`,
later no FLK), the Settings contract version range. Package names stay
(`unified.qol`, `unified.optimizations`, `unified.settings`); the monorepo
rule already says packages can change without a configuration migration.

### 6.3 Migration path for existing installs [Proposed]

1. The PO removes `unified-qol-*.jar` and `unified-optimizations-*.jar` and
   adds the client JAR. Nothing is converted: every file and key is read
   where it already is. Downgrading back to the old JARs also works (same
   files; unknown keys are already preserved by all three writers).
2. No setting is reset, no experimental choice changes (the gate and each
   stored choice are read unchanged; §10 adds nothing to stored data).
3. Any future configuration consolidation (e.g. one `config/unified/`
   directory) is a separate, explicit migration with its own spec
   ([Deferred], linked to BL-CP1 portability).

### 6.4 Legacy artifacts installed by mistake [Proposed]

A leftover old JAR next to the client would initialize QoL or
Optimizations twice (two copies of the same packages, two Mixin
applications). The client metadata declares them incompatible so the
loader stops **before** any Unified code runs, with a message:

- Fabric: `"breaks": {"qol_unified": "*", "unified_optimizations": "*", "unified_settings": "*"}`.
  Fabric Loader 0.20.1 reports "Incompatible mods found!" with "… is
  incompatible with …" (**Verified** 2026-12-08 in the cached
  `fabric-loader-0.20.1.jar` `Messages.properties`; behavior in a packaged
  install to verify in R1).
- NeoForge: `type = "incompatible"` dependencies on the same ids. FML
  12.0.17 defines `REQUIRED`, `OPTIONAL`, `INCOMPATIBLE`, `DISCOURAGED`
  (**Verified** with `javap` on `IModInfo$DependencyType` from the cached
  loader JAR). No legacy NeoForge artifact was ever distributed, so this is
  a cheap guard only.
- `provides` aliases are **not** recommended: they would let the loader
  pick one of two "same" mods silently.
- These entries are temporary: removed after one or two client releases
  (the PO is the only user with old installs).

## 7. Settings simplification

### 7.1 What exists only because modules were installed separately

| Mechanism | Current consumers (Verified) | Proposal |
| --- | --- | --- |
| Fabric `unified-settings` entrypoint discovery (`ProviderRegistry` + platform) | QoL, Optimizations, `tests/settings-runtime` | **Remove**: the bootstrap passes `[QoL provider, Optimizations provider]` explicitly |
| NeoForge `[modproperties] unified_settings_provider` discovery (Q-MDA19) | only the `tests/settings-neoforge-runtime` test mod | **Remove** (never reached a player) |
| Reflective adapter resolution (`Class.forName(LoaderSettingsPlatform)`, Q-MDA26) | both Settings adapters | **Remove**: it solved construction-order races between several Unified mods; with one mod the bootstrap constructs the platform and hands it over |
| Nested Settings mod metadata (`fabric.mod.json`, `neoforge.mods.toml` of `unified_settings`) | QoL and Optimizations `include`, NeoForge test mod `jarJar` | **Remove**; `unified_settings` becomes a `breaks` target (§6.4) |
| Independent SemVer 1.3.0, contract 1.2, `settings_range`, `settings/v` tags, own changelog | both mods' builds | **Remove**; history kept in `libs/settings/CHANGELOG.md` |
| Separate JarJar Maven group for the NeoForge adapter | NeoForge nesting | **Remove** with nesting |

No third-party consumer exists: the library was "never installed on its
own", never released, and its API was used only by the two Unified mods and
tests. Removing these extension points loses no user.

### 7.2 What stays

- `UnifiedSettingsProvider` / `SettingsWorkspace` / `WorkspaceHost` as
  **internal interfaces** between the Settings system and components: they
  are the seam that keeps QoL and Optimizations from reaching into the UI,
  and they carry the per-provider failure isolation and unit tests. Default
  members stay; contract version numbers go.
- `WorkspacePreferences` (file, schema, atomic writes, unknown-key
  preservation), `ExperimentalFeatures`, the key, the Options button, Home,
  search, `FeatureSwitch`.
- `SettingsPlatform` shrinks to `configDir()` as a constructor argument.

### 7.3 Configuration UI [Proposed; no redesign]

One workspace, as today: Home (general preferences and the experimental
gate), then component groups in the approved order QoL, Optimizations,
Graphics (Q-US5). Q-US6 (hide the module layer when one module is
installed) no longer happens in practice: both components are always
present. Rule for the future: **a component with no feature visible in the
current build profile is not listed**, so Graphics appears only when it has
a production feature, and no empty "Appearance" group appears before
themes exist (BL-TH1, not implemented). No UI change in R1.

## 8. Java migration strategy

### 8.1 Translation rules

- `data class` → `record` (accessors become `x()`; in-repo Java callers of
  `getX()` change in the same commit); `copy` uses → explicit `with…`
  methods only where used.
- `object` / companion → `final` class with a private constructor and
  static members; lazy singletons use the holder idiom. `@JvmStatic` call
  sites in Java stay as they are.
- `sealed interface` → Java `sealed interface` + records + pattern-matching
  `switch`.
- Kotlin properties in the Settings contract → interface methods; defaults
  → `default` methods.
- `lateinit` / `by lazy` / `@Volatile` / `synchronized` → explicit fields,
  holder idiom, `volatile`, `synchronized`.
- Collections: `List.of`/`Map.of` (immutable; they reject `null`, so check
  call sites); hot paths (slot search, inventory layout, tab logic run per
  frame or per screen) use loops, not streams, to avoid new allocations.
- Use: records, sealed interfaces, pattern matching, switch expressions,
  immutable collections, text blocks. **No preview language features.**

### 8.2 Nullability (Q-R11 [Approved 2026-12-08]: Javadoc and `Optional` where appropriate)

> **R2.1 finding:** JSpecify 1.0.0 is on Minecraft 26.3's own library list
> (Verified 2026-12-08: in the vanilla `libraries/org/jspecify`, and on the
> Loom compile class path), so its annotations would add no dependency.
> R2.1 does **not** use them, because Q-R11 approved Javadoc contracts;
> adopting `org.jspecify.annotations.Nullable` was proposed as Q-R14 (§21.8).
>
> **Q-R14 [Approved 2026-12-08, R2.2 brief]:** JSpecify nullability
> annotations are used where they are available through existing
> dependencies (no new runtime dependency), consistently in migrated code;
> no annotation-only refactoring of unrelated code. R2.2 applies them
> (§22.4); Javadoc and `Optional` stay as Q-R11 describes.

Kotlin's nullable types become documented contracts: `Optional` for
return values where absence is normal, `Objects.requireNonNull` at public
boundaries, Javadoc otherwise. Annotations (e.g. JSpecify) would be a new
dependency unless Minecraft's own class path already provides them
(Unverified); decide before R2.

### 8.3 Order [Approved 2026-12-08, R2.1 brief]

Smallest blast radius first; the shared API last, after R1 has deleted
the code that consolidation makes obsolete (no translating dead code).

| Step | Scope | Kotlin lines | Why here |
| --- | --- | ---: | --- |
| R2.1 | Optimizations (9 main, 6 test files) | 616 + 401 | Leaf; only consumes the Settings API; has unit and game tests. **Done 2026-12-08 (§21)** |
| R2.2 | QoL leaves: `search` (3), `core/gui/InventoryLayout`, `inventorysearch` (2), `enhancedstats` (7), `inventorytabs/TabsLogic`, `ui/DescriptorTranslations` | 1,162 | Leaf utilities with unit tests; ordered by their own dependencies (search text first) |
| R2.3 | Settings (remaining ~1,900 lines after R1, 4 test files) | ≈1,900 + 436 | The shared API; one series updating QoL and Optimizations call sites |
| R2.4 | Remove Kotlin from the production build | — | Drop the Kotlin plugin from production projects, `fabric-language-kotlin` / `kotlinforforge` dependencies and metadata entries, the three root properties; keep Gradle Kotlin DSL |

Each step is behavior-neutral: same unit tests (translated tests run
against the translated code; the old tests' assertions are kept), the
affected game tests, and a packaged Fabric start.

### 8.4 Kotlin removal: prerequisites and acceptance checks

Before removing **FLK / KFF / kotlin-stdlib / the Kotlin plugin** from a
production project: no `.kt` file left in its source sets (tests
included), no Kotlin class referenced by Java, no Kotlin-only library
(none exists, §2.2).

Acceptance checks for the Java-only runtime (to add to `verifyDist` and
the packaged tests):

| Check | Method |
| --- | --- |
| No class needs the Kotlin runtime | no JAR entry under `kotlin/`, no `META-INF/*.kotlin_module`, no class whose constant pool contains `Lkotlin/Metadata;` (byte search per entry) |
| No declared Kotlin loader dependency | `fabric.mod.json` has no `fabric-language-kotlin`; `neoforge.mods.toml` has no `kotlinforforge` |
| No bundled or nested stdlib | no `META-INF/jars/*kotlin*`, no JarJar entry for Kotlin |
| No accidental transitive Kotlin | `runtimeClasspath` of each production project contains no `org.jetbrains.kotlin` artifact (Gradle dependency report) |
| Packaged Fabric start without FLK | `tests/packaged` scenario: loader + Fabric API + client JAR only (today's `no-kotlin` scenario becomes the expected success) |
| Packaged NeoForge start without KFF | same for NeoForge (R4) |
| Functionality intact | unit tests, all QoL/Optimizations game tests, manual QA backlog unchanged |

Kotlin spikes (`spikes/multiloader`, 5 files) are separate builds and may
stay until retired (Q-MDA16); they are not a blocker.

## 9. Build-profile design

> Implemented by R3 on 2026-12-23: [build profiles](../development/build-profiles.md).

### 9.1 Profiles [Proposed]

| Profile | Purpose | Contains | Never contains |
| --- | --- | --- | --- |
| **Development** | Feature work | Everything: INTERNAL, PREVIEW, EXPERIMENTAL, STABLE features; fixtures, game tests, diagnostics commands, benchmark instrumentation, dev-only Mixins, synthetic providers, developer screens | — (never packaged for players) |
| **Preview** | The PO's compiled test JARs | STABLE, EXPERIMENTAL, approved PREVIEW features; optional diagnostics approved for preview | test fixtures, INTERNAL work, benchmark harnesses |
| **Production** | Normal play and distribution | STABLE and approved EXPERIMENTAL features | everything else |

Profiles are independent of version labels: a production JAR may be
`26.3.0-alpha.2`.

### 9.2 Mechanics [Proposed]

- **Source sets, not a global switch.** `main` = production; `preview`
  (new, depends on `main`) = preview-only features, their Mixin config and
  resources; `dev` = today's `devFixtures` / `gametest` / `dnsprobe` /
  `benchmark` sets.
- **Separate JAR tasks, no profile property.** `jar` always builds
  production; `previewJar` builds `main + preview`. Development runs use
  source sets directly and never produce a JAR. Because no `-Pprofile=`
  property exists, a forgotten or stale property cannot publish unfinished
  work: **the default is always production**.
- **Distinguishable artifacts.** Preview: `unified-client-fabric-<v>-preview.jar`
  (classifier), mod version `<v>+preview` (SemVer build metadata, ignored
  in precedence), generated constant `BuildProfile.PREVIEW`, one start-up
  log line. Production: no classifier, no build metadata,
  `BuildProfile.PRODUCTION`.
- **Locations.** Production → `dist/<loader>/`. Preview →
  `build/preview/<loader>/` (git-ignored, outside `dist/`). Development
  artifacts are never collected.

### 9.3 Commands [Proposed; names are not contracts yet]

| Command | Does |
| --- | --- |
| `./gradlew runClientFabric` | `:client:fabric:runClient` with every dev source set |
| `./gradlew runClientNeoForge` | `:client:neoforge:runClient` (R4) |
| `./gradlew assemblePreview` | `previewJar` of client and server for every loader → `build/preview/` |
| `./gradlew assembleProduction` | production JARs (same as `build` without tests) |
| `./gradlew collectDist` | today's `collectJars`: production JARs → `dist/<loader>/`, then `verifyDist` |
| `./gradlew verifyDist` | §11.4 checks on `dist/` |

Root aliases cost a few lines in the aggregator build; module tasks keep
working.

## 10. Feature maturity policy

### 10.1 States [Proposed; Q-R6]

| State | Meaning | Builds | Gate | Who decides |
| --- | --- | --- | --- | --- |
| **INTERNAL** | Unfinished; not approved for anyone but developers | development only (physically absent elsewhere) | irrelevant | developer |
| **PREVIEW** | Approved by the PO for preview testing; not approved for production | development, preview | proposed: behind the experimental gate in preview builds, labeled "Preview" | PO |
| **EXPERIMENTAL** | Approved for production, not yet stable (QA incomplete, compatibility unvalidated) | all | experimental gate + own choice (integration §23) | PO |
| **STABLE** | Finished and validated | all | none | PO after QA |

Promotion moves a feature's code to the source set of its new state
(INTERNAL → PREVIEW → `main`) and changes its declared maturity in the same
commit; a unit test checks that features registered from each source set
declare a matching maturity. Promotion to STABLE never overwrites a stored
choice (Q-EX2 / BL-EX2). New EXPERIMENTAL features default individually
OFF (BL-EX1 direction). **Inventory Tabs keeps its current EXPERIMENTAL
classification and default ON; Q-EX1 and Q-EX2 stay open** — this
document does not resolve them.

> **Superseded 2026-12-10 (RM0):** Inventory Tabs becomes **INTERNAL**
> (Development-only) in R3, excluded from Preview and Production
> ([release plan §4.1](../development/release-plan.md#41-inventory-tabs-becomes-development-only-approved-2026-12-10-superseded-2026-12-23)).
> Q-EX1 and Q-EX2 stay open for its eventual return.

### 10.2 Concepts kept apart

| Concept | Where it lives | Example |
| --- | --- | --- |
| Feature maturity | Declared in code (`Feature.maturity()`; Optimizations gains the same field) | `inventory_tabs` = EXPERIMENTAL |
| Build-profile inclusion | Source set membership; checked at packaging | a PREVIEW feature is absent from the production JAR |
| Default enabled state | Feature descriptor default | FastQuit default ON |
| User configuration | Stored choice in the component's file | `inventory_tabs: false` |
| Experimental gate | Settings preference `experimental_features_enabled` | default `false` |
| Runtime compatibility | Conflict detection, loader or platform support (e.g. native library unavailable) | Fast IP Ping inactive with `fastipping` installed |
| Actual availability | Computed at run time from all of the above | "Active" / "Unavailable: …" in the panel |

### 10.3 Availability (extends integration §23.4)

A feature runs only if: it is **in this build** → its maturity allows it
(EXPERIMENTAL/PREVIEW: gate ON) → the player's choice or its default is ON
→ no detected conflict forbids it (CMP rules) → it is supported on this
loader/platform → its lifecycle succeeds. The gate can never reach an
INTERNAL or (in production) a PREVIEW feature, because their classes are
not in the JAR.

Current code support: QoL `FeatureMaturity` (STABLE, EXPERIMENTAL) and
`CoreRuntime` already implement the gate and choice rules; R3 adds
`INTERNAL` and `PREVIEW` values, Optimizations a maturity field, and the
Settings `SettingsWorkspace.experimental(featureId)` label generalizes to a
maturity label (additive). Today **no feature is INTERNAL or PREVIEW**
(Verified: development features live only in `devFixtures`).

## 11. Production exclusion strategy

### 11.1 Options

| Option | Excludes Mixins and static initializers? | Cost | Assessment |
| --- | --- | --- | --- |
| A. Runtime registration guards only | No: classes, Mixin configs and static initializers ship and run | none | Insufficient alone (brief) |
| B. Profile source sets | Yes: classes absent | moderate (one more source set, one more JAR task per adapter) | **Core of the proposal** |
| C. Generated feature manifests/registries | Indirectly | codegen per profile | Only a one-constant `BuildProfile` class is worth generating |
| D. Separate resources and Mixin configs per profile | Yes, for Mixins and strings | small | **Needed with B** |
| E. Combination | — | — | **Recommended: B + D + a generated `BuildProfile` + packaging verification**, with A kept as defense in depth |

### 11.2 Wiring [Proposed]

- **Feature lists.** `main` registers STABLE and EXPERIMENTAL features
  explicitly (today's lists). The preview and development source sets each
  contribute one class with a fixed name (e.g.
  `unified.client.profile.ProfileFeatures`) that the bootstrap looks up
  **only when `BuildProfile` is not PRODUCTION** — the same single
  fixed-name pattern as Q-MDA26, never a scan. In production the lookup is
  skipped entirely, so a stray class on the class path cannot activate.
  (Today's `qol_unified:dev_features` Fabric entrypoint works the same way
  for development and becomes this hook.)
- **Mixins.** Production metadata lists only production Mixin configs.
  `unified_client.preview.mixins.json` lives in the preview source set's
  resources and is listed only in the preview JAR's metadata (a separate
  resource-processing task for `previewJar`; Fabric fails on a listed but
  missing config, so production metadata must never name it).
  Development-only Mixins (e.g. the MDA1b verifier plugin) live in the dev
  source set.
- **Strings and assets.** Preview strings go in a separate namespace
  (`assets/unified_preview/lang/…`); vanilla merges translations from all
  namespaces, so they are absent from production without merging files.
- **Static initializers.** A production class must not reference a preview
  or dev class; this is guaranteed by compilation (`main` cannot see
  `preview`).

### 11.3 Minimal guard before consolidation [Proposed, R1a]

> **Implemented 2026-12-08 (R1a):** source-set provenance, Mixin,
> entry-point and nested-library checks for all five `dist/` JARs, with
> negative tests and a `dist.yml` workflow ([packaging guard](../development/packaging-guard.md)).

Today's leaks are already prevented by source sets (`devFixtures`,
`gametest`, `dnsprobe`, `benchmark`); `verifyDist` only checks the server
JARs for development packages. A small extension of `verifyDist` for the
three client JARs — no development or test class, no Kotlin runtime entry,
exactly the expected Mixin configs and entrypoints, no
`qol_unified:dev_features` implementation — protects the move in R1 and
is the base for §11.4.

### 11.4 Packaging verification [Proposed]

`verifyDist` (production) fails when a JAR: contains any class or resource
produced by a `preview` or `dev` source set (compared by entry name with
those source sets' outputs, not by package convention); lists a Mixin
config other than the production ones; contains `unified_preview` assets;
has `BuildProfile` ≠ PRODUCTION or a `+preview` version; contains
`kotlin/` (after R2); nests anything but the protocol library; or contains
server classes (client) / client classes (server). A matching
`verifyPreview` checks the preview JARs' classifier, version and constant.

## 12. NeoForge implications

- **Simpler than the MDA1 plan.** One client mod: no Settings JarJar, no
  JarJar group workaround, no `modproperties` discovery, no race between
  Unified mods constructed on parallel worker threads (only the bootstrap
  reads Unified state).
- **Java first means no Kotlin for Forge.** If R2 completes before the
  NeoForge client (R4), NeoForge players never need KFF and Q-MDA15/Q-MDA22
  become moot.
- **Still valid from MDA1a–MDA1c:** Loom common compilation (Q-MDA3);
  ModDevGradle adapters; the NeoForge Settings adapter's entry-point code
  (`RegisterKeyMappingsEvent`, `ClientTickEvent.Post`, `ScreenEvent.Init.Post`,
  title-screen key) is reused as part of `client/neoforge`; per-loader Mixin
  verification for the 31 client Mixins (Q-MDA17, Q-MDA21); payloads
  `.optional()` + `hasChannel` (MDA1b §20.8); the client test path
  (Q-MDA24); the native-access restriction (Q-MDA11).
- **Interim (R1–R3):** `client/neoforge` exists but is not distributed and
  starts only the Settings system (today's MDA1c scope), so the NeoForge
  smoke test keeps running; it uses a dev-only synthetic provider instead
  of `modproperties`. While Settings is Kotlin it still needs KFF in
  development (R2.3 removes that).
- **Legacy guard:** `incompatible` on the three old ids (§6.4), cheap.

## 13. Server implications

### 13.1 Structure [Proposed]

| Part | Content | Note |
| --- | --- | --- |
| `server/common` | `CompanionPayload` codec, `CompanionServer`, target checks, `TrialSpawnerProvider`, the accessor Mixin | Compiled against Loom's server-only vanilla JAR (no client class can leak); the client-only JAR carried no Fabric `@Environment` annotations (MDA1c), so the server-only JAR probably avoids the `EnvType` warning too (**Inferred**; Q-MDA23 checks it) |
| `server/fabric` | today's lifecycle, networking and config wiring (`UnifiedServerFabric`) | behavior unchanged |
| `server/neoforge` | `ServerStartingEvent` / `ServerStoppedEvent`, `PlayerLoggedOutEvent`, payload registrar (MDA1b §20.8) | new |
| `server/paper` | today's `plugins/paper`, moved without code change | shares only `libs/protocol` (Bukkit API, not vanilla classes) |

Preserved without change: protocol V1 and its validation, early admission
and `BUSY`, session lifecycle, rate limits, read-only world access, no
chunk loading, conditional revisions, no work for vanilla clients, the
policy files, and the EULA-blocked real-network gaps (BL-SC1, BL-SC2;
Paper included). The protocol is **not** changed for packaging.

### 13.2 Q-MDA20: one payload owner on NeoForge [Open]

Situation: the client JAR (Target Info client) and the server companion
(installed in the same singleplayer client) both need `unified:companion`.
Fabric tolerates a second registration (QoL catches it today); NeoForge
refuses a duplicate and registers type and handlers together.

| Option | How | For | Against |
| --- | --- | --- | --- |
| a. Shared NeoForge transport mod | Tiny `unified_transport` library mod, JarJar-nested in both JARs; registers the payload once and dispatches to client/server handlers set by each product | Clean single owner (MDA1b recommendation) | A third mod id and a version range on NeoForge: the nested-library problem consolidation removes elsewhere |
| b. First-claimer registration through the shared protocol copy | A byte-level, Minecraft-free handler slot in `libs/protocol` (one copy, nested); whichever product registers first installs forwarding handlers, the other only fills its slot. The payload already carries raw frames read through `FrameCarrier` (today's Fabric behavior) | No new mod; no wire change; mirrors Fabric | Needs care with channel announcement when only the client is installed (an integrated server would announce the channel and drop frames: a timeout, then client-only); in-process API in the protocol library |

Recommendation: try **b** in a development-only spike in R4; fall back to
**a**. Not implemented.

## 14. Native, graphics and FSR implications

Still valid (unchanged by the Java decision): FFM over JNI; the spike
results (58/58 Rust FFM tests on JDK 25 and 27, 6/6 crate tests; ~12 ns
per downcall, ~50–60 ms first load, gains only for batched data-parallel
work); the versioned C ABI, ownership and panic rules; integrity-checked
embedded natives with a verified cache; optional fallback; the NeoForge
module-layer native-access restriction (Q-MDA11, MDA2a); pinned toolchain
and Clippy (Q-MDA18); P1, P2, P4–P12 of
[MDA0 §6.1](multiloader-rust-first.md#61-what-rust-first-means-here-proposed).

Changes:

- **P3 is superseded:** "Kotlin for new JVM code" becomes "Java for all JVM
  code, including the FFM boundary".
- **Native bridge location:** a package in `client/common`
  (`unified.client.nativebridge`), not a `libs/native-bridge` project: only
  the client is expected to load native code (P9, P12). A plain-Java
  library is created only if the server ever needs it.
- **Crates:** one Cargo workspace `native/`; a small number of
  responsibility-based crates (e.g. an ABI/runtime crate and, later, a
  graphics crate), linked into **one `cdylib` per OS/architecture**
  (`natives/linux-x86_64/`, `natives/windows-x86_64/`), not one library
  per feature. Vendor SDK binaries (FSR) stay separate files because of
  licensing and size (Q-MDA13, Q-G4).
- **Graphics** becomes the internal component `unified.graphics`; Q-G1's
  "Graphics mod id" question is superseded. Findings kept: Minecraft 26.3's
  Vulkan backend, goal A/B over a Unified renderer (G §2, MDA0 §9),
  temporal upscaling needing motion vectors and jitter that vanilla does not
  produce ([temporal data](minecraft-rendering-temporal-data.md)), FSR only
  through vanilla's own Vulkan device, Windows/Linux SDK limits (MDA0 §10).
  Nothing is implemented in MDA-R0.

## 15. CI simplification

Today: nine workflows (six module workflows, two spike workflows,
`ci-triggers`), path-filtered, Markdown excluded, checked by
`check_workflow_triggers.py` (Verified: all 55 matrix rows pass on
`1347388`).

### 15.1 Proposal [Proposed]

| Workflow | Triggers (plus root build files, workflow file; `!**/*.md`) | Jobs |
| --- | --- | --- |
| `client.yml` | `client/**`, `libs/protocol/**`, `tests/client-*/**` | `fabric`: build, unit tests, production `verifyDist` for the client; `neoforge` (from R4): build, unit tests; `smoke` (optional, below) |
| `server.yml` | `server/**`, `libs/protocol/**`, `tests/server-runtime/**` | `fabric` (with today's headless server game tests), `neoforge` (R4), `paper` |
| `protocol.yml` | `libs/protocol/**` | unchanged (fast, plain Java) |
| `native.yml` | `native/**` | from MDA2b (Clippy, tests, Linux old-glibc and Windows MSVC builds) |
| `ci-triggers.yml`, `spike-*.yml` | unchanged | spikes deleted when retired (Q-MDA16) |

Nine workflows become five or six, with **no lost coverage**: jobs inside a
product workflow replace per-mod workflows whose code now shares one
Gradle project anyway. GitHub path filters are per workflow; per-job
filters would need a third-party action (a dependency needing approval),
so focus comes from the product split, and a QoL-only change re-runs all
client unit tests (QoL, Optimizations, Settings; their CI time is not
measured). Documentation-only changes still trigger nothing; the trigger
matrix is updated in the same commit as each workflow.

### 15.2 Xvfb smoke tests [Open, Q-R12 replaces Q-MDA27]

A client start under Xvfb with Mesa's software OpenGL could run the
existing Fabric client game tests and the NeoForge tick harness in CI
(**Unverified**: GPU-less rendering on GitHub runners was never tried
here). Proposal: an optional `smoke` job (manual and scheduled,
`continue-on-error`), promoted to required only after a run of green
results. No flaky mandatory graphical test.

## 16. Risks and rollback

| Risk | Impact | Mitigation | Rollback |
| --- | --- | --- | --- |
| Duplicate initialization with an old JAR left in `mods/` | Double Mixins, corrupted behavior | `breaks`/`incompatible` (§6.4); packaged test with an old JAR | — |
| Preferences lost in the move | PO's settings reset | Paths, schemas, key names and ids unchanged (§6.2); packaged upgrade test from a seeded 3-JAR config | Old JARs read the same files |
| Behavior change hidden in a large move | Regressions | R1 is `git mv` + new entry point, no logic edits; game tests before and after | `git revert` of the milestone; old JARs remain buildable from history |
| Kotlin→Java translation bugs | Regressions in Settings UI, search, stats | Translate with tests unchanged; small steps; hot paths without streams | Revert one step |
| Preview code leaking into production | Unfinished features exposed | Separate JAR task, no profile property, `verifyDist` by source-set output | — |
| Main branch broken for long | Blocks the PO's play builds | Each step ends with a runnable Fabric client and green CI | Revert |
| NeoForge payload ownership (Q-MDA20) | Server companion unusable in NeoForge singleplayer | Spike option b, fallback a | Ship NeoForge client without the companion feature until solved |
| Single native library | One native fault disables all native features | P7/P8 per-feature fallback | JVM paths |
| Shared source directories confuse IDEs (BL-MDA15) | Developer friction | Measure in R1 | Separate source directories |

## 17. Ordered migration milestones

### 17.1 Sequence [Approved 2026-12-08; Q-R5]

| Milestone | Scope | Exit criteria (Fabric runnable at every step) |
| --- | --- | --- |
| **MDA-R0** | This discovery | PO decisions §19 |
| **R1a** Packaging guard | Extend `verifyDist` to the current client JARs (§11.3) | `collectJars` + `verifyDist` green; no production change. **Done 2026-12-08** ([packaging guard](../development/packaging-guard.md)) |
| **R1** Client consolidation on Fabric | `client/common` + `client/fabric` from `mods/qol`, `mods/optimizations`, `libs/settings` (`git mv`); one entry point and `ClientBootstrap`; explicit Settings registration; `breaks`; new `dist/` layout (if approved); CI `client.yml`; `client/neoforge` interim (§12) | Same features and behavior; all unit and game tests; packaged tests: fresh install, upgrade from the 3-JAR configuration, old JAR present → loader error; FLK still required. **Done 2026-12-08 (§20)** |
| **R2** Java migration | R2.1 Optimizations → R2.2 QoL leaves → R2.3 Settings → R2.4 remove Kotlin (§8) | §8.4 checks; packaged Fabric start without FLK. **R2.1 done 2026-12-08 (§21); R2.2 done 2026-12-08 (§22)**; R2.3 waits for PO approval |
| **R3** Build profiles | `preview`/`dev` source sets, `previewJar`, `BuildProfile`, maturity INTERNAL/PREVIEW, `verifyDist`/`verifyPreview` (§9–§11) | Production JAR byte-identical in content to R2's apart from `BuildProfile`; a synthetic preview feature absent from production |
| **R4** Multi-loader foundation | NeoForge client (Java, no KFF; QoL hooks behind `ClientPlatform`; 31 Mixins verified); `server/common` + `server/neoforge`; Paper moved; Q-MDA20 spike | NeoForge packaged client passes the harness (Q-MDA24); Fabric unchanged |
| **MDA2a** | NeoForge native access (unchanged scope) | Evidence for Q-MDA11 |
| **MDA2b** | Native bridge package + `native/` workspace + CI | As MDA0 §17 |
| **MDA3+ / G1–G6** | Selective Rust adoption; Graphics as an internal component | Benchmarks; G milestones |

### 17.2 Why this order

- **R1 before R2:** R1 is a move, not a rewrite, and deletes roughly 100 lines of
  Kotlin (discovery, platform resolution, contract versioning) that R2
  would otherwise translate; the Settings API then changes once (R2.3),
  not twice. R2.1 and R2.2 are order-independent and could even run before
  R1 if the PO prefers smaller steps first.
- **Guard (R1a) before any consolidation:** cheap, and it proves the move
  ships nothing unintended.
- **R2 before R4:** the NeoForge client never needs Kotlin for Forge.
- **R3 after R2, but before any unfinished feature lands in `main`:** no
  feature is INTERNAL or PREVIEW today, so profiles protect nothing yet;
  building them once on the final Java project is cheaper. Graphics work
  must wait for R3.
- **No independent Optimizations or QoL NeoForge migration** (supersedes
  Q-MDA28).

### 17.3 Windows checkpoints [Proposed]

| Checkpoint | When | How |
| --- | --- | --- |
| Consolidated Fabric client starts, settings preserved | end of R1 | PO on real Windows hardware (manual QA case) |
| Java-only client starts without FLK | end of R2 | same; optional `windows-2025` CI job building and unit-testing the client |
| NeoForge client and server companion | end of R4 | real hardware (manual) |
| Native library loading | MDA2b | `windows-2025` CI (FFM tests) + real hardware in-game |
| Vulkan, FSR | G milestones | real hardware only; no claim from Linux runs |

No QEMU/KVM or Windows installation in this milestone (BL-MDA6 stays
[Deferred] for a VM).

## 18. Superseded and affected decisions

Historical records are kept where they are; each affected document now
links here.

| Decision | Classification | Note |
| --- | --- | --- |
| Monorepo "Independence" rule [Approved 2026-11-26] | **Superseded** for client components | Still applies between client and server products |
| Monorepo languages rule [Approved 2026-11-26, M2.0.2] ("Kotlin preferred") | **Superseded** | Java 25 for all new JVM code (§0) |
| Monorepo Kotlin runtime rule (FLK required) | **Requires revision** | True until R2.4 |
| Q-US1 (shared nested Settings library) | **Superseded** | Settings is an internal system |
| Q-US2, Q-US3, Q-US4, Q-US5 | **Still valid** | Key U, legacy key migration, Options button, order QoL/Optimizations/Graphics |
| Q-US6 (hide module layer with one mod) | **Requires revision** | §7.3 rule: hide components with no visible feature |
| Q-US7 (library name, independent versioning) | **Superseded** | |
| Q-US8 (Optimizations owns its config, no dependency on QoL's Core) | Config ownership **still valid**; "no Core dependency" **requires revision** | A shared Client Core is now allowed; not required |
| Q-EX1, Q-EX2, BL-EX1–BL-EX4 | **Still valid** (open items stay open) | Inventory Tabs default untouched |
| Vision targets "Fabric Loader", "Windows 11 primary development environment" | **Superseded** | Fabric + NeoForge; CachyOS primary |
| Vision "One client-side JAR" | **Still valid**, now per loader | |
| Q-SC1–Q-SC13 (server companion) | **Still valid**, except Q-SC8 artifact versioning → **requires revision** (one server version, §5.4) and `dist/server/` → **requires revision** (§5.3) | |
| Versioning "independent module versions" [Approved 2026-11-26] | **Requires revision** | Per product (Q-R4) |
| Q-MDA1 (common + thin adapters) | **Still valid** | Per product instead of per mod |
| Q-MDA2 (NeoForge versions of QoL, Optimizations, Server, Settings) | **Superseded** | NeoForge versions of the client and server products |
| Q-MDA3 (Loom common) | **Still valid** | |
| Q-MDA4, Q-MDA15 (Kotlin for Forge on NeoForge) | **Superseded** | Interim only if a Kotlin NeoForge artifact were distributed (not planned) |
| Q-MDA5 (release when a loader lags) | **Open implementation detail** | Per product |
| Q-MDA6 (`dist/` per loader) | **Superseded 2026-12-08** by Q-U3 (flat universal `dist/`, [R0.1](universal-jar-feasibility.md)) | |
| Q-MDA7 (P1–P12) | **Requires revision** | P3 superseded (§14); others unchanged and still [Open] |
| Q-MDA8, Q-MDA11, Q-MDA12, Q-MDA13 | **Still valid / Open** | |
| Q-MDA9, Q-MDA14, Q-MDA16, Q-MDA17, Q-MDA18 | **Still valid** | |
| Q-MDA10 (MDA2a next) | **Deferred** | MDA2a after R4 (§17) |
| Q-MDA19 (NeoForge `modproperties` discovery) | **Superseded** | Explicit registration (§7.1) |
| Q-MDA20 (payload owner) | **Open** | Reframed client vs server companion (§13.2) |
| Q-MDA21, Q-MDA23, Q-MDA24, Q-MDA25 | **Open** | Unchanged |
| Q-MDA22 (Kotlin 2.4.21) | **Still valid** until R2.4, then moot | |
| Q-MDA26 (fixed-name platform class) | **Superseded** for Settings | The pattern is reused for the profile hook (§11.2) |
| Q-MDA27 (xvfb NeoForge smoke) | **Superseded** by Q-R12 | |
| Q-MDA28 (migrate Optimizations next) | **Superseded** | No independent migration |
| Q-RN1 (language policy, "no migration") | Language part **superseded** (Java + Rust); "no migration without benefit" **still valid** | |
| Q-RN2–Q-RN5 | **Still valid / Open** | |
| Q-G1 (Graphics mod id) | **Superseded** | Internal component |
| Q-G2–Q-G7 | **Still valid / Open** | |
| Settings standalone distribution, QoL and Optimizations standalone distribution, existing `dist/` contract | **Superseded** as direction; **current contract stays** until R1 is approved | |

## 19. Product Owner decisions required

> **Decided 2026-12-08** (R1a brief): Q-R1 to Q-R13 are approved as below,
> with Q-R3 replaced by the universal distribution decisions Q-U1 to Q-U6
> of the [universal JAR discovery](universal-jar-feasibility.md#20-product-owner-decisions).
> These are architectural approvals; each later milestone (R1, R2, R3, R4,
> MDA2a) still starts only with its own brief. Only the R1a packaging guard
> is implemented ([packaging guard](../development/packaging-guard.md)).

| ID | Decision | Recommendation |
| --- | --- | --- |
| **Q-R1 [Approved 2026-12-08]** | Client mod id and display name | `unified_client`, "Unified" (§6.1) |
| **Q-R2 [Approved 2026-12-08]** | Consolidated `client/` and `server/` architecture (incl. moving `plugins/paper` to `server/paper`), internal components organized primarily as packages | §4.1; per-loader subprojects plus an assembly project each (Q-U5) |
| **Q-R3 [Superseded 2026-12-08 by Q-U3]** (with Q-MDA6) | `dist/` layout `dist/fabric`, `dist/neoforge`, `dist/paper`; drop the Settings inspection copy | Replaced by the flat universal layout ([R0.1 §18](universal-jar-feasibility.md#18-recommended-final-artifact-layout)); the per-loader layout of §5.3 remains only as the fallback of Q-U2 |
| **Q-R4 [Approved 2026-12-08]** | Independent client and server product versions; product-specific changelogs and release tags (`client/v…`, `server/v…`) | §5.4 |
| **Q-R5 [Approved 2026-12-08]** | Milestone order R1a → R1 → R2 → R3 → R4 → MDA2a | §17.2 |
| **Q-R6 [Approved 2026-12-08]** | Maturity states INTERNAL/PREVIEW/EXPERIMENTAL/STABLE; PREVIEW behind the experimental gate in preview builds | §10.1 |
| **Q-R7 [Approved 2026-12-08]** (with Q-MDA20) | Investigate shared NeoForge payload ownership without introducing an additional mod first | §13.2 (option b first) |
| **Q-R8 [Approved 2026-12-08]** | Preserve existing configuration files, identifiers, translation namespaces and preferences; defer any configuration consolidation | §6.2–§6.3 |
| **Q-R9 [Approved 2026-12-08]** | Legacy-artifact incompatibility guard (`breaks` / `incompatible`) for the initial consolidated releases | §6.4 |
| **Q-R10 [Approved 2026-12-08]** | Preview artifacts: separate build task, `-preview` classifier, `+preview` version metadata, own output directory | §9.2 |
| **Q-R11 [Approved 2026-12-08]** | Nullability in Java: Javadoc and `Optional` where appropriate; avoid unnecessary allocations and dependencies | §8.2 |
| **Q-R12 [Approved 2026-12-08]** | Optional, initially non-blocking Xvfb smoke validation after R1 | §15 |
| **Q-R13 [Approved 2026-12-08]** | Retain interim NeoForge Settings smoke coverage until the consolidated client replaces it | §12 |

Still open from earlier work and unaffected: Q-MDA5, Q-MDA8, Q-MDA11,
Q-MDA12, Q-MDA13, Q-MDA21, Q-MDA23, Q-MDA24, Q-MDA25 (license), Q-EX1,
Q-EX2, Q-RN2–Q-RN5, Q-G2–Q-G7, Q-V1–Q-V3.

**Nothing in this document authorizes implementation.** R1a and later
milestones each need their own brief.

## 20. R1 implementation record

Brief "R1: Unified Client Consolidation", started at `99f0cef`, carried out
2026-12-08 on CachyOS (Java 25, Gradle 9.9.2, Loom 1.19.4, ModDevGradle
2.0.149, Fabric Loader 0.20.1, Fabric API 0.166.2+26.3, FLK
1.14.2+kotlin.2.4.21, NeoForge 26.3.0.119, KFF 6.5.0; no version changed).
Evidence labels as above. R2 (Java migration) was **not** started.

### 20.1 Result

| Item | Before (R1a) | After R1 |
| --- | --- | --- |
| Client products | Unified: QoL, Unified: Optimizations, Unified Settings (Library, nested) | **Unified Client**: mod `unified_client`, display name "Unified" |
| Gradle projects (leaf) | 11: `:mods:qol`, `:mods:optimizations`, `:libs:settings:common/fabric/neoforge`, `:mods:server`, `:plugins:paper`, `:libs:protocol`, 3 test projects | 9: `:client:common`, `:client:fabric`, `:client:neoforge`, `:mods:server`, `:plugins:paper`, `:libs:protocol`, 3 test projects |
| `dist/` | `unified-qol-*.jar` (899,772 B), `unified-optimizations-*.jar` (180,951 B), `unified-settings-1.3.0.jar` (inspection copy), `server/…` | `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` (950,021 B, 514 entries, SHA-256 `52ff09d2697661d4be79201a79b7d60f4986b635a256d300df1bc650003a77e2`), `server/…` unchanged (same SHA-256) |
| Installed client footprint | 1,080,723 B in two JARs (Settings nested twice) | 950,021 B in one JAR (Protocol nested once, Settings internal) |
| Entry points | QoL and Optimizations `client`, Settings `client` + `unified-settings` provider entrypoints | One: `unified.client.fabric.UnifiedClientFabric` → `ClientBootstrap` |
| CI | `qol.yml`, `optimizations.yml`, `settings.yml` | `client.yml` |

Version: `client/gradle.properties` keeps `26.3.0-alpha.1-SNAPSHOT` (the
unreleased value QoL and Optimizations had); no tag.

### 20.2 Structure and lifecycle

- `client/common` (Loom, Minecraft client classes, **no loader API**,
  `-Werror`): `unified.client` (`ClientBootstrap`, `ClientComponent`,
  `ClientPlatform`) and `unified.settings` (the former library, `git mv`).
- `client/fabric`: compiles `client/common` with the Fabric adapter
  (`unified.client.fabric`), the QoL component (`unified.qol`) and the
  Optimizations component (`unified.optimizations`), all moved with `git mv`.
  QoL and Optimizations stay here because 18 QoL files and the Optimizations
  hooks use Fabric API directly; moving them to `client/common` needs the
  `ClientPlatform` hooks of R4. Development source sets (`devFixtures`,
  `gametest`, `dnsprobe`) and every game-test run keep their names and run
  directories.
- `client/neoforge`: interim Settings-only adapter (`@Mod(unified_client)`),
  development only, never in `dist/`.
- Lifecycle: the loader entry point calls `ClientBootstrap.start(platform,
  [Optimizations, QoL])` once: install the Settings config directory, wire
  the Settings key and Options button, start the components in order
  (a failing start is not hidden), register each component's provider, log
  "Unified initialized: components […] in N ms" (59–78 ms in packaged
  runs). `CLIENT_STOPPING` stops the components in reverse order, once
  ("Unified stopped"). Component ids are the former mod ids, so
  configuration directories, translation namespaces, Mixin configuration
  names and key names are unchanged.

Removed: the Settings `unified-settings` entrypoint and NeoForge
`modproperties` discovery, `SettingsPlatform` and both
`LoaderSettingsPlatform` classes (reflective lookup), `UnifiedSettingsClient`
(its wiring moved to `FabricClientPlatform`), `UnifiedSettingsProvider.ENTRYPOINT`
and `ContractVersion`, the nested `unified_settings` mod and its
`settings_range` dependency, the per-mod `fabric.mod.json` files, three CI
workflows. Details: [Settings integration §26](../architecture/unified-settings-integration.md#26-internal-settings-system-r1-implemented-2026-12-08).

### 20.3 Validation (all **Verified** 2026-12-08)

| Check | Result |
| --- | --- |
| Unit tests | `:client:common` 36 (Settings 30, bootstrap 6), `:client:fabric` 461 (QoL 429, Optimizations 23, client descriptor and component boundaries 9): all pass |
| Fabric client game tests (development) | All 20 `:client:fabric` runs (18 QoL scenarios, `fastipping`, `fastquit`) and `:tests:settings-runtime:runGameTestClient` with the production JAR: pass. Two tests needed updating for the two-module workspace: `fastipping` asserted an Optimizations-only workspace; QoL `foodhud` expected the workspace to open on Food HUD, but it opens on Home (since 2026-11-30) when no feature is remembered, which the unchanged navigation code also does with QoL alone, so that assertion most likely failed before R1 as well (Inferred; not re-run at `99f0cef`). Both now open the module from Home |
| Server companion, integrated server | `:tests:server-runtime` `Companion` and `QolOnly`: pass (protocol unchanged); dedicated-server and Paper scenarios not run (EULA) |
| NeoForge interim (development) | `:tests:settings-neoforge-runtime:runClient`: `verdict=PASS`, `shutdown=clean`, one `unified_client`, explicit provider registration |
| Packaged Fabric | `client` (fresh): pass ×3; `upgrade` (former QoL/Optimizations/Settings files with non-default choices and unknown keys): pass, same "9 of 11 features active" and "1 optimizations active" as the `old` three-JAR reference, files and unknown keys kept; `legacy` (old QoL JAR added): Fabric refuses, naming QoL and its nested Settings (`breaks`), no file changed; `no-kotlin`, `no-fabric-api`: Fabric refuses with the dependency message; clean stop logged |
| Packaged NeoForge | `client`: PASS; `legacy` (old Settings JAR): refused with "Unified Settings is now part of Unified. Remove the old Unified Settings JAR."; `no-kotlin`: refused, `requires kotlinforforge 6.5.0 or above` |
| Packaging guard | `verifyDist` green; `verifyDistNegative` 29 `dist` scenarios (9 new for R1) plus universal 13 + 9: all rejected as expected ([packaging guard](../development/packaging-guard.md)) |
| Reproducibility | Same SHA-256 after `--rerun-tasks` |

### 20.4 Performance (packaged Fabric, loader start → first test-mod line, 3 runs each)

| Configuration | Three JARs (`99f0cef`) | One client JAR |
| --- | --- | --- |
| Default configuration | 7.96, 7.91, 7.92 s | 7.90, 7.95, 7.91 s |
| With the seeded upgrade configuration | 8.45, 8.65, 8.67 s | 8.72, 8.79, 8.69 s |

No difference beyond run-to-run spread is shown; the seeded runs differ by
about 0.1 s in median with three samples each, which is not a demonstrated
regression. Build (warm daemon, `--rerun-tasks`, jar tasks only): three
projects 2.69–2.94 s (built in parallel), one client project 3.08–3.21 s.

### 20.5 Mixins

31 client Mixins in two configurations, unchanged and still owned by their
component: `qol_unified.mixins.json` (26, package `unified.qol.mixin`) and
`unified_optimizations.mixins.json` (5, `unified.optimizations.mixin`),
both declared by the one `fabric.mod.json`. The guard checks that each is
present, declared once and complete; every game test and packaged run
applied them without a Mixin error.

### 20.6 Kotlin

Kotlin is unchanged (no translation, Q-R11): main 36 files, 3,671 lines
(`client/common` 13 files, 1,893 lines; `client/fabric` 23 files, 1,778
lines; the deleted `SettingsPlatform`, `UnifiedSettingsClient` and both
`LoaderSettingsPlatform` were the rest of the R0 count), tests 10 files,
837 lines. Runtime dependencies stay Fabric Language Kotlin
1.14.2+kotlin.2.4.21 (Fabric) and Kotlin for Forge 6.5.0 (NeoForge interim).
R2 removes them only after Product Owner approval.

### 20.7 Q-R12 (Xvfb smoke job): evaluated, not added

A CI client start needs an X server plus a software OpenGL driver
(Mesa llvmpipe) on the runner, a downloaded Minecraft client, and a timeout
policy for a non-blocking job. It was not tried on the desktop (Xvfb is not
installed and system packages were not installed for this). The packaged
harness and game tests stay local; adding the job needs a separate trial of
llvmpipe reliability on `ubuntu-24.04` runners (BL-R6).

### 20.8 Limitations and decisions before R2

- The production JAR is **Fabric only**; the NeoForge descriptor joins it
  in R4 (BL-R7). The NeoForge adapter does not register QoL or
  Optimizations.
- The Product Owner's own instance was not touched: manual cases R1-01 to
  R1-05 in [pending manual tests](../qa/pending-manual-tests.md#one-client-jar-r1--high-priority).
- Before R2: approval of the Java migration (Q-R11 order) and of the
  client version for the first release (`26.3.0-alpha.1` or another
  value); whether to keep the `qol_unified` / `unified_optimizations`
  component ids long-term (they keep configuration paths stable).

## 21. R2.1 implementation record: Optimizations in Java

Brief "R2.1: Optimizations Java Migration", started at `18eb924`
(= `origin/main`, clean tree), carried out 2026-12-08 on CachyOS with the
R1 tool versions (none changed). R2.2 was **not** started.

### 21.1 Product Owner decisions recorded (R2.1 brief, 2026-12-08)

- R1 is **[Approved]**.
- R2 is **[Approved]** as the next phase, in the order R2.1 Optimizations →
  R2.2 QoL → R2.3 Settings → R2.4 removal of the Kotlin runtime and
  production build dependencies (§8.3).
- Version stays `26.3.0-alpha.1-SNAPSHOT`; the first release version is
  **[Deferred]**.
- Legacy component ids and configuration namespaces are kept; configuration
  files are not consolidated or renamed (Q-R8).
- Ignored legacy development directories (`mods/qol`, `mods/optimizations`,
  `libs/settings` build and run folders) are not removed without inspection
  and separate approval.
- Rust-First stays approved; R2 is a JVM language migration only.

### 21.2 Inventory (Verified)

| | Before (Kotlin) | After (Java) |
| --- | --- | --- |
| Production | 9 files, 616 lines: `OptimizationsSettingsProvider`, `OptimizationsWorkspace`, `StartupReport`, `core/OptimizationFeature` (with `OptimizationFeatures`), `core/Optimizations`, `core/OptimizationsConfig`, `fastipping/FastIpPing`, `fastipping/IpLiteral`, `fastquit/PendingSaves` | 10 files, 864 lines (`OptimizationFeatures` is its own file); with the 7 Java files that were already Java (entry component, paths, 5 Mixins) the component is 17 files, 1,060 lines, **no Kotlin** |
| Tests | 6 files, 401 lines (`StartupReportTest`, `OptimizationsConfigTest`, `CountingResolverProvider`, `FastIpPingTest`, `IpLiteralTest`, `PendingSavesTest`) | 6 files, 476 lines, same names and packages (the `CountingResolverProvider` service entry is unchanged); `FoundationTest` (already Java) updated |
| Client total | main 36 Kotlin files, 3,671 lines; tests 10 | main 27 Kotlin files, 3,055 lines (QoL 14, Settings 13); tests 4 (Settings) |

Package and class names are unchanged. Translation choices (§8.1):
`OptimizationFeature` is a `record` (defensive `List.copyOf`) with a
nested `Category` enum; the `object`s are `final` classes with static
members; `Optimizations.start` takes a `Predicate<String>` instead of a
Kotlin function type; `PendingSaves.Rendering` takes a
`Consumer<Minecraft>`; the pending shutdown is a private record held in a
`volatile` field and replaced as a whole; loops instead of streams on the
pinger and per-frame paths (`Optimizations.isActive`, `IpLiteral`).
`OptimizationsConfig.status` became the accessor `status()`, record
accessors are `id()`, `nameKey()`, … (callers: two Mixins,
`FoundationTest`). `PendingSaves.getTrackedCount()` keeps its name for the
game test. No preview feature, reflection, new dependency or new
abstraction; nullability is documented in Javadoc (Q-R11).

### 21.3 Language-difference audit

| Area | Kotlin | Java | Effect |
| --- | --- | --- | --- |
| Null checks | Compiler `Intrinsics.checkNotNull*` on every public parameter | None; contracts in Javadoc | No caller passes null (Mixin and Minecraft values are non-null); `PendingSaves.begin/awaitAll(null)` stays the documented test path |
| Exceptions | `OptimizationsConfig.save` unchecked | `throws IOException`; `setEnabled` still turns any `IOException`/`RuntimeException` into the returned error | Same |
| `FastIpPing` | `catch (Exception)` around `InetAddress.getByAddress` | `catch (UnknownHostException \| RuntimeException)` | Same set: no other checked exception is possible |
| `IpLiteral` | `Regex.matches`, `split('.')`, `Char.isLetterOrDigit` | `Pattern.matcher().matches()`, `split("\\.")`, `Character.isLetterOrDigit` | Same (the pattern guarantees four non-empty ASCII parts; Unicode digits still rejected by `InetAddress.ofLiteral`, tested) |
| Collections | `filter` returned a mutable `ArrayList` | `Stream.toList()` (unmodifiable) | Only read |
| Locks / visibility | `@Synchronized` on the object, `@Volatile` fields | `static synchronized` (class lock), `volatile` fields | Same: the hook flag is the only locked state |
| Settings interop | Kotlin lambda for `FeatureSwitch` | `on -> { …; return kotlin.Unit.INSTANCE; }`, because the Settings `FeatureSwitch` (Kotlin until R2.3) takes `(Boolean) -> Unit` | The only Kotlin reference left in Optimizations (one class in the JAR). **No Settings API change** |
| Kotlin-generated classes | `$Companion` ×2, inlined `sortedBy` comparator | None | JAR −3 entries |

### 21.4 Validation (all **Verified** 2026-12-08)

| Check | Before (baseline at `18eb924`) | After |
| --- | --- | --- |
| Optimizations unit tests | 23 pass (Foundation 3, StartupReport 1, Config 8, FastIpPing 4, IpLiteral 3, PendingSaves 4) | 23 pass, same classes and assertions (now Java); the rest of `:client:fabric` (QoL 429, client 9) unchanged and passing |
| `runGameTestFastipping` (Fast IP Ping, Optimizations settings panel and switch) | pass | pass (twice) |
| `runGameTestFastquit` (background save, second leave, disabled path, disposable worlds) | pass | pass (four runs) |
| `:tests:settings-runtime:runGameTestClient` (production JAR, both modules) | pass | pass |
| Mixins | 5 applied | 5 applied, no Mixin error in the logs; targets, injection points and accessors untouched (only `getId()` → `id()` in two Mixin bodies) |
| Packaged Fabric `client` / `upgrade` | pass (R1) | pass; upgrade reads the R1-seeded `unified_optimizations/config.json` (FastQuit off → "1 optimizations active") and leaves it byte-identical; clean stop logged |
| javac `-Xlint:all` on the new files | — | no warning |
| `verifyDist`, `verifyDistNegative` | pass, 29 | pass, 29 |
| Production JAR | 950,021 B, `52ff09d2…77e2` | 936,343 B, SHA-256 `d4fb9ad0e17b2f56f270fc5aa30404b732fa3e3b9f550bfb2923f910eb3f7e01`, identical after `--rerun-tasks`; mod `unified_client` `26.3.0-alpha.1-SNAPSHOT`; 21 Optimizations classes, none with `Lkotlin/Metadata;`; server JARs unchanged |

Configuration semantics are covered by the translated `OptimizationsConfigTest`
(defaults, explicit off kept, unknown keys kept, invalid values ignored,
unreadable file moved aside on the next save, newer schema never
rewritten, conflicting mods) and by the packaged upgrade.

### 21.5 Performance

No speed claim. Component start (`Unified initialized … in N ms`, packaged):
56–70 ms after vs 59–78 ms in R1. Packaged start-up, R1 JAR and R2.1 JAR
alternated in one session: 8.66, 8.49, 8.70 s vs 9.06, 8.80, 8.52 s
(ranges overlap; the machine was also running an unrelated Minecraft
instance, load average about 7, so the absolute values are higher than
R1's 7.9 s). FastQuit background saves in the game test ranged 216–850 ms
after vs 237–726 ms before; that time is the integrated server's own save,
which Optimizations does not execute. The hot paths (`isActive` on the
pinger threads, `IpLiteral`) allocate no more than before.

### 21.6 Remaining Kotlin dependencies

Unchanged by design (R2.4): Fabric Language Kotlin is still required by
`unified_client` (QoL and Settings Kotlin, and the `FeatureSwitch`
interop above); Kotlin for Forge stays for the interim NeoForge Settings
target; the Kotlin Gradle plugins and versions are unchanged.

### 21.7 Limitations

- No NeoForge Mixin compatibility is claimed (R4).
- The packaged start-up comparison was taken under unrelated load; a quiet
  re-measurement is optional.
- The PO's own instance was not touched: manual cases R21-01 and R21-02.

### 21.8 Readiness for R2.2 and open questions

R2.2 can follow the same procedure (baseline, translate, delete Kotlin,
same tests). It is the first step that changes call sites inside QoL's
Java code, and QoL has no Kotlin tests of its own, so its game tests are
the main evidence.

- **Q-R14 [Approved 2026-12-08]:** use JSpecify `@Nullable` (already on
  Minecraft's class path) for nullability in the remaining migration,
  alongside Javadoc, instead of Javadoc alone (§8.2, §22.4).
- **Q-R15 [Approved 2026-12-08, for R2.3]:** in R2.3, replace the
  Kotlin-specific Settings callbacks with Java functional interfaces (for
  example `FeatureSwitch` taking a `Consumer<Boolean>`), so the
  `kotlin.Unit` reference in `OptimizationsWorkspace` disappears with the
  Settings translation. Until then the existing Optimizations → Settings
  Kotlin interop stays.

## 22. R2.2 implementation record: QoL in Java

Brief "R2.2: QoL Java Migration", started at `f7233f3` (= `origin/main`),
carried out 2026-12-08 on CachyOS with the R1 tool versions (none changed).
R2.3 was **not** started; no Settings production code was translated.

### 22.1 Product Owner decisions recorded (R2.2 brief, 2026-12-08)

- R2.1 is **[Approved]**; R2.2 is authorised.
- **Q-R14 [Approved]:** JSpecify nullability annotations where available
  through existing dependencies, used consistently in migrated code; no
  unrelated annotation-only refactoring, no new runtime dependency (§8.2).
- **Q-R15 [Approved, for R2.3]:** Kotlin-specific Settings callbacks become
  Java functional interfaces during R2.3; the existing Optimizations →
  Settings Kotlin interop may remain until then (§21.8).
- Component ids and configuration namespaces are preserved; the version
  stays `26.3.0-alpha.1-SNAPSHOT`.
- **Development resource limits [Approved 2026-12-08]**, given during R2.2
  and applied to it at once (§22.7, [AGENTS.md](../../AGENTS.md#development-resource-limits-approved-2026-12-08)).

### 22.2 Inventory (Verified)

QoL's core (registry, lifecycle, configuration, compatibility, companion
client) and every Mixin were already Java; QoL had no Kotlin tests.

| Kotlin file (removed) | Lines | Responsibility | Java now |
| --- | --- | --- | --- |
| `search/SearchText.kt`, `SearchableText.kt`, `SearchQuery.kt` | 137 | Shared search core: folding, prepared fields, AND-of-words query | same three classes |
| `ui/DescriptorTranslations.kt` | 30 | Translation keys a feature descriptor needs (tests, diagnostics) | `DescriptorTranslations` |
| `core/gui/InventoryLayout.kt` | 156 | MG1 layout coordinator and its value types | `GuiRect`, `GuiAlign`, `GuiContribution`, `GuiLayoutInput`, `GuiSlotState`, `GuiAllocation`, `GuiLayout`, `InventoryLayoutCoordinator` |
| `inventorysearch/SearchFieldLayout.kt` | 90 | Search row contribution and fallbacks (icon, on request) | `SearchFieldLayout` (nested `Kind`, `Placement`, `Box`) |
| `inventorysearch/SlotSearchIndex.kt` | 126 | Per-screen prepared slot texts and cached matches | `SlotSearchIndex`, `SlotMatches` |
| `inventorytabs/TabsLogic.kt` | 152 | Tab row geometry and paging, tab order, refusals | `TabLayout` (nested `Side`, `Placement`), `TabOrder`, `Refusal` |
| `enhancedstats/ItemRowRules.kt`, `StatFormat.kt`, `StatRows.kt`, `StatsData.kt`, `StatsPrefs.kt`, `StatsView.kt` | 471 | Enhanced Statistics model, formatting, remembered views, filtering and sorting | `ItemRowRules`, `StatUnit`, `StatFormat`, `ItemColumn`, `GeneralStat`, `ItemStat`, `MobStat`, `StatTotal`, `StatsData`, `TabView`, `StatsPrefs`, `SortKey`, `StatsTab`, `UnitGroup`, `GeneralSection`, `StatsView` |
| **14 files** | **1,162** | | **34 files, 1,911 lines**; package and class names unchanged |

Java consumers (all in `:client:fabric`, none in `client/common` or
`tests/`): 21 main classes of `core/gui`, `enhancedstats`,
`inventorysearch`, `inventorytabs`, `keyboardmap` and `soundcontrol`; 11
unit-test classes; the Enhanced Statistics, Inventory Search and Inventory
Tabs game tests. Call sites changed only where an accessor name changed (6
main, 5 test and game-test files); no Mixin changed. Hot paths: the slot
index and matches (render thread, once per tick and per frame), the layout
snapshot (once per tick per open container) and the statistics lists (on
data, search or view change, never per frame). All render-thread only.

Order (§8.3): search core and descriptor checks first (no QoL
dependencies), then the layout coordinator (used by Search and Tabs), then
Search and Tabs geometry together with their sessions' call sites, then
Enhanced Statistics as one group (its files reference each other). Each
step compiled before the next.

### 22.3 Language-difference audit

| Area | Kotlin | Java | Effect |
| --- | --- | --- | --- |
| Data classes | `GuiRect`, `GuiContribution`, `GuiAllocation`, `GuiLayout`, `GuiLayoutInput`, `Box`, `Placement`, `TabView` | records; accessors `x()`, `width()`, … (Kotlin gave `getX()` to Java unless `@JvmName` was set) | Same equality, hash and `toString` shape; callers updated (§8.1) |
| Plain classes with value meaning | `ItemRowRules.Plan`, `StatTotal`, `GeneralSection` (identity equality) | records | Value equality; nothing compared them by identity |
| Row classes with derived fields | `GeneralStat`, `ItemStat`, `MobStat`, `StatsData`, `StatsPrefs` | final classes, same accessors | Identity equality kept (`StatsPrefs` keeps its own `equals`/`hashCode`, `List.of(tab, hideZeros, views)`) |
| `@JvmOverloads` defaults | `GuiContribution(…, align = START, visible = true, inset = 0)` | three explicit constructors | Same defaults (tested) |
| `require` | `IllegalArgumentException` with the same messages; `ItemStat` without message | same messages; `ItemStat` keeps `"Failed requirement."` | Same (tested) |
| `object` / `companion` | singletons, `@JvmStatic`, `@JvmField` | final classes with private constructors and static members; no initialisation order change (constants only) | Same |
| Function types | `(T, T) -> Boolean`, `(T) -> T`, `(T) -> X`, `(String, String) -> String` | `BiPredicate`, `UnaryOperator`, `Function`, `IntFunction`, `BiFunction`, `ToIntFunction` | Callers' lambdas and method references unchanged |
| Collections | `toList()` copies (nulls allowed), `filter`/`sortedWith` (mutable lists), `associate` (`LinkedHashMap`) | `List.copyOf` (rejects nulls; no caller passes one), loops plus `List.sort` (stable, as `sortedWith`), `viewSetting()` still nested `LinkedHashMap`s in the same key order (tested) | Same order and stability; configuration JSON unchanged |
| Enum `entries` | `ItemColumn.entries` (no copy) | `ItemColumn.ENTRIES = List.of(values())` (no copy while drawing) | Same |
| `as?` casts | lenient reading of the `view` map | pattern `instanceof` | Wrong types fall back to defaults (tested) |
| `internal` | `sortName`, `SlotMatches` constructor and version | package-private | Same visibility in practice |
| Null checks | `Intrinsics.checkNotNull*` on public parameters | none; JSpecify `@Nullable` marks every nullable type (§22.4) | No caller passes null where Kotlin would have thrown |
| Defensive copies | `GuiLayoutInput.obstacles` not copied | not copied (built every tick; documented) | Same allocation profile |
| Kotlin-generated classes | `$Companion`, `$WhenMappings`, lambda classes | none | Fewer JAR entries |

`TabOrder.POSITION` uses lambdas instead of method references (javac cannot
infer the chain with `BlockPos::getX`); the comparison is the same.

### 22.4 JSpecify (Q-R14)

`org.jspecify.annotations.Nullable` (JSpecify 1.0.0, on Minecraft 26.3's
library list and the compile class path; no dependency added) marks every
nullable parameter, return value, field, list element and local in the
migrated files: 34 annotations in 18 of the 34 files. Everything else is
non-null by convention. No annotation was added to code R2.2 did not
migrate. The annotations have class retention and are not read at run time.

### 22.5 Validation (all **Verified** 2026-12-08)

Baseline in a worktree at `f7233f3` (after the resource limits, §22.7).

| Check | Before (baseline) | After |
| --- | --- | --- |
| `:client:fabric` unit tests | QoL 429, Optimizations 23, client 9: pass | QoL 437 (429 unchanged in content apart from accessor names, plus 8 in `JavaMigrationTest`), Optimizations 23, client 9: pass; `:client:common` (Settings) 36: pass |
| Client game tests (20 scenarios: Main, Restart, Newer, Corrupt, Foodhud, Chatheads, Keyboardmap, Targetinfo, Soundcontrol, Soundcontrolrestart, Shulkerpreview, Settings, Settingsrestart, Zoom, Mousetweaks, Inventorysearch, Inventorytabs, Enhancedstats, Fastipping, Fastquit) | 20 pass, one sequential run (12 min 4 s with the Settings and companion tests) | 19 pass in the full run; Inventorysearch failed once at `keysWhileFocused` "and put it back" (a vanilla slot click, BL-T1), then passed 3 of 3 reruns |
| `:tests:settings-runtime:runGameTestClient` | pass | pass |
| `:tests:server-runtime:runGameTestCompanion`, `QolOnly` (integrated and in-process dedicated server) | pass | pass |
| Mixins | applied, no error | applied, no error; no Mixin source changed |
| Packaged Fabric `client` (fresh) / `upgrade` (former QoL, Optimizations and Settings files with non-default choices and unknown keys) | pass (R1, R2.1) | pass / pass: "11 of 11" fresh; upgrade "Configuration LOADED; 9 of 11 features active" and "1 optimizations active" as R1's three-JAR reference, unknown key kept, Settings opened on its remembered feature, clean stop |
| javac `-Xlint:all` on the migrated files | — | no warning |
| `verifyDist`, `verifyDistNegative` | pass, 29 | pass, 29 |
| Production JAR | 936,343 B, `d4fb9ad0…` (R2.1) | 880,926 B, SHA-256 `dd87fdffd4c93ef4ead05e18a54ebd0c6de90212a3b3bde6ac9d0a7dbacfd9c4`, identical after `--rerun-tasks`; mod `unified_client` `26.3.0-alpha.1-SNAPSHOT`; 340 QoL classes, none with `Lkotlin/Metadata;` or any `kotlin/` reference; server JARs byte-identical (`f011745d…`, `1ca015d3…`) |

Configuration: no schema bump; the upgrade run reads and keeps pre-R2.2
files; `StatsPrefs.viewSetting()` writes the same map in the same order
(tested); all 11 features, their ids and Inventory Tabs' experimental gate
are unchanged (Q-EX1, Q-EX2 still open). Target Info and the companion
client were not modified.

### 22.6 Remaining Kotlin (input for R2.3)

Production Kotlin: Settings only, 13 files in `client/common`
(`unified.settings.api` 3, `config` 1, `registry` 1, `ui` 8); tests: 4
Settings files. Kotlin runtime references from Java, by caller:

| Caller | Kotlin-specific dependency | R2.3 change |
| --- | --- | --- |
| `OptimizationsWorkspace` | `FeatureSwitch(Component, Boolean, Function1)` and `return kotlin.Unit.INSTANCE` | Q-R15: a Java functional callback |
| `QolWorkspace`, `OptimizationsWorkspace` | Kotlin property getters of `PanelArea` (`getX`, `getY`, `getWidth`, `getHeight`, `getFont`, `getScreen`, `getRevealSetting`), `WorkspaceHost` members, `WorkspaceFeature`/`WorkspaceSetting` constructors | If those become records, callers switch to `x()`, … in the same commit |
| `LegacyKeyMigration` | `SettingsEntry.getOpenKey()` | same rule |
| `QolWorkspace`, `QolSettingsProvider`, `OptimizationsWorkspace`, `OptimizationsSettingsProvider` | implement Kotlin interfaces `SettingsWorkspace`, `UnifiedSettingsProvider`, whose default methods compile with `access$…$jd` bridges | Java interfaces with `default` methods; implementations unchanged |
| `FabricClientPlatform`, `ClientBootstrap` | `SettingsEntry`, `ProviderRegistry` (`Supplier`), `SettingsSystem` | names kept |

No QoL class references `kotlin.Unit` or a Kotlin function type. Fabric
Language Kotlin stays required (Settings), and Kotlin for Forge stays for
the interim NeoForge target, until R2.4.

### 22.7 Development resource limits (applied during R2.2)

The PO's rules of 2026-12-08 were committed before the migration
(`build: enforce development test resource limits`) and govern every run
in §22.5:

- The uncapped baseline run in progress was stopped before continuing; no
  orphaned test process remained; the PO's instance was not running and
  nothing outside the marked test processes was touched.
- Root `build.gradle.kts`: every Loom and ModDevGradle run task and the
  Paper benchmark share a build service (one game at a time per build) and
  a launch gate (machine-wide count of marked test JVMs, at most 3, waits;
  orphans stopped with SIGTERM, then forced after 20 s); clients get
  `maxFps:30` in their run directory's `options.txt` (read from the run
  configuration, because the tasks set their working directory only at
  execution); automated runs time out after 30 minutes.
  `tests/packaged/mclaunch.py` applies the same gate and cap.
- Verified: a fake orphan carrying the marker was stopped by the gate; a
  sampled two-task build never ran more than one instance; the game saved
  `maxFps:30` back on exit (Fabric's game-test option reset keeps the value
  read from `options.txt`), including after a project's own seed rewrote the
  file; the packaged runs carried the marker and the cap.
- Side effect: the first, unserialised baseline had failed the three
  `*restart` scenarios because Gradle ran them in parallel with the
  scenario that seeds their shared directory; serialised, all pass.

### 22.8 Performance

No speed claim. Packaged component start 56–58 ms (R2.1: 56–70 ms). The
game-test passes run at 30 FPS and one at a time, so their wall time is not
comparable with earlier milestones; the machine's load average was 3.7–5.6
during the runs. The migrated hot paths allocate no more than the Kotlin
code: loops instead of streams, no per-frame copies (`ItemColumn.ENTRIES`),
and the cached `SlotMatches` is reused exactly as before.

### 22.9 Limitations and readiness for R2.3

- BL-T1: the intermittent Inventory Search game-test click (not R2.2 code).
- The PO's own instance was not touched: manual cases R22-01 to R22-03.
- No NeoForge QoL hooks (R4); Windows not exercised.
- R2.3 can follow the same procedure. It changes a public API that
  Optimizations and QoL implement (§22.6), so the Java callers change in the
  same commits, and Settings has its own Kotlin tests to translate.
  **Settings migration needs PO approval.**

## 23. B0 performance baseline (2026-12-08)

Before R2.3, B0 recorded a reproducible client baseline on the
`mobile-reference` laptop ([report](../benchmarks/b0-mobile-reference-baseline.md),
[methodology](../benchmarks/methodology.md)). Unified's incremental cost over
the loader stack (B3 → B5) was within noise for startup (+21 ms on 12.8 s),
rendering (≤ 0.7 % average FPS) and server ticks; RSS ≈ +30–60 MiB
(potential). R2.3 and R2.4 re-run `world-v1` and compare with campaign
`b0-20261208-mobile` (R2.4 removes FLK, so its reference is B2 + Unified).
The launch gate was made atomic in the same milestone (benchmark FPS
override, AGENTS.md).

## 24. R2.3 implementation record: Settings in Java

Brief "R2.3: Settings Java Migration", started at `860cedc` (= `origin/main`),
carried out 2026-12-09 on the CachyOS desktop (`desktop-reference`: Ryzen 7
5700X, Radeon RX 9070, 31 GiB, kernel 7.3.8-1-cachyos; Gradle toolchain and
game runs on OpenJDK 25.0.5.1, the shell's default `java` is Temurin 27 and
was not used) with the R1 tool versions (none changed). R2.4 was **not**
started: the Kotlin Gradle plugins, the `kotlin { }` blocks, the Kotlin
source directory configuration and the Fabric Language Kotlin and Kotlin
for Forge declarations are untouched.

### 24.1 Product Owner decisions recorded (R2.3 brief, 2026-12-09)

- R2.2 and B0 are **[Approved]**; R2.3 is authorised.
- Q-R14 (JSpecify) and Q-R15 (Kotlin Settings callbacks become Java
  functional interfaces) apply.
- Component ids (`qol_unified`, `unified_optimizations`), configuration
  namespaces, feature ids, translation namespaces and the version
  `26.3.0-alpha.1-SNAPSHOT` are preserved; Minecraft stays 26.3.
- The B0 performance budgets are **[Approved 2026-12-09]** as engineering
  targets ([technical backlog §A11](../development/technical-backlog.md#a11-performance-benchmarks)).
- BL-T1 and BL-B1–BL-B5 stay open unless evidence closes them.
- Long-term direction unchanged: Rust-First + Java. Future directions S0,
  graphics and the post-R2.3 roadmap are recorded in §24.10 as
  **[Proposed]** only.

### 24.2 Inventory (Verified)

| Kotlin file (removed) | Lines | Java now |
| --- | --- | --- |
| `api/ExperimentalFeatures.kt` | 50 | `ExperimentalFeatures` |
| `api/SettingsWorkspace.kt` | 124 | `SettingsWorkspace`, `WorkspaceHost`, `PanelArea`, `WorkspaceFeature`, `WorkspaceSetting` |
| `api/UnifiedSettingsProvider.kt` | 58 | `UnifiedSettingsProvider`, `SettingsCategory`, `ModuleOrder`, `Capabilities` |
| `config/WorkspacePreferences.kt` | 203 | `WorkspacePreferences` (nested `Selection`, `LoadStatus`), `OpeningBehavior` |
| `registry/ProviderRegistry.kt` | 82 | `ProviderRegistry` (nested `Candidate`), `ModuleEntry` |
| `ui/ButtonPlacement.kt` | 39 | `ButtonPlacement`, `Rect` |
| `ui/FeatureSwitch.kt` | 93 | `FeatureSwitch` |
| `ui/HomeList.kt` | 89 | `HomeList` (nested `Part`, `Line`, `Row`) |
| `ui/NavList.kt` | 176 | `NavList` |
| `ui/SettingsEntry.kt` | 81 | `SettingsEntry` |
| `ui/UnifiedSettingsScreen.kt` | 544 | `UnifiedSettingsScreen` |
| `ui/WorkspaceKeys.kt` | 45 | `WorkspaceKeys` |
| `ui/WorkspaceNavigation.kt` | 309 | `WorkspaceNavigation` |
| **13 files** | **1,893** | **23 files, 2,757 lines** (plus the existing `SettingsSystem`); packages and class names unchanged |

Tests: `ButtonPlacementTest.kt`, `ProviderRegistryTest.kt`,
`WorkspaceNavigationTest.kt`, `WorkspacePreferencesTest.kt` (436 lines,
removed) became Java classes of the same names with the same cases plus 8
new ones (§24.4). `client/common/src/main/kotlin` and
`client/common/src/test/kotlin` no longer exist.

Java consumers changed only where a Kotlin-generated name changed:
`OptimizationsWorkspace` (callback), the `:client:common` tests, the Fabric
game tests (`OptimizationsGameTest`, devFixtures `CoreGameTest`,
`SettingsWorkspaceGameTest`), `SettingsRuntimeGameTest`,
`SettingsNeoForgeRuntimeTest` and `TestSettingsProvider` (JetBrains
`@NotNull`/`@Nullable` from the Kotlin standard library replaced by
JSpecify). `QolWorkspace`, `QolSettingsProvider`,
`OptimizationsSettingsProvider`, `LegacyKeyMigration`, `ClientBootstrap`,
`FabricClientPlatform` and the NeoForge adapter compile unchanged: the
interface method names (`getModuleId`, `getX`, `getOpenKey`, …) were kept.

Order (brief §8): API models and contracts, configuration, registry,
widgets, screen and navigation, entry and lifecycle, then tests and
interoperability references. Settings classes reference each other in a
cycle through the screen, and the consumers implement its interfaces, so
the translation was drafted in that order outside the source tree and
applied as one commit; each layer was compiled with `-Xlint:all -Werror`
before the next was added.

### 24.3 Callback and interface changes (Q-R15)

[Settings architecture §27](../architecture/unified-settings-integration.md#27-settings-in-java-r23-implemented-2026-12-09)
lists every changed signature. In short: `FeatureSwitch` takes a
`Consumer<Boolean>` (Optimizations no longer returns `kotlin.Unit`);
`rows` takes a `BiPredicate`; `setRows` a `Function`; `openingSelection()`
returns a `Selection` record instead of `kotlin.Pair`; data classes are
records (`modId()`, `kind()`, …); `isExperimentalFeaturesEnabled()` and
`OpeningBehavior.id()`; the three preference setters and
`ExperimentalFeatures.setEnabled` declare the `IOException` Kotlin threw
undeclared. Interfaces keep their names and default methods.

### 24.4 Language-difference audit

| Area | Kotlin | Java | Effect |
| --- | --- | --- | --- |
| `trim()` | Unicode whitespace and space separators | custom `trim` with the same predicate (`String.trim()` would keep U+00A0) | A no-break space still clears a search (tested) |
| `Regex` | compiled on every `normalize` call | one static `Pattern` | Same result, less allocation per keystroke |
| Data classes | `getX()` accessors, `copy`, default arguments | records, overloaded constructors, `List.copyOf` where Kotlin copied | Same equality and defaults (tested) |
| `distinct()` | first-occurrence order | `LinkedHashSet` | Same category order (tested) |
| `sortedWith` | stable | `List.sort` (stable) | Same provider order (tested) |
| Returned lists | read-only `List` views | unmodifiable (`List.copyOf`, `toList()`) | Same contract; mutation fails (tested) |
| `object`, `companion` | singletons, `@JvmStatic` | final classes, static members | No `$Companion` classes |
| `@Volatile`, `synchronized` | on the object | `volatile` fields, class lock, double-checked `shared()` | Same thread model (render thread; file writes synchronised) |
| `when` | `$WhenMappings` | `switch` on enums | Same branches |
| `==` | `Intrinsics.areEqual` | `Objects.equals` | Same null handling |
| Null checks | `Intrinsics.checkNotNullParameter` on public parameters | `Objects.requireNonNull` where a caller-supplied value is stored; JSpecify elsewhere | No caller passes null where Kotlin would have thrown |
| Checked exceptions | `IOException` thrown undeclared | declared | Java callers must handle it; QoL, Optimizations and the game tests already did |
| Classes | final by default | `final` on every class that was final | Same |
| Lambdas | `$build$4`, `$panel$area$1` classes | `Area`, `Host` inner classes and lambdas | 10 fewer Settings classes in the JAR (54 → 44) |

### 24.5 JSpecify (Q-R14)

`org.jspecify.annotations.Nullable` (JSpecify 1.0.0, on Minecraft's class
path, no dependency added) marks every nullable parameter, return value,
field and type argument in the migrated files: 67 annotations in 12 of the
23 files (type-use form, e.g. `NavList.@Nullable RowButton`). Everything
else is non-null by convention. `TestSettingsProvider` now uses JSpecify
instead of the JetBrains annotations. No annotation was added to code R2.3
did not migrate.

### 24.6 Configuration compatibility (Verified)

`config/unified_settings/config.json` stays schema 1; no new key, no file
consolidation. Unknown keys are kept; a newer schema is read and never
overwritten; a broken file is set aside on the first write; the layout,
key order and trailing newline are unchanged. Unit tests pin a file
written by the Kotlin build (taken from the pre-migration packaged run:
`last_feature`, `experimental_features_enabled: true`, `x_future_key`) and
the layout of a new file. The packaged upgrade run (§24.7) reads the
QoL, Optimizations and Settings files the Kotlin build wrote.

### 24.7 Validation (all **Verified** 2026-12-09)

Baseline at `860cedc`/`cd1118f` (Kotlin Settings) on the same machine.

| Check | Before (Kotlin Settings) | After (Java) |
| --- | --- | --- |
| `:client:common` unit tests | 36 (Settings 30, bootstrap 6): pass | 44 (Settings 38, bootstrap 6): pass |
| `:client:fabric` unit tests | QoL 437, Optimizations 23, client 9: pass | same 469: pass |
| Client game tests, 20 scenarios (§22.5 list) | Settings, Settingsrestart, Fastipping: pass | all 20 pass in one sequential run (11 min 24 s together with the four below); Inventorysearch passed (BL-T1 not reproduced) |
| `:tests:settings-runtime:runGameTestClient` | pass | pass |
| `:tests:server-runtime:runGameTestCompanion`, `QolOnly` | not re-run (no Settings change expected) | pass |
| `:tests:settings-neoforge-runtime:runClient` (interim NeoForge) | PASS, clean shutdown | PASS, clean shutdown; `maxFps:30` in `options.txt`; Kotlin for Forge still loaded (declared until R2.4) |
| Packaged Fabric `client` ×3 (fresh QoL/Optimizations config) | PASS ×3: "11 of 11", "2 optimizations active", opened on the remembered `zoom`, `x_future_key` kept | same, PASS ×3 |
| Packaged Fabric `upgrade` (QoL, Optimizations and Settings files with non-default choices and unknown keys) | PASS: "Configuration LOADED; 9 of 11 features active", "1 optimizations active", `x_upgrade_key`/`x_future_key` kept | same, PASS |
| Packaged Fabric `no-kotlin` | — | PASS: Fabric still refuses to start without Fabric Language Kotlin (the declaration is R2.4's) |
| Packaged NeoForge `client` | PASS | PASS, clean shutdown, `x_future_key` kept |
| javac `-Xlint:all,-classfile -Werror` | — | no warning in `:client:common` |
| `verifyDist`, `verifyDistNegative` | pass, 29 | pass, 31 (17c Kotlin reference, 17d Kotlin module file) |
| Production JAR | 880,926 B, `dd87fdff…`; 441 entries, 54 Settings classes, `META-INF/unified_client.kotlin_module`, 53 Settings classes with `Lkotlin/Metadata;`, `OptimizationsWorkspace` referencing `kotlin/Unit` and `kotlin/jvm/functions/Function1` | 834,704 B, SHA-256 `024261ed264d4254e120ee98d6e008e3a2def93689499119d0743e013decfcb1`, identical after `--rerun-tasks`; 430 entries, 44 Settings classes; no class with any `kotlin/`, `kotlinx/` or `Lkotlin/Metadata;` bytes, no `.kotlin_module`, no `$Companion`/`$WhenMappings`/`$DefaultImpls` class |
| Server JARs | `f011745d…`, `1ca015d3…` | byte-identical |
| CI-equivalent `client.yml` command, `check_workflow_triggers.py`, `test_gate.py` | — | pass; no workflow changed, path filters already cover `client/**` and exclude `*.md` |

Resource limits: every game ran through the launch gate, one at a time,
at `maxFps:30`, windows on HDMI-A-1 without focus; no orphan test process
before or after any run; the PO's Prism Launcher (running, no game) and
personal instances were not touched; no EULA was accepted. The development
classpath warning about `build/classes/kotlin/main` (an empty Kotlin output
directory, alongside the existing `kotlin/devFixtures` one) is harmless and
disappears with the Kotlin plugin in R2.4.

### 24.8 Remaining Kotlin (input for R2.4)

- **Java-only production implementation: yes.** No `.kt` file remains in
  any production or test source set of `client/`; `tests/` had none.
- **Kotlin-free production runtime: not yet.** The client JAR needs no
  Kotlin type (no `kotlin/` or `kotlinx/` reference, no `Lkotlin/Metadata;`,
  no `META-INF/*.kotlin_module`; now enforced by `verifyDist`, negative
  scenarios 17c and 17d), but `fabric.mod.json` still `depends` on
  `fabric-language-kotlin`, and the interim NeoForge mod declares
  `kotlinforforge`, so players must still install Fabric Language Kotlin.
- Build: the `org.jetbrains.kotlin.jvm` plugin in `:client:common` and
  `:client:fabric` (and the root plugin declaration), their `kotlin { }`
  blocks (`moduleName`, `jvmTarget`, `srcDir("../common/src/main/kotlin")`),
  `kotlin_version`, `fabric_kotlin_version` and `kotlinforforge_version` in
  `gradle.properties`, the Fabric Language Kotlin `implementation`
  dependency (`:client:fabric`, `:tests:settings-runtime`), the Kotlin for
  Forge repository and dependency (`:client:neoforge`,
  `:tests:settings-neoforge-runtime`), and the runtime tests that assert
  Kotlin for Forge is loaded (`SettingsNeoForgeRuntimeTest`) and the packaged
  `no-kotlin` scenarios.
- `:client:common` javac now uses `-Xlint:all,-classfile`: without kotlinc
  in front, javac reads Gson's class files and warns about their missing
  errorprone annotation classes (third-party, not our code).

R2.4 should: remove the plugins, blocks, properties and dependencies
above; drop `fabric-language-kotlin` from `depends` and `kotlinforforge`
from `neoforge.mods.toml`; turn the `no-kotlin` packaged scenarios into
"runs without Kotlin" checks; update `ClientDescriptorTest` and the
NeoForge smoke test; re-run B1 on `mobile-reference` against
`b0-20261208-mobile`.

### 24.9 Performance

Focused Settings probe `runGameTestSettingsbench` (added in R2.3,
[methodology §6](../benchmarks/methodology.md#6-feature-probes)),
`desktop-reference`, Loom development runs at 30 FPS, Java 25.0.5.1,
5 runs each, medians of repeated operations inside each run; campaign
`r23-settings-before-desktop` at `cd1118f` vs `r23-settings-after-desktop`
(sources of `c00e930`), `bench.py compare`:

| Metric (µs) | Kotlin mean ± sd | Java mean ± sd | Change | Verdict |
| --- | --- | --- | --- | --- |
| preferences load | 14.6 ± 0.5 | 12.0 ± 0.3 | −18 % | improvement |
| preferences write | 131.3 ± 2.3 | 133.9 ± 2.5 | +2 % | within noise |
| workspace open | 572 ± 96 | 467 ± 20 | −18 % | improvement |
| navigation | 413 ± 9 | 406 ± 21 | −2 % | within noise |
| search | 636 ± 30 | 495 ± 4 | −22 % | improvement |
| apply (switch press) | 167.4 ± 5.9 | 166.7 ± 1.6 | 0 % | within noise |

Likely causes, not profiled: the search gain matches the static `Pattern`
(Kotlin compiled the regex on each `normalize` call); open and load have
fewer allocations and helper classes. These are development-run operation
latencies, far below a frame (33 ms at the cap), not a player-visible
claim. Packaged component initialisation (`ClientBootstrap`, 3 runs):
56/52/51 ms → 44/47/45 ms, inside the 100 ms budget; startup, FPS, MSPT,
RSS and heap budgets were **not measured** in R2.3: `world-v1` needs
MangoHud, which is not installed on the desktop (BL-B6; the 3 failed B5
attempts are kept in `runs.csv`). Thermal state: CPU Tctl 40 → 58 °C, load
average 0.7 → 3.5 during the campaign, `performance` governor and profile,
desktop on mains. Five earlier probe runs recorded the shell's Java 27 and
are marked `invalid` in `corrections.csv`.

### 24.10 Future directions recorded (R2.3 brief §28–§30) **[Proposed]**

Recorded as product direction only; nothing here is approved for
implementation, and R2.3 implemented none of it.

- **S0, Startup Architecture Discovery.** Investigate aggressive startup
  improvements that keep the game, the loader ecosystem and mod
  compatibility: FastBoot (critical path, initialisation dependencies,
  waits, redundant work, ordering), LazyInit (defer what is not needed
  without moving cost into world entry), PersistentCache (deterministic
  results such as resource indexing and parsing, model baking, texture
  decoding, atlases and, where safe, class transformations; any
  implementation needs environment fingerprints, correct invalidation,
  atomic writes, corruption detection, a vanilla fallback and mod and
  resource-pack compatibility), ParallelInit (existing concurrency,
  independent tasks, synchronisation, thread safety and graphics-context
  ownership; shorten the critical path rather than add threads), NativeCore
  (optional Rust through the future shared native runtime for batch
  parsing, compression, image processing, cache serialisation, file
  indexing and large buffers, only where measured), and JVM AOT cache,
  CDS, Leyden, Fabric Loader and Mixin costs, launcher or Java Agent
  integration where necessary, allocation and GC pressure, ModernFix,
  DashLoader and Horizon's startup. The sub-second target is an
  experimental ambition, not an acceptance requirement; S0 must measure the
  critical path before any implementation is approved.
- **Graphics (unchanged).** Vulkan-First; Rust-First + Java; hybrid
  integration that keeps vanilla rendering semantics for nearby geometry,
  entities and custom models; native-resolution HUD composition; spatial
  and temporal upscaling; a dedicated distant-terrain LOD renderer (Voxy,
  Distant Horizons and Kernix as technical references); integration with
  future Vibrant Visuals rather than a competing shader-pack system; FSR,
  XeSS and DLSS according to real SDK, hardware, platform and licensing
  support; compatibility, safe fallback, benchmark-driven work. No
  scaffolding or renderer discovery yet.
- **Roadmap after R2.3** (**superseded 2026-12-10** by the
  [official roadmap](../../ROADMAP.md), §27), each step subject to PO approval: R2.4 (remove
  the Kotlin runtime and build dependencies), B1 (comparative benchmark
  after Kotlin removal), V1 (Minecraft 26.3 → 26.4), B2 (26.4 baseline and
  an OpenGL/Vulkan comparison where supported), R3 (Development, Preview
  and Production profiles), R4 (universal client and server integration),
  MDA2a (native access discovery), MDA2b (production Rust/FFM
  infrastructure), S0, G0 (upscaling discovery), L0 (LOD discovery).
  Minecraft stays 26.3 through R2.4.

### 24.11 Limitations and readiness for R2.4

- Manual QA R23-01 and R23-02 (the PO's own instance) are pending;
  R22-xx and earlier cases are unchanged.
- BL-T1 stays open: not reproduced in this run (1 Inventorysearch pass),
  not fixed.
- `world-v1` not re-run (BL-B6); startup, FPS and memory budgets unverified
  for R2.3.
- Paper scenarios and real-network checks still need the PO to accept the
  EULA; not attempted.
- Windows not exercised; NeoForge remains the interim Settings-only target.
- **Readiness for R2.4: yes, technically** (§24.8 lists the removals).
  R2.4 needs PO approval.

## 25. R2.4 implementation record: no Kotlin runtime

Brief "R2.4: Kotlin Runtime & Build Dependency Removal", started at
`a8a395b` (= `origin/main`), carried out 2026-12-09 on `desktop-reference`
(Ryzen 7 5700X, Radeon RX 9070, 31 GiB, CachyOS kernel 7.3.8; builds,
tests, game runs and benchmarks on OpenJDK 25.0.5.1; the Gradle daemon
itself runs on the shell's Temurin 27, which compiles nothing: every
compile and run task uses the Java 25 toolchain). No tool version
changed. B1, V1 and later milestones were **not** started.

### 25.1 Product Owner decisions recorded (R2.4 brief, 2026-12-09)

- R2.3 is **[Approved]**; R2.4 is authorised.
- Java 25 and Rust remain the long-term implementation languages; the
  Gradle Kotlin DSL stays permitted indefinitely.
- Kotlin source and runtime dependencies are no longer required for
  Unified-owned production code.
- Version `26.3.0-alpha.1-SNAPSHOT`, configuration identities and
  namespaces, experimental behaviour and the B0 budgets are preserved.
- MangoHud is not required for this milestone; BL-B6 and BL-T1 stay open;
  the EULA blockers are unchanged.

### 25.2 Pre-removal inventory (Verified at `a8a395b`)

| Reference | Where | Class (brief §5) | R2.4 |
| --- | --- | --- | --- |
| `org.jetbrains.kotlin.jvm` 2.4.21 | `settings.gradle.kts` (version), root `build.gradle.kts` (`apply false`), `:client:common`, `:client:fabric` | production build | removed |
| `kotlin { jvmToolchain, jvmTarget, moduleName, srcDir("../common/src/main/kotlin") }` | `:client:common`, `:client:fabric` | production build | removed (the `java { toolchain }` blocks already set Java 25) |
| `kotlin-stdlib` (plugin default) | `:client:common` compile/runtime | production build | gone with the plugin |
| `kotlin_version`, `fabric_kotlin_version`, `kotlinforforge_version` | root `gradle.properties` | production build | removed |
| `fabric-language-kotlin` | `fabric.mod.json` `depends`; `implementation` in `:client:fabric`, `:tests:settings-runtime`, `:tests:server-runtime` (19 Kotlin modules on their classpaths: stdlib, reflect, coroutines, serialization, datetime, io, atomicfu) | production runtime, development, test | removed |
| `kotlinforforge` 6.5.0 | `neoforge.mods.toml` `[[dependencies]]`; repository and `implementation` in `:client:neoforge`, `:tests:settings-neoforge-runtime` (16 Kotlin modules); `neoforge.warnings.logofile.hide` | interim runtime, development, test | removed |
| `kotlin.Unit` and the `kotlinforforge` check | `SettingsNeoForgeRuntimeTest` | test | replaced by reported presence checks |
| `fabric-language-kotlin` expected in `depends` | `ClientDescriptorTest` | test | now expected absent from every relationship |
| `no-kotlin` expected to fail; FLK/KFF installed by default | `tests/packaged/settings.sh` | test | inverted (§25.5) |
| Trigger example `client/common/src/main/kotlin/…SettingsEntry.kt` | `check_workflow_triggers.py` | CI | the Java path |
| `kotlin/`, `kotlinx/` platform prefixes; scenarios 7, 7b, 17c, 17d | `ArchiveVerifier` | packaging guard | kept (guards) |
| Kotlin plugin, FLK, KFF, `SpikeCommon.kt` | `spikes/multiloader` (separate build, CI `spike-multiloader`), `spikes/unified-settings-nesting` | development-only experiment | kept; their Kotlin versions are now pinned in the spike builds, since the root no longer declares them |
| `.kotlin/` | `.gitignore` | Kotlin Gradle plugin session directory (spikes) | kept |
| Gradle Kotlin DSL (`*.gradle.kts`) | every build script | Gradle infrastructure | kept (approved) |
| "Kotlin" in comments and test names describing former semantics | Java sources and tests | historical documentation | kept where they explain a kept behaviour; one stale test comment fixed |
| Kotlin in `docs/discovery`, `client/history`, benchmark rows (`mod_set` with FLK) | documentation, evidence | historical | kept unchanged |
| Kotlin dependencies of Minecraft, Fabric Loader, Fabric API, NeoForge | resolved graphs | external | none found |

### 25.3 Changes

- Build: no project of the root build applies a Kotlin plugin; no Kotlin
  property, repository or dependency remains (`git grep` outside
  `spikes/`, docs and evidence finds only guards, tests of the guards,
  the benchmark stack metadata and comments).
- Fabric: `fabric.mod.json` `depends` is `fabricloader`, `minecraft`,
  `java`, `fabric-api`. Fabric Language Kotlin is neither required,
  recommended nor declared incompatible.
- NeoForge (interim, Settings only, not distributed): the mod was already
  `modLoader = "javafml"` (NeoForge's Java language provider, as in the
  MDA1a/MDA1b spikes); only the `kotlinforforge` `[[dependencies]]` entry
  and the build dependency were removed. Its dependencies are now
  `neoforge`, `minecraft` and the three legacy `incompatible` entries.
- `verifyDist`: `--forbid-dependency fabric-language-kotlin` and
  `kotlinforforge` on the client JAR ([packaging guard §7](../development/packaging-guard.md#7-kotlin-transition-r2-completed-in-r24));
  negative scenarios 17e (required again) and 17f (declared incompatible);
  33 scenarios.
- Spikes: `spikes/multiloader` and `spikes/unified-settings-nesting` keep
  Kotlin 2.4.21 / Fabric Language Kotlin 1.14.2 to stay reproducible
  (MDA1a, MDA1b, M2.1.0 evidence); `spike-multiloader.yml` now also runs
  when the root `gradle.properties` changes, since the spike reads it.
  Both still build (`./gradlew -p spikes/multiloader build`, `help` for
  the nesting spike).

### 25.4 Dependency graph after R2.4 (Verified)

`gradle dependencies` for every configuration of `:client:common`,
`:client:fabric`, `:client:neoforge`, `:tests:settings-runtime`,
`:tests:server-runtime`, `:tests:settings-neoforge-runtime`,
`:libs:protocol`, `:mods:server` and `:plugins:paper`: **no**
`org.jetbrains.kotlin*`, `kotlinx`, `thedarkcolour` or
`fabric-language-kotlin` artifact (before: 19 Kotlin modules on the Fabric
compile and runtime classpaths, 16 on NeoForge's, `kotlin-stdlib` on
`:client:common`). The Fabric runtime classpath is Fabric Loader, Fabric
API, `:libs:protocol`, ASM, Mixin and MixinExtras plus Minecraft's
libraries; NeoForge's is NeoForge and Minecraft's. Runtime requirement of
the client: Minecraft 26.3, Java 25, Fabric Loader ≥ 0.20.1, Fabric API.
This is a statement about Unified's own dependencies: another installed
mod may still bring Kotlin into the game process (§25.5, coexistence).

### 25.5 Validation (all **Verified** 2026-12-09)

Baseline at `a8a395b` (R2.3 artifact, Fabric Language Kotlin and Kotlin
for Forge still declared) on the same machine.

| Check | Before (R2.3 state) | After R2.4 |
| --- | --- | --- |
| Unit tests | `:client:common` 44, `:client:fabric` 469: pass | same counts: pass |
| `verifyDist`, `verifyDistNegative` | pass, 31 | pass, 33 (17e, 17f) |
| Clean build | — | `./gradlew clean`, then build; and a fresh `git worktree` at `ec14f71` with `--no-build-cache --no-configuration-cache`: every compile and test task executed, no Kotlin task, no `build/classes/kotlin`, same JAR SHA-256 |
| Development classpaths | 19 Kotlin modules (FLK) on Fabric, 16 (KFF) on NeoForge | none; in the 23 Fabric game runs Fabric's mod list shows no `fabric-language-kotlin` or `org_jetbrains_kotlin*`; the former "class path entries reference missing files: build/classes/kotlin/…" warning is gone |
| Client game tests (20 scenarios), `:tests:settings-runtime` Client, `:tests:server-runtime` Companion and QolOnly | pass (R2.3) | all 24 tasks pass in one sequential run (11 min 21 s) without any Kotlin runtime; Inventorysearch passed (BL-T1 not reproduced) |
| `:tests:settings-neoforge-runtime:runClient` | PASS with KFF | PASS, clean shutdown, `kff.loaded=false`, `kotlin.present=false`, `maxFps:30` |
| Packaged Fabric `client` | PASS (with FLK) | PASS, 0 Kotlin mods loaded, "11 of 11", component init 41–46 ms |
| Packaged Fabric `upgrade` (former three-JAR QoL/Optimizations files, R1/R2.3 Settings file, non-default choices, unknown keys) | PASS | PASS without FLK: "Configuration LOADED; 9 of 11 features active", "1 optimizations active", `x_upgrade_key`/`x_future_key` kept, opened on the remembered `zoom` |
| Packaged Fabric `no-kotlin` | PASS = refused ("requires … fabric-language-kotlin") | PASS = **starts**; no Kotlin mod and no Kotlin JAR in `mods/` |
| Packaged Fabric `with-kotlin` (FLK installed, coexistence) | — | PASS; 13 Kotlin mod entries loaded next to Unified |
| Packaged Fabric `no-fabric-api` | PASS = refused | PASS = refused ("requires any version of fabric-api") |
| Packaged Fabric `legacy` (old `unified-qol` JAR) | PASS = refused | PASS = refused ("Incompatible mods found", `qol_unified`, `unified_settings`) |
| Packaged NeoForge `client` / `no-kotlin` | PASS (KFF) / PASS = refused | PASS / PASS without KFF: report `kff.loaded=false`, `kotlin.present=false`, `client.dependencies=neoforge,minecraft,qol_unified,unified_optimizations,unified_settings`, `verdict=PASS`, `shutdown=clean` |
| Packaged NeoForge `with-kotlin` | — | PASS; `kff.loaded=true`, `kotlin.present=true` |
| Packaged NeoForge `legacy` (old `unified-settings-neoforge` JAR) | PASS = refused | PASS = refused (incompatible) |
| Production JAR | 834,704 B, `024261ed…` | `dist/unified-client-26.3.0-alpha.1-SNAPSHOT.jar`, 834,677 B, SHA-256 `95f2e22aee083583289c74c8c20aabe2102acd81c6298cfa796c04baccfb566e`, identical in the fresh worktree; only `fabric.mod.json` differs from R2.3 (no `fabric-language-kotlin`), every class byte-identical; 483 classes scanned (nested protocol included): no `kotlin/`, `kotlinx/`, `Lkotlin/Metadata;`, `kotlin/Unit`, `kotlin/jvm/functions`, `.kotlin_module`, `$Companion`, `$WhenMappings` or `$DefaultImpls`; one nested JAR (`unified-protocol-0.1.0-SNAPSHOT.jar`) |
| Server JARs | `f011745d…`, `1ca015d3…` | byte-identical |
| Spikes | — | `./gradlew -p spikes/multiloader build` pass; nesting spike configures |
| `check_workflow_triggers.py`, `test_gate.py`, `bench.py validate` | pass | pass (737 files, 9 workflows); 60 runs, 4,692 measurements |

Configuration compatibility: no schema or path changed; the upgrade run
reads files in the three-JAR format and the R1/R2.3 Settings format;
component ids, feature ids, choices, unknown keys, the experimental gate,
the remembered Settings feature, the migrated key binding and both
languages behave as before. Resource limits: one game at a time through
the launch gate, `maxFps:30` on every ordinary run, the benchmark
exclusive with its explicit 30 FPS opt-in, windows on HDMI-A-1, no orphan
process after any run; Prism Launcher (running, no game) and personal
instances untouched; no EULA accepted; the legacy JARs were copied
read-only from the ignored legacy build directories into a scratch
`LEGACY_DIR`, nothing deleted.

### 25.6 Performance

Campaign `r24-startup-nofps-desktop`, `desktop-reference`, Java 25,
workload `world-v1` with `--no-frames` (no MangoHud: **no FPS, frame-time
or MSPT figure was measured**), 30 FPS cap, 3 alternating rounds (order
flipped in round 2), 15 runs, all `ok`; CPU 33–57 °C, load average 1–2.
Pre-R2.4 B3/B5 used the saved R2.3 artifact (`--unified-jar`), post-R2.4
B2/B2U5/B3U5 the Kotlin-free one. Means of 3 (`bench.py compare`; "noise"
= inconclusive):

| Metric | B2 | B2U5 (R2.4) | B3 | B5 (R2.3) | B3U5 (R2.4 + FLK) |
| --- | --- | --- | --- | --- | --- |
| `startup.mods_resolved` (ms) | 1,403 | 1,412 | 1,442 | 1,448 | 1,446 |
| `startup.window_created` (ms) | 5,426 | 5,477 | 5,521 | 5,552 | 5,582 |
| `startup.client_ready` (ms) | 7,664 | 7,693 | 7,774 | 7,800 | 7,794 |
| `world.ready` (ms) | 9,649 | 9,681 | 9,785 | 9,793 | 9,817 |
| `startup.unified_component_init` (ms) | — | 41 | — | 42 | 46 |
| `jvm.classes_loaded_ready` | 35,033 | 35,327 | 35,024 | 35,292 | 35,368 |
| `heap.after_gc_max`, startup (MiB) | 177 | 177 | 178 | 179 | 182 |
| `process.rss_peak` (MiB, 4 GiB fixed heap) | 4,740 | 4,723 | 4,728 | 4,727 | 4,749 |

- R2.4 stack vs R2.3 stack (B2U5 vs B5): `mods_resolved` −35 ms
  (*improvement*: Fabric no longer discovers Fabric Language Kotlin and
  its 12 nested modules); `client_ready` −107 ms and `world.ready`
  −112 ms point the same way but are inconclusive at n = 3; memory, GC
  and class count within noise. The gain is the absent dependency, not
  faster Unified code (the classes are identical).
- Budgets (Unified vs its reference stack; R2.4: B2U5 vs B2): startup
  +29 ms (≤ 200 ms), component init 41 ms (≤ 100 ms), heap after GC at
  startup +0.7 MiB (≤ 20 MiB), RSS within noise (≤ 100 MiB), +294 loaded
  classes (Unified's own); all inside the approved targets. Average FPS,
  p99 frame time and MSPT budgets: **not measured** (BL-B6). R2.3 on its
  stack (B5 vs B3) was the same: +26 ms, +267 classes.
- Coexistence (B3U5 vs B2U5): the cost is Fabric Language Kotlin's own
  (`mods_resolved` +34 ms, the same as B3 vs B2); Unified's component
  init and behaviour do not change.
- Packaged development-style runs (`settings.sh`) gave component init
  41–55 ms before and after; not a controlled comparison.

### 25.7 Limitations, manual QA and readiness for B1 and V1

- Manual QA: R24-01 (PO's instance without Fabric Language Kotlin) and
  R24-02 (next to a mod that needs it) pending; SET-ML-04 dropped
  (expectation reversed by R2.4); R23-xx and earlier unchanged.
- BL-T1 open (not reproduced this time); BL-B6 open: frame metrics need
  MangoHud or another approved tool on the desktop; `--no-frames` covers
  startup and memory only.
- EULA: Paper scenarios, dedicated-server and real-network checks still
  need the PO to accept the EULA manually; not attempted.
- Windows not exercised; NeoForge stays the interim Settings-only target
  (R4); the interim JAR's descriptor is checked by its smoke test, not by
  `verifyDist` (it is not in `dist/`).
- The bytecode audit is a byte search of class files (constant-pool names);
  it does not see a class loaded by a computed name. Unified loads none.
- **Readiness:** B1 (comparative campaign; B2 is now the reference stack,
  B2U4–B2U6 the Unified scenarios, ideally with frame metrics on
  `mobile-reference` or with BL-B6 resolved) and V1 (Minecraft 26.4: no
  Kotlin version to align any more) can start once the PO approves them.

## 26. B1 record: Kotlin-free performance validation

Brief "B1: Kotlin-Free Performance Validation", authorised by the PO on
2026-12-09 after approving R2.4; started at `9a7cf45`. Minecraft 26.3 and
`26.3.0-alpha.1-SNAPSHOT` unchanged; no production code changed. A power
outage at 15:55 UTC interrupted the unlimited-FPS stage; the PO decided to
close B1 on the surviving data (48 runs, 7,472 measurements, all `ok`).
Results: [desktop reference baseline](../benchmarks/desktop-reference-baseline.md)
(partial) and [B1 comparison](../benchmarks/b1-kotlin-free-comparison.md).

For the R2 consolidation:

- The R2.2, R2.3 and R2.4 artifacts rebuild byte-identically from their
  commits and were measured side by side (`B5@R2.2`, `B5@R2.3`, `B2U5`).
- R2.2 → R2.3 (Settings to Java): no measurable change; startup direction
  favours R2.3, inconclusive at n = 3.
- R2.3 → R2.4 (Kotlin runtime removed): `mods_resolved` −30 ms
  (confirmed, also in the R2.4 checkpoint); about −100 ms to the world
  (possible): the cost of Fabric Language Kotlin, which Unified no longer
  requires. With FLK installed anyway (B3U5) that cost returns and nothing
  else changes.
- Current Unified on B2: about +100–140 ms startup, 38–46 ms component
  initialisation, no measurable memory or 30 FPS efficiency cost; FPS and
  frame-time budgets not evaluated (unlimited stage n = 1–2).
- No result calls for Rust, a native component or a startup optimisation;
  S0 observations are in the comparison's §8. V1 (26.4) has a 26.3
  reference (comparison §9).

## 27. RM0 record: official roadmap and first release scope

Brief "Official Roadmap & First Release Scope", 2026-12-10, started at
`02a167e` (= `origin/main`, clean). Documentation and planning only: no
production source, build file, version, tag or release changed; Minecraft
stays 26.3; nothing was launched or benchmarked.

Recorded, each **[Approved 2026-12-10]** by the PO unless marked:

- The official [roadmap](../../ROADMAP.md) replaces the §24.10 sequence. The
  first release path is RM0 → V1 → R3 → R4 → US0 → US1 → US2 → RM1 → RM2 →
  QA1 → REL1 (a planning baseline; each milestone needs its own brief). B2,
  MDA2a/MDA2b, S0 and G0 are no longer first-release prerequisites; L0 (own
  LOD) is **[Deferred]**.
- First release scope, acceptance criteria, website, internationalization,
  public changelog and feature history, documentation links and Server
  Companion validation: [release plan](../development/release-plan.md).
- R3 stays a release prerequisite. Maturity model Stable / Approved
  Experimental / Preview / Internal maps onto Q-R6. **Inventory Tabs becomes
  Internal / Development** (supersedes §10.1's "keeps EXPERIMENTAL"):
  physically excluded from Preview and Production, configuration preserved
  ([release plan §4.1](../development/release-plan.md#41-inventory-tabs-becomes-development-only-approved-2026-12-10-superseded-2026-12-23)).
- R4's universal distribution direction (Q-U1–Q-U6) and Protocol V1 are
  unchanged; only validated platforms are advertised.
- Language and runtime principles unchanged: Java 25; Rust only where
  measured; Gradle Kotlin DSL permitted. The Fast Startup direction of
  §24.10 is kept as a long-term initiative (S0), not required for the first
  release, with the sub-second target experimental.
- Graphics: [graphics discovery §15](unified-graphics-rust-vulkan.md#15-revised-graphics-direction-2026-12-10-rm0)
  (Voxy, Distant Horizons and Iris integration preferred; own LOD deferred;
  upscaling kept).
- Benchmarks: B1 stays closed; BL-B7 and BL-B8 become milestone BI1 (before
  the next full campaign, not a release prerequisite); B2 is not an
  automatic release blocker. [Reference World](../benchmarks/reference-world.md)
  recorded, not a release prerequisite.
- Unified Search: [product brief](../qol/product/unified-search.md),
  milestones US0–US3+ [Proposed].
