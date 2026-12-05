# Discovery: modular inventory GUI layout

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Written 2026-12-01 under the PO's brief "Modular GUI Discovery & Technical
Backlog" (backlog [BL-GUI1](../development/technical-backlog.md)).
Documentation and research only: **no production GUI code changes**.

Evidence labels used below:

- **Verified:** read in the Minecraft 26.3 client bytecode
  (`minecraft-client.jar` from the Loom cache, `javap -c`), in this
  repository's source, or measured.
- **Inferred:** follows from verified facts or from public documentation, not
  checked in game.
- **Unverified:** not checked; needs a test or the PO's environment.

Proposed architecture: [modular-inventory-gui-v1](../qol/specifications/modular-inventory-gui-v1.md).

**Status note (2026-12-05, repository audit):** this discovery describes
the code of 2026-12-01. Since then the layout coordinator was implemented
(MG1, 2026-12-01), Inventory Search moved to its own row (MG2) and Inventory
Tabs moved to its own row above it, five tabs per page on the player
inventory (MG3, 2026-12-02): see the
spec's §16–§18. The `rowEnd` coupling and the three-slot tab row of §1 no
longer exist. Themes (§5) were not implemented; they continue in the
[GUI themes discovery](unified-gui-themes.md).

## Contents

1. [Existing implementation analysis](#1-existing-implementation-analysis)
2. [Minecraft 26.3 rendering and layout findings](#2-minecraft-263-rendering-and-layout-findings)
3. [Architecture alternatives](#3-architecture-alternatives)
4. [Compatibility investigation](#4-compatibility-investigation)
5. [Theme feasibility](#5-theme-feasibility)
6. [Performance considerations](#6-performance-considerations)
7. [Technical risks](#7-technical-risks)
8. [Open questions](#8-open-questions)
9. [Recommended approach](#9-recommended-approach)
10. [Research experiments](#10-research-experiments)

## 1. Existing implementation analysis

### 1.1 GUI contributions on container screens today (Verified, source)

| Feature | Hook | Widgets | Geometry owner | Draws |
| --- | --- | --- | --- | --- |
| Inventory Tabs | `ScreenEvents.AFTER_INIT`, `afterTick` | `TabButton` (`AbstractButton`) per visible tab, plus ‹ › | `TabLayout.place` (Kotlin, unit-tested); row end found by scanning the screen's children | Its buttons (fills, item icons) |
| Inventory Search | `AFTER_INIT`, `afterTick`, `beforeExtract`, key and mouse events; Mixin IS-1 on `extractSlots`/`extractContents` | `InventorySearchBox` (`EditBox`), a `SpriteIconButton` toggle | `SearchFieldLayout.place` (title row, above, or collapsed icon) | Field after the labels; slot dimming after `extractSlots` |
| Mouse Tweaks | `AFTER_INIT`, `ScreenMouseEvents.allow*` | none | none | none (input only) |
| Shulker Preview | tooltip and slot-decoration Mixins | none | none | Inside tooltips and slots |
| Target Info, Food HUD | HUD / tooltip | none on container screens | own | Own panels |

Every feature computes its own position from `leftPos`, `topPos` and
`imageWidth`, read through its own accessor Mixin
(`ContainerScreenTabsAccessor`, `ContainerScreenSearchMixin`).

### 1.2 Why overlap happens (Verified, source)

- **Two features, one band.** Inventory Search's `ABOVE` placement on the
  player inventory and Inventory Tabs' row both use the band directly above
  the container.
- **Implicit coupling.** Tabs avoids the field only because `rowEnd` scans
  `screen.children()` for any visible widget in that band. This works for
  Search because its field is a registered widget, but:
  - it depends on Search having placed its field before Tabs lays out. Both
    attach in `AFTER_INIT`, so the order is listener registration order; Tabs
    lays out again on its next tick, which hides the problem;
  - it shrinks the row to three slots on the player inventory: ‹, one tab, ›
    (Q-IT15);
  - nothing is known about controls that are not screen children.
- **Title row.** Search's `TITLE_ROW` placement shares the title band with
  the container name and with buttons other mods put there (KI-IS1).
- **No shared priorities.** When space is short each feature falls back on
  its own (Search collapses to an icon, Tabs hides). The result is correct
  but not coordinated, and each new contribution would add more pairwise
  rules.

### 1.3 Other building blocks (Verified, source)

- `FeatureComparisons` draws settings comparisons with fills and item
  icons; no shared style.
- 121 ARGB color literals in 20 QoL and Settings files (counted with `grep`,
  2026-12-01). No theme or token layer exists.
- Configuration: QoL stores `features.<id>.settings.<key>`; the Settings
  library stores workspace-level preferences
  ([portability §2](../architecture/unified-config-portability.md#2-audit-verified-2026-12-01)).

## 2. Minecraft 26.3 rendering and layout findings

### 2.1 Screen geometry (Verified, bytecode)

- `AbstractContainerScreen.init()` sets
  `leftPos = (width − imageWidth) / 2` and
  `topPos = (height − imageHeight) / 2`, then clears and re-adds its
  `ItemSlotMouseAction`s. `init` runs on open and on every resize or GUI
  scale change, and the widget list is rebuilt each time (Verified in
  practice: Tabs and Search re-attach after every init through
  `AFTER_INIT`).
- `imageWidth` and `imageHeight` are **`final`** (set in the constructor).
  The container's size cannot change; only its origin can.
- `leftPos` and `topPos` are plain `protected int` fields.
- Sizes: chest-type 176×168, double chest 176×222, Shulker Box 176×167,
  player inventory 176×166
  ([inventory-search-v1 §2.1](../qol/specifications/inventory-search-v1.md#21-screens-and-menus-verified-menuscreens-block-entities)).

### 2.2 Slots, hit-testing and "clicked outside" (Verified, bytecode)

- `isHovering(Slot, mx, my)` calls `isHovering(slot.x, slot.y, 16, 16, mx, my)`,
  which subtracts `leftPos`/`topPos` from the mouse position. Slot positions
  (`Slot.x`, `Slot.y`) are relative to the container and never change.
- `hasClickedOutside` compares the mouse with `leftPos`, `topPos`,
  `imageWidth`, `imageHeight`. A click outside that rectangle with a carried
  item **drops it**. Any area we add above the container is "outside": a click
  there that no widget consumes would drop the carried stack (vanilla
  behavior, as on any empty screen area). Children get the click first
  (`mouseClicked` → `super.mouseClicked`), so a click on a widget never drops.
- `extractContents` pushes a matrix translated by `leftPos, topPos`, then
  draws labels, the slot highlight, `extractSlots` and the front highlight.
  `getHoveredSlot` is evaluated in the same pass with the same origin.

**Consequence:** drawing, hovering and clicking all read the same two fields.
If `topPos` changes, everything that reads it moves together, consistently.

### 2.3 What does not read `topPos` (Verified, bytecode)

- **Recipe book.** `RecipeBookComponent.getYOrigin()` is
  `(height − 166) / 2` and `getXOrigin()` is `(width − 147) / 2 − xOffset`:
  derived from the **screen** size, not from `topPos`.
  `AbstractRecipeBookScreen.init` then sets `leftPos` from
  `updateScreenPosition(width, imageWidth)` (the book pushes the container to
  the right) but never touches `topPos`.
- **Recipe book button.** `InventoryScreen.getRecipeBookButtonPosition()` is
  `(leftPos + 104, height / 2 − 22)`: x follows the container, y follows the
  screen.
- So on the player inventory, moving `topPos` alone would leave the recipe
  book panel and its button at their old height: the book would no longer
  line up with the container, and the button would sit at the wrong spot on
  the inventory background.
- **Status effects** (`EffectsInInventory`): `InventoryScreen` reads both
  `leftPos` and `topPos` around the effects code, so they likely follow
  (Inferred; the exact method was not traced).
- **Other mods** that compute positions from `topPos` in their own
  `AFTER_INIT` or `init` Mixins follow only if `topPos` is changed before they
  read it (Inferred).

### 2.4 Moving the origin versus resizing the layout

| Change | Possible? | Effect |
| --- | --- | --- |
| Grow `imageHeight` | No: `final` | — |
| Shift `topPos` down after `AbstractContainerScreen.init` sets it | Yes, by Mixin | Slots, labels, hit-testing, outside-click and effects stay consistent (Verified by reading; not run). Recipe book panel and button do **not** follow (Verified by reading). Widgets other mods placed earlier in `init` do not follow (Inferred). |
| Keep `topPos`; use the margin above it | Yes, no Mixin | Today's approach. Space above = `topPos`. |

The margin is fixed: total spare height = `height − imageHeight`. Shifting the
container down only moves margin from below to above. It never creates
space, and the container's bottom must stay on screen
(`topPos + imageHeight ≤ height`).

### 2.5 Available space (measured, see [§10 E2](#e2-vertical-space-per-window-and-gui-scale))

| Window and GUI scale | Scaled height | Inventory `topPos` | Chest | Shulker | Double chest `topPos` (total spare) |
| --- | --- | --- | --- | --- | --- |
| 854×480 at 2, 1280×720 at 3, 2560×1440 at 6 | 240 | 37 | 36 | 36 | **9** (18) |
| 1366×768 at 3 | 256 | 45 | 44 | 44 | 17 (34) |
| 1920×1080 at 4 | 270 | 52 | 51 | 51 | 24 (48) |
| 1280×720 at 2, 1920×1080 at 3, 2560×1440 at 4 | 360 | 97 | 96 | 96 | 69 (138) |

240 scaled pixels is the floor: Minecraft does not offer a GUI scale that
makes the scaled size smaller than 320×240 (Inferred from the scale rule;
consistent with the in-game observation that 1280×720 caps the scale at 3).

A full stack (22 px tabs + 2 + 12 px search + 2) needs **38 px**; a compact
stack (18 + 2 + 12 + 2) needs **34 px**.

- Single containers and the player inventory have 36–37 px at the floor:
  the compact stack fits, the full stack does not by 1–2 px.
- The double chest has 9 px at the floor and 24 px at 1920×1080 scale 4: no
  stack fits above it without moving the origin; even with the whole margin
  (18 px) only compact tabs fit.

### 2.6 Input, focus and narration (Verified, source and bytecode)

- Mouse: children first, then slots (§2.2). Fabric's
  `ScreenMouseEvents.allow*` run before the screen; Mouse Tweaks uses them and
  acts only on slots.
- Keyboard: children first, then the inventory key closes the screen and
  hotbar keys act on the hovered slot. Inventory Search already guards this
  (`allowKeyPress` while focused). The recipe book captures every key while
  its search is focused (`isInputCaptured`).
- Focus: `Screen` keeps one focused child; Tab navigation walks children
  (in list order, Inferred). Contributions added as widgets join Tab order and narration for
  free.
- Narration: widgets supply `updateWidgetNarration`; `TabButton` narrates
  "Tab N of M: name, selected".

### 2.7 Render order and strata (Verified, bytecode)

`AbstractContainerScreen.extractRenderState`: `extractContents` (which first
calls `Screen.extractRenderState`, i.e. background then widgets, then the
translated labels and slots), then the carried item, then the tooltip.
`AbstractRecipeBookScreen` adds `nextStratum()` before the recipe book and
again before the carried item. Widgets are therefore drawn **under** the
labels; that is why Inventory Search draws its field at the end of
`extractContents` (Mixin IS-1). Tooltips are always last and on top.

Widgets outside the image are not clipped: today's tabs above the container
draw normally (Verified in screenshots); no scissor was found in these
methods.

## 3. Architecture alternatives

### Option A — Independent placement (today)

Each feature computes its own rectangle.

- **For:** no new code; features stay isolated.
- **Against:** pairwise avoidance grows with every contribution; order of
  `AFTER_INIT` listeners matters; no shared priority when space is short;
  Tabs and Search already compete (§1.2). Cannot express "Tabs above Search".
- **Verdict:** does not meet the PO's direction.

### Option B — Shared layout coordinator (recommended [Proposed])

A small coordinator in the QoL Core owns the band above the container. Each
feature registers a **contribution** (id, region, preferred and minimum
height, priority, visibility); the coordinator assigns rectangles once per
invalidation and features place their own widgets inside them.

Conceptual pieces (names not mandatory):

- `GuiRegion`: `ABOVE_CONTAINER` stacked rows (V1); later `TITLE_ROW`,
  `BELOW`, sides if ever needed.
- `GuiContribution`: what a feature declares.
- `LayoutCoordinator`: pure geometry, Minecraft-free, unit-tested like
  `TabLayout`.
- `GuiTheme`: style tokens (§5).
- `GuiCompatibility`: reserved rectangles from other mods (§4).

- **For:** one place decides order and overflow; features never read each
  other's widgets; testable as pure Kotlin; no change to vanilla geometry.
- **Against:** a small new Core API; existing features migrate.
- **Verdict:** smallest design that gives independent contributions.

### Option C — Wrapped container screen

Unified replaces or wraps every supported screen with its own screen that
embeds the vanilla one.

- **Against:** every other mod that targets `ContainerScreen`,
  `InventoryScreen` or `ShulkerBoxScreen` by class (Inventory Profiles Next,
  JEI/REI handlers, Mouse Tweaks-like mods, resource packs) would see a
  different screen class or miss its hooks; the recipe book, Fabric screen
  events and `MenuScreens` registration would need rework; high risk for
  item safety (input forwarding). Not justified by stacking two rows.
- **Verdict:** rejected for V1 [Proposed].

### Option B′ — Coordinator plus origin shift (later, only if needed)

Option B, plus moving the container down by Mixin when the stack does not fit
above it. §2.3–2.5 show it is consistent for slots but not for the recipe
book, and it only redistributes the existing margin. Considered only for
`ContainerScreen` (no recipe book) after an in-game spike (§10 E5). Not in
V1 [Proposed].

## 4. Compatibility investigation

| Mod | 26.3 build | How it adds UI | Integration API | Changes origin? | Evidence |
| --- | --- | --- | --- | --- | --- |
| Inventory Profiles Next | Reported by the PO in use (KI-IS1) | Buttons on container screens, including the title band of a large chest | None known for exclusion | Unverified | KI-IS1 screenshot; registration method **Unverified** |
| JEI | Yes (Verified on Modrinth, 2026-11-28, Inventory Search §5.1) | Overlay beside the container; search at bottom center | Plugin API with "extra GUI areas" per container screen (Inferred from public API docs) | No (Inferred) | Not installed in tests |
| REI | Yes (same source) | Overlay beside the container; search at bottom | Plugin API with exclusion zones (Inferred) | No (Inferred) | Not installed |
| EMI | **No** 26.3 build when checked (2026-11-28) | Overlay | Exclusion areas (Inferred) | No (Inferred) | — |
| Vanilla recipe book | Built in | Panel left of the container, pushes `leftPos` | — | Moves `leftPos` only (Verified) | §2.3 |
| Competing Inventory Tabs mods | `inventorytabs`, `inventory_tabs` ids | Tabs above the container | — | Unverified | CMP-2 already turns Unified's tabs off by default |

What can be detected:

- **Screen children** (widgets added with `addRenderableWidget` or Fabric's
  `Screens.getWidgets`) have reliable bounds (`getRectangle`). Verified for
  vanilla and Unified widgets.
- **Overlays drawn directly** (recipe viewers, many mods' buttons) are not
  children and have no discoverable bounds. They cannot be avoided
  automatically. This limitation is permanent for Option B unless the other
  mod cooperates.
- Recipe viewers ask *other* mods to report areas they should avoid; reporting
  Unified's rows to them is the cooperative direction (needs their APIs as
  optional dependencies: not added during discovery).

Strategy [Proposed]:

1. Stay inside the band directly above the container and left of the
   container's right edge: recipe viewers use the sides and bottom, so this
   band is the least contested (Inferred).
2. Treat visible screen children that intersect a region as obstacles
   (generalizes today's `rowEnd`).
3. Report Unified rows to JEI/REI/EMI through their exclusion APIs in an
   optional adapter, only after PO approval of the dependency (Q-GUI6).
4. Known adapters (for example Inventory Profiles Next) only with evidence of
   a conflict and of how its buttons are registered.
5. Never promise universal collision avoidance.

## 5. Theme feasibility

- **Procedural drawing** (fills, outlines) is how every Unified component
  draws today, so semantic tokens can replace literals without new textures.
  Sprites (Minecraft's GUI atlas) stay for icons only.
- **Tokens [Proposed]:** `surface.background`, `surface.border`,
  `surface.raised`, `text.primary`, `text.secondary`, `text.disabled`,
  `accent.selected`, `accent.hover`, `accent.match`, `state.disabled`,
  `focus.ring`, `overlay.opacity`. Each theme is a fixed map from token to
  ARGB color.
- **Vanilla:** the container greys used today (for example `0xFFC6C6C6`,
  `0xFF8B8B8B`, `0xFF373737`).
- **Dark:** dark surfaces, light text; selected and focus colors kept at
  ≥ 4.5:1 contrast with text and ≥ 3:1 with the surface (WCAG 2.x thresholds
  used as a target).
- **Transparent:** surfaces at reduced alpha over the world; borders and text
  stay opaque so item icons and labels stay readable.
  *(History: the PO renamed this theme **Glass** on 2026-12-02 and defined it
  as a frosted, layered material, not plain transparency; see
  [unified-gui-themes](unified-gui-themes.md).)*
- **Item icon contrast:** items are drawn by vanilla and cannot be recolored;
  the tab face behind them must keep enough contrast in every theme (Dark:
  medium grey face, not black).
- **Live change:** components read tokens at draw time from the current
  theme, so a change applies on the next frame without re-init.
- **Ownership options:** (a) tokens and the theme setting in the Settings
  library, used by QoL now and Optimizations or Graphics later; (b) QoL only.
  The library already owns workspace-wide preferences
  (`experimental_features_enabled`), and the workspace itself would follow the
  theme, so (a) fits better [Proposed]; inventory widgets stay QoL's.
- **Full vanilla reskin** (BL-TH2): needs texture replacement or drawing over
  vanilla backgrounds of every screen, interacts with resource packs and other
  mods' screens. Different risk class; not part of the MVP.

## 6. Performance considerations

- Layout today: Tabs ≈ 5 µs per tick (measured, inventory-tabs §20.5);
  Search lays out on init and on change.
- Coordinator target [Proposed]: layout only on invalidation, not per frame
  and not per tick; ≤ 50 µs per layout with ≤ 8 contributions (budget, to be
  measured); zero allocations per frame; obstacle scan ≤ one pass over
  `children()` per layout.
- Invalidation triggers: screen init (open, resize, GUI scale), feature
  enable/disable (Core state change), contribution visibility change (for
  example Tabs gaining its first other container), theme change (redraw only,
  no relayout unless sizes change), recipe book toggle (`leftPos` change,
  detected by comparing the origin on tick), container switch (new screen →
  init), installed-mod compatibility state (startup only).
- A cheap per-tick check (origin and children count unchanged) decides
  whether to relayout, instead of recomputing every tick.

## 7. Technical risks

| ID | Risk | Mitigation |
| --- | --- | --- |
| R-GUI1 | Overlays drawn by other mods cannot be detected | Least-contested band; cooperative adapters; documented limitation |
| R-GUI2 | Origin shift misaligns the recipe book and other mods' widgets | Not in V1; spike E5 before any decision |
| R-GUI3 | Clicks on empty parts of a new row drop the carried item (vanilla "outside" rule) | Rows are only as wide as their widgets; the same as today's empty margin; document |
| R-GUI4 | Migration regresses Inventory Search keyboard rules or Mouse Tweaks | Keep input handling in the features; existing game tests stay green |
| R-GUI5 | At 240 px scaled height the full stack does not fit (1–2 px short) | Compact stack (34 px) defined; ordered collapse rules |
| R-GUI6 | Double chests at small sizes have no room for either row | Search falls back to its icon; tabs hidden (today) or origin shift later (Q-GUI3) |
| R-GUI7 | Over-engineering into a GUI framework | Only one region in V1; no styling engine; no wrapper screen |

## 8. Open questions

Listed with the spec's PO decisions:
[modular-inventory-gui-v1 §15](../qol/specifications/modular-inventory-gui-v1.md#15-open-product-owner-decisions).

## 9. Recommended approach

**Option B, smallest form [Proposed]:** a Minecraft-free layout coordinator in
the QoL Core for one region, `ABOVE_CONTAINER`, stacking rows top-down in a
fixed order (Inventory Tabs, then Inventory Search, then the container). Each
feature declares a contribution and places its own widgets in the rectangle
it receives. Visible screen children that are not Unified's are obstacles.
No origin shift, no wrapper screen, no new dependency. Themes as a small token
map owned by the Settings library. Migrate Search first (it moves), then
Tabs.

## 10. Research experiments

Run 2026-12-01. No production code changed; nothing merged.

### E1. Vanilla screen geometry and input (bytecode)

`javap -p -c` on `AbstractContainerScreen`, `AbstractRecipeBookScreen`,
`InventoryScreen`, `RecipeBookComponent` from the Loom cache's 26.3 client
jar. Results in §2.1–2.3, §2.7. Verified.

### E2. Vertical space per window and GUI scale

A Python script applied the scaled-height rule (`ceil(h / scale)`, largest
scale keeping ≥ 320×240) to five window sizes and the four image heights.
Results in §2.5. The 240 px floor matches the earlier in-game observation
that 1280×720 caps the GUI scale at 3 (inventory-tabs §20.6).

### E3. Stacked row geometry (calculation)

Double chest at 1920×1080, scale 4 (`topPos` 24): full tabs row (22 + 2)
fits exactly; Search (14) does not → Search stays as its title-row or icon
fallback. Same screen at scale 3 (`topPos` 69): full stack (38) fits with
31 px to spare. Player inventory at the 240 floor (`topPos` 37): compact stack
(34) fits; full stack misses by 1 px.

### E4. Third-party widget bounds (source reasoning)

Confirmed from source that Tabs' `rowEnd` detects Inventory Search because the
field is a screen child. Recipe viewers and Inventory Profiles Next were not
installed; their registration method stays Unverified (IT-06, IT-08, IS-07).

### Not run

- **E5. Origin shift in game** (Mixin moving `topPos` on a `ContainerScreen`
  during a development-only game test: slot clicks, Shift+double-click, drag
  and outside-click drop). Proposed before any decision on Option B′.
- **E6. Focus arbitration** between the tabs row and the search field in a
  game test (Tab order, Ctrl+F, Enter on a tab while the field has text).
  Proposed for milestone MG1 of the spec.

They need game-test code and were not required to choose Option B.
