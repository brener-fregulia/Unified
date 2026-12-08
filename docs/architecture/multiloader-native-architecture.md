# Multi-loader and native architecture (proposal)

**Status: [Proposed] (2026-12-08). Nothing here is approved or implemented.**
Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Evidence and alternatives: [MDA0 discovery](../discovery/multiloader-rust-first.md).
The product directions it serves are [Approved] (2026-12-08): Fabric and
NeoForge support for every applicable Minecraft mod; Rust-First, not
Rust-only; gradual migration; Linux-first development; Windows and Linux
support; future Vulkan and FSR work.

Until the PO approves this document, [monorepo.md](monorepo.md) describes the
real build, and no module, mod id, package, configuration file or `dist/`
entry changes.

## 1. Principles

1. **Fabric behavior is the baseline.** A NeoForge version is added next to
   it and never changes Fabric players' mod ids, configuration files or
   behavior.
2. **One implementation, thin adapters.** Features, Mixins and the core live
   once, in a `common` source set compiled against vanilla Minecraft 26.x
   (unobfuscated, so both loaders use the same names). Loader adapters only
   register hooks and translate events.
3. **No new runtime dependency** for players beyond each loader's Kotlin
   runtime (Fabric Language Kotlin, Kotlin for Forge).
4. **Native code is optional and isolated.** Rust-First principles P1–P12 in
   [discovery §6.1](../discovery/multiloader-rust-first.md#61-what-rust-first-means-here-proposed).
5. **Module independence** stays as in [monorepo.md](monorepo.md): no mod
   depends on another; shared code is a library.

## 2. Target layout

```text
Unified/
  libs/
    protocol/          plain Java, unchanged; shared by Fabric, NeoForge and Paper
    settings/
      common/          Kotlin: registry, preferences, screen model
      fabric/          unified_settings for Fabric (fabric.mod.json, hooks)
      neoforge/        unified_settings for NeoForge (neoforge.mods.toml, hooks)
    native-bridge/     plain Java FFM loader and ABI checks (only after MDA2 approval)
  mods/
    qol/{common,fabric,neoforge}/
    optimizations/{common,fabric,neoforge}/
    server/{common,fabric,neoforge}/
  native/              Cargo workspace (only when a native feature is approved)
    rust-toolchain.toml
    <crate>/           one crate per consuming mod or SDK integration
  plugins/paper/       unchanged
  spikes/              development-only experiments, outside the main build
  tests/               runtime tests per loader
```

Naming inside the JVM code does not change: packages stay `unified.qol`,
`unified.optimizations`, `unified.server`, `unified.settings`,
`unified.protocol`; loader adapters add `<package>.fabric` and `<package>.neoforge`
subpackages.

## 3. Module graph

```mermaid
graph TD
  protocol["libs/protocol (Java)"]
  settingsCommon["libs/settings/common"]
  settingsFabric["libs/settings/fabric"] --> settingsCommon
  settingsNeo["libs/settings/neoforge"] --> settingsCommon
  bridge["libs/native-bridge (Java FFM, optional)"]
  qolCommon["mods/qol/common"] --> settingsCommon
  qolCommon --> protocol
  qolCommon -.optional.-> bridge
  qolFabric["mods/qol/fabric"] --> qolCommon
  qolNeo["mods/qol/neoforge"] --> qolCommon
  optCommon["mods/optimizations/common"] --> settingsCommon
  optFabric["mods/optimizations/fabric"] --> optCommon
  optNeo["mods/optimizations/neoforge"] --> optCommon
  serverCommon["mods/server/common"] --> protocol
  serverFabric["mods/server/fabric"] --> serverCommon
  serverNeo["mods/server/neoforge"] --> serverCommon
  paper["plugins/paper"] --> protocol
  native["native/<crate> (Rust cdylib)"] -.loaded at run time by.-> bridge
```

Each `fabric`/`neoforge` project builds one JAR that contains its `common`
classes and resources, nests Settings and Protocol as today (jar-in-jar /
JarJar), and declares the same Mixin configuration.

## 4. Platform interface

A small interface per mod's `common` code, implemented by each adapter, for
the few things the loaders do differently (discovery
[§4.2](../discovery/multiloader-rust-first.md#42-api-equivalents-for-what-unified-uses-verified-class-names-in-neoforge-2630119)):

- mod presence and version (`isLoaded(id)`), configuration directory,
  development-environment flag;
- client tick, screen open/close/render/input, HUD layer and tooltip
  component registration, key mapping registration;
- payload type registration (always optional on NeoForge), send, receive,
  connection join/leave;
- server lifecycle and player join/leave (server companion).

No event bus, no reflection-based discovery, no service loader beyond what each
loader requires for its entry point (AGENTS.md "Keep it simple").

## 5. Build

- Fabric projects: Fabric Loom (as today).
- NeoForge projects: ModDevGradle.
- `common`: compiled against vanilla Minecraft with one of the two plugins;
  choice made by the MDA1a build spike (Q-MDA3).
- Rust: a separate Cargo workspace in `native/`, never invoked by the default
  Gradle `build`; consuming projects take prebuilt libraries from a property
  or from CI artifacts (RN §13).
- CI: per-module workflows gain a loader matrix; a separate native workflow
  builds Linux (old-glibc container) and Windows (MSVC) libraries.

## 6. Native bridge contract

Proven in the [`spikes/native-ffm`](../../spikes/native-ffm/README.md) spike
(discovery §8):

| Rule | Contract |
| --- | --- |
| ABI | C ABI, fixed-width integers, opaque context, `abi_version()` first, expected version passed to `context_create` |
| Ownership | Caller-owned data buffers; one destroy function per native object; no native memory returned to Java |
| Errors | `int32` status; thread-local last-error text; argument errors recoverable; panic ⇒ feature disabled for the session |
| Panics | `panic = "unwind"`, `catch_unwind` in every export |
| Threads | Owner-thread confinement; no native threads outliving a call; no upcalls |
| Loading | First use only; from the mod JAR via a verified, versioned cache; absolute path; `Unavailable(reason)` instead of exceptions |
| Access | Fabric: launcher flag (`ALL-UNNAMED`); NeoForge: unresolved (discovery §7.4, Q-MDA11) |
| Shutdown | `close()` on client stop; never during a save |

## 7. What does not change

- `libs/protocol` and `plugins/paper` (wire format, Paper plugin).
- Vanilla world compatibility, client-side-only rule, configuration files and
  their migrations.
- `dist/` until the PO approves the per-loader layout (Q-MDA6).

## 8. Open decisions

Q-MDA1 to Q-MDA13 in
[discovery §18](../discovery/multiloader-rust-first.md#18-product-owner-decisions-required).
