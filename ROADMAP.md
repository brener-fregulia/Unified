# Project Unified roadmap

The official roadmap of Project Unified: Unified Client (mod `unified_client`,
display name "Unified") and the optional Unified Server companions. Established
by **RM0** (Product Owner brief "Official Roadmap & First Release Scope",
2026-12-10), which supersedes conflicting earlier planning, including the
post-R2.3 sequence in the
[consolidation discovery §24.10](docs/discovery/unified-consolidation-java-rust.md#2410-future-directions-recorded-r23-brief-2830-proposed)
and the R1 graphics direction in the
[graphics discovery §14](docs/discovery/unified-graphics-rust-vulkan.md#14-product-owner-direction-for-future-discovery-2026-12-08-r1-brief).

**No official Unified release has happened.** This document contains no
release version or publication date, and none should be inferred from it.
Every milestone starts only with its own Product Owner (PO) brief: the order
below is a planning baseline, not an authorisation.

Details live in the linked documents; this file only orders and labels them.
Release scope, acceptance criteria, website, changelog and public history:
[release plan](docs/development/release-plan.md).

## Status legend

| Status | Meaning |
| --- | --- |
| **Completed** | Done and recorded; manual QA may still be pending where noted |
| **In progress** | Started under an approved brief |
| **Approved** | Decided by the PO; waiting for its own implementation brief |
| **Proposed** | Planned or technically proposed; scope or details await PO approval |
| **Blocked** | Cannot proceed until the named blocker is resolved |
| **Deferred** | Intentionally postponed; not planned for now |

Decision labels inside linked documents follow
[AGENTS.md](AGENTS.md#decision-status-labels).

## Product direction [Approved 2026-12-10]

Unified is a modular Minecraft Java Edition client improvement suite:
quality-of-life features, general performance and startup optimizations, one
Unified Settings workspace, future graphics upscaling, optional server-side
capabilities and official integrations with relevant third-party mods.

Long-term principles: Java 25; Rust where technically justified (measured);
Gradle Kotlin DSL stays permitted; Vulkan-First graphics; benchmark-driven
engineering; compatibility with the existing Minecraft ecosystem; minimal
mandatory dependencies; no reimplementation of established third-party
functionality without demonstrated need; vanilla behavior preserved wherever
applicable; a simple distribution model.

**The first release ships a reliable, documented, QoL-oriented product.** It
does not require production Rust, native acceleration, custom shaders,
upscaling or LOD.

## Completed

| Milestone | Result | Record |
| --- | --- | --- |
| M0, M1.x, V1 features | Platform foundations and the QoL features (Food HUD, Chat Heads, Keyboard Map, Target Info, Sound Control, Shulker Preview, Zoom, Inventory Mouse Tweaks, Inventory Search, Enhanced Statistics, Inventory Tabs); manual QA partly pending | [feature catalog](docs/qol/product/feature-catalog.md), [manual QA](docs/qa/pending-manual-tests.md) |
| KM2 | Keyboard Map ownership, global occupancy, contextual overlaps and modifier inspection on Fabric 26.3 and 26.4. PO passed filtering and modifier inspection on 2026-12-16. | [spec](docs/qol/specifications/keymap-v1.md#18-km2--binding-inspection-approved-2026-12-15-po-brief), [evidence](docs/qa/km2.md) |
| Optimizations V1 | Fast IP Ping, FastQuit | [Optimizations](docs/optimizations/README.md) |
| Search Core V1 | Shared internal matching layer for Settings, Keyboard Map, Sound Control, Enhanced Statistics, Inventory Search | [search architecture §7](docs/discovery/unified-search-architecture.md#7-implementation-search-core-v1) |
| SC0–SC2, SC3.1, SC4, SC4.1 (offline parts) | Protocol V1, Unified Server Fabric and Paper; real-network parts blocked (below) | [server companion](docs/architecture/unified-server-companion.md) |
| MDA0, MDA1a–MDA1c, MDA-R0, R0.1 | Multi-loader, consolidation and universal-JAR discoveries and spikes | [consolidation discovery](docs/discovery/unified-consolidation-java-rust.md), [universal JARs](docs/discovery/universal-jar-feasibility.md) |
| R1a, R1 | Packaging guard; one client JAR on Fabric | [packaging guard](docs/development/packaging-guard.md) |
| R2.1–R2.4 | Java-only client; no Kotlin runtime | [consolidation discovery §21–§25](docs/discovery/unified-consolidation-java-rust.md#25-r24-implementation-record-no-kotlin-runtime) |
| B0, B1 | Mobile and desktop reference baselines on Minecraft 26.3; B1 closed on reduced unlimited-FPS data (PO, 2026-12-09) | [benchmarks](docs/benchmarks/README.md) |
| RM0 | This roadmap, the [release plan](docs/development/release-plan.md) and the [Unified Search brief](docs/qol/product/unified-search.md) | 2026-12-10 |
| AT3.1, R4-S0 | Every AT3 dedicated case passes with the PO's fixtures (Fabric in its own JVM with a real restart; one Paper console fix); the universal server spike JAR passed dedicated Fabric and Paper from the same SHA, NeoForge BLOCKED (fixture) | [AT3.1](docs/architecture/autonomous-acceptance.md#at31-dedicated-execution-desktop-2026-12-12), [R4-S0](docs/discovery/universal-jar-feasibility.md#24-r4-s0-dedicated-server-revisit-2026-12-12), 2026-12-12 |
| R4-S1 | Universal Unified Server JAR: same bytes pass dedicated Fabric and Paper 26.3 (AT3 11/11, Q-U6 sequence), Fabric 26.4 verified; fallbacks kept | [server companion §22](docs/architecture/unified-server-companion.md#22-r4-s1-universal-unified-server-jar-2026-12-14), 2026-12-14 |
| US0 | Unified Search [discovery](docs/discovery/unified-search-item-discovery.md) and [V1 specification](docs/qol/specifications/unified-search-v1.md) (approved by the PO with Q-USR1–Q-USR11) | 2026-12-10 |

## First release path [Approved RM3 scope, 2026-12-11]

The PO compatibility clarification sets REL1 at Minecraft Java 1.21–26.4,
with Fabric, NeoForge and Forge wherever officially available and
technically applicable. Applicable JEI/REI/EMI, numeric Light Overlay and
Container Access remain mandatory, with autonomous silent acceptance. Minecraft 1.20.x is optional future legacy work. Website, bilingual documentation,
optional companions and Protocol V1 remain in scope. Screenshot Manager is
minimum-priority roadmap work. The earlier planning sequence follows as a
historical record. The 26.4 client work proceeds independently of the
availability of stable Paper.

**Scope revision and continuous authorization [Approved 2026-12-23, PO].**
Inventory Sort is deferred and leaves REL1. Inventory Tabs and Shulker Access
become REL1 candidates; Minecraft 26.4.1 becomes an additional target
([release plan §2](docs/development/release-plan.md#scope-revision-approved-2026-12-23-po)).
SA5 is accepted for progression within its qualified scope. The PO authorized
these packages in sequence, without a review between them:

| # | Package | Status |
| --- | --- | --- |
| 1 | SA5 closure and release scope | **Done** 2026-12-23 |
| 2 | Licensing direction and verification | **Done** 2026-12-23 ([record](docs/development/licensing.md)); BL-LIC1 and BL-LIC2 block publication only |
| 3 | Light Overlay (Light1–3) | **Done** 2026-12-23 on Fabric 26.3 and 26.4 ([spec](docs/qol/specifications/light-overlay-v1.md)); manual QA waits |
| 4 | Container Access (CA1–3) | **Done** 2026-12-23 on Fabric 26.3 and 26.4 ([spec](docs/qol/specifications/container-access-v1.md)); manual QA waits |
| 5 | UPD2 update notification, moved before REL1 | Done 2026-12-23 ([specification §8.2](docs/specifications/unified-server-administration-v1.md#82-the-check-upd2)); works once a release ships a production key |
| 6 | Configuration import and export | Done 2026-12-23 ([specification](docs/specifications/unified-config-bundle-v1.md)) |
| 7 | R3 build profiles | Done 2026-12-23 ([profiles](docs/development/build-profiles.md)) |
| 8 | Modern versions: 26.4.1 first, then the other 26.x targets | **Done** on Fabric 2026-12-23 for 26.4.1, 26.2, 26.1.2, 26.1.1 and 26.1 ([evidence](docs/qa/mv2-3-modern-client.md)). Dedicated TCP waits for the PO's EULA fixtures; Paper 26.4 and 26.4.1 for a stable build |
| 9 | NeoForge, universal client, Forge, 1.21.11 and later 1.21.x | **In progress** since 2026-12-24: client and server build for every version from 1.21 to 26.4.1 on Fabric, NeoForge and Forge (no Forge release for 1.21.2), and Paper where a stable build exists. Builds are not qualification: the evidence per target is in the [ledger](docs/development/qualification-ledger.md), the state in the [handoff](docs/development/pre-rel1-handoff.md). Shulker Access on installed Fabric games before 26.1 was corrected on 2027-01-01 and still needs its validation on servers ([BL-SA1](docs/development/technical-backlog.md#a15-shulker-access-on-installed-fabric-games-before-261)) |

RV4, release qualification and publication are not part of it. Manual QA waits
for the consolidated PO regression. RV4 was approved separately on 2026-12-29,
and the PO approved the
[plan to qualify one candidate](docs/development/development-completion-audit-2026-12-29.md#6-qualification-of-one-candidate-approved-2026-12-31)
on 2026-12-31. That qualification has not started.

**Modern-first sequencing [Approved 2026-12-12, PO decision].** Minecraft
26.x is the active development and continuous acceptance scope. 1.21.11 is
the Legacy architectural reference: it proves that shared code,
configuration, loader adapters and packaging support both API eras,
without porting every feature or the historical acceptance matrix. The
remaining 1.21.x ports and their autonomous acceptance move to
**MV-Legacy**, a late pre-release milestone. Every advertised REL1 target
still passes applicable acceptance before publication; Fabric, Forge,
NeoForge, applicable viewer integrations and the rolling support lifecycle
are unchanged. Product versions are `<minecraft_version>.<unified_revision>[-prerelease]`
([versioning](docs/development/versioning.md#product-version-scheme-approved-2026-12-12)).

| Batch | Deliverable and dependencies | Status |
| --- | --- | --- |
| RM3 + MV0 + AT0 | Scope, upstream census, feature and testing discovery | **Completed**, implementation decisions pending |
| AT1 | Shared case manifest, production Settings and Sound Control, evidence, verdicts, silent audio and EULA preflight on the current 26.3 Fabric target | **Implemented**, [runner guide](tests/acceptance/README.md) |
| MV1 | Prove the 26.4 toolchains (modern) and the 1.21.11 Legacy reference (shared code, configuration, loader adapters, packaging and packaged loader entry on both eras; not a full port). Before any production port: the cross-version configuration compatibility audit and contract (addendum below) | **[Approved 2026-12-12]** — [MV1 evidence and remaining R4 questions](docs/architecture/multi-version-client.md#mv1-results-2026-12-12) |
| AT2 | Migrate existing 26.3 Fabric functional, graphical and production-JAR cases. Add Windows supervision and hosted acceptance lanes | **Implemented for the migrated cases**, [coverage and residual QA](docs/qa/at2-acceptance-coverage.md) |
| MV2.1 | Minecraft 26.4 Fabric client, shared features with 26.3, packaged configuration round trips and local acceptance | **[Approved 2026-12-12]** — [implementation and validation](docs/qa/mv2-1-fabric.md) |
| MV2.2 | Client version adapters replace most 26.4 source patches (Q-MV21-1); Unified Server Fabric for 26.4; mandatory immutable acceptance artifacts. Paper 26.4 blocked until a STABLE build | **[Approved 2026-12-12]**; technically accepted; 26.4 dedicated TCP PASS 2026-12-13 — [implementation and validation](docs/qa/mv2-2-modern-server.md) |
| MV2.3 | The other 26.x Fabric targets | **[Approved 2026-12-23]**, in progress: [design](docs/architecture/multi-version-client.md#mv23-the-other-26x-targets-approved-2026-12-23-po-brief-package-8), [evidence](docs/qa/mv2-3-modern-client.md) |
| MV2 | Port approved behavior to the 26.x targets after the anchor proof and keep them under continuous acceptance, preserving R3 packaging | **[Proposed]** |
| RV1–RV4 | Pin viewers, resolve Q-USR13 and equivalent lifecycle behavior, prove supported coexistence | **RV1–RV3 done for Fabric 26.3 and 26.4, 2026-12-22** ([record](docs/discovery/rm3-recipe-viewers.md#rv3-implementation-2026-12-22)): optional JEI and REI adapters follow the live switch through public APIs; EMI is `NOT_APPLICABLE` until an official 26.x build exists. **RV4** approved 2026-12-29 and implemented: adapters shared by the three loaders and EMI on 1.21 and 1.21.1; every combination passed at least once except REI on Fabric 26.1, 26.1.1 and 26.4 and JEI on Fabric 26.4, which have no verdict yet ([ledger](docs/development/qualification-ledger.md#recipe-viewers), [specification §18](docs/qol/specifications/unified-search-v1.md#18-emi-and-the-other-loaders-rv4-2026-12-29)) |
| R4-S1 | [Universal Unified Server JAR](docs/architecture/unified-server-companion.md#22-r4-s1-universal-unified-server-jar-2026-12-14) `unified-server-<version>.jar`: identical bytes on Fabric and Paper 26.3, Fabric-verified 26.4, Q-U6 Paper library loader; loader-specific fallback JARs kept | **Accepted 2026-12-14** (PO); Q-R4S1-1–3 decided; Paper 26.4 **Blocked** (no stable build); NeoForge and Forge adapters not ported |
| IS1 (ISort1–3) | [Inventory Sort](docs/qol/specifications/rm3-features.md#inventory-sort) on Fabric 26.3 and 26.4 | Implemented 2026-12-14 ([integrated and TCP validation](docs/qa/is1.md)); **did not pass PO manual acceptance**: redesign **suspended** pending a new specification (PO, 2026-12-14); **excluded from every distributed client** since SA3.3 (PO direction 2026-12-17, Q-SA32-1); **deferred, out of REL1** (PO, 2026-12-23) |
| Light1–3, CA1–3 | Implement and validate Light Overlay and Container Access | Light1–3 **implemented** 2026-12-23 ([spec](docs/qol/specifications/light-overlay-v1.md)); CA1–3 **implemented** 2026-12-23 ([spec](docs/qol/specifications/container-access-v1.md)) |
| AT3 + companion validation | Isolated real TCP scenarios, approved EULA fixtures and companion targets. Keep Protocol V1. Paper stability applies to relevant Paper targets | **Implemented on 26.3 (2026-12-12)**: integrated, LAN and (AT3.1, with the PO's fixtures) every Fabric and Paper dedicated TCP case pass; Fabric companion cases run the server in its own JVM with a real restart ([coverage](docs/qa/at2-acceptance-coverage.md#at3-network-coverage)); since then NeoForge and Forge pass on 26.3, and Fabric and Paper on several other versions ([ledger](docs/development/qualification-ledger.md)) |
| Packaging and versioning | Decide R4, verify exact artifact SHA and packaging contracts. Coordinate R3 and UPD1 with approved scope | Version scheme **[Approved 2026-12-12]** (`26.4.0`, `1.21.11.0`; parsing rules, Q-VER1 and Q-VER2 approved in the MV1 brief and implemented in `libs/core`); R4 server packaging implemented by R4-S1 (2026-12-14); universal client packaging **[Proposed]** |
| MV-Legacy | Late pre-release: port the remaining 1.21.x targets from the adapters proven on 1.21.11 and run their full applicable autonomous acceptance, reusing the target-parameterized scenarios and platform adapters | **[Approved]** sequencing (2026-12-12), needs its brief |
| AT4 | [Fast Acceptance, resource governor and background isolation](docs/architecture/autonomous-acceptance.md#at4-fast-acceptance-resource-governor-and-background-isolation-implemented-2026-12-14-awaiting-po-review): Fast profile with pinned test-only optimization mods, resource-aware admission, test windows that never take focus | **Accepted 2026-12-14** (PO); Fast PASS on Fabric 26.3 and 26.4; Q-AT4-1–3 decided (AT4.1 brief) |
| AT4.1 + BUG-TI-01 | [Direct launch without a Gradle process per game, six-instance ceiling under admission, governed direct Gradle game tests](docs/architecture/autonomous-acceptance.md#at41-direct-launch-six-instance-ceiling-and-bug-ti-01-2026-12-14); Target Info suppressed while the vanilla Player List is shown ([BUG-TI-01](docs/qol/specifications/target-info-v1.md#28-bug-ti-01-target-info-and-the-player-list-implemented-2026-12-14)) | **Implemented 2026-12-14, awaiting PO review** |
| AT4.2 | [Acceptance observability and progress tracking](docs/architecture/autonomous-acceptance.md#at42-acceptance-observability-and-progress-tracking-2026-12-21) (PO request 2026-12-20, brief 2026-12-21): resolved plan before any launch; live terminal progress and periodic lines for logs and CI; atomic, versioned `status.json` with stale and abandoned detection; phases from build to cleanup; wall-clock versus cumulative time; local duration history; ETA ranges; milestone validation plans across runner invocations; agent progress-reporting policy in `AGENTS.md` | **Implemented 2026-12-21, awaiting PO review**; real runs on Fabric 26.3 and 26.4 (20 scenarios PASS, focus clean); fixed an interrupted run leaving a game running; governor unit tests made deterministic |
| Release matrix + QA1 (planned as "AT4" before the AT4 brief; name approved 2026-12-14, PO) | Complete applicable Linux/Windows matrix, viewers, new features, configuration, networking, website and bilingual documentation | **[Proposed]**, after ports, scenarios and packaging |
| REL1 | PO clears blockers including project licensing, classification and publication authorization | **[Approved]** goal, no publication authorized |

**Test infrastructure first [PO, AT4 brief 2026-12-14].** AT4 (Fast
Acceptance, resource governor, background isolation) is prioritized
before SA3; AT4 was accepted and AT4.1 (direct launch, six-instance
ceiling) with BUG-TI-01 follows it (PO, AT4.1 brief 2026-12-14). SA3
resumes after the [PO regression](docs/qa/pending-manual-tests.md#consolidated-regression-before-sa3) on 2026-12-16 (48 PASS, 0 FAIL, only AT4-01 pending, non-blocking). **First-release boundary:** Unified's own graphics and
upscaling work (G0+) begins only after REL1.

**Feature sequence [Approved 2026-12-14, PO, R4-S1 brief].** Universal
Server packaging is the highest priority. The current IS1 implementation
did not pass PO manual acceptance and its redesign is suspended pending a
new specification. Revised order, each step still needing its own brief:

1. Universal Server JAR (R4-S1, implemented 2026-12-14).
2. Shulker Access: **SA0 discovery completed 2026-12-14**
   ([discovery](docs/discovery/shulker-access-sa0.md)); Q-SA1–Q-SA10
   [Approved 2026-12-14, PO]. **SA1 specification and runtime feasibility
   completed 2026-12-14, awaiting PO review**:
   [Shulker Access V1](docs/qol/specifications/shulker-access-v1.md),
   [protocol draft](docs/specifications/shulker-access-protocol-v1-draft.md),
   development-only prototypes verified on Fabric 26.3 and 26.4 and Paper
   26.3 (runner suite `sa1`). Q-SA11–Q-SA17 closed by the SA2 brief.
   **SA2 (engine, protocol extension, integrated host and client)
   implemented 2026-12-14**: `SA2-FABRIC` PASS on Fabric 26.3 and 26.4
   (spec §17); functionally delivered (PO, AT4 brief). Q-SA18–Q-SA22 resolved
   by the PO on 2026-12-16. **SA3 (dedicated Fabric)** has a controlled
   vanilla adapter, opt-in schema 2 and autonomous two-client tests.
   [Qualification and remaining limits](docs/qa/sa3.md#controlled-publication).
   **SA3.1 implemented 2026-12-17**:
   [Inventory Tabs](docs/qol/specifications/inventory-tabs-v1.md#sa31-implementation-2026-12-17)
   now shows the open parent and its direct boxes. Nearby navigation was
   removed. Player inventory boxes use quick access. The feature stays
   experimental and Development-only for REL1.
   **SA3.2 implemented 2026-12-17** after the PO's partial SA3.1 review:
   [interaction safety and UI refinement](docs/qol/specifications/inventory-tabs-v1.md#sa32-interaction-safety-and-ui-refinement-2026-12-17)
   (no input reaches a hidden parent, one presentation state, two-stage
   Escape, compact double-chest layout, compact Inventory Sort controls,
   read-only lock). Inventory Tabs is intended as a REL1 candidate after
   full SA validation; its experimental classification and packaging are
   unchanged until the PO decides.
   **SA3.3 implemented 2026-12-17** after the PO's partial SA3.2 review:
   [feature integration and availability](docs/qol/specifications/inventory-tabs-v1.md#sa33-feature-integration-and-availability-2026-12-17)
   (tabs only with interactive Shulker Access, actual container and box
   names, Mouse Tweaks over a shown box, real InventoryProfilesNext test,
   Inventory Sort suspended and excluded from distribution). Inventory Tabs
   stays a REL1 candidate after qualification; Inventory Sort stays
   suspended.
   **SA3.4 Interaction Parity implemented 2026-12-18**, immediately before
   SA4:
   [interaction parity](docs/qol/specifications/inventory-tabs-v1.md#sa34-interaction-parity-2026-12-18)
   (negotiated single-item transfers for the wheel, Q-SA33-1; double-click
   collection; gesture intents rebuilt after a fresh observation,
   Q-SA33-2; vanilla dedicated and older-peer coverage; recipe-viewer tab
   placement). Hotbar and offhand swaps, dropping and the even split awaited
   the PO's decision on their operations (Q-SA34-2).
   **SA3.5 Transactional Interaction Completion implemented 2026-12-18**:
   [SA3.5](docs/qol/specifications/inventory-tabs-v1.md#sa35-transactional-interaction-completion-2026-12-18)
   (Q-SA34-1 approved with constraints and Q-SA34-2 approved, 2026-12-18;
   negotiated hotbar and offhand swaps and the atomic even split; dropping
   blocked, with its counterexample, and deferred to SA5; two-client
   dedicated TCP regression). Awaiting PO review. The full SA3
   qualification matrix is not complete.
   **SA4 Paper Shulker Access implemented 2026-12-19**. The safety gate
   found that the public Paper API cannot keep the qualified boundary. The
   PO approved alternative A2 the same day: a Paper NMS adapter limited to
   Shulker Access, built with paperweight-userdev and qualified for Paper
   26.3 build 273, which runs the same engine under schema 2. The provider
   is off by default and uses the independent permission
   `unified.shulker_access`. Awaiting PO review ([SA4](docs/qa/sa4.md)).
   **SA4.1 Paper Stabilization implemented 2026-12-19**: the measured cause
   of `BUSY` (one frame exceeds the 500 µs tick budget, on both platforms),
   bounded client recovery for gesture steps, and effective access in
   `/unified player`. Awaiting PO review
   ([SA4.1](docs/qa/sa4.md#sa41-paper-stabilization-2026-12-19)).
   **SA4.1 Final Qualification 2026-12-20**:
   - a separate Shulker Access budget, `limits.shulker_access_tick_micros`,
     default 1500 µs [Approved 2026-12-20, PO], while
     `limits.max_tick_micros` keeps 500 µs for every other frame;
   - a deterministic regression of the two initial conservation failures;
   - single clicks recovering from `BUSY` through the gesture contract;
   - a reliable focus guard, committed separately as infrastructure.
   Awaiting PO review
   ([final qualification](docs/qa/sa4.md#sa41-final-qualification-2026-12-20)).
   **SA4.1 complete (PO, AT4.2 brief 2026-12-21).** The PO's manual QA
   for it is deferred to the consolidated PO QA below, not approved or
   completed.
   **Paper 26.3 build 277 qualified 2026-12-22** beside 273 (exact builds,
   everything else refused); recommended for the PO's later installation.
   Awaiting PO review
   ([record](docs/qa/sa4.md#build-277-qualification-2026-12-22)).
   Build 278 qualified 2026-12-28 as well ([record](docs/qa/sa4.md#build-278-qualification-2026-12-28)).
   **Milestone sequence [PO brief AT4.2, 2026-12-21]** (replaces the
   order SA4.1 → SA5 → ED0 → ED1 → ED2):
   1. SA4.1 — complete.
   2. AT4.2 — acceptance observability (implemented 2026-12-21, awaiting
      PO review; above).
   3. ED0–ED2 — **Enhanced Debug**, one consolidated milestone
      (PO brief 2026-12-21): ED0 architecture, ED1 debug overlay colors,
      ED2 Unified debug metrics (first metric: mobs in the targeted block
      by type). **Implemented 2026-12-21; accepted by the PO 2026-12-22**
      for progression within its automatically validated scope, with its
      seven proposed decisions approved and Enhanced Debug in the REL1
      candidate scope, subject to the consolidated manual QA and the
      release gates. The PO's manual validation passed 21 of 21 checks.
      **ED2.1 (2026-12-22)**, a small refinement:
      - every Unified-owned debug metric goes through the shared registry
        (approved architecture);
      - the Food HUD's F3 line becomes a metric;
      - both metrics default to Overlay;
      - both are in Settings search.

      Implemented 2026-12-22, awaiting PO review. Remaining items:
      - the missing metric group title on 26.3;
      - Fabric and vanilla multiplayer qualification.

      The server CI timeout (BL-SC9) was resolved 2026-12-22.

      See [Enhanced Debug V1](docs/qol/specifications/enhanced-debug-v1.md)
      §11–§12.
   4. Consolidated PO manual QA (deferred while the PO has no time for
      it; nothing in it is approved or completed).
   5. SA5 — hardening and remaining qualification: done 2026-12-23
      ([record](docs/qa/sa5.md)). Dropping stays at its safety gate
      (Q-SA5-1, PO) and Lithium storage stays refused, both with running
      counterexamples; two input defects fixed. The layout matrix
      (SA-AC-12) remains partial. **Accepted for progression by the PO
      2026-12-23** within its qualified scope: dropping stays disabled
      (Q-SA5-1 closed) and Lithium-backed storage stays unqualified.
   6. The existing release milestones; their gates are unchanged.

   Each step still needs its own brief.
3. Inventory Sort redesign (deferred, no longer a REL1 item, 2026-12-23).
4. Light Overlay (implemented 2026-12-23).
5. Container Access (implemented 2026-12-23).
6. Inventory Manager, Smart Tool Slot and Auto Refill.

**MV1 addendum: cross-version configuration compatibility [Approved
2026-12-12, PO brief].** Configuration portability is a mandatory REL1
requirement. Before multi-version ports, audit the configuration services
and record a formal compatibility contract, extending the
[portability audit](docs/architecture/unified-config-portability.md).
Schemas are independent of Minecraft versions, loaders and product
versions. Parsing, validation, migration and persistence are shared across
loader adapters. Existing paths, feature and setting IDs and user
overrides are preserved, as are unknown fields, unavailable features'
settings and unavailable registry identifiers. Upgrades, downgrades,
loader changes and the Development, Preview and Production profiles stay
safe. Schema evolution is additive by preference. Newer incompatible
schemas are protected against destructive writes. Persistence stays
atomic, with backups and recovery. Client and server configuration
ownership stays separate, and configuration stays instance-local by default. The audit
also covers Minecraft keybindings in `options.txt` and feature data
outside the primary files. It investigates user-controlled import and
export through Unified Settings as a small pre-release feature, and adds
autonomous cross-version, cross-loader and cross-profile round-trip
scenarios. No automatic global sharing, cloud synchronization or external
service. Specification first; not started, and it does not change the AT3
scope.

The [release readiness audit](docs/development/release-readiness-audit-2026-12-22.md)
(2026-12-22, record only) lists the contradictions and stale rows of this
document. The PO closed its scope questions on 2026-12-23 (above).

See the [release plan](docs/development/release-plan.md),
[MV0 matrix](docs/discovery/mv0-compatibility.md),
[MV0 architecture](docs/architecture/multi-version-client.md) and
[AT0 migration plan](docs/architecture/autonomous-acceptance.md).

The PO technically accepted the RM3/MV0/AT0 discoveries in the AT1 brief.
The [matrix disposition](docs/discovery/mv0-compatibility.md#rel1-application-approved-2026-12-11-po-clarification)
keeps 18 Minecraft releases in scope for REL1 and preserves all 25 MV0
rows as research.

### Post-REL1 compatibility maintenance [Approved 2026-12-11, PO clarification]

Keep continuous CI for Current and Supported lines. Each of 26.1, 26.2,
26.3 and 26.4 receives a final planned update when Unified becomes
available for 27.1, 27.2, 27.3 and 27.4 respectively. Apply that rolling rule
to subsequent modern lines. The PO reviews changes to Mojang's naming or
cadence. Archive Legacy and EOL builds and their validation inputs.
Adding the classifications to website presentation requires its own brief.
See the [lifecycle policy](docs/development/versioning.md#minecraft-support-lifecycle-approved-2026-12-11-po-clarification).

### Historical RM0–RM2 planning baseline

| # | Milestone | Scope | Status |
| --- | --- | --- | --- |
| 1 | **RM0** Official roadmap and release policy | This document and the release plan | **Completed** 2026-12-10 |
| 2 | **US0** Unified Search discovery and specification | [Discovery](docs/discovery/unified-search-item-discovery.md), [V1 specification](docs/qol/specifications/unified-search-v1.md) | **Completed and approved** 2026-12-10 (Q-USR1–Q-USR11 [Approved]) |
| 3 | **US1** Unified Search core and regression corpus | Shared fold for every search, matcher, bounded OSA fuzzy fallback, aliases, snapshots, corpus ([spec §15](docs/qol/specifications/unified-search-v1.md#15-implementation-split-us1-and-us2)) | **Completed and approved** 2026-12-10 (US2 brief) |
| 4 | **US2** Unified Search integrations | Feature `unified_search` (on by default) in the vanilla creative inventory and recipe book; Arabic fold correction (Q-USR12); game tests | **Implemented** 2026-12-10; PO approval and manual QA US-01–US-06 pending. JEI and REI followed in **RV3** ([spec §17](docs/qol/specifications/unified-search-v1.md#17-recipe-viewers-rv3-2026-12-22)) |
| 4a | **US2.1** Inventory Search integration and field width (corrective, approved by the PO 2026-12-10) | Inventory Search reuses Unified Search's matching (Q-USR7 revised), `#tag` and identifier queries, adaptive field width ([inventory-search-v1 §15.11](docs/qol/specifications/inventory-search-v1.md#1511-unified-search-matching-and-adaptive-width-us21-2026-12-10)) | **Implemented** 2026-12-10; PO approval and manual QA IS-10 pending |
| 4b | **US2.2** Nested container search, Search category and Mouse Tweaks fix (approved by the PO 2026-12-10) | Inventory Search finds items inside Shulker Boxes and bundles (turquoise frame with depth; setting "Search inside containers"), a Search category in Unified Settings, and repeated left-drag distribution restored in Inventory Mouse Tweaks ([inventory-search-v1 §15.12](docs/qol/specifications/inventory-search-v1.md#1512-search-inside-containers-and-the-search-category-us22-2026-12-10), [mouse-tweaks-v1 §15](docs/qol/specifications/mouse-tweaks-v1.md#15-us22-fix-repeated-left-drag-distribution-2026-12-10)) | **Implemented** 2026-12-10; PO approval and manual QA IS-11 and MT-01 pending |
| 4c | **EH1** Effect HUD (approved by the PO 2026-12-10 as the one pre-freeze exception) | Duration bars and levels (Roman or Arabic numerals, up to CCLVI) on vanilla's status-effect panels; settings "Show duration bar", "Show effect level" and "Use Roman numerals" ([effect-hud-v1](docs/qol/specifications/effect-hud-v1.md)) | **Implemented** 2026-12-10; manual QA EH-01 to EH-08 pending |
| 4d | **FR1** Final QoL refinements before the feature freeze (approved by the PO 2026-12-10) | Armor HUD ([armor-hud-v1](docs/qol/specifications/armor-hud-v1.md)); Enhanced Item Tooltip, durability and maximum enchantment levels ([enhanced-item-tooltip-v1](docs/qol/specifications/enhanced-item-tooltip-v1.md)); Settings comparison audit ([settings-ux §21](docs/qol/design/settings-ux-v1.md#21-fr1-comparison-audit-implemented-2026-12-10)); game tests on the secondary monitor | **Implemented** 2026-12-10; manual QA AH-01–AH-06, ET-01–ET-06 and FC-01–FC-03 pending |
| 4e | **FR1.1** Pre-release integration refinements (approved by the PO 2026-12-11) | Unified button aligned on the Options screen, optional Mod Menu integration, persisted sidebar expansion ([unified-settings-integration §29](docs/architecture/unified-settings-integration.md)); Armor HUD slot backgrounds and durability label position and size ([armor-hud-v1 §10](docs/qol/specifications/armor-hud-v1.md)); enchantment-adjusted attack damage ([enhanced-item-tooltip-v1 §10](docs/qol/specifications/enhanced-item-tooltip-v1.md)) | **Completed and approved** 2026-12-11; manual QA SA-01–SA-04, AH-07, ET-07 and ET-08 pending |
| 4f | **CI1** GitHub Actions maintenance (approved by the PO 2026-12-11) | Audit of every workflow and action; `actions/upload-artifact` `@v4` → `@v7` (Node.js 24); trigger behaviour, caching and coverage unchanged ([monorepo CI](docs/architecture/monorepo.md#actions-ci1-2026-12-11)) | **Completed** 2026-12-11 |
| 4g | **SC9.1** Live server configuration (approved by the PO 2026-12-11 as an operational exception to the freeze) | `/unified config`, `config get`, `config set`, `reload` on Unified Server Fabric and Paper: strict validation, atomic persistence with backup and rollback, audit log, `unified.admin.config` ([server companion §15](docs/architecture/unified-server-companion.md#15-sc91-live-server-configuration-2026-12-11), [spec §1–§4](docs/specifications/unified-server-administration-v1.md)) | **Completed** 2026-12-11 (headless and unit tests; manual QA SC9.1-01 to SC9.1-05 pending; real network blocked on BL-SC1) |
| 4h | **UPD1** Release metadata (release infrastructure) | Immutable releases, checksums, signed-manifest format and offline-key procedure ([spec §8.1](docs/specifications/unified-server-administration-v1.md#81-manifest-upd1)); no production key before the PO creates it ([procedure](docs/development/release-metadata.md)) | **Implemented** 2026-12-22 (`libs/release`, 61 tests, rehearsed with a disposable key); format details [Proposed], Q-UPD7–Q-UPD10 open |
| 5 | **RM1** Official GitHub Pages website | Svelte + Vite + TypeScript, en-US and pt-BR ([release plan §7–§8](docs/development/release-plan.md#7-official-website-rm1)); includes the "Engineering / Bastidores Técnicos" section ([§7.1](docs/development/release-plan.md#71-engineering--bastidores-técnicos-section-approved-2026-12-11), approved 2026-12-11) | **Implemented** in RM1. [Route contract and deployment](website/README.md); PO visual approval pending. |
| 6 | **RM2** External documentation links | `[i]` per feature and a Changelog entry in Unified Settings, opened only on click ([release plan §10](docs/development/release-plan.md#10-external-documentation-links-rm2)) | **Implemented** 2026-12-13 on 26.3 and 26.4 Fabric ([Settings UX §22](docs/qol/design/settings-ux-v1.md#22-rm2-documentation-links-implemented-2026-12-13)); manual browser check RM2-01 pending |
| 7 | **V1** Minecraft 26.4 migration | Move every module from 26.3 to 26.4 after verifying versions from official sources ([consolidation §25.7](docs/discovery/unified-consolidation-java-rust.md#257-limitations-manual-qa-and-readiness-for-b1-and-v1)) | **Blocked** until a stable Paper 26.4 build exists; then needs PO approval |
| 8 | **R3** Development, Preview and Production profiles | Physical exclusion of unfinished work; Inventory Tabs becomes Development-only ([release plan §4](docs/development/release-plan.md#4-build-profiles-and-maturity-r3)) | **Approved** (design [Proposed] in [consolidation §9–§11](docs/discovery/unified-consolidation-java-rust.md#9-build-profile-design)) |
| 9 | **R4** Universal client and server distribution | One client JAR for Fabric + NeoForge; one optional server JAR for Fabric + NeoForge + Paper if validated, separate server artifacts as fallback ([universal JARs](docs/discovery/universal-jar-feasibility.md)) | **Approved** (needs its brief). R4-S0 (2026-12-12): the spike server JAR passed dedicated Fabric and Paper from the same SHA; NeoForge BLOCKED (fixture), Paper Q-U6 loader work and Forge descriptor/Mixin constraints open ([§24](docs/discovery/universal-jar-feasibility.md#24-r4-s0-dedicated-server-revisit-2026-12-12)). **R4-S1 (2026-12-14): production universal server JAR implemented** for Fabric and Paper with the Q-U6 loader ([server companion §22](docs/architecture/unified-server-companion.md#22-r4-s1-universal-unified-server-jar-2026-12-14)); universal client and NeoForge/Forge adapters remain |
| 9a | **TR1** Technical Review & Quality Hardening | Eleven static-review findings, REV-001 to REV-011, checked one by one with evidence ([record and protocol](docs/development/technical-review-tr1.md)). REV-011 (licensing and provenance) is mandatory before official publication | **Reviewed** 2026-12-22: three findings fixed (REV-001, REV-009, REV-010), three dismissed. **TR1.1** 2026-12-23: Q-TR1-1 to Q-TR1-4 decided and closed; the [licensing recommendation](docs/development/licensing.md) (Q-REL2) waits for the PO |
| 10 | **QA1** Release candidate validation | Every acceptance criterion of [release plan §3](docs/development/release-plan.md#3-first-release-acceptance-criteria), including Server Companion real-network and PO server QA | **Approved**; real-network parts **Blocked** (EULA, below) |
| 11 | **REL1** First official release | Version, maturity classification and date decided by the PO at the time | **Approved** as a goal; version and classification **open** |

The RM0 order of the same day (RM0 → V1 → R3 → R4 → US0 → US1 → US2 → RM1
→ RM2 → QA1 → REL1) is **superseded** by this table.

**REL1 feature freeze [Approved 2026-12-29], in effect** from commit
`2518c764` (`44048d4c` is the last code checkpoint hosted CI validated before
it). Until REL1 only these enter: defect fixes, compatibility work already
approved, completing existing requirements, the recipe viewer integrations
(RV4), Paper adapters, testing and qualification, packaging and build fixes,
localization, documentation and release infrastructure. New features,
unrelated dependencies, protocol changes, configuration schema changes and
post-REL1 development each need their own PO approval. Finishing development
is not release qualification. It replaces the policy of 2026-12-11 below as
to what may enter ([release plan §2](docs/development/release-plan.md#2-first-release-scope)).

**Pre-release development policy [Approved 2026-12-11; superseded as to scope by the freeze of
2026-12-29].** The feature
freeze below is **revoked**. Unified stays in pre-release development with
no public release or tag authorised, and keeps following this release path
(licensing and provenance review, RM1, Engineering documentation, V1, R3,
R4, UPD1, QA1). The PO may approve additional features, integration
improvements, UX refinements and small enhancements before REL1;
regression fixes and the quality of existing features come first; small,
clear improvements need no separate discovery, substantial architectural
changes and large features do; items deferred only because of the freeze
are re-evaluated when the PO asks. Protocol V1 until REL1, the benchmark
suspension continues, QA records stay available for AT0 migration, and every
implementation still needs its own PO brief
([release plan §2](docs/development/release-plan.md#2-first-release-scope)).
The paragraphs below are kept as history.

**Feature freeze [Approved 2026-12-10; revoked 2026-12-11].** After Unified Search, no new
feature enters scope until the first official release. Release preparation
continues only with fixes, compatibility work, release infrastructure,
documentation and validation.

**Approved pre-freeze exception [Approved 2026-12-10].** The PO explicitly
authorised one more QoL feature before the freeze: **Effect HUD** (EH1,
row 4c). It is the only exception; no other feature is implied.

**Final pre-freeze QoL refinement [Approved 2026-12-10].** The PO then
approved **FR1** (row 4d) as the final QoL refinement milestone before the
freeze: Armor HUD, Enhanced Item Tooltip and the Settings comparison audit.
After FR1 the freeze is complete for QoL; nothing else is implied.

**Operational exception [Approved 2026-12-11].** SC9.1 (row 4g), live
server configuration, is an approved operational exception to the feature
freeze. SC9.2 (Protocol V1 extensions) was implemented on 2026-12-13
under the pre-release policy and its details approved on 2026-12-14; SC9.3
(Unified Server Settings module) was approved for REL1 on 2026-12-14 and
implemented the same day. **Protocol V1 until REL1
[Approved 2026-12-11]:** all protocol work before the first release stays
under Protocol V1; REL1 fixes the official V1 contract
([administration spec §6](docs/specifications/unified-server-administration-v1.md#6-protocol-versioning-and-compatibility)).

**Feature freeze in effect [2026-12-11; revoked the same day].** FR1.1 (row 4e), approved by the
PO on 2026-12-11, was the last pre-release integration refinement; it added
no new feature. The project is now in feature freeze before its first
public release: only fixes, compatibility work, release infrastructure (such
as CI1, row 4f), documentation and validation. Manual QA of every
implemented milestone and the open product decisions (including the JEI
decision Q-USR13) remain pending. The RM1 brief subsequently authorized
the website ahead of LA1. Licensing, provenance and final names remain
REL1 requirements.

### Blocked items on the release path

| Item | Blocker | Record |
| --- | --- | --- |
| Real-network validation of both server companions (BL-SC1) and the in-server Paper benchmark (BL-SC2); dedicated-server runs of the universal server JAR (BL-R8) | A person must accept the Minecraft EULA by hand in the isolated run directories; agents never do | [technical backlog](docs/development/technical-backlog.md) |
| PO Paper server QA of the companion | Separate explicit PO authorisation; the PO installs and tests; backup and rollback first | [release plan §6](docs/development/release-plan.md#6-server-companion-release-validation) |
| Licensing of the Paper and universal JARs; publisher contact | BL-LIC1 (legal opinion or accepted risk), BL-LIC2 (PO) | [licensing](docs/development/licensing.md#8-decisions-and-publication-blockers) |
| 26.4 Paper companion | Stable Paper availability and companion target policy | [MV0 matrix](docs/discovery/mv0-compatibility.md) |
| Full client matrix | Missing upstream cells, preview policy and unresolved viewer APIs | [MV0](docs/discovery/mv0-compatibility.md), [viewer plan](docs/discovery/rm3-recipe-viewers.md) |

## First release scope [Approved 2026-12-11, RM3]

Only functionality that passes its applicable acceptance criteria is
distributed. Full list and criteria: [release plan §2](docs/development/release-plan.md#2-first-release-scope).

- **QoL:** Food HUD, Chat Heads, Keyboard Map, Target Info, Sound Control,
  Shulker Preview, Zoom, Inventory Mouse Tweaks, Inventory Search, Enhanced
  Statistics, Effect HUD, Armor HUD, Enhanced Item Tooltip, Unified Search,
  Enhanced Debug, Light Overlay and Container Access.
- **QoL candidates (2026-12-23):** Shulker Access, within its qualified scope,
  and Inventory Tabs, still experimental.
- **Optimizations:** Fast IP Ping, FastQuit.
- **Infrastructure:** Unified Settings; the optional Unified Server
  Companion, subject to real-network validation and PO QA.
- **Required integration:** JEI, REI and EMI on applicable tuples.
- **Excluded:** Inventory Sort (deferred 2026-12-23).

## Parallel and post-release work

None of these is a first-release prerequisite unless a demonstrated
release-critical need arises.

| Item | Scope | Status | Record |
| --- | --- | --- | --- |
| **RW1** Reference World construction | The PO builds the world (26.3 original snapshot, vanilla terrain, radius 150 chunks) | **In progress** (PO, independently) | [Reference World](docs/benchmarks/reference-world.md) |
| **RW2** Reference World technical audit and snapshot integration | Audit, immutable snapshot, versioned migrated copies | **Approved** (after RW1) | same |
| **RW3** Void Laboratory | Incremental void test world | **Approved** (after RW2) | same |
| **BI1** Benchmark infrastructure | BL-B7 named duration profiles; BL-B8 resumable, interruption-resistant campaigns; before the next full campaign | **Proposed**; not implemented while campaigns are suspended | [technical backlog §A11](docs/development/technical-backlog.md#a11-performance-benchmarks) |
| **B2** Full Minecraft 26.4 performance baseline | Complete campaign, OpenGL/Vulkan comparison where supported; not an automatic release blocker | **Deferred**: campaigns suspended 2026-12-10 ([benchmark policy](docs/benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10)); resumes after V1, BI1, RW2 and PO authorisation | [benchmarks](docs/benchmarks/README.md) |
| **S0** Fast Startup | Critical-path profiling first, then JVM AOT/CDS, loader and Mixin costs, caches, lazy and parallel initialization, optional measured Rust; the sub-second target is experimental, not a promise | **Approved** direction; not scheduled before release | [consolidation §24.10](docs/discovery/unified-consolidation-java-rust.md#2410-future-directions-recorded-r23-brief-2830-proposed) |
| **MDA2a, MDA2b** Native Rust/FFM infrastructure | NeoForge native access, native bridge, Rust workspace, CI; only for measured needs | **Approved** direction; scheduled after the first release | [multi-loader architecture](docs/architecture/multiloader-native-architecture.md) |
| **MG4, TH** GUI themes | Vanilla, Dark, Glass | **Proposed** (requirements approved, design proposed) | [themes spec](docs/qol/specifications/unified-gui-themes-v1.md) |
| **G0+** Upscaling | Discovery against Minecraft 26.4+: spatial and temporal reconstruction, FSR/XeSS/DLSS where feasible, Vulkan, native-resolution HUD, interoperability with Iris, Voxy and Distant Horizons, safe fallback | **Approved** direction; discovery not started; **begins only after REL1** (PO, AT4 brief 2026-12-14) | [graphics discovery §15](docs/discovery/unified-graphics-rust-vulkan.md#15-revised-graphics-direction-2026-12-10-rm0) |
| **GX0** Ecosystem rendering compatibility | Official compatibility with Voxy, Distant Horizons and Iris: discovery of their real APIs, rendering architecture and platform support first; all optional | **Approved** direction; discovery not started | same |
| **TP4** Target Info client-synced entity details | Villager profession and level, horse speed and jump, llama strength, armor, baby, zombie-villager converting, lectern and jukebox states; no companion query | **Done** 2026-12-13 on 26.3 and 26.4 Fabric ([target-info-v1 §24](docs/qol/specifications/target-info-v1.md#24-tp4-client-synced-entity-details-implemented-2026-12-13)); manual TI-19 to TI-21 pending |
| **TP5** and further Target Info providers | Remaining Jade-parity items; server providers done in TI-O1, TI-B1 and TI-E1 | **Proposed** | [Target Info audit](docs/discovery/target-info-jade-parity-audit.md) |
| **TI-D2** Target Info provider and ownership discovery | Jade/WTHIT owner mechanisms, vanilla sync audit, provider matrix, proposed `entity_owner`, `block_progress`, `entity_timers` schemas; batches TP4, TI-O1, TI-B1, TI-E1 | **Done** 2026-12-11 (discovery only); decisions D1–D8 recorded 2026-12-13 (D7, D8 deferred) | [TI-D2](docs/discovery/target-info-provider-discovery-ti-d2.md) |
| **TI-O1** Target Info entity ownership | `unified:entity_owner` schema 1 on Fabric Client, Fabric Server and the integrated host (26.3, 26.4) and Paper 26.3; live provider and name controls | **Done** 2026-12-13 (manual QA TI-22 pending; Paper 26.4 blocked) | [target-info-v1 §25](docs/qol/specifications/target-info-v1.md#25-ti-o1-server-backed-entity-owners-implemented-2026-12-13) |
| **TI-B1** Target Info block progress | `unified:block_progress` schema 1: furnace family and brewing stand progress and fuel, beehive occupants, comparator output (Fabric), lectern page; no contents (D4) | **Done** 2026-12-13 (manual QA TI-23 pending; Paper 26.4 blocked) | [target-info-v1 §26](docs/qol/specifications/target-info-v1.md#26-ti-b1-server-block-progress-implemented-2026-12-13) |
| **TI-E1** Target Info entity timers | `unified:entity_timers` schema 1: growing up, breeding cooldown, love, zombie villager conversion, chicken egg, armadillo scute (Fabric), villager restocks, age lock; owner and timers batched in one QUERY; TI-B1 corrections (Paper comparator UNAVAILABLE with negative cache, stalled furnace) | **Done** 2026-12-13, accepted by the PO with its six design deviations [Approved 2026-12-13] (manual QA TI-24 pending; Paper 26.4 blocked) | [target-info-v1 §27](docs/qol/specifications/target-info-v1.md#27-ti-e1-server-entity-timers-implemented-2026-12-13) |
| **SC7** Server administration and diagnostics | Read-only `/unified` commands on both companions | **Done** 2026-12-10 (manual QA SC7-01 to SC7-04 pending) | [server companion §13](docs/architecture/unified-server-companion.md#13-sc7-server-administration-and-diagnostics-2026-12-10) |
| **SC8** Integrated-server data and Shulker summary | Unified Client answers its own integrated server (host only); `unified:shulker_summary` on the host, Fabric and Paper (remote opt-in) | **Done** 2026-12-11; **SC8.1** fixed BUG-SC8-01 (no answers on Paper) the same day (PO confirmed Shulker Summary on real Paper after SC8.1; remaining manual coverage and automated Paper runtime pending) | [server companion §14](docs/architecture/unified-server-companion.md#14-sc8-integrated-server-data-and-the-shulker-summary-2026-12-11), [§14.7](docs/architecture/unified-server-companion.md#147-sc81-bug-sc8-01-paper-never-answered-2026-12-11) |
| **SC9-D** Server administration, protocol evolution and update discovery | Live configuration, remote administration in Unified Settings, protocol evolution and compatibility commitments, secure update notification | **Done** 2026-12-11; decisions Q-SC14–Q-SC23 and Q-UPD1–Q-UPD5 recorded the same day | [SC9-D discovery](docs/discovery/unified-server-administration-and-updates.md), [spec](docs/specifications/unified-server-administration-v1.md) |
| **SC9.2** Protocol V1 extensions | `OFFER_CHANGED`, `SCHEMAS`, typed `ADMIN_REQUEST`/`ADMIN_RESULT` (additive V1, no Protocol V2 before REL1) | **Implemented 2026-12-13** (PO brief); details SC9.2-D1–D15 **[Approved 2026-12-14]** with D6/D7/D12 corrections ([spec §5.7](docs/specifications/unified-server-administration-v1.md#57-sc92-implementation-details)) | same |
| **SC9.3** Remote administration in Unified Settings | Unified Server module (Overview, Configuration; Updates with UPD2) and horizontal module navigation | **Implemented 2026-12-14** (PO brief, before REL1; [spec §7](docs/specifications/unified-server-administration-v1.md#7-unified-server-settings-module-sc93), [navigation §31](docs/architecture/unified-settings-integration.md#31-module-selector-and-contextual-sidebar-sc93-implemented-2026-12-14)); manual QA pending | same |
| **SC9.3.1** Administration and acceptance stabilization | The seven SC9.3 details approved, the remote-disable confirmation rule corrected, sensitive entries verified over TCP, the 26.4 concurrent-build race fixed, full validation | **Done 2026-12-14** (PO brief) | same |
| **SC9.4** NeoForge server adapter | The administration features on NeoForge | **Implemented** 2026-12-24: 52 of 52 server game tests on all seven 26.x versions; a real dedicated run is blocked on the EULA ([record](docs/architecture/unified-server-companion.md#26-sc94-unified-server-neoforge-adapter-2026-12-24)) | same |
| **UPD2, UPD3** Update notification, user-authorized download | UPD2 implemented 2026-12-23, before REL1 (client opt-in, server off by default); UPD3 (download and installation) deferred; automatic installation not planned | **Proposed** / **Deferred** | same |
| **SC5, SC6** Further server companion work | As recorded in the companion architecture | **Proposed** | [server companion](docs/architecture/unified-server-companion.md) |
| Inventory Tabs development | BL-IT1–BL-IT4 and its QA | REL1 candidate since 2026-12-23; experimental | [Inventory Tabs spec](docs/qol/specifications/inventory-tabs-v1.md) |
| Further Unified Search integrations | Other searchable interfaces and expanded viewer search semantics beyond RM3 | **[Proposed]** | [Viewer plan](docs/discovery/rm3-recipe-viewers.md) |
| **Screenshot Manager** | Local world/server organization and in-game gallery | **[Approved]** roadmap, minimum priority, outside REL1 | [RM3 briefs](docs/qol/specifications/rm3-features.md) |
| M2 and M4 feature lines | Item transfer, protected slots outside Inventory Sort, maps and navigation | **Approved** as product milestones; scheduling re-evaluated on PO request (pre-release development policy, 2026-12-11) | [vision](docs/qol/product/vision.md#milestones-approved) |
| Configuration export and import | [Portability contract](docs/architecture/unified-config-portability.md) | Implemented 2026-12-23 | [bundle V1](docs/specifications/unified-config-bundle-v1.md) |

## Deferred

| Item | Decision | Record |
| --- | --- | --- |
| Own dedicated distant-terrain LOD renderer (former L0) | **Deferred indefinitely** 2026-12-10; reconsidered only if integration with Voxy or Distant Horizons shows meaningful limitations that cannot be addressed | [graphics discovery §15](docs/discovery/unified-graphics-rust-vulkan.md#15-revised-graphics-direction-2026-12-10-rm0) |
| Own competing shader-pack system | **Not developed**; Iris compatibility preferred | same |
| M5 Horizon compatibility | Unchanged: no Horizon code before M5 | [vision](docs/qol/product/vision.md#milestones-approved) |

## Changing this roadmap

Only the PO or technical lead changes priorities or statuses. Agents update
this file when a milestone completes or a PO decision is recorded, citing
the date and the record, and never invent completion status or dates.
