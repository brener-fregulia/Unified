# First release plan

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Recorded by **RM0** from the Product Owner (PO) brief "Official Roadmap &
First Release Scope" (2026-12-10). Decisions stated by the PO in that brief
are **[Approved 2026-12-10]**; technical answers written here are
**[Proposed]** until approved. The ordered milestones are in the
[roadmap](../../ROADMAP.md).

**No official release has happened.** This document names no release
version, maturity classification, date or release commit; those are decided
at REL1. Nothing here authorises implementation: R3, R4, US0–US2, RM1, RM2,
QA1 and REL1 each start with their own brief.

## Contents

1. [Purpose](#1-purpose)
2. [First release scope](#2-first-release-scope)
3. [First release acceptance criteria](#3-first-release-acceptance-criteria)
4. [Build profiles and maturity (R3)](#4-build-profiles-and-maturity-r3)
5. [Universal distribution (R4)](#5-universal-distribution-r4)
6. [Server Companion release validation](#6-server-companion-release-validation)
7. [Official website (RM1)](#7-official-website-rm1)
8. [Website internationalization](#8-website-internationalization)
9. [Public changelog and feature history](#9-public-changelog-and-feature-history)
10. [External documentation links (RM2)](#10-external-documentation-links-rm2)
11. [Performance work during release preparation](#11-performance-work-during-release-preparation)
12. [Open questions](#12-open-questions)
13. [Superseded and affected decisions](#13-superseded-and-affected-decisions)

## 1. Purpose

The PO prioritised shipping a reliable, documented, QoL-oriented first
release over waiting for the larger performance, native-runtime and graphics
initiatives **[Approved 2026-12-10]**. The first release requires no
production Rust, native acceleration, custom shaders, upscaling or LOD.

## 2. First release scope

**[Approved 2026-12-11, RM3 and PO compatibility clarification].** REL1
covers every Minecraft Java Edition release from **1.21 through 26.4**.
**Fabric, NeoForge and Forge** client combinations are required wherever
officially available and technically applicable. **JEI, REI and EMI**
integration is mandatory where applicable. Minecraft 1.20.x is optional
future work. Java 21 and 25 cover the mandatory client targets.
**Numeric Light Overlay** with configurable hotkey and
**Container Access** through attached signs and item frames are mandatory.
**Screenshot Manager** enters the roadmap at minimum priority, outside
REL1's gates.

Every formal acceptance case is fully autonomous and silent by default.
Preserve the existing website, bilingual documentation, optional server
companion architecture and pre-release Protocol V1. The freeze remains
revoked. Evidenced nonexistent upstream combinations are inapplicable.
Unverified availability, beta classification and failed mandatory checks
require a documented disposition before release. RM3 authorizes no public mod release or tag.

### Scope revision [Approved 2026-12-23, PO]

This revision is authoritative; it closes Q-RR1 to Q-RR4 of the
[readiness audit](release-readiness-audit-2026-12-22.md).

| Item | Decision |
| --- | --- |
| Inventory Sort | **Deferred**, no longer mandatory for REL1. Stays suspended and physically absent from every distribution |
| Inventory Tabs | **REL1 candidate**, in its Shulker Access-oriented design (SA3.1 and later). Replaces its Development-only exclusion (§4.1) |
| Shulker Access | **REL1 candidate** within its [qualified safety scope](../qa/sa5.md): vanilla storage in singleplayer, dedicated Fabric and exactly qualified Paper builds. Dropping stays disabled; Lithium-backed and other unqualified storage stays read-only |
| Enhanced Debug | Stays in scope |
| Light Overlay, Container Access | Stay **mandatory** |
| Minecraft 26.4.1 | **Additional target**, subject to qualification |
| Earlier versions and loaders | Unchanged |
| Unsupported operations, missing upstream dependencies | Documented as such, never presented as supported |

A **candidate** ships in REL1 only if it passes the consolidated manual QA
and the release gates. Being a candidate is not a qualification.

**Modern-first sequencing [Approved 2026-12-12, PO decision].** Minecraft
26.x is the active development and continuous acceptance scope; 1.21.11 is
the Legacy architectural reference that proves shared code, configuration,
loader adapters and packaging across both API eras. The remaining 1.21.x
ports and their autonomous acceptance move to the late pre-release
milestone **MV-Legacy**; the historical acceptance matrix and every feature
are not ported to older versions now. The REL1 target range (1.21–26.4),
Fabric, Forge and NeoForge, applicable JEI/REI/EMI integrations and the
rolling support lifecycle are unchanged, and **every advertised REL1
target still passes its applicable acceptance before publication**: this
decision changes implementation order, not release acceptance.

See the [compatibility census](../discovery/mv0-compatibility.md), [client
architecture](../architecture/multi-version-client.md), [autonomous
acceptance](../architecture/autonomous-acceptance.md), [feature
briefs](../qol/specifications/rm3-features.md) and [recipe viewer
plan](../discovery/rm3-recipe-viewers.md). The table below carries forward
the existing product scope.

| Component | Feature | Id | Specification |
| --- | --- | --- | --- |
| QoL | Shulker Access (**candidate**, 2026-12-23; qualified scope only) | `shulker_access` | [shulker-access-v1](../qol/specifications/shulker-access-v1.md) |
| QoL | Inventory Tabs (**candidate**, 2026-12-23; experimental, off until the player enables experimental features) | `inventory_tabs` | [inventory-tabs-v1](../qol/specifications/inventory-tabs-v1.md) |
| QoL | Numeric Light Overlay (Fabric 26.3 and 26.4 first) | `light_overlay` | [light-overlay-v1](../qol/specifications/light-overlay-v1.md) |
| QoL | Container Access (Fabric 26.3 and 26.4 first) | `container_access` | [container-access-v1](../qol/specifications/container-access-v1.md) |
| Integration | JEI, REI and EMI on applicable client targets | `unified_search` integration details pending | [viewer plan](../discovery/rm3-recipe-viewers.md) |
| QoL | Food HUD | `food_hud` | [food-hud-v1](../qol/specifications/food-hud-v1.md) |
| QoL | Chat Heads | `chat_heads` | [chat-heads-v1](../qol/specifications/chat-heads-v1.md) |
| QoL | Keyboard Map | `keyboard_map` | [keymap-v1](../qol/specifications/keymap-v1.md) |
| QoL | Target Info | `target_info` | [target-info-v1](../qol/specifications/target-info-v1.md) |
| QoL | Sound Control | `sound_control` | [sound-control-v1](../qol/specifications/sound-control-v1.md) |
| QoL | Shulker Preview | `shulker_preview` | [shulker-preview-v1](../qol/specifications/shulker-preview-v1.md) |
| QoL | Zoom | `zoom` | [zoom-v1](../qol/specifications/zoom-v1.md) |
| QoL | Inventory Mouse Tweaks | `mouse_tweaks` | [mouse-tweaks-v1](../qol/specifications/mouse-tweaks-v1.md) |
| QoL | Inventory Search | `inventory_search` | [inventory-search-v1](../qol/specifications/inventory-search-v1.md) |
| QoL | Enhanced Statistics | `enhanced_statistics` | [enhanced-statistics-v1](../qol/specifications/enhanced-statistics-v1.md) |
| QoL | Effect HUD (approved pre-freeze exception; implemented EH1 2026-12-10; manual QA pending) | `effect_hud` [Approved 2026-12-10] | [effect-hud-v1](../qol/specifications/effect-hud-v1.md) |
| QoL | Armor HUD (FR1, final pre-freeze refinement; implemented 2026-12-10, refined FR1.1 2026-12-11; manual QA pending) | `armor_hud` [Approved 2026-12-10] | [armor-hud-v1](../qol/specifications/armor-hud-v1.md) |
| QoL | Enhanced Item Tooltip (FR1, final pre-freeze refinement; implemented 2026-12-10, attack damage FR1.1 2026-12-11; manual QA pending) | `enhanced_item_tooltip` [Approved 2026-12-10] | [enhanced-item-tooltip-v1](../qol/specifications/enhanced-item-tooltip-v1.md) |
| QoL | Unified Search, after validation (implemented US2 2026-12-10 in the vanilla creative inventory and recipe book; manual QA pending; JEI and REI since RV3) | `unified_search` [Approved 2026-12-10] | [product brief](../qol/product/unified-search.md), [V1 specification](../qol/specifications/unified-search-v1.md) (approved; US1–US2 implemented) |
| QoL | Enhanced Debug (ED0–ED2 implemented 2026-12-21, accepted 2026-12-22; ED2.1 2026-12-22; REL1 candidate subject to the consolidated manual QA and the release gates) | `enhanced_debug` [Approved 2026-12-22] | [enhanced-debug-v1](../qol/specifications/enhanced-debug-v1.md) |
| Optimizations | Fast IP Ping | `fast_ip_ping` | [fast-ip-ping-v1](../optimizations/specifications/fast-ip-ping-v1.md) |
| Optimizations | FastQuit | `fast_quit` | [fastquit-v1](../optimizations/specifications/fastquit-v1.md) |
| Infrastructure | Unified Settings workspace | — | [settings integration](../architecture/unified-settings-integration.md) |
| Infrastructure | Optional Unified Server Companion, subject to real-network validation and PO QA (§6) | — | [server companion](../architecture/unified-server-companion.md) |

**Excluded:** Inventory Sort (`inventory_sort`), deferred on 2026-12-23. Its
sources, tests, specification and stored preferences are kept outside the
distributed client ([RM3 briefs](../qol/specifications/rm3-features.md#inventory-sort)).

**REL1 feature freeze [Approved 2026-12-29], in effect.** It starts at commit
`2518c764`; `44048d4c` is the last code checkpoint that hosted CI validated
before it.

- **Permitted:** defect fixes; compatibility work already approved;
  completing existing requirements; recipe viewer integrations (RV4); Paper
  adapters; testing and qualification; packaging and build fixes;
  localization; documentation; release infrastructure.
- **Needs its own PO approval:** new features, unrelated dependencies,
  protocol changes, configuration schema changes, post-REL1 development.
- Development completion is not release qualification: the evidence per
  target is in the [qualification ledger](qualification-ledger.md).

**Platform decisions [Approved 2026-12-29].**

1. **EMI** gets an adapter on Minecraft 1.21 and 1.21.1, through its public
   API. Everywhere else EMI is NOT_APPLICABLE: no official build exists.
2. **Paper on 1.21.3 and earlier** gets the companion wherever a stable Paper
   build and the basic APIs exist (1.21.3, 1.21.1 and 1.21; 1.21.2 has no
   stable build). A provider the server's API cannot answer is not offered,
   the client keeps its fallback, and nothing is made up.
3. **NeoForge for 1.21.2** stays, labelled **beta**: upstream published only
   beta builds, and the one compiled and tested is **21.2.1-beta**. It is
   never presented as stable production support.
   **[Approved 2026-12-30, Q-BETA]** The same policy covers 1.21.6
   (21.6.20-beta), 1.21.7 (21.7.25-beta), 1.21.9 (21.9.16-beta), 26.1
   (26.1.0.19-beta), 26.1.1 (26.1.1.15-beta), 26.4 (26.4.0.34-beta) and
   26.4.1 (26.4.1.5-beta). Unified itself is not a beta because of them.
4. **REI on NeoForge 26.2 to 26.4.1 [Approved 2026-12-30, Q-REI]:** Unified
   Search does not take part in REI's search with REI 26.2.820, 26.3.825 and
   26.4.827, whose own menu ends the game
   ([specification](../qol/specifications/unified-search-v1.md#184-rei-on-neoforge-one-plugin-object)).

**Pre-release development policy [Approved 2026-12-11; superseded as to scope
by the freeze of 2026-12-29].** The PO revoked
the feature freeze described below; it no longer restricts scope. Unified
remains in pre-release development (no public release or tag authorised)
and keeps following the roadmap: licensing and provenance review, the
GitHub Pages website, Engineering documentation, the Minecraft migration,
build profiles, universal distribution, signed release metadata (UPD1) and
final QA. Before REL1 the PO may approve additional features, integration
improvements, UX refinements and small enhancements. Rules:

- **Explicit PO approval** still defines every implementation scope; no
  milestone starts without its own brief, and nothing progresses into the
  next implementation milestone automatically.
- **Regression fixes and the quality of existing functionality come
  first.**
- **Small improvements** (integration, UX refinements, small enhancements)
  with clear requirements need no separate discovery milestone; the PO's
  brief and the owning specification are enough.
- **Substantial architectural changes and large features** still need a
  discovery first.
- A useful feature is **not deferred only because it was proposed after
  the former freeze**; previously deferred milestones are re-evaluated
  when the PO asks.
- Unchanged: all pre-release protocol work stays under **Protocol V1**;
  the **benchmark suspension** stays. Keep historical QA and migrate formal
  acceptance gates under AT0; no public release or tag without the PO.

The freeze history below is kept as a record.

**Feature freeze [Approved 2026-12-10; revoked 2026-12-11].** Unified Search is the last new
feature before the first official release. After it, release preparation
accepts only fixes, compatibility work, release infrastructure,
documentation and validation. Other planned features (M2, M4, themes,
graphics) wait for later releases.

**Approved pre-freeze exception [Approved 2026-12-10].** The PO authorised
one additional QoL feature before the freeze: **Effect HUD** (`effect_hud`,
EH1, [specification](../qol/specifications/effect-hud-v1.md)). It is part of
the first release scope once its manual QA (EH-01 to EH-08) passes; it does
not reopen the freeze for anything else.

**Final pre-freeze QoL refinement [Approved 2026-12-10].** FR1 is the last
QoL milestone the PO approved before the freeze: **Armor HUD**
(`armor_hud`), **Enhanced Item Tooltip** (`enhanced_item_tooltip`) and the
Settings comparison audit ([roadmap](../../ROADMAP.md) row 4d). Both
features join the first release scope once their manual QA (AH-01 to AH-06,
ET-01 to ET-06) passes. With FR1 the QoL freeze is complete.

**FR1.1 and the freeze in effect [2026-12-11].** FR1.1, the pre-release
integration refinement approved by the PO on 2026-12-11 ([roadmap](../../ROADMAP.md)
row 4e), refined existing features only: Settings access from the Options
screen and the optional Mod Menu, persisted sidebar expansion, Armor HUD
slot backgrounds and durability labels, and enchantment-adjusted attack
damage in Enhanced Item Tooltip. Its manual QA (SA-01 to SA-04, AH-07,
ET-07, ET-08) is pending and joins the conditions above. The feature freeze
is now in effect; CI1 (GitHub Actions maintenance, row 4f, 2026-12-11) is
release infrastructure under it.

## 3. First release acceptance criteria

The acceptance criteria incorporate **[Approved 2026-12-11, RM3]**
scope, automation and silent defaults. Detailed automation design awaits PO
approval. QA1 tracks machine-readable results against these criteria and
preserves historical QA evidence.

| # | Criterion | Notes |
| --- | --- | --- |
| AC-1 | Validated Minecraft 1.21–26.4, and 26.4.1 once qualified (2026-12-23) | Track all 18 releases in the MV0 census, plus 26.4.1. Keep 1.20.x as optional historical research |
| AC-2 | Validated applicable Fabric, NeoForge and Forge combinations | Evidence-backed inapplicability and explicit beta classification (NeoForge on 1.21.2, 1.21.6, 1.21.7, 1.21.9, 26.1, 26.1.1, 26.4 and 26.4.1; Q-BETA). Advertise only combinations that pass autonomous acceptance |
| AC-3 | Validated optional server platforms | Only platforms validated over a real network (§6) |
| AC-4 | All formal acceptance is autonomous and silent by default | Preserve backlog history. Require a machine-readable verdict for every applicable case, with BLOCKED preventing release |
| AC-5 | Unified Search and applicable JEI, REI and EMI integrations validated | Standalone, independent and supported coexistence scenarios. Q-USR13 **[Approved 2026-12-22]**; RV3 on Fabric; RV4 (NeoForge, Forge and EMI) implemented, left: REI on Fabric 26.1, 26.1.1 and 26.4 and JEI on Fabric 26.4 ([ledger](qualification-ledger.md#recipe-viewers)). EMI applies to 1.21 and 1.21.1 only [Approved 2026-12-29] |
| AC-6 | Inventory Sort, and every other feature a profile excludes, physically absent from distributed artifacts | Demonstrated by packaging verification (§4). Until 2026-12-23 this criterion named Inventory Tabs |
| AC-7 | Production packaging verification | `verifyDist` plus R3/R4 contracts ([packaging guard](packaging-guard.md)) |
| AC-8 | Reproducible artifacts | Rebuild from the release commit gives byte-identical JARs (method in the packaging guard) |
| AC-9 | Configuration compatibility | Existing configuration files, ids and preferences preserved (Q-R8) |
| AC-10 | Linux validation | Autonomous packaged install in isolated profiles, including local runner support |
| AC-11 | Windows validation | Autonomous packaged install in an isolated Windows runtime with verified renderer and audio routing. Graphical cases need a Windows machine with a GPU: hosted ones offer no usable OpenGL |
| AC-12 | Relevant real-network validation | Companion over TCP; Fast IP Ping and FastQuit on real servers |
| AC-13 | Companion deployment scenario | Automate on isolated instances. PO to confirm disposition of the historical personal-server checkpoint (§6) |
| AC-14 | Functional official website | RM1 (§7) |
| AC-15 | Bilingual documentation | en-US and pt-BR for every distributed feature (§8) |
| AC-16 | English root changelog | [CHANGELOG.md](../../CHANGELOG.md) (§9) |
| AC-17 | Public feature history policy | §9 in effect on the website |
| AC-18 | Defined project licensing | Decided 2026-12-23; [BL-LIC1 and BL-LIC2](licensing.md#8-decisions-and-publication-blockers) open |
| AC-19 | No known release-blocking defects | Known issues reviewed in QA1. [BL-SA1](technical-backlog.md#a15-shulker-access-on-installed-fabric-games-before-261) was resolved on 2027-01-01. Open, waiting for the PO: BL-SA3 in the [backlog](technical-backlog.md) |
| AC-20 | Numeric Light Overlay and Container Access pass required scenarios (Inventory Sort removed 2026-12-23) | [RM3 feature briefs](../qol/specifications/rm3-features.md) |
| AC-21 | Silent sound acceptance verifies actual mixing | Subtitles plus programmatic sound events, gain and mute assertions under isolated output |

**Validation profiles [PO direction, 2026-12-12].** Day-to-day
validation is local-first. Quick (compilation, unit tests, static checks,
packaging) runs automatically in GitHub Actions on relevant pushes.
Acceptance (gameplay, graphical, packaged-runtime and TCP scenarios) runs
locally on the PO's desktop, and the hosted Linux and Windows adapters
run through `workflow_dispatch`. Release is the full applicable matrix
above, from a clean commit, with every case's verdict, the commit and each
artifact SHA-256 recorded. Moving hosted acceptance off push changes when
it runs, not what REL1 requires: every criterion above, including AC-10
and AC-11, still needs its evidence
([profiles](../architecture/autonomous-acceptance.md#local-first-validation-profiles-po-direction-2026-12-12)).

The release version and maturity classification are **undecided**: the
first official release is not assumed to be stable (it may be an alpha,
beta or release candidate under the [versioning policy](versioning.md)).
No tag or GitHub Release is created before REL1, and only when the PO asks.

## 4. Build profiles and maturity (R3)

R3 is implemented since 2026-12-23 ([build profiles](build-profiles.md)) and
stays a release prerequisite **[Approved 2026-12-10]**. Profiles:
**Development**, **Preview**, **Production**, with the physical separation
of unfinished functionality already approved (Q-R6, Q-R10; design
[Proposed] in [consolidation §9–§11](../discovery/unified-consolidation-java-rust.md#9-build-profile-design)).

Maturity model **[Approved 2026-12-10]** (the Q-R6 states, named as the PO
uses them):

| Maturity | Code state (Q-R6) | Eligible for |
| --- | --- | --- |
| Stable | `STABLE` | every profile |
| Approved Experimental | `EXPERIMENTAL` | every profile, behind the existing experimental policy (global gate plus own switch) |
| Preview | `PREVIEW` | Preview and Development only |
| Internal / Development | `INTERNAL` | Development only |

### 4.0 Release classification [Approved 2026-12-23, PO]

| Feature | Maturity in code | Release status |
| --- | --- | --- |
| Inventory Sort | Suspended | Absent from every distributed profile |
| Inventory Tabs | Approved Experimental (global gate plus own switch) | REL1 candidate |
| Shulker Access | Stable code state, on by default, active only where a qualified host grants it | REL1 candidate |
| Every other feature in the §2 table | Stable code state | In scope, subject to the release gates |

The maturity says **which builds may contain the code**. The release status
says **what still has to be proved**. Neither is a release channel (alpha,
beta), which belongs to a published version.

### 4.1 Inventory Tabs becomes Development-only [Approved 2026-12-10; superseded 2026-12-23]

> **Superseded 2026-12-23 (PO):** Inventory Tabs is a REL1 candidate (§2) and
> keeps its Approved Experimental maturity. The mechanism below still applies
> to any feature a profile excludes. The text is kept as history.

**[Approved direction 2026-12-16, PO; implemented 2026-12-17].** Nearby
world-container navigation was removed by
[SA3.1](../qol/specifications/inventory-tabs-v1.md#sa31-implementation-2026-12-17),
which makes Inventory Tabs the Shulker Access presentation for the open
container. The REL1 artifact exclusion and the experimental classification
remain unchanged; whether SA3.1 changes them is a separate PO decision.

Replaces its EXPERIMENTAL classification of 2026-12-01
([settings §23.2](../architecture/unified-settings-integration.md#232-classification)).
Requirements for R3, not implemented in RM0:

- Inventory Tabs is classified **Internal / Development**.
- Its implementation and tests are preserved (Development source set).
- Stored configuration values are preserved where practical; existing
  preferences are never silently destroyed. The QoL configuration already
  keeps unknown feature entries unchanged on save
  ([configuration](../qol/architecture/configuration.md)), which is the
  expected mechanism; R3 verifies it for `inventory_tabs`.
- Its implementation is excluded from Production and Preview artifacts,
  together with its feature registration, Mixins and feature-specific
  resources where applicable (including translation keys used only by it,
  if R3 finds that practical).
- In non-Development artifacts it cannot be activated by editing
  configuration or by turning on the global experimental switch.
- Hiding it in Settings is **not** sufficient: Production packaging must
  demonstrate physical exclusion (a `verifyDist` contract that fails if any
  Inventory Tabs class, Mixin or resource is present).
- Unrelated experimental behavior is not changed.

Technical notes for R3 **[Proposed]**: Inventory Tabs shares the modular
inventory GUI coordinator with Inventory Search (MG1–MG3, Tabs above
Search); R3 must check that Inventory Search keeps its layout and behavior
with Tabs absent. Inventory Tabs QA (IT-15 to IT-21 since SA3.1; IT-01 to
IT-14 dropped with the nearby behavior) stays open but is not
release-blocking. Q-EX1 and Q-EX2 stay open for its eventual return.

## 5. Universal distribution (R4)

Product versions follow `<minecraft_version>.<unified_revision>[-prerelease]`
with revisions independent per Minecraft target, and the preferred files are
`unified-client-<version>.jar` and `unified-server-<version>.jar`, with a
loader suffix only where universal packaging is not technically safe
([versioning policy](versioning.md#product-version-scheme-approved-2026-12-12),
[packaging](../architecture/multi-version-client.md#product-versions-and-packaging),
approved 2026-12-12). R4-S0 (2026-12-12) found the server JAR viable on
dedicated Fabric and Paper 26.3, NeoForge BLOCKED on a fixture, and Forge a
suffixed separate artifact until proven otherwise
([§24](../discovery/universal-jar-feasibility.md#24-r4-s0-dedicated-server-revisit-2026-12-12)).
The historical R4 direction specified
([universal JARs §18–§20](../discovery/universal-jar-feasibility.md#18-recommended-final-artifact-layout)):

- one universal client JAR for Fabric and NeoForge;
- one optional universal server JAR for Fabric, NeoForge and Paper, if
  validated; separate server artifacts remain the fallback (Q-U2) if
  universal server packaging proves unsuitable;
- Protocol V1 unchanged unless a separately approved change becomes
  necessary.

**R4-S1 (2026-12-14).** The production universal server JAR
`unified-server-<version>.jar` exists for Fabric and Paper 26.3 (one file)
and Fabric 26.4, with the Q-U6 Paper library loader; the loader-specific
Fabric and Paper JARs remain fallbacks; Paper 26.4 stays blocked (no stable
build) and NeoForge/Forge adapters were not ported at that date
([server companion §22](../architecture/unified-server-companion.md#22-r4-s1-universal-unified-server-jar-2026-12-14)).

**State on 2026-12-31.** On 26.x the universal client JAR serves Fabric and
NeoForge, and the universal server JAR serves Fabric and NeoForge, plus Paper
on 26.3, 26.2 and 26.1.2. On 1.21.x there is one JAR per loader or platform.
Forge always has its own JARs. These are built and tested development
targets; none is release-qualified ([ledger](qualification-ledger.md)).

The first release advertises only loaders and server platforms actually
validated (AC-2, AC-3); a development spike that started successfully is not
support.

## 6. Server Companion release validation

**[Approved 2026-12-11, RM3].** The companion remains optional. Target
platforms and versions await separate PO approval. All formal runtime
acceptance uses isolated automatically controlled fixtures. The historical
personal Paper QA checkpoint needs separate authorization and a PO decision
on its release role. QA1 includes:

- integrated-server validation (singleplayer with the companion);
- dedicated-server validation on every advertised platform;
- real-network communication tests;
- capability negotiation;
- vanilla client coexistence and Unified client coexistence;
- behavior without a companion;
- Target Info server-assisted functionality;
- Trial Spawner cooldown reporting;
- reconnection behavior;
- safe request handling;
- functional server observations;
- compatibility with relevant installed plugins.

Constraints:

- Deploying to the PO's personal Paper server needs **separate explicit
  authorisation**. The PO controls the installation and the practical QA.
  RM0 did not touch that server.
- The Minecraft EULA is never accepted automatically. The existing EULA
  blockers (BL-SC1, BL-SC2, BL-R8) stay open until a person resolves them by
  hand.

### 6.1 Backup and rollback procedure (draft) [Proposed]

Prepared before any deployment; the PO runs it. Commands depend on the
server's host and are filled in when the deployment is authorised.

1. **Record the baseline:** Paper build, Java version, plugin list and
   versions, `server.properties`, current TPS/MSPT (for example with
   `/mspt` or the server's own monitoring), and the date.
2. **Stop the server** cleanly (`stop`), so worlds are saved.
3. **Back up** every world folder, `plugins/` and the server configuration
   files to a location outside the server directory; verify the archive
   opens and record its checksum.
4. **Install** only `unified-server-<version>-paper.jar` (or the universal
   server JAR) into `plugins/`. Nothing else changes.
5. **Start** and check the log for the companion's start line and for
   errors from any plugin; run `/unified status` and `/unified validate`
   from the console (SC7; local checks only, never proof of a client
   connection).
6. **Verify** the QA1 cases (§6 list), using `/unified player <name>` for
   each joining client and `/unified stats` for the counters; compare
   TPS/MSPT with the baseline. Live configuration (SC9.1) is checked
   with manual cases SC9.1-01 to SC9.1-05; `unified.admin.config` is
   granted only for that test and revoked afterwards. `/unified config set`
   keeps `plugins/UnifiedServer/config.json.bak`.
7. **Rollback** (any failure or doubt): stop the server, remove the JAR and
   the `plugins/UnifiedServer/` folder, start again. The companion writes no
   world data ([vanilla world compatibility](../architecture/vanilla-world-compatibility.md)),
   so world restoration from step 3 is needed only if something unexpected
   changed; restoring it is the last resort, not the default.

## 7. Official website (RM1)

GitHub Pages is a first-release requirement **[Approved 2026-12-10]**.

| Aspect | Decision |
| --- | --- |
| Stack | Svelte, Vite, TypeScript [Approved] |
| Hosting | Static GitHub Pages, deployed by GitHub Actions [Approved] |
| Location | `website/` in this monorepo [Approved as preference] |
| Back end | None: no server, database, mandatory account or unnecessary service [Approved] |
| Dependencies | Minimal; each one approved under the usual dependency rule |
| Design | Responsive and accessible; light and dark themes desirable |

Initial content: home page; project overview; feature catalog; one
documentation page per distributed feature; installation; client and server
download information; supported Minecraft versions and loaders; version
history; changelog access; roadmap access; credits and project information;
links to the source repository.

Stable deep links to each feature page are required (RM2 depends on them).

**[Approved 2026-12-11, RM1 brief]** Plain Svelte and Vite pre-render
HTML files for every locale and feature route. The default site uses
`/Unified/`, with a configurable build base for a future domain.
The [website architecture and deployment guide](../../website/README.md)
records the build, locale routing and workflow. The
[website identity](../../website/BRAND.md) awaits PO visual approval.
RM1 may precede LA1. Licensing, provenance and final feature naming remain
pending before REL1.

### 7.1 "Engineering / Bastidores Técnicos" section [Approved 2026-12-11]

Approved RM1 requirement (PO, LA1 addendum, 2026-12-11). The website presents
selected technical articles, benchmark results and reproducible methodology
in English and Brazilian Portuguese (§8), drawn
from the [engineering knowledge base](../engineering/README.md). Published
articles keep their evidence labels and links to the original evidence. They
never present expectations as results, and never change historical
benchmark data. RM1 publishes seven localized summaries.

## 8. Website internationalization

**[Approved 2026-12-10]:**

- Initial locales **en-US** and **pt-BR**; English is the default and the
  fallback.
- Spanish is a future candidate; the exact Spanish locale is decided later.
- The architecture supports more locales without structural changes
  (locale-prefixed routes and one message catalog per locale, for example).
- No incomplete Spanish translation and no empty placeholder catalog is
  created to advertise support.
- Feature documentation and the public version history exist in both
  initial languages.
- Manual duplication is avoided where practical: shared structure and data
  (feature ids, versions, commit links) are written once; only prose is
  translated.

Website locale codes (`en-US`, `pt-BR`) map to Minecraft language codes
(`en_us`, `pt_br`) for RM2 links (§10).

## 9. Public changelog and feature history

### 9.1 Root changelog [Approved 2026-12-10]

- Root [`CHANGELOG.md`](../../CHANGELOG.md) follows
  [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/), categories
  Added, Changed, Deprecated, Removed, Fixed, Security.
- It is written in **English only**. Any proposal for a separate Portuguese
  root changelog is superseded; localized public history lives on the
  website (en-US and pt-BR).
- Public history begins with the first official release. Pre-release
  development is not reconstructed retroactively as public releases.
- The product changelogs ([client](../../client/CHANGELOG.md),
  [Unified Server Fabric](../../mods/server/CHANGELOG.md),
  [Unified Server Paper](../../plugins/paper/CHANGELOG.md),
  [client history](../../client/history/)) stay as technical development
  records and keep their rules in the [versioning policy](versioning.md).
- No release version, date or commit is invented.

### 9.2 Public feature history [Approved 2026-12-10]

Each distributed feature's website page eventually carries a public version
history:

- **At the first official release**, every distributed feature references
  the official release commit; its pre-release implementation history is not
  reconstructed.
- **After the first release**, user-relevant changes and fixes reference the
  actual implementation or fix commits (several where necessary).
  Test-only and documentation-only changes do not need a public entry.
- Entries carry a short user-oriented description and, where useful, a more
  detailed technical one.
- Commit references link to GitHub.

### 9.3 Resolving the release commit [Approved 2026-12-11, RM1 brief]

A commit cannot contain its own hash. Workflow for REL1 (not automated now):

1. Prepare the release commit (version, changelog section) as in the
   [versioning policy](versioning.md#preparing-a-release-manually-approved-process).
2. Create the annotated tag on it (only when the PO asks).
3. Resolve the hash from the tag (`git rev-list -n 1 <tag>`).
4. Record that hash in the website's history data in a **follow-up commit**.

Feature history data then refers to the tag's commit, and the website links
`https://github.com/<owner>/<repository>/commit/<hash>`.

## 10. External documentation links (RM2)

**[Approved 2026-12-10]; implemented 2026-12-13** ([Settings UX §22](../qol/design/settings-ux-v1.md#22-rm2-documentation-links-implemented-2026-12-13)).

- An information button `[i]` per supported feature in Unified Settings
  opens that feature's page on the official website.
- A global **Changelog** entry opens the website's version history.
- URLs are built from stable feature identifiers and stable documentation
  paths; the active Minecraft language is used when the website supports it,
  English otherwise.
- Minecraft's external-link safety conventions are kept (the vanilla
  confirmation screen before opening a browser); links open only after an
  explicit player action.

The RM1 route contract uses `{locale}/features/{feature_id}/` and
`{locale}/changelog/` relative to the configured base. See the
[route contract](../../website/README.md#routing-contract-for-rm2) for
locale mapping and examples.

Requirements: no background HTTP requests; no GitHub API requests at
startup; no remote content loaded during gameplay; no embedded website; no
bundled public release-history database; no unnecessary artifact growth. The
production JAR does not contain the public changelog or the multilingual
feature history.

## 11. Performance work during release preparation

> **Superseded in part 2026-12-10 (US0 brief):** every benchmark campaign,
> short checkpoints included, is suspended; the authoritative rules are the
> [benchmark policy](../benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10).
> The points below on B1, BI1, B2, S0 and the Reference World still hold.

**[Approved 2026-12-10]:**

- Prefer short, focused performance checkpoints; lengthy graphical
  campaigns are not required for changes that do not affect rendering.
- B1 is closed on reduced unlimited-FPS data and is not restarted; the FPS
  and frame-time budgets remain unevaluated.
- BL-B7 (duration profiles) and BL-B8 (resumable campaigns) become
  milestone **BI1**, not a release prerequisite unless a demonstrated
  release-critical need arises, and implemented before another full-scale
  campaign.
- B2 (complete 26.4 campaign) stays planned and is not an automatic release
  blocker.
- Fast Startup (S0) is not required for the first release and is not
  started without separate approval.
- The [Reference World](../benchmarks/reference-world.md) is not a
  first-release prerequisite.

## 12. Open questions

PO decisions:

- **Q-REL1 [Open]** Release version and maturity classification of the
  first official release.
- **Q-REL2** Project license (AC-18; same as Q-V1 and Q-MDA25): direction
  **[Approved 2026-12-23, PO]**, details and what is still open in
  [licensing](licensing.md).
- **Q-REL3 [Open]** Distribution channels besides GitHub (Q-V2: Modrinth,
  CurseForge, GitHub Releases).
  SC9-D (2026-12-11) recorded the channels' API facts relevant to update
  discovery (Modrinth: SHA-1/SHA-512, no signatures; CurseForge: an API key
  for every request) and proposed release metadata as UPD1 (Q-UPD2)
  ([discovery §9–§10](../discovery/unified-server-administration-and-updates.md#9-update-distribution-alternatives)).
  The PO approved on 2026-12-11: UPD1 before the first release (release
  infrastructure), manifests hosted on the official GitHub, offline
  private keys controlled by the maintainer with explicit rotation and
  revocation, opt-in client checks, server checks off by default, and
  download and installation deferred. No production signing key exists
  yet.
- **Q-REL4 [Open]** Whether the global "Enable experimental features"
  switch stays visible in Production when no distributed feature is
  experimental. Moot while Inventory Tabs, which is experimental, is a REL1
  candidate (2026-12-23).
- **Q-REL5 [Open]** Whether the Server Companion ships in the first release
  as one universal server JAR or separate artifacts (depends on R4 and
  real-network results), and under which maturity.
- **Q-REL6 [Open]** Which Windows hardware and which Paper server setup
  count as the reference for AC-11 and AC-13.
- **Q-VER1 [Approved 2026-12-12, MV1 brief]** Display of versions whose Minecraft part is a patch
  release (`26.1.1` is Minecraft 26.1 revision 1; Minecraft 26.1.1
  revision 0 is `26.1.1.0`) ([versioning](versioning.md#parsing-and-comparison-approved-2026-12-12-mv1-brief)).
- **Q-VER2 [Approved 2026-12-12, MV1 brief]** Version of one artifact validated on several patch
  releases of a line (same reference).
- **Q-REL7 [Open]** Website base URL (GitHub Pages default or a custom
  domain) and the credits content.

Technical uncertainties (answered by the named milestone):

- V1: availability and stability of Minecraft 26.4 toolchains (Fabric
  Loader, Fabric API, Loom, NeoForge, Paper) at the time V1 starts. The PO
  decided (2026-12-10) that V1 waits for a stable, supported Paper 26.4.
- R3: whether the modular inventory GUI and Settings tolerate the physical
  absence of Inventory Tabs without code changes outside it.
- R4: NeoForge payload ownership (Q-MDA20), Mixin verification on NeoForge
  (BL-MDA9), real dedicated-server behavior (BL-R8, EULA).
- Historical US2 review: JEI availability for the original target Minecraft version and whether its
  search can be extended through a public API. **Answered 2026-12-10:**
  JEI 31.24 for 26.3 exists and its public alias API is registration-only,
  so an integration cannot follow the feature switch; JEI is not shipped
  and the PO decides (Q-USR13, Unified Search spec §11.4).
- RM1: PO visual approval of the site identity (§7).

## 13. Superseded and affected decisions

**RM3 [Approved 2026-12-11].** Narrow client support, viewer deferral and
manual game control as a formal gate are superseded by §2 and §3. Current
version numbering and R4 have proposals awaiting approval. The published
scope, server platform targets, EULA fixtures, project licensing and
Q-USR13 semantics require decisions as tracked in the linked discoveries.

| Earlier decision | Now |
| --- | --- |
| Inventory Sort mandatory for REL1 (2026-12-11) | **Superseded 2026-12-23:** deferred, excluded from every distribution |
| Inventory Tabs Development-only from R3 (2026-12-10) | **Superseded 2026-12-23:** REL1 candidate, Approved Experimental |
| Inventory Tabs EXPERIMENTAL, distributed behind the global gate ([settings §23.2](../architecture/unified-settings-integration.md#232-classification), 2026-12-01; [consolidation §10.1](../discovery/unified-consolidation-java-rust.md#101-states-proposed-q-r6)) | **Superseded 2026-12-10:** Internal / Development, excluded from Preview and Production from R3. Until R3 lands, the code is unchanged and it stays EXPERIMENTAL in current builds |
| Post-R2.3 roadmap V1 → B2 → R3 → R4 → MDA2a → MDA2b → S0 → G0 → L0 ([consolidation §24.10](../discovery/unified-consolidation-java-rust.md#2410-future-directions-recorded-r23-brief-2830-proposed)) | **Superseded 2026-12-10** by the [roadmap](../../ROADMAP.md): B2, MDA2a/b, S0 and G0 move after the first release or run in parallel; L0 deferred |
| Dedicated distant-terrain LOD renderer ([graphics §14](../discovery/unified-graphics-rust-vulkan.md#14-product-owner-direction-for-future-discovery-2026-12-08-r1-brief)) | **Deferred indefinitely 2026-12-10**; Voxy and Distant Horizons integration preferred ([graphics §15](../discovery/unified-graphics-rust-vulkan.md#15-revised-graphics-direction-2026-12-10-rm0)) |
| Names "Better Search", "Smart Search" for the item-search feature | **Superseded** by the official name **Unified Search** |
| Separate Portuguese root changelog (proposal) | **Superseded**: English-only root changelog; localized history on the website |
| Reference World as a release prerequisite | **Superseded**: parallel work ([Reference World](../benchmarks/reference-world.md)) |
| BL-B7/BL-B8 before further campaigns | **Kept**, now milestone BI1; not a release prerequisite |
| RM0 release-path order RM0 → V1 → R3 → R4 → US0–US2 → RM1 → RM2 → QA1 → REL1 | **Superseded 2026-12-10 (US0 brief)**: RM0 → US0 → US1 → US2 → RM1 → RM2 → V1 → R3 → R4 → QA1 → REL1; V1 waits for a stable Paper 26.4 ([roadmap](../../ROADMAP.md)) |
| Short, focused performance checkpoints during release preparation (§11) | **Superseded 2026-12-10**: all campaigns suspended ([benchmark policy](../benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10)) |


## 14. AT1 follow-up

The PO technically accepted the RM3, MV0 and AT0 discoveries and approved
the AT1 runner baseline. The
[AT1 manifest](../../tests/acceptance/cases.json) establishes baseline
case traceability. AT2 migrated the 26.3 Fabric client cases. AT3
(2026-12-12) added integrated, LAN and dedicated TCP cases. Its Fabric and
Paper TCP cases stay BLOCKED until the PO creates their EULA fixtures
([AT3 coverage](../qa/at2-acceptance-coverage.md#at3-network-coverage)), so
full acceptance remains pending.

## 15. Minecraft support lifecycle [Approved 2026-12-11, PO clarification]

The [rolling support policy](versioning.md#minecraft-support-lifecycle-approved-2026-12-11-po-clarification)
defines Current, Supported, Legacy and EOL. For REL1, the planned
classifications are 26.4 (with 26.4.1 once qualified) Current, 26.1–26.3 Supported, and 1.21.x Legacy,
subject to validated availability. Every advertised combination must pass
autonomous acceptance before REL1, regardless of its subsequent maintenance
class. Under modern-first sequencing (2026-12-12) the 1.21.x Legacy targets
other than the 1.21.11 reference are ported and accepted in MV-Legacy, late
before REL1; Legacy targets receive full applicable acceptance before their
initial publication and discretionary maintenance afterwards. Maintain continuous automated coverage for Current and Supported
after REL1 and preserve reproducible builds, test adapters and archived
downloads for Legacy and EOL. Future website presentation will expose these
classifications independently of product version and build maturity.
Optional companion coverage is decided independently.
