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
  Graphics research).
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
| BL-IS1 | UX | Inventory Search in its own row below Tabs, above the vanilla inventory | [Approved 2026-12-01] | **Done** (own row MG2; below Tabs MG3, 2026-12-02) | [§A2](#a2-inventory-search-placement) |
| BL-IS2 | Bug (link) | KI-IS1: search field overlaps an Inventory Profiles Next button | Open, not fixed | Pending | [§A3](#a3-known-compatibility-issue-ki-is1) |
| BL-EX1 | UX / Architecture | New experimental features default individually OFF (Q-EX1) | Requirement [Approved 2026-12-01]; Q-EX1 recorded as the PO's direction, not implemented | Pending | [§A4](#a4-experimental-features) |
| BL-EX2 | Architecture | Promotion to stable never overwrites player preferences (Q-EX2) | [Approved 2026-12-01] | Pending | [§A4](#a4-experimental-features) |
| BL-EX3 | UX | Experimental indicator readable in narrow sidebars | [Approved 2026-12-01] | Pending | [§A4](#a4-experimental-features) |
| BL-EX4 | Architecture | Runtime eligibility stays independent from switch appearance | [Approved 2026-12-01] (already true; keep it) | Pending (guard) | [§A4](#a4-experimental-features) |
| BL-TH1 | Feature | GUI themes: Vanilla (default), Dark, Transparent for Unified-owned components | Requirement [Approved 2026-12-01]; design [Proposed] | Specified (V1 spec §6) | [§A5](#a5-gui-themes) |
| BL-TH2 | Feature | Optional full reskin of vanilla inventory screens | [Proposed], separate scope, not MVP | Pending | [§A5](#a5-gui-themes) |
| BL-CP1 | Architecture | Theme and layout preferences portable through the JSON configuration | Requirement [Approved 2026-12-01]; import/export not implemented | Pending | [§A6](#a6-configuration-portability) |
| BL-G1 | Research | Minecraft 26.3 depth, motion vectors and temporal jitter feasibility | Research item [Approved 2026-12-01] | Pending | [§A7](#a7-future-graphics-research) |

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

## A5. GUI themes

Requirements [Approved 2026-12-01]:

- Initial themes **Vanilla** (default), **Dark**, **Transparent**.
- Shared semantic style tokens; consistent look across Unified GUI
  contributions; accessible contrast; localized setting labels (`en_us`,
  `pt_br`); no gameplay change; no world data; safe fallback to Vanilla;
  correct at every GUI scale and resolution.

Two scopes, with different risk and effort:

1. **BL-TH1, MVP:** theme only **Unified-owned components** (tabs, search
   field, page buttons, overlays such as Target Info and Food HUD panels
   where they use the shared drawing helpers).
2. **BL-TH2, separate:** optional full reskin of vanilla inventory screens
   (backgrounds, slots). Replaces vanilla textures or draws over them, touches
   resource-pack interplay and every other mod's screens. Not MVP [Proposed].

Design: [discovery §5](../discovery/modular-inventory-gui.md#5-theme-feasibility),
[spec §6](../qol/specifications/modular-inventory-gui-v1.md#6-theme-model-proposed).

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
