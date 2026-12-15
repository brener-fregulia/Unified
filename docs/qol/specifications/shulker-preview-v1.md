# Shulker Preview V1

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).
Approved by the Product Owner on 2026-11-25 (§1, §1.1). Items still marked
[Proposed] in the text are covered by §1.1 unless stated otherwise.

Show what is inside a shulker box item without placing it: a small icon of
the main content on the slot, a compact preview on hover and the exact 9×3
layout with Shift. Inspired by the behavior of Shulker Box Tooltip and Simple
Shulker Preview; no third-party code, textures or translations.

## 1. Direction [Approved 2026-11-25]

- V1 covers shulker box items only (all 17 colors).
- Normal hover shows a compact preview directly; no "contains 27 stacks"
  intermediate step.
- Shift + hover shows the full 9×3 preview in the real slot layout.
- The slot icon shows the predominant item.
- No server mod required.

### 1.1 Decisions [Approved 2026-11-25]

- Q-SP1: milestone **M1.6**, after Sound Control (M1.5).
- Q-SP2: tie rule: the kind whose first stack has the lowest slot index wins.
- Q-SP3: grouping by item, ignoring components; a representative original
  stack is used for icons.
- Q-SP4: capacity bar in V1, following the vanilla bundle bar (§6.1a).
- Q-SP5: the box's dye color as a subtle accent of the preview.
- Q-SP6: soft conflicts with Shulker Box Tooltip and Simple Shulker Preview,
  after verifying their Fabric ids.
- Q-SP7: Mixins SP-1, SP-2 and SP-3, narrowly scoped.
- Q-SP8: the three LIVE settings of §7. With `compact_preview` off, vanilla
  lines stay unless the full preview is showing.
- Identity: `shulker_preview`, Inventory, enabled by default, client-only.
- Unknown contents (no component sent, or ungenerated loot) and known empty
  contents show no icon, no bar and the vanilla tooltip; nothing is invented.

## 2. Feature identity [Approved 2026-11-25]

| Item | Proposal |
| --- | --- |
| Feature id | `shulker_preview` (already in the catalog) |
| Category | Inventory (`inventory`) |
| Milestone | M1.6 |
| Default | Enabled |
| Lifecycle | LIVE (render-only; nothing to restore) |
| Side | Client-only; no packets, no gameplay change |

Non-goals: chests, barrels, bundles, ender chests, opening or editing a box
from the tooltip, any server component.

## 3. Sources

