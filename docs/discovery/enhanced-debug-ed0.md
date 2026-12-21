# Enhanced Debug · ED0 discovery entry [Proposed, PO request 2026-12-17]

> **Implemented 2026-12-21** (PO brief ED0–ED2, 2026-12-21). The feature id is
> `enhanced_debug`. The discovery findings, the architecture (ED0), the colors
> (ED1), the metrics (ED2) and the entity count are specified in
> [Enhanced Debug V1](../qol/specifications/enhanced-debug-v1.md). Its §11
> lists the choices awaiting PO review. The text below is the original entry,
> kept for history.

Status (original): **[Proposed]**. Registered by the SA3.1 brief (2026-12-17). Nothing
is implemented. Each milestone below needs its own PO brief. Since the
AT4.2 brief (PO, 2026-12-21) the order is SA4.1 → AT4.2 → ED0–ED2, intended
as one consolidated implementation milestone → consolidated PO manual QA →
SA5 ([roadmap](../../ROADMAP.md)); it was SA3.1 → SA4 → SA5 → ED0 → ED1 →
ED2.

Proposed feature name: **Enhanced Debug**. Suggested category: HUD &
Information (`hud_information`). The feature id is [Open].

## ED0 — Discovery

Investigate the configurable vanilla debug overlay and its F3 + F6
configuration screen on every supported Minecraft version. Determine:

- integration points in the debug screen and its entry list, per version;
- version compatibility, through the multi-version client adapters;
- the existing Unified configuration patterns to reuse;
- localization requirements (`en_us` and `pt_br`);
- how real-time debug statistics differ from historical player statistics
  (vanilla statistics and [Enhanced Statistics](../qol/specifications/enhanced-statistics-v1.md)).

The default colors, the settings location, where counts are shown and the
counting semantics are ED0 design decisions, recorded as [Open] until the
PO approves them.

## ED1 — Configurable debug overlay colors

Requirements from the PO request:

- Keep the vanilla debug configuration interface; do not replace it.
- Add a compact color swatch beside each supported debug entry. Clicking it
  opens a color selector.
- Semantic default colors, per-entry customization and restoring defaults.
- Persist choices through the Unified configuration.
- Keep vanilla visibility modes and behavior.

## ED2 — Unified real-time statistics

An extensible mechanism for Unified-specific real-time statistics, separate
from vanilla statistics. The PO wants these entries in a subsection of the
Enhanced Statistics settings, sharing Enhanced Debug's presentation
controls. Each entry offers Off, Overlay and Always, plus a configurable
color.

The initial metric is the entity count by type within the observed block,
for example `Piglin ×24`. ED0 must define:

- exact block membership and entity targeting;
- counting distinct live entities, grouped by registered entity type;
- localized entity names;
- a compact world or targeted-entity presentation and a matching debug
  statistic;
- how client-observed counts differ from authoritative server counts;
- respect for existing visibility, privacy and server policies;
- no global entity scan per rendered frame;
- integration with Target Info without duplicate or overlapping
  presentation.

No new server protocol, server query or permission without separate PO
approval.
