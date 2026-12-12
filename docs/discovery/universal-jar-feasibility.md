# Discovery R0.1: universal client and server JARs

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Discovery of 2026-12-08 (brief "R0.1: Universal JAR Discovery &
Feasibility"), started at `358e4fc` (= `origin/main`, clean). It builds on
the [MDA-R0 consolidation discovery](unified-consolidation-java-rust.md),
which it extends and does not replace. **Discovery and an isolated spike
only**: no production module, mod id, `dist/` entry, version, tag or
release changed; no world was opened; no dedicated server was started.

Evidence labels: **Verified** (run or checked first-hand here, 2026-12-08),
**Inferred** (reasoned from verified facts, not run), **Proposed**,
**Blocked**, **Failed**, **Not run**, **Unverified** (stated by a source or
assumed, not checked).

Spike: [`spikes/multiloader/universal/`](../../spikes/multiloader/universal/README.md).
Versions used (the pins of the existing spike and of `tests/server-runtime`):
Minecraft 26.3, Java 25.0.5.1, Fabric Loom 1.19.4, Fabric Loader 0.20.1,
Fabric API 0.166.2+26.3, ModDevGradle 2.0.149, NeoForge 26.3.0.119
(FML 12.0.17), Mixin 0.17.5+mixin.0.8.7 (the copy both loaders ship),
`paper-api` 26.3.build.273-stable.

## Contents

1. [Objective](#1-objective)
2. [Existing universal JAR approaches](#2-existing-universal-jar-approaches)
3. [Client archive design](#3-client-archive-design)
4. [Server archive design](#4-server-archive-design)
5. [Classloading and module findings](#5-classloading-and-module-findings)
6. [Metadata compatibility](#6-metadata-compatibility)
7. [Mixin compatibility](#7-mixin-compatibility)
8. [Build strategy comparison](#8-build-strategy-comparison)
9. [Packaged client runtime results](#9-packaged-client-runtime-results)
10. [Server runtime results and blockers](#10-server-runtime-results-and-blockers)
11. [Artifact SHA-256 evidence](#11-artifact-sha-256-evidence)
12. [Dependency isolation](#12-dependency-isolation)
13. [Performance and artifact size](#13-performance-and-artifact-size)
14. [Native architecture implications](#14-native-architecture-implications)
15. [Build-profile implications](#15-build-profile-implications)
16. [CI strategy](#16-ci-strategy)
17. [Remaining risks and failure scenarios](#17-remaining-risks-and-failure-scenarios)
18. [Recommended final artifact layout](#18-recommended-final-artifact-layout)
19. [Required changes to R1a, R1 and R4](#19-required-changes-to-r1a-r1-and-r4)
20. [Product Owner decisions](#20-product-owner-decisions)
21. [R1a follow-up](#21-r1a-follow-up-2026-12-08)
24. [R4-S0 dedicated-server revisit](#24-r4-s0-dedicated-server-revisit-2026-12-12)

## 1. Objective

MDA-R0 proposed five platform-specific artifacts (client for Fabric and
NeoForge; server for Fabric, NeoForge and Paper). The PO asked whether two
are enough:

```text
dist/
  unified-client-<version>.jar   Fabric + NeoForge
  unified-server-<version>.jar   Fabric + NeoForge + Paper
```

The same physical JAR must carry every platform's adapter and the shared
code, and each platform must run only its own entry point. Platform-specific
artifacts stay an acceptable fallback, evaluated per artifact.

**Summary of results.**

| Question | Result |
| --- | --- |
| One client JAR, same SHA-256, packaged Fabric 26.3 and packaged NeoForge 26.3 | **Verified** (§9): right loader, right entry point, shared code, other adapter never initialized, all Mixins applied (verifier PASS), config written and read, title screen, clean shutdown; NeoForge without Fabric API, Fabric without NeoForge |
| Client + server universal JARs in one client install (integrated environment) | **Verified** on both loaders at mod-init and title-screen level: one shared-library copy, each JAR's own adapter only, Paper adapter never initialized (§10.2). Integrated server itself **Not run** (no world opened) |
| One server JAR on Fabric, NeoForge and Paper dedicated servers | **Blocked** (EULA not accepted anywhere, §10.1); universal server compatibility is therefore **unverified**. Static checks pass (§4, §11) |
| Cost of universality | +3.3 KiB per JAR in the spike, startup within noise (§13) |

## 2. Existing universal JAR approaches

Sources read on 2026-12-08 (directly; no release dates could be confirmed
for the tools).

| Approach | How the universal JAR is made | Metadata | Mixins | Nested JARs | Fit for Unified |
| --- | --- | --- | --- | --- | --- |
| [Modstitch Toolkit](https://github.com/isXander/modstitch-toolkit) `modstitch-multiloader` 0.1.11 | One Gradle project applies Fabric Loom **and NeoGradle** (`userdev`), source sets `main`/`fabric`/`neoforge`; a `universalJar` task packs all three | Edits `fabric.mod.json`, generates JarJar `metadata.json` (README says `META-INF/embeddedJars`) | Not described | Own JiJ logic for both loaders, no duplicate copy; forbids Loom `include` and NeoGradle `jarJar` | Uses NeoGradle, not our ModDevGradle; "no releases" on the repository; no `fabric-loom-remap`, no split environment source sets. Examples target 26.1.2 (**Unverified** for 26.3) |
| [Modstitch](https://github.com/isXander/modstitch) 0.6.0-unstable | Per-loader build abstraction over Loom and ModDevGradle (with Stonecutter) | Mixin registration in manifests | Automatic registration | Experimental `shadow` module | Not a universal-JAR tool |
| [Graft / Cloche "universal jars"](https://docs.zigythebird.com/graft/features/universal-jars/) | Merges **already built** per-target JARs with ShadowJar | Merges `fabric.mod.json` (mixins, `jars`, entrypoints), `neoforge.mods.toml` (`[[mixins]]`, ATs, version ranges), JarJar metadata, `META-INF/services` | Merges compatible configs into one and **generates a Mixin plugin** that selects per target; custom-plugin configs left alone; `validateMergedClasses` | Moves `META-INF/jarjar/*.jar` to `META-INF/jars/` and rewrites the JarJar `path`, so **both loaders read one copy** | Requires the Cloche build model; examples target 26.1–26.3 (**Unverified**). The shared-path idea is adopted here |
| [Sinytra Connector](https://github.com/Sinytra/Connector) + Forgified Fabric API | Runtime layer: runs Fabric mods on NeoForge | n/a | n/a | n/a | A player-side dependency; rejected (not a packaging approach; supports 26.1/26.2 per README) |
| Paper plugin metadata ([docs](https://docs.papermc.io/paper/dev/getting-started/paper-plugins)) | `paper-plugin.yml` (and optionally `plugin.yml`) in the same JAR | Says nothing about mod descriptors | n/a | Isolated plugin class loaders; libraries through a `PluginLoader` | Basis of the Paper adapter (§4) |

No source states whether NeoForge warns about `fabric.mod.json`, whether
Fabric warns about `META-INF/neoforge.mods.toml`, or whether Paper ignores
mod descriptors; §6 checks the first two first-hand.

**Conclusion.** Both tools confirm the approach is used in practice, and
Graft's single shared nested copy is the key trick. Neither is adopted: the
same result needs about 60 lines of plain Gradle per assembly (§8) on top of
the Loom and ModDevGradle setup we already validated.

## 3. Client archive design

Verified archive (`unified-uspike-client-0.0.0-r01.jar`, 26,954 bytes):

```text
fabric.mod.json                          id unified_uspike, environment "client",
                                         client entrypoint, mixins [shared, fabric], jars [shared lib],
                                         depends fabricloader, minecraft, java, fabric-api
META-INF/neoforge.mods.toml              modId unified_uspike, [[mixins]] shared + neoforge,
                                         requires neoforge + minecraft (CLIENT side) only
META-INF/jarjar/metadata.json            one entry, path = META-INF/jars/uspike-shared-0.0.0-r01.jar
META-INF/jars/uspike-shared-0.0.0-r01.jar   the ONE nested copy (has its own fabric.mod.json)
unified/uspike/client/**                 shared client classes (compiled against vanilla only)
unified/uspike/client/mixin/**           2 shared Mixins (Screen#init(II) head, TitleScreen#init tail)
unified/uspike/client/fabric/**          Fabric adapter + 1 Fabric-only Mixin
unified/uspike/client/neoforge/**        NeoForge adapter (@Mod dist=CLIENT) + 1 NeoForge-only Mixin
unified_uspike.mixins.json               shared config  (listed in BOTH descriptors)
unified_uspike.fabric.mixins.json        listed only in fabric.mod.json
unified_uspike.neoforge.mixins.json      listed only in neoforge.mods.toml
```

How each concern was handled:

| Concern | Finding |
| --- | --- |
| Entry point discovery | Fabric reads only `entrypoints.client`; NeoForge scans annotations with ASM and constructs only `@Mod` classes. Each adapter's static initializer sets a system property: only the own loader's ever ran (**Verified**, `adapters.initialized`) |
| Mod identity | One mod id in both descriptors; same version; no conflict (**Verified**) |
| Dependencies | Each descriptor declares only its own platform; Fabric API appears only in `fabric.mod.json` (**Verified**: NeoForge ran with no Fabric API; Fabric without Fabric API stops at the loader's dependency check, §17) |
| Class verification of the inactive adapter | Its classes reference absent APIs (`net.fabricmc.*` on NeoForge, `net.neoforged.*` on Fabric) but are never loaded, so never linked or verified (**Verified**: no `NoClassDefFoundError`/`LinkageError` in either log). NeoForge's ASM scan reads them without loading (**Verified**) |
| ServiceLoader | No `META-INF/services` in the spike. A service file is read by any loader that iterates the service: a production JAR must not register a platform class as a service (**Inferred**; check in R1a, §15) |
| Resources | Shared configs and assets live once at the root; descriptors and loader-only Mixin configs are inert for the other loader (**Verified** for descriptors and Mixin configs; assets not in the spike) |
| Package ownership | Each adapter owns its own package (`…client.fabric`, `…client.neoforge`); shared code never imports a loader (compile error by construction, §8) |

## 4. Server archive design

Built and checked statically (`unified-uspike-server-0.0.0-r01.jar`, 26,116
bytes):

```text
fabric.mod.json                  id unified_userver, environment "*", main entrypoint, mixins, jars, fabric-api
META-INF/neoforge.mods.toml      modId unified_userver, [[mixins]], BOTH sides
paper-plugin.yml                 main + loader (PluginLoader), api-version 26.3, load POSTWORLD
META-INF/jarjar/metadata.json    path = META-INF/jars/uspike-shared-0.0.0-r01.jar
META-INF/jars/uspike-shared-…    the ONE nested copy
unified/uspike/server/ServerCore             platform-neutral core: no Minecraft, loader or Paper class
unified/uspike/server/mixin/**               1 harmless Mixin (MinecraftServer#stopServer head) + plugin
unified/uspike/server/fabric/**              ModInitializer + ServerLifecycleEvents
unified/uspike/server/neoforge/**            @Mod (both dists) + ServerStarted/Stopping/Stopped events
unified/uspike/server/paper/**               JavaPlugin + PluginLoader
unified_userver.mixins.json                  listed in fabric.mod.json and neoforge.mods.toml only
```

- **Shared read-only operation.** `ServerCore.describe(platform, version,
  levels, maxPlayers)` is called by every adapter at start and when its
  server has started; it reads nothing from the world.
- **No client code.** `server-common` is compiled against Loom's
  server-only Minecraft JAR, so a client class is a compile error;
  `check-archives.sh` also greps the server JAR for `net/minecraft/client`
  and `com/mojang/blaze3d` (none, **Verified**).
- **No `plugin.yml`.** FML flags a JAR as a Bukkit plugin by `plugin.yml`
  (MDA-R0 static check); `paper-plugin.yml` is not flagged. **Verified**:
  NeoForge loaded the server JAR as a mod with no warning (§10.2).
- **Paper and nested JARs.** Paper does not read `META-INF/jars`. The
  `PluginLoader` extracts the one nested library into the plugin's data
  folder (`plugins/<name>/libraries/`) and adds it with `JarLibrary`
  (compiles against `paper-api` 26.3; **Not run**). The alternative,
  flattening the library into the server JAR, would put two copies of
  `unified.protocol.*` on Fabric/NeoForge class paths next to the client
  (MDA-R0 §5.2), so extraction is the price of one Paper-capable JAR.
- **Paper and foreign classes.** Paper loads the `main` class and the
  `loader` class; it does not need the Mixin, Fabric or NeoForge classes
  (**Inferred**). Whether Paper's plugin remapping or class scanning reads
  every class of the JAR is **Unverified** (risk U4, §17).

## 5. Classloading and module findings

All **Verified** from the reports (`describe()` of a class from each part):

| Part | Fabric 26.3 | NeoForge 26.3 |
| --- | --- | --- |
| Client shared + adapter classes | Knot, unnamed module | Module `unified_uspike`, child layer, `TRANSFORMER` loader |
| Server core + adapter classes | Knot, unnamed module | Module `unified_userver`, child layer, `TRANSFORMER` loader |
| Nested shared library | Knot, unnamed module, extracted as `uspike_shared-0.0.0-r01-<hash>.jar` | Unnamed module in the `FML Plugins` loader, extracted to `.cache/jij/<sha256 of the nested JAR>/` |
| Same library seen by client and server JAR | One class identity (`SharedCopy` users `client,server`) | One class identity (users `client,server`) |

Findings:

1. **Inactive adapters are never resolved.** Neither loader loaded a class
   of the other loader's adapter, and no `ClassNotFoundException`,
   `NoClassDefFoundError` or `LinkageError` appeared. Nothing catches
   exceptions to hide this: each adapter is reached only through its own
   loader's entry declaration.
2. **No run-time platform detection.** The platform is chosen once, by the
   loader calling its own entry point; shared code talks to a
   `ClientPlatform` interface. Hot paths never ask "which loader?".
3. **NeoForge module readability.** The mod module reads the nested library
   (unnamed module in a parent loader) without any `Automatic-Module-Name`
   or `FMLModType` manifest entry. A nested library without
   `FMLModType` is placed in the plugin layer, so it **must not reference
   Minecraft classes** (true of `libs/protocol`; **Inferred** for other
   libraries). `libs/settings` is a different case (it is a mod, MDA1c).
4. **Split packages.** Each JAR owns distinct packages; the library is
   nested, never flattened, so no package exists twice in one layer.
5. **Two universal JARs in one NeoForge instance** became two modules
   (`unified_uspike`, `unified_userver`) that both read one library
   instance. The same is expected for the real client and server
   (**Inferred**).

## 6. Metadata compatibility

| Loader reading the universal JAR | Foreign metadata | Result |
| --- | --- | --- |
| Fabric Loader 0.20.1 | `META-INF/neoforge.mods.toml`, `META-INF/jarjar/metadata.json` (client); also `paper-plugin.yml` (server) | Ignored; no log line mentions them (**Verified**) |
| NeoForge / FML 12.0.17 | `fabric.mod.json` (client and server); `paper-plugin.yml` (server) | Ignored; the JAR is a `javafml` mod; no warning in `latest.log` or `debug.log` (**Verified**). FML's incompatible-file detection runs only for files no reader claims (**Inferred**, MDA-R0) |
| Paper 26.3 | `fabric.mod.json`, `META-INF/neoforge.mods.toml` | **Not run** (EULA); docs silent; expected to be ignored (**Inferred**) |
| Nested library | Has `fabric.mod.json` (Fabric needs one to nest a JAR) and no `FMLModType` | Fabric: library mod `uspike_shared`. NeoForge: accepted as a plain library (**Verified**). The open question from the spike design is answered: no manifest entry needed |

## 7. Mixin compatibility

| Option | What it means | Result |
| --- | --- | --- |
| A. One shared configuration | Same config listed by both descriptors | **Verified** for loader-neutral Mixins: both loaders applied the shared config (`unified_uspike.mixins.json`, `unified_userver.mixins.json`) |
| B. Separate Fabric and NeoForge configurations only | Every Mixin duplicated per loader | Works by construction but duplicates the shared Mixins; no advantage |
| C. Shared + platform-specific configurations | Shared config in both descriptors; a loader-only config listed only by its loader | **Verified, recommended.** Fabric loaded `client.mixin` + `client.fabric.mixin`; NeoForge loaded `client.mixin` + `client.neoforge.mixin`; `foreign_configs_loaded=<none>` on both |

Verifier: the MDA1b method ported to Java (`MixinCheck` + a config plugin).
It force-loads every accepted target, requires every declared Mixin of the
expected configs to be applied with at least one call site per injector,
and fails if a foreign config package was loaded. Verdicts: Fabric PASS
(3/3 applied, 1 call site each), NeoForge PASS (3/3), server Mixin PASS on
both (1/1, coexistence runs). Duplicate registration: none (each config
loaded once per loader). Paper never sees a Mixin config: only
`fabric.mod.json` and `neoforge.mods.toml` name them (**Inferred** for
Paper, not run).

Not claimed: the production Mixins (QoL, Optimizations, Settings, Server)
were not part of this spike; their validation on NeoForge remains R4 work.
Graft's approach (one merged config plus a generated selecting plugin) is
not needed when the descriptors already select the configs.

## 8. Build strategy comparison

| Strategy | Description | Assessment |
| --- | --- | --- |
| A. Direct universal compilation | One source set compiled with both loaders on the class path | **Rejected.** Shared code could import a loader without a compile error; Loom and ModDevGradle would have to share one project (what Modstitch does, with NeoGradle); Minecraft would be on the class path twice (Loom's and NeoForge's patched copy) |
| B. Compile separately, merge | Shared code against vanilla (Loom, minecraft-only), each adapter against its platform, then a plain `Jar` task assembles one archive | **Recommended; Verified.** Each part only sees its own APIs (a mistake is a compile error); assembly is ~60 lines per artifact; `DuplicatesStrategy.FAIL`, fixed timestamps and order make it deterministic (SHA-256 identical across rebuilds, §11); the per-loader JARs come from the same task shape |
| C. Existing tooling | Modstitch Toolkit or Graft | **Not adopted.** Modstitch Toolkit needs NeoGradle and has no releases; Graft needs the Cloche build model. Both add a build dependency to save very little (AGENTS.md: no dependency without approval) |

Strategy B costs: one Gradle project per part (`client-common`,
`client-fabric`, `client-neoforge`, `client`; four server projects + Paper).
IDE: each project imports normally (Loom and ModDevGradle projects as
today). Adapters use the shared classes `compileOnly`, so a dev-run of an
adapter needs the shared output on its run class path (the existing spike
pattern). Mixin processing: none needed (unobfuscated 26.3, no refmaps).
Minecraft updates: same as the per-loader layout (each adapter tracks its
own platform).

## 9. Packaged client runtime results

Exact same file in both installs (`run.sh` prints the SHA-256 before the
copy and re-checks it inside `mods/`):
`0016411b02d0ca537ae6f3004702add354f0b2a76b3d555f8bce36c2312b53eb`.
Installs are the MDA1b packaged ones (`spikes/multiloader/packaged/run/`,
real installers, the standard offline launcher; not a development run).

| Check | Fabric 26.3 (+ Fabric API only) | NeoForge 26.3 (nothing else) |
| --- | --- | --- |
| Loader discovers the mod | `Loading 51 mods: unified_uspike 0.0.0-r01 \-- uspike_shared` | `unified_uspike (jar(mods/unified-uspike-client-0.0.0-r01.jar))`, `> uspike-shared-0.0.0-r01.jar` |
| Entry point | `UniversalClientFabric` (client entrypoint), Render thread | `UniversalClientNeoForge` (`@Mod` dist CLIENT), modloading worker |
| Shared code ran | `client-init`, config, reports | same |
| Other adapter initialized | No (`adapters.initialized=fabric`) | No (`adapters.initialized=neoforge`) |
| Mixins | PASS, 3 applied, loader-only Mixin called (`mixin.platform_calls=fabric`) | PASS, 3 applied (`platform_calls=neoforge`) |
| Config | `config/unified_uspike.properties` created, `label=default` read | same |
| Title screen | Reached (`TitleScreen` init, 5,902 ms after JVM start) | Reached (5,591 ms) |
| Shutdown | `client-stopping`, `shutdown=clean`, no crash report | same |
| Unrelated dependency | `loaded.neoforge=false`, `kotlin.present=false` | `loaded.fabric-api=false`, `kotlin.present=false` |
| Log | Only offline noise (auth 401, narrator `libflite`) | Only Wayland window-position warning |

**Acceptance criterion of §21 of the brief: met (Verified).** Repeated
three more times per loader (§13): all PASS, all clean.

## 10. Server runtime results and blockers

### 10.1 Dedicated servers: Blocked

> **Superseded for Fabric and Paper by [§24](#24-r4-s0-dedicated-server-revisit-2026-12-12)
> (R4-S0, 2026-12-12):** both ran the same JAR bytes on dedicated servers
> in the PO's fixtures. NeoForge stays BLOCKED (no `neoforge-26.3`
> fixture). The text below records the R0.1 state.

`find ~/Projetos/Unified -name eula.txt` returns nothing: no isolated
server directory has an accepted EULA, and this milestone never writes one.
Fabric, NeoForge and Paper dedicated runs are **Blocked**; universal server
compatibility is **unverified**. Nothing here claims dedicated-server
compatibility.

Reproduction (all directories under `spikes/multiloader/packaged/run/`,
ignored by Git; never the PO's own server). After the PO accepts the EULA
by editing `eula.txt` in each directory after the first start:

```bash
cd ~/Projetos/Unified
./gradlew -p spikes/multiloader :universal:server:universalJar
J=spikes/multiloader/universal/server/build/libs/unified-uspike-server-0.0.0-r01.jar
sha256sum "$J"     # record before each platform
R=spikes/multiloader/packaged/run; D=$R/downloads

# Fabric dedicated
java -jar $D/fabric-installer-1.1.2.jar server -mcversion 26.3 -loader 0.20.1 \
  -dir $R/server-fabric -downloadMinecraft
mkdir -p $R/server-fabric/mods && cp "$J" $D/fabric-api-0.166.2+26.3.jar $R/server-fabric/mods/
(cd $R/server-fabric && java -jar fabric-server-launch.jar nogui)   # stop with "stop"

# NeoForge dedicated
java -jar $D/neoforge-26.3.0.119-installer.jar --install-server $R/server-neoforge
mkdir -p $R/server-neoforge/mods && cp "$J" $R/server-neoforge/mods/
(cd $R/server-neoforge && ./run.sh nogui)

# Paper dedicated (pinned build of tests/server-runtime)
mkdir -p $R/server-paper/plugins && cp "$J" $R/server-paper/plugins/
curl -fLo $R/server-paper/paper-26.3-273.jar \
  https://fill-data.papermc.io/v1/objects/2279e4e07120679c8847eee24565b37494b8189b7fd9f33767a3757f2f041364/paper-26.3-273.jar
echo "2279e4e07120679c8847eee24565b37494b8189b7fd9f33767a3757f2f041364  $R/server-paper/paper-26.3-273.jar" | sha256sum -c
(cd $R/server-paper && java -jar paper-26.3-273.jar nogui)
```

Expected evidence: `unified_userver-report.txt` in the server directory
(Fabric/NeoForge) or `plugins/UnifiedUServerSpike/` (Paper) with
`platform`, `adapter`, `environment=server`, `describe.server`,
`adapters.initialized` (own platform only), `mixin.verify.verdict=PASS`
(not on Paper), `mixin.behavior.stop_server_calls=1`, `shutdown=clean`.
Each start creates a world in its own spike directory (a vanilla world;
nothing of the spike is saved in it).

### 10.2 Server JAR in a client install (integrated environment)

Runs with both universal JARs in the packaged client installs (scenario
`both`; server JAR `166cc6c6…`, client JAR `0016411b…`). This is
**not** dedicated-server validation, and no world was opened, so the
integrated server never started: `serverStarted`/`serverStopping` and the
stop Mixin's behaviour were **Not run**.

| Check | Fabric | NeoForge |
| --- | --- | --- |
| Server JAR discovered as a mod | Yes | Yes (no Bukkit warning) |
| Server adapter | `UniversalServerFabric` (main entrypoint), `environment=client` | `UniversalServerNeoForge`, `environment=client` |
| Paper adapter initialized | No (`adapters.initialized=fabric`) | No (`neoforge`) |
| Server Mixin | Applied, 1 call site, PASS | Applied, PASS |
| Shared library | One copy: client and server report the same identity, users `client,server` | Same |
| Client unaffected | Verifier PASS, clean shutdown | Same |

Q-MDA20 / Q-R7 (NeoForge payload ownership when client and server
companions both register the protocol's payloads) is **not** addressed: the
spike registers no payloads. Packaging both in universal JARs neither
creates nor solves that issue; it stays a separate decision.

## 11. Artifact SHA-256 evidence

| Artifact | Bytes | SHA-256 | Where it was tested |
| --- | --- | --- | --- |
| `unified-uspike-client-0.0.0-r01.jar` | 26,954 | `0016411b02d0ca537ae6f3004702add354f0b2a76b3d555f8bce36c2312b53eb` | Fabric and NeoForge packaged, scenarios `client` (×4 each) and `both` (×2 each) |
| `unified-uspike-server-0.0.0-r01.jar` (first build) | 25,632 | `d2196a4c11b4693f1e1d7d24b206186de887c5665636415dad5dca5769e6bb65` | `both`, Fabric and NeoForge |
| `unified-uspike-server-0.0.0-r01.jar` (final, adds `adapters.initialized`) | 26,116 | `166cc6c6d5f3f0cbbe41f44f3d1b7d8415d4fdf5af2e1fcbdee7fb983a1686d3` | `both`, Fabric and NeoForge |
| nested `uspike-shared-0.0.0-r01.jar` | — | `5cda262644f279a9e45419fa62eec607b5e9b84b8ed57796cadb28e5f15cb169` | NeoForge's JiJ cache directory carries this name |

Reproducibility: rebuilding with `--rerun-tasks` gives the same SHA-256
(client: 5 builds; server: 2 builds of the first version, 3 of the final).
The `spike-multiloader` CI run for `5ed44b6` (Temurin 25, Ubuntu 24.04)
produced the same two SHA-256 values as this machine, and its rebuild
matched as well, so the archives are reproducible across machines for
this JDK major (**Verified**). A different JDK release could still change `javac` output, so CI
compares within one run (§16).

## 12. Dependency isolation

`check-archives.sh` (**Verified**): no duplicate entry; no class under
`net/minecraft`, `com/mojang`, `net/fabricmc`, `net/neoforged`,
`org/bukkit`, `io/papermc`, `org/spongepowered` or `kotlin` in either JAR;
the shared library nested exactly once and referenced by both
`fabric.mod.json` and the JarJar metadata. Fabric API is a dependency in
`fabric.mod.json` only; `paper-api` is `compileOnly`; adapters are compiled
against loader APIs but only their own classes are copied.

For production, the same rule covers:

| Library | Packaging |
| --- | --- |
| `libs/protocol` | Nested once at `META-INF/jars/`, both descriptors point to it (as `uspike-shared`); Paper extracts it (server JAR) |
| Settings | Becomes internal client code in R1 (MDA-R0 §7), so flattened in the client JAR; not in the server JAR |
| Native bridge / Rust libraries | Shared Java code + resources; never per-loader copies (§14) |
| Kotlin runtime | Absent once R2 is done; the spike already proves the universal JAR needs none |

## 13. Performance and artifact size

Spike measurements (one machine, warm Gradle daemon and configuration
cache, game on the secondary screen; not production numbers):

| Artifact | Bytes | Classes |
| --- | --- | --- |
| Universal client | 26,954 | 9 |
| Fabric-only client (same content split) | 23,132 | 7 |
| NeoForge-only client | 23,664 | 7 |
| Universal server | 26,116 | 7 |

The universal client is the sum of the loader-only extras (one adapter, one
Mixin, one config, one descriptor each), ~3.3 KiB; in a production-size JAR
that is noise. JiJ metadata is shared, not duplicated.

Startup, three runs per variant (milliseconds from JVM start to
`TitleScreen#init`; `client.init_micros` = shared init):

| Loader | Variant | Title screen (ms) | Init (µs) |
| --- | --- | --- | --- |
| Fabric | single | 5,980 / 6,000 / 6,070 | 4,613–5,735 |
| Fabric | universal | 5,995 / 6,093 / 7,385 | 5,043–5,527 |
| NeoForge | single | 5,569 / 5,598 / 5,806 | 7,190–7,387 |
| NeoForge | universal | 5,590 / 5,616 / 5,766 | 6,822–7,056 |

Medians differ by 93 ms (Fabric, one outlier run) and 18 ms (NeoForge):
within run-to-run noise. NeoForge's ASM scan reads every class of a mod JAR
including the inactive adapter, so the cost is proportional to the class
count of the other adapter (tiny compared with the shared code), not zero.
Memory overhead was **Not run** (not measurable at this size). Mixin
verification itself took 1.5–1.8 ms.

Build (warm daemon, `--rerun-tasks`, second run): universal client
1,367 ms, Fabric-only 717 ms, NeoForge-only 1,400 ms, universal server
1,375 ms; the universal JAR builds both adapters, so it costs what building
both per-loader JARs costs.

## 14. Native architecture implications

- One universal client JAR carries the natives for every OS (Linux, Windows)
  once, instead of once per loader JAR. Size grows with the number of OSes,
  not with the number of loaders (**Inferred**).
- Native loading belongs in shared code (FFM, extraction to a cache keyed by
  the library's SHA-256, integrity check, ABI version check, Java fallback),
  so it is written once for both loaders (**Proposed**, unchanged from
  MDA0).
- The NeoForge restriction remains: native access for a mod module
  (`unified_*` in a child layer) is a loader/JVM question that universal
  packaging does not change. **MDA2a is still required.**
- The server JAR stays native-free (Paper isolates classes per plugin but
  natives are per process; no native work is planned on the server).
- Nothing was loaded natively in this milestone.

## 15. Build-profile implications

- Profiles stay as MDA-R0 §9 proposes; the universal JAR changes only what
  the packaging guard (R1a) must check, per artifact:
  - both descriptors present, same mod id and version;
  - each descriptor names its own entry point class, which exists in the
    JAR and lives in that loader's adapter package;
  - every Mixin config named by a descriptor exists, and every config in the
    JAR is named by at least one descriptor; loader-only configs are named
    by exactly one;
  - JarJar `path` entries equal `fabric.mod.json` `jars` entries;
  - no development, fixture, benchmark or INTERNAL class (MDA-R0 §11);
  - natives (later): expected OS set, hashes match the manifest;
  - no `plugin.yml`; no `META-INF/services` entry naming an adapter class.
- Preview: `unified-client-<v>-preview.jar` (and server) next to production,
  same rules (Q-R10).
- `check-archives.sh` is the seed of that guard; it is not the R1a guard.

## 16. CI strategy

Target model (**Proposed**): one job builds each universal JAR once, records
its SHA-256 and uploads it as a workflow artifact; per-platform jobs
download that exact file, check the SHA-256 and run their checks (static
checks, unit tests, later the optional Xvfb smoke job, Q-R12); publishing
happens only after every job passed, from the same file. Path filters stay
per product (MDA-R0 §15); Markdown never triggers a game build.

Added now (spike only): `spike-multiloader.yml`, already triggered by
`spikes/multiloader/**`, builds the universal JARs with the rest of the
spike, runs `check-archives.sh`, rebuilds with `--rerun-tasks` and requires
an identical SHA-256. No game runs in CI. The trigger checker passes
unchanged.

## 17. Remaining risks and failure scenarios

| ID | Scenario | Status | Finding |
| --- | --- | --- | --- |
| F1 | Unrelated platform API missing | **Verified** | Never needed: NeoForge ran without Fabric API; Fabric without NeoForge |
| F2 | Missing own dependency (Fabric API on Fabric) | **Verified** | Fabric stops before init: "unified_uspike requires any version of fabric-api, which is missing!" (the error screen stays open; the run ended at the 90 s launcher timeout). No partial init |
| F3 | Duplicate archive entries | **Inferred** | `DuplicatesStrategy.FAIL` fails the assembly; `check-archives.sh` re-checks |
| F4 | Incorrect loader metadata | **Inferred** | A wrong entry class fails at loader start (each loader validates its entry points); covered by the R1a guard rule in §15 |
| F5 | Conflicting manifests | **Inferred** | One `MANIFEST.MF`, written by the assembly; adapter manifests are not copied |
| F6 | Wrong Mixin configuration (foreign config listed) | **Verified detector** | The verifier reports `foreign_configs_loaded` and fails |
| F7 | Unsupported Minecraft version | **Inferred** | Both descriptors carry the version range (`~26.3`, `[26.3,26.4)`); each loader refuses outside it |
| F8 | Legacy Unified JARs next to the universal client | **Not run** | Same as MDA-R0 §6.4 (Q-R9 guard); universality does not change it |
| F9 | Client JAR on a dedicated server | **Inferred** (Blocked to run) | Fabric skips `environment: client` mods on servers; NeoForge does not construct `dist = CLIENT` classes and applies the `client` Mixin array only on clients; the server would start without it |
| F10 | Server JAR in a client | **Verified** (§10.2) | Initializes integrated-server functionality only; integrated server itself Not run |
| U1 | Dedicated-server behaviour of the server JAR | **Blocked** | EULA (§10.1) |
| U2 | Paper loads a JAR with mod descriptors and foreign classes | **Not run** | Inferred to work; the main open risk of a three-platform server JAR |
| U3 | Paper `PluginLoader` extraction | **Not run** | Writes one file under the plugin data folder at every start; must be atomic and checked by hash in production |
| U4 | Paper plugin remapping / class scanning of foreign classes | **Unverified** | If Paper rewrites or scans all classes, foreign references are still only names (no loading); low risk |
| U5 | ServiceLoader files naming adapter classes | **Inferred** | Would be loaded by the wrong loader; forbidden by the guard (§15) |
| U6 | Loader changes (a future FML rejecting `fabric.mod.json`, or Fabric rejecting `neoforge.mods.toml`) | **Unverified** | Not seen in 26.3; fallback is per-loader JARs from the same assembly (one task each, already in the spike) |
| U7 | Nested library needing Minecraft classes on NeoForge | **Inferred** | Would need `FMLModType: GAMELIBRARY`; not the case for `libs/protocol` |

Fallbacks, evaluated per artifact:

1. Universal client + universal Fabric/NeoForge server + separate Paper JAR
   (if U2/U3 fail). The Fabric/NeoForge server part is as safe as the
   client (same mechanism, verified in client installs).
2. Universal client + three platform-specific server JARs.
3. Everything platform-specific (MDA-R0 §5.3).

The client decision does not depend on the Paper result.

## 18. Recommended final artifact layout

**[Proposed]** (replaces MDA-R0 §5.3 only if the PO approves; Q-R3 and
Q-MDA6 stay open until then):

```text
dist/
  unified-client-<version>.jar     Fabric + NeoForge     (recommended: evidence §9)
  unified-server-<version>.jar     Fabric + NeoForge + Paper   (pending §10.1; fallback 1 otherwise)
```

with the preview artifacts under `build/preview/` (Q-R10), never in `dist/`.
One version per product (Q-R4) fits naturally: one file, one version.

## 19. Required changes to R1a, R1 and R4

All **Proposed**, conditional on Q-U1 and Q-U2:

- **R1a (packaging guard):** check the universal rules of §15 from the
  start (both descriptors even while only Fabric is complete), so R4 adds
  nothing to the guard.
- **R1 (client consolidation):** layout `client/common` (Loom,
  minecraft-only), `client/fabric`, `client/neoforge`, `client/` (assembly);
  strategy B; Mixin option C (one shared config per component, loader-only
  configs only where needed). `libs/protocol` nested once with a shared
  JarJar path. Until R4 the NeoForge adapter is the interim Settings-only
  adapter of Q-R13, inside the same JAR rather than a separate one.
- **R1 (server):** `server/common` (platform-neutral core + Mixins),
  `server/fabric`, `server/neoforge`, `server/paper`, `server/` (assembly);
  the Paper adapter keeps its isolated copy through the extraction loader.
- **R4 (NeoForge parity):** no new artifact; it completes the NeoForge
  adapter in the existing JAR and adds the packaged NeoForge run to the
  release checks for the same SHA-256.
- **Q-R2 layout:** the `client/` and `server/` trees gain per-loader
  subprojects (as MDA-R0 already proposed) plus an assembly project each.

## 20. Product Owner decisions

| ID | Decision | Recommendation |
| --- | --- | --- |
| **Q-U1 [Approved 2026-12-08]** | One physical Unified Client JAR for Fabric and NeoForge is the target production distribution | Production feature compatibility still needs its own validation (R1, R4) |
| **Q-U2 [Approved 2026-12-08, conditional]** | Universal server for Fabric, NeoForge and Paper as the architectural goal, conditional on dedicated-server validation | If Paper cannot reliably coexist: universal Fabric/NeoForge server + separate Paper JAR; never a reason to drop the universal client |
| **Q-U3 [Approved 2026-12-08]** (supersedes Q-R3 and Q-MDA6) | Flat `dist/` with `unified-client-<v>.jar` and `unified-server-<v>.jar` | Server file name and layout follow the dedicated-server outcome; current `dist/` unchanged until R1 |
| **Q-U4 [Approved 2026-12-08]** | EULA acceptance stays a manual PO action, never automated | Dedicated universal-server runs, the Fabric/Paper network tests and the in-server Paper benchmark stay blocked where it is missing; client consolidation is not blocked |
| **Q-U5 [Approved 2026-12-08]** | Separate compilation of common code and adapters with each platform's own dependencies; deterministic assembly rejecting duplicates; one copy of shared code and resources; common and loader-specific Mixin configurations; each loader's metadata; no external packaging framework without demonstrated need | Enforced for the spike by the [packaging guard](../development/packaging-guard.md) |
| **Q-U6 [Approved 2026-12-08, conditional]** | Paper nested-library loading | Before production: integrity validation, safe extraction paths, reuse of valid extracted files, recovery from corrupted caches, class-loader isolation, clean start and stop, no extraction on later starts; also evaluate flattening the protocol classes for all three platforms. Not implemented in R1a |

Unchanged and still separate: Q-MDA20 / Q-R7 (NeoForge payload
ownership), MDA2a (native access), Q-R1 (mod id), Q-R4 (versions).

## 21. R1a follow-up (2026-12-08)

Recorded, without changing the results above:

- **Decisions.** Q-U1 to Q-U6 are decided as in §20; Q-R3 and Q-MDA6 are
  superseded by Q-U3. The production `dist/` stays as it is until R1.
- **Packaging guard.** The archive checks of §15 are implemented by the
  repository [packaging guard](../development/packaging-guard.md) and applied
  to both spike JARs (`verifyUniversalJar`), with 13 client and 9 server
  negative scenarios rejected as expected (its §5). `check-archives.sh` now
  runs them.
- **Reproducibility.** After the R1a changes and a `--rerun-tasks` rebuild
  the spike JARs still hash to `0016411b…53eb` (client) and `166cc6c6…86d3`
  (server).
- **Still unverified.** The universal server on Fabric, NeoForge and Paper
  dedicated servers (§10.1; Q-U4). Static checks are not runtime evidence.

## 22. R1 follow-up (2026-12-08)

R1 produced the first production artifact with the approved name,
`dist/unified-client-<version>.jar` (mod `unified_client`), built with the
§12 conventions (deterministic options set explicitly, duplicates fail, one
nested Protocol, per-component Mixin configurations). It is **Fabric only**:
QoL and Optimizations still call Fabric API, and a production JAR must not
load a partial NeoForge client, so the verifier forbids NeoForge metadata in
it. The interim `client/neoforge` adapter (Settings only) is built and
tested but not distributed. Adding the NeoForge descriptor and adapter to
this same archive, as the spike did, is R4. Server layout and dedicated-server
validation (Q-U2, BL-R8) are unchanged and still blocked on the EULA.

## 23. MV0 follow-up (2026-12-11)

The evidence above applies to the exact 26.3 Fabric/NeoForge spike and its
tested environments. [MV0](../architecture/multi-version-client.md#product-versions-and-packaging-proposed)
proposes per-loader artifacts as the initial multi-version distribution,
subject to PO approval before changing Q-U1 or Q-U3. Forge, legacy mapping
eras and cross-patch compatibility require new packaged evidence. Q-U2
remains conditional on dedicated-server validation and the approved
companion support matrix.

## 24. R4-S0 dedicated-server revisit (2026-12-12)

Brief: revisit the R0.1 server spike with the AT3.1 dedicated-runtime
infrastructure on 26.3; production server artifacts are **not** replaced.
Evidence labels: **Verified** (observed at run time), **Static** (read
from bytecode or metadata, not run), **Inferred**, **Proposed**.

### 24.1 Method

- The spike gained report keys only (development code): every platform
  now reports `adapters.initialized`, and the Paper adapter probes class
  visibility (`isolation.*`). No production module changed.
- `spikes/multiloader/universal/dedicated.py` runs the built JAR, byte for
  byte, alone on a dedicated server (no client) and checks the report. The
  acceptance runner calls it as `server-spike` cases (`--suite r4-s0`,
  outside every profile), so the fixture rules of AT3 apply: PO-authorized
  `eula.txt` only, fixture locked, everything the run created removed,
  `eula.txt` hash checked, gate slots, process cleanup. Servers bind
  127.0.0.1 on a free port, offline mode, flat world.
- Fabric uses the AT3.1 launcher install (`fabric.addMods`, JAR not
  copied); Paper gets an unchanged copy in `plugins/` (hash checked before
  and after); NeoForge would get one in `mods/`.

Universal server JAR `unified-uspike-server-0.0.0-r01.jar`, 26,726 bytes,
SHA-256 `e54696131873d46a3818d8262696c39c9e41d446dfef79956286ff0bea1b4f04`;
`verifyUniversalJar` and its 9 negative scenarios pass. Nested
`uspike-shared-0.0.0-r01.jar` SHA-256 `5cda2626…cb169`.

### 24.2 Results

Run `build/acceptance/run-o3wsn1cp`:

| Case | Verdict | Evidence |
| --- | --- | --- |
| R4S0-FABRIC (Fabric Loader 0.20.1, Fabric API 0.166.2+26.3, dedicated) | **PASS (Verified)** | `adapter=…fabric.UniversalServerFabric`, `environment=server`, `adapters.initialized=fabric`, `describe.server` with 3 levels, Mixin `MinecraftServerStopMixin` applied, `verdict=PASS`, no foreign configs, `stop_server_calls=1`, `shutdown=clean`; shared library from Fabric's JiJ cache, one copy |
| R4S0-PAPER (Paper 26.3-273, dedicated) | **PASS (Verified)** | `adapter=…paper.UniversalServerPaper`, `adapters.initialized=paper`, no Mixin run; `PluginLoader` extracted exactly one library to `plugins/UnifiedUServerSpike/libraries/`, byte-identical to the nested entry, and the shared classes loaded from it (`URLClassLoader`); isolation: plugin sees the library, the server class loader sees neither the library nor the plugin, Fabric Loader, NeoForge FML and Mixin classes are absent; no Paper warning about the JAR, its foreign classes or its descriptors; `shutdown=clean` |
| R4S0-NEOFORGE (NeoForge 26.3.0.119, dedicated) | **BLOCKED** | No PO fixture `neoforge-26.3`; the PO alone may create it |

**NeoForge partial evidence (Verified, not a dedicated-server result).**
The same JAR in a disposable directory **without** `eula.txt`: NeoForge
discovered it as mod `unified_userver`, selected the one nested library
through JarJar, logged no Bukkit or `plugin.yml` warning, and the server
stopped at vanilla's EULA check before mod construction. Adapter
initialization, the Mixin and the lifecycle on a NeoForge dedicated server
remain **unverified**; the R0.1 integrated-client run (§10.2) is the only
NeoForge adapter evidence. The scratch directory was deleted.

### 24.3 Paper nested libraries against Q-U6

| Q-U6 condition | Spike state |
| --- | --- |
| Integrity validation | The driver verified it externally (hash equality); the loader itself does not check — **missing in code** |
| Safe extraction path | Fixed name under the plugin's data folder, from a `META-INF/jars/` entry — **Verified** for this JAR; production should reject path separators in the entry name (**Proposed**) |
| Reuse valid files, no extraction on later starts | Extracts on every start (`REPLACE_EXISTING`) — **missing** |
| Recovery from corrupted caches | Not exercised — **missing** |
| Class-loader isolation | **Verified** (§24.2) |
| Clean start and stop | **Verified** |

Universal packaging is therefore **not shown unsafe** for Paper, but the
production `PluginLoader` must add the missing Q-U6 behaviour (hash the
nested entry, reuse a matching extracted file, replace a mismatching one
atomically) before Q-U2 can choose one JAR. Fallback unchanged: a separate
Paper JAR with the protocol flattened (Q-U2), which needs none of this.

### 24.4 Forge metadata and mappings (Static, no port)

Forge 26.3-66.1.11 (recommended per the
[promotions](https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json);
installer SHA-1 `d36b24ba…d8f4` matches Forge Maven, SHA-256 `dd1f6f3f…acfc9`),
`fmlloader`/`fmlcore` read from Forge Maven (SHA-1 matched):

- **Metadata.** FML reads only `META-INF/mods.toml` (`MODS_TOML`), not
  `META-INF/neoforge.mods.toml`; `license` is required. The spike JAR has
  no `mods.toml`, so Forge would treat it as a non-mod file (**Inferred**).
- **Foreign descriptors.** `InvalidModIdentifier` names `fabric.mod.json`,
  `plugin.yml`, `litemod.json`, `mcmod.info` and OptiFine, but it is applied
  only to `LoadingModList.getBrokenFiles()`, producing a warning; a JAR that
  also has a valid `mods.toml` would not be judged by it (**Static**).
  `paper-plugin.yml` is not in the list.
- **Nested libraries.** FML's JarJar selector reads
  `META-INF/jarjar/metadata.json`, the path NeoForge uses, so the single
  nested library could be shared (**Static**; format compatibility of
  JarJarMetadata 0.4.2 not checked).
- **Mixins.** Forge declares Mixin configurations through the manifest
  attribute `MixinConfigs`, not in `mods.toml`, and bundles upstream
  `org.spongepowered:mixin:0.8.7` whose `CompatibilityLevel` stops at
  `JAVA_21` (**Static**). The spike's config declares `JAVA_25` (accepted
  by Fabric and by NeoForge, which ships Fabric's `sponge-mixin` 0.17.5);
  Forge would likely reject it (**Inferred**). Whether NeoForge or Fabric
  also honour a manifest `MixinConfigs` attribute, which could apply a
  shared config twice, is **unverified**.
- **Mappings.** The installer profile has binary patches but no SRG or
  mapping processor, and 26.x is unobfuscated: Forge 26.3 runs on Mojang
  names like Fabric and NeoForge (**Inferred**), so common bytecode needs
  no remapping.
- **Entry points.** `net.minecraftforge.fml.common.Mod` and Forge's
  EventBus 7 differ from NeoForge's packages: a Forge build needs its own
  adapter class (**Static**).

Proposed: Forge is a fourth descriptor and adapter at best, with a Mixin
level Forge accepts or a Forge-only config listed in the manifest; until a
Forge runtime run exists, any Forge server or client artifact is a
**separate-artifact fallback**, and no companion port is approved.

### 24.5 Constraints for R4 (Proposed)

1. Identical bytes are viable on Fabric and Paper dedicated 26.3; Paper
   needs the Q-U6 loader behaviour above.
2. NeoForge dedicated proof needs the PO's `neoforge-26.3` fixture, then
   `python3 tests/acceptance/runner.py --suite r4-s0`.
3. Q-MDA20 / Q-R7 (NeoForge payload ownership) is still open; the spike
   registers no payloads.
4. Each new Minecraft line repeats the three server cases from the same
   SHA (a runner suite exists).
5. Production server artifacts stay as they are: `unified-server-fabric`
   and `unified-server-paper`.
