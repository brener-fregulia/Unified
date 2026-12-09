# Multi-loader and native architecture (proposal)

> **Revised by MDA-R0 (2026-12-08).** The PO approved one Unified client JAR
> per loader, one optional server JAR per platform, and Java 25 instead of
> Kotlin ([consolidation discovery §0](../discovery/unified-consolidation-java-rust.md#0-approved-product-direction-approved-2026-12-08)).
> The per-mod layout of §2–§3, Settings as a nested library mod with
> provider discovery (§4), Kotlin for Forge (§5) and `libs/native-bridge`
> (§2) are superseded or under revision; the proposed replacement is in
> [§4 of that discovery](../discovery/unified-consolidation-java-rust.md#4-proposed-simplified-architecture)
> and the decision status in its
> [§18](../discovery/unified-consolidation-java-rust.md#18-superseded-and-affected-decisions).
> **R2.4 (2026-12-09):** the Kotlin runtime rules here (Fabric Language
> Kotlin, Kotlin for Forge, Kotlin `moduleName`, Q-MDA22) are historical:
> no Unified project compiles Kotlin or needs its runtime; only the
> `spikes/multiloader` experiment keeps them to stay reproducible.
> Common + thin adapters (Q-MDA1), Loom common (Q-MDA3), ModDevGradle,
> per-loader Mixin validation and the native bridge contract (§6) still
> hold. The text below is kept as the MDA0–MDA1c record.
>
> **R0.1 (2026-12-08):** one universal client JAR for Fabric and NeoForge
> (separately compiled adapters assembled into one archive, shared library
> nested once) was verified in packaged installs; a universal server JAR is
> built but not run on dedicated servers (EULA). Proposal and PO questions
> Q-U1 to Q-U6 in the [universal JAR discovery](../discovery/universal-jar-feasibility.md).
>
> **Decided 2026-12-08:** Q-R1 to Q-R13 and Q-U1 to Q-U6 approved (Q-U2 and
> Q-U6 conditional); target distribution `dist/unified-client-<v>.jar` +
> `dist/unified-server-<v>.jar` (Q-U3, superseding Q-MDA6). The current
> per-mod `dist/` is unchanged until R1; R1a added the
> [packaging guard](../development/packaging-guard.md).
>
> **R1 implemented (2026-12-08):** the client is one mod, `unified_client`,
> in `client/common` (bootstrap, Settings; no loader API) + `client/fabric`
> (production JAR: Fabric adapter, QoL, Optimizations) + `client/neoforge`
> (interim, Settings only, not distributed). The `libs/settings/*` and
> `mods/qol|optimizations/{common,fabric,neoforge}` names below are history.
> QoL and Optimizations still call Fabric API, so they move to `client/common`
> with R4.

**Status: [Proposed] (2026-12-08).** Implemented so far: **Unified Settings
only** (MDA1c, 2026-12-08: `libs/settings/{common,fabric,neoforge}`,
[integration §24](unified-settings-integration.md#24-multi-loader-foundation-mda1c-implemented-2026-12-08),
[discovery §21](../discovery/multiloader-rust-first.md#21-mda1c-settings-multi-loader-foundation-2026-12-08));
every other module is still Fabric-only. The
direction "common source + thin loader adapters" is **[Approved 2026-12-08]**
by the PO (MDA1a brief); so are, since the MDA1b brief, Loom-compiled common
code, thin adapters with ModDevGradle for NeoForge, Kotlin for Forge 6.5.0+
for Kotlin on NeoForge and per-loader Mixin validation (**[Approved
2026-12-08]**, Q-MDA3, Q-MDA15, Q-MDA17; not an authorization to migrate).
Other details stay [Proposed]. The MDA1a spike
([discovery §19](../discovery/multiloader-rust-first.md#19-mda1a-neoforge-build-and-runtime-feasibility-2026-12-08),
[`spikes/multiloader`](../../spikes/multiloader/README.md)) ran this layout in
development clients of both loaders; MDA1b
([§20](../discovery/multiloader-rust-first.md#20-mda1b-production-style-neoforge-validation-2026-12-08))
ran the packaged JARs in real NeoForge 26.3.0.119 and Fabric 0.20.1
installs.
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
    settings/          implemented (MDA1c); gradle.properties holds the shared version
      common/          Kotlin: contract, registry, preferences, workspace UI, SettingsEntry, SettingsPlatform
      fabric/          unified_settings for Fabric (fabric.mod.json, hooks); compiles common sources with it
      neoforge/        unified_settings for NeoForge (neoforge.mods.toml, hooks); packages common classes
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
loader requires for its entry point (AGENTS.md "Keep it simple"). The MDA1a
prototype needed two interfaces (28 lines) and adapters of 39 (Fabric) and 55
(NeoForge) lines for entry points, directories, mod presence, client tick and
shutdown ([§19.8](../discovery/multiloader-rust-first.md#198-loader-api-seam)).
Unified Settings additionally needs a configuration-directory seam and a
provider-discovery seam (NeoForge has no entrypoints): implemented in MDA1c
as `SettingsPlatform` (`configDir()`, `providerCandidates()`), resolved
lazily from the one class `unified.settings.platform.LoaderSettingsPlatform`
each adapter JAR contains, so mod construction order never matters
[Proposed, Q-MDA26]. NeoForge discovers providers from
`[modproperties.<modid>] unified_settings_provider` [Approved 2026-12-08,
Q-MDA19]; `config/unified_settings/config.json` is shared by both loaders
([integration §24](unified-settings-integration.md#24-multi-loader-foundation-mda1c-implemented-2026-12-08)).
Shared client entry behavior (key, Options button, title-screen key, tick)
lives in common (`SettingsEntry`); adapters only wire it to loader events.

Networking: NeoForge refuses a second registration of the same payload type
and registers type and handlers together, so `unified:companion` needs one
owner per game on NeoForge [Open, Q-MDA20]; payloads are registered
`.optional()` and sent only after `hasChannel`
([§20.8](../discovery/multiloader-rust-first.md#208-neoforge-networking-implications-static-verified-class-names)).

## 5. Build

- Fabric projects: Fabric Loom (as today).
- NeoForge projects: ModDevGradle.
- `common`: compiled against vanilla Minecraft by **Fabric Loom with only the
  `minecraft` dependency** [Approved 2026-12-08, Q-MDA3; MDA1a evidence §19.7], with
  compile-only sponge-mixin 0.17.5, MixinExtras 0.5.5 and the Kotlin stdlib.
  The MDA1a spike showed identical Java bytecode from ModDevGradle's
  NeoForm-only mode, which stays the fallback. The Kotlin `moduleName` is set
  explicitly per mod.
- Adapters take the `common` **class directories** (not its dependencies),
  group them into the mod for development runs and copy them into their JAR.
  The Kotlin runtime is never bundled: Fabric Language Kotlin on Fabric,
  Kotlin for Forge (6.5.0+, Kotlin 2.4.21) on NeoForge.
- Shared initialization is thread-safe: NeoForge constructs mods on parallel
  worker threads, Fabric on the render thread (§19.8; confirmed in packaged
  installs, §20.4).
- Kotlin stays 2.4.21 while Kotlin for Forge 6.5.0 ships it, although Fabric
  Language Kotlin 1.14.4 ships 2.5.0 [Approved 2026-12-08, Q-MDA22].
- A client-only common module compiles against Loom's client-only Minecraft
  JAR (`clientOnlyMinecraftJar()`): no Fabric `@Environment` annotations, so
  javac `-Werror` holds without a Fabric dependency (MDA1c; Q-MDA23 stays
  open for common code that must load on a dedicated server).
- A NeoForge adapter project that other mods nest gets its own Maven group:
  JarJar identifies nested JARs by group and project name, and every adapter
  project is named `neoforge`.
- Every Mixin config declares the verifying config plugin; each loader's game
  test fails on a declared Mixin that is not applied or has an injector with
  no call site (per-loader validation [Approved 2026-12-08, Q-MDA17];
  mechanism [Proposed, Q-MDA21], §20.5).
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
| Access | Fabric: launcher flag (`ALL-UNNAMED`); NeoForge: unresolved (discovery §7.4, Q-MDA11). Observed in a NeoForge 26.3.0.119 dev client (MDA1a): the mod module has no native access despite `ALL-UNNAMED` |
| Shutdown | `close()` on client stop; never during a save |

## 7. What does not change

- `libs/protocol` and `plugins/paper` (wire format, Paper plugin).
- Vanilla world compatibility, client-side-only rule, configuration files and
  their migrations.
- `dist/` until R1 introduces the approved universal layout (Q-U3).

## 8. Open decisions

Q-MDA1 to Q-MDA13 in
[discovery §18](../discovery/multiloader-rust-first.md#18-product-owner-decisions-required),
Q-MDA14 to Q-MDA18 (approved with the MDA1b brief) in
[§19.13](../discovery/multiloader-rust-first.md#1913-decisions-required-for-mda1),
Q-MDA19 to Q-MDA24 in
[§20.12](../discovery/multiloader-rust-first.md#2012-risks-prerequisites-for-mda1-and-decisions)
(Q-MDA19 and Q-MDA22 approved with the MDA1c brief), and Q-MDA25 to Q-MDA28 in
[§21.6](../discovery/multiloader-rust-first.md#216-decisions-requiring-the-product-owner).
