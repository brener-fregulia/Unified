# Technical backlog

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Started 2026-12-01 from the PO's brief "Modular GUI Discovery & Technical
Backlog". This file holds **pending work** that is not yet a specification:
known bugs, UX improvements, architectural work and future features. It does
not replace:

- the [manual QA backlog](../qa/pending-manual-tests.md), which owns QA cases,
  known issues (`KI-…`) and decisions waiting for QA results;
- each specification's own open questions (`Q-…`), which stay where they are
  and are only linked from here.

Nothing listed here is implemented unless its row says so.

## Conventions

- **IDs:** `BL-<area><n>`, never reused. Areas: `GUI` (modular inventory
  GUI), `IT` (Inventory Tabs), `IS` (Inventory Search), `EX` (experimental
  features), `TH` (themes), `CP` (configuration portability), `G` (Unified:
  Graphics research), `TI` (Target Info), `SC` (server companion
  validation, added 2026-12-05), `DOC` (documentation, added 2026-12-05),
  `MDA` (multi-loader and Rust-First architecture, added 2026-12-08), `R`
  (consolidated client/server and Java migration, MDA-R0, added 2026-12-08),
  `B` (performance benchmarks, B0, added 2026-12-08), `US` (Unified
  Search), `WEB` (official website), `REL` (release preparation) and `RW`
  (Reference World), added 2026-12-10 by RM0; `FR` (final pre-freeze QoL
  refinements, added 2026-12-10 by FR1);
  `ED` (Enhanced Debug, added 2026-12-22).
- **Type:** Bug, UX, Architecture, Feature, Research.
- **State:** Pending (not started), Specified (a spec exists, not
  implemented), Done (implemented and validated; keep the row).
- A requirement the PO stated is **[Approved]** with its date. A technical
  answer to it is **[Proposed]** until the PO approves it.

## Summary

