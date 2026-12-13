# Modular inventory GUI V1 (Unified: QoL)

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).
Written 2026-12-01 (backlog [BL-GUI1](../../development/technical-backlog.md)).
Research: [modular inventory GUI discovery](../../discovery/modular-inventory-gui.md).

**MG1 and MG2 implemented 2026-12-01 (§16, §17); MG3 implemented 2026-12-02
(§18); MG4 onward not implemented.** Only the PO's layout direction (§1) is approved; every
technical contract below is **[Proposed]** until the PO or technical lead
approves it. Evidence labels: **Verified** and **Inferred** as in the
discovery.

## Contents

1. [Product vision](#1-product-vision-approved-2026-12-01)
2. [Technical contracts](#2-technical-contracts-proposed)
3. [Contribution lifecycle](#3-contribution-lifecycle-proposed)
4. [Layout rules](#4-layout-rules-proposed)
5. [Overflow and compact behavior](#5-overflow-and-compact-behavior-proposed)
6. [Theme model](#6-theme-model-proposed)
7. [Configuration ownership](#7-configuration-ownership-proposed)
8. [Migration of Inventory Tabs and Inventory Search](#8-migration-of-inventory-tabs-and-inventory-search-proposed)
9. [Accessibility](#9-accessibility-proposed)
10. [Compatibility strategy](#10-compatibility-strategy-proposed)
11. [Acceptance criteria](#11-acceptance-criteria-proposed)
12. [Automated test plan](#12-automated-test-plan-proposed)
13. [Manual QA plan](#13-manual-qa-plan-proposed)
14. [Implementation milestones](#14-implementation-milestones-proposed)
15. [Open Product Owner decisions](#15-open-product-owner-decisions)

## 1. Product vision [Approved 2026-12-01]

Inventory-related QoL features coexist in predictable, dedicated regions:

```text
Inventory Tabs        nearby-container navigation
--------------
Inventory Search      item lookup
--------------
Vanilla inventory     slots, item interactions, server-authoritative state
```

- Each component has one responsibility; the vanilla inventory keeps slots,
  item interaction and container state.
- New contributions can be added without each feature calculating its
  position against every other feature.
- Tabs stay horizontal and never move beside the container depending on the
  screen.
- The goal is coordinated layout, **not** replacing Minecraft's inventory.
- Server-authoritative inventory switching (Inventory Tabs §20.2) is
  unchanged.

## 2. Technical contracts [Proposed]

Kotlin, Minecraft-free geometry in the QoL Core (`unified.qol.core.gui` or
similar); a thin Java adapter reads the screen. Names are indicative.

### 2.1 Contribution

| Field | Meaning |
| --- | --- |
| `id` | Stable string (`inventory_tabs.row`, `inventory_search.field`). Never translated, never stored as a position. |
| `region` | `ABOVE_CONTAINER` (the only V1 region). |
| `order` | Fixed rank in the region, top to bottom (Tabs 100, Search 200). Ties broken by `id`. |
| `priority` | Which contribution keeps space when not everything fits (higher keeps). Tabs 20, Search 10 [Open: Q-GUI2]. |
| `preferredHeight`, `minHeight` | Full and compact height (Tabs 22 / 18; Search 12 / 12). |
| `preferredWidth`, `minWidth` | Width the row wants and needs (Search 88 / 50; Tabs: container width / 3 slots). |
| `align` | `START` (left at `leftPos`) or `END` (right at `leftPos + imageWidth − 7`). |
| `collapse` | What happens below `minHeight`: `HIDE` or `ICON` (a 12 px button that expands into a temporary overlay, Search's existing collapsed mode). |
| `visible()` | Read when the coordinator lays out: feature active, has content (for example Tabs has another container). |

### 2.2 Assignment

The coordinator returns, per contribution, `Slot(id, x, y, width, height,
state)` with `state` in `FULL`, `COMPACT`, `COLLAPSED`, `HIDDEN`. Coordinates
are screen GUI pixels for this layout only; they are never stored.

### 2.3 Responsibilities

| Coordinator owns | Feature owns |
| --- | --- |
| Region geometry, order, spacing, overflow, obstacle avoidance | Its widgets, drawing, internal layout (tabs, paging), input, focus, narration, tooltips |
| When to lay out (invalidation) | Its own state and behavior |
| Reading `leftPos`, `topPos`, `imageWidth`, screen size, obstacles | Telling the coordinator its visibility changed |

Features never read another feature's widgets or classes (feature isolation).
The coordinator sends no packets and never touches slots, menus or items.

## 3. Contribution lifecycle [Proposed]

1. **Register** once at client start: each feature registers its
   contribution description with the Core (no screen yet).
2. **Screen init** (`ScreenEvents.AFTER_INIT` for supported screens): each
   feature creates its widgets (hidden), then the coordinator lays out once
   after **all** features attached (one coordinator listener registered after
   the features', or an explicit `layoutNow` at the end) and calls each
   feature's `place(slot)`.
3. **Invalidate** on: init (open, resize, GUI scale), feature enabled or
   disabled, `visible()` change reported by a feature, recipe book toggle
   (`leftPos` changed: checked once per tick by comparing the origin), theme
   change (only if sizes change; colors need no relayout).
4. **Remove** (`ScreenEvents.remove`): drop the per-screen layout.

No layout per frame. Per tick only the origin comparison (two ints).

## 4. Layout rules [Proposed]

- **Band:** from `topPos − 2` upward to the screen top, horizontally
  `[leftPos, leftPos + imageWidth]`. Rows stack **upward from the container**
  in reverse `order`: Search directly above the container, Tabs above
  Search. Gap 2 px between rows and between the lowest row and the container.
- **Selected tab joins the container:** when Search is shown, the selected
  tab joins the Search row instead (it sits on the row below it). Whether to
  keep the "joined" look at all with a row in between is **Q-GUI4**.
- **Obstacles:** visible screen children that are not Unified widgets and
  intersect a row shorten that row from the side they are on; a row shorter
  than its `minWidth` collapses (§5).
- **Stable location:** Tabs always the top row and Search always the row
  under it, on every supported screen; a row that is hidden leaves no gap
  (the next row moves up to the container) [Open: Q-GUI1 asks whether Tabs
  should instead keep its height when Search is hidden].
- **Never** over the container image, its title, a slot, or the recipe book
  panel. The container origin is never moved in V1 (discovery §2.3–2.4).

## 5. Overflow and compact behavior [Proposed]

Space above = `topPos` (discovery §2.5). Full stack 38 px, compact 34 px.

Order of degradation (first step that fits wins):

1. Full: Tabs 22, Search 12 (38 px).
2. Compact tabs: Tabs 18, Search 12 (34 px).
3. Search collapses to its icon in the title row's right end (today's
   `COLLAPSED`, Ctrl+F still opens it); Tabs keeps the band (22 or 18).
4. Tabs hidden; Search icon only. Keyboard search still works.

Lower `priority` gives up space first (Search before Tabs by default,
Q-GUI2). Tabs paging (Inventory Tabs §21.3) handles width; the coordinator
handles height only.

Examples (GUI pixels; from discovery §2.5 and E3):

| Screen and size | `topPos` | Result |
| --- | --- | --- |
| Player inventory, 1920×1080 scale 3 | 97 | Full stack. Search full width (88) right; tabs get the full container width (about 7 slots, so 5 tabs plus ‹ › when paged) instead of today's 3. Fixes BL-IT2 / Q-IT15. |
| Player inventory, 240-high floor (1280×720 scale 3) | 37 | Compact stack (34). |
| Single chest or barrel, 240 floor | 36 | Compact stack (34). Search leaves the title row. |
| Shulker Box, 240 floor | 36 | Compact stack. |
| Double chest, 1920×1080 scale 3 | 69 | Full stack. |
| Double chest, 1920×1080 scale 4 | 24 | Step 3: Tabs 22; Search as icon in the title row. |
| Double chest, 240 floor | 9 | Step 4: no tabs (as today, Q-IT16); Search icon. |
| Narrow window (854×480, scale 2) | as the 240 floor | As the 240 rows above. Width is always ≥ 320, so the 176 px image fits; tabs page. |
| Large GUI scale chosen on a big window (2560×1440 scale 6) | as the 240 floor | Same as the 240 rows. |

## 6. Theme model [Proposed]

- **Themes:** `vanilla` (default), `dark`, `glass`. Unknown or missing
  value → `vanilla`. The third theme was first written `transparent`; the PO
  renamed it **Glass** on 2026-12-02 (a frosted glass material, not plain
  transparency). Its definition and the full-screen theming scope now live
  in [unified-gui-themes-v1](unified-gui-themes-v1.md).
- **Tokens:** `surface.background`, `surface.raised`, `surface.border`,
  `text.primary`, `text.secondary`, `text.disabled`, `accent.selected`,
  `accent.hover`, `accent.match`, `state.disabled`, `focus.ring`,
  `overlay.opacity`. A theme is a fixed map token → ARGB; no inheritance,
  selectors or styling language.
- **Scope (MVP, BL-TH1):** Unified-owned components only: tabs and page
  buttons, the search field frame and match highlight, Unified overlays that
  use the shared helpers, the settings workspace. Vanilla backgrounds and
  slots are untouched. Full reskin is BL-TH2, out of scope.
- **Contrast targets:** text ≥ 4.5:1 against its surface; focus ring and
  selected state ≥ 3:1 against neighbors; item icons on a face with
  luminance between the Vanilla greys (Dark uses a mid-grey face).
- **Live:** components read the current theme at draw time; changing it
  takes effect on the next frame. No re-init.
- **Fallback:** any failure loading a theme → `vanilla`, logged once with the
  feature id.
- **Ownership [Proposed, Q-TH1]:** token names, the three maps and the theme
  preference live in the **Unified Settings library** (workspace-wide, also
  used by Optimizations and future modules); QoL owns its inventory widgets
  and only reads tokens.

## 7. Configuration ownership [Proposed]

Follows the [portability contract](../../architecture/unified-config-portability.md#3-shared-contract-for-module-configuration-proposed).

| Preference | File | Key | Values | Default |
| --- | --- | --- | --- | --- |
| Theme | `unified_settings/config.json` | `gui_theme` | `"vanilla"`, `"dark"`, `"glass"` | absent → `vanilla` |
| Contribution visibility | `qol_unified/config.json` | the existing `features.<id>.enabled` | — | each feature's default |
| Layout density (only if Q-GUI5 says yes) | `qol_unified/config.json` | `ui.inventory_layout.density` | `"auto"`, `"compact"` | absent → `auto` |

- Stable ids only; no pixel coordinates, no translated labels.
- Explicit choices only; unknown fields kept; atomic save; a newer schema is
  never written.
- Additive keys: older builds keep them as unknown fields; no
  `schemaVersion` change is expected. If one is needed, QoL's migration
  framework applies (backup first).
- Portable between Windows 11 and Linux (UTF-8 JSON, ids only).
- Import/export not implemented (Q-CP1 to Q-CP3).

## 8. Migration of Inventory Tabs and Inventory Search [Proposed]

- **Search first (MG2):** `SearchFieldLayout` keeps computing the field's
  width, alignment and the collapsed icon; the row's vertical position comes
  from the coordinator. The `TITLE_ROW` placement is retired except for the
  collapsed icon fallback. Unchanged: `InventorySearchBox`, Ctrl+F, the
  `allowKeyPress` guard, dimming Mixin IS-1, query reset on a new screen.
- **Tabs second (MG3):** `TabLayout.place` keeps slot arithmetic and paging;
  its `top` input becomes the coordinator's row. `rowEnd`'s children scan is
  replaced by the coordinator's obstacle rule. Order, paging, remembered
  page, switching and the experimental gate are unchanged.
- No configuration migration: placement was never stored.
- Each step keeps the existing game tests green (`runGameTestInventorytabs`,
  `runGameTestInventorysearch`) and adds layout assertions.

## 9. Accessibility [Proposed]

- Rows are made of real widgets: Tab focus order follows visual order (Tabs
  row, then Search, then the container); Enter/Space activate tabs.
- Narration unchanged ("Tab N of M: …", search field narration); page buttons
  announce "Page N of M".
- Focus ring uses `focus.ring` in every theme and is never color-only
  (outline).
- Ctrl+F focus and Escape behavior unchanged; typing in the field never
  closes the screen or swaps hotbar items.
- Text and indicators meet §6 contrast targets; nothing depends on
  transparency to be readable.

## 10. Compatibility strategy [Proposed]

- Stay in the band above the container; recipe viewers use the sides and
  bottom (Inferred).
- Visible non-Unified screen children are obstacles (bounds reliable).
- **[Approved 2026-12-12, PO, MV2.2]** Minecraft 26.4's slot groups
  (`SlotGroup`, the container's own slots as screen widgets) are not
  obstacles. Their bounds cover empty space such as the player model, and
  slots were never obstacles on 26.3, where they were not widgets. Treating
  them as obstacles left the search field no place in small windows. Other
  26.4 widgets, the recipe book component included, stay obstacles. The
  container geometry still keeps every contribution out of the slot area,
  and overlapping interactive slots stay protected: a press over a visible
  Unified-owned control is never a click outside the container (no
  unintended drop or other inventory action). The rule is implemented once
  in shared code; only the `SlotGroup` type test is version-specific
  (`EraWidgets.slotGroup`, MV2.2).
- Directly drawn overlays from other mods are **not** detectable; no universal
  collision avoidance is promised.
- Optional cooperative adapters for JEI / REI / EMI exclusion areas and a
  known-mod adapter for Inventory Profiles Next only after evidence and PO
  approval of the optional dependency (Q-GUI6). None added in V1.
- CMP-2 for competing tab mods stays.
- KI-IS1 is expected to disappear once Search leaves the title row, but stays
  Open until QA confirms it.

## 11. Acceptance criteria [Proposed]

- AC-1 Tabs row above the Search row above the container, on the player
  inventory, chests, barrels, Ender Chests, double chests and Shulker Boxes
  whenever `topPos ≥ 38`.
- AC-2 Compact and collapse steps follow §5 exactly at `topPos` 37, 36, 24 and 9.
- AC-3 No Unified widget intersects the container image, a slot, the title or
  the recipe book panel at any tested size.
- AC-4 No Unified row intersects a visible non-Unified screen child.
- AC-5 Player inventory at `topPos ≥ 38` shows at least 5 tabs per page.
- AC-6 Tab order, paging and switching identical to Inventory Tabs §21.
- AC-7 Ctrl+F, field focus, hotbar keys, `E` closing rules and query reset
  identical to Inventory Search V1.
- AC-8 Mouse Tweaks gestures and vanilla Shift+double-click unchanged;
  item totals and client/server menus unchanged.
- AC-9 No layout work per frame; layout ≤ 50 µs; no allocation per frame.
- AC-10 Theme switch applies on the next frame; unknown theme → Vanilla.
- AC-11 No pixel coordinates or translated text in any configuration file.

## 12. Automated test plan [Proposed]

- **Unit (Kotlin, Minecraft-free):** coordinator stacking, ordering by `order`
  then `id`, degradation steps at each threshold, priority, obstacle
  shortening, hidden-row collapse, determinism (same inputs → same output).
- **Unit:** theme maps complete for every token; contrast ratios computed for
  text and focus tokens; unknown id → Vanilla.
- **Game tests (focused):** extend `runGameTestInventorytabs` and
  `runGameTestInventorysearch` with row positions at 1920×1080 and at a
  240-high window; no widget over slots; recipe book toggle relayout; item
  totals unchanged. Experiment E6 (focus arbitration) becomes a test here.
- **Performance:** layout timing logged by the game test.

## 13. Manual QA plan [Proposed]

Cases are added to the [QA backlog](../../qa/pending-manual-tests.md) when the
first milestone is implemented, not before:

- Windows 11 and CachyOS, GUI scales 2–4 and auto, 1080p and 1440p.
- Player inventory with and without the recipe book; chest, double chest,
  barrel, Ender Chest, Shulker Box.
- With Inventory Profiles Next (KI-IS1 check), JEI, REI.
- Ctrl+F, Tab focus, Mouse Tweaks, Shift+double-click.
- Each theme in each screen; contrast of item icons on tabs.

## 14. Implementation milestones [Proposed]

| Milestone | Content | Exit |
| --- | --- | --- |
| MG0 | This spec approved; open questions answered | PO approval |
| MG1 | Coordinator (pure Kotlin) and unit tests; no feature uses it | Unit tests. **Done 2026-12-01** (§16) |
| MG2 | Inventory Search moves to its row through the coordinator | Search game test + new layout assertions. **Done 2026-12-01** (§17) |
| MG3 | Inventory Tabs uses the coordinator; obstacle rule replaces `rowEnd` | Tabs game test; AC-1 to AC-9. **Done 2026-12-02** (§18) |
| MG4 | Theme tokens and the Vanilla/Dark/Glass maps for Unified components (BL-TH1); planned in detail as TH1 and TH2 of [unified-gui-themes-v1 §14](unified-gui-themes-v1.md#14-implementation-roadmap-proposed) | AC-10; screenshots |
| MG5 | Optional: cooperative adapters (Q-GUI6); origin-shift spike E5 (Q-GUI3) | Separate approval |

Each milestone is a separate task.

## 15. Open Product Owner decisions

| ID | Status | Question |
| --- | --- | --- |
| Q-GUI1 | [Open] | When Search is hidden or collapsed, does the Tabs row move down to the container (recommended) or keep its height? |
| Q-GUI2 | [Open] | When space is short, Search gives up space before Tabs (recommended: Search keeps Ctrl+F through its icon)? |
| Q-GUI3 | [Open] | Allow a later origin shift for double chests (container moved down) after spike E5, or accept no tabs at the 240 floor (Q-IT16)? |
| Q-GUI4 | [Open] | With Search between them, does the selected tab keep a "joined" look, and joined to what? |
| Q-GUI5 | [Open] | Expose a layout density preference (`auto` / `compact`), or keep layout automatic only (recommended)? |
| Q-GUI6 | [Open] | Approve optional integrations (JEI / REI / EMI exclusion areas, Inventory Profiles Next adapter) as optional dependencies? |
| Q-TH1 | [Open] | Theme preference and tokens owned by the Settings library (recommended) or by QoL? |
| Q-TH2 | [Open] | Glass theme (formerly "Transparent"): fixed opacity or a player-chosen slider? Carried into [unified-gui-themes-v1 §15](unified-gui-themes-v1.md#15-open-product-owner-questions). |
| Q-TH3 | [Open] | Should the theme apply to the Unified Settings workspace too, or only to in-game contributions? |

Related, decided elsewhere or still open there: Q-IT10 (query reset), Q-IT15,
Q-IT16, Q-EX1, Q-EX2, Q-CP1 to Q-CP3.

## 16. MG1 implementation record (2026-12-01)

Implemented under the PO's MG1 brief of 2026-12-01, which approved the
coordinator as described in §2–§5 for this milestone. No feature uses it yet:
Inventory Tabs and Inventory Search are unchanged (MG2, MG3 pending).

### 16.1 Code

`client/fabric/src/main/java/unified/qol/core/gui/` (`GuiRect`, `GuiAlign`,
`GuiContribution`, `GuiLayoutInput`, `GuiSlotState`, `GuiAllocation`,
`GuiLayout`, `InventoryLayoutCoordinator`; Kotlin `InventoryLayout.kt` until
R2.2, 2026-12-08, same behavior): pure Java, no Minecraft classes, no screen
hooks, no Mixins, no configuration.

| Type | Role |
| --- | --- |
| `GuiContribution` | id (validated: lowercase `a-z0-9_` segments joined by dots), `order`, `priority`, `preferredHeight`, `compactHeight`, `preferredWidth`, `minWidth`, `align` (`START`/`END`), `visible` |
| `GuiLayoutInput` | screen size, container left/top/width, obstacle rectangles |
| `GuiRect` | screen GUI pixels; `intersects` |
| `GuiSlotState` | `FULL`, `COMPACT`, `COLLAPSED` (visible, no room: the feature's own fallback), `HIDDEN` (not visible, no space) |
| `GuiAllocation`, `GuiLayout` | per id: state and rectangle (null unless placed); allocations in `order`, then `id` |
| `InventoryLayoutCoordinator.layout(input, contributions)` | the algorithm below; `GAP` = 2 |

### 16.2 Rules as built

- Sort by `order`, then `id`; duplicate ids are rejected. List order never
  matters; the same input gives an equal `GuiLayout`.
- Hidden contributions get `HIDDEN` and reserve nothing.
- Rows stack upward from `containerTop − GAP`, the largest `order` nearest the
  container, `GAP` between rows; nothing goes above y 0.
- Horizontal span: the container's width clipped to `[0, screenWidth]`.
  Obstacles intersecting a row shorten it from the side their center is on.
- Steps: every remaining row at preferred height; else every row at compact
  height; else the row with the lowest `priority` (ties: larger `order`, then
  `id`) becomes `COLLAPSED` and the steps repeat. A row whose free width is
  under `minWidth` becomes `COLLAPSED` the same way.
- The container is never moved and no rectangle intersects it, an obstacle or
  another row.

Q-GUI1 (Tabs move down when Search is hidden) and Q-GUI2 (Search gives up
space first) follow the recommended answers through `order` and `priority`
values chosen by future consumers; they stay **[Open]** for the PO and can be
changed without changing the coordinator.

### 16.3 Validation

`InventoryLayoutCoordinatorTest` (15 tests, all pass) with Minecraft 26.3
sizes (§2.5 of the discovery): player inventory, chest, Shulker Box and
double chest at 427×240 (1280×720 scale 3, 854×480 scale 2), 480×270
(1920×1080 scale 4) and 640×360 (1920×1080 scale 3); thresholds at
`topPos` 38, 37, 34 and 33; ordering and tie-breaking; three contributions;
hidden and absent contributions; obstacles and too-narrow rows; clipping to a
narrow screen; recalculation after a resize; id validation. Every test checks
non-overlap, screen bounds and the container edge. `:client:fabric:build` passes.

### 16.4 Limitations

- An obstacle in the band nearest the container blocks every row that would
  move there; rows collapse rather than jump above it.
- Obstacles are only what the caller passes; detecting them (screen
  children) is MG2/MG3 work.
- No invalidation tracking: callers recompute on their triggers (§3). The
  computation is allocation-light but not per-frame-free by itself.

## 17. MG2 implementation record: Inventory Search (2026-12-01)

Implemented under the PO's MG2 brief of 2026-12-01. Inventory Tabs is
unchanged (MG3 pending); themes and adapters are not started.

### 17.1 Integration

- Contribution `qol.inventory_search` (`SearchFieldLayout.CONTRIBUTION`):
  order 200, priority 10, height 12 (full and compact), width 88 preferred /
  50 minimum, end-aligned. Its span is the slot columns
  (`leftPos + 7` to `leftPos + imageWidth − 7`).
- `SearchFieldLayout.plan` calls `InventoryLayoutCoordinator.layout` and only
  adds Search's own collapsed fallbacks; it does not size or avoid anything
  itself. `FULL` and `COMPACT` are the same 12 px row for Search.
- Inputs: container origin and width, screen size, and **obstacles** = every
  visible `AbstractWidget` among the screen's children except Search's own
  two widgets. Layout is recomputed on init and checked every client tick (and
  after a click, for the recipe book button); it is skipped when origin,
  screen size, obstacles, feature state and the open-on-request flag are
  unchanged. Nothing runs per frame.
- When Inventory Search is off, no row is placed and nothing is reserved;
  when on, the coordinator never reserves space for absent contributions.

### 17.2 Collapsed behavior

| Coordinator state | Search shows |
| --- | --- |
| `FULL` / `COMPACT` | The field in the row directly above the container (2 px gap). |
| `COLLAPSED`, title row's end free | The 12 px search icon at the right end of the title row, only if the title text ends before it and no detected widget intersects it. |
| `COLLAPSED`, otherwise | **No widget.** Ctrl+F (and the icon, when shown) opens the field on request in the title row's right part, above the slots, only if no detected widget is there; otherwise Ctrl+F does nothing visible. |

The field is never floated over slots, and the old title-row field is not
used as a fallback.

### 17.3 Temporary Inventory Tabs adapter (removed in MG3, §18)

Inventory Tabs still attaches its row to the container's top edge and avoids
other widgets in that band. To avoid a cycle, Search reads **geometry only**:
visible widgets whose bottom edge is exactly `topPos` and that overlap the
container horizontally form an attached row, and Search's rows stack above
the highest of them (`attachedRowTop` in `InventorySearchSession`). No class of
Inventory Tabs is referenced. Effects:

- The order is temporarily **Search above Tabs** (the reverse of §1); MG3
  restores Tabs above Search when both use the coordinator.
- Tabs keep the container's full width (7 slots at 176 px), so the player
  inventory now pages 5 tabs instead of 1 (Q-IT15 improves; still [Open]).
- When the gate or the feature turns tabs off, Search moves down to the
  container on the next tick.
- When tabs appear after Search was placed (discovery), the two settle within
  two ticks: Tabs first shorten around the field, Search then moves above
  them, Tabs widen again.

### 17.4 Results

| Screen and size | Search |
| --- | --- |
| Player inventory, chest, barrel, Ender Chest, Shulker Box, hopper at 1920×1080 scale 2 and 427×240 | Row above the container |
| Same with tabs shown (1920×1080 scale 2) | Row above the tabs row |
| Double chest, 1920×1080 scale 3 | Row above |
| Double chest, 1920×1080 scale 4 (`topPos` 24) | Row above without tabs; with tabs, collapsed |
| Double chest, 427×240 (`topPos` 9), short title | Icon in the title row |
| Double chest, 427×240, long custom title | No widget; Ctrl+F opens the field in the title row |
| Player inventory, 400×180 at scale 1 (`topPos` 7) | Icon |

### 17.5 Validation

- Unit: `InventoryLayoutCoordinatorTest` (15) and the rewritten
  `SearchFieldLayoutTest` (7: every container height at two sizes, double
  chest thresholds, icon and no-widget cases, attached row, registered
  obstacle, determinism). All pass.
- Game tests `runGameTestInventorysearch` and `runGameTestInventorytabs` pass:
  placement on every supported screen, recipe book open, Ctrl+F, focus, keys
  while focused, Escape, query reset, Mouse Tweaks and Shift + double-click
  with an active query, feature switch, narrow sizes, a registered button in
  the row, Tabs and Search together, gate OFF.
- Screenshots checked: player inventory, recipe book, chest, large chest
  (1080p scale 3 and 427×240 icon), Shulker Box, hopper, Search with Tabs,
  Search disabled, registered obstacle.

### 17.6 Limitations

- Overlays other mods draw without registering widgets are not detected.
- KI-IS1 is **not** verified: Inventory Profiles Next was not installed.
  Search no longer uses the title row while there is room above the
  container, so the reported overlap is expected to disappear at normal
  sizes; at small sizes the icon or the on-request field use the title row
  and avoid only registered widgets.
- The temporary order (Search above Tabs) lasts until MG3.

## 18. MG3 implementation record: shared snapshot and Inventory Tabs (2026-12-02)

Implemented under the PO's MG3 brief of 2026-12-02. Themes (MG4) and
third-party adapters (MG5) are not started.

### 18.1 Shared layout snapshot

`unified.qol.core.gui.InventoryLayouts` (Java, QoL Core) is the screen side of
the coordinator:

- **Providers.** Each feature registers one `InventoryLayouts.Provider` at
  client start: `contribution(screen)` (its contribution on that screen, or
  null when it does not attach there) and `layoutChanged(screen)`. Features
  never reference each other; the Core never references a feature.
- **One snapshot per screen state.** `snapshot(screen, requester)` builds the
  input (container `leftPos`, `topPos`, `imageWidth`, screen size,
  obstacles) and asks every provider for its contribution. If input and
  contributions equal the cached snapshot's, the cached snapshot is returned;
  otherwise `InventoryLayoutCoordinator.layout` runs once and the result is
  cached for that screen (weakly, dropped with the screen). Both features
  read their allocation from that same object.
- **Change propagation.** When a recomputed layout differs, every other
  provider's `layoutChanged` runs before the call returns, so a row that
  appears, collapses or leaves moves the other row at once (no one-tick
  oscillation). Re-entrant notifications are suppressed. A provider whose
  widgets belong to a previous init (a resize in progress) ignores it.
- **Owned widgets.** Widgets a feature places in its row or fallback are
  registered with `InventoryLayouts.own`; they are never obstacles. Every
  other visible `AbstractWidget` among the screen's children (vanilla, other
  mods) is an obstacle, as in MG2.
- **When.** Init (open, resize, GUI scale), every client tick (each feature
  already ticks; the recipe book and other mods' widgets can move), a click
  (Search, for the recipe book button), and feature visibility changes.
  Nothing per frame. A snapshot read with unchanged inputs only walks the
  screen's children and compares two small records.
- **Accessor.** `ContainerScreenLayoutAccessor` (Mixin accessor: `leftPos`,
  `topPos`, `imageWidth`; read only).
- **Coordinator change.** `GuiContribution` gained `inset` (default 0): the
  row's span is narrowed by that many pixels on each side of the container.
  Search uses 7 (the slot columns, as in MG2); Tabs 0 (full width).

### 18.2 Contributions

| Id | Order | Priority | Height full / compact | Width preferred / minimum | Align, inset | Visible when |
| --- | --- | --- | --- | --- | --- | --- |
| `qol.inventory_tabs` | 100 | 20 | 22 / 18 | container width / 2 slots (46), or 3 slots (70) when paged | START, 0 | Inventory Tabs active (feature switch, experimental gate, competing-mod default) and at least one other container |
| `qol.inventory_search` | 200 | 10 | 12 / 12 | 88 / 50 | END, 7 | Inventory Search active |

A contribution that is not visible gets `HIDDEN` and reserves nothing.
Q-GUI1 and Q-GUI2 still follow the recommended answers through these values
and stay **[Open]**.

### 18.3 Visual hierarchy as built

| Active | Result |
| --- | --- |
| Tabs and Search | Tabs row, 2 px, Search row, 2 px, container. |
| Tabs only | Tabs row directly above the container (2 px). |
| Search only | Search row directly above the container. |
| Neither | Vanilla screen; nothing reserved. |

Degradation follows §5: both full (38 px) → both compact (Tabs 18, 34 px) →
Search `COLLAPSED` (title-row icon or no widget, Ctrl+F still works) with
Tabs keeping the row by the container → Tabs `COLLAPSED` too.

| Screen and size | `topPos` | Tabs | Search |
| --- | --- | --- | --- |
| Inventory, chest, Shulker Box, double chest at 1920×1080 scale 2 and 3 | ≥ 69 | Full, top row | Full, below Tabs |
| Inventory, chest, Shulker Box at 427×240 (1280×720 scale 3, 854×480 scale 2) | 36–37 | Compact (22×18), top row | Full (12), below Tabs |
| Double chest at 1920×1080 scale 4 (480×270) | 24 | Full, next to the container | Collapsed: icon in the title row |
| Double chest at 427×240 | 9 | Collapsed: hidden | Collapsed: icon, or nothing with a long title |

The hierarchy is fully visible only where both rows fit (`topPos ≥ 34`);
below that Search collapses first because its priority is lower and it keeps
Ctrl+F and the icon, while Tabs have no other affordance.

### 18.4 Inventory Tabs inside its row

- `TabLayout.contribution(imageWidth, count, visible)` declares the row;
  `TabLayout.inRow(allocation, count)` turns the allocated rectangle into
  slots: capacity `(width + 2) / 24`, 22 px tabs (18 px tall in a `COMPACT`
  row), hidden for `COLLAPSED` / `HIDDEN` or when fewer than 2 slots (3 when
  paged) fit. `TabLayout.place` and the session's `rowEnd` children scan are
  removed; tabs use the coordinator's rectangle only.
- Capacity comes from the allocated width: 7 slots on a 176 px container
  without obstacles, fewer when a registered widget shortens the row.
- **Repaging.** When capacity changes (obstacle, row change), the page is
  re-derived from the first tab shown before (`TabLayout.repage`), then moved
  to the active tab's page if that tab would be off-page; a resize or GUI
  scale change with the same capacity keeps the page as is. A new screen
  still restores the remembered page when it shows the active tab.
- **Selected tab (Q-GUI4, interim).** The selected tab is drawn joined to the
  container only when its row is directly above the container. With Search in
  between, the joined extension would cover the Search row, so the selected
  tab is marked by its lighter face only. Q-GUI4 stays **[Open]**.
- Order, discovery, pagination controls, switching, refusals, the
  experimental gate and competing-mod detection are unchanged.

### 18.5 Inventory Search

`SearchFieldLayout.plan` now takes Search's allocation from the shared
snapshot; it no longer runs the coordinator itself. The MG2 adapter
(`attachedRowTop`) is **removed**: Search no longer looks for an attached row,
and the temporary Search-above-Tabs order is gone. Search's collapsed
fallbacks (§17.2), Ctrl+F, focus, key isolation, matching, dimming and query
reset are unchanged. Search's own obstacles list for the icon and the
on-request field is the snapshot's (owned Unified widgets excluded).

### 18.6 Validation

- Unit (all pass, 389 QoL tests in total): `CombinedInventoryLayoutTest`
  (12: both, Tabs only, Search only, neither, gate OFF/ON, smallest window
  compact, Search collapsing first, both collapsed, obstacles per row,
  resize and GUI scale, registration-order determinism, 106-tab paging; every
  case checks non-overlap, screen bounds and the container edge),
  `InventoryTabsLogicTest` (12: row from the allocation, hidden contribution,
  minimum widths, compact and collapsed rows, obstacle shortening, repaging),
  `SearchFieldLayoutTest` (7), `InventoryLayoutCoordinatorTest` (16, with
  `inset`).
- Game test `runGameTestInventorytabs` passes: Tabs → Search → container on
  the player inventory (with and without the recipe book), chest, double
  chest and Shulker Box; Tabs only (Search off, selected tab joined); both
  off (no Unified widget); Search only; both on again; live gate OFF/ON;
  chest at GUI scale 3 and back; chest at 427×240 (compact tabs under
  both rows); page kept across a GUI scale change with 106 tabs; no tab
  overlaps any other widget; switching, refusals, server-rejected lock,
  30 switches without item loss, client/server menus equal, Mouse Tweaks
  wheel. Layout 18 µs per call with 106 tabs (development client).
- Game test `runGameTestInventorysearch` passes unchanged (placement on every
  screen, recipe book, Ctrl+F, focus, key isolation, Escape, query reset,
  Mouse Tweaks and Shift + double-click with an active query, feature switch,
  narrow sizes, registered obstacle).
- Screenshots inspected: player inventory with Tabs and Search, with the
  recipe book, single chest, double chest, Shulker Box, Tabs only, Search
  only, both disabled, 427×240 (smallest supported), GUI scale 3 and 4,
  106 tabs paged at scale 2 and 3. The order was Tabs → Search → container
  in every shot where both rows fit.
- Not run: the complete QoL game-test suite and a separate Mouse Tweaks
  game test (no input or interaction code changed; both focused tests cover
  Mouse Tweaks).

### 18.7 Limitations

- Overlays other mods draw without registering widgets are still not
  detected; no JEI / REI / EMI / Inventory Profiles Next adapter (Q-GUI6).
- KI-IS1 stays **Open**: not tested with Inventory Profiles Next.
- Tabs have no compact navigation affordance when their row collapses (for
  example a double chest at 427×240); they are hidden (Q-IT16, BL-IT3).
- Unified rows never move the container (Q-GUI3).
- With Search between them, the selected tab is marked only by its lighter
  face; in screenshots this is subtle (Q-GUI4).
