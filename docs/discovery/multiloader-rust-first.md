# Discovery MDA0: multi-loader and Rust-First architecture

> **Revised by MDA-R0 (2026-12-08):** separate QoL, Optimizations and
> Settings artifacts migrated one by one to NeoForge (§17, §19.12, §21.5)
> and Kotlin as a JVM language are superseded by one client JAR per loader
> and Java 25. Every Q-MDA decision is reclassified in
> [unified-consolidation-java-rust.md §18](unified-consolidation-java-rust.md#18-superseded-and-affected-decisions);
> measurements and findings below stay valid as recorded.

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Discovery of 2026-12-08 (brief "MDA0: Multi-Loader & Rust-First
Architecture Discovery"), started at `8b5f3c3`. **Architecture discovery
only**: no production module, build file, release or `dist/` changed. The
only code is a development-only spike in
[`spikes/native-ffm/`](../../spikes/native-ffm/README.md). **MDA1a**
(NeoForge build and runtime feasibility, same day, from `0db608e`) is
recorded in [§19](#19-mda1a-neoforge-build-and-runtime-feasibility-2026-12-08);
it adds the development-only [`spikes/multiloader/`](../../spikes/multiloader/README.md)
and compiles the Rust crate. **MDA1b** (production-style NeoForge
validation, same day, from `65a11ef`) is recorded in
[§20](#20-mda1b-production-style-neoforge-validation-2026-12-08).
**MDA1c** (Unified Settings, the first production module on both loaders,
same day, from `deb0eee`) is recorded in
[§21](#21-mda1c-settings-multi-loader-foundation-2026-12-08).

Evidence labels, as in the
[vanilla world compatibility](../architecture/vanilla-world-compatibility.md)
contract: **Verified** (checked first-hand on this machine, in bytecode or
official metadata, with the date), **Inferred** (reasoned from verified facts,
not run), **Reported** (third-party or second-hand), **Unverified**.

The product goals from the brief are **[Approved]** directions (2026-12-08):
Fabric and NeoForge support for every applicable Minecraft mod, a Rust-First
(not Rust-only) architecture, gradual feature-by-feature migration, Linux-first
development, future Vulkan and AMD FSR work, Windows and Linux support. **Every
implementation choice below is [Proposed]** unless it says otherwise.

This document builds on, and does not repeat, three earlier discoveries:
[Rust, native code and AOT](rust-native-aot-feasibility.md) (2026-11-28,
"RN"), [Unified: Graphics, Vulkan and Rust](unified-graphics-rust-vulkan.md)
("G") and [rendering temporal data](minecraft-rendering-temporal-data.md)
("TD"). The proposed target architecture is in
[multiloader-native-architecture.md](../architecture/multiloader-native-architecture.md).

## Contents

1. [Executive summary](#1-executive-summary)
2. [Current architecture inventory](#2-current-architecture-inventory)
3. [Kernix findings](#3-kernix-findings)
4. [Fabric versus NeoForge](#4-fabric-versus-neoforge)
5. [Recommended shared-code architecture](#5-recommended-shared-code-architecture)
6. [JVM and Rust responsibility boundaries](#6-jvm-and-rust-responsibility-boundaries)
7. [FFM versus JNI](#7-ffm-versus-jni)
8. [Native bridge spike results](#8-native-bridge-spike-results)
9. [Vulkan feasibility](#9-vulkan-feasibility)
10. [FSR feasibility](#10-fsr-feasibility)
11. [Feature migration matrix](#11-feature-migration-matrix)
12. [CachyOS tooling findings](#12-cachyos-tooling-findings)
13. [Windows validation strategy](#13-windows-validation-strategy)
14. [Distribution implications](#14-distribution-implications)
15. [Performance methodology](#15-performance-methodology)
16. [Risks and alternatives](#16-risks-and-alternatives)
17. [Proposed milestones](#17-proposed-milestones)
18. [Product Owner decisions required](#18-product-owner-decisions-required)
19. [MDA1a: NeoForge build and runtime feasibility](#19-mda1a-neoforge-build-and-runtime-feasibility-2026-12-08)

## 1. Executive summary

- **NeoForge supports 26.3 today** (**Verified** 2026-12-08): stable
  `26.3.0.119` (2026-12-02) on maven.neoforged.net, built on FancyModLoader
  12.0.17 with **the same Mixin fork Fabric uses** (`net.fabricmc:sponge-mixin
  0.17.5+mixin.0.8.7`), ModDevGradle 2.0.149, Java 25. Minecraft 26.x ships
  **unobfuscated**, so Fabric and NeoForge compile against the same Mojang
  class names: the historical mapping problem of multi-loader mods is gone.
- **Recommended multi-loader approach [Proposed]: option C, a shared common
  source set per mod plus thin Fabric and NeoForge adapters, with Unified's
  own minimal platform interface and no Architectury API at run time.** The
  codebase is already shaped for it: Fabric API calls are concentrated in 24
  files (mostly per-feature `*Hooks` classes); all 32 Mixins target vanilla
  classes; `libs/protocol` is plain Java with no Minecraft dependency.
- **Rust-First is feasible as a principle, not as a migration plan.** No
  current QoL or Optimizations feature has a measured CPU bottleneck. The
  matrix (§11) classifies every feature as JVM/Kotlin-preferred or not worth
  migrating. Native code is justified first where a native SDK is required
  (FSR) and for future compute-heavy, data-parallel work, always measured.
- **FFM is the recommended binding [Proposed]**, confirmed by a working spike
  (§8): a versioned C ABI, explicit init/shutdown, caller-owned buffers,
  status codes, panic containment, and graceful `Unavailable` results for
  missing, corrupt, mismatched or denied libraries. 57/57 deterministic tests
  pass against the C reference implementation on JDK 25 and JDK 27. The Rust
  implementation was written but not compiled in MDA0 (§8.1); MDA1a compiled
  and tested it (§19.9). Measured
  (§8.4): about 12 ns per downcall, no gain at all for a sequential loop
  (hashing), 3.5× for a vectorizable pixel loop, and ~50–60 ms for the first
  FFM use in a fresh JVM, so native code is for large batches loaded on first
  use, never per element or at startup.
- **New blocker for native code on NeoForge (Verified mechanism, Inferred for
  NeoForge):** FML 12 loads mods as automatic named modules in a child
  `ModuleLayer` and never calls `enableNativeAccess`. The spike shows that such
  a module is **not** covered by `--enable-native-access=ALL-UNNAMED` (the
  flag Mojang's launcher passes), nor by naming the module on the command
  line. FFM or JNI from a NeoForge mod therefore warns today and will fail
  when the JDK denies native access by default. Workarounds exist (§7.4), and
  an in-game NeoForge check is the first gate (MDA2a). MDA1a observed the
  mechanism in a real NeoForge development client (§19.11).
- **Vulkan:** Minecraft 26.3 already has a Vulkan backend (G §2). Goal A
  (Rust for non-render computation) and goal B (isolated effects through
  vanilla's renderer) are realistic. Goal C (a Unified renderer) is not
  recommended. OpenGL↔Vulkan interop is possible on this machine but is not
  needed: FSR SDK work targets vanilla's own Vulkan backend.
- **FSR:** spatial upscaling (FSR 1 style) works on both backends without
  native code. Temporal FSR needs motion vectors and jitter that vanilla does
  not produce (TD §7), plus native SDK integration on the Vulkan backend.
  Kernix has proven both native paths (Windows signed DLLs from FSR SDK 2.4;
  Linux FSR 3.1.4 built from MIT sources). The development desktop now has
  an RDNA 4 GPU (RX 9070), the hardware FSR 4 targets.
- **MDA1a update (§19):** one shared code base (Java, Kotlin, two Mixins)
  ran in real Fabric and NeoForge 26.3 **development** clients with thin
  adapters (39 and 55 lines); Kotlin for Forge 6.5.0 works and carries the
  same Kotlin 2.4.21; Loom and ModDevGradle coexist in one build; Loom-compiled
  common code is recommended (§19.7). The Rust crate compiled unchanged and
  passes 58/58 FFM tests (one per-call allocation defect fixed). In-game, the
  NeoForge mod module has no native access despite `ALL-UNNAMED` (for MDA2a).
- **Recommended order (§17):** settle the two gates first (a NeoForge build
  spike and an in-game native-access check, both development-only), then
  migrate the smallest modules to common + adapters, then build the native
  bridge with CI for Linux and Windows. Graphics G1–G3 can proceed on the JVM
  in parallel; FSR comes last.

## 2. Current architecture inventory

Verified at `8b5f3c3` (2026-12-08).

### 2.1 Modules

| Module | Kind | Languages (main) | Build | Loader coupling | Ships |
| --- | --- | --- | --- | --- | --- |
| `mods/qol` | Fabric client mod `qol_unified` | 190 Java + 14 Kotlin files, 17.8k lines | Fabric Loom 1.19.4 (`net.fabricmc.fabric-loom`, non-remapping), Kotlin 2.4.21 | Fabric API in 18 files: client tick (9), screen events (6+2), connection events (5), HUD element registry, tooltip component callback, key mapping helper, payload registry, `UseBlockCallback`; 26 client Mixins | `dist/unified-qol-…jar`, nests Settings and Protocol |
| `mods/optimizations` | Fabric client mod | 7 Java + 9 Kotlin, 0.8k | same | 1 file (initializer, client tick); 5 client Mixins (FastQuit, Fast IP Ping) | `dist/unified-optimizations-…jar`, nests Settings |
| `mods/server` | Fabric server mod `unified_server` | 6 Java, 0.4k | Loom, `serverOnlyMinecraftJar()` | 2 files: payload registry, server play networking, connection and lifecycle events; 1 Mixin (accessor) | `dist/server/unified-server-fabric-…jar`, nests Protocol |
| `libs/settings` | Fabric library mod `unified_settings` (jar-in-jar, one copy shared) | 13 Kotlin, 1.9k | Loom + Kotlin | 3 files: screen events, key mapping, client tick, `FabricLoader` | nested; inspection copy in `dist/` |
| `libs/protocol` | Plain Java library | 42 Java, 2.7k | `java-library`, `-Xlint:all -Werror` | **none** (no Minecraft, no loader) | nested in QoL and server; bundled in the Paper plugin |
| `plugins/paper` | Paper plugin | 5 Java, 0.3k | plain Java, no Loom | Paper API | `dist/server/unified-server-paper-…jar` |
| `tests/settings-runtime`, `tests/server-runtime` | Development-only runtime tests | — | Loom | Fabric | never |
| `spikes/unified-settings-nesting` | Separate build, development-only | — | — | Fabric | never |

- **Natives today:** none in Unified. Minecraft itself loads LWJGL 3.4.3
  (OpenGL, Vulkan, VMA, shaderc, SPIRV-Cross, …), Netty, JNA, jtracy
  (RN §2).
- **Resources:** each mod has `assets/<id>/lang/{en_us,pt_br}.json` and
  textures; loaded by vanilla's resource manager, so they are loader-neutral
  (**Inferred**: NeoForge and Fabric both expose mod JAR assets as resource
  packs).
- **Networking:** the companion payload is a vanilla `CustomPacketPayload`
  carried by Fabric's `PayloadTypeRegistry` and `ClientPlayNetworking` /
  `ServerPlayNetworking`; the bytes are produced by `libs/protocol`
  (`FrameCarrier`, `WireReader/Writer`). The Paper plugin speaks the same
  bytes over Bukkit plugin messaging.
- **CI:** one workflow per module (`qol.yml`, `optimizations.yml`,
  `server.yml`, `settings.yml`, `protocol.yml`, `paper.yml`), path-filtered,
  plus `ci-triggers.yml` checking the filters; `spikes/` triggers nothing.
- **Distribution:** `collectJars` + `verifyDist` (root `build.gradle.kts`)
  check that `dist/` holds exactly one JAR per client module and
  `dist/server/` exactly the two companions.

### 2.2 Seams that matter for multi-loader work

| Seam | State | Consequence |
| --- | --- | --- |
| Feature core (`unified.qol.core`) | Loader-neutral registry, lifecycle, configuration; only `core/companion` (`CompanionClient`, `CompanionPayload`) imports Fabric networking | Moves to common; the two companion classes split into a common payload and per-loader registration (Verified by `grep`) |
| Per-feature `*Hooks` | The only feature code that calls Fabric API | Becomes the per-loader adapter, or calls a small Unified platform interface |
| Mixins (32 entries in 3 configs: QoL 26, Optimizations 5, server 1) | All target vanilla classes, Mojang names | Move to common; one Mixin config per mod referenced by both loaders' metadata |
| MixinExtras (`com.llamalad7`) | Used in 5 QoL and 2 Optimizations files | Bundled by Fabric Loader and by NeoForge (**Reported** for NeoForge; check in MDA1a) |
| `FabricLoader` (mod presence, config dir) | 4 call sites in QoL, 2 in Settings | Goes behind the platform interface |
| Kotlin runtime | From Fabric Language Kotlin | NeoForge equivalent: Kotlin for Forge |
| Unified Settings one-copy sharing | Fabric jar-in-jar, verified in the nesting spike | NeoForge JarJar also selects one version per artifact range (**Inferred**; to verify) |

## 3. Kernix findings

Read-only inspection of `~/Projetos/Kernix` at `bc9de5a` (2026-12-08). Nothing
in Kernix was changed. Kernix is a Rust (edition 2024) engine with a Vulkan
1.3 backend: workspace `crates/kernix` (engine library) and `games/vivarion`
(game), about 11.7k lines in the engine.

### 3.1 What Kernix does

| Area | Kernix implementation | Evidence |
| --- | --- | --- |
| Workspace | Two crates, dependency one way only (game → engine), checked by tests (`tests/boundaries.rs`); engine grows "by concrete use" (ADR 0002) | Verified |
| Vulkan | `ash` 0.38 raw bindings, `ash-window`, `winit`; owner types (`InstanceOwner`, `DeviceOwner`) destroy in reverse order; one queue, two frames in flight, `synchronization2`, dynamic rendering | Verified (`gpu/mod.rs`) |
| Device selection | Pure functions over driver-reported data (`gpu/select.rs`), unit-tested without a GPU | Verified |
| Shaders | GLSL → SPIR-V at build time with `naga` (no Vulkan SDK needed to build) | Verified (`build.rs`, `Cargo.toml`) |
| Temporal pipeline | Internal resolution, readable depth, motion vectors, jitter, explicit history reset on camera cuts and scene swaps | Verified (spec `kernix-temporal-pipeline-v1`) |
| Upscaling | FSR (SDK 2.4: FSR 4.1.2 ML + FSR 3.1.6, Windows signed DLLs), FSR 3.1.4 built from MIT sources for Linux, Intel XeSS-SR 3.0.2 (Windows); **always falls back to Native** with a reason, never fails | Verified (`gpu/fsr`, `gpu/xess`, `upscaling.rs`) |
| Native library loading | `libloading`; Windows: Authenticode signature and signer check before `LoadLibrary`, dependencies searched only in the DLL's directory and System32; Linux: a `key=value` manifest (format, ABI, FSR version, SHA-256, provenance) verified before `dlopen`, files must not be group/world-writable | Verified (`gpu/dll.rs`, `gpu/fsr/integrity.rs`) |
| GPU timing | Timestamp queries per pass plus CPU frame intervals, percentiles, enabled only by `KERNIX_GPU_TIMINGS=N` (no cost when off) | Verified (`gpu/timing.rs`) |
| Benchmarks | Benchmarks enter only with the feature they measure; baseline on the same commit, machine and command; median and spread, never one number; no thresholds on shared CI runners | Verified (`docs/development/benchmarks.md`) |
| CI | GitHub Actions matrix `ubuntu-latest` + `windows-latest`: fmt, clippy `-D warnings`, headless tests, release build; actions pinned by SHA; read-only permissions | Verified |
| FSR on Linux | FSR 3.1.4 Vulkan builds and runs on Linux after four small patches (P1 `wchar_t` size, P2 `abs` with libstdc++, P3 memory type on UMA, P4 32-byte alignment); validated on lavapipe, then reproduced by the owner on RADV (Vega 7, Mesa 26.2.6) | Verified in Kernix docs (`kernix-fsr3-vulkan-linux-feasibility.md`, `kernix-fsr3-linux-v1.md`); **Reported** for Unified |

### 3.2 Comparison

| Aspect | Kernix | Unified |
| --- | --- | --- |
| Who owns the renderer | Kernix: instance, device, swapchain, frame loop | Minecraft (renderpearl), plus Sodium for terrain when installed |
| Language center | Rust | JVM (Java, Kotlin), inside Minecraft's process and class loaders |
| GPU API | Vulkan only | OpenGL or Vulkan, chosen by the player; restart to switch |
| Native boundary | Rust ↔ C/C++ SDKs (`libloading`) | JVM ↔ native (FFM/JNI) ↔ possibly C/C++ SDKs |
| Failure isolation | Engine process; a crash ends the game | Inside the player's game with other mods; a crash ends their session and may hit a save |
| Distribution | One executable plus optional DLLs next to it | Mod JARs installed by players and launchers; no installer |
| Temporal inputs | Produced by the engine (it draws everything) | Not produced by vanilla; must be added by hooks (TD §7) |

### 3.3 Reusable lessons for Unified [Proposed]

Design principles, not code. Nothing is copied and Kernix is not a dependency.

1. **Never-fail optional acceleration.** Every native or vendor path has a
   status (what was requested, what runs, why it fell back) and falls back to
   the plain path. Unified equivalent: the `Unavailable(reason)` result of the
   spike and Unified Settings' inactive-with-reason display.
2. **Integrity before load.** A manifest with format, ABI version, SHA-256 and
   provenance, checked before `dlopen`/`LoadLibrary`; absolute paths only;
   restricted dependency search on Windows. Unified adds: the manifest lives
   inside the signed-by-nobody mod JAR, so the check protects against
   corruption and cache tampering, not against a malicious JAR.
3. **Pure, testable selection logic** (device, format, feature choices) kept
   separate from the code that needs a GPU, so CI tests it headless.
4. **Off-by-default instrumentation** (an environment variable or debug
   setting enabling GPU timestamps and percentile reports).
5. **History reset as an explicit API** (camera cut, resize, scale change):
   TD §4 already lists the Minecraft equivalents.
6. **Benchmark discipline**: baseline on the same commit and machine, median
   and spread, benchmark arrives with its feature.
7. **Two-OS CI from day one** for any native crate.

Not transferable: Kernix's swapchain and frame-loop ownership, its
`device_wait_idle` on scene swaps (acceptable in a game that owns the frame,
not inside Minecraft's render thread), and its egui integration.

### 3.4 Could Kernix code become a shared dependency?

**Not recommended now [Proposed].** The overlap is in principles, not crates:
Kernix creates and owns its Vulkan device; Unified would at most receive
vanilla's handles (G §5, option GC). The FSR 3.1.4 Linux build script
(`tools/fsr3-linux`) is the most reusable artifact; reusing it is a licence
and ownership decision for the PO (AMD's MIT notice, Kernix's own terms).

## 4. Fabric versus NeoForge

### 4.1 Availability for Minecraft 26.3 (Verified 2026-12-08)

| Item | Fabric | NeoForge |
| --- | --- | --- |
| Loader | Fabric Loader 0.20.1 (stable, meta.fabricmc.net) | NeoForge `26.3.0.119`, stable (no `-beta`), published 2026-12-02; 26.3 betas started 2026-09-15 (`26.3.0.0-beta`); FML 12.0.17 |
| Main API | Fabric API 0.166.2+26.3 | built into NeoForge (LGPL-2.1) |
| Gradle tooling | Fabric Loom 1.19.4 (in use) | ModDevGradle 2.0.149 (`net.neoforged.moddev`); NeoForm `26.3-1` available for vanilla-only compilation |
| Java | 25 (Minecraft requirement) | 25 (same game; FML runs on it) |
| Mappings | None: 26.x is unobfuscated, Mojang names | Same names; no remapping layer |
| Mixin | Fabric's `sponge-mixin` | **Same artifact**: `net.fabricmc:sponge-mixin:0.17.5+mixin.0.8.7` in the NeoForge 26.3.0.119 installer's library list |
| Kotlin runtime | Fabric Language Kotlin 1.14.2+kotlin.2.4.21 | Kotlin for Forge 6.5.0 (2026-11-19), an `FMLModType: LIBRARY` JAR nesting `kotlin-stdlib` 2.4.21: the same Kotlin as Unified (26.3 support **Inferred** from the date; its metadata has no Minecraft range) |
| Loading model | Knot class loader; mods in unnamed modules | FML `ModuleClassLoader`; mods are **automatic named modules in a child `ModuleLayer`** (classes `FMLLoader`, `ModuleClassLoader`, `AuomaticModuleJarModuleInfo` in `loader-12.0.17.jar`) |
| Launcher JVM args (26.3 NeoForge profile) | inherits vanilla | inherits vanilla (`inheritsFrom: 26.3`) plus `--add-opens java.base/java.lang.invoke=ALL-UNNAMED`; main class `net.neoforged.fml.startup.Client` |
| Multi-loader helpers | — | Architectury API 22.1.7 (2026-11-24) targets `minecraft >=26.3` on Fabric and `[26.3,)` + `neoforge [26.3.0.48-beta,)` on NeoForge; Architectury Loom 1.17.495 (2026-12-02). Sinytra Connector / Forgified Fabric API: latest builds are for **26.2** only (no 26.3) |

### 4.2 API equivalents for what Unified uses (Verified class names in NeoForge 26.3.0.119)

| Unified uses (Fabric) | NeoForge 26.3 equivalent | Notes |
| --- | --- | --- |
| `ClientModInitializer` / `ModInitializer` | `@Mod(value = id, dist = Dist.CLIENT)` constructor; `@Mod` without dist for common | Client-only entry point by `dist` |
| `ClientTickEvents.END_CLIENT_TICK` | `ClientTickEvent.Post` | Game event bus |
| `ScreenEvents`, `ScreenMouseEvents`, `ScreenKeyboardEvents`, `Screens` | `ScreenEvent.*` (Init, Render, MouseButtonPressed, KeyPressed, …) | Widget list access differs (Fabric `Screens.getWidgets`) |
| `HudElementRegistry`, `VanillaHudElements` | `RegisterGuiLayersEvent`, `VanillaGuiLayers`, `RenderGuiLayerEvent` | Same concept (named layers relative to vanilla ones) |
| `ClientTooltipComponentCallback` | `RegisterClientTooltipComponentFactoriesEvent` | Registration-time instead of callback |
| `KeyMappingHelper` | `RegisterKeyMappingsEvent` | |
| `ClientPlayConnectionEvents` | `ClientPlayerNetworkEvent.LoggingIn/LoggingOut` | |
| `PayloadTypeRegistry`, `ClientPlayNetworking`, `ServerPlayNetworking`, `ServerboundPlayChannelEvents` | `RegisterPayloadHandlersEvent` → `PayloadRegistrar.playToServer/playToClient(...)`, **`.optional()`**, `.versioned(...)` | `optional()` keeps connections to servers/clients without Unified working: required by the client-side-only rule |
| `UseBlockCallback` | `PlayerInteractEvent.RightClickBlock` | |
| `ServerLifecycleEvents`, `ServerPlayConnectionEvents` | `ServerStartingEvent`/`ServerStoppingEvent`, `PlayerEvent.PlayerLoggedIn/Out` | |
| `LevelRenderEvents` (Graphics, future) | `RenderLevelStageEvent`, **`FrameGraphSetupEvent`** (gives the `FrameGraphBuilder`, target bundle, camera state), `ConfigureMainRenderTargetEvent`, `RegisterRenderPipelinesEvent` | NeoForge exposes the frame graph directly; Fabric needs a Mixin for the same point |
| `FabricLoader` (mod presence, config dir, dev env) | `ModList`, `FMLPaths.CONFIGDIR`, `FMLEnvironment` | Behind the platform interface |
| `fabric.mod.json` | `META-INF/neoforge.mods.toml` (with `[[mixins]] config = "…"`) | Both files generated from the same properties |

### 4.3 Differences that need design, not just mapping

- **Event model:** Fabric callbacks are registered anywhere at any time;
  NeoForge registration events fire once on the mod bus during loading.
  Features that register lazily (Unified's lifecycle enables features later)
  must register their hooks eagerly and gate them by feature state. QoL
  already gates by state (**Inferred** from `FeatureLifecycle`).
- **Startup cost:** NeoForge scans mod classes for `@EventBusSubscriber`;
  using explicit `addListener` calls in the client entry point avoids eager
  class loading (startup rule in AGENTS.md).
- **Native access:** see §7.4. This is a real platform difference.
- **Jar-in-jar:** Fabric nests `META-INF/jars/*.jar` listed in
  `fabric.mod.json`; NeoForge uses `META-INF/jarjar/metadata.json` with
  version ranges (Verified in the Kotlin for Forge JAR). Unified Settings'
  "one copy for all Unified mods" behavior must be re-verified on NeoForge.
- **Vanilla servers and clients:** Unified QoL on NeoForge must connect to
  vanilla and Paper servers; NeoForge allows that when every Unified payload
  is registered `optional()` and nothing registers new registry content
  (**Inferred** from the API; to test in MDA1).

### 4.4 Multi-loader options compared

| Criterion | A. Common + per-loader modules, Unified-owned platform interface | B. Architectury Loom + Architectury API | C. **A with minimal abstraction** (recommended) | D1. Single JAR via Sinytra Connector | D2. NeoForge only through MDG "vanilla mode" common |
| --- | --- | --- | --- | --- | --- |
| Build complexity | Medium: Loom for Fabric modules, ModDevGradle for NeoForge modules, common compiled against vanilla (NeoForm or Loom common) | Medium–high: Architectury Loom (a fork of Fabric Loom, here 1.17 vs Fabric Loom 1.19.4) for every module, `@ExpectPlatform` transforms | Same as A; the abstraction is a handful of interfaces | Low build, high runtime risk | Same as A |
| Code sharing | High (all features, Mixins, core) | High | High | Total | High |
| Dependency footprint | None new at run time | **Architectury API is a runtime mod the player must install** (or nest) | None new at run time | Connector + Forgified Fabric API on players' NeoForge installs | None |
| Runtime overhead | One interface call per hook (negligible) | Event bridging layer | Negligible | Translation layer for every Fabric API call | Negligible |
| Mixin maintenance | One set, vanilla targets | One set | One set | Connector remaps/translates | One set |
| CI cost | ~2× compile/test per mod; game tests per loader | Same | Same | Fabric-only CI, but NeoForge behavior untested | Same as A |
| Minecraft upgrades | Two loaders to update; Unified's abstraction is small | Also waits for Architectury releases | Two loaders | Waits for Connector (no 26.3 build today) | Two loaders |
| Rust-backed code | Neutral; native loading is a common service with per-loader access handling (§7.4) | Neutral | Neutral | Unknown native-access behavior | Neutral |
| Existing users | Fabric JARs keep ids, configs, behavior | New runtime dependency for Fabric users too | Unchanged for Fabric users | Fabric users unchanged; NeoForge users get a fragile setup | Unchanged |
| Distribution | Two JARs per mod | Two JARs + Architectury API | Two JARs per mod | One JAR + two third-party mods | Two JARs per mod |

**Recommendation [Proposed]: C.** It keeps Fabric behavior byte-for-byte
where possible, adds no runtime dependency, and fits the code's existing
`*Hooks` seams. Architectury (B) is a sound tool but adds a mandatory runtime
mod for every player and a fork of Loom that trails Fabric's; Unified's API
surface (§4.2) is small enough not to need it. D1 is ruled out by
availability (no 26.3 Connector) and by robustness. D2 is a build variant of
A/C (how the common module gets Minecraft classes), decided in MDA1a.

**Open build question (Q-MDA3):** compile the common source set against
vanilla with ModDevGradle's NeoForm-only mode or with Fabric Loom's
common/merged jar. Both are plausible because the names are identical; MDA1a
measures configuration time, configuration-cache compatibility and IDE
behavior with both plugins in one build.

## 5. Recommended shared-code architecture

Full proposal: [multiloader-native-architecture.md](../architecture/multiloader-native-architecture.md)
([Proposed]). Summary:

```text
Unified/
  libs/protocol/            plain Java, unchanged (Fabric, NeoForge, Paper)
  libs/settings/            common/ + fabric/ + neoforge/ (one mod id per loader JAR)
  libs/native-bridge/       plain Java FFM loader, only if MDA2 is approved
  mods/qol/                 common/ + fabric/ + neoforge/
  mods/optimizations/       common/ + fabric/ + neoforge/
  mods/server/              common/ + fabric/ + neoforge/
  native/                   Cargo workspace, only when a native feature is approved
  plugins/paper/            unchanged
```

Answers to the brief's questions:

| Question | Answer [Proposed] |
| --- | --- |
| Should the server companion share one common implementation across Fabric and NeoForge? | **Yes.** Its logic already lives in `libs/protocol` (`CompanionEndpoint`, `CompanionConfig`), shared with Paper. `mods/server` keeps only payload registration, lifecycle wiring and one accessor Mixin: a common module plus two adapters of tens of lines each. |
| Can Settings remain a shared JVM library? | **Yes**, as a library *mod* per loader (it registers screens and key mappings, so it cannot be a plain JAR). Its Kotlin core (registry, preferences, screen model) goes to common; screen/key/tick hooks to adapters. Its version contract and "one copy" behavior are re-verified on NeoForge's JarJar. |
| Which parts of the protocol remain pure Java? | **All of it.** `libs/protocol` has no Minecraft or loader import (Verified). Only the `CustomPacketPayload` wrapper classes (`CompanionPayload` in QoL and server) touch Minecraft; they move to each mod's common source set because both loaders carry vanilla payload types. |
| Minimal restructuring? | Per mod, `src/main` is split into `common` and `fabric` **in one change per module**, without renaming packages, mod ids or configuration files; NeoForge is added afterwards. |
| Distribution contract? | Unchanged until a migration plan is approved (`dist/` and `verifyDist` untouched in MDA0). |

## 6. JVM and Rust responsibility boundaries

### 6.1 What Rust-First means here [Proposed]

**Rust is the default language for new native code, and native code is the
default only for work that is computation-heavy, data-parallel or
SDK-bound, measured to benefit end-to-end.** It does not mean "move features
to Rust". Proposed principles, with a suggestion of which become formal
decisions:

| # | Principle | Make it a formal decision? |
| --- | --- | --- |
| P1 | Prefer Rust over C/C++ for any new native code. | **Yes** (language policy) |
| P2 | Minecraft and loader integration (Mixins, events, registries, screens, networking, saves) stays on the JVM. | **Yes** |
| P3 | Kotlin for new JVM code where its ergonomics help; Java for Mixins and stable code; Java at the FFM boundary (method handles, `invokeExact`). | Already the monorepo policy; extend to the boundary rule |
| P4 | No migration of trivial or loader-bound feature code for consistency. | **Yes** |
| P5 | Coarse-grained native calls: batch per frame, per screen open, per tick at most; never per block, pixel, entity or slot. | **Yes**, with the measured costs of §8 as the reference |
| P6 | Minimize copies: data that crosses the boundary every frame lives in native memory (`MemorySegment`) or is passed through critical downcalls. | Guideline |
| P7 | Native failures are isolated: load failures and errors disable only that feature, with a reason; panics never unwind across the ABI. | **Yes** |
| P8 | Every native feature is optional, has a JVM or vanilla fallback, and is off on platforms without a binary. | **Yes** |
| P9 | Never trade server TPS for language purity: no native code on the server thread without a TPS/MSPT benchmark. | **Yes** |
| P10 | Rust adoption is never evidence of a performance gain; only a benchmark against the JVM implementation is. | **Yes** (RN §12 rule) |
| P11 | Native code never touches saves, world IO or locks (vanilla compatibility contract). | Already [Approved] (2026-11-28) |
| P12 | No native graphics library is loaded in a dedicated server process or by a feature unrelated to graphics. | **Yes** |

### 6.2 Responsibility table [Proposed]

| Layer | Language | Owns |
| --- | --- | --- |
| Loader adapters (`fabric/`, `neoforge/`) | Java/Kotlin | Entry points, event and payload registration, metadata |
| Common mod code | Java (Mixins), Kotlin/Java (features) | Features, UI, configuration, Mixins on vanilla classes |
| Shared JVM libraries | Kotlin (Settings), Java (Protocol, native bridge) | Settings model, wire protocol, native library loading and the FFM boundary |
| Native bridge library | Rust (`cdylib`), C ABI | Batched computations; SDK calls; no Minecraft objects, no JVM callbacks |
| Vendor SDKs | C/C++ (AMD, Intel) | Upscaling; reached from Rust or directly through FFM (G §5.2) |

## 7. FFM versus JNI

### 7.1 Options

| Mechanism | Verdict [Proposed] |
| --- | --- |
| **FFM (Java 22+, final)** | **Default.** No C glue, layouts described in Java, `Arena` lifetimes, access-after-close is an exception instead of a crash, `critical(true)` downcalls pass heap arrays without copying (measured §8). Same native-access rules as JNI. |
| JNI (`jni` crate) | Only for an existing JNI library. More glue (`Java_…` symbols, local/global references), same permission model. |
| JNA | **No.** Reflection-based, slowest, and still subject to native-access rules. |
| `jextract`-generated bindings | Useful for **large C headers** (a vendor SDK). For Unified's own narrow ABI, hand-written descriptors (as in the spike) are smaller and reviewable. `jextract` is a separate download (a new tool: needs approval). |
| LWJGL (already in the game) | `Library.loadNative`, `SharedLibrary.getFunctionAddress` and `org.lwjgl.system.JNI` (1,775 static `invoke*` signatures; a Java 25 multi-release variant exists) can call any C function (Verified in `lwjgl-3.4.3.jar`). Calls happen from LWJGL's module, which has native access on both loaders. **Fallback** for the NeoForge native-access problem (§7.4), with caveats: internal-flavored API, fixed signatures, no `Arena` safety. |
| Rust C ABI | The exported surface: `extern "C"`, `#[repr(C)]` or opaque handles, `#[unsafe(no_mangle)]`, every function inside `catch_unwind`. |

### 7.2 Corrected call flow

The brief's flow is right with two corrections: the adapter never passes
Minecraft objects to native code, and graphics work reaches the GPU through
**vanilla's** device rather than a Unified one.

```text
Feature logic (Kotlin/Java, common)
  → converts Minecraft state into plain data (primitive arrays or MemorySegments), batched
  → libs/native-bridge (Java, FFM): loaded once, versioned ABI check, status → exception/fallback
  → Rust cdylib (C ABI, catch_unwind, caller-owned buffers)
  → for graphics only: vendor SDK (C/C++) using VkDevice/VkQueue handles borrowed from vanilla's Vulkan backend
```

### 7.3 Boundary rules [Proposed]

| Topic | Rule |
| --- | --- |
| Native access | Requested by the launcher flag on Fabric (Mojang launcher passes it; Prism does not); on NeoForge see §7.4. Never enabled by Unified globally. |
| Class loaders and modules | The bridge class performs every restricted call, so only its module needs native access. One bridge per mod JAR (no cross-mod sharing of native handles). |
| Library loading | By absolute path from a verified, versioned cache; never `java.library.path`, never the working directory. Loading happens at first use of the feature, never in a mod initializer. |
| Memory ownership | Caller-owned buffers for data; one opaque context per bridge with exactly one destroy function; no native-allocated memory returned to Java. |
| Callbacks | None (no upcalls). An exception in an FFM upcall terminates the JVM (RN §5). |
| Threads | The bridge is confined to its owner thread (client or render thread); the native side starts no threads that outlive a call. |
| Errors | `int32` status codes; thread-local last-error text; argument errors throw, panics disable the feature for the session. |
| Panics | `panic = "unwind"` + `catch_unwind` in every export; an escaping panic aborts the process (Rust ≥ 1.81; RN §5.1 saw SIGABRT). |
| Layout and alignment | Fixed-width integers; no structs by value; when structs are needed, `#[repr(C)]` with explicit alignment and a `StructLayout` mirrored in Java and checked by a size/offset self-test at load. |
| ABI stability | `abi_version()` is the first call; the caller passes its expected version to `context_create`; new functions only with a new version; old symbols kept until the consuming mod drops them. |
| Shutdown | `close()` on client stop: destroy the context, close the library `Arena` (unloads on Linux; Windows keeps a DLL mapped until the process exits). |
| Upgrades | A new library version gets a new cache directory (`<version>-<sha256>`); never overwrite a loaded file (Windows locks it). |
| Two loaders | Fabric and NeoForge run in separate processes; each JAR carries its own native copy; nothing is shared between installations. |

### 7.4 Native access under NeoForge (new finding)

**Verified (JDK 25.0.5.1 and the spike's `layers` scenario, §8.3):** a module
defined in a child `ModuleLayer` gets native access only through
`ModuleLayer.Controller.enableNativeAccess(Module)`, called by code that has
native access itself. `--enable-native-access=ALL-UNNAMED` does not cover it,
and `--enable-native-access=<module>` does not apply to non-boot layers.

**Verified (bytecode of FML `loader-12.0.17.jar`):** FML builds such a layer
for mods and contains no reference to `enableNativeAccess`.

**Inferred:** a NeoForge mod calling FFM or `System.loadLibrary` gets the JDK
warning today on every launcher, and `IllegalCallerException` once the JDK
denies by default (JDK 27.0.1.1 still warns by default; Verified). Options,
to evaluate in MDA2a with a real NeoForge client:

1. Ask NeoForge (upstream) for a supported way to grant native access to mods
   (e.g. a `neoforge.mods.toml` flag). Cleanest; not in Unified's control.
2. Route native calls through LWJGL (§7.1), which has native access.
3. Document a launcher flag. **Does not work** for layer modules (above).
4. Accept JVM-only behavior on NeoForge for native features (they fall back).

**Verified in-game (MDA1a, 2026-12-08, observation only):** in a NeoForge
26.3.0.119 development client launched with
`--enable-native-access=ALL-UNNAMED`, the mod's classes were the named
module `unified_mlspike` in a child layer and
`Module#isNativeAccessEnabled()` returned `false`; on Fabric the same code is
in the unnamed module and returns `true` (§19.4). No native call was made and
no workaround tried; MDA2a decides.

## 8. Native bridge spike results

Spike: [`spikes/native-ffm/`](../../spikes/native-ffm/README.md),
development-only, outside Gradle (since MDA1a its own narrow CI workflow,
§19.10). Contract:
[`abi/unified_spike.h`](../../spikes/native-ffm/abi/unified_spike.h)
(ABI version 1): `abi_version`, `context_create/destroy`, a small operation
(`add_checked`, overflow as an error), two batched operations (`fnv1a64` over
bytes, `luma` from ARGB pixels into a caller buffer), `debug_panic`,
`last_error`.

### 8.1 What ran and what did not

| Part | State |
| --- | --- |
| Java 25 FFM caller (`NativeBridge`), JVM reference, tests, benchmark | **Run** on OpenJDK 25.0.5.1 and Temurin 27.0.1.1 |
| C reference implementation of the ABI (`c/unified_spike.c`, clang 23.1.5) | **Run**: all tests and the benchmark |
| Rust implementation (`rust/`, edition 2024, no dependencies, with unit tests) | **Compiled and tested in MDA1a** (§19.9: 6/6 crate tests, 58/58 FFM tests, one defect fixed). At MDA0 time: **written, not compiled.** No Rust toolchain is installed on this desktop, and installing one (even user-local through `rustup-init`) was not permitted in this session. `./run.sh test rust` runs it once a toolchain exists (Q-MDA9). The C implementation exercises the same C ABI, so every FFM-side result below holds; the Rust-specific panic containment is covered by the earlier fixture (RN §5.1) and the crate's own tests, pending a build. |

### 8.2 Tests (Verified 2026-12-08)

`./run.sh test c`: **57 passed, 0 failed** on JDK 25 and on JDK 27, covering:
known FNV vectors and luma extremes; JVM-versus-native equality for 1 B to
1 MiB inputs and up to 1 Mi pixels on all paths (heap critical, per-call
copy, off-heap); native `NULL` and too-small-buffer errors; overflow as a
recoverable error with its message; operation counting in native state; use
from a second thread rejected; use after close rejected; double close safe;
a reported panic disables the bridge while the JVM continues; missing file,
non-library file and ABI mismatch give `Unavailable` (and the library loads
again afterwards). With `--illegal-native-access=deny` the bridge reports
`Unavailable("native access denied …")` instead of throwing; with no flag,
the JDK prints its restricted-method warning and everything works.

Also observed: `javac -Xlint:all` reports every restricted FFM call as a
`[restricted]` warning, so a module built with `-Werror` (as `libs/protocol`
is) needs `-Xlint:-restricted` scoped to the bridge.

### 8.3 Module-layer probe (Verified, JDK 25.0.5.1)

`./run.sh layers c` loads the spike JAR as automatic module `unified.spike`
in a child layer (FML style):

| Flags | Result |
| --- | --- |
| `--illegal-native-access=deny --enable-native-access=ALL-UNNAMED` | Unavailable (native access denied) |
| `… --enable-native-access=ALL-UNNAMED,unified.spike` | Unavailable (denied) |
| `… ALL-UNNAMED` + launcher calls `Controller.enableNativeAccess` | Loaded |
| Default (`warn`) with `ALL-UNNAMED` | Loaded, with the JDK warning naming module `unified.spike` |
| Deny, launcher itself without native access, calls `enableNativeAccess` | `IllegalCallerException` (the grant must come from a module that has access) |

### 8.4 Benchmark (C reference implementation)

Verified 2026-12-08, `FORKS=5 ./run.sh bench c`: AMD Ryzen 7 5700X, governor
`performance`, OpenJDK 25.0.5.1, `-Xms1g -Xmx1g`, G1, C library built with
clang 23.1.5 `-O2`. Per case: 1 s warm-up, 10 timed iterations of about
200 ms; the table gives the median over 5 JVM forks of each fork's median,
and the fork range. A dependency-free harness, **not JMH** (JMH needs
approval); treat the numbers as indicative.

| Case | Variant | Median | Fork range |
| --- | --- | ---: | --- |
| Load | first `open()` in a fresh JVM (dlopen, 10 downcall handles, context) | 50.6 ms | 49.8–54.8 ms |
| Load | same, including FFM class initialization | 60.3 ms | 59.1–65.9 ms |
| Load | later `open()` in the same JVM (separate run, 3 JVMs × 3 reopens) | 0.5–0.65 ms | — |
| Small call | JVM `Math.addExact` | 1.5 ns | 1.4–1.5 ns |
| Small call | FFM `add_checked` (status + out-pointer) | 11.9 ns | 11.8–12.5 ns |
| FNV-1a 64 B | JVM `byte[]` | 41.2 ns | 40.1–41.4 ns |
| FNV-1a 64 B | FFM, native segment | 61.7 ns | 61.1–67.4 ns |
| FNV-1a 64 B | FFM, heap array through `critical(true)` | 58.5 ns | 58.1–59.3 ns |
| FNV-1a 64 B | FFM, copy into a new native segment per call | 85.2 ns | 84.8–85.6 ns |
| FNV-1a 4 KiB | JVM / FFM native / FFM critical / FFM copy | 3.39 / 3.41 / 3.40 / 3.54 µs | ±0.01 µs |
| FNV-1a 256 KiB | JVM / FFM native / FFM critical / FFM copy | 217.3 / 217.3 / 217.4 / 224.9 µs | ±0.5 µs |
| FNV-1a 16 MiB | JVM / FFM native / FFM critical / FFM copy | 13.94 / 13.93 / 13.93 / 14.89 ms | 13.91–14.90 ms |
| Luma 256 × 256 px | JVM `int[]` → `byte[]` | 74.9 µs | 74.9–75.1 µs |
| Luma 256 × 256 px | FFM native / FFM critical | 21.1 / 21.1 µs | 21.0–21.2 µs |
| Luma 2048 × 2048 px | JVM `int[]` → `byte[]` | 4.82 ms | 4.82–4.83 ms |
| Luma 2048 × 2048 px | FFM native / FFM critical | 1.36 / 1.35 ms | 1.35–1.36 ms |

Reading the numbers:

- **Boundary cost ≈ 10–20 ns per downcall** with status checking; negligible
  for one call per frame or tick, decisive for one call per block, slot or
  pixel (P5).
- **A sequential loop gains nothing.** FNV-1a has a loop-carried dependency;
  C2 and clang produce equivalent scalar code, so JVM and native tie from
  4 KiB up. "Native is faster" is false for this kind of work.
- **A data-parallel loop can gain.** The luma loop was vectorized by clang
  and not by C2 (**Inferred** from the 3.6× ratio; not checked in the
  generated code): native was **3.5× faster** including the boundary. A
  rewritten JVM loop or the incubating Vector API might narrow that; any real
  candidate must be compared against the best JVM version, not the first.
- **Copies matter only for cheap work:** a per-call copy added 7 % at 16 MiB
  and 46 % at 64 B; `critical(true)` heap access and native segments avoid
  it entirely.
- **First use costs ~50–60 ms** in a fresh JVM (method-handle and downcall
  stub generation), later opens ~0.5 ms. Loading in a mod initializer would
  add that to game startup: load on first use (RN §8, startup rule).

### 8.5 Conclusions from the spike

1. A narrow, versioned C ABI with status codes, caller-owned buffers, one
   opaque context and thread confinement is practical from Java 25 FFM
   without any generated bindings or C glue on the Java side.
2. Every load-time failure (missing, corrupt, wrong ABI, missing symbol,
   denied access) can become `Unavailable(reason)`; the JVM keeps running.
3. Panics are containable only on the native side (`catch_unwind`); the
   bridge must treat a reported panic as fatal for the feature.
4. Native code wins only for large, data-parallel batches; per-call cost and
   first-use cost rule out fine-grained or startup-time use.
5. NeoForge needs a separate answer for native access (§7.4, §8.3).
6. Still to run: the Rust build and tests (Q-MDA9), and in-game loading on
   Fabric and NeoForge (MDA2a).

## 9. Vulkan feasibility

Details in G §2–§9 and TD; new facts from this discovery are marked.

| Question | 26.3 answer |
| --- | --- |
| Graphics API | renderpearl frontend with **OpenGL (default) and Vulkan (experimental, "Prefer Vulkan")** backends; GLSL compiled to SPIR-V by shaderc, back to GLSL for OpenGL (G §2) |
| Render thread | One render thread owns all GPU calls (G §8) |
| Passes and world framebuffer | Frame graph (`FrameGraphBuilder`) with targets `main`, OIT `transmittance`/`accumulate`, depth targets; main target `D32_FLOAT` reversed-Z depth (TD §1–§2) |
| UI/HUD | Drawn after the world, depth cleared, own orthographic projection (TD §1) |
| Post-processing | Post chains (`PostChainConfig`, `use_depth_buffer`) |
| Loader hooks | Fabric `LevelRenderEvents` (TD §5); **NeoForge `FrameGraphSetupEvent`, `RenderLevelStageEvent`, `ConfigureMainRenderTargetEvent`, `RegisterRenderPipelinesEvent`** (Verified class names, 26.3.0.119) |
| Third-party renderers | Sodium drives terrain on both backends; Iris has no Vulkan path; VulkanMod has no 26.x build (G §3) |
| Next release | **26.4 is at release candidate 2 (2026-12-07)** (Verified, Mojang version manifest). "Default means Prefer Vulkan" in 26.4 stays **Reported** (G §2.3) |

Goals:

| Goal | Realistic? | Notes [Proposed] |
| --- | --- | --- |
| **A.** Rust accelerates non-render computation; Minecraft keeps its renderer | **Yes**, when a workload exists | Needs only the native bridge. No current candidate (§11). |
| **B.** Isolated effects or post-processing | **Yes, on the JVM first** | Through vanilla's frame graph/post chains in GLSL, both backends, no native code (G option GA). Native code only for a Vulkan-only SDK on vanilla's device (G option GC). |
| **C.** Vulkan backend or renderer replacement | **No** | Vanilla already has a Vulkan backend; a replacement conflicts with Sodium and with Mojang's ongoing work. |

**OpenGL/Vulkan interoperability (§10 of the brief).** This machine exposes
`GL_EXT_memory_object(_fd)`, `GL_EXT_semaphore(_fd)` (radeonsi) and
`VK_KHR_external_memory_fd`, `VK_EXT_external_memory_dma_buf`,
`VK_KHR_external_semaphore_fd`, timeline semaphores (RADV) (Verified,
`glxinfo`/`vulkaninfo`). So a Vulkan SDK *could* process an OpenGL-backend
frame by sharing images and semaphores. Blockers and costs:

| Topic | Assessment |
| --- | --- |
| Device compatibility | Both APIs must run on the same physical GPU (UUID match); hybrid laptops often split them. |
| Driver support | Mesa (radeonsi/RADV, iris/ANV) and NVIDIA support the extensions; Windows Intel and older AMD OpenGL drivers are uneven (**Reported**). |
| Synchronization | Every frame: GL signals a shared semaphore, Vulkan waits, processes, signals back; layout transitions on both sides; easy to get wrong, invisible to vanilla's frame graph. |
| Context ownership | The Vulkan instance/device would be **Unified's own**, a second device on the same GPU (exactly what the brief warns against). |
| Frame latency | At least one extra cross-API sync point per frame. |
| Resize/resolution | Shared images must be re-created and re-imported on every resize or scale change. |
| Render-thread safety | Vulkan submissions from the render thread only, inside GL's frame. |

**Recommendation [Proposed]:** no OpenGL↔Vulkan interop. OpenGL players get
JVM-side effects and spatial upscaling; Vulkan-only SDK features require the
player's "Prefer Vulkan" choice and use **vanilla's** Vulkan device.

## 10. FSR feasibility

| Variant | Requirements | Minecraft provides | Unified would add | Feasible without replacing the renderer? |
| --- | --- | --- | --- | --- |
| **FSR 1** (spatial: EASU + RCAS) | Color at render resolution; UI composited afterwards | Color; GUI drawn after the world | A render-scale main target and two GLSL passes before the GUI | **Yes**, both backends, no native code (G §7, G3) |
| **FSR 2 / 3.1 temporal** | Color, depth, **motion vectors**, **jitter**, exposure (or auto), reactive and transparency masks, history reset, render scale | Depth (reversed Z) only | Jitter (one Mixin), stored matrices, reprojected camera vectors, per-object vectors (entities, particles, water, Sodium terrain), OIT translucency masks | **Partly**: static-scene quality is reachable; full quality needs per-object vectors through Sodium's path (TD §7) |
| **FSR 4 upscaling** (ML) | Same inputs as FSR 3.1; RDNA 4 hardware; FSR SDK 2.x signed DLLs | Same as above | Same, plus SDK loading | Windows only through AMD's DLLs (Kernix-verified FSR SDK 2.4.0, 2026-10-28; latest release, Verified via GitHub API); **no Linux runtime** (Reported in Kernix) |
| **Frame generation** | Swapchain/present control, UI composition, optical flow, pacing | Vanilla owns the surface (`VulkanGpuSurface`) | Replacing present | **No** within this architecture (research only) |
| **Driver/compositor-assisted** | None in the game | — | Nothing | AMD RSR (Windows driver, fullscreen) and Linux `gamescope -F fsr` already apply FSR 1-class upscaling to any game (**Reported**); worth documenting for players before building anything |

SDK facts (from Kernix's verified research, Reported here): FSR SDK 2.4.0
DLLs are Windows PE, binary-only redistribution, no reverse engineering;
the last FSR 3.x with compilable Vulkan code is 3.1.4 (FidelityFX SDK 1.1.4,
MIT), which Kernix builds for Linux with four patches. FSR 4 has no public
source. **Licensing and redistribution are PO decisions** (AGENTS.md: no
licence decisions); no SDK binary was downloaded or bundled in MDA0.

Hardware: the development desktop has an **AMD Radeon RX 9070 (RDNA 4,
gfx1201, RADV, Mesa 26.3.1)**, so FSR 4 is testable on Windows on this
hardware class (dual boot or another disk), FSR 3.1.4 on Linux.

**Verdict [Proposed]:** FSR 1-class spatial upscaling is the realistic first
step (G3). Temporal FSR is a research track gated by motion-vector quality
(G5) and by the PO's decisions on SDK licensing and Vulkan-only scope.

## 11. Feature migration matrix

Classifications [Proposed]. "Native calls" means calls the native version
would need. No feature has a measured bottleneck; none is assigned to Rust.

| Feature | Work it does | Data / frequency | Bottleneck measured? | Loader coupling | Classification |
| --- | --- | --- | --- | --- | --- |
| Food HUD | Draws saturation/exhaustion over the hunger bar | A few floats per frame | No | HUD layer, 2 Mixins | **JVM preferred** |
| Chat Heads | Adds player faces to chat lines | Per chat line; uses vanilla's skin textures (no pixel processing: no `NativeImage` use) | No | Chat Mixins, connection events | **JVM preferred** |
| Keyboard Map | Renders a keyboard with bindings and conflicts | ~100 keys, on screen open/changes | No | Screen, key mappings | **JVM preferred** |
| Target Info | Ray-target description, HUD panel, companion queries | One target per tick; small objects | No | HUD, use-block, networking, accessors | **JVM preferred** (protocol already shared) |
| Sound Control | Per-category/per-sound volumes | Per sound event | No | Sound engine Mixins | **JVM preferred** (audio stays in vanilla/OpenAL) |
| Shulker Preview | Tooltip and slot decorations with contents | ≤ 27 stacks per tooltip | No | Tooltip registration, Mixins | **JVM preferred** |
| Zoom | FOV and mouse sensitivity | Per frame, one float | No | 2 Mixins | **Not worth migrating** |
| Inventory Mouse Tweaks | Click/drag/scroll handling | Per input event; vanilla click packets (server authority) | No | Screen mouse events | **Not worth migrating** (must use vanilla interactions) |
| Inventory Search | Builds a per-screen index of item text, matches per keystroke | ≤ ~100 slots; per keystroke | No | Screen events, Mixin | **Requires further spike only as a pipeline vehicle**; expected JVM-preferred |
| Enhanced Statistics | Aggregates and displays statistics | Hundreds of entries on screen open | No | Stats screen Mixins/accessors | **JVM preferred** |
| Inventory Tabs | Container tabs, server-authoritative switching | Per click | No | Screen, interaction | **Not worth migrating** |
| Fast IP Ping | Skips reverse DNS for literal IPs | Per ping | No (removes network wait) | Mixins | **Not worth migrating** (RN §11) |
| FastQuit | Background save, client returns to title | Per quit; touches saves | No | Mixins | **Never native** (save path, P11) |
| Shared Settings | Configuration model, screen | On screen open/save | No | Screens, key mappings | **JVM/Kotlin preferred** |
| Shared Protocol | Wire codec, budgets, rate limits | Per companion query, small frames | No | None | **Java preferred**; already the Fabric/NeoForge/Paper shared core |

**First native spike candidate [Proposed]:** not a feature. MDA2's first
in-game artifact should be a development-only **native bridge health probe**
mod (the spike ABI) on Fabric and NeoForge, answering the loading, packaging
and native-access questions without touching any player-facing feature. If
the PO still wants a feature-shaped MDA3, the lowest-risk vehicle is the
**Inventory Search matching kernel** (pure function, deterministic,
client-only, trivially testable against the JVM version), with the explicit
expectation that its acceptance criteria will **reject** keeping it (the JVM
loop over ≤ 100 short strings costs microseconds). The first native code
that is *expected* to stay is SDK-bound graphics work (G4/G6).

## 12. CachyOS tooling findings

Read-only inspection, 2026-12-08. This is a **new machine** compared with the
[CachyOS audit of 2026-11-28](../development/cachyos-environment-audit.md)
(a laptop): hostname `desktop-brener`.

| Item | Found | Verdict |
| --- | --- | --- |
| Kernel / distribution | Linux 7.3.8-1-cachyos, CachyOS, Wayland session (XWayland `:0`) | OK |
| CPU / RAM / disk | AMD Ryzen 7 5700X (8C/16T), 31 GiB, `/home` 748 GiB free; CPU governor `performance`, no `sched_ext` scheduler active | OK; record governor in benchmarks |
| GPU / driver | **AMD Radeon RX 9070 (Navi 48, RDNA 4, gfx1201)**, RADV and radeonsi from Mesa 26.3.1, Vulkan 1.4.363, OpenGL 4.6 core, 16 GiB VRAM | Excellent for Vulkan/FSR research |
| JDKs | Temurin 27.0.1.1 (**system default**), OpenJDK 25.0.5.1 (`java-25-openjdk`) | Gradle toolchains select 25 for the build; the default `java` is 27 |
| Kotlin / Gradle | No system Kotlin or Gradle (the wrapper and the Kotlin Gradle plugin provide them) | OK, project-local |
| Rust | **Not installed** at MDA0 (`rustc`, `cargo`, `rustup` absent; no `~/.cargo`). **Installed in MDA1a** (user-local rustup, stable 1.100.1, §19.9) | Needed for MDA2 |
| C toolchain | clang/LLD 23.1.5, glibc 2.44; **no** `cmake`, `ninja`, `mold` | Enough for the C reference; `cmake`/`ninja` only for SDK builds |
| Vulkan tooling | `vulkan-icd-loader` 1.4.363, `vulkan-radeon` (+ lib32), `shaderc` 2026.4, `glslang` 1.4.363, `spirv-tools` 1.4.363; **no** `vulkan-validation-layers`, **no** `vulkan-headers` | Validation layers needed before any native Vulkan experiment |
| Layers present | Mesa device select, Steam overlay and Fossilize | Note: Steam layers can affect measurements |

Packages to add **only when the corresponding milestone is approved**
(nothing was installed):

| Need | Package(s) | When |
| --- | --- | --- |
| Rust toolchain | `rustup` (pacman) then `rustup toolchain install stable --profile minimal -c clippy -c rustfmt`; or the official `rustup-init` into `~/.rustup`/`~/.cargo` without touching shell profiles | MDA2 (or now, for `./run.sh test rust`) |
| Windows cross-build check | `rustup target add x86_64-pc-windows-gnu` + `mingw-w64-gcc` (pacman), for compile-only checks | MDA2 (CI is the real check, §13) |
| Old-glibc Linux builds | A container runtime (`podman`) with a manylinux_2_28/EL8 image, or CI only | MDA2 (RN §9.3) |
| Vulkan validation | `vulkan-validation-layers`, `vulkan-headers` | G4 / MDA5 |
| SDK builds | `cmake`, `ninja` | G6 / MDA6 |

## 13. Windows validation strategy

- **Linux success is not Windows success.** Different C runtime (MSVC),
  DLL search rules, file locking (a loaded DLL cannot be replaced or deleted),
  path rules and drivers.
- **Checkpoints [Proposed]:**
  1. *MDA1:* Fabric and NeoForge JARs are platform-independent; existing
     Gradle CI on `ubuntu-24.04` is enough, plus one manual Windows launch per
     loader before a release (manual QA backlog).
  2. *MDA2:* the native crate gets a CI matrix `ubuntu-24.04` (in an old-glibc
     container) + `windows-latest` (MSVC, `+crt-static`), running
     `cargo test`, clippy, the Java FFM tests against each built library, and
     `dumpbin`/`objdump` checks (exports, glibc ceiling). Kernix's workflow is
     the model (§3.1).
  3. *MDA3:* the in-game health probe runs on real Windows 11 hardware
     (Mojang launcher and Prism) before any native feature ships.
  4. *G4+/MDA6:* GPU validation (validation layers clean, FSR) on real
     Windows hardware with the RX 9070; CI runners have no GPU.
- **QEMU/KVM [Deferred]:** not installed or configured. If ever used: ~8 GiB
  RAM and 64 GiB disk for Windows 11 plus Minecraft, a licensed Windows
  image, TPM 2.0 emulation (swtpm) and Secure Boot firmware. Virtual GPUs
  (virtio-gpu/virgl, Venus) do not provide a representative Vulkan driver, and
  GPU passthrough would need a second GPU or giving up the host's (this
  desktop has one GPU); so a VM is useful for loading/packaging checks only,
  not for Vulkan or FSR validation. Real hardware (dual boot) is preferred.

## 14. Distribution implications

| Option | Assessment [Proposed] |
| --- | --- |
| **Natives embedded in each loader JAR** (`natives/linux-x86_64/`, `natives/windows-x86_64/` + SHA-256 manifest) | **Recommended.** One download per loader; the feature finds its library or reports "unsupported platform". Cost: JAR size (a stripped Rust `cdylib` without dependencies is small; SDK binaries are not). |
| Separate native companion JAR/mod | Only for large SDK binaries (FSR DLLs) where the PO wants them optional or licensed separately. |
| Platform classifiers (`-linux-x86_64.jar`) | Not useful: players and launchers do not pick classifiers. |
| Extraction to a controlled cache | **Required** for embedded natives: `<game dir>/.unified/natives/<mod>/<version>-<sha256>/` or a platform cache dir (Q-VWC1 already open); verify hash after copy, load by absolute path, clean old versions at next start. |
| Existing platform-native mechanisms | LWJGL's `SharedLibraryExtractPath` and the launcher's natives directory belong to Minecraft and its launcher; Unified must not write there. |
| Runtime download | **Never** (brief, RN §9.4). |

- **Fabric vs NeoForge:** the same native files in both JARs; one ABI version;
  the bridge code is common.
- **Version and ABI:** the native library carries the mod's version; its ABI
  version is separate; the manifest records both (Kernix model).
- **Integrity:** hashes protect against corruption and tampering of the
  cache, not against a malicious JAR. Signing (Authenticode for Windows DLLs)
  is a later decision (Q-MDA8).
- **Fallback:** missing library, wrong ABI, denied access, unsupported
  CPU/OS → JVM path or feature inactive with a reason; never a crash at load.
- **`dist/`:** unchanged in MDA0. A future per-loader layout (e.g.
  `dist/fabric/`, `dist/neoforge/`) is a PO decision (Q-MDA6).

## 15. Performance methodology

Builds on RN §12 and Kernix's benchmark rules (§3.3). [Proposed]

| Metric | Tool | When |
| --- | --- | --- |
| Startup time, mod init time | Production-install launch, log timestamps; JFR | Every MDA1 module migration (Fabric must not regress) |
| Native library load time | `System.nanoTime` around `open()` (the spike measures it) | MDA2 |
| JVM heap, allocation rate | JFR (`jdk.ObjectAllocationSample`), `-prof gc` with JMH if approved | MDA2/3 |
| Native memory | `/proc/<pid>/status` RSS minus heap; Native Memory Tracking does not see Rust allocations | MDA2/3 |
| CPU time | JFR execution samples; `perf` on Linux | MDA3 |
| Frame time and pacing | Client game test with JFR, P50/P95/P99/max; vanilla's Tracy integration | Graphics milestones |
| GPU time | Timestamp queries (Kernix model), RenderDoc for inspection | Graphics milestones |
| FFM/JNI call overhead, copies | Spike benchmark (§8.4), JMH if approved | MDA2 |
| Server MSPT | `/tick query`, Spark-like sampling, the SC3 benchmark harness | Any server-side change |
| Native disabled | Same runs with the feature off and with the library absent | Always |

Rules: warmed runs; at least 5 JVM forks for microbenchmarks and 10 runs for
in-game measurements; same machine, JDK, flags, GC, Minecraft and mod set;
CPU governor and background load recorded; median and spread reported;
**acceptance criteria written in the spec before the implementation**; a
migration without a demonstrated end-to-end benefit is reverted.

## 16. Risks and alternatives

| Risk | Impact | Mitigation |
| --- | --- | --- |
| NeoForge native access (§7.4) | Native features unusable or noisy on NeoForge | MDA2a gate; LWJGL fallback; upstream request; JVM fallback |
| Two loaders double the hooks to maintain | Slower Minecraft updates | Small platform interface; common Mixins; drop a loader for a release if it lags (PO policy, Q-MDA5) |
| ModDevGradle and Fabric Loom in one Gradle build | Configuration time, configuration cache, IDE confusion | MDA1a build spike before any module moves |
| Kotlin runtime on NeoForge | Extra player dependency (Kotlin for Forge) | Same model as Fabric Language Kotlin; or keep NeoForge-facing code Java-only (Q-MDA4) |
| Settings one-copy behavior on NeoForge JarJar | Two Settings copies, broken shared screen | Re-run the nesting spike on NeoForge |
| Rust adoption without wins | Complexity with no benefit | P10; acceptance criteria; revert rule |
| Native crash in the player's game | Lost session, possible save damage | P7, P11; no native code in save paths; panic containment |
| FSR licensing and platform limits | Windows-only FSR 4; binary-only DLLs | PO decision before any SDK work; spatial upscaling first |
| Renderer churn (26.4 Vulkan default, renderpearl changes) | Graphics Mixins break | Prefer loader events (NeoForge `FrameGraphSetupEvent`, Fabric `LevelRenderEvents`); JVM-first graphics |

Alternatives considered and not recommended: Architectury (B), Sinytra
Connector (D1), a Unified renderer (goal C), OpenGL↔Vulkan interop, JNA,
GraalVM Native Image (RN §7), an external native process (RN §6).

## 17. Proposed milestones

The brief's ordering, adjusted: the two cheap gates first, native work only
after the NeoForge native-access question is answered, Graphics JVM work in
parallel. Each milestone ends with a PO go/no-go.

| Milestone | Scope | Gate / acceptance |
| --- | --- | --- |
| **MDA0** (this) | Discovery, spike | PO decisions §18 |
| **MDA1a** Build spike | Development-only: one tiny mod (common + Fabric + NeoForge) in a separate build under `spikes/`; Mixin, payload `optional()`, Kotlin for Forge, JarJar | **Done 2026-12-08 (§19)**: both dev clients run the shared code; Mixin, Kotlin for Forge, build times measured; payloads and JarJar not exercised (§19.11) |
| **MDA2a** Native-access gate | Development-only health-probe mod (spike ABI) loaded in-game on Fabric and NeoForge; Mojang-launcher and Prism-style flags; LWJGL fallback tried | Answers §7.4 with evidence; decides whether Rust-First applies to NeoForge |
| **MDA1b** Multi-loader foundation | `libs/settings`, then `mods/optimizations`, `mods/server`, `mods/qol` split into common + fabric, then neoforge added; `dist/` layout per Q-MDA6 | Fabric behavior identical (unit, game tests, manual QA); NeoForge parity checklist; startup not regressed |
| **MDA2b** Native bridge | `libs/native-bridge` (Java FFM), `native/` Cargo workspace, CI Linux (old glibc) + Windows, packaging and cache | Tests on both OSes; load time and overhead recorded; no feature uses it yet |
| **MDA3** First migration (optional) | Only if a candidate with acceptance criteria exists (§11) | Benchmark wins end-to-end or it is reverted |
| **G1–G3** (parallel to MDA2/3) | Graphics module, first JVM pass, render scale + spatial upscaling (G §10) | As in G |
| **MDA5 / G4–G5** | Native Vulkan interop on vanilla's device; temporal data research | Validation layers clean; Windows + Linux |
| **MDA6 / G6** | FSR SDK integration | Only with motion vectors (G5) and licence approval |
| **MDA4** Broader adoption | Per feature, per benchmark | Ongoing, case by case |

## 18. Product Owner decisions required

| ID | Decision | Recommendation |
| --- | --- | --- |
| **Q-MDA1 [Approved 2026-12-08]** (direction; MDA1a brief) | Approve option C (common + thin adapters, Unified-owned platform interface, no Architectury runtime dependency)? | Yes |
| **Q-MDA2 [Approved 2026-12-08]** (QoL, Optimizations, server companion; Settings and Protocol stay shared libraries) | Which modules get NeoForge versions: QoL, Optimizations, Server, Settings (all)? Paper and Protocol stay as they are. | All four |
| **Q-MDA3 [Approved 2026-12-08]** (Loom; MDA1b brief, §20.1) | Common compilation through ModDevGradle (NeoForm mode) or Fabric Loom; decided by MDA1a measurements? | Loom (§19.7) |
| **Q-MDA4 [Approved 2026-12-08]** (Kotlin for Forge preferred, subject to compatibility; compatible per §19.5; Q-MDA15) | Kotlin on NeoForge: depend on Kotlin for Forge (as Fabric depends on Fabric Language Kotlin)? | Yes, mirror Fabric |
| **Q-MDA5 [Open]** | Release policy when one loader lags behind a Minecraft update: ship the other alone? | Yes, per module |
| **Q-MDA6 [Open]** | `dist/` layout and artifact names per loader (e.g. `unified-qol-fabric-…`, `unified-qol-neoforge-…`)? | Per-loader names, same version. *Superseded 2026-12-08 by Q-U3 (flat universal `dist/`, [R0.1](universal-jar-feasibility.md#20-product-owner-decisions)).* |
| **Q-MDA7 [Open]** | Adopt principles P1–P12 (§6.1) as formal decisions? | Yes |
| **Q-MDA8 [Open]** | Native packaging: embedded natives + verified cache (§14); signing later? | Yes |
| **Q-MDA9 [Approved 2026-12-08]** (user-local; installed, §19.9) | Install a Rust toolchain on the desktop now (to compile and test the spike's Rust crate) or at MDA2? | Now, user-local `rustup` |
| **Q-MDA10 [Approved 2026-12-08] for MDA1a only**; MDA2a [Open] | Run MDA1a and MDA2a (both development-only) next, in that order? | Yes |
| **Q-MDA11 [Open]** | Native features on NeoForge if MDA2a confirms the module-layer restriction: LWJGL routing, upstream request, or JVM-only on NeoForge? | Decide with MDA2a evidence |
| **Q-MDA12 [Open]** | Is a feature-shaped MDA3 wanted at all, given no feature has a measured bottleneck? | Skip until a real workload exists |
| **Q-MDA13 [Open]** | May Kernix's FSR 3.1.4 Linux build approach be reused for Unified (licence and ownership)? | PO decision |

Existing open questions that this discovery informs: Q-RN1 (language policy;
§6 refines it), Q-RN2 (launcher flags; §7.4 adds NeoForge), Q-RN3 (CPU
baseline), Q-RN4 (N1 spike; superseded by MDA2a), Q-G2, Q-G4 (FSR scope),
Q-VWC1 (cache location).

## 19. MDA1a: NeoForge build and runtime feasibility (2026-12-08)

Brief "MDA1a: NeoForge Build & Runtime Feasibility", started at `0db608e`.
**Development-only feasibility spike**, not the migration: no production
module, build file, mod id, version, `dist/` entry or Fabric/Paper behavior
changed. Code: [`spikes/multiloader/`](../../spikes/multiloader/README.md)
(new) and [`spikes/native-ffm/`](../../spikes/native-ffm/README.md) (Rust
now compiled). A smoke test in a development client is **not** evidence of
production NeoForge compatibility (§19.11).

### 19.1 Product Owner directions recorded with the MDA1a brief

Stated by the PO in the MDA1a brief (2026-12-08); recorded, not inferred:

| Direction | Status | Affects |
| --- | --- | --- |
| Common source + thin loader adapters is the architectural direction | **[Approved 2026-12-08]** (direction; build details still [Proposed]) | Q-MDA1 |
| NeoForge support is intended for QoL, Optimizations and the server companion; Settings and Protocol remain shared libraries | **[Approved 2026-12-08]** | Q-MDA2 |
| Kotlin may be used on NeoForge; Kotlin for Forge initially preferred, subject to compatibility checks | **[Approved 2026-12-08]**, conditional on §19.5 | Q-MDA4 |
| Rust-First does not require every feature to use Rust | **[Approved 2026-12-08]** (consistent with P1–P12, which stay [Proposed] as a set, Q-MDA7) | §6.1 |
| Native access on NeoForge remains unresolved; MDA1a must not work around it | **[Open]** (MDA2a) | Q-MDA11 |
| Existing Fabric and Paper behavior must be preserved | **[Approved 2026-12-08]** | all |
| User-local Rust toolchain install (no sudo, no system packages) | **[Approved 2026-12-08]**, done (§19.9) | Q-MDA9 |
| Run MDA1a now; MDA2a and the production migration need further approval | **[Approved 2026-12-08]** for MDA1a only | Q-MDA10 |

### 19.2 Toolchain (Verified 2026-12-08)

| Component | Version | Source / note |
| --- | --- | --- |
| NeoForge | `26.3.0.119` (stable, 2026-12-02) | latest in maven.neoforged.net `net/neoforged/neoforge/maven-metadata.xml`; unchanged since MDA0 |
| FancyModLoader | `12.0.17` | used by NeoForge 26.3.0.119 (`loader-12.0.17.jar` in the run); FML `13.0.0` (2026-11-21) exists but is not the 26.3 loader |
| ModDevGradle | `2.0.149` (2026-11-26) | latest release; plugin `net.neoforged.moddev` |
| NeoForm | `26.3-1` | latest 26.3 build (`26.4-rc-2-1`, 2026-12-07, is for 26.4) |
| NeoForm Runtime (NFRT) | `2.0.31` | resolved by ModDevGradle 2.0.149 |
| Java | OpenJDK 25.0.5.1 (game, compile, NFRT) | MDG starts NFRT on a **Java 21** toolchain by default; with only JDK 25 and 27 installed, `downloadAssets` failed until the spike pointed `NeoFormRuntimeTask.javaExecutable` at Java 25 (works) |
| Gradle | 9.9.2 (root wrapper) | Loom 1.19.4 and MDG 2.0.149 load side by side from one `pluginManagement` block |
| Kotlin for Forge | `6.5.0` (2026-11-19) | `kotlinforforge-neoforge` from thedarkcolour.github.io/KotlinForForge; its `kotlinforforge` mod declares `minecraft [1.21.9,26.4)`: **26.3 support Verified** (MDA0 had Inferred) |
| Kotlin | 2.4.21 (compiler and runtime) | KFF 6.5.0 nests `kotlin-stdlib`/`-reflect` 2.4.21, coroutines 1.11.0, serialization 1.12.0: same Kotlin as Fabric Language Kotlin 1.14.2+kotlin.2.4.21 |
| Mixin | `net.fabricmc:sponge-mixin:0.17.5+mixin.0.8.7` | identical on both loaders (Fabric Loader 0.20.1 metadata; NeoForge userdev `config.json`) |
| MixinExtras | `0.5.5` | `mixinextras-fabric` (Fabric Loader 0.20.1) and `mixinextras-neoforge` (NeoForge 26.3.0.119 userdev): same version on both |
| Fabric side | Loom 1.19.4, Loader 0.20.1, Fabric API 0.166.2+26.3, FLK 1.14.2+kotlin.2.4.21 | unchanged; read from the root `gradle.properties` |
| Rust | rustup 1.29.3; `rustc`/`cargo` 1.100.1 (2026-11-25), LLVM 23.1.5, host `x86_64-unknown-linux-gnu` | §19.9 |

### 19.3 Spike organization and commands

Layout, purpose of each project and commands:
[`spikes/multiloader/README.md`](../../spikes/multiloader/README.md). In short:
shared sources in `common/src/main` compiled by **two** interchangeable
projects (`common-mdg`: ModDevGradle NeoForm-only mode; `common-loom`: Loom
with only the `minecraft` dependency), a loader-independent Kotlin project
(`plain`), the `fabric` and `neoforge` adapters (which package the chosen
common classes and `plain`), and a read-only `settings-probe`. Mod id
`unified_mlspike`; game runs only in `fabric/run/` and `neoforge/run/`.

```sh
./gradlew -p spikes/multiloader build [-Pspike_common=loom]
spikes/multiloader/check-server-safe.sh
./gradlew -p spikes/multiloader :neoforge:runClient    # closes itself; writes run/unified_mlspike-report.txt
./gradlew -p spikes/multiloader :fabric:runClient
PATH="$HOME/.cargo/bin:$PATH" spikes/native-ffm/run.sh test rust
```

### 19.4 Test evidence (Verified 2026-12-08, CachyOS, RX 9070, Wayland)

| Check | Result |
| --- | --- |
| Compilation: `common-mdg`, `common-loom`, `plain`, `fabric`, `neoforge`, `settings-probe` | **Passed** (`build`, both `spike_common` values) |
| Unit tests (`plain`) | **Passed**, 2/2 |
| Static dedicated-server check (`check-server-safe.sh`): side-independent entry points, platform classes and shared common code reference no `net/minecraft/client`, Fabric client API or NeoForge client API | **Passed**, 10/10 classes; positive control: the client classes do show those references |
| NeoForge 26.3.0.119 **development client** startup, mod discovery, both entry points, shared Kotlin and Java code, configuration read, two Mixins, client tick listener, shutdown listener | **Passed** (common from `common-mdg` and from `common-loom`) |
| Fabric development client, same code | **Passed** (both common variants) |
| Clean shutdown, no world | **Passed**: `shutdown=clean`, `client.world_loaded=false`, Gradle exit 0; `saves/` empty |
| Dedicated server start | **Not run**: needs EULA acceptance; replaced by the static check |
| Production-style NeoForge install (installer profile, KFF and the spike from `mods/`, JarJar) | **Not run** (§19.11) |
| Interactive manual QA | **Not applicable** to the spike; NeoForge parity QA belongs to MDA1b |

Report written by the shared code on each loader (`run/unified_mlspike-report.txt`, common compiled by `common-mdg`):

| Key | Fabric | NeoForge |
| --- | --- | --- |
| `config.label` | `default` (file created) | `edited-by-mda1a` (edited file read back) |
| shared code module / layer / class loader | unnamed / — / `knot` | **`unified_mlspike`** (automatic named module) / **child layer** / `TRANSFORMER` |
| `plain` (packaged in the mod) | unnamed / `knot` | `unified_mlspike` / child layer / `TRANSFORMER` |
| Kotlin stdlib (dev run) | unnamed / `knot` | unnamed / **`app`** class loader |
| shared code `Module#isNativeAccessEnabled` | `true` | **`false`** |
| JVM native-access arguments | `--enable-native-access=ALL-UNNAMED` | `--enable-native-access=ALL-UNNAMED` |
| Thread that ran common init | `Render thread` | `modloading-worker-0` (parallel mod construction) |
| Screens seen / Mixin | Title screen at client tick 20; `TitleScreen` and `Screen#init` Mixins applied | Title screen at client tick 0; both Mixins applied |
| Client ticks before the self-requested stop | 80 | 60 |

### 19.5 Kotlin findings

- **Kotlin for Forge 6.5.0 works** with NeoForge 26.3.0.119: the
  `kotlinforforge` mod loads, and the shared Kotlin `object`s, companion
  objects and `KotlinVersion.CURRENT` (2.4.21) run on NeoForge. The spike uses
  the plain `javafml` loader with Java entry classes (as QoL's Fabric
  entry point is Java); KFF's own language loader (`kfflang`, `FMLModType:
  LIBRARY`) is not needed for that.
- **No Kotlin version change:** KFF 6.5.0 bundles exactly Kotlin 2.4.21, the
  version the repository compiles with and FLK provides. A future Kotlin bump
  must wait until **both** FLK and KFF ship it.
- **Runtime is provided, never bundled:** the spike sets
  `kotlin.stdlib.default.dependency=false` and compiles with `compileOnly`
  stdlib; players install KFF on NeoForge as they install FLK on Fabric.
  KFF also brings coroutines 1.11.0 and kotlinx.serialization 1.12.0, which
  Unified does not use.
- **Class loading differs between dev and production (Inferred for
  production):** in the MDG dev run, Gradle resolves KFF's POM dependencies,
  so `kotlin-stdlib` sits on the class path and loads in the **app** class
  loader as an unnamed module; in a production install it comes from KFF's
  `META-INF/jarjar` and loads inside FML's layers. Kotlin worked in the dev
  run either way; a production-style launch must confirm it (§19.11).
- **Settings compatibility:** the Settings library itself was not loaded on
  NeoForge. `settings-probe` compiled the **8 of 13** production Settings
  files that reach no Fabric API, unchanged, against vanilla 26.3 (35
  classes). The other 5: `UnifiedSettingsClient` (the Fabric adapter itself:
  tick, screen, keyboard and key-mapping hooks), `WorkspacePreferences`
  (only `FabricLoader.getConfigDir`), `ProviderRegistry` (Fabric entrypoint
  discovery for `unified-settings` providers), and two files that use those
  two. So Settings needs a config-directory seam and a provider-discovery
  seam (NeoForge has no entrypoint mechanism: providers would register
  through an explicit call or `ModList` scan) plus the adapter.
- **Dev-only nuisance:** KFF 6.5.0 still declares `logoFile`; NeoForge
  26.3.0.119 turns that into a loading-warning screen **in development only**
  (`LogoFileWarningsHandler` returns early when `FMLEnvironment.isProduction()`;
  hidden with `-Dneoforge.warnings.logofile.hide=true`).

### 19.6 Mixin findings

- **One Mixin configuration and the same Mixin classes, compiled once, apply on
  both loaders**: `unified_mlspike.mixins.json` is referenced from
  `fabric.mod.json` (`mixins`) and from `neoforge.mods.toml` (`[[mixins]]`).
  No refmap is generated or needed (unobfuscated 26.3; NeoForge logs "No
  refMap loaded" and injects by Mojang names).
- **Neither compiler validates Mixin targets.** A first attempt targeted
  `Minecraft#setScreen`, which does not exist in 26.3 (it compiled under both
  common variants); NeoForge then failed at load with a critical
  `InvalidInjectionException` (`defaultRequire: 1`) and stopped on the error
  screen. Production Mixins therefore need an applied-in-game check **per
  loader** (QoL's Fabric game tests do this for Fabric today).
- **MixinExtras 0.5.5** ships with both loaders, so the 7 production files
  that use it (QoL 5, Optimizations 2) can live in common, compiled against
  `mixinextras-common` (compile-only; to verify in MDA1b).
- Common Mixin classes are transformed into the mod's own module on NeoForge
  (`TRANSFORMER` loader); the `@Mixin` package must stay inside the mod JAR.

### 19.7 Common-code compilation compared

| Criterion | A. ModDevGradle NeoForm-only (`common-mdg`) | B. Loom, `minecraft` only (`common-loom`) | C. Loader-independent JVM module (`plain`) |
| --- | --- | --- | --- |
| Applies to | Minecraft-facing shared code | Minecraft-facing shared code | Code without Minecraft (protocol-style logic, parsers, models) |
| Build script (spike) | 25 lines; one `neoFormVersion` | 23 lines; one `minecraft` dependency | 18 lines; plain Kotlin |
| Correctness | Compiles; runs on both loaders | Compiles; runs on both loaders | Compiles, tests, runs on both |
| Output | — | **Identical Java bytecode** to A; Kotlin classes differ only by the Kotlin module name (`internal` mangling, `.kotlin_module`), which follows the Gradle project name | — |
| First setup on a clean cache | NFRT decompiles and recompiles vanilla (7,301 sources): **64.7 s**, then again with NeoForge patches for the adapter (**77.6 s**); 859 MB in `~/.gradle/caches/neoformruntime` incl. 476 MB assets | Loom's Minecraft jars (already cached here by the production build) | none |
| `clean` + both loader JARs (warm caches) | 2.5–2.9 s (MDG re-extracts its Minecraft artifacts into `build/`) | **1.5–1.8 s** | — |
| Edit one common file → both loader JARs | 0.56–0.57 s (1.5 s first) | 0.54–0.75 s | — |
| No-op both JARs | 0.39–0.41 s | 0.39–0.59 s | — |
| Dev-run grouping | MDG `mods { sourceSet(...) }` accepts any project's source set | Loom `sourceSet("main", ":path")` **requires the other project to be a Loom project** (`loomExportedClasspath`); the `SourceSet` overload accepted `common-mdg` but not the plain Kotlin `:plain` | Not groupable into the Fabric mod by Loom (above); works as a class-path library in dev and is copied into both JARs |
| Mixin compilation | `compileOnly` sponge-mixin; no refmap | same | n/a |
| Dependency resolution | Vanilla libraries from the NeoForm config | Vanilla libraries from Mojang's metadata | Kotlin stdlib compile-only |
| Class-loading conflicts | None observed: adapters take class **directories**, not the common project's dependencies | Same; Loom adds `Fabric-*` manifest attributes to the common JAR, which the loader JARs do not copy | None |
| IDE import | **Not measured** (no IDE on this machine). Inferred: the two common projects index the same sources against two Minecraft artifacts; one common project per mod avoids that | | |

Configuration of the whole spike (both plugins, 7 projects), warm daemon, no
configuration cache: **0.52 s** (the production root build: 0.85–0.91 s);
configuration-cache hit 0.39 s. First configuration with downloads: 48 s.
Both `build` and `runClient` store and reuse configuration-cache entries.

**Recommendation for MDA1 [Proposed]: B for Minecraft-facing common code
(a Loom project with only `minecraft`, compile-only Mixin, MixinExtras and
Kotlin stdlib), ModDevGradle only in the `neoforge` adapter projects, and C
(plain JVM modules) only where code has no Minecraft dependency, as
`libs/protocol` already is.** Reasons: identical bytecode to A; every
production module is already a Loom project, so splitting `src/main` into
`common` + `fabric` stays inside one plugin and keeps the Fabric baseline's
compile classpath; Loom's native source-set grouping works between Loom
projects; no NeoForm decompile for common; faster clean builds. A remains a
valid fallback (MultiLoader-Template style) if IDE import shows problems.
Set the Kotlin `moduleName` explicitly per mod so `internal` names do not
depend on the Gradle project name.

### 19.8 Loader API seam

The prototype seam is two interfaces in common
(`SpikePlatform`: `loaderName`, `configDir`, `gameDir`, `isModLoaded`;
`SpikeClientHooks`: `onClientTick`, `onClientStopping`), 28 lines. Adapters:
Fabric 39 lines (3 classes), NeoForge 55 lines (3 classes).

| Seam | Fabric | NeoForge | Stays common |
| --- | --- | --- | --- |
| Side-independent init | `ModInitializer` (`main`) | `@Mod(id)` constructor | `SpikeCommon.init` (idempotent, synchronized) |
| Client init | `ClientModInitializer` (`client`) | `@Mod(value = id, dist = Dist.CLIENT)` constructor | `SpikeClient.init` |
| Config and game directory | `FabricLoader#getConfigDir/getGameDir` | `FMLPaths.CONFIGDIR/GAMEDIR` | file format, defaults, parsing (`plain`) |
| Mod presence | `FabricLoader#isModLoaded` | `ModList#isLoaded` | — |
| Client tick | `ClientTickEvents.END_CLIENT_TICK` | `NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post)` | tick logic |
| Client stopping | `ClientLifecycleEvents.CLIENT_STOPPING` | `GameShuttingDownEvent` | shutdown logic |
| Vanilla hooks | Mixin | Mixin (same classes) | all Mixins |

Findings: explicit `addListener` in the constructor works (no
`@EventBusSubscriber` scanning); **NeoForge constructs mods on parallel
`modloading-worker` threads**, so shared initialization must be thread-safe
and must not assume the render thread (Fabric's client entry point runs on
it). The remaining Unified seams (screens, HUD layers, tooltips, key
mappings, payloads with `optional()`, server lifecycle) are mapped in §4.2
and were not exercised by the spike. No framework, event bus or service
loader was needed.

### 19.9 Rust FFM results

- **Install (Verified):** official `rustup-init` (sh.rustup.rs, downloaded
  then run) with `-y --profile minimal --default-toolchain stable
  --no-modify-path`, user-local in `~/.rustup` and `~/.cargo`; no sudo, no
  system package, no shell profile change. rustup 1.29.3, stable
  `rustc 1.100.1 (20ddd0171 2026-11-25)`, `cargo 1.100.1`, LLVM 23.1.5,
  host `x86_64-unknown-linux-gnu`; components `cargo`, `rust-std`, `rustc`.
- **Compilation:** the MDA0 crate compiled **unchanged on the first attempt
  with zero warnings** (edition 2024, `#[unsafe(no_mangle)]`, release profile
  with fat LTO). Exports: the 9 `unified_spike_*` symbols only; `NEEDED`
  `libgcc_s.so.1`, `libc.so.6`, `ld-linux-x86-64.so.2`; highest glibc symbol
  version `GLIBC_2.34`. 4.5 MB with line tables, 318 KiB stripped (C: 16 KiB).
- **Tests:** crate unit tests **6/6**; Java FFM tests **58/58** against the
  Rust library on JDK 25.0.5.1 and JDK 27.0.1.1 (the C library's 57 plus the
  Rust-only panic test: a Rust panic becomes `ERR_PANIC`, the bridge disables
  itself, the JVM continues); denied native access **1/1** (`Unavailable`);
  no flag: JDK warning, 58/58. C reference re-run: 57/57, 1/1.
- **Defect found and fixed (spike only):** the first Rust benchmark showed
  `add_checked` at ~19 ns versus ~12 ns for C. The disassembly showed a heap
  allocation and free on **every** call, success included: `checked_add(b)
  .ok_or((ERR_OVERFLOW, "int32 overflow".to_owned()))` builds the error
  message eagerly. Changed to `ok_or_else` (one line, commented); no other
  eager allocation exists on a success path. Clippy has a lint for this
  pattern (`or_fun_call`; Clippy is not installed here, so not run): MDA2b's
  native CI should run Clippy with it enabled (Q-MDA18).
- **Benchmark** (5 forks each, same JVM caller, machine idle, governor
  `performance`; first-pass Rust numbers were taken while Gradle was
  compiling and are discarded):

| Case | Variant | Rust median (fork range) | C median (fork range) |
| --- | --- | ---: | ---: |
| load | first open (dlopen, lookups, context) | 50.40 ms (49.73 ms – 56.39 ms) | 49.44 ms (49.23 ms – 49.97 ms) |
| load | first open incl. FFM class init | 59.85 ms (58.97 ms – 65.61 ms) | 58.67 ms (58.56 ms – 59.37 ms) |
| call | jvm Math.addExact | 1.5 ns (1.4 ns – 1.5 ns) | 1.5 ns (1.4 ns – 1.5 ns) |
| call | ffm add_checked | 12.3 ns (12.2 ns – 12.5 ns) | 11.8 ns (11.8 ns – 12.1 ns) |
| fnv1a64 64 B | jvm byte[] | 41.1 ns (41.1 ns – 41.2 ns) | 41.1 ns (41.1 ns – 41.2 ns) |
| fnv1a64 64 B | ffm off-heap (no copy) | 62.3 ns (62.3 ns – 62.3 ns) | 61.6 ns (61.6 ns – 61.7 ns) |
| fnv1a64 64 B | ffm heap critical (no copy) | 59.4 ns (59.4 ns – 59.5 ns) | 58.6 ns (58.1 ns – 58.7 ns) |
| fnv1a64 64 B | ffm copy per call | 85.5 ns (85.3 ns – 85.7 ns) | 85.3 ns (84.8 ns – 86.1 ns) |
| fnv1a64 16777216 B | jvm byte[] | 13.91 ms (13.91 ms – 13.91 ms) | 13.91 ms (13.91 ms – 13.92 ms) |
| fnv1a64 16777216 B | ffm off-heap (no copy) | 13.91 ms (13.91 ms – 13.91 ms) | 13.91 ms (13.91 ms – 13.91 ms) |
| fnv1a64 16777216 B | ffm heap critical (no copy) | 13.91 ms (13.91 ms – 13.91 ms) | 13.91 ms (13.91 ms – 13.91 ms) |
| fnv1a64 16777216 B | ffm copy per call | 14.76 ms (14.73 ms – 14.82 ms) | 14.79 ms (14.71 ms – 14.79 ms) |
| luma 65536 px | jvm int[] | 74.89 µs (74.87 µs – 74.91 µs) | 74.89 µs (74.85 µs – 74.92 µs) |
| luma 65536 px | ffm off-heap (no copy) | 21.06 µs (21.04 µs – 21.09 µs) | 21.06 µs (21.04 µs – 21.10 µs) |
| luma 65536 px | ffm heap critical (no copy) | 21.03 µs (21.03 µs – 21.05 µs) | 21.04 µs (21.03 µs – 21.05 µs) |
| luma 4194304 px | jvm int[] | 4.82 ms (4.82 ms – 4.82 ms) | 4.82 ms (4.81 ms – 4.82 ms) |
| luma 4194304 px | ffm off-heap (no copy) | 1.35 ms (1.35 ms – 1.35 ms) | 1.35 ms (1.35 ms – 1.35 ms) |
| luma 4194304 px | ffm heap critical (no copy) | 1.35 ms (1.35 ms – 1.35 ms) | 1.35 ms (1.35 ms – 1.35 ms) |

Rust and C are now equal within noise on every case (the largest gap is 0.5 ns on a
12 ns downcall; Inferred: the guard's larger stack frame, not investigated), so the MDA0
conclusions (§8.5) hold for Rust unchanged: ~12 ns per call, no gain for a
sequential loop (FNV-1a ties the JVM), 3.6× for a vectorizable pixel loop,
~50–60 ms for the first load in a fresh JVM. Before the fix, Rust
`add_checked` measured 19.2 ns (range 19.1–29.8 ns, taken under build load).
Raw files: `spikes/native-ffm/build/bench-{rust,c}-mda1a.log` (not committed).

### 19.10 CI implications [Proposed]

Added now (focused, development-only): `spike-multiloader.yml`
(`spikes/multiloader/**`) and `spike-native-ffm.yml` (`spikes/native-ffm/**`:
Rust tests on Linux and **Windows MSVC**, Java FFM tests on Linux), both
excluded for Markdown and never triggered by root build files; rows added to
the trigger matrix ([monorepo.md CI](../architecture/monorepo.md#ci)). For
MDA1b and later:

| Target | Proposal |
| --- | --- |
| Fabric on Linux | Each module workflow keeps its paths; its `build` covers `common` + `fabric` (unit tests, Fabric game tests stay local) |
| NeoForge on Linux | Same workflow, a second job (or matrix entry) building `neoforge`; cache `~/.gradle/caches/neoformruntime` through `setup-gradle` (first NFRT setup ≈ 2.5 min) |
| Shared code | Lives inside each module, so the module's path filter already covers it; Settings/Protocol propagation rules stay as in monorepo.md |
| Native Rust on Linux | Separate `native.yml` on `native/**`: Clippy, `cargo test`, release build in an old-glibc container, Java FFM tests |
| Native Rust on Windows | Same workflow, `windows-2025` MSVC job: `cargo test`, release DLL; Java FFM tests once `run.sh` has a Windows equivalent |
| Paper plugin | Unchanged (`paper.yml`) |
| Documentation-only commits | Still trigger nothing (`'!**/*.md'` in every list; checked by `ci-triggers`) |

### 19.11 Remaining NeoForge limitations

1. **Native access (for MDA2a, observation only):** in a real NeoForge
   26.3.0.119 client, the mod's classes are the named module
   `unified_mlspike` in a child layer with `isNativeAccessEnabled() == false`,
   although the JVM had `--enable-native-access=ALL-UNNAMED`. This is the
   §7.4 mechanism observed in-game. Not worked around (MDA2a).
2. **Production-style launch untested** (done in MDA1b, §20.2–§20.4, except
   Settings/Protocol nesting with JarJar): installer profile, KFF and the mod
   JAR from `mods/`, Kotlin loaded from KFF's JarJar (§19.5), Settings and
   Protocol nested through NeoForge JarJar ("one copy" behavior, §4.3).
3. **Dedicated server** not started (EULA); static check only.
4. **Networking** (`optional()` payloads, vanilla/Paper servers) not
   exercised.
5. **IDE import** not measured.
6. **Tooling quirks:** MDG's NFRT needs a Java 21 toolchain unless
   overridden; NFRT's asset download hung once on a single connection (no
   progress for 10 minutes; killed, the retry completed); MDG keeps a second
   asset cache (476 MB) next to Loom's; Loom 1.19.4 deprecates the
   `RunConfigSettings` API the production build scripts also use.
7. **Dev-only screens:** KFF's `logoFile` warning (above) and vanilla's
   accessibility onboarding in a fresh game directory.

### 19.12 Recommended MDA1 production structure [Proposed]

As §2 of the [architecture proposal](../architecture/multiloader-native-architecture.md#2-target-layout),
now with the build choice from §19.7:

```text
mods/<mod>/common/     Loom, minecraft only; compileOnly sponge-mixin, mixinextras-common, kotlin-stdlib
mods/<mod>/fabric/     Loom; FLK; packages ../common classes; fabric.mod.json; include(Settings, Protocol)
mods/<mod>/neoforge/   ModDevGradle; KFF; packages ../common classes; neoforge.mods.toml; jarJar(Settings, Protocol)
libs/settings/{common,fabric,neoforge}   seams: config directory, provider discovery, client hooks
libs/protocol/         plain Java, unchanged
```

Order for MDA1b: `libs/settings` (smallest, Kotlin, already measured by the
probe), `mods/server`, `mods/optimizations`, `mods/qol`; each split first
(Fabric only, behavior identical, game tests green), NeoForge added after.

### 19.13 Decisions required for MDA1

| ID | Decision | Recommendation |
| --- | --- | --- |
| **Q-MDA3 [Approved 2026-12-08]** (§20.1) | Common compilation: Loom `minecraft`-only project (B) or ModDevGradle NeoForm-only (A)? | **B** (§19.7) |
| **Q-MDA14 [Approved 2026-12-08]** (§20.1) | Make a production-style NeoForge launch (official installer into a disposable directory, KFF and the spike from `mods/`, no EULA needed for a client) the first MDA1b gate? | Yes |
| **Q-MDA15 [Approved 2026-12-08]** (§20.1) | Require Kotlin for Forge 6.5.0+ as a NeoForge dependency (players install it, as FLK on Fabric), accepting its dev-only `logoFile` warning? | Yes |
| **Q-MDA16 [Approved 2026-12-08]** (§20.1) | Keep `spikes/multiloader`, `spikes/native-ffm` and their two CI workflows until MDA1b/MDA2b replace them, then delete them? | Yes |
| **Q-MDA17 [Approved 2026-12-08]** (§20.1) | Add a per-loader "all Mixins applied" check to MDA1b's acceptance criteria (compile time does not catch missing targets, §19.6)? | Yes |
| **Q-MDA18 [Approved 2026-12-08]** (§20.1) | Pin the Rust toolchain (`rust-toolchain.toml`) and require Clippy in native CI from MDA2b? | Yes |

Approved with the MDA1b brief (§20.1). Still open from §18: Q-MDA5 (release when one loader lags), Q-MDA6 (`dist/`
layout per loader), Q-MDA7, Q-MDA8, Q-MDA11 (MDA2a), Q-MDA12, Q-MDA13.

## 20. MDA1b: production-style NeoForge validation (2026-12-08)

Brief "MDA1b: Production-Style NeoForge Validation", started at `65a11ef`.
Still a **development-only feasibility milestone**: no production module,
build file, mod id, version, `dist/` entry or Fabric/Paper behavior changed;
`libs/settings` is only read. Code: [`spikes/multiloader/`](../../spikes/multiloader/README.md)
(`packaged/`, `settings-seams/`, the Mixin verifier). Every game run used a
disposable directory under `spikes/multiloader/packaged/run/`, in the
background on the secondary display; nothing was installed into the PO's
launcher profiles or `~/.minecraft`.

### 20.1 Decisions approved by the Product Owner with the MDA1b brief

Recorded as stated in the brief (2026-12-08), not inferred. They are **not**
an authorization to migrate production modules.

| ID | Decision | Status |
| --- | --- | --- |
| Q-MDA3 | Shared JVM common code compiled with Fabric Loom (`minecraft` dependency only) | **[Approved 2026-12-08]** |
| Q-MDA14 | A production-style NeoForge launch is the first MDA1b gate | **[Approved 2026-12-08]** |
| Q-MDA15 | NeoForge artifacts that use Kotlin require Kotlin for Forge 6.5.0 or a demonstrably compatible successor | **[Approved 2026-12-08]** |
| Q-MDA16 | Keep the development spikes (and their CI) until their replacements are validated | **[Approved 2026-12-08]** |
| Q-MDA17 | Per-loader Mixin application validation is required | **[Approved 2026-12-08]** |
| Q-MDA18 | Pin Rust and add Clippy when native integration becomes production-facing | **[Approved 2026-12-08]** |
| (with Q-MDA3) | Thin Fabric and NeoForge adapters, ModDevGradle for NeoForge | **[Approved 2026-12-08]** |

Q-MDA5 to Q-MDA8 and Q-MDA11 to Q-MDA13 stay [Open]; new questions in §20.12.

### 20.2 Installations (Verified 2026-12-08)

`packaged/run.sh` downloads only pinned files, checks each SHA-1, installs
with the official installers' command-line modes into `packaged/run/<loader>/`
and starts the result with `packaged/mclaunch.py` (standard-library Python:
resolves the installed version JSON and its parent, downloads the vanilla
client, libraries and assets with SHA-1 checks, launches offline with no
account or token). **No licence prompt and no elevated privilege** appeared:
a client needs no EULA, and both installers ran as the user.

| Item | NeoForge | Fabric |
| --- | --- | --- |
| Installer | `neoforge-26.3.0.119-installer.jar`, `--install-client <dir>` (needs an existing `launcher_profiles.json`; defaults to `~/.minecraft` without a directory, so the directory is always passed), 5 s | `fabric-installer-1.1.2.jar client -dir <dir> -mcversion 26.3 -loader 0.20.1 -noprofile`, about 1 s |
| Installed version | `neoforge-26.3.0.119` (FML 12.0.17) | `fabric-loader-0.20.1-26.3` |
| Libraries after first start | 130 MB | 84 MB |
| Kotlin runtime mod | `kotlinforforge-6.5.0-all.jar` (7.3 MB, Modrinth) | `fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar` (8.1 MB) and Fabric API 0.166.2+26.3 (1.8 MB) |
| Spike JAR | `neoforge-0.0.0-mda1a.jar`, 165 507 bytes (includes the Settings seam demo, 65 entries) | `fabric-0.0.0-mda1a.jar`, 34 543 bytes |
| Java | OpenJDK 25.0.5.1 (`/usr/lib/jvm/java-25-openjdk`) | same |

### 20.3 Packaged runs (Verified 2026-12-08)

The nine checks of the brief, on the **packaged** NeoForge install, with the
Fabric parity result:

| # | Check | NeoForge 26.3.0.119 | Fabric 0.20.1 |
| --- | --- | --- | --- |
| 1 | Loader loads | **Passed** | **Passed** |
| 2 | Kotlin runtime mod discovered | **Passed**: KFF 6.5.0; its JarJar contributes `kotlin-stdlib-2.4.21`, kotlinx coroutines 1.11.0 and serialization 1.12.0, `kfflang-neoforge` | **Passed**: FLK 1.14.2 |
| 3 | Spike mod discovered | **Passed** (`unified_mlspike`) | **Passed** |
| 4 | Shared Java/Kotlin classes initialize | **Passed** | **Passed** |
| 5 | Both Mixins apply | **Passed**: verifier PASS, one injection call site each; behavior counters equal (`title_screen_calls=2`, `screen_init_calls=6`) | **Passed**, same counters |
| 6 | Configuration readable | **Passed**: `config/unified_mlspike.properties` (`label=default`, `title_hook=true`) and the Settings file (§20.6) | **Passed** (spike file) |
| 7 | Title screen | **Passed** | **Passed** |
| 8 | Clean shutdown | **Passed**: `shutdown=clean`, exit 0 | **Passed** |
| 9 | No world or save modification | **Passed**: `client.world_loaded=false`, `saves/` empty | **Passed** |
| | Mixin self-test (§20.5) | **Passed**: 3/3 broken Mixins detected, no crash | **Passed**, 3/3 |
| | Kotlin runtime mod missing | **Passed**: FML refuses to load with "Mod unified_mlspike requires kotlinforforge 6.5.0 or above / Currently, kotlinforforge is not installed" on its error screen | **Passed**: "Install fabric-language-kotlin, version 1.14.2+kotlin.2.4.21 or later." |
| | Newer Kotlin runtime | not available (KFF 6.5.0 is the newest) | **Passed** with FLK 1.14.4+kotlin.2.5.0 (Kotlin 2.5.0 runtime, spike compiled with 2.4.21) |
| | Mixin warnings or errors in the log | 0 | 0 |
| | KFF `logoFile` warning screen (MDA1a dev-only) | **Not shown** in production, as predicted | n/a |

The missing-runtime scenarios end at the loader's error screen; the
launcher's 90-second timeout closes them (`exit 124`, expected).

### 20.4 Loader differences observed in packaged installs (Verified)

| Aspect | NeoForge | Fabric |
| --- | --- | --- |
| Construction thread | `modloading-worker-0` (common and client init 1–2 ms apart) | `Render thread` |
| Title screen, shutdown hook | `Render thread` | `Render thread` |
| Mod code | named module `unified_mlspike`, child layer, `TRANSFORMER` class loader, `isNativeAccessEnabled() == false` | unnamed module, Knot class loader, native access true |
| Kotlin stdlib | unnamed module in the `FML Plugins` loader (from KFF's JarJar) | Knot, from FLK's nested JAR |
| Dependency message | `ModSorter`: mod id, requester, expected range, "[MISSING]" | resolver explanation plus a one-line fix |
| Logging | SLF4J through Log4j; `logs/latest.log` | same |
| Configuration directory | `FMLPaths.CONFIGDIR` = `<game>/config` | `FabricLoader.getConfigDir()` = `<game>/config` |

Shared initialization must therefore stay thread-safe and must not assume
the render thread (as §19.8 predicted from development clients).

### 20.5 Mixin application verification

**Mechanism (Verified on both loaders):** a Mixin config plugin
(`SpikeMixinPlugin`, declared in each config) records accepted targets and
every applied Mixin, and for each injector handler counts the **call sites
to the merged handler in the transformed target class** (`postApply`). The
records live in a JDK map in the system properties, so they cross the
loaders' class-loader boundaries. On the first title screen,
`MixinVerifier` force-loads every accepted target (applying pending
Mixins), parses the declared configs and reports PASS only if every
declared Mixin was applied **and** each of its injectors has at least one
call site. It costs 2.4–2.6 ms on NeoForge and 12.5–17.4 ms on Fabric
(not investigated; once per session, development only).

A Mixin counts only when applied; "applied" alone is not enough, because an
injector with `require = 0` whose method or injection point is missing is
applied with zero call sites. The self-test config
(`unified_mlspike.selftest.mixins.json`, `defaultRequire: 0`, applied only
with `-Dunified_mlspike.mixinSelfTest=true`) proves each failure class:

| Failure class | Self-test Mixin | Detected by | NeoForge | Fabric |
| --- | --- | --- | --- | --- |
| Target class missing | `MissingClassMixin` | never applied | detected | detected |
| Method signature changed | `WrongSignatureMixin` (`init(I)V`) | 0 call sites | detected | detected |
| Injection point no longer exists | `MissingInjectionPointMixin` | 0 call sites | detected | detected |
| Fails at run time although the source compiles | all three compile | the run-time check | detected | detected |
| Behavior differs between loaders | — | per-loader behavior counters in the report | equal | equal |

Finding: with the usual `require`/`defaultRequire: 1`, the same broken
injectors are **fatal** (`InjectionError`, the client stops before any
check); `"required": false` on a config does not make injector failures
non-fatal. Production configs should keep failing hard; the zero-call-site
check covers configs or injectors that deliberately use `require = 0`.

**Extending to the 32 production Mixins [Proposed]:** add the plugin (or a
shared variant) to each production Mixin config; in each loader's game
test, run the verifier after the title screen and fail the test on any
declared Mixin that is not applied or has an injector with no call sites;
accessor/invoker Mixins are checked as "applied" (Mixin fails them hard on
a missing member). Call-site presence is not behavior: each feature keeps
its own game test on both loaders. **The 32 production Mixins are not
validated on NeoForge**; none of them has run there.

### 20.6 Settings seams (Verified on NeoForge, prototype)

`settings-seams` copies every production Settings source except
`UnifiedSettingsClient` (the Fabric adapter) and replaces exactly two
expressions; the build fails if the production text changes:

| File | Change |
| --- | --- |
| `config/WorkspacePreferences.kt` | `FabricLoader.getInstance().configDir` → `SettingsPlatform.current().configDir()` (1 line + import) |
| `registry/ProviderRegistry.kt` | Fabric entrypoint lookup (3 lines) → `SettingsPlatform.current().providerCandidates()` (1 line) + import |
| new `SettingsPlatform.kt` | 29 lines: `configDir()`, `providerCandidates()`, `install`/`current` |
| new `NeoForgeSettingsPlatform.java` | 51 lines: `FMLPaths.CONFIGDIR`; providers from `[modproperties.<modid>] unified_settings_provider = "<class>"` in `neoforge.mods.toml` (metadata, no scanning; Kotlin `object` via `INSTANCE`) |

Result in the packaged NeoForge client: the 12 adapted files compiled
unchanged otherwise (56 classes); the spike's provider was discovered
(`unified_mlspike:ok`); a `config/unified_settings/config.json` written in
today's Fabric format was read (`opening_behavior=last_feature`, last
selection `qol_unified/zoom`, experimental gate `true`), and a write kept
every existing value and an unknown future key (`x_future_key`). The file
path and schema can stay identical, so existing user settings and explicit
choices survive a loader switch. Demo cost 6–8 ms (first Gson and file use).

Not prototyped: the NeoForge client adapter (key mapping, client tick,
Options button, title-screen key: the 90 lines of `UnifiedSettingsClient`)
and the Fabric `SettingsPlatform` (about 20 lines). One copy per game:
Settings must be its own JarJar-nested mod on NeoForge whose adapter
installs the platform, as `include` gives one copy on Fabric.

### 20.7 Kotlin and dependency packaging (Verified)

- Neither spike JAR contains `kotlin/` classes or nested JARs; the Kotlin
  runtime comes from KFF (NeoForge) or FLK (Fabric). Shared Kotlin classes
  resolved on both loaders.
- Version enforcement: `neoforge.mods.toml` requires `kotlinforforge
  [6.5.0,)`, `fabric.mod.json` requires FLK `>=1.14.2+kotlin.2.4.21`; both
  loaders refuse to start without the runtime with an understandable
  message (§20.3).
- The packaged JARs ran with only the loader, the runtime mods and Fabric
  API: no development-only classpath entry.
- Divergence: FLK 1.14.4 ships Kotlin 2.5.0 (2026-12-02), KFF 6.5.0 is the
  newest and ships 2.4.21. Code compiled with 2.4.21 ran on 2.5.0. Kotlin
  stays 2.4.21 (no upgrade without evidence); compiling with a newer Kotlin
  than KFF provides would break NeoForge.
- FLK difference: KFF is a language provider plus a library bundle loaded
  by `FML Plugins`; FLK is an ordinary Fabric mod with nested JARs.

### 20.8 NeoForge networking implications (static, Verified class names)

No networking spike was run (no world, no EULA-blocked server). From
NeoForge 26.3.0.119 bytecode and the current Fabric companion:

| Concern | Fabric companion today | NeoForge equivalent | Status |
| --- | --- | --- | --- |
| Protocol packaging | `libs/protocol` (plain Java, no Minecraft) nested with `include` | same JAR nested with `jarJar`; unchanged | [Proposed] |
| Payload registration | `PayloadTypeRegistry` per direction; duplicates from another Unified mod tolerated (try/catch) | `RegisterPayloadHandlersEvent.registrar(...)`, `playBidirectional`/`playToServer`, `.optional()`, `.versioned()`; **"Cannot register payload … as it is already registered"** and type and handlers are registered together | design needed: one owner of `unified:companion` per game (Q-MDA20) |
| Capability discovery | HELLO frame in V1 | unchanged (wire format is loader-independent) | [Proposed] |
| Optional client support | `ServerPlayNetworking.canSend` | `.optional()` registration plus `ICommonPacketListener.hasChannel(...)` before `PacketDistributor.sendToPlayer` | [Proposed]; NeoForge disconnects on payloads for unaccepted channels, so sending must check first |
| Handler thread | Fabric networking thread / server thread per API | `IPayloadContext.enqueueWork`, `PayloadRegistrar.executesOn` | [Proposed] |
| Dedicated and integrated server lifecycle | `ServerLifecycleEvents.SERVER_STARTING/STOPPED` | `ServerStartingEvent`, `ServerStoppedEvent` (both server kinds) | [Proposed] |
| Session end | `ServerPlayConnectionEvents.DISCONNECT` | `PlayerEvent.PlayerLoggedOutEvent` | [Proposed] |
| Validation and rate limiting | `libs/protocol` (`CompanionEndpoint`, HELLO limit) | reused unchanged through `CompanionEndpoint.Platform` | [Proposed] |
| Vanilla or Paper server, NeoForge client | — | behavior of `.optional()` payloads over a non-NeoForge connection | **[Open]**, needs a real network test |

Paper's real-network validation stays unresolved (EULA), as recorded in the
[server companion architecture](../architecture/unified-server-companion.md).

### 20.9 Build architecture (Verified)

Loom common (`common-loom`, `minecraft` only) + Loom Fabric adapter + MDG
NeoForge adapter is now the spike default (`spike_common=loom`); the MDG
NeoForm-only variant still builds (CI keeps both).

| Aspect | Result |
| --- | --- |
| Runtime compatibility | the same common classes ran on both packaged loaders |
| Source sharing | class directories, not dependencies; Kotlin `moduleName` per project, distinct `META-INF/*.kotlin_module` |
| Kotlin compilation | one compilation for both loaders; Kotlin 2.4.21 |
| Resources and Mixin metadata | Mixin JSONs and the plugin shared; only `fabric.mod.json` / `neoforge.mods.toml` differ |
| Dependency embedding | none in the spike; production nests Settings/Protocol (Fabric `include`, NeoForge `jarJar`; not exercised) |
| Duplicates | no duplicate ZIP entries in either JAR, no Gradle duplicate warnings |
| Compiler warning | Loom's merged Minecraft JAR keeps Fabric `@Environment(EnvType.CLIENT)` annotations without `fabric-loader` on the classpath: javac warns "unknown enum constant EnvType.CLIENT"; this would fail a `-Werror` build (§20.12) |
| Build time (spike, warm Gradle daemon) | no-op `build` 0.5 s; `build --rerun-tasks` 4.5 s; after `--stop` (cold daemon, warm caches) 12 s |
| IDE | not measured |

**Minimum production restructuring [Proposed]:** per mod
`mods/<mod>/{common,fabric,neoforge}` as §19.12, with: the Mixin plugin and
verifier in common; Settings as `libs/settings/{common,fabric,neoforge}`
with `SettingsPlatform` (two seams) and the NeoForge mod nested once by
`jarJar`; a NeoForge payload owner for `unified:companion`; Kotlin pinned at
2.4.21. Split first with Fabric only (behavior and game tests identical),
then add NeoForge.

### 20.10 Rust toolchain follow-up

User-local, unchanged since MDA1a: rustup 1.29.3, `stable-x86_64-unknown-linux-gnu`
rustc and cargo 1.100.1, **minimal profile** (no Clippy, no rustfmt), in
`~/.rustup` and `~/.cargo`; `~/.cargo/bin` is not on the login shell's
`PATH` (commands prefix it). The native spike and its tests are unchanged.

Recommendation [Proposed, per Q-MDA18 when native work becomes
production-facing]: a `rust-toolchain.toml` in the future `native/`
workspace with `channel = "1.100.1"`, `components = ["clippy", "rustfmt"]`,
`profile = "minimal"`; CI reads the same file. Not added now.

### 20.11 Performance (spike only; no FPS or TPS claims)

Packaged runs on the desktop (RX 9070, Wayland, Java 25). "First" is the
first start of the instance after its install; "warm" are repeats with the
OS file cache populated.

| Measure | NeoForge | Fabric |
| --- | --- | --- |
| First start of a fresh instance, including downloads | 25.8 s wall | not separately timed |
| JVM start → title screen, first | 6.36 s | 6.75 s |
| JVM start → title screen, warm (3 runs) | 6.11 / 6.18 / 6.20 s | 6.39 / 6.43 / 6.44 s |
| Shared common init | 7.9–8.1 ms | 13.5–17.8 ms |
| Shared client init | 1.6–1.9 ms | 1.6–2.0 ms |
| Mixin verification | 2.4–2.6 ms | 12.5–17.4 ms |
| Mixin application errors | 0 | 0 |
| Extra loader dependencies | KFF 7.3 MB | FLK 8.1 MB + Fabric API 1.8 MB |

The difference to the title screen is mostly the loaders and vanilla;
the spike's own code costs milliseconds.

### 20.12 Risks, prerequisites for MDA1 and decisions

**Known risks:** Kotlin runtimes diverge (FLK 2.5.0 vs KFF 2.4.21); the
duplicate-payload refusal on NeoForge (§20.8); the `EnvType` compiler
warning under `-Werror`; production client game tests use Fabric's client
game-test API, which NeoForge does not have, so NeoForge needs another
client-test path; the NeoForge native-access restriction (Q-MDA11, MDA2a);
vanilla/Paper networking for NeoForge clients untested.

**Prerequisites for MDA1 (production migration):** approval of the
migration itself; Q-MDA5 and Q-MDA6; the questions below; a NeoForge
client-test strategy; a Fabric-only split of each module with unchanged
behavior before adding NeoForge.

| ID | Decision | Recommendation |
| --- | --- | --- |
| **Q-MDA19 [Approved 2026-12-08]** (MDA1c brief, §21.1) | NeoForge Settings provider discovery through `[modproperties.<modid>] unified_settings_provider` (metadata) rather than an explicit registration call? | Yes (§20.6) |
| **Q-MDA20 [Open]** | Who owns the `unified:companion` payload registration on NeoForge (one registrar per game, handlers for client and server)? | A small shared NeoForge glue nested once with `jarJar` |
| **Q-MDA21 [Open]** | Adopt the Mixin verifier (config plugin + call-site check) for production Mixins in each loader's game tests? | Yes (§20.5) |
| **Q-MDA22 [Approved 2026-12-08]** (MDA1c brief, §21.1) | Keep Kotlin at 2.4.21 until Kotlin for Forge ships a newer runtime, and require FLK `>=1.14.2+kotlin.2.4.21` on Fabric? | Yes |
| **Q-MDA23 [Open]**; resolved for client-only modules (§21.3) | `EnvType` warning in Loom common: drop `-Werror` for common Java, or add `fabric-loader` annotations compile-only? | Decide during the split |
| **Q-MDA24 [Open]** | NeoForge client test path for production features (NeoForge GameTest, a custom client harness, or manual QA)? | Investigate first in MDA1 |

## 21. MDA1c: Settings multi-loader foundation (2026-12-08)

Brief "MDA1c: Settings Multi-Loader Foundation", started at `deb0eee`. The
first **production** migration: Unified Settings only. QoL, Optimizations
and the server companion are unchanged; no native code. Details of the
result: [integration §24](../architecture/unified-settings-integration.md#24-multi-loader-foundation-mda1c-implemented-2026-12-08)
and [`libs/settings/README.md`](../../client/history/settings-README.md).

### 21.1 Decisions recorded with the MDA1c brief

| ID | Decision | Status |
| --- | --- | --- |
| Q-MDA19 | NeoForge provider discovery through loader metadata (`modproperties`) | **[Approved 2026-12-08]** (brief: "the approved loader-specific metadata approach, including `modproperties`") |
| Q-MDA22 | Kotlin 2.4.21 stays the common target | **[Approved 2026-12-08]** |
| — | No Architectury and no Sinytra Connector runtime dependency; Fabric Language Kotlin on Fabric, Kotlin for Forge on NeoForge; runtime Mixin verification is part of the test strategy; configuration compatibility is mandatory | **[Approved 2026-12-08]** |

### 21.2 Result (Verified 2026-12-08)

| Acceptance criterion | Result |
| --- | --- |
| Fabric Settings unchanged | Same JAR name, mod id, version 1.3.0, metadata, keys, file and schema; the JAR only gains `platform/*` and `ui/SettingsEntry`. Runtime: `:tests:settings-runtime` QoL only, Optimizations only, Both; QoL `settings` and `settingsrestart` game tests; QoL 429 and Optimizations 24 unit tests, all passed |
| Shared logic without Fabric assumptions | `:libs:settings:common` compiles against the client-only vanilla JAR with no loader on the class path; javac `-Xlint:all -Werror`; 30 unit tests |
| NeoForge Settings in a packaged client | Passed in a real NeoForge 26.3.0.119 install (official installer, Kotlin for Forge 6.5.0, Settings nested in a test mod with `jarJar`) |
| Discovery and registration on both loaders | Fabric: `unified-settings` entrypoints (QoL, Optimizations); NeoForge: `modproperties` (test mod) |
| Existing configuration compatible | Both loaders read a `config.json` written in today's format (opening behavior, remembered feature, experimental gate) and kept every value and an unknown key on write; the workspace reopened the remembered feature (QoL zoom on Fabric, the test feature on NeoForge) |
| Kotlin dependencies | Kotlin from KFF (`kotlin-stdlib-2.4.21.jar`, NeoForge) and FLK (Fabric); no `kotlin/` class in either Settings JAR; without the runtime mod both loaders refuse with a message naming it |
| Settings UI paths | Options button (one, no overlap, replaced after re-init), workspace, session callbacks, cancel, experimental gate, title-screen key: automated on both loaders; key in a world and GUI scales automated on Fabric only |
| Directly affected consumers | QoL and Optimizations build, unit tests and Settings game tests passed; `collectJars` and `verifyDist` passed with the same three client JARs |

Two stale expectations in the Fabric runtime test predated MDA1c (library
1.2.0 instead of 1.3.0; a first feature selected instead of Home since
integration §22); fixed first (`992d20f`), so the baseline was green before
the split. The packaged Fabric run also showed the test assumed a fresh
configuration; it now expects what the preferences ask for.

### 21.3 Findings

- **Initialization order is not a seam problem any more.** NeoForge
  constructs mods on parallel `modloading-worker` threads (observed:
  `modloading-worker-1`), and on Fabric another mod's client entrypoint may
  run before Settings'. An "install the platform in the entry point" design
  would race (another mod reading `ExperimentalFeatures` first), so
  `SettingsPlatform.current()` loads the adapter's one class
  `unified.settings.platform.LoaderSettingsPlatform` on first use through
  JVM class initialization: no order, no lock of our own, no thread
  assumption. This is one fixed-name `Class.forName`, not discovery
  (**[Proposed]**, Q-MDA26).
- **`EnvType.CLIENT` warning resolved for client-only code.** Loom's client-only
  Minecraft JAR (`loom { clientOnlyMinecraftJar() }`) is not merged with the
  server JAR, so it carries no Fabric `@Environment` annotations; javac has
  nothing to warn about and `-Werror` holds. A common module that must also
  run on a dedicated server (the server companion) still needs another answer
  (Q-MDA23 stays [Open] for it).
- **Compilation model.** The Fabric JAR compiles the common sources together
  with the adapter (one Loom compilation, the JAR consumers have always
  nested); the NeoForge JAR packages the classes `:common` compiled (Q-MDA3).
  `:common` also compiles them alone, which is what proves them loader-free.
  Cost: the two projects share a source directory, which IDEs may flag (not
  measured).
- **JarJar identity.** ModDevGradle names a nested project
  `<group>:<project name>`; every adapter project is called `neoforge`, so
  the Settings adapter has its own group
  (`io.github.brener_fregulia.unified_settings`).
- **One copy.** With the nested copy and a standalone copy in `mods/`,
  NeoForge loaded one `unified_settings` (the standalone file) and passed.
- **License field.** `neoforge.mods.toml` requires `license`; with no
  project decision, the field says so (Q-MDA25).
- **No Mixins in Settings**, so the MDA1b verifier is not needed here.
- **Spike prototypes retired** (Q-MDA16): `spikes/multiloader/settings-probe`,
  `settings-seams` and the spike's NeoForge Settings demo read the old
  `libs/settings/src` and are replaced by the validated production projects;
  the rest of the spike stays.
- **Sizes:** `unified-settings-1.3.0.jar` 140 721 bytes (133 416 before;
  the shared entry points and platform classes), `unified-settings-neoforge-1.3.0.jar`
  138 114 bytes, test mod with the nested library 144 781 bytes.

### 21.4 Remaining limitations

- The NeoForge runtime test is a smoke test from client ticks: the key in a
  world, GUI scales, window sizes and a real module's draft/apply run on
  Fabric only (manual cases SET-ML-01 to SET-ML-04).
- No CI job starts a game (as for every module); CI compiles and unit-tests
  the three Settings projects and compiles the NeoForge test mod
  (Q-MDA27 for an xvfb smoke job).
- Windows: not run for NeoForge Settings (Linux only).
- `dist/` is unchanged; no NeoForge artifact is distributed.

### 21.5 Next migration [Proposed]

**Unified: Optimizations** next: 16 source files, 5 Mixins, 3 Fabric API
imports, already a Settings provider. It is the smallest real module with
Mixins, so it is where the MDA1b Mixin verifier first runs on production
Mixins. QoL (204 files, 26 Mixins) after it; the server companion waits for
Q-MDA20 (payload ownership).

### 21.6 Decisions requiring the Product Owner

| ID | Decision | Recommendation |
| --- | --- | --- |
| **Q-MDA23 [Open]** (resolved for client-only modules) | `EnvType` warning for a common module that must also load on a dedicated server | Decide with the server companion |
| **Q-MDA24 [Open]** | NeoForge client test path for production features: extend the tick-driven harness, or something else | Extend the harness per module, keep Fabric game tests as the reference |
| **Q-MDA25 [Open]** | The `license` text in `neoforge.mods.toml` (and any license metadata) | PO decision |
| **Q-MDA26 [Proposed]** | Platform resolution by one fixed class name per adapter (§21.3) | Keep |
| **Q-MDA27 [Open]** | An xvfb NeoForge smoke job in CI | Try for Settings first |
| **Q-MDA28 [Open]** | Approve migrating Unified: Optimizations next | Yes (§21.5) |

## Sources

- MDA1a, Verified 2026-12-08: maven.neoforged.net `maven-metadata.xml` for
  `neoforge`, `moddev-gradle`, `neoform`, `fancymodloader/loader`;
  thedarkcolour.github.io/KotlinForForge (`kotlinforforge-neoforge` 6.5.0 POM,
  JAR, `kffmod`/`kfflang`/`kfflib` metadata); maven.fabricmc.net
  (`fabric-loader-0.20.1.json`, `sponge-mixin`); NeoForge 26.3.0.119 userdev
  `config.json` and universal JAR (`javap`); sh.rustup.rs; the spike runs and
  logs under `spikes/multiloader/{fabric,neoforge}/run/` (not committed).
- Local, Verified 2026-12-08: Unified at `8b5f3c3`; Kernix at `bc9de5a`
  (read-only); `lwjgl-3.4.3.jar` and Fabric API `fabric-rendering-v1` in the
  Gradle cache; Loom's `mojang_minecraft_info.json` for 26.3; system tools
  (`uname`, `lscpu`, `lspci`, `vulkaninfo`, `glxinfo`, `pacman -Q`).
- maven.neoforged.net (API and files, 2026-12-08): `net/neoforged/neoforge`
  (26.3.0.119, POM `Last-Modified`), `neoforge-26.3.0.119-installer.jar`
  (`version.json`), `neoforge-26.3.0.119-universal.jar` (class list,
  `javap`), `fancymodloader/loader/12.0.17`, `moddev-gradle` 2.0.149,
  `neoform` 26.3-1.
- maven.architectury.dev: `architectury-loom` 1.17.495,
  `architectury-fabric`/`-neoforge` 22.1.7 (metadata in the JARs).
- maven.su5ed.dev: Sinytra Connector 3.1.0-beta.4+26.2, Forgified Fabric API
  0.161.0+26.2.
- thedarkcolour.github.io/KotlinForForge: `kotlinforforge-neoforge` 6.5.0
  (manifest, `META-INF/jarjar/metadata.json`).
- meta.fabricmc.net (loader 0.20.1 stable for 26.3); piston-meta.mojang.com
  version manifest (26.4-rc-2, 2026-12-07); GitHub API releases of
  GPUOpen-LibrariesAndSDKs/FidelityFX-SDK (v2.4.0, 2026-10-28).
- [JEP 454](https://openjdk.org/jeps/454), [JEP 472](https://openjdk.org/jeps/472),
  `ModuleLayer.Controller.enableNativeAccess` (Java 25 API).