| ID | Type | Item | Status | State | Details |
| --- | --- | --- | --- | --- | --- |
| BL-GUI1 | Architecture | Coordinated layout for inventory GUI contributions (Tabs above Search above the vanilla inventory) | Direction [Approved 2026-12-01]; architecture [Proposed]; MG1 and MG2 **done 2026-12-01**; MG3 **done 2026-12-02** | Specified; MG1 to MG3 done; MG4 (themes) and MG5 (adapters) pending | [Discovery](../discovery/modular-inventory-gui.md), [spec](../qol/specifications/modular-inventory-gui-v1.md) |
| BL-IT1 | UX | Inventory Tabs in a dedicated row above Inventory Search | [Approved 2026-12-01] | **Done 2026-12-02** (MG3) | [§A1](#a1-inventory-tabs-layout) |
| BL-IT2 | UX | Player inventory shows one tab per page | Known limitation; fix [Approved] as a goal, method [Open] (Q-IT15) | Improved by MG3 (Previous, 5 tabs, Next); Q-IT15 open for the PO | [§A1](#a1-inventory-tabs-layout) |
| BL-IT3 | UX | Small screens: revisit after the modular layout (Q-IT16) | [Approved 2026-12-01] as a follow-up | Pending | [§A1](#a1-inventory-tabs-layout) |
| BL-IT4 | Architecture | Inventory Tabs Development-only: implementation and tests kept, preferences preserved, code, registration, Mixins and specific resources physically excluded from Preview and Production, not activatable by configuration or the global gate | [Approved 2026-12-10] (RM0) | **Superseded 2026-12-23**: REL1 candidate, experimental | [release plan §4.1](release-plan.md#41-inventory-tabs-becomes-development-only-approved-2026-12-10-superseded-2026-12-23) |
| BL-IS1 | UX | Inventory Search in its own row below Tabs, above the vanilla inventory | [Approved 2026-12-01] | **Done** (own row MG2; below Tabs MG3, 2026-12-02) | [§A2](#a2-inventory-search-placement) |
| BL-IS2 | Bug (link) | KI-IS1: search field overlaps an Inventory Profiles Next button | Open, not fixed | Pending | [§A3](#a3-known-compatibility-issue-ki-is1) |
| BL-EX1 | UX / Architecture | New experimental features default individually OFF (Q-EX1) | Requirement [Approved 2026-12-01]; Q-EX1 recorded as the PO's direction, not implemented | Pending | [§A4](#a4-experimental-features) |
| BL-EX2 | Architecture | Promotion to stable never overwrites player preferences (Q-EX2) | [Approved 2026-12-01] | Pending | [§A4](#a4-experimental-features) |
| BL-EX3 | UX | Experimental indicator readable in narrow sidebars | [Approved 2026-12-01] | Pending | [§A4](#a4-experimental-features) |
| BL-EX4 | Architecture | Runtime eligibility stays independent from switch appearance | [Approved 2026-12-01] (already true; keep it) | Pending (guard) | [§A4](#a4-experimental-features) |
| BL-TH1 | Feature | GUI themes: Vanilla (default), Dark, Glass (formerly "Transparent") for Unified-owned components | Requirement [Approved 2026-12-01]; Glass identity [Approved 2026-12-02]; design [Proposed] | Specified (V1 spec §6) | [§A5](#a5-gui-themes) |
| BL-TH2 | Feature | Full vanilla GUI theming: backgrounds, slots and decorations of inventory, container, furnace, workstation and other block screens | Requirement [Approved 2026-12-02] (was [Proposed] as an optional reskin); architecture [Proposed] | Researched 2026-12-02; specified ([V1 spec](../qol/specifications/unified-gui-themes-v1.md)), not implemented | [§A5](#a5-gui-themes) |
| BL-TH3 | Architecture | Theme Engine: theme identity, semantic tokens, materials, one registry | Requirement [Approved 2026-12-02]; design [Proposed] | Researched 2026-12-02; specified ([V1 spec](../qol/specifications/unified-gui-themes-v1.md)), not implemented | [§A5](#a5-gui-themes) |
| BL-TH4 | Feature | Dark theme: cohesive dark surfaces, separated slots, readable text, consistent widgets | Requirement [Approved 2026-12-02]; design [Proposed] | Researched 2026-12-02; specified ([V1 spec](../qol/specifications/unified-gui-themes-v1.md)), not implemented | [§A5](#a5-gui-themes) |
| BL-TH5 | Feature | Glass theme: original frosted, layered glass material (Liquid Glass-inspired, no copied artwork) | Requirement [Approved 2026-12-02]; design [Proposed] | Researched 2026-12-02; specified ([V1 spec](../qol/specifications/unified-gui-themes-v1.md)), not implemented | [§A5](#a5-gui-themes) |
| BL-TH6 | Architecture | Screen-family adapters (one per family of vanilla screens, no giant Mixin, no screen replacement) | Requirement [Approved 2026-12-02]; design [Proposed] | Researched 2026-12-02; specified ([V1 spec](../qol/specifications/unified-gui-themes-v1.md)), not implemented | [§A5](#a5-gui-themes) |
| BL-TH7 | Research | Background blur behind panels: whole-screen versus selective, OpenGL and Vulkan | Research item [Approved 2026-12-02] | Researched 2026-12-02 (whole-screen blur feasible; selective blur plausible); spike E-TH3 pending | [§A5](#a5-gui-themes) |
| BL-TH8 | Architecture | Resource-pack and other-mod precedence for themed screens | Requirement [Approved 2026-12-02]; policy [Proposed] | Researched 2026-12-02; specified ([V1 spec](../qol/specifications/unified-gui-themes-v1.md)), not implemented | [§A5](#a5-gui-themes) |
| BL-TH9 | UX | Theme accessibility: contrast, reduced transparency, reduced motion, high-contrast fallback | Requirement [Approved 2026-12-02]; rules [Proposed] | Researched 2026-12-02; specified ([V1 spec](../qol/specifications/unified-gui-themes-v1.md)), not implemented | [§A5](#a5-gui-themes) |
| BL-TH10 | Research | Theme performance measurement and budget | Requirement [Approved 2026-12-02]; budget [Proposed] | Budget specified 2026-12-02 (V1 spec §11); measurements pending | [§A5](#a5-gui-themes) |
| BL-TH11 | Research | Advanced glass effects: refraction, edge distortion, dynamic highlights, transitions, depth-aware effects | Research topic [Approved 2026-12-02]; not a V1 commitment | Researched 2026-12-02 (discovery §6 C); not scheduled | [§A5](#a5-gui-themes) |
| BL-CP1 | Architecture | Theme and layout preferences portable through the JSON configuration | Requirement [Approved 2026-12-01]; import/export implemented 2026-12-23 ([bundle V1](../specifications/unified-config-bundle-v1.md)); themes themselves pending | Pending | [§A6](#a6-configuration-portability) |
| BL-TI1 | Bug | Target Info owner correctness: tamed horse family looks untamed (owner not synced); offline owners; spec claims corrected | P0; decisions Q-TI12, Q-TI13 [Approved 2026-12-02]; implemented TP1 ([spec §19](../qol/specifications/target-info-v1.md#19-tp1-tame-and-owner-accuracy-implemented-2026-12-02)) | Done 2026-12-02 (manual TI-06, TI-07 pending) | [§A8](#a8-target-info-parity) |
| BL-TI2 | Feature | Target Info Trial Chambers: trial spawner state, Ominous, mob; vault state, Ominous, own eligibility; cooldown policy | P1 (cooldown estimate P2); Q-TI15 [Approved 2026-12-02]; TP2 implemented ([spec §20](../qol/specifications/target-info-v1.md#20-tp2-trial-chambers-implemented-2026-12-02)); estimate TP5 open (Q-TI14) | TP2 done 2026-12-02; TP5 pending | [§A8](#a8-target-info-parity) |
| BL-TI3 | Feature | Target Info client-available block states: spawner mob, note block, composter, hopper locked, cauldron, TNT unstable, book or record present, own power, more crops | P1–P3; TP3 implemented ([spec §21](../qol/specifications/target-info-v1.md#21-tp3-vanilla-block-information-implemented-2026-12-03)) | Done 2026-12-03 for the core six (TP3); §21.6 candidates pending | [§A8](#a8-target-info-parity) |
| BL-TI4 | Feature | Target Info client-available entity info: armor, villager profession and level, horse stats, baby, zombie converting, pet armor, item frame item | P1–P2; [Proposed] | Pending | [§A8](#a8-target-info-parity) |
| BL-TI5 | Architecture | Target Info server-only values documented as unavailable client-only (containers, furnaces, brewing, bees, comparator output, effects, timers, exact cooldown, horse owner) | P3; policy [Proposed] | Pending (documented) | [§A8](#a8-target-info-parity) |
| BL-TI6 | UX | Target Info presentation: exact versus estimated versus unknown values, state lines, theme tokens later (BL-TH1) | P2; [Proposed] | Pending | [§A8](#a8-target-info-parity) |
| BL-TI7 | Research | Optional Unified server companion answering server-only Target Info questions; never required. SC0–SC2, SC3.1 and SC7 (administration commands, 2026-12-10) done; SC3, SC4 (Paper) and SC4.1 partly done (real-network runs Blocked on the EULA: BL-SC1, BL-SC2); SC5–SC6 pending | P3; Q-SC1–Q-SC13 decided 2026-12-03 | Partly done (status corrected 2026-12-05) | [§A8](#a8-target-info-parity) |
| BL-SC1 | Research | Real-network validation of both companions: `runGameTestCompanion`/`QolOnly`/`ServerOnly` dedicated part (Fabric) and `runGameTestPaper`/`PaperNoQol` (Fabric client ↔ Paper over TCP); manual SC3-01, SC3-03, SC4-01, SC4-02 | Extracted 2026-12-05 from the SC3 and SC4 sub-items of BL-TI7 (no new work) | **Blocked**: a person must accept the Minecraft EULA in the isolated run directories | [§A8](#a8-target-info-parity) |
| BL-SC2 | Research | In-server Paper benchmark (`runPaperBenchmark`): TPS/MSPT, per-query cost, GC, network flood counters | Extracted 2026-12-05 from the SC4.1 sub-item of BL-TI7 (no new work) | **Blocked** (same EULA directory); manual SC4-06 | [benchmark](../benchmarks/unified-server-paper-sc4-1.md) |
| BL-DOC1 | Documentation | Apply the 2026-12-06 documentation decisions: separate Q-EX2 promotion preservation from the Inventory Tabs stable default; normalize EULA-blocked QA statuses; review TI-01–TI-05 for non-destructive consolidation | PO direction recorded 2026-12-06; QA/spec edits still pending | Pending | [audit §12](repository-audit-2026-12.md#12-remaining-gaps) |
| BL-DOC2 | Architecture | Optional lightweight documentation check in CI (relative Markdown links, duplicate `BL-`/QA ids), no Gradle, triggered only by `**/*.md` | [Proposed] 2026-12-07 while making module workflows skip Markdown-only changes; not implemented | Pending | [monorepo CI](../architecture/monorepo.md#ci) |
| BL-G2 | Research | GX0: official compatibility with Voxy, Distant Horizons and Iris (all optional); investigate their real APIs, rendering architecture and platform support first | Direction [Approved 2026-12-10] (RM0) | Pending; after the first release | [graphics discovery §15](../discovery/unified-graphics-rust-vulkan.md#15-revised-graphics-direction-2026-12-10-rm0) |
| BL-G3 | Research | Own dedicated distant-terrain LOD renderer (former L0) | **[Deferred]** indefinitely 2026-12-10; reconsidered only if Voxy or Distant Horizons integration shows limitations that cannot be addressed | Deferred | [graphics discovery §15.1](../discovery/unified-graphics-rust-vulkan.md#151-lod-approved-2026-12-10-own-renderer-deferred) |
| BL-G1 | Research | Minecraft 26.3 depth, motion vectors and temporal jitter feasibility | Research item [Approved 2026-12-01] | **Researched 2026-12-02** (read-only); experiments E-G1 to E-G4 pending approval | [§A7](#a7-future-graphics-research) |
| BL-MDA1 | Architecture | Multi-loader foundation: common source set plus Fabric and NeoForge adapters for QoL, Optimizations, Server and Settings (NeoForge 26.3.0.119 available) | Goal, common + thin adapters, Loom-compiled common, ModDevGradle for NeoForge, KFF 6.5.0+ [Approved 2026-12-08] (Q-MDA3, Q-MDA15); release and `dist/` details [Open] (Q-MDA5, Q-MDA6, Q-MDA19 to Q-MDA24) | MDA1a (dev clients) and MDA1b (packaged installs) done 2026-12-08; MDA1c migrated Unified Settings (2026-12-08); Optimizations proposed next (Q-MDA28); QoL and Server still Fabric-only | [§A9](#a9-multi-loader-and-rust-first-architecture) |
| BL-MDA2 | Research | NeoForge native-access gate: FML 12 loads mods as named modules in a child `ModuleLayer`, which `--enable-native-access=ALL-UNNAMED` does not cover | Mechanism Verified 2026-12-08 (spike); observed in a NeoForge dev client (MDA1a: `isNativeAccessEnabled() == false`); options [Open] (MDA2a, Q-MDA11) | Pending MDA2a approval | [§A9](#a9-multi-loader-and-rust-first-architecture) |
| BL-MDA3 | Architecture | Native bridge: versioned C ABI, Java FFM loader, Rust `native/` workspace, Linux (old glibc) + Windows CI, embedded natives with verified cache | Rust-First goal [Approved 2026-12-08]; contract and packaging [Proposed] (Q-MDA7, Q-MDA8) | FFM spike done 2026-12-08; Rust crate compiled and tested in MDA1a (58/58, one eager-allocation defect fixed); MDA2b pending | [§A9](#a9-multi-loader-and-rust-first-architecture) |
| BL-MDA4 | Research | First native migration candidate: none justified by a bottleneck; health probe first, Inventory Search kernel only as a pipeline vehicle | [Proposed] (Q-MDA12) | Pending | [§A9](#a9-multi-loader-and-rust-first-architecture) |
| BL-MDA5 | Research | Rust toolchain, Vulkan validation layers and build tools on the CachyOS desktop (RX 9070) | Rust user-local [Approved 2026-12-08] (Q-MDA9); the rest [Proposed], install only on approval | Rust stable 1.100.1 installed 2026-12-08 (rustup, minimal); Vulkan layers, CMake pending | [§A9](#a9-multi-loader-and-rust-first-architecture) |
| BL-MDA6 | Research | Windows native validation: CI matrix, then real Windows 11 hardware for the in-game probe and GPU work; QEMU/KVM deferred | Windows support [Approved 2026-12-08] as a goal; strategy [Proposed]; VM [Deferred] | Spike crate tests on `windows-2025` MSVC in CI since MDA1a; Java FFM on Windows pending | [§A9](#a9-multi-loader-and-rust-first-architecture) |
| BL-MDA7 | Architecture | Production-style NeoForge launch: official installer profile in a disposable directory, Kotlin for Forge and the mod JAR from `mods/`, Kotlin from KFF's JarJar, Settings/Protocol nested with JarJar | [Approved 2026-12-08] (Q-MDA14) | Done 2026-12-08 (MDA1b, discovery §20.2–§20.4) except Settings/Protocol JarJar nesting, which waits for MDA1. Since R2.4 (2026-12-09) the Unified NeoForge target needs no Kotlin for Forge; the KFF part describes the MDA1b spike |
| BL-MDA8 | Architecture | Loom 1.19.4 deprecates `RunConfigSettings` (`runDir`, `property`, `ideConfigGenerated`, `vmArg`), which production build scripts use; migrate to the `RunConfiguration` API | [Proposed] | Pending; warnings only today |
| BL-MDA9 | Architecture | Per-loader "every Mixin applied" check: neither compiler validates Mixin targets (MDA1a: a missing target compiled and only failed at NeoForge load) | Requirement [Approved 2026-12-08] (Q-MDA17); mechanism [Proposed] (Q-MDA21) | Spike verifier done 2026-12-08 (MDA1b §20.5, self-test 3/3 on both loaders); the 32 production Mixins not yet run on NeoForge |
| BL-MDA10 | Architecture | NeoForge networking: one owner of the `unified:companion` payload per game (NeoForge refuses duplicate registrations), `.optional()` plus `hasChannel` before sending; vanilla/Paper connections untested | [Open] (Q-MDA20) | Static analysis only (MDA1b §20.8) |
| BL-MDA11 | Architecture | NeoForge client test path for production features: Fabric's client game-test API has no NeoForge equivalent | [Open] (Q-MDA24) | MDA1c: tick-driven smoke harness for Settings (`tests/settings-neoforge-runtime`, dev and packaged); per-feature coverage pending |
| BL-MDA12 | Architecture | Kotlin runtime divergence: FLK 1.14.4 ships Kotlin 2.5.0, KFF 6.5.0 ships 2.4.21; keep compiling with 2.4.21 | [Approved 2026-12-08] (Q-MDA22) | Moot for Unified since R2.4 (2026-12-09): no Kotlin compiled or required; only the historical spikes keep 2.4.21 |
| BL-MDA13 | Architecture | `neoforge.mods.toml` requires a `license` value; the project has no license decision, so the Settings adapter states that | [Open] (Q-MDA25) | Pending a PO decision |
| BL-MDA14 | Architecture | CI starts no game: an xvfb NeoForge Settings smoke job (`runClient`) would catch NeoForge runtime regressions | [Open] (Q-MDA27) | Pending |
| BL-MDA15 | Architecture | Fabric and common client projects share `client/common/src/main` (one compiles it with the Fabric adapter, one alone); IDE import not measured | [Proposed] | Watch during the next migration (still true after R1) |
| BL-R1 | Architecture | One Unified client JAR: QoL, Optimizations, later Graphics as internal components, Settings as an internal system; one mod id `unified_client` (Q-R1); legacy-artifact guard (Q-R9) | Direction and Q-R1, Q-R2, Q-R8, Q-R9 [Approved 2026-12-08] | **Done on Fabric 2026-12-08 (R1)**; NeoForge with R4 (BL-R7) | [§A10](#a10-consolidation-java-and-build-profiles) |
| BL-R2 | Architecture | Remove production Kotlin and the FLK / KFF runtime dependencies; Java 25 only | Language policy, R2 and order R2.1–R2.4 [Approved 2026-12-08] (Q-R5, Q-R11) | **Done:** R2.1 (Optimizations) and R2.2 (QoL) 2026-12-08, R2.3 (Settings, [Approved]) and R2.4 (Kotlin build and runtime dependencies removed) 2026-12-09 ([discovery §25](../discovery/unified-consolidation-java-rust.md#25-r24-implementation-record-no-kotlin-runtime)); manual R24-01/R24-02 pending; Q-R14 [Approved 2026-12-08], Q-R15 [Approved 2026-12-08, for R2.3] | [§A10](#a10-consolidation-java-and-build-profiles) |
| BL-R3 | Architecture | Development / Preview / Production build profiles with physical exclusion and packaging verification; maturity INTERNAL / PREVIEW / EXPERIMENTAL / STABLE | Explicit profiles [Approved 2026-12-08]; design [Proposed] (Q-R6, Q-R10); first-release prerequisite [Approved 2026-12-10]; Inventory Tabs stays EXPERIMENTAL (2026-12-23) | Pending (R3, after V1 on the [roadmap](../../ROADMAP.md)) | [§A10](#a10-consolidation-java-and-build-profiles) |
| BL-R4 | Architecture | One version per product (Q-R4); the per-loader `dist/` of Q-R3 is superseded by the flat universal layout (BL-R7, Q-U3) | Q-R4 [Approved 2026-12-08]; Q-R3 superseded by Q-U3 | Client done in R1 (`client/gradle.properties`, value kept `26.3.0-alpha.1-SNAPSHOT`); server with server consolidation | [§A10](#a10-consolidation-java-and-build-profiles) |
| BL-R5 | Architecture | Server product: `server/common` + Fabric, NeoForge, Paper adapters; NeoForge payload ownership (Q-MDA20, option b spike first) | One optional server JAR per platform [Approved 2026-12-08]; structure [Proposed] (Q-R7) | Pending (R4) | [§A10](#a10-consolidation-java-and-build-profiles) |
| BL-R7 | Architecture | Universal artifacts: one client JAR for Fabric + NeoForge, one server JAR for Fabric + NeoForge + Paper (separately compiled adapters, shared library nested once, Mixin option C); `dist/unified-client-<v>.jar`, `dist/unified-server-<v>.jar` | Q-U1, Q-U3, Q-U5 [Approved 2026-12-08]; Q-U2, Q-U6 [Approved, conditional] | Client: `dist/unified-client-<v>.jar` exists since R1, **Fabric only**; NeoForge in it with R4. Server: `dist/server/unified-server-<v>.jar` since R4-S1 (2026-12-14), **Fabric and Paper**; NeoForge/Forge adapters later ([server companion §22](../architecture/unified-server-companion.md#22-r4-s1-universal-unified-server-jar-2026-12-14)) | [§A10](#a10-consolidation-java-and-build-profiles) |
| BL-R8 | Architecture | Dedicated-server runs of the universal server JAR (Fabric, NeoForge, Paper); Paper extraction conditions of Q-U6 | Q-U4 [Approved 2026-12-08]: EULA acceptance stays manual | Partly done (R4-S0, 2026-12-12): Fabric and Paper dedicated PASS from the same SHA; NeoForge BLOCKED (no `neoforge-26.3` fixture); Q-U6 loader behaviour implemented and verified on dedicated Paper 26.3 by R4-S1 (2026-12-14, [server companion §22](../architecture/unified-server-companion.md#22-r4-s1-universal-unified-server-jar-2026-12-14)); NeoForge still BLOCKED (fixture, no adapter) | [§A10](#a10-consolidation-java-and-build-profiles) |
| BL-R9 | Architecture | Packaging guard: source-set provenance, Mixin, entry-point and nested-library checks for `dist/`, universal contracts, negative tests, `dist.yml` | [Approved 2026-12-08] (R1a, Q-U5) | Done 2026-12-08 ([packaging guard](packaging-guard.md)); R1/R2/R3 additions in its §6–§8 | [§A10](#a10-consolidation-java-and-build-profiles) |
| BL-R6 | Architecture | CI per product (`client.yml`, `server.yml`, `protocol.yml`, later `native.yml`) with path filters kept; optional non-blocking Xvfb smoke job | `client.yml` done in R1; Xvfb job (Q-R12) evaluated and not added | Partly done 2026-12-08 (R1); Xvfb smoke job deferred (needs a software-OpenGL reliability check first) | [§A10](#a10-consolidation-java-and-build-profiles) |
| BL-B1 | Research | Profiled `world-v1` run of B5 (JFR method sampling) to attribute the `static` frame-time dip and Unified's per-frame share | [Proposed] 2026-12-08 (B0 §10); cancelled in B0 for time | Pending. B1 (2026-12-09): the desktop's unlimited-FPS `world-v1` is render-thread bound, the regime where a profile would show Unified's per-frame share; Unified's per-frame cost there is inconclusive (n = 1–2, [B1 §5](../benchmarks/b1-kotlin-free-comparison.md#5-rendering-cpu-bound-regime-and-fixed-fps)) | [§A11](#a11-performance-benchmarks) |
| BL-B2 | Research | CPU-bound workload variant (lower resolution or render distance) so CPU-side render overhead is not hidden by the iGPU | [Proposed] 2026-12-08 | Partly done (B1, 2026-12-09): on `desktop-reference` the unchanged `world-v1` at unlimited FPS is already CPU (render-thread) bound (GPU 37–72 % busy, about 2,700 FPS), so no new workload version was needed; measuring Unified's per-frame cost there needs a complete campaign (n ≥ 5; the B1 one was cut by a power outage at n = 1–2) | [§A11](#a11-performance-benchmarks) |
| BL-B3 | Research | 30 FPS capped campaign (B3, B5, B6, n≥3) for CPU efficiency, memory and background work at a fixed frame target; B1/B2 with n≥3 | [Proposed] 2026-12-08 | Done on `desktop-reference` 2026-12-09 (B1 campaign `b1-desktop-30fps`: B0–B3, B5@R2.2, B5@R2.3, B2U4–B2U6, B3U5, n = 3 each): no measurable Unified or FLK effect on CPU, allocation, MSPT or memory at 30 FPS; not repeated on `mobile-reference` | [§A11](#a11-performance-benchmarks) |
| BL-B4 | Research | Memory attribution of the 30–60 MiB RSS difference (NMT / class statistics) | [Proposed] 2026-12-08 | Pending; not reproduced on `desktop-reference` in B1 (RSS peak +8 MiB, phases −22 to +18 MiB, within noise) | [§A11](#a11-performance-benchmarks) |
| BL-B5 | Research | Feature probes still missing: Target Info cache, Food HUD render cost, Fast IP Ping, FastQuit; frequency/throttling trace in runs | [Proposed] 2026-12-08 | Partly done: Settings probe (preferences load/write, open, navigation, search, apply) added in R2.3 (`runGameTestSettingsbench`); the rest pending. B1 added a per-run CPU frequency sample (start/end; no per-phase trace) and ran no feature probe (outage) | [§A11](#a11-performance-benchmarks) |
| BL-B6 | Research | `world-v1` cannot run on `desktop-reference`: MangoHud is not installed there, so R2.3's B5 run at 30 FPS failed before launch (3 failed rows kept in `runs.csv`). Installing a monitoring package needs PO approval | Observed 2026-12-09 (R2.3) | **Done 2026-12-09**: the PO installed MangoHud 0.8.4 on the desktop before B1; B1 collected frame metrics there. `--no-frames` stays for machines without it | [§A11](#a11-performance-benchmarks) |
| BL-B7 | Infrastructure | Named benchmark duration profiles: `quick` (≈ 1–5 min), `regression` (≈ 5–15 min), `standard` (≈ 15–30 min), `full` (≈ 60–120 min) and `custom` (explicit); before launching, show the scenarios, repetitions, total Minecraft launches, estimated duration, FPS setting and workload ids | [Proposed] 2026-12-09 by the PO after the B1 outage (B1's planned 66 runs took ≈ 2 h 40 min) | Pending milestone **BI1** ([roadmap](../../ROADMAP.md), 2026-12-10): before the next full-scale campaign, not a first-release prerequisite; not implemented while campaigns are suspended ([policy](../benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10)) | [§A11](#a11-performance-benchmarks) |
| BL-B8 | Infrastructure | Resumable campaigns: skip runs already completed, keep incremental persistence (each run's rows are written when it ends, which is why B1's 48 runs survived), recover after an unexpected shutdown (detect a run directory without rows, restore its FPS override), record an explicit campaign completion status, and allow a campaign time budget | [Proposed] 2026-12-09 by the PO after the B1 outage | Pending milestone **BI1** with BL-B7 (2026-12-10); not implemented in B1 | [§A11](#a11-performance-benchmarks) |
| BL-US1 | Feature | Unified Search: multilingual, normalized, alias and fuzzy item search for vanilla creative and recipe-book search, optional JEI; last new feature before the first release | Name, purpose, integrations and architecture direction [Approved 2026-12-10]; capabilities and milestones US0–US3+ [Proposed] | US0 approved 2026-12-10 ([discovery](../discovery/unified-search-item-discovery.md), [spec](../qol/specifications/unified-search-v1.md), Q-USR1–Q-USR11 [Approved]); US1 core approved 2026-12-10; **US2 implemented** 2026-12-10 (feature `unified_search`, vanilla creative inventory and recipe book; game tests pass). US2.1 (2026-12-10): Inventory Search reuses the matching (Q-USR7 revised), with `#tag` and identifier queries and a wider field ([inventory-search-v1 §15.11](../qol/specifications/inventory-search-v1.md#1511-unified-search-matching-and-adaptive-width-us21-2026-12-10)). US2.2 (2026-12-10): items inside Shulker Boxes and bundles, the Search category ([inventory-search-v1 §15.12](../qol/specifications/inventory-search-v1.md#1512-search-inside-containers-and-the-search-category-us22-2026-12-10)). Stays open: PO approval, manual QA US-01–US-06, IS-10 and IS-11. The viewer part is done: RV3 (2026-12-22, [spec §17](../qol/specifications/unified-search-v1.md#17-recipe-viewers-rv3-2026-12-22)) | [product brief](../qol/product/unified-search.md) |
| BL-RV1 | Bug | With REI installed, `Ctrl+F` focuses nothing: Inventory Search gives the shortcut up when any recipe viewer is present, but REI has no default key for its search. JEI is not affected | Found by RV2, 2026-12-22, on Fabric 26.3 and 26.4 | **Fixed by RV3**, 2026-12-22: Unified focuses REI's search ([spec §17.4](../qol/specifications/unified-search-v1.md#174-ctrlf)) | [RV2](../discovery/rm3-recipe-viewers.md#results) |
| BL-US2 | Bug | Search Core's fold (`SearchText.fold`, and the Settings copy `WorkspaceNavigation.normalize`) removes every Unicode mark: Japanese voicing marks, Indic and Thai vowel signs are lost (`ダイヤモンド` → `タイヤモント`; 8 Hindi item-name collisions). Affects Inventory Search, Sound Control, Enhanced Statistics, Keyboard Map, Settings | Found 2026-12-10 by US0 experiment E1 (Verified); fix [Approved 2026-12-10] (Q-USR8) | **Resolved** 2026-12-10 (US1): one shared fold, `unified.client.text.SearchFold`, used by Search Core and Settings; unit tests and the Inventory Search, Enhanced Statistics and Settings game tests pass | [spec §6.1](../qol/specifications/unified-search-v1.md#61-fold-and-tokens-d9-bl-us2-q-usr8) |
| BL-US3 | Bug | Shared fold keeps Arabic harakat, shadda and hamza signs (outside the approved diacritic blocks): `اخضر` no longer finds `أخضر`, which the pre-US1 fold allowed (414 of 1,658 Arabic item names have hamza-bearing letters, 10 carry harakat). Affects every search in Arabic | Found 2026-12-10 in US1 on the E1 data (Verified); correction approved 2026-12-10 by the US2 brief (Q-USR12) | **Resolved** 2026-12-10 (US2): the shared fold also removes U+064B–0655 and U+0670 (harakat, shadda, sukun, maddah and hamza above/below, superscript alef) and keeps every other mark and letter; no new item-name collision in ar_sa or zlm_arab; Settings, Search Core and Unified Search regression tests | [spec §6.1](../qol/specifications/unified-search-v1.md#61-fold-and-tokens-d9-bl-us2-q-usr8), [§14](../qol/specifications/unified-search-v1.md#14-product-owner-decisions) |
| BL-WEB1 | Feature | Official website on GitHub Pages (RM1): Svelte, Vite, TypeScript, `website/`, en-US and pt-BR, feature pages with stable deep links, GitHub Actions deployment | [Approved 2026-12-10]; routing and deployment documented in RM1 | Implemented; PO visual approval pending | [release plan §7–§8](release-plan.md#7-official-website-rm1) |
| BL-WEB2 | UX | External documentation links (RM2): `[i]` per feature and a Changelog entry in Unified Settings, opened only on click, no network access otherwise | [Approved 2026-12-10] | Pending (RM2) | [release plan §10](release-plan.md#10-external-documentation-links-rm2) |
| BL-REL1 | Infrastructure | Release preparation: public changelog, public feature history, release-commit resolution, reproducible artifacts, QA1 checklist; no automation yet | Policy [Approved 2026-12-10]; commit-resolution workflow [Proposed] | Pending (QA1, REL1) | [release plan §3, §9](release-plan.md#9-public-changelog-and-feature-history) |
| BL-RW1 | Research | Reference World: RW1 construction (PO), RW2 audit and snapshot integration, RW3 Void Laboratory | Specification [Approved]; schedule [Approved 2026-12-10]: not a release prerequisite | RW1 in progress (PO) | [Reference World](../benchmarks/reference-world.md) |
| BL-T1 | Bug (tests) | Intermittent `runGameTestInventorysearch` failure "and put it back" (`keysWhileFocused`): two real mouse clicks on one slot a few ticks apart can fall inside vanilla's 250 ms double-click window, so the second click is not a plain put-back; wall-clock dependent | Observed 2026-12-08 (R2.2): 1 failure in 5 runs, the other 4 and the baseline passed; vanilla inventory state, not R2.2 code | Pending: wait out the double-click window or synchronise the clicks in the game test. Not reproduced in R2.3's or R2.4's full sequential runs (2026-12-09); not reproduced in US1's or US2's targeted `runGameTestInventorysearch` runs (2026-12-10, one run each, both passed first time). **Reproduced twice in a row in US2.2 (2026-12-10)**, at the same assertion, before any US2.2 Mouse Tweaks change; the cause matches the entry (vanilla `MouseHandler.DOUBLE_CLICK_THRESHOLD_MS` = 250 ms; a second press inside it is a pick-up-all). Mitigated in the test only: `keysWhileFocused` now waits 8 ticks before the second click. Stays open until further runs confirm | [consolidation discovery §22](../discovery/unified-consolidation-java-rust.md#22-r22-implementation-record-qol-in-java) |
| BL-FR1 | Feature | Customisable HUD positions (a HUD editor): Armor HUD's placement is isolated in `ArmorHudLayout` so such a system can replace it; on screens too narrow for the strip it is hidden rather than moved | [Deferred] after the first release (feature freeze; FR1 brief excludes a HUD editor) | Pending | [armor-hud-v1 §8](../qol/specifications/armor-hud-v1.md#8-limitations) |
| BL-SC8a | Integration | Shulker summary and third-party protection: consult claim and region APIs (plugins and mods) before answering `unified:shulker_summary` on remote servers, so the provider could be safely on by default there; never by simulating an interaction | [Proposed] after the first release (feature freeze); recorded by the PO's SC8 decision 2026-12-11 | Pending | [§A12](#a12-server-companion-follow-ups) |
| BL-SC8b | UX | Authoritative Shulker summary icons are plain items (the server sends ids, no components): no enchantment glint, potion colour or custom model | Known limitation (SC8) | Pending | [§A12](#a12-server-companion-follow-ups) |
| BL-ED1 | UX | Enhanced Debug metric groups have no title on Minecraft 26.3 (26.3 debug groups take no title or accent; the first line names the metric) | Recorded by the PO 2026-12-22 as a remaining item | Pending | [Enhanced Debug §12](../qol/specifications/enhanced-debug-v1.md#12-remaining-items), [§A13](#a13-enhanced-debug-remaining-items) |
| BL-SC9 | Bug (CI) | Server workflow: the "Server game tests" step ends in failure after about 30 minutes (run 50820350468, 2026-12-21) | Recorded by the PO 2026-12-22: **must be resolved before release** | **Done** 2026-12-22 (`6925132`; hosted run 51068875410 green) | [§A13](#a13-enhanced-debug-remaining-items) |
| BL-MP1 | Bug (tests) | `AT3-FABRIC-MULTIPLAYER` cannot run on 1.21 and 1.21.1: Fabric's game-test module starts no in-process dedicated server there; the case answers BLOCKED | Found 2026-12-30 | **Resolved** 2027-01-01: `AT3-FABRIC-QUIT-PING` makes the same checks with the packaged client and a server in its own process; the old case is NOT_APPLICABLE on those two versions | [§A14](#a14-fastquit-and-fast-ip-ping-against-a-dedicated-server-before-1212) |
| BL-SA1 | Bug | **Shulker Access refuses every storage on installed Fabric games of Minecraft 1.21 to 1.21.11** (nothing is moved or lost): it found the game's fields by names that only development launches have there | Found 2026-12-30. **Corrected in the code on 2027-01-01** (`83640e71`) | **Resolved** 2027-01-01: verified in single player on installed games and, with the packaged JARs, on dedicated servers of every Fabric version | [§A15](#a15-shulker-access-on-installed-fabric-games-before-261) |
| BL-SA2 | Research | Before Minecraft 1.21.2, when the server alone changes the cursor of an open menu, the client keeps the old menu counter (vanilla), so Shulker Access refuses requests as STALE until the next full update. Nothing is written. Seen with raw test requests; whether a player can notice it was not tested | Found 2027-01-01 | Pending | `Sa2FabricScenario.duplicateAndReusedIds` |
| BL-SA3 | Bug | **Inventory Tabs stay hidden on an open container when the server answers `BUSY` to its first question.** The client never asks again until the container is opened again. Nothing is written | Found 2027-01-01: `SA3-TCP` failed once on Fabric 26.3 (the cause of that run is inferred, its log has no answer); a test that forces `BUSY` shows the defect (one run) | **[Proposed]** correction on `wip/tabs-first-observation-busy`, waiting for the PO: ask again at most four times, 50 to 400 ms apart, as gestures do since SA4.1. It changes the approved "one per menu" | [Inventory Tabs, availability](../qol/specifications/inventory-tabs-v1.md#availability) |
| BL-T2 | Bug (tests) | `AT2-TABS` ("the selected box was shown … on every frame") needs more than 100 frames within a fixed number of ticks, so a slow machine fails it with no wrong frame | Found 2027-01-01 on the laptop, Fabric 1.21.2: 97 frames with two other queues running, 106 alone; 0 wrong each time | Pending. The check was not changed; the repeat ran alone | `InventoryTabsGameTest.selectionConsistency` |
| BL-TR1 | Translation | The Portuguese client texts call the Ender Chest "baú do End" and "baú do Ender", and the trial spawner "gerador de desafios"; Minecraft's own names are "Baú de Ender" and "Gerador do Desafio". The website uses Minecraft's names since 2026-12-31 | Found 2026-12-31 | **Corrected** 2027-01-01. The cause was Unified's own text files; Minecraft's translations, lookup, mappings and resource packs were never involved. They also said "baús do Fim" and "shulker boxes". `VanillaNamesTest` compares every Portuguese text whose English form names one of five blocks with Minecraft's name | `assets/*/lang/pt_br.json` |

## A1. Inventory Tabs layout

Requirements [Approved 2026-12-01]:

- Tabs stay a **horizontal row**. Vertical or side placement is not coming
  back ([inventory-tabs-v1 §21.1](../qol/specifications/inventory-tabs-v1.md#211-placement-approved-2026-12-01)).
- Tabs get a **dedicated region above Inventory Search** (BL-IT1), so the two
  stop competing for the same band.
- The stable world-position order ([§21.2](../qol/specifications/inventory-tabs-v1.md#212-order-approved-2026-12-01))
  is kept; pagination never reorders containers.
- The player inventory's **one tab per page** (Q-IT15) needs improvement
  (BL-IT2). Since MG3 (2026-12-02) the tabs have their own row at the
  container's full width: 7 slots (‹, five tabs, ›). Whether that is enough
  stays Q-IT15.
- **Small screens** (Q-IT16: no tabs when there are fewer than 18 px above
  the container) are revisited once the modular layout exists (BL-IT3).
- Server-authoritative switching
  ([§20.2](../qol/specifications/inventory-tabs-v1.md#202-mechanism-verified-by-the-game-test))
  is unchanged by any layout work.

## A2. Inventory Search placement

Requirements [Approved 2026-12-01] (BL-IS1):

- A dedicated horizontal region **below Inventory Tabs and above the vanilla
  inventory**.
- Never over container titles (today the field sits in the title row of
  chests, [inventory-search-v1 §5.1](../qol/specifications/inventory-search-v1.md#51-placement-inferred-from-21-sizes-to-be-confirmed-in-game-is-t2)).
- No overlap with other mods' controls, as far as they can be detected
  (no universal promise; see the [discovery §4](../discovery/modular-inventory-gui.md#4-compatibility-investigation)).
- Preserved: Ctrl+F, focus and keyboard handling, Mouse Tweaks interactions,
  and the current query reset (a new screen starts empty) unless the PO
  changes it later (Q-IT10).

## A3. Known compatibility issue KI-IS1

[KI-IS1](../qa/pending-manual-tests.md#known-issues) stays **Open, not
fixed**. The modular layout (BL-GUI1, BL-IS1) is a possible long-term
solution, because the field leaves the title row where Inventory Profiles
Next's button is. That is not a promise: Inventory Profiles Next's button
position and registration were not verified, and Unified does not promise
compatibility with every third-party GUI mod.

## A4. Experimental features

Pending changes [Approved 2026-12-01], **not implemented**:

- **BL-EX1 (Q-EX1):** new experimental features default to individually OFF.
  Turning the global gate on must not enable an experimental feature by
  itself. Saved explicit ON/OFF choices are kept. Today Inventory Tabs, with
  no stored choice, follows its approved default ON once the gate is on
  ([integration §23.5](../architecture/unified-settings-integration.md#235-upgrade-from-earlier-builds)).
  Open detail: whether Inventory Tabs itself changes to default OFF, which
  reverses Q-IT11 for players without a stored choice.
- **BL-EX2 (Q-EX2):** promoting a feature to stable never silently overwrites
  a player's stored choice. Players without a stored choice get the stable
  default, as today.
- **BL-EX3:** the "(Experimental)" suffix is truncated in narrow sidebars and
  shows only in the tooltip. Needs a visible indicator (for example a short
  badge or icon) that survives truncation.
- **BL-EX4:** runtime eligibility (gate AND choice) stays computed in the Core,
  never from how a switch is drawn (locked, greyed). Already true; any UI
  change keeps it.

**Product direction clarified 2026-12-06 (BL-DOC1; documentation follow-up pending):**

- **Q-EX2:** promotion from Experimental to Stable must never overwrite a
  player's explicitly stored ON/OFF choice. The question of the default for
  users *without* a stored choice is separate; give the Inventory Tabs
  stable-default decision its own identifier instead of reusing Q-EX2.
  Until that separate decision and implementation, keep the current behavior.
- **Q-EX1 / Q-IT11:** new experimental features should default individually
  OFF; enabling the global experimental gate must not enable them. Existing
  explicit preferences must be preserved. Inventory Tabs currently defaults
  ON individually and is a **temporary legacy exception**, not evidence that
  the general rule was implemented. Do not silently change existing users.
- **QA states:** use `Blocked` (not `Pending (blocked...)`) when the EULA is
  a genuine prerequisite preventing execution, with the reason in the case.
  After acceptance, return to `Pending` until the test actually runs.
  No blocked runtime test is being marked Passed by this decision.
- **TI-01–TI-05:** consolidate redundant pre-TP1 manual scenarios only
  after mapping them to current behavior and preserving regression coverage
  and historical evidence. Do not remove cases blindly.

These decisions do **not** constitute implementation, QA execution, or EULA
acceptance. Reconcile the Settings specification and QA case statuses in a
separate targeted documentation change.

## A5. GUI themes

Requirements [Approved 2026-12-01]:

- Initial themes **Vanilla** (default), **Dark**, and a third theme first
  called **Transparent**. On 2026-12-02 the PO renamed it **Glass** and
  defined it as a frosted, layered glass material inspired by Liquid Glass and
  glassmorphism, **not** simple transparency. Documents written before that
  date keep "Transparent" as history.
- Shared semantic style tokens; consistent look across Unified GUI
  contributions; accessible contrast; localized setting labels (`en_us`,
  `pt_br`); no gameplay change; no world data; safe fallback to Vanilla;
  correct at every GUI scale and resolution.

Requirements added by the PO's brief "GUI Theming & Modular Screen
Architecture Discovery" [Approved 2026-12-02]:

- **Full vanilla GUI theming (BL-TH2):** the themes cover vanilla inventory
  screens, containers, furnaces, workstations and other block screens, not
  only Unified's widgets. Broad architectural coverage; not every screen in
  V1; incremental milestones by screen family.
- **Theme Engine (BL-TH3):** a small, extensible system, not a styling
  framework. Theme identity, semantic tokens, screen-specific rendering,
  layout geometry and feature behavior stay separate. Themes never affect
  inventory transactions.
- **Dark (BL-TH4):** cohesive dark neutrals, clearly separated slots,
  high-contrast text, subtle borders; not uniformly black.
- **Glass (BL-TH5):** translucent, frosted, layered; blur when technically
  feasible; soft highlights and luminous edges; readable over bright and dark
  worlds; must not simply remove the background. Apple's artwork and
  implementation are never copied.
- **Screen-family adapters (BL-TH6):** each family of screens contributes
  its own treatment; no single Mixin for every container; vanilla screen
  instances are not replaced unless necessary; input, slots,
  synchronization, accessibility and tooltips are preserved.
- **Blur (BL-TH7):** whole-screen and selective blur investigated separately;
  no native code or custom renderer for styling.
- **Precedence (BL-TH8):** themes off means vanilla and resource-pack
  appearance exactly; compatibility and opt-out over forcing Unified
  graphics onto other mods' screens; no universal compatibility claim;
  KI-IS1 stays open until verified.
- **Accessibility (BL-TH9):** Glass has a safe high-contrast fallback;
  usability is never traded for effects.
- **Performance (BL-TH10):** a budget per theme kind (static textures,
  translucent panels, whole-screen blur, selective blur, advanced effects);
  no invented results.
- **Advanced effects (BL-TH11):** research only.
- **Roadmap status (2026-12-05):** TH0 (spec approval, Q-TH1 to Q-TH11) has
  not happened; TH1 to TH8 are not started. No theme code exists.
- Default theme `vanilla`; choices `vanilla`, `dark`, `glass`; persistence in
  Unified's existing JSON configuration, portable, without redundant storage
  (BL-CP1).

Scopes, with different risk and effort:

1. **BL-TH1:** theme **Unified-owned components** (tabs, search field, page
   buttons, overlays that use the shared drawing helpers). Lowest risk; the
   first theme milestone.
2. **BL-TH2:** full vanilla screens (backgrounds, slots, decorations).
   Touches resource-pack interplay and other mods' screens; delivered family
   by family.

Design: [discovery §5](../discovery/modular-inventory-gui.md#5-theme-feasibility),
[spec §6](../qol/specifications/modular-inventory-gui-v1.md#6-theme-model-proposed)
(first model, Unified-owned components);
[GUI themes discovery](../discovery/unified-gui-themes.md) and
[unified-gui-themes-v1](../qol/specifications/unified-gui-themes-v1.md)
(full scope, 2026-12-02: theme identities, Theme Engine, family adapters,
Glass levels and fallbacks, precedence, configuration, accessibility,
budgets, roadmap TH0 to TH8, questions Q-TH1 to Q-TH11).

## A6. Configuration portability

BL-CP1: the selected theme and any layout preferences are stored as stable
ids in Unified's JSON configuration and follow the
[portability contract](../architecture/unified-config-portability.md) (own
file, `schemaVersion`, explicit choices only, unknown fields kept, atomic
writes, no pixel coordinates or machine data). Import and export stay
**not implemented** (Q-CP1 to Q-CP3).

## A7. Future Graphics research

**BL-G1 — Minecraft 26.3 depth, motion vectors and temporal jitter
feasibility** [Approved 2026-12-01 as a research item]. Part of future
Unified: Graphics research
([graphics discovery §13](../discovery/unified-graphics-rust-vulkan.md#13-pending-research-depth-motion-vectors-and-temporal-jitter)),
not of the inventory GUI work. Questions:

- Access to the depth buffer.
- Previous and current camera matrices.
- Motion-vector reconstruction versus explicit render passes.
- Temporal jitter control.
- OpenGL and Vulkan backend differences.
- Shader pipeline integration.
- FSR feasibility.

No Graphics or Rust code is written for it now.

Findings (2026-12-02, [minecraft-rendering-temporal-data](../discovery/minecraft-rendering-temporal-data.md)):
depth is a sampleable `D32_FLOAT` reversed-Z attachment, reachable inside
Fabric's level render events; vanilla produces no motion vectors and keeps
no previous-frame matrices; jitter needs one Mixin where the level
projection is uploaded (culling and GUI already use separate matrices).
Questions Q-G8 and Q-G9 there.

## A8. Target Info parity

From the PO's brief "Target Info / Jade Feature Parity Audit" (2026-12-02):
the PO found missing Trial Spawner information and wrong animal owners
compared with Jade. Audit: [target-info-jade-parity-audit](../discovery/target-info-jade-parity-audit.md);
spec record: [target-info-v1 §18](../qol/specifications/target-info-v1.md#18-jade-parity-audit-2026-12-02).
Requirements stated by the PO [Approved 2026-12-02]: client-only by default,
no invented data, no misleading cooldowns, no incorrect owners, no server
requirement, no world changes.

- **BL-TI1 (P0):** horses, donkeys, mules, llamas and camels never sync
  their owner, so a tamed one shows no owner line, like an untamed animal.
  Offline wolf and cat owners show "unknown player" where Jade names them
  (Jade uses its server part or a client Mojang profile lookup, which the
  approved non-goal "no profile lookups" excludes for Unified). Batch TP1.
  **Done 2026-12-02:** "Tamed" for the horse family, "Tamed (owner name
  unavailable)" when only the UUID is known, session memory and Minecraft's
  local name cache; unit and focused game tests pass; manual cases TI-06 and
  TI-07 pending.
- **BL-TI2 (P1):** trial spawner and vault states, Ominous flags, the
  spawner's mob and the player's own vault eligibility are client-available.
  The remaining spawner cooldown is server-only: no exact countdown,
  at most a labeled estimate (Q-TI14). Batches TP2, TP5.
  **TP2 done 2026-12-02:** states, Ominous flags, synced mob, "Cooling down"
  without time, "Reward available to you" only when the server lists the
  player; unit and focused game tests pass; manual TI-08 to TI-12 pending.
  The TP5 estimate and exact timers remain pending.
- **BL-TI3, BL-TI4 (P1–P3):** client-available block and entity information
  (audit §4). Batches TP3, TP4.
  **TP3 done 2026-12-03:** mob spawner mob, note block, composter, hopper,
  cauldrons, unstable TNT; unit and focused game tests pass; manual TI-13 to
  TI-18 pending. Further block candidates (respawn anchor, own power,
  chiseled bookshelf, more crops) remain pending.
  **TP4 done 2026-12-13:** villager profession and level, horse speed and
  jump, llama strength, armor and toughness, baby, zombie-villager
  converting, lectern and jukebox; zero companion queries; unit and game
  tests pass on 26.3 and 26.4; manual TI-19 to TI-21 pending
  ([target-info-v1 §24](../qol/specifications/target-info-v1.md#24-tp4-client-synced-entity-details-implemented-2026-12-13)).
- **BL-TI5 (P3):** values that need server data stay out of client-only
  Target Info and are listed so they are never approximated silently.
  **TI-D2 (2026-12-11):** each candidate's vanilla sync status verified;
  server-only values grouped into the proposed `unified:entity_owner`
  (TI-O1), `unified:block_progress` (TI-B1) and `unified:entity_timers`
  (TI-E1) capabilities; client-synced values (villager level, horse stats,
  armor, baby, converting) moved to TP4;
  [discovery](../discovery/target-info-provider-discovery-ti-d2.md),
  PO decisions D1–D8 open.
- **BL-TI6 (P2):** presentation rules for exact, estimated and unknown
  values.
- **BL-TI7 (P3, research):** an optional server companion, separate from
  QoL, never a dependency. SC0 (discovery and specification) done
  2026-12-03: [discovery](../discovery/unified-server-companion.md),
  [architecture](../architecture/unified-server-companion.md),
  [protocol V1](../specifications/unified-server-protocol-v1.md), all
  [Proposed]. The PO decided Q-SC1 to Q-SC12 on 2026-12-03 (discovery §18).
  Milestones; each later one starts only with its own PO brief:
  - **SC1 Shared protocol: Done 2026-12-03.** Plain-Java `:libs:protocol`
    with frames, codecs, limits, negotiation, request identity, rate and
    time budgets, validation order, timed snapshots and shared byte-level
    vectors; 117 unit tests (protocol V1 §12). Not used by any mod yet; no
    artifact added to `dist/`.
  - **SC2 Fabric server and client integration: Done 2026-12-03.**
    `:mods:server` (Unified Server Fabric) with one provider (trial spawner
    exact cooldown), dedicated and integrated (singleplayer) server, QoL
    client half used automatically while Target Info is enabled (Q-SC9);
    [architecture §8](../architecture/unified-server-companion.md#8-sc2-implementation-fabric-2026-12-03),
    [target-info-v1 §22](../qol/specifications/target-info-v1.md#22-sc2-server-backed-trial-spawner-cooldown-implemented-2026-12-03).
    In `dist/server/` since SC3; manual cases SC2-01 to SC2-08 pending; the
    dedicated-server real-network runtime run is pending (EULA in the run
    directory).
  - **SC3 Performance, security and real-network validation: partly done
    2026-12-03.** Done: simulated-load benchmark (`runBenchmarkServer`,
    JFR; spark not used, no new dependency), security and lifecycle game
    tests incl. fuzzing, two server fixes (late frames after disconnect,
    unbounded opt-in rejection logs), reply buffer allocation, client
    backoff on consecutive `BUSY`, `dist/server/` with `verifyDist`;
    [architecture §9](../architecture/unified-server-companion.md#9-sc3-validation-fabric-2026-12-03).
    **Blocked:** real-network validation until the user accepts the
    Minecraft EULA in the test run directory (§8.4); manual SC3-01 pending.
    Q-SC13 (refusal cost outside the time budget) approved and done in
    SC3.1.
  - **SC3.1 Overload hardening: Done 2026-12-03.** Early admission before
    decoding, `BUSY`/`FAILURE` once per quiet window, silent drops, HELLO
    throttle before decoding, full admitted cost charged to the time budget,
    connection-wide client backoff;
    [architecture §10](../architecture/unified-server-companion.md#10-sc31-overload-hardening-2026-12-03).
    Remaining: per-packet Minecraft/Fabric cost before the handler (not
    controllable from the companion); real-network flood check (SC3-03,
    blocked on the EULA).
  - **SC4 Paper plugin adapter: partly done 2026-12-03.** `:plugins:paper`
    (Unified Server Paper) implemented with the same protocol through the
    shared `CompanionEndpoint`/`CompanionConfig` (Fabric refactored onto
    them), unit tests, `paper.yml` CI, `dist/server/` with `verifyDist`;
    Paper networking verified in bytecode;
    [architecture §11](../architecture/unified-server-companion.md#11-sc4-unified-server-paper-2026-12-03).
    **Blocked:** the real-network test (`runGameTestPaper`,
    `runGameTestPaperNoQol`) until the user accepts the Minecraft EULA in
    `tests/server-runtime/build/run-paper/`; manual SC4-01 to SC4-05
    pending. Not measured: Paper-side per-query cost (needs the running
    server).
  - **SC4.1 Paper validation and benchmark: partly done 2026-12-04.**
    Offline adapter benchmark (`:plugins:paper:runAdapterBenchmark`) and a
    same-day Fabric baseline measured; in-server benchmark
    (`:tests:server-runtime:runPaperBenchmark`) and extended network
    scenarios implemented;
    [benchmark](../benchmarks/unified-server-paper-sc4-1.md),
    [architecture §12](../architecture/unified-server-companion.md#12-sc41-paper-validation-and-benchmark-2026-12-04).
    **Blocked on the EULA (same directory):** `runPaperBenchmark`,
    `runGameTestPaper`, `runGameTestPaperNoQol`; then record Paper TPS/MSPT,
    per-query cost, GC and the network flood counters. Not planned without
    approval: 100 real connected players (needs a bot client framework).
  - **SC7 Server administration and diagnostics: done 2026-12-10.**
    Read-only `/unified help|status|validate|stats|player` on both
    companions, shared in `libs/protocol`;
    [architecture §13](../architecture/unified-server-companion.md#13-sc7-server-administration-and-diagnostics-2026-12-10).
    Open: Q-SC14 (Fabric fallback level), Q-SC15 (output language). Paper
    commands on a real server: manual SC7-01 to SC7-04. No reload or
    session-reset command (not approved).
  - **SC5 High-value providers:** horse-family owner and offline owner
    names, one at a time (the trial spawner cooldown, first listed here,
    was delivered early in SC2; vault history deferred
    beyond the MVP, Q-SC5); later timers
    (furnace, brewing, breeding, growth) per the discovery §14 matrix.
  - **SC6 Mixed-population validation:** vanilla and Unified clients
    together on Fabric and Paper test servers; manual QA; release
    readiness.
  Container contents stay out of scope (Q-SC7).

## A9. Multi-loader and Rust-First architecture

Source: [MDA0 discovery](../discovery/multiloader-rust-first.md) and the
[proposed architecture](../architecture/multiloader-native-architecture.md)
(2026-12-08). Goals [Approved 2026-12-08]: Fabric and NeoForge for every
applicable mod; Rust-First, not Rust-only; gradual migration; Linux-first;
Windows and Linux; future Vulkan and FSR. Implementation choices are
[Proposed].

- **BL-MDA1:** common + thin adapters, Unified-owned platform interface, no
  Architectury runtime dependency (option C; direction [Approved 2026-12-08]).
  MDA1a (2026-12-08, [discovery §19](../discovery/multiloader-rust-first.md#19-mda1a-neoforge-build-and-runtime-feasibility-2026-12-08))
  ran one shared code base in Fabric and NeoForge development clients and
  recommends Loom-compiled common code. Next step, if approved: MDA1b,
  starting with `libs/settings`.
- **BL-MDA2:** the NeoForge native-access question decides whether native
  features can work on NeoForge (LWJGL routing, upstream request, or JVM-only
  there). Next step, if approved: MDA2a, a development-only health-probe mod
  loaded in-game on Fabric and NeoForge.
- **BL-MDA3:** the native bridge contract from the spike
  (`spikes/native-ffm`); no production module until MDA2b is approved.
- **BL-MDA4:** no QoL or Optimizations feature has a measured CPU bottleneck;
  the matrix is in discovery §11. Graphics SDK work (FSR) is the first native
  code expected to stay.
- **BL-MDA5:** packages listed in discovery §12; only the user-local Rust
  toolchain is installed (MDA1a).
- **BL-MDA6:** checkpoints in discovery §13.
- **BL-MDA7 to BL-MDA9:** gaps MDA1a found ([§19.11](../discovery/multiloader-rust-first.md#1911-remaining-neoforge-limitations));
  MDA1b closed BL-MDA7 (except JarJar nesting) and prototyped BL-MDA9
  ([§20](../discovery/multiloader-rust-first.md#20-mda1b-production-style-neoforge-validation-2026-12-08)).
- **BL-MDA13 to BL-MDA15:** found by MDA1c ([§21](../discovery/multiloader-rust-first.md#21-mda1c-settings-multi-loader-foundation-2026-12-08)).
- **BL-MDA10 to BL-MDA12:** found by MDA1b ([§20.12](../discovery/multiloader-rust-first.md#2012-risks-prerequisites-for-mda1-and-decisions)).

No production code, module layout, version or `dist/` entry changes for these
items until the PO approves a milestone.

**MDA-R0 (2026-12-08):** the per-mod migration path of BL-MDA1 (Optimizations
next, Q-MDA28) is superseded by BL-R1 to BL-R5; BL-MDA10 is reframed as
client vs server companion (BL-R5); BL-MDA12 ends with BL-R2; BL-MDA14 is
replaced by BL-R6. Every Q-MDA decision is reclassified in the
[consolidation discovery §18](../discovery/unified-consolidation-java-rust.md#18-superseded-and-affected-decisions).

## A10. Consolidation, Java and build profiles

Source: [MDA-R0 discovery](../discovery/unified-consolidation-java-rust.md)
(2026-12-08). Directions [Approved 2026-12-08]: one client JAR per loader,
one optional server JAR per platform, Fabric and NeoForge (Paper kept),
Rust-First, Java 25 as the only long-term JVM language, explicit
development / preview / production builds, CachyOS first with Windows
supported. Q-R1 to Q-R13 and Q-U1 to Q-U6 were approved on 2026-12-08
(Q-R3 superseded by Q-U3; Q-U2 and Q-U6 conditional), as architecture
only: each milestone still needs its own brief. R1a (BL-R9) and R1 (BL-R1, on Fabric) are done; R2 waits for Product Owner approval.

- **BL-R1:** discovery §4–§7; configuration files, keys, translation
  namespaces and feature ids unchanged; old mod ids declared incompatible.
- **BL-R2:** discovery §2 and §8; order Optimizations → QoL leaves →
  Settings → remove Kotlin; acceptance checks in §8.4.
- **BL-R3:** discovery §9–§11; separate `previewJar` task, no profile
  property, verification by source-set output.
- **BL-R4:** discovery §5.3–§5.4.
- **BL-R5:** discovery §13; protocol unchanged; EULA-blocked real-network
  gaps (BL-SC1, BL-SC2) unchanged.
- **BL-R6:** discovery §15.
- **BL-R9:** [packaging guard](packaging-guard.md); remaining work: R1
  universal contract for the consolidated client and reproducible assembly
  (§6), R2 Kotlin-free checks (§7), R3 profile contracts (§8).
- **BL-R7, BL-R8:** [universal JAR discovery (R0.1)](../discovery/universal-jar-feasibility.md)
  §18–§20; spike in `spikes/multiloader/universal/`; dedicated-server
  reproduction in its §10.1.

Order proposed (discovery §17): R1a packaging guard → R1 client
consolidation on Fabric → R2 Java → R3 build profiles → R4 NeoForge client
and server → MDA2a. Windows checkpoints in discovery §17.3. **Since
2026-12-10** the [roadmap](../../ROADMAP.md) places V1 before R3 and MDA2a
after the first release.

## A11. Performance benchmarks

Source: [B0 baseline](../benchmarks/b0-mobile-reference-baseline.md) and
[methodology](../benchmarks/methodology.md) (2026-12-08). No confirmed Unified
bottleneck; budgets [Proposed] in the baseline §11. Re-run `world-v1` at
each checkpoint (R2.3, R2.4, R3, R4, MDA2, graphics work) and compare with
campaign `b0-20261208-mobile`. Production optimizations need PO approval.

Budgets **[Approved 2026-12-09]** (R2.3 brief) as engineering targets, not
release gates: startup overhead ≤ 200 ms; component initialisation
≤ 100 ms; average FPS regression < 3 %; p99 frame time < 5 %; TPS 20;
MSPT overhead ≤ 1 ms; RSS ≤ +100 MiB; heap after GC ≤ +20 MiB; disabled
features ≈ no Unified.

R2.3 (2026-12-09): the Settings feature probe was added and measured before
and after the migration on `desktop-reference`
([consolidation discovery §24](../discovery/unified-consolidation-java-rust.md#24-r23-implementation-record-settings-in-java));
`world-v1` was not re-run (BL-B6). The B0 launch gate failed NeoForge
`runClient` at configuration ("gameDirectory has no value"); fixed in R2.3
by resolving run directories lazily.

B1 (2026-12-09): [desktop reference baseline](../benchmarks/desktop-reference-baseline.md)
(partial: startup, memory and 30 FPS complete; unlimited-FPS rendering cut
by a power outage at n = 1–2) and the
[Kotlin-free comparison](../benchmarks/b1-kotlin-free-comparison.md):
budgets met where measured, FPS and p99 budgets not evaluated; Fabric API
≈ 1.0 s of startup confirmed; no confirmed Unified bottleneck. BL-B6 and
BL-B3 (desktop) done, BL-B2 partly; BL-B7 and BL-B8 proposed.

RM0 (2026-12-10): B1 stays closed and is not restarted; BL-B7 and BL-B8
form milestone BI1, implemented before the next full-scale campaign but not
a first-release prerequisite; B2 is not an automatic release blocker;
release preparation prefers short, focused checkpoints
([release plan §11](release-plan.md#11-performance-work-during-release-preparation)).

US0 (2026-12-10): **all benchmark campaigns are suspended**, checkpoints
included; the BL-B items stay open and nothing is implemented or measured
until the conditions of the
[benchmark policy](../benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10)
are met.

## A12. Server companion follow-ups

From SC8 (2026-12-11, [architecture §14](../architecture/unified-server-companion.md#14-sc8-integrated-server-data-and-the-shulker-summary-2026-12-11)).

- **BL-SC8a:** `providers.shulker_summary` is off by default on remote
  companions [Approved 2026-12-11] because third-party protection (claims,
  regions, WorldGuard-like plugins, Fabric claim mods) is not consulted.
  Integrating their public APIs, where they offer a read-only "may this
  player open this container" query, is future work outside SC8. Never
  simulate an interaction to find out.
- **BUG-SC8-01 (SC8.1, 2026-12-11):** the authoritative Shulker summary
  (and every companion answer) did not work on a real Paper server: the
  client sent HELLO before its own channel registration and Paper dropped
  the WELCOME. **Fixed in code** on the client (HELLO from a client tick
  only; no phantom pending requests) and on Paper (held frame delivered on
  `PlayerRegisterChannelEvent`); root cause verified in bytecode, real
  network validation pending (manual SC8.1-01, runtime scenario `Paper`
  blocked on the EULA). Record:
  [architecture §14.7](../architecture/unified-server-companion.md#147-sc81-bug-sc8-01-paper-never-answered-2026-12-11).
- **BL-SC8b:** the summary carries item ids only, so Target Info draws the
  plain item. Sending selected presentation components would need a schema
  change and a size review.

### Acceptance: compile race under concurrent scenarios (found 2026-12-14, SC9.3; fixed in SC9.3.1)

**Resolved 2026-12-14 (SC9.3.1).** Cause: the runner's prepare build ran
`<launch tasks> -x <launch tasks>`, and Gradle's `-x` also excludes the
dependencies only those tasks need, so it built nothing; every concurrent
launch compiled. On 26.4 the source adapters were also declared never up to
date, so every launch deleted and rewrote the shared adapted-source tree
while the other launch compiled from it (`cannot find symbol` in an
untouched file). Fix: a root `prepareAcceptanceLaunch` task that depends on
the launch tasks' dependencies, incremental adapter tasks (a pristine
staging copy and an adapted copy with declared inputs and outputs), and a
cross-process Gradle build lock held by each launch until its game starts
(games still run two at a time). A failed prepare stops the run; launches
that still rebuild record `rebuilt-tasks.txt`. Tests:
`tests/acceptance/test_runner.py` (prepare never uses `-x`, every launch
shares the lock, rebuilds recorded) and a two-process Gradle check (one
waited on the lock while the other compiled; both succeeded).

Not explained: once, before the full validation, `mods/server/build/26.4/
classes/java/main` was missing while Gradle considered `compileJava` done
(the 26.4 server GameTest failed with `ClassNotFoundException`); a forced
recompile fixed it and it did not recur.

## A13. Enhanced Debug remaining items

Recorded 2026-12-22 when the PO accepted ED0–ED2 and approved ED2.1
([Enhanced Debug V1 §12](../qol/specifications/enhanced-debug-v1.md#12-remaining-items)).

- **BL-ED1:** 26.3's `DebugScreenDisplayer.addToGroup(Identifier, …)` takes
  no title or accent (Verified in the 26.3 client; 26.4 has
  `DebugGroup.Builder.titled`). On 26.3 a metric group shows its lines only:
  the entity count's first line names it, and the Food HUD line is
  self-describing. A fix needs a design (for example a title line drawn by
  the metric on 26.3 only) and PO approval.
- **BL-SC9:** the GitHub Actions `server` workflow's "Server game tests"
  step failed after about 30 minutes on the ED0–ED2 documentation push
  (run 50820350468, 2026-12-21), a change that touched no server code. Not
  investigated in ED2.1. The PO requires it resolved before release.
  **Cause found and corrected 2026-12-22 (SC9-CI):** test infrastructure,
  not the product or its tests. The resource governor refused every launch
  on GitHub's 4-core runners
  ([evidence](../architecture/autonomous-acceptance.md#github-hosted-runners-sc9-ci-2026-12-22)).
  Hosted run 51068875410 on `6925132` passed: the 26.3 game tests took 16 s
  and the 26.4 step 36 s.
- **Multiplayer qualification:** real Paper multiplayer passed the PO's
  manual check; Fabric and vanilla dedicated servers remain manual QA case
  ED-10 ([manual QA backlog](../qa/pending-manual-tests.md)).

## A14. FastQuit and Fast IP Ping against a dedicated server before 1.21.2

Recorded 2026-12-30. `AT3-FABRIC-MULTIPLAYER` uses the dedicated server Fabric's game-test module runs inside the game.
On 1.21 and 1.21.1 the tests use that module's 1.21.4 build without the class that prepares the server's world
(`olderGameTestModule` in the root build), so a singleplayer world starts beside the server and both stop each other
(run-7rjo4co_, 1.21.1). The case now answers BLOCKED there. It is a gap of the test, not a defect of Unified; the two
features' own scenarios pass on 1.21 and 1.21.1. Closing it needs either a small test Mixin that keeps the created
world for the server, or the same checks against a server in its own process.

**Resolved 2027-01-01** the second way: `AT3-FABRIC-QUIT-PING` (`QuitPingScenario`) runs on every version with the packaged
client and a real Fabric server process. It keeps every check of the old case: status pings by address and host name, no
reverse lookup with Fast IP Ping and one without it, and two rounds of joining and leaving with FastQuit that track no
local save while the server keeps the world. It passes on 1.21.1 and 1.21. `AT3-FABRIC-MULTIPLAYER` answers
NOT_APPLICABLE on those two versions and names it; nothing in the game or the features changed.

## A15. Shulker Access on installed Fabric games before 26.1

Found 2026-12-30 by the first `SA3-TCP` run outside 26.3 (1.21.11, run-hl1jmnhg).

- **Seen:** an ordinary chest is refused as storage that is not supported (`INVALID PARENT`). The refusal comes before any
  transaction, so no item is at risk. Everything else of the companion works there.
- **Cause:** `VanillaStorage` looks up private fields of the game by name (`items`, `carried`, `list` and others). Minecraft
  26.1 and later ship with those names. Before, an installed Fabric game has Fabric's intermediary names instead, so the
  lookups find nothing and the engine refuses. Checked: the official 1.21.11 server JAR has no class under the name used.
- **Reach:** the engine of single player uses the same class, so an installed Fabric client of 1.21 to 1.21.11 must be
  affected too (shown on 1.21.11 on 2027-01-01). The Fabric scenarios did not show it, because they start the client from
  the development launch, which has the names. NeoForge and Forge use the readable names at run time; their
  Inventory Tabs scenarios on installed games pass. `SA3-TCP` passes on Fabric 26.1.2, 26.2, 26.3 and 26.4.1. No other distributed class looks up fields of the game by name.
- **Corrected in the code 2027-01-01** (`83640e71`; approach approved by the PO that day). Each of the twelve lookups has Fabric's
  name as a second one, tried only where the first does not exist. Class and type stay exact, a missing field still refuses
  everything, and no check of the engine changed. `verifyRuntimeNames` compares every lookup (class that declares the field, both
  names, type) with the mappings of each 1.21.x target, and refuses any other lookup by name; it runs with `verifyDist`.
- **Shown on installed games** (single player, packaged client, `settings.sh start fabric game-…`): on 1.21.11 the JAR from before
  the correction fails (`INVALID`, detail 9: the storage is refused) and the corrected one passes. Both scenarios pass on all 12
  versions from 1.21 to 1.21.11: `Sa3Storage` (369 checks: every storage, every injected fault, item totals) and `Sa2Fabric`
  (the interface with simulated input).
- **Resolved 2027-01-01.** The plan `bl-sa1` passed on the laptop, 39 of 39 tasks: `SA3-TCP` with a real server on all 19 Fabric
  versions, `SA2-FABRIC`, `SA3-STORAGE` and `AT2-TABS` on the same 19, and Paper 26.3 (builds 273, 277 and 278, and the refusal of an
  unqualified build). Inventory Tabs passed again on all 19 NeoForge and 18 Forge targets with the new JARs, on installed games except
  NeoForge 1.21 (development launch). Runs that failed first and why: [session record](pre-rel1-handoff.md#the-bl-sa1-plan).

### BL-SA1 plan

Prepared 2026-12-31 from the code, the build caches and earlier runs. The approach is **[Approved 2027-01-01]** by the PO. Steps 2
to 4 are done, and the validation below passed on 2027-01-01.

**Affected names.** Twelve private fields: ten on 1.21 to 1.21.4, eleven on 1.21.5 to 1.21.11. Fabric's name for each is the same in every version that has
it (read from the mappings Loom uses for the 12 releases, 1.21 to 1.21.11).

| Class (Mojang's name) | Field | Fabric's name at run time | Versions |
| --- | --- | --- | --- |
| `Inventory` (`class_1661`) | `items` | `field_7547` | all 12 |
| `NonNullList` (`class_2371`) | `list` | `field_11115` | all 12 |
| `AbstractContainerMenu` (`class_1703`) | `carried` | `field_29205` | all 12 |
| `SimpleContainer` (`class_1277`) | `items` | `field_5828` | all 12 |
| `PlayerEnderChestContainer` (`class_1730`) | `activeChest` | `field_7864` | all 12 |
| `ChestBlockEntity` (`class_2595`) | `items` | `field_11927` | all 12 |
| `BarrelBlockEntity` (`class_3719`) | `items` | `field_16410` | all 12 |
| `CompoundContainer` (`class_1258`) | `container1` | `field_5769` | all 12 |
| `CompoundContainer` (`class_1258`) | `container2` | `field_5771` | all 12 |
| `Inventory` (`class_1661`) | `offhand` | `field_7544` | 1.21 to 1.21.4 |
| `Inventory` (`class_1661`) | `equipment` | `field_56552` | 1.21.5 to 1.21.11 |
| `EntityEquipment` (`class_10630`) | `items` | `field_55944` | 1.21.5 to 1.21.11 |

The first nine and the call that looks them up are in `VanillaStorage`; the last three are in the two `OffhandCell` adapters
(`targets/mc1_21_4`, `targets/mc26_3`). The packaged Fabric client JARs of 1.21.4 and 1.21.8 (built on 2026-12-29) show the cause: the build
renamed the classes (`class_1661`) but left the names, which are text, as `items` or `carried`. The client JAR nests the same
engine as the server JAR, so single player is affected the same way.

**Approach [Approved 2027-01-01].** Give each lookup its second name and try it only when the first one does not exist. The class, the exact
field type and the refusal when a field is missing stay. It is one small change in one place, and it keeps the engine free of
Mixins, which Paper does not have. Mixin accessors would also work on Fabric, but Paper shares this class, so it would then need two versions of it.

**Steps**

1. Reproduce first: `SA3-TCP` on 1.21.11 fails today in 45 seconds with `INVALID PARENT` (run-hl1jmnhg).
2. Add a build check for each 1.21.x target: every second name exists in Fabric's mappings for the class and type above. It needs
   no game, and it would have found this defect.
3. Add a client case that does not exist: Shulker Access in single player on an **installed** Fabric game of 1.21.x with the packaged
   JAR. `tests/packaged/settings.sh` starts Fabric on 26.3 only, and its test module must be renamed for these versions as the
   client is. This is the largest piece of work here.
4. Make the change, then run the validation below. Update the ledger, the changelogs and the website's limitation.

**Coverage today**

| Evidence | What it covers | What it misses |
| --- | --- | --- |
| `SA3-TCP`: installed Fabric server, two clients | PASS on 26.1.2, 26.2, 26.3, 26.4.1; FAIL on 1.21.10 and 1.21.11 | 13 versions without a verdict in the ledger |
| `SA2-FABRIC`, `SA3-STORAGE`: single player, development launch | PASS on 1.21.8 to 1.21.11 and 26.3 in the ledger | Cannot show this defect; the other versions have no verdict in the ledger |
| `AT2-TABS`: client, development launch | PASS on the 12 versions of 1.21.x and 26.3 | Cannot show this defect |
| `inventorytabs` on installed NeoForge and Forge | PASS on 10 and 12 targets | The other targets |
| Server game tests, `verifyDist` | Every target | Development names; the packaging check reads classes, not names kept as text |

**Effect on the other platforms**

- **NeoForge and Forge** use Mojang's names at run time and are not affected. Their JARs contain the same engine, so their bytes
  change: repeat the server game tests and `inventorytabs`.
- **Paper** uses Mojang's names too. Shulker Access runs on 26.3 builds 273, 277 and 278 only, and the allowlist does not change.
  Repeat `LinkageAuditTest`, `SA4-PAPER-TCP`, `-277`, `-278` and `SA4-PAPER-UNQUALIFIED`.
- **Fabric 26.x** finds the first name, as today, but gets new JARs, so its passes must be repeated too.

**EULA fixtures.** None is missing for this work: `fabric-<version>` exists for all 19 versions and `paper-26.3` exists (checked on the
desktop on 2026-12-31). The missing NeoForge and Forge fixtures concern `AT3-NEOFORGE-TCP` and `AT3-FORGE-TCP`, not this.

**Workload.** Measured active time of recent passes on the desktop:

| Cases | Each | Runs | Together |
| --- | --- | --- | --- |
| `SA3-TCP`, all Fabric versions | 200 to 207 s | 19 | 63 to 66 min |
| `SA2-FABRIC` | 62 to 82 s | 19 | 20 to 26 min |
| `SA3-STORAGE` | 24 to 45 s | 19 | 8 to 14 min |
| `AT2-TABS` | 201 to 212 s | 19 | 64 to 67 min |
| `SA4-PAPER-TCP` on three builds | 223 to 237 s | 3 | about 12 min |
| `SA4-PAPER-UNQUALIFIED` | 23 to 47 s (the runner's estimate) | 1 | under 1 min |

That is about 2 h 45 min to 3 h 5 min of games, one after another. **Not included, because nothing measured them:** builds of 19 targets, waits for
free processor time (`SA3-TCP` needs about 9.5 free cores and nothing beside it), the new installed Fabric case,
and `inventorytabs` on 37 NeoForge and Forge targets (all client scenarios there averaged 119 s, so roughly
75 min). A failure adds its own time. Plan more than one session.

**Validation plan.** Named `bl-sa1`, local to the desktop's checkout in `build/validation/bl-sa1/`. Every task waits for `SA3-TCP` on
1.21.11, so nothing else runs until the defect is fixed there. These commands create it again elsewhere:

```bash
P=tests/acceptance/validation_plan.py
RUN="tests/acceptance/runner.py --online --window-output HDMI-A-1"
python3 $P create bl-sa1 --title "BL-SA1: Shulker Access on installed Fabric games"
python3 $P add bl-sa1 tcp-1.21.11 -- python3 $RUN --minecraft 1.21.11 SA3-TCP
for v in 1.21.10 1.21.9 1.21.8 1.21.7 1.21.6 1.21.5 1.21.4 1.21.3 1.21.2 1.21.1 1.21 26.1 26.1.1 26.1.2 26.2 26.3 26.4 26.4.1; do
  python3 $P add bl-sa1 tcp-$v --after tcp-1.21.11 -- python3 $RUN --minecraft $v SA3-TCP
done
python3 $P add bl-sa1 paper-26.3 --after tcp-1.21.11 -- python3 $RUN --minecraft 26.3 \
  SA4-PAPER-TCP SA4-PAPER-TCP-277 SA4-PAPER-TCP-278 SA4-PAPER-UNQUALIFIED
for v in 1.21.11 1.21.10 1.21.9 1.21.8 1.21.7 1.21.6 1.21.5 1.21.4 1.21.3 1.21.2 1.21.1 1.21 26.1 26.1.1 26.1.2 26.2 26.3 26.4 26.4.1; do
  python3 $P add bl-sa1 client-$v --after tcp-1.21.11 -- python3 $RUN --minecraft $v SA2-FABRIC SA3-STORAGE AT2-TABS
done
```

`python3 $P run bl-sa1` runs one task at a time and resumes when it is run again; `python3 $P status bl-sa1` shows it.

Start it from a clean commit with the fix, with nothing else building in that checkout. Set `UNIFIED_JDK_21` for 1.21.x. The
NeoForge and Forge runs of `settings.sh` are not runner cases, and neither is the installed Fabric case, which takes about 20 s
(`Sa3Storage`) and 60 s (`Sa2Fabric`) for each version, one JVM:

```bash
./gradlew --no-configuration-cache -Punified.mc=1.21.11 collectJars :tests:server-runtime:installedMods \
  :tests:background-window-glfw:fabricNamesJar   # 26.1 to 26.2: :tests:background-window-glfw:jar; later: :tests:background-window:jar
MC=1.21.11 tests/packaged/settings.sh install fabric
MC=1.21.11 tests/packaged/settings.sh start fabric game-Sa3Storage
```

`SA3-TCP` starts three Minecraft JVMs (the server and two clients) and `SA4-PAPER-TCP` as many. The PO limited the session of
2027-01-01 to one, so they need the PO's word first. The `client-*` tasks need one JVM, but wait for `tcp-1.21.11` in the plan.
