# Packaging guard (R1a)

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Implemented 2026-12-08 (brief "R1a: Production & Universal Packaging
Guard"), started at `e338883`. The current `dist/` layout, mod ids,
versions and artifacts are **unchanged**; only their verification is
stronger. Decisions behind it: Q-U5 (assembly conventions) and Q-R5
(R1a first), both [Approved 2026-12-08]
([consolidation discovery §19](../discovery/unified-consolidation-java-rust.md#19-product-owner-decisions-required),
[universal JAR discovery §20](../discovery/universal-jar-feasibility.md#20-product-owner-decisions)).

> **R1 (2026-12-08):** `dist/` now holds one client JAR,
> `unified-client-<version>.jar` (mod `unified_client`), instead of the
> QoL, Optimizations and Settings JARs; the server JARs are unchanged.
> §3.1 and §5 describe the R1 contract; the R1a per-mod contract is in Git
> history (`99f0cef`).

## 1. What runs where

| Command | What it does |
| --- | --- |
| `./gradlew collectJars` (or root `build`) | Syncs the production JARs into `dist/`, `dist/server/` and `dist/forge/`, then `verifyDist` |
| `./gradlew verifyDist` | Checks `dist/` against the contract in the root [`build.gradle.kts`](../../build.gradle.kts) |
| `./gradlew verifyDistNegative` | Breaks copies of the real JARs one rule at a time; each must be rejected (§5) |
| `./gradlew -p spikes/multiloader :universal:client:verifyUniversalJar :universal:server:verifyUniversalJar` | The universal contracts on the R0.1 spike JARs (§4) |
| `… :universal:client:verifyUniversalJarNegative :universal:server:verifyUniversalJarNegative` | Their negative tests |
| `spikes/multiloader/universal/check-archives.sh` | Both of the above for the spike, then size, classes and SHA-256 |

CI: the new [`dist.yml`](../../.github/workflows/dist.yml) runs
`collectJars` (with `verifyDist`) and `verifyDistNegative`, prints the
SHA-256 of every distributed file and uploads `dist/`. It is path-aware like
the module workflows: it runs for the modules that ship in `dist/`, the
shared build files and the guard itself, never for Markdown. Since the
universal client (2026-12-24) that includes `client/neoforge` and
`client/universal`. `spike-multiloader.yml` runs the
spike contracts, their negative tests and the byte-identical rebuild. No
game is started.

## 2. Design

One verifier, [`gradle/verification/ArchiveVerifier.java`](../../gradle/verification/ArchiveVerifier.java),
JDK only, run with the Java 25 source launcher; its negative tests are
[`ArchiveVerifierTest.java`](../../gradle/verification/ArchiveVerifierTest.java)
next to it. It is called by two separate Gradle builds (the root build and
the multi-loader spike) and can be run by hand, so it is neither a Gradle
plugin, a Gradle project nor a library dependency. It has no knowledge of
Unified: every expectation is an explicit command-line contract written by
the build that owns the artifact. The contract is derived from the real
source sets wherever possible:

- **Provenance (`--from`).** Every packaged file must exist in the main
  source-set output (classes of every language, processed resources) of the
  projects that build the JAR, or be packaging the contract names (the
  manifest, expected nested JARs, `--allow`). A class from any other source
  set (tests, game tests, `devFixtures`, `dnsprobe`, benchmarks) can
  therefore never pass, whatever its name: legitimate production classes
  such as `DevelopmentFeatures` or `StartupReport` pass because they are in
  `main`, not because of a name list.
- **Development outputs (`--forbid-from`).** The outputs of every
  non-`main` source set and of the `tests/*` projects are also passed with
  their names, so a leak is reported as `development or test content X
  (from :client:fabric:devFixtures)`. They are not task inputs (nothing extra is
  compiled); provenance is the guarantee.

## 3. Rules

Always checked, for every JAR:

| Rule | Detail |
| --- | --- |
| No duplicate entry | Read from the central directory itself (`java.util.zip` hides duplicates) |
| No platform or runtime classes | `net/minecraft`, `com/mojang`, `net/fabricmc`, `net/neoforged`, `org/bukkit`, `io/papermc`, `org/spigotmc`, `org/spongepowered`, `org/objectweb`, `kotlin`, `kotlinx` |
| Descriptors parse | `fabric.mod.json`, `META-INF/neoforge.mods.toml`, `META-INF/jarjar/metadata.json`, `paper-plugin.yml`, when present |
| Entry points exist | Every Fabric entrypoint class (string or `{"value"}` form, `::member` stripped); Paper `main`, `loader`, `bootstrapper`; NeoForge `@Mod` classes named by the contract carry `@Mod` |
| Mixin metadata | Every configuration a descriptor declares exists; every declared Mixin class and config plugin exists; every packaged `*.mixins.json` is declared by some descriptor; no loader declares one twice; loader-only configurations (`--loader-only`) are declared only by that loader; server artifacts may forbid `client` Mixins (`--no-client-mixins`) |
| Nested libraries | `META-INF/jars/` and `META-INF/jarjar/` hold exactly the expected JARs; no library nested twice (name without version); no class both nested and flattened; every `fabric.mod.json` `jars` file and JarJar `path` exists |
| Distribution layout | `--expect` globs: exactly one file each, nothing else in the directory |
| Forbidden references | `--forbid-reference` rejects a class name prefix in every class, nested libraries included (2026-12-28): on 1.21.x a NeoForge JAR may hold no `net/minecraft/class_` name (negative case N1) |
| Names looked up as text (BL-SA1, 2027-01-01) | On 1.21.x `verifyDist` first runs `verifyRuntimeNames` (`gradle/names/RuntimeNames.java`): every private game field the Shulker Access engine finds by name must exist in the mappings with that class, type and both names, and no other class of the Fabric client, Unified Server Fabric or the shared core may look up a class or member by name. Its own negative cases are in `RuntimeNamesTest` |
| Forbidden text (SA3.3) | `--forbid-text` rejects a string in any non-class entry (resources, descriptors, Mixin configurations; nested `.jar` and `.png` skipped). The client forbids `qol_unified.feature.inventory_sort.` and `inventorysort`, beside the forbidden class prefix and references `unified/qol/feature/inventorysort/`: suspended Inventory Sort stays out of every distributed client |

Archive validity does not prove that Mixins apply at run time; the
run-time verifier (MDA1b, ported to Java in R0.1) stays the evidence for
that.

### 3.1 Current `dist/` contract (R1)

| JAR | Contract |
| --- | --- |
| `unified-client-*.jar` | id `unified_client`; every file from `:client:fabric` main (which compiles `:client:common` and, since MV1, the `:libs:core` sources: `ConfigurationService` is required; Unified Core is compiled in, never nested, except its version rules `unified/core/version/`, which since UPD2 come with the nested update library and may not appear twice); entry point `unified.client.fabric.UnifiedClientFabric` and `ClientBootstrap` present; `qol_unified.mixins.json` and `unified_optimizations.mixins.json` present, declared once and every listed Mixin class present; QoL, Optimizations and Settings `en_us` translations present (resource ownership); nests exactly Protocol, (UPD2) Unified Updates and (SC8) Unified Server Common, whose own files all come from `:libs:protocol`, `:libs:updates` and `:server:common` main (`--nested-from`); `IntegratedHost` present; since SA3.1 `SlotHiddenMixin` and `ContainerViews` present (Inventory Tabs hides a parent's storage slots behind a shown Shulker Box); since SA3.2 the guards `ContainerInputGuardMixin` and `ContainerClickPacketGuardMixin` (no input or click packet reaches a hidden parent slot), the compact-layout accessors `SlotPositionAccessor`, `ContainerViewGeometryAccessor` and `ChestScreenRowsAccessor`, and the compact Inventory Sort control `SortIcon` present; since ED0–ED2 `EnhancedDebugFeature`, the Mixins `DebugOverlayEraMixin`, `DebugDisplayerEraMixin`, `DebugTextEraMixin`, `DebugOptionsEntryEraMixin` and `DebugOptionsScreenAccessor`, and `ColorPickerScreen` present; no other nested JAR (so no `unified-settings`); no `META-INF/neoforge.mods.toml`, `unified/client/neoforge/` or `unified/settings/platform/` (the removed reflective platform); no `unified/server/`, `paper-plugin.yml`, `plugin.yml`; since FR1.1 the optional `modmenu` entry point class `unified.client.fabric.UnifiedModMenu` present, no `com/terraformersmc/` class and no descriptor relationship to `modmenu`; since RV3 the optional JEI and REI entry point classes `UnifiedJeiPlugin` and `UnifiedReiPlugin` present, no viewer or viewer-library class (`mezz/`, `me/shedaniel/`, `dev/architectury/`, `dev/emi/`) and no descriptor relationship to a viewer |
| `server/unified-server-*-fabric.jar` (fallback, Q-R4S1-2) | id `unified_server`; from `:mods:server` main; nests exactly Protocol and (SC8) Unified Server Common (contents from `:libs:protocol` and `:server:common` main), never flattened (`unified/server/common/` forbidden at the top level); requires `unified_server.mixins.json` for SA3 menu invalidation; no Paper classes or descriptor; no `unified/qol`, `unified/optimizations`, `unified/settings`; no class references `net/minecraft/client/` or `com/mojang/blaze3d/` |
| `server/unified-server-<version>.jar` (R4-S1, universal) | exact file name from the server product version; id `unified_server`; Fabric entry `unified.server.UnifiedServerFabric`; `paper-plugin.yml` main `unified.server.paper.UnifiedServerPaper` and loader `unified.server.paper.boot.UnifiedServerPaperLoader`; files from `:mods:server` + `:plugins:paper` main and the generated `universal-metadata` (manifest, platform list, universal `paper-plugin.yml`); nests exactly Protocol and Unified Server Common with their provenance; `--library-manifest META-INF/unified/server-libraries.txt` recomputes every digest and length and rejects duplicates, omissions, extra and unsafe names; `--isolate`: no `unified/server/paper/**` class references `net/fabricmc/`, `net/neoforged/`, `net/minecraftforge/` or `org/spongepowered/`; since SA4 only the Shulker Access adapter `unified/server/paper/shulker/` may reference Minecraft, CraftBukkit and the engine, so no `unified/server/paper/*` or `unified/server/paper/boot/**` class references `net/minecraft/`, `com/mojang/`, `org/bukkit/craftbukkit/` or `unified/server/common/`; `unified/server/paper/shulker/PaperShulkerAccess.class` required (from `:plugins:paper-shulker` main); and no `unified/server/*` (Fabric) class references `org/bukkit/`, `io/papermc/` or `unified/server/paper/`; no `plugin.yml`, `META-INF/neoforge.mods.toml`, `META-INF/mods.toml`, or flattened core; requires `unified_server.mixins.json` for Fabric; same server rules ([server companion §22](../architecture/unified-server-companion.md#22-r4-s1-universal-unified-server-jar-2026-12-14)) |
| `server/unified-server-*-paper.jar` (fallback, Q-R4S1-2) | `paper-plugin.yml` main `unified.server.paper.UnifiedServerPaper`; from `:plugins:paper` + `:plugins:paper-shulker` + `:server:common` + `:libs:protocol` + `:libs:updates` main (both libraries stay unpacked); `CompanionEndpoint` present; no Fabric or NeoForge descriptor; no nested JAR; since SA4 the adapter `PaperShulkerAccess` and the engine `ShulkerEngine` required, and of the core only `unified/server/common/shulker/` (`--confine`); the same Paper isolation as the universal JAR, and no `unified/server/common/**` class references `org/bukkit/`, `io/papermc/` or `net/fabricmc/`; same server rules (no Minecraft, CraftBukkit or Paper class bundled) |

The client's Gradle build sets the deterministic options explicitly
(`isPreserveFileTimestamps = false`, `isReproducibleFileOrder = true`,
`DuplicatesStrategy.FAIL`), as the R0.1 spike does. `collectJars` is a
`Sync`, so a stale `unified-qol-*`, `unified-optimizations-*` or
`unified-settings-*` JAR is removed from `dist/`, and `--expect` rejects any
file that is not expected.

Everything the previous `verifyDist` checked is still checked: exactly one
JAR per prefix, nothing else, the Fabric server's id and nested protocol,
no Paper classes in it, the Paper plugin's main class and bundled protocol,
no API classes, no development packages, no server classes in client JARs.

**26.4 target (MV2.2).** `-Punified.mc=26.4` verifies
`build/26.4/dist/`: `unified-client-26.4.*.jar` with the client contract
and `server/unified-server-26.4.*-fabric.jar` with the same Fabric server
contract as 26.3, plus (R4-S1) `server/unified-server-26.4.*.jar` with the
universal contract (its platform list names no Paper release). There is no
Paper fallback JAR. `verifyDistNegative` runs the `fabric` suite there:
every `dist` scenario except the Paper fallback ones, plus U1–U13.

**1.21.11 target (MV-Legacy, 2026-12-26).** `build/1.21.11/dist/` has no
universal JAR: Fabric JARs are remapped and NeoForge and Forge JARs are not. It
holds `unified-client-…-fabric.jar`, `-neoforge.jar` and `forge/…-forge.jar`, and
the same three for the server. A remapped JAR may not name Minecraft classes in
Mojang's names; `verifyNamedJars` applies the client-class rule to the server
before remapping. `verifyDistNegative` runs the `legacy` suite. Since 2026-12-27
`server/unified-server-…-paper.jar` is there too, under the same contract as on
26.x: Paper runs Mojang's names, so it is not remapped.

Every target also checks the Java level (`--java N`): no class of a JAR, nested
JARs included, may need a Java newer than the target's (21 for 1.21.11, 25
otherwise). Scenarios J1 and J2 cover it. The first Forge JARs for 1.21.11 packed
the protocol library built for Java 25 and could not start, which only a real
start showed.

**R3 (2026-12-23).** A production client must carry the production profile
marker and nothing of the preview source set (25a to 25f); `verifyPreview`
checks the preview client against the same contract plus that source set
([build profiles](build-profiles.md)). Every nested JAR must be declared in
`fabric.mod.json` (21c).

**UPD2 (2026-12-23).** Every client and server JAR carries the update
library; no JAR may contain or reference the signing half of the release
metadata (`unified/release/PrivateKeys`, `ReleaseTool`, `Artifacts`).
Negative scenarios 17g and 17h cover signing code and duplicated version
rules in the client.

**R4-S1 negative scenarios (U1–U13).** Manifest digest mismatch, nested
library missing from the manifest, extra nested library, library listed
twice, manifest naming a library that is not nested, unsafe (`../`) name,
Paper class referencing Fabric, Fabric class referencing Paper, Paper
loader removed from `paper-plugin.yml`, flattened companion core, NeoForge
descriptor without a validated adapter, missing manifest, missing universal
JAR. Two new verifier options: `--library-manifest ENTRY` and
`--isolate GLOB=PREFIX` (`**` crosses directories).

**Forge (R4, 2026-12-25).** `collectJars` also builds `client/forge` and
`server/forge`, each in its own Gradle build, and collects
`unified-client-<version>-forge.jar` and `unified-server-<version>-forge.jar` in
`dist/forge/`. The same contract checks both: `mods.toml`, `pack.mcmeta` and the
`@Mod` class are required (`--forge-mod`), Mixin configurations are read from the
manifest, only the adapter may name Forge, and no Fabric, NeoForge, Paper, test,
preview, Inventory Sort, signing or (in the server) client code may ship.
Since 2026-12-29 the libraries and the companion core are nested, never unpacked
(`gradle/forge-nested.gradle`): unpacked, both products held the same packages and
Forge refused to start with the two installed. `verifyDistNegative` breaks the JARs
in F1–F16.
`-Punified.forge=false` leaves Forge out of `dist/` and its contract for work that
does not touch it; never use it for a release.

**NeoForge in the universal server JAR (SC9.4, 2026-12-24).** The JAR must
carry `META-INF/neoforge.mods.toml`, `META-INF/jarjar/metadata.json` over the
same nested libraries and the `@Mod` class `UnifiedServerNeoForge`. That class
may not reference Fabric, Bukkit or Paper, and the shared menu Mixins may name
no loader. Forge's `META-INF/mods.toml` stays forbidden. U11 therefore changed
from "NeoForge descriptor without a validated adapter" to "descriptor missing",
with U11b (entry point missing), U11c (adapter referencing Fabric) and U11d
(jar-in-jar path to a missing entry).

**SA4 negative scenarios (14d–14h, U14–U17, 2026-12-19).** In the Paper
fallback:

- a CraftBukkit class bundled;
- a Minecraft class bundled;
- a core class outside the Shulker engine;
- an API-only Paper class referencing CraftBukkit;
- the engine referencing Bukkit.

In the universal JAR:

- an API-only Paper class referencing Minecraft;
- the library loader referencing CraftBukkit;
- the adapter referencing Fabric;
- the adapter missing.

**License texts (2026-12-23, Q-REL2):** `--same ENTRY=FILE` requires an entry with
exactly a file's bytes; every distributed JAR must carry the texts of
`gradle/licensing/` ([licensing](licensing.md)), and nested libraries their own
(scenarios 24L1–24L3, U1L).

New verifier option: `--confine PREFIX=ALLOWED`, which allows entries under
PREFIX only below ALLOWED. The member-level linkage of the adapter and
engine against the qualified Paper classes is checked by
`:plugins:paper-shulker:test` (`LinkageAuditTest`), not by `verifyDist`.

### 3.2 Weaknesses of the previous guard (found in R1a)

- Development content was found by three package prefixes, only in the
  server JARs; a `devFixtures`, `gametest`, `dnsprobe` or test class in a
  client JAR would have passed.
- No check of entry points, Mixin configurations, Mixin classes, nested-JAR
  references or the set of nested JARs; a development entrypoint (e.g.
  `qol_unified:dev_features`) or Mixin configuration would have passed.
- Duplicate entries were invisible (`ZipFile` keeps one).
- No check for a bundled Kotlin runtime.
- **No CI workflow ran `collectJars` or `verifyDist`**; the guard only ran
  on a local root build.

## 4. Universal artifact contracts (spike)

Applied to the R0.1 spike JARs by `spikes/multiloader/universal/{client,server}/build.gradle.kts`:

| Universal client | Universal server (three-platform candidate) |
| --- | --- |
| `fabric.mod.json`, `META-INF/neoforge.mods.toml`, JarJar metadata required | Same, plus `paper-plugin.yml` with the expected `main` and `loader` |
| Fabric entry class present, NeoForge `@Mod` class present | Fabric entry class present, NeoForge `@Mod` class present, Paper main and loader present |
| Loader-only Mixin configurations declared only by their loader; shared one by both | No `client` Mixins |
| No `paper-plugin.yml` / `plugin.yml`; no `unified/uspike/server/` (dedicated-server code) | No `unified/uspike/client/`; no reference to `net/minecraft/client/` or `com/mojang/blaze3d/` |
| Exactly one nested shared library; JarJar `path` = Fabric `jars` file | Same |
| Provenance: shared, Fabric and NeoForge main outputs + generated descriptors | Same with the Paper adapter |

A separate Paper JAR (fallback of Q-U2) would simply get its own `--jar`
contract; nothing in the verifier assumes three descriptors. Since R4-S1
the production universal server JAR (Fabric + Paper) has its own contract
in §3.1; the spike contract above is development evidence only.

## 5. Negative tests (2026-12-08)

Each scenario copies the directory, breaks one rule and must be rejected
with a specific message; the originals are hashed before and after
(unchanged) and the work directory is deleted (verified by the test).
Numbers follow the R1a brief.

| # | Scenario | Artifact | Rejected with |
| --- | --- | --- | --- |
| 1 | Development fixture class | Client | `development or test content unified/qol/dev/DevFixtures.class (from :client:fabric:devFixtures)` |
| 2 | Benchmark class; test class | Fabric server; client | `… is not produced by the production source sets` |
| 3 | Synthetic development provider registered as entrypoint `qol_unified:dev_features` | Client | `Fabric entrypoint qol_unified:dev_features class unified.qol.dev.DevFixtures is missing` |
| 4 | Unexpected Mixin configuration | Client; universal client | `… is not declared by any descriptor` |
| 5 | Missing referenced Mixin configuration | Client | `missing Mixin configuration unified_optimizations.mixins.json` |
| 6 | Missing declared Mixin class | Client | `qol_unified.mixins.json declares missing Mixin class unified.qol.mixin.BaseSpawnerAccessor` |
| 7 | Unexpected nested JAR (`kotlin-stdlib`); bundled `kotlin/Unit.class` | Client | `unexpected nested JAR …`; `bundles platform or runtime class kotlin/Unit.class` |
| 8 | Duplicate archive entry | Client; universal client | `duplicate entry …` |
| 9 | Unexpected file; second copy of a JAR; missing JAR | `dist/` | `unexpected distribution file notes.txt`; `exactly one unified-client-*.jar`; `exactly one server/unified-server-paper-*.jar` |
| 10 | Missing NeoForge / Fabric / Paper descriptor; Paper descriptor in the client | Universal client and server | `missing required META-INF/neoforge.mods.toml`, `missing required fabric.mod.json`, `missing paper-plugin.yml`, `contains forbidden paper-plugin.yml` |
| 11 | Missing NeoForge, Fabric or Paper entry point | Universal client and server | `missing NeoForge mod class …`, `Fabric entrypoint client class … is missing`, `paper-plugin.yml main class … is missing` |
| 12 | Fabric-only configuration declared by NeoForge; configuration declared twice | Universal client | `… is fabric-only but declared by neoforge`; `neoforge declares unified_uspike.mixins.json twice` |
| 13 | Shared library nested twice; flattened and nested | Client, universal client and server | `shared library … nested twice`; `… is both flattened and nested` |
| 14 | Client class in a server artifact; server class in the client; client Mixins or a client-UI reference in the server; platform API class in Paper; (SA4, 14d–14h) CraftBukkit or Minecraft bundled in Paper, core beyond the Shulker engine, an API-only Paper class referencing CraftBukkit, the engine referencing Bukkit | Fabric server, client, Paper, universal client and server | `contains forbidden …`, `declares client Mixins in a server artifact`, `references net/minecraft/client/*`, `bundles platform or runtime class org/bukkit/Bukkit.class`, `… is outside unified/server/common/shulker/`, `references org/bukkit/craftbukkit/* (isolated …)` |
| 15 | Nested-library reference to a missing entry | Client (`jars`), universal client and server (JarJar `path`) | `fabric.mod.json references missing nested JAR …`, `JarJar metadata references missing nested JAR …` |
| 16 | Wrong Paper main class | Paper | `paper-plugin.yml main class unified.server.paper.Missing is missing` |
| 17 | Obsolete nested Settings mod; the removed reflective platform class (R1) | Client | `unexpected nested JAR META-INF/jars/unified-settings-1.3.0.jar`; `contains forbidden unified/settings/platform/LoaderSettingsPlatform.class` |
| 18 | NeoForge descriptor in a Fabric-only client (R1; only while a distribution has one) | Client | `contains forbidden META-INF/neoforge.mods.toml` |
| 19 | Wrong client mod id (R1) | Client | `mod id qol_unified, expected unified_client` |
| 20 | Missing client entry point (R1) | Client | `Fabric entrypoint client class unified.client.fabric.UnifiedClientFabric is missing` |
| 21 | Foreign class or platform class inside the nested Protocol (R1) | Client; Fabric server | `nested … contains unified/protocol/Injected.class, not produced by its production source sets`; `nested … bundles platform or runtime class net/minecraft/server/MinecraftServer.class` |
| 22 | Stale per-mod JAR left in `dist/` (R1) | `dist/` | `unexpected distribution file unified-qol-26.3.0-alpha.1-SNAPSHOT.jar` |
| 23 | Optimizations Mixin configuration dropped from the descriptor (R1) | Client | `unified_optimizations.mixins.json is not declared by any descriptor` |
| 17c | Kotlin-compiled class in the client (R2.3) | Client | `KotlinLeak.class references kotlin/*` |
| 17d | Kotlin module file in the client (R2.3) | Client | `contains forbidden META-INF/unified_client.kotlin_module` |
| 17e | Fabric Language Kotlin required again (R2.4) | Client | `fabric.mod.json depends forbidden mod fabric-language-kotlin` |
| 17f | Fabric Language Kotlin declared incompatible (R2.4) | Client | `fabric.mod.json breaks forbidden mod fabric-language-kotlin` |
| 20b | Mod Menu bundled in the client (FR1.1) | Client | `contains forbidden com/terraformersmc/modmenu/api/ModMenuApi.class` |
| 20c | Mod Menu declared as a dependency (FR1.1) | Client | `fabric.mod.json depends forbidden mod modmenu` |
| 20d | Missing Mod Menu entry point class (FR1.1) | Client | `missing required unified/client/fabric/UnifiedModMenu.class` |
| 20e | REI bundled in the client (RV3) | Client | `contains forbidden me/shedaniel/rei/api/client/plugins/REIClientPlugin.class` |
| 20f | JEI declared as a dependency (RV3) | Client | `fabric.mod.json depends forbidden mod jei` |
| 20g | Missing JEI adapter (RV3) | Client | `missing required unified/qol/viewer/UnifiedJeiPlugin.class` |
| 24a | Suspended Inventory Sort class in the client (SA3.3) | Client | `contains forbidden unified/qol/feature/inventorysort/InventorySort.class` (or the development-content rule) |
| 24b | A production class registering Inventory Sort (SA3.3) | Client | `references unified/qol/feature/inventorysort/` |
| 24c | Inventory Sort translations in the client (SA3.3) | Client | `contains forbidden text qol_unified.feature.inventory_sort.` |
| 24d | An Inventory Sort Mixin declared in the client (SA3.3) | Client | `contains forbidden text inventorysort` |

Totals (R1): `dist` 29 scenarios (R1a: 20; every R1a rule kept, moved from
the QoL and Optimizations JARs to the client JAR), universal client 13,
universal server 9; all rejected as expected. R2.3: `dist` 31 (17c, 17d). R2.4: `dist` 33 (17e, 17f).
FR1.1: `dist` 36 (20b, 20c, 20d). SA3.3: 24a–24d; `verifyDistNegative`
then runs 53 scenarios on 26.3 and 51 on 26.4 in total.

## 6. Deterministic packaging

| Property | Universal spike (R0.1 assembly) | Current production JARs |
| --- | --- | --- |
| Entry order | `isReproducibleFileOrder = true` | Loom and Paper JARs: fixed order (same SHA-256 after re-running `jar`) |
| Timestamps | `isPreserveFileTimestamps = false` | Constant 1980 dates in every JAR |
| Duplicates | `DuplicatesStrategy.FAIL` | Gradle fails on a duplicate without a strategy; Paper sets `FAIL`; the guard re-checks |
| Resource merging | None: each descriptor and configuration has one owner | None |
| Shared library | Nested once, referenced by both loaders | Loom `include` (Fabric), unpacked into Paper |
| Manifest | Written once by the assembly | Loom writes tool versions (Gradle, Loom, Mixin, Loader): a tool update changes the SHA-256 by design |
| SHA-256 | Identical over repeated `--rerun-tasks` builds and between desktop and CI (R0.1) | Recorded by `dist.yml`; identical after re-running every `jar` task and between desktop and CI |
| Client (R1) | — | Options set explicitly in `client/fabric/build.gradle.kts` (and `client/neoforge`); `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` `52ff09d2697661d4be79201a79b7d60f4986b635a256d300df1bc650003a77e2`, identical after `--rerun-tasks`; the two server JARs keep the SHA-256 values below |

Verified 2026-12-08: spike client `0016411b02d0ca537ae6f3004702add354f0b2a76b3d555f8bce36c2312b53eb`
and server `166cc6c6d5f3f0cbbe41f44f3d1b7d8415d4fdf5af2e1fcbdee7fb983a1686d3`,
unchanged since R0.1 after the R1a changes and a `--rerun-tasks` rebuild.
Production JARs before and after re-running their `jar` tasks:

| File | SHA-256 |
| --- | --- |
| `unified-qol-26.3.0-alpha.1-SNAPSHOT.jar` | `c93e217715c6108b53fdea166cab2a020937c5dbf6c32b903f3068aa1711f49d` |
| `unified-optimizations-26.3.0-alpha.1-SNAPSHOT.jar` | `da8815b6645b29059e7c6d5fc5ed11581f2507014304261676fa91a274033cdf` |
| `unified-settings-1.3.0.jar` | `c7877be90d44f4afe2b7f193277d37fd9cee0b8d780b6213bac69f2e21bbd4a0` |
| `server/unified-server-fabric-26.3.0-alpha.1-SNAPSHOT.jar` | `f011745d9616ebc7553b5ab63dbddf7e037c4efef3a2e9606edc4adf9135418d` |
| `server/unified-server-paper-26.3.0-alpha.1-SNAPSHOT.jar` | `1ca015d35e140005f534480c78b25bd3508aa5c747cc734537d9c685c369de9a` |

The first `dist.yml` run (commit `0b0628e`, Temurin 25 on Ubuntu 24.04)
produced the same five SHA-256 values as the desktop build, so the current
production JARs, Kotlin and Java compilation included, are reproducible
across these two machines (**Verified**). Not guaranteed for other JDK
builds or tool versions (Loom writes its versions into the manifest).
**R1:** the client assembly sets the R0.1 options explicitly, and the
`dist.yml` workflow records its SHA-256; the R1a per-mod client JARs above
are superseded.

## 7. Kotlin transition (R2, completed in R2.4)

Allowed now: classes compiled from Kotlin sources in `main` (they come from
the main output), `META-INF/*.kotlin_module`, the
`fabric-language-kotlin` dependency in `fabric.mod.json`. Rejected now: any
`kotlin/` or `kotlinx/` class and any nested JAR not in the contract (so a
bundled `kotlin-stdlib`). Kotlin versions and plugins are unchanged.

**Added in R2** (consolidation discovery §8.4): no `META-INF/*.kotlin_module`;
no class whose constant pool contains `Lkotlin/Metadata;`; no
`fabric-language-kotlin` or `kotlinforforge` dependency in a descriptor.

**Implemented in R2.3 (2026-12-09)** for the client JAR: `--forbid
META-INF/unified_client.kotlin_module` and `--forbid-reference` `kotlin/`
and `kotlinx/` (which covers `Lkotlin/Metadata;`); negative scenarios 17c
and 17d.

**Implemented in R2.4 (2026-12-09):** `--forbid-dependency MODID` (new,
per JAR): no descriptor may declare any relationship to that mod
(`fabric.mod.json` `depends`, `recommends`, `suggests`, `breaks`,
`conflicts`; a NeoForge `[[dependencies.*]]` entry). The client contract
forbids `fabric-language-kotlin` and `kotlinforforge`, so Unified neither
requires nor rejects them; negative scenarios 17e and 17f. Every R2 rule of
this section is now enforced. Limits: the reference check is the byte
search of §9 (it sees constant-pool names such as `kotlin/Unit` or
`Lkotlin/Metadata;`, not a class loaded by a computed name). Since the
universal client (2026-12-24) `verifyDist` checks the NeoForge descriptor too.

## 8. For R3 (build profiles), not implemented

The verifier already takes the source sets as input, so R3 adds contracts,
not mechanisms: production `--from` stays `main` only, and the `preview` and
`dev` outputs become `--forbid-from`; a preview contract adds `preview`.
Still to add then: preview artifact naming (`-preview` classifier,
`+preview` version), the generated `BuildProfile` value, profile-specific
resources (`unified_preview` assets), native binaries (expected OS set and
hashes from a manifest), development-only diagnostics, and per-profile
Mixin configurations and entry points.

## 9. Limitations

- Static: archive validity proves neither Mixin application nor loader
  behaviour; the runtime verifier and packaged runs remain the evidence.
- Nested JARs are checked by name, uniqueness and references; since R1 the
  nested Protocol's files are also checked against `:libs:protocol` main
  (`--nested-from`), apart from its manifest and Loom's generated
  `fabric.mod.json`.
- The class-reference check (`--forbid-reference`) is a byte search of each
  class file for a name prefix such as `net/minecraft/client/`. It finds
  constant-pool references and also matching bytes in string constants, so
  it can report false positives (a log message containing the text), and it
  cannot see a class loaded by a name built at run time (reflection,
  `Class.forName` with a computed string). It never parses bytecode, so it
  proves no absence of client behaviour, only of direct references.
- Since 2026-12-24 the client in `dist/` is one JAR for Fabric and NeoForge
  and the universal client rules apply to it. No server artifact has NeoForge
  metadata.
- Since RV4 (2026-12-29) the viewer adapters are `unified/qol/viewer/` in every
  client JAR: `UnifiedJeiPlugin` and `UnifiedReiPlugin` where the viewer has the
  needed API, `UnifiedEmiPlugin` on 1.21 and 1.21.1 only, and
  `UnifiedReiNeoForge` in the NeoForge JAR. Forge carries only the JEI adapter,
  on 1.21.1. No JAR contains a viewer class or declares a viewer.
- `verifyDist` compares a JAR with the build folder, not with the sources. On
  2026-12-29 an old folder still held the classes of a moved package, and they
  entered a local JAR unnoticed; `CompiledBoundariesTest` found them. Hosted CI
  builds from nothing. Release artifacts must come from a new checkout.
  Since the same day `verifyDist` refuses a nested class that its outer class
  no longer names (scenario 14i): three had stayed in a local 1.21.9 build and
  made its client JARs differ from the hosted ones. A leftover top-level class
  is still not detected.
- A passing contract is no stability claim. The NeoForge JAR for 1.21.2 is
  built and tested against NeoForge **21.2.1-beta**, because upstream has only
  betas for that release. It is distributed as **beta** [Approved 2026-12-29].
  The same holds since 2026-12-30 (Q-BETA) for 1.21.6, 1.21.7, 1.21.9, 26.1,
  26.1.1, 26.4 and 26.4.1. The NeoForge descriptor's description says so and
  names the build whenever the pinned version ends in `-beta`.
- The universal server stays **unverified on dedicated servers**
  (Minecraft EULA, Q-U4); the guard is static evidence only.
