# Project Unified documentation

The entry point to every document in `docs/`. Status labels
(**[Approved]**, **[Proposed]**, **[Open]**, **[Deferred]**) follow
[AGENTS.md](../AGENTS.md#decision-status-labels). A specification describes
intended behavior; whether it is implemented is stated in the document
itself, in its changelog entry and in the feature catalog.

## Getting started

| Need | Document |
| --- | --- |
| What the project is, installation, `dist/`, building, testing | [Root README](../README.md) |
| Official roadmap: completed, release path, parallel, post-release and deferred work | [ROADMAP.md](../ROADMAP.md) |
| Official website architecture, RM2 routes and deployment | [website README](../website/README.md) |
| First release scope, acceptance criteria, website, changelog and public history policy | [release-plan.md](development/release-plan.md) |
| The client: layout, bootstrap, commands, upgrading from the separate mods (R1) | [Client README](../client/README.md) |
| Rules for contributors and coding agents | [AGENTS.md](../AGENTS.md) |
| Linux / WSL development environment | [linux-setup.md](development/linux-setup.md) ([CachyOS audit](development/cachyos-environment-audit.md)) |
| Versions, tags, changelog policy | [versioning.md](development/versioning.md) ([public changelog](../CHANGELOG.md)) |
| Release metadata, signing, key rotation and revocation (UPD1); update check (UPD2) | [release-metadata.md](development/release-metadata.md); [specification §8](specifications/unified-server-administration-v1.md#8-update-discovery-upd1-upd2) |
| Technical review findings REV-001 to REV-011 (TR1, TR1.1) | [technical-review-tr1.md](development/technical-review-tr1.md) |
| Licensing per module and artifact (Q-REL2) | [licensing.md](development/licensing.md) |
| Shulker Access completion (SA5): drop gate, Lithium, input fixes | [sa5.md](qa/sa5.md) |
| Unit-test coverage reports | [coverage.md](development/coverage.md) |
| Build profiles and feature maturity (R3) | [build-profiles.md](development/build-profiles.md) |
| Production and universal packaging guard (`verifyDist`, R1a) | [packaging-guard.md](development/packaging-guard.md) |
| Latest repository documentation audit | [repository-audit-2026-12.md](development/repository-audit-2026-12.md) |
| Website and REL1 readiness audit | [release-readiness-audit-2026-12-22.md](development/release-readiness-audit-2026-12-22.md) |
| Development completion audit and proposed freeze | [development-completion-audit-2026-12-29.md](development/development-completion-audit-2026-12-29.md) |
| Handoff of the continuous pre-REL1 brief | [pre-rel1-handoff.md](development/pre-rel1-handoff.md) |

## Architecture (project-wide)

| Document | Subject |
| --- | --- |
| [monorepo.md](architecture/monorepo.md) | Projects, products, shared libraries, commands, CI |
| [unified-settings-integration.md](architecture/unified-settings-integration.md) | Settings system: shared screen, provider contract, experimental gate (§23); internal to the client since R1 (§26) |
| [unified-server-companion.md](architecture/unified-server-companion.md) | Optional server companions (Fabric and Paper): boundaries, configuration, SC2–SC4.1, SC7 (administration commands), SC8 and SC9.1 (live configuration) records and validation status |
| [vanilla-world-compatibility.md](architecture/vanilla-world-compatibility.md) | Removing any Unified module never breaks a world |
| [unified-config-portability.md](architecture/unified-config-portability.md) | Configuration persistence audit and compatibility contract; import and export: [bundle V1](specifications/unified-config-bundle-v1.md) |
| [multiloader-native-architecture.md](architecture/multiloader-native-architecture.md) | Fabric + NeoForge modules around a common source set; native bridge contract (direction [Approved 2026-12-08], details [Proposed]; MDA0, MDA1a, MDA1b; Settings implemented in MDA1c). Per-mod layout and Kotlin revised by [MDA-R0](discovery/unified-consolidation-java-rust.md) (one client JAR, Java 25); client consolidated in R1 |

## Specifications

- Project-wide: [Unified server protocol V1](specifications/unified-server-protocol-v1.md),
  [Shulker Access protocol extension draft](specifications/shulker-access-protocol-v1-draft.md) (SA1, revised and implemented in SA2 2026-12-14, [Proposed]),
  [Unified Server administration, protocol evolution and update discovery](specifications/unified-server-administration-v1.md) (§1–§4 [Approved 2026-12-11] and implemented in SC9.1; rest [Proposed])
- Unified: QoL: [feature catalog](qol/product/feature-catalog.md),
  [vision](qol/product/vision.md),
  [Unified Search product brief](qol/product/unified-search.md) and
  [Shulker Access V1](qol/specifications/shulker-access-v1.md) (SA1 2026-12-14: decisions Q-SA1–Q-SA10 approved; SA2 2026-12-14: Q-SA11–Q-SA17 closed, integrated host and client implemented, acceptance in §17; [SA3 controlled Fabric qualification](qa/sa3.md#controlled-publication); [SA4 Paper Shulker Access](qa/sa4.md): safety gate 2026-12-19, A2 NMS adapter approved and implemented the same day, PO review pending),
  [Unified Search V1 specification](qol/specifications/unified-search-v1.md) (approved; US1 core and US2 vanilla integrations implemented, manual QA pending; JEI and REI since RV3),
  [Container Access V1](qol/specifications/container-access-v1.md) (CA1–3, implemented 2026-12-23),
  [Light Overlay V1](qol/specifications/light-overlay-v1.md) (Light1–3, implemented 2026-12-23),
  [Enhanced Debug V1](qol/specifications/enhanced-debug-v1.md) (ED0–ED2 implemented 2026-12-21, accepted 2026-12-22, REL1 candidate; ED2.1 2026-12-22: centralized Unified debug metrics, Food HUD metric, Overlay defaults; remaining manual QA pending),
  FR1 (final pre-freeze refinement): [Armor HUD V1](qol/specifications/armor-hud-v1.md),
  [Enhanced Item Tooltip V1](qol/specifications/enhanced-item-tooltip-v1.md) and the
  [Settings comparison audit](qol/design/settings-ux-v1.md#21-fr1-comparison-audit-implemented-2026-12-10),
  [all QoL specifications](qol/specifications/) (one per feature or
  milestone), [architecture](qol/architecture/overview.md)
  ([configuration](qol/architecture/configuration.md),
  [diagnostics](qol/architecture/diagnostics.md)),
  [UX designs](qol/design/)
- Unified: Optimizations: [overview and catalog](optimizations/README.md),
  [Fast IP Ping V1](optimizations/specifications/fast-ip-ping-v1.md),
  [FastQuit V1](optimizations/specifications/fastquit-v1.md)

GUI work in QoL, by status:

| Document | Status |
| --- | --- |
| [modular-inventory-gui-v1](qol/specifications/modular-inventory-gui-v1.md) | Layout coordinator MG1–MG3 implemented (Tabs above Search); MG4–MG5 not implemented |
| [inventory-tabs-v1](qol/specifications/inventory-tabs-v1.md), [inventory-search-v1](qol/specifications/inventory-search-v1.md) | Implemented; Inventory Tabs is experimental and a REL1 candidate (2026-12-23) |
| [unified-gui-themes-v1](qol/specifications/unified-gui-themes-v1.md) | Vanilla / Dark / Glass for complete vanilla screens: requirements [Approved], design [Proposed], **nothing implemented** |

## Discovery and research

Closed investigations. They keep the knowledge of their date; a status note
at the top says what was implemented or superseded later.

- Project-wide ([`discovery/`](discovery/)):
  [Rust, native code and AOT](discovery/rust-native-aot-feasibility.md),
  [Unified: Graphics, Vulkan and Rust](discovery/unified-graphics-rust-vulkan.md) (revised direction 2026-12-10 in §15: own LOD deferred, Voxy, Distant Horizons and Iris integration preferred),
  [rendering temporal data](discovery/minecraft-rendering-temporal-data.md),
  [search architecture](discovery/unified-search-architecture.md) (Search Core V1),
  [Unified Search item discovery (US0: vanilla creative and recipe-book search, JEI, normalization, fuzzy matching, aliases)](discovery/unified-search-item-discovery.md),
  [modular inventory GUI](discovery/modular-inventory-gui.md),
  [GUI themes](discovery/unified-gui-themes.md),
  [Target Info / Jade parity audit](discovery/target-info-jade-parity-audit.md),
  [Target Info providers and animal ownership (TI-D2)](discovery/target-info-provider-discovery-ti-d2.md),
  [Shulker Access (SA0)](discovery/shulker-access-sa0.md),
  [Enhanced Debug (ED0 entry, implemented as Enhanced Debug V1)](discovery/enhanced-debug-ed0.md),
  [optional server companion](discovery/unified-server-companion.md),
  [multi-loader and Rust-First (MDA0, MDA1a spike results in §19, MDA1b packaged installs in §20, MDA1c Settings migration in §21)](discovery/multiloader-rust-first.md),
  [consolidated client/server, Java 25 and Rust (MDA-R0; revises MDA0–MDA1c; R2.1–R2.4 records in §21–§25, B1 in §26, RM0 in §27)](discovery/unified-consolidation-java-rust.md),
  [universal client and server JARs (R0.1)](discovery/universal-jar-feasibility.md),
  [server administration, protocol evolution and update discovery (SC9-D)](discovery/unified-server-administration-and-updates.md)
- Unified: QoL ([`qol/discovery/`](qol/discovery/)):
  [startup performance](qol/discovery/startup-performance-minecraft-26.3.md)

## Work tracking and validation

| Document | Content |
| --- | --- |
| [technical-backlog.md](development/technical-backlog.md) | Pending work not yet specified or implemented (`BL-…`) |
| [pending-manual-tests.md](qa/pending-manual-tests.md) | Manual QA cases, known issues (`KI-…`), decisions waiting for QA |
| [engineering/](engineering/README.md) | Engineering knowledge base: technical articles on decisions, experiments and their evidence (LA1, 2026-12-11) |
| [benchmarks/](benchmarks/README.md) | Measured benchmark campaigns (**suspended** since 2026-12-10: [policy](benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10)); [Reference World](benchmarks/reference-world.md) |

## Changelogs

Public: [CHANGELOG.md](../CHANGELOG.md) (English; starts with the first
official release). Technical, per product:

[Unified Client](../client/CHANGELOG.md) (earlier histories: [QoL](../client/history/qol-CHANGELOG.md),
[Optimizations](../client/history/optimizations-CHANGELOG.md), [Settings](../client/history/settings-CHANGELOG.md)) ·
[Unified Server Fabric](../mods/server/CHANGELOG.md) ·
[Unified Server Paper](../plugins/paper/CHANGELOG.md)

## RM3, MV0 and AT0

- [Official first release requirements](development/release-plan.md#2-first-release-scope)
- [Minecraft, Java, loader and viewer census](discovery/mv0-compatibility.md)
- [Client portability, builds and distribution](architecture/multi-version-client.md),
  [MV2.3 evidence for the other 26.x targets](qa/mv2-3-modern-client.md),
  [NeoForge client and universal client JAR](qa/r4-neoforge-client.md)
- [Autonomous acceptance and silent audio](architecture/autonomous-acceptance.md) (AT4 2026-12-14: Fast Acceptance, resource governor, background isolation; AT4.2 2026-12-21: execution plan, live progress and status, duration history, ETA, validation plans)
- [RM3 QoL feature briefs](qol/specifications/rm3-features.md)
- [Recipe viewer compatibility](discovery/rm3-recipe-viewers.md)