| Source | What was used |
| --- | --- |
| Minecraft 26.3 (`minecraft-merged-deobf-26.3.jar`, `javap`; client JAR listing) | APIs and sprites in §4 |
| [Shulker Box Tooltip](https://curseforge.com/minecraft/mc-mods/shulkerboxtooltip) | Public description only |
| [Simple Shulker Preview](https://modrinth.com/mod/simple-shulker-preview) | Public description only |
| PO reference image (2026-11-25) | Slot icon at the top right of the box, capacity bar below |

## 4. Minecraft 26.3 findings (verified)

- **Data is on the client.** A shulker box item stores its contents in the
  `minecraft:container` data component (`DataComponents.CONTAINER`,
  `ItemContainerContents`, up to 27 slots, empty slots kept so positions are
  exact). Item stacks are sent to clients with all their components
  (`ItemContainerContents.STREAM_CODEC`), so a vanilla client already holds
  the full contents of every shulker in any open inventory or container. No
  server mod or request is needed. Reading API: `copyInto(NonNullList)`
  (exact slots), `nonEmptyItemCopyStream()`, `size()`.
- **Vanilla tooltip.** `ItemContainerContents` is a `TooltipProvider`: it adds
  up to five lines `item.container.item_count` ("Name x16") and then
  `item.container.more_items` ("and N more…"). Our preview replaces those
  lines while the feature is active (§6.4).
- **Tooltip images.** `ItemStack.getTooltipImage` returns empty for shulkers;
  the Food HUD already supplies its own image through the same Mixin point
  (`ItemStackTooltipMixin`) and Fabric's `ClientTooltipComponentCallback`.
  Vanilla's `ClientBundleTooltip` shows the pattern for an item-grid
  tooltip.
- **Slot decorations.** `GuiGraphicsExtractor.itemDecorations(Font,
  ItemStack, int, int[, String])` draws the count and durability bar on every
  slot in every screen (including the hotbar). Fabric API 0.166.2 has no
  decoration hook, so the slot icon needs one Mixin at the end of this
  method.
- **Shift.** `Minecraft.hasShiftDown()` (already used by Food HUD).
- **Vanilla sprites available:** `container/slot` (18×18 slot),
  `container/bundle/slot_background`, `container/bundle/bundle_progressbar_*`.
- **Unopened loot boxes** carry `minecraft:container_loot` instead of
  contents; the client cannot know what will generate.

### 4.1 What a pure client can and cannot do

| Capability | Client-only? |
| --- | --- |
| Contents of shulker items in your inventory, opened containers, creative tabs | Yes |
| Exact slot positions | Yes |
| Contents of a placed shulker box in the world (not opened) | No: block entity contents are not synced |
| Ender chest contents | No (Shulker Box Tooltip needs its server part for this) |
| Loot-table shulkers before generation | No |
| Item stacks hidden by a server plugin | Only what the server sends (§10, R-1) |

## 5. Definitions [Proposed]

- **Kind:** two stacks are the same kind when they are the same item
  (`ItemStack.isSameItem`), ignoring components. So all enchanted books are
  one kind, and named dirt counts with dirt. (Alternative in Q-SP3.)
- **Predominant kind:** the kind with the largest total count (sum of stack
  counts) in the box.
- **Tie rule:** among tied kinds, the one whose first stack is in the lowest
  slot index (top-left first, row by row). Deterministic and matches what the
  player sees in the grid.
- **Representative stack:** the first stack of the predominant kind, by slot
  index; its own components are used for the icon (enchantment glint, etc.).
- **Empty box:** no component, or only empty slots. No icon, no preview;
  vanilla tooltip unchanged.

## 6. Behavior [Proposed]

### 6.1 Slot icon

```
┌──────────────┐
│ ▓▓▓▓▓▓ [it]  │  [it] = predominant item at half size, top-right
│ ▓ box ▓      │
│ ▓▓▓▓▓▓       │
│ ▬▬▬▬▬▬▬▬     │  optional fill bar (Q-SP4)
└──────────────┘
```

- Drawn after the vanilla decorations on any slot showing a non-empty
  shulker box: player inventory, hotbar, containers, creative tabs.
- Representative stack rendered at 8×8 (half scale) in the top-right
  quadrant, as in the PO reference image; no count on the small icon.
- Not drawn for empty boxes.

### 6.1a Capacity bar [Approved 2026-11-25]

- Drawn where and like the vanilla bundle's fill bar: the item-bar position
  at the bottom of the slot icon (13×2 px with a black backing, filled
  width `min(1 + floor(fraction × 12), 13)`), in the bundle's colors: the
  bundle's blue while partly full, the bundle's red when full.
- `fraction = Σ(count ÷ maxStackSize) ÷ 27` over the 27 slots, clamped to
  [0, 1]; stacks with a non-positive max stack size count as full slots. It is
  an approximate normalized storage occupancy, not the number of used slots:
  one full stack of a 64-item is 1/27 (≈ 3.7 %), 27 full stacks or 27
  unstackable items are 100 %.
- Not drawn for empty or unknown boxes, and not drawn when the stack already
  shows a vanilla item bar, so a durability bar is never hidden.
- The predominant icon sits in the top-right quadrant and the bar on the
  bottom two pixels, so they never overlap.

### 6.2 Compact preview (hover)

```
┌──────────────────────────────────────┐
│ Purple Shulker Box                   │  vanilla name line (kept)
│ [ICON] Cobblestone                   │  predominant, 16×16
│        1,664 items                   │
│ [i][i][i][i][i][i]  +3               │  other kinds, largest first
│ 26/27 slots · 1,790 items · 9 kinds  │
│ Shift: full view                     │  dim hint
└──────────────────────────────────────┘
```

- First row: predominant kind (icon, name, total count).
- Second row: one icon per other kind, with its total count drawn on the
  icon like a stack count (counts above 999 shortened, e.g. `1.6k`); up to
  nine icons, then `+N`.
- Summary line: used slots out of 27, total items, number of kinds.
- Hint line `Shift: full view`, shown only when the full view is enabled.
- Other tooltip lines (custom name, lore, advanced tooltips) stay.

### 6.3 Full preview (Shift + hover)

- 9×3 grid of `container/slot` sprites in the exact slot order of the
  component; each slot shows its stack with the vanilla count, durability bar
  and glint, as in a real container.
- Empty slots are drawn empty.
- Releasing Shift returns to the compact preview on the next frame.

### 6.4 Vanilla lines

While the feature is active and the box is not empty, the vanilla
"Name xN / and N more" lines are not added (Mixin on the container
component's tooltip, scoped to shulker box items). Disabling the feature
restores them immediately.

### 6.5 Colors [Proposed, Q-SP5]

V1 uses the vanilla tooltip background. Tinting the grid with the box's dye
color is optional.

## 7. Configuration [Proposed]

| Setting | Type | Default |
| --- | --- | --- |
| `slot_icon` | boolean | true |
| `slot_icon_source` | enum `first_occupied` / `predominant` (§15) | `first_occupied` |
| `compact_preview` | boolean | true |
| `full_preview_on_shift` | boolean | true |

All LIVE. With `compact_preview` off, hover keeps the vanilla lines and
Shift still opens the full grid (if on).

## 8. Technical approach [Proposed]

- `ShulkerContents` (pure, unit-tested): from a list of up to 27 stacks,
  compute kinds, totals, predominant kind with the tie rule, used slots and
  the compact rows. Works on a small value model so it needs no game
  bootstrap.
- Read the component once per stack identity; cache the summary in a small
  bounded map keyed by the `ItemContainerContents` instance (it is immutable
  and shared between equal stacks), so hovering or redrawing 50 shulkers
  does not regroup every frame.
- Mixins (all client, no behavior change outside drawing):
  - SP-1: `GuiGraphicsExtractor.itemDecorations` TAIL: draw the slot icon.
  - SP-2: extend the existing `ItemStackTooltipMixin` to supply a shulker
    tooltip image (compact or full).
  - SP-3: skip `ItemContainerContents.addToTooltip` for shulker box items
    while the preview is active.
- Rendering via `ClientTooltipComponentCallback` with two original
  `ClientTooltipComponent`s; vanilla item renderer and sprites only.
- No startup scanning; nothing runs while the feature is inactive.

## 9. Compatibility [Proposed]

| Mod | Overlap | Proposal |
| --- | --- | --- |
| Shulker Box Tooltip | Same tooltip | Soft conflict on `shulkerboxtooltip` (5.4.3+26.3 JAR) |
| Simple Shulker Preview | Same slot icon | Soft conflict on `simpleshulkerpreview` (2.6.0-mc26.3 JAR) |
| REI / EMI / JEI | Use vanilla tooltips | Expected to work, not a V1 requirement |

Core policy applies: off by default when a conflicting mod is present,
explicit player choice wins.

## 10. Risks

- **R-1 Server item obfuscation.** Some server software can strip item
  components before sending them. If the container component is removed, the
  client sees an empty box and shows nothing (never invented data). To check
  on the PO's Paper server.
- **R-2 Tooltip size.** The full grid is 162×54 GUI px plus text; on small
  windows vanilla repositions tooltips, which may cover the box itself.
- **R-3 Slot icon readability.** 8×8 icons of similar items (e.g. ores) can be
  hard to tell apart; scale is fixed in V1.
- **R-4 Other decoration mods** drawing in the same corner may overlap.
- **R-5 Performance.** Many shulkers in view each draw an extra item; the
  summary cache keeps grouping off the frame path.

## 11. Acceptance criteria [Proposed]

- SP-AC-1 A shulker with only cobblestone shows a cobblestone slot icon in
  the inventory, a chest, the hotbar and the creative inventory.
- SP-AC-2 Empty shulkers show no icon and the vanilla tooltip.
- SP-AC-3 Mixed contents: the icon is the kind with the largest total count;
  on a tie, the kind seen first in slot order.
- SP-AC-4 Hover shows the compact preview with predominant item and total,
  other kinds largest first, `+N` beyond nine, and slots/items/kinds.
- SP-AC-5 Shift + hover shows the 9×3 grid with every stack in its exact slot
  and vanilla counts/durability/glint; releasing Shift returns to compact.
- SP-AC-6 The vanilla "Name xN" lines do not appear while the preview shows,
  and return when the feature is disabled.
- SP-AC-7 All 17 colors work.
- SP-AC-8 Works on a vanilla-protocol server with no server mod.
- SP-AC-9 Each setting applies without restart.
- SP-AC-10 en_us and pt_br for every new text.
- SP-AC-11 Food HUD tooltips, Target Info and other features unaffected.

QA: client game test in a disposable world (boxes given with commands,
inventory and chest screens, hover with and without Shift, screenshots);
manual check by the PO on the Paper server.

## 12. Deferred [Deferred]

- Chests, barrels and other container items; bundles.
- Ender chest preview (needs a server component).
- Tooltip lock or scrolling (Alt, Ctrl), dye-color tinting beyond Q-SP5.
- Icon position/scale settings, minimum-count thresholds.
- Preview while hovering a placed box in the world.

## 13. Decisions (resolved in §1.1)

- **Q-SP1 [Approved 2026-11-25]** Milestone: M1.5 (next) or keep M2?
- **Q-SP2 [Approved 2026-11-25]** Approve the tie rule (lowest first slot wins).
- **Q-SP3 [Approved 2026-11-25]** "Kind" = same item ignoring components (proposed), or same
  item and components (enchanted books split by enchantment).
- **Q-SP4 [Approved 2026-11-25]** Optional fill bar under the box, like the PO image
  (proposed: items stored ÷ (27 × max stack size of each slot's item), drawn
  like the durability bar). In V1 or Deferred?
- **Q-SP5 [Approved 2026-11-25]** Tint the preview with the box color in V1?
- **Q-SP6 [Approved 2026-11-25]** Declare Shulker Box Tooltip and Simple Shulker Preview as
  conflicts once their Fabric ids are read from their JARs.
- **Q-SP7 [Approved 2026-11-25]** Approve Mixins SP-1 to SP-3.
- **Q-SP8 [Approved 2026-11-25]** Approve the three settings in §7.

## 14. Implementation notes [Implemented 2026-11-25]

### 14.1 Code

Package `feature/shulkerpreview`:

- `ShulkerPreviewSettings`, `ShulkerPreviewFeature`: descriptor, three LIVE
  booleans, soft conflicts on `shulkerboxtooltip` and `simpleshulkerpreview`
  (ids read from the 26.3 JARs' `fabric.mod.json`), and the mode rule:
  Shift + `full_preview_on_shift` → full; else `compact_preview` → compact;
  else vanilla.
- `ShulkerSummary` (pure, generic, unit-tested): kinds, totals, predominant
  kind and tie rule, used slots, the 27 exact slots, the `+N` limit, the
  normalized capacity and the bundle bar width.
- `ShulkerContents`: reads `minecraft:container`; returns nothing for
  non-shulkers, a missing component, `minecraft:container_loot`, a component
  hidden by the item's `tooltip_display`, malformed contents and empty boxes.
  Summaries are cached by component identity (LRU, 256): components are
  immutable and a changed box carries a new one, so a cached summary can
  never be stale; the cache holds copies made by `copyInto`, never live
  stacks, and no render resources, so resource reloads do not affect it.
- `ShulkerTooltip`, `ShulkerTooltipComponent`, `ShulkerPreviewHooks`: the
  tooltip image and its original component, registered once through
  `ClientTooltipComponentCallback`.
- `ShulkerSlotDecorator`: the slot icon (representative stack at half scale,
  glint kept, no count) and the capacity bar in the bundle's colors at the
  vanilla item-bar position, skipped when the stack already shows a bar.

### 14.2 Mixins

| Id | Target | What |
| --- | --- | --- |
| SP-1 | `GuiGraphicsExtractor.itemDecorations(Font, ItemStack, int, int, String)` TAIL | Slot icon and capacity bar after vanilla's decorations |
| SP-2 | `ItemStack.getTooltipImage` RETURN (the existing Food HUD Mixin, extended) | Shulker image first, otherwise the Food HUD image; never both |
| SP-3 | `ItemStack.addToTooltip(DataComponentType, Getter, …)` HEAD | Cancels only the `minecraft:container` lines of a shulker box whose preview shows |

SP-3 targets `ItemStack` rather than `ItemContainerContents.addToTooltip`
(as first proposed): vanilla passes that method the component map, not the
stack, so the stack could not be identified there. The scope is unchanged:
one component on shulker boxes only.

### 14.3 Tests

- Unit: `ShulkerSummaryTest` (empty and malformed input, predominant, totals,
  grouping without components, tie rule, representative stack, exact slots,
  capacity for max stack sizes 1/16/64 at 0 %, ≈ 3.7 %, 50 % and 100 %,
  oversized and broken stacks, `+N`, short counts, modes) and
  `ShulkerPreviewFeatureTest` (descriptor, LIVE toggles, both conflicts and
  the explicit choice); the localization test covers `ShulkerPreviewTexts`.
- Client game test `runGameTestShulkerpreview` (disposable world): boxes of
  all 17 colors; full, mixed, half, tie, 12-kind, empty, component-less,
  named-with-lore boxes; enchanted sword, damaged pickaxe, three different
  enchanted books; tooltip lines and images read from the game; Shift and
  release; inventory, hotbar, chest (side by side) and creative screens; each
  setting and the feature toggle; GUI scales 1–4 at 1920×1080 and 1–2 at
  854×480 (larger scales are not available there).

### 14.4 Known limitations

- Placed boxes in the world, ender chests and loot boxes are not previewed
  (no client data).
- If server software strips the container component, the box looks unknown
  and only the vanilla tooltip shows.
- The 8×8 slot icon can make similar items hard to tell apart.
- The full grid uses vanilla tooltip placement, which may cover the hovered
  slot on small windows.
- Comparison runs with Shulker Box Tooltip and Simple Shulker Preview were
  not performed; the conflict default is covered by unit tests.

## 15. M1.6.1 polish [Approved 2026-11-25]

The Product Owner validated V1 manually on 2026-11-25 and approved two
refinements. Everything else in V1 is unchanged (capacity bar, compact
grouping and totals, full grid, color accent, conflicts, tooltip
suppression).

### 15.1 Content icon source

New LIVE enum setting `slot_icon_source` ("Content icon"):

| Value | Label (en_us / pt_br) | Slot icon |
| --- | --- | --- |
| `first_occupied` (default) | First occupied slot / Primeiro slot ocupado | The original stack of the first non-empty slot, scanning 0 to 26 row by row; nothing for an empty box |
| `predominant` | Predominant item / Item predominante | The V1 rule (§5): largest total ignoring components, ties by first slot, representative original stack |

- `slot_icon = false` hides the icon whatever the source.
- Only the small slot icon changes; the compact preview still leads with the
  predominant kind.
- Existing configurations have no value for the new key; the Configuration
  Service fills in the default (`first_occupied`) and keeps every other
  Shulker Preview setting. No schema change was needed.

### 15.2 Shift hint

The compact preview's hint is one translated line, `%s: full view` /
`%s: visão completa`, whose argument is the key name `Shift` styled gold
(`ChatFormatting.GOLD`); the rest keeps the muted hint color. The
activation key is unchanged.

### 15.3 Validation

- Unit: first occupied with slot 0 filled and empty, each source on a box
  whose first item is not the predominant one, predominant tie rule, empty
  box, the default for an existing V1 configuration with its other settings
  kept, LIVE switching, and the hint's styling.
- Game test: the same cases on real items, both modes and `slot_icon` off,
  with screenshots `29-shift-hint`, `30-icon-first-occupied` and
  `31-icon-predominant`.

## 16. Reuse by Target Info [Implemented 2026-11-27]

`ShulkerContents.summaryOf(List<ItemStack>)` exposes the summary builder for a
list of slots, so Target Info's placed-box indicator
([target-info-v1.md §17](target-info-v1.md)) uses the same grouping and
`ShulkerSummary.iconStack` selection. Shulker Preview's behavior and
appearance are unchanged.

## 17. SP1: two capacity bars in the preview [Approved 2026-12-10]

**[Approved 2026-12-10]** The PO asked for two bars, because a box can have
every slot occupied and still have room for more items (example: 1,640
bamboo blocks and 14 signs fill 27 slots but not the box).

### 17.1 Capacity calculation (audited, unchanged)

The item capacity is `Σ min(count ÷ maxStackSize, 1) ÷ 27`, where
`maxStackSize` is **each stack's own** limit (`ItemStack.getMaxStackSize()`,
which follows the `max_stack_size` component): 64 for blocks, 16 for signs
and Ender Pearls, 1 for tools and weapons. A stack with a broken limit counts
as one full slot; oversized stacks never exceed one slot. It does not assume
every item stacks to 64, so **no correction was needed**. It was already
covered by `ShulkerSummaryTest.capacityUsesEachItemsMaxStackSize`. For the
PO's example: (25 + 40/64 + 14/16) ÷ 27 = 26.5 ÷ 27 ≈ 98 %.

### 17.2 Behaviour

- **Placement (interpretation, for PO confirmation).** Before SP1 the only
  capacity bar was the bundle-style bar on the inventory **slot overlay**
  (§6.1); the compact and Shift previews had none. The brief asks for both
  bars in both previews and forbids changing the slot overlay without
  authorisation, so both bars were added **to the tooltip previews** and the
  slot overlay is unchanged (still the single item-capacity bar).
  **Reviewed by the PO 2026-12-10:** the tooltip bars stay; the slot overlay
  gets the second bar in SP1.1 (§17.4).
- **Item-capacity bar** (top): the slot overlay's value and colours, the
  bundle's blue (`BundleItem.BAR_COLOR`), red when the box is full.
- **Slot-occupancy bar** (immediately below, 1 px gap): occupied slots ÷ 27,
  counting non-empty slots whatever they hold; turquoise `0xFF2FD6C8`.
- Each bar is 2 px high on a black track, as wide as the preview: in the
  compact preview under the summary line (above the Shift hint), in the full
  preview under the 9 × 3 grid. Both use the bundle's rule at that width,
  `min(1 + ⌊fraction × (width − 1)⌋, width)`: at least 1 px for a non-empty
  box, the full width only at 100 %.
- An empty box keeps the vanilla tooltip (no preview, so no bars), as before.
- Unchanged: the item count, the slot count, the kind count, the preview
  contents, the settings and every interaction. No new setting or text.

### 17.3 Validation

- Unit tests (`ShulkerSummaryTest`): empty box, a few partial slots, all 27
  slots partial, all 27 at their own limits, mixed limits (1, 16, 64),
  non-stackable items, the PO's example, the bar rule at any width.
- Game test (`runGameTestShulkerpreview`, `capacityBars`): the same boxes,
  in different colours, read from the real component; compact and Shift
  screenshots `40-bars-*` and `41-bars-*`; GUI scales `42-bars-gui*` (the
  854 × 480 window caps scales 3 and 4 at 2; `sizes()` covers 1920 × 1080 at
  1–4 with both bars).
- Manual QA SP-01 in the [backlog](../../qa/pending-manual-tests.md).

### 17.4 SP1.1: both bars on the slot overlay [Approved 2026-12-10]

**[Approved 2026-12-10]** The PO confirmed the original intent: the Shulker
Box slot overlay also shows the occupied-slots bar. The tooltip previews are
unchanged.

- **Layout.** Both bars use vanilla's item-bar footprint, columns 2–14 (13 px)
  and rows 13–14 of the 16 × 16 slot. Row 13 is the item-capacity bar,
  unchanged (bundle blue, red when full). Row 14, where vanilla draws its
  bar's black shadow, is the occupied-slots bar in the tooltips' turquoise
  `0xFF2FD6C8`; unfilled parts stay black. Both follow the bundle rule at
  13 px (`ShulkerSummary.barWidth()`, `slotBarWidth()`).
- **Why rows 13–14.** Row 15 is the slot's last row, where Inventory
  Search draws the bottom of its yellow (direct) and turquoise (nested)
  frames; the bars never reach it, and the depth digit sits top left. The
  stack count of a box (normally 1) is not drawn.
- **Rules kept.** Only while the feature and **Slot icon** are on; never
  over another bar (`isBarVisible`); no new setting. The bars reuse the
  cached summary that already feeds the icon and the old bar: no extra
  container decoding per frame (the game test checks the build counter).
- **Validation.** `ShulkerSummaryTest.slotOverlayOccupancyBar` (few slots,
  every slot partial, full, half, mixed, the PO's example);
  `runGameTestShulkerpreview` → `slotOverlay`: the bar widths of six boxes,
  screenshots `43-slot-bars-gui1..3`, then `44-slot-bars-nested-search`
  (`bamboo`, nested frame, depth 1) and `45-slot-bars-direct-search`
  (`green shulker`); the Inventory Search game test as regression. Manual
  QA SP-02.

## 18. SC8: rules reused by the server summary [Implemented 2026-12-11]

The authoritative placed-box summary (`unified:shulker_summary`,
[Target Info §23](target-info-v1.md)) applies this feature's rules on the
server: item capacity with each stack's own limit (§17.1), first occupied
slot and predominant kind with the first-seen tie rule (§5, §15.1).
`AuthoritativeSummaryParityTest` checks both implementations agree on
random boxes. Target Info draws this feature's slot-overlay bars
(§17.4) with the same colours (`ShulkerSlotDecorator.BAR`, `BAR_FULL`,
`SLOT_BAR`, now public). Shulker Preview's behaviour is unchanged.

## 19. US2.3 · Search-aware preview [Approved 2026-12-15, PO brief]

For an active Inventory Search including contents, use the existing full
grid for an enabled preview of an indexed box so each matching position
is visible. Show the localized internal quantity, qualified if incomplete.
Use the parent search's yellow direct frame, turquoise nested frame and
relative depth, and dim occupied nonmatches. Preserve empty positions,
counts, bars and the outer quick-selection outline. Restore normal mode
when cleared or disabled. Do not force a tooltip in vanilla mode.

The SA2 panel can read the same slot marks underneath its hover and pending
layers without changing its layout, inputs or operations. It never supplies
another inventory to count. See [US2.3](inventory-search-v1.md#1513-us23--matching-quantities-approved-2026-12-15-po-brief).
