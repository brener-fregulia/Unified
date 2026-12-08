# Discovery MDA0: multi-loader and Rust-First architecture

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Discovery of 2026-12-08 (brief "MDA0: Multi-Loader & Rust-First
Architecture Discovery"), started at `8b5f3c3`. **Architecture discovery
only**: no production module, build file, release or `dist/` changed. The
only code is a development-only spike in
[`spikes/native-ffm/`](../../spikes/native-ffm/README.md).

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
  implementation is written but **not compiled here** (§8.1). Measured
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
  an in-game NeoForge check is the first gate (MDA2a).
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

## 8. Native bridge spike results

Spike: [`spikes/native-ffm/`](../../spikes/native-ffm/README.md),
development-only, outside Gradle and CI. Contract:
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
| Rust implementation (`rust/`, edition 2024, no dependencies, with unit tests) | **Written, not compiled.** No Rust toolchain is installed on this desktop, and installing one (even user-local through `rustup-init`) was not permitted in this session. `./run.sh test rust` runs it once a toolchain exists (Q-MDA9). The C implementation exercises the same C ABI, so every FFM-side result below holds; the Rust-specific panic containment is covered by the earlier fixture (RN §5.1) and the crate's own tests, pending a build. |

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
| Rust | **Not installed** (`rustc`, `cargo`, `rustup` absent; no `~/.cargo`) | Needed for MDA2 |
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
| **MDA1a** Build spike | Development-only: one tiny mod (common + Fabric + NeoForge) in a separate build under `spikes/`; Mixin, payload `optional()`, Kotlin for Forge, JarJar | Both JARs load in a dev client; configuration time and cache measured; no production change |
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
| **Q-MDA1 [Open]** | Approve option C (common + thin adapters, Unified-owned platform interface, no Architectury runtime dependency)? | Yes |
| **Q-MDA2 [Open]** | Which modules get NeoForge versions: QoL, Optimizations, Server, Settings (all)? Paper and Protocol stay as they are. | All four |
| **Q-MDA3 [Open]** | Common compilation through ModDevGradle (NeoForm mode) or Fabric Loom; decided by MDA1a measurements? | Decide after MDA1a |
| **Q-MDA4 [Open]** | Kotlin on NeoForge: depend on Kotlin for Forge (as Fabric depends on Fabric Language Kotlin)? | Yes, mirror Fabric |
| **Q-MDA5 [Open]** | Release policy when one loader lags behind a Minecraft update: ship the other alone? | Yes, per module |
| **Q-MDA6 [Open]** | `dist/` layout and artifact names per loader (e.g. `unified-qol-fabric-…`, `unified-qol-neoforge-…`)? | Per-loader names, same version |
| **Q-MDA7 [Open]** | Adopt principles P1–P12 (§6.1) as formal decisions? | Yes |
| **Q-MDA8 [Open]** | Native packaging: embedded natives + verified cache (§14); signing later? | Yes |
| **Q-MDA9 [Open]** | Install a Rust toolchain on the desktop now (to compile and test the spike's Rust crate) or at MDA2? | Now, user-local `rustup` |
| **Q-MDA10 [Open]** | Run MDA1a and MDA2a (both development-only) next, in that order? | Yes |
| **Q-MDA11 [Open]** | Native features on NeoForge if MDA2a confirms the module-layer restriction: LWJGL routing, upstream request, or JVM-only on NeoForge? | Decide with MDA2a evidence |
| **Q-MDA12 [Open]** | Is a feature-shaped MDA3 wanted at all, given no feature has a measured bottleneck? | Skip until a real workload exists |
| **Q-MDA13 [Open]** | May Kernix's FSR 3.1.4 Linux build approach be reused for Unified (licence and ownership)? | PO decision |

Existing open questions that this discovery informs: Q-RN1 (language policy;
§6 refines it), Q-RN2 (launcher flags; §7.4 adds NeoForge), Q-RN3 (CPU
baseline), Q-RN4 (N1 spike; superseded by MDA2a), Q-G2, Q-G4 (FSR scope),
Q-VWC1 (cache location).

## Sources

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
