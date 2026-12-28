# Enhanced Debug V1 (ED0–ED2.1)

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).
**Implemented 2026-12-21** as one consolidated milestone under the PO's
ED0–ED2 brief (2026-12-21), which approved the scope, the name, the
ownership split and the first metric. ED0, ED1 and ED2 keep their own
identifiers for traceability.

**Accepted 2026-12-22 [Approved, PO].** The PO accepted ED0–ED2 for
progression within its implemented and automatically validated scope,
approved the seven decisions of §11 and approved Enhanced Debug for the
REL1 candidate scope, subject to the consolidated manual QA and the
existing release gates. The PO's
manual validation passed 21 of 21 checks (§9.4).

**ED2.1 (2026-12-22) [Approved, PO brief]** centralizes every
Unified-owned debug metric in the shared registry (§6.1), moves the Food
HUD's F3 line into it (§6.5), makes Overlay the default of both metrics
and adds the metrics to Settings search (§6.3). Where the ED0–ED2 approval
and the ED2.1 brief differ, ED2.1 wins: the entity count now defaults to
Overlay, not Off. Its migration is in §6.6, its validation in §9.5.
Remaining items are in §12.

Findings carry one of these labels:
- **Verified**: read in the decompiled Minecraft 26.3 and 26.4 client, or run in game.
- **Inferred**: follows from verified facts.
- **Proposed** or **Open**.

Origin: [ED0 discovery entry](../../discovery/enhanced-debug-ed0.md).

## 1. Scope and ownership [Approved 2026-12-21, PO brief]

- **Enhanced Debug** (`enhanced_debug`, HUD & Information, LIVE) customizes
  the vanilla debug overlay (F3) and its configuration screen (F3 + F6). It
  owns per-entry colors and the Unified debug metrics.
- **Enhanced Statistics** keeps its historical Statistics screen. Its
  settings panel shows a separate **Unified debug metrics** section, where
  the metrics are configured (§6.3). Metrics are not statistics: nothing is
  recorded, kept as history or sent anywhere.
- **Target Info** keeps its own overlay. The entity count reuses its
  entity-name localization fallback (`TranslationRecovery`) and does not
  draw inside or over its panel (§7.4).
- The features stay independent:
  - Turning off the Enhanced Statistics screen replacement changes nothing in
    Enhanced Debug or the metrics.
  - Turning off Enhanced Debug removes every control and color, the metrics
    and the label, and restores vanilla rendering. The saved colors and
    metric settings are kept.
- There is no second configuration system, overlay engine or entity counter.
  Colors and metric settings are ordinary Unified settings (§4.3). Metrics
  are drawn by the vanilla debug overlay (§6.4).

## 2. Verified vanilla behavior (26.3 and 26.4)

| Aspect | 26.3 | 26.4 |
| --- | --- | --- |
| Entry registry | static map `DebugScreenEntries`, `register(Identifier, DebugScreenEntry)` | `BuiltInClientRegistries.DEBUG_SCREEN_ENTRY`, keyed by `ResourceKey` |
| Entry output | `addPriorityLine`, `addLine`, `addToGroup(Identifier, …)` | `addPriorityLine`, `addToGroup(DebugGroup, …)`, `addFactToGroup(group, name, fact)`, custom renderers |
| Text drawing | `DebugScreenOverlay.extractLines`: each `String` at `0xFFE0E0E0` | `DebugGroupContents.extract`: titles (`Component`), fact names (`String`, `0xFFE0E0E0`), fact values (`Component`, `0xFFD0D0D0` or their own colors), lines (`String`) |
| Group accent | none | `DebugGroup.Builder.withAccentColor(rgb)` |
| Modes | `DebugScreenEntryStatus`: `ALWAYS_ON`, `IN_OVERLAY`, `NEVER` | same |
| Persistence | `debug-profile.json` in the game directory | same; unknown keys are kept as identifiers |
| F3 + F6 screen | `DebugOptionsScreen`, rows of 350 px: name, then three 60 px buttons (never, overlay, always), right-aligned; search box; categories `SCREEN_TEXT` and `RENDERER` | same layout; the row knows its `ResourceKey` |
| Reduced debug info | `DebugScreenEntry.isAllowed(reduced)` per entry; `Minecraft.showOnlyReducedInfo()` | same |

Embedded `§` formatting codes in a line override its default color. Some
lines carry their own colors (warnings, 26.4 fact values). Both are
**Verified** in the decompiled source.

## 3. Naming [Approved 2026-12-21]

"Enhanced Debug" (`en_us`), "Depuração Avançada" (`pt_br`). Enhanced
Statistics is not renamed.

## 4. ED0 — Architecture

### 4.1 Decorating the vanilla pipeline

Enhanced Debug never replaces the overlay, the configuration screen or the
debug profile. Version-specific Mixins decorate them:

- **Overlay** (`DebugOverlayEraMixin`):
  1. At the start of each frame it resets the per-frame tint table.
  2. It appends the visible Unified metric ids to the entries vanilla
     enables, and resolves those ids to metric entries.
  3. While an entry with a color runs `display`, it makes that color current
     (`DebugTint.during`).
- **Displayer** (`DebugDisplayerEraMixin`, on vanilla's own anonymous
  displayer `DebugScreenOverlay$1`): it tags each line, fact name and fact
  value an entry adds with the current color.
  - The displayer object passed to entries is always vanilla's own. Sodium
    adds an interface to it and casts it inside `DebugEntryFps`.
  - A first design passed a wrapping displayer instead. With Sodium 0.9.4 on
    26.4 it crashed the game (**Verified**: Fast run on 2026-12-21, ED-DEBUG
    and AT2-FOOD optimized), and was replaced before release.
- **Text** (`DebugTextEraMixin`): wraps the vanilla `text(…)` calls and
  replaces their default color with the tagged color of that exact text
  object (`DebugTint`, keyed by identity).
- **F3 + F6 rows** (`DebugOptionsEntryEraMixin`): adds the swatch (§5.1)
  to each row built while the feature is active.

Unknown and third-party entries pass through untouched until a color is set
for them.

### 4.2 Stable identifiers

Colors are keyed by the entry's vanilla identifier
(`minecraft:fps`, `mymod:entry`). The format is
`namespace:path`, with at most 64 characters for the namespace and 128 for the path.
Metric entries use `qol_unified:unified_metric/<id>`, outside vanilla's
namespace. They are never written to vanilla's debug profile.

### 4.3 Configuration ownership

| Data | Owner | Where |
| --- | --- | --- |
| Entry modes (Off, In Overlay, Always), profiles | Vanilla | `debug-profile.json`, unchanged by Unified |
| Entry colors | Enhanced Debug | `enhanced_debug.colors`: map of entry id → `{rgb}`, at most 256 |
| Metric definitions (id, name, default, lines) | The feature whose data it shows: `entity_count` Enhanced Debug, `food_hud` Food HUD | `DebugMetrics` registry, at client start (§6.1) |
| Metric modes and colors | Enhanced Debug | `enhanced_debug.metrics`: map of metric id → `{mode, rgb}`, at most 32 |
| Enable / disable | Unified Core | `enhanced_debug.enabled`, default on **[Approved 2026-12-22]** |

Only differences from the defaults are stored:
- A color equal to its palette default is removed.
- A metric entry equal to its default mode and color is removed.

Configuration portability and validation follow the Core's map settings;
an invalid key or field is dropped on load.

### 4.4 Version adapters

Shared code compiles against 26.3. The 26.4 differences live in
`targets/mc26_4`:
- the Mixins and `EraClient.debugGroup`;
- a `ColorSwatch` signature hunk in the 26.4 patch.

Metric groups get a titled 26.4 `DebugGroup` with the metric's accent
color. In 26.3 the lines are grouped under the metric id.

### 4.5 Lifecycle

- **Enable** installs the hooks once: the HUD label element, a client tick
  for the counter, and a disconnect hook that clears it.
- **Disable** clears the counter and makes every hook a no-op.
- Rows of an F3 + F6 screen that was already open keep no swatch after
  disabling. They gain one when the screen is opened again.
- Language and resource reloads change nothing stored. Names are resolved
  when drawn.

## 5. ED1 — Debug entry colors

### 5.1 Swatches in F3 + F6

- Every row of the `SCREEN_TEXT` category gets a 12 px swatch, 4 px left of
  its mode buttons. Rows of the renderer category (chunk borders, hitboxes…)
  draw no text and get none.
- The swatch shows the current color. Its tooltip and narration read
  "Color of <entry>: #RRGGBB".
- A name long enough to run under the swatch is shortened with "…".
- The swatch does not change the mode buttons, scrolling, search, profiles
  or any F3 shortcut.
- Opening the picker and returning keeps the search text and the scroll
  position.

### 5.2 Color picker

The picker is a Unified Core screen (`ColorPickerScreen`). It contains:
- a preview;
- a hex field that accepts `#RRGGBB`, `RRGGBB`, `#RGB` and `RGB`;
- red, green and blue sliders;
- 16 presets;
- Reset (tooltip: the default color), Restore palette defaults (asks for
  confirmation), Done and Cancel. Escape cancels.

While the picker is open, the F3 overlay is drawn behind it with the color
being chosen, as a live preview. Done saves through the Core and applies
immediately. Cancel discards the preview.

### 5.3 Default palette [Approved 2026-12-21, PO brief; exact values and vanilla-color exceptions Approved 2026-12-22]

| Group | Color | Entries |
| --- | --- | --- |
| Performance | green `#8CE68C` | fps, tps, gpu_utilization, simple_performance_impactors, chunk/entity/particle render stats |
| Coordinates | cyan `#7FDBEA` | player_position, player_section_position, player_speed |
| Memory and resources | amber `#F2C25B` | memory, detailed_memory, system_specs, chunk_source_stats, chunk_section_status, chunk_load_status, sound_cache |
| Biome and world | green `#B8DC72` | biome, light_levels, heightmap, local_difficulty, chunk_generation_stats, environment_attribute, looking_at_block, looking_at_fluid, looking_at_block_tags |
| Time | orange `#FFAA55` | day_count |
| Entities | purple `#C9A0FF` | looking_at_entity, looking_at_entity_tags, entity_spawn_counts, Unified entity count |
| General | vanilla `#E0E0E0` | everything else: game_version, sound_mood, post_effects, lightmap_texture, third-party entries; the Food HUD metric's default color (§6.5) |

The colors are soft and few, and stay readable on the overlay's dark
backdrop. They do not form a rainbow.

### 5.4 Rendering rules

- Only the vanilla default color is replaced. Text with its own color
  (warnings, `§` codes, colored 26.4 fact values) keeps it.
- If one text object is tagged by two entries with different colors in a
  frame, it is drawn in vanilla color.
- With the feature off, nothing is tagged and every line is drawn exactly as
  vanilla draws it (**Verified**, ED-DEBUG `01-f3-vanilla`).

## 6. ED2 — Unified debug metrics

### 6.1 Registry

`unified.qol.core.debug.DebugMetrics` is a small static registry, filled
once at client start. It rejects duplicate or invalid ids
(`[a-z0-9_]{1,64}`).

A `DebugMetric` has:
- an id and a name key;
- a default color;
- a default mode (Overlay since ED2.1);
- optionally, the feature whose data it shows: while that feature is off
  the metric draws nothing and its settings row is dimmed;
- whether it may show under reduced debug info (no by default);
- its lines. A metric with no lines in a frame draws nothing.

V1 registers two metrics, in this order: `entity_count` (§7) and
`food_hud` (§6.5).

**Centralized Unified debug metrics [Approved 2026-12-22, PO, ED2.1].**
This is the standard architecture for every Unified debug output, present
and future:
- every Unified-owned debug metric is a `DebugMetric` registered here, and
  configured (mode and color) in the Unified debug metrics section of the
  Enhanced Statistics settings (§6.3);
- no Unified feature registers a vanilla debug entry of its own, so the
  vanilla F3 + F6 screen lists only vanilla and third-party entries, which
  stay configured there;
- there is one rendering path, the vanilla overlay loop (§6.4).

### 6.2 Modes

Off, Overlay (only while F3 is open) and Always (also while it is closed)
are mutually exclusive. They mean what vanilla's Off / In Overlay / Always
mean.

### 6.3 Settings section [Approved 2026-12-21: location; layout and restoration Approved 2026-12-22]

The Enhanced Statistics panel of Unified Settings ends with **Unified debug
metrics**:
- a title and a short explanation;
- a warning while Enhanced Debug is off;
- one row per metric, in registration order: its localized name, the three
  mode buttons in vanilla's F3 + F6 style, and a swatch that opens the same
  picker (§5.2). A metric's row is dimmed while the feature it belongs to
  is off.

The Enhanced Debug panel shows how many custom colors exist, with
Restore palette defaults (confirmed). It points to Enhanced Statistics for
the metrics.

**Search (ED2.1).** Unified Settings search lists each metric as a setting
of the Enhanced Statistics page, with its localized name and the mode
labels (Off, In Overlay, Always). Choosing the result opens that page and
reveals the metric's row. It reuses the workspace's existing search
entries (`WorkspaceSetting`); no search code was added.

The section belongs to Enhanced Debug's settings: turning off the
Enhanced Statistics screen replacement changes neither the section nor
the metrics.

### 6.4 No duplication

A visible metric joins vanilla's list of enabled entries only for the frame
being drawn. It is drawn once, through the vanilla overlay, and never
stored in vanilla's profile. A metric whose mode does not show draws
nothing and costs nothing.

### 6.5 Food HUD metric (ED2.1) [Approved 2026-12-22, PO brief]

The Food HUD's F3 line is the metric `food_hud`, owned by the Food HUD and
registered at client start:
- **Content:** unchanged, one line: food level and saturation as the
  server last sent them, e.g. `Food: 14, saturation: 3.5 (last value sent
  by the server)`. Exhaustion is still not shown (the client never
  receives it).
- **Name:** "Food and saturation (Food HUD)" / "Fome e saturação (HUD de
  Comida)". On 26.4 it is the group title; on 26.3 groups have no title.
- **Default mode:** Overlay. **Default color:** vanilla `#E0E0E0`, so the
  line looks as before until recolored.
- **Lifecycle:** the line draws only while the Food HUD is on; the Food
  HUD's HUD overlays, previews and tooltips are unchanged. Like every
  metric it needs Enhanced Debug on (§1).
- **Removed:** the vanilla debug entry `qol_unified:food_hud` (its F3 + F6
  row) and the Food HUD setting `debug_info`, which the mode replaces. The
  metric keeps the id `food_hud`.

### 6.6 Configuration migration (ED2.1)

The Unified Client configuration moves from schema 1 to schema 2
(`DebugMetricMigration`), once, through the Core's migration path: the
file is backed up (`backups/config-<time>-pre-migration.json`) and
migrated in memory, then written on the next save.

| Schema 1 state | Food HUD metric after migration |
| --- | --- |
| `food_hud.debug_info` = `false` | Off (the line never showed) |
| otherwise, `qol_unified:food_hud` saved as `alwaysOn` in `debug-profile.json` | Always |
| saved as `inOverlay` | Overlay |
| saved as `never` (the player turned it off in F3 + F6) | Off |
| no saved status (a preset profile, or a custom one that never named it) | Overlay, the new default |
| a custom F3 + F6 color for `qol_unified:food_hud` | that color; the override leaves `enhanced_debug.colors` |

- `debug_info` is removed from the Food HUD settings. Every other setting
  and unknown data is kept.
- **`debug-profile.json` is only read**, never written or reset. Vanilla
  keeps the now-unregistered entry's status and ignores it, so profiles,
  presets and other mods' entries are untouched. A client that predates
  ED2.1 would read it again.
- **Entity count:** schema 1 stored its default (then Off) as no entry,
  so an untouched metric is now Overlay. Explicit choices (Always,
  Overlay, or Off with a custom color) were stored and are kept.
- **Limitation:** Off with the default color was also stored as no
  entry. It cannot be told apart from never touched, so it becomes
  Overlay. The same holds for a Food HUD line that was hidden only because
  vanilla never showed new entries.
- A configuration that already reads schema 2 is not migrated again, so a
  later choice of the default is never undone. A fresh configuration starts
  at schema 2 with both metrics at Overlay.
- A pre-ED2.1 client opens a schema 2 file read-only, as the Core does for
  any newer schema.

### 6.7 Before Minecraft 1.21.9

[Approved 2026-12-28, PO] Minecraft before 1.21.9 has neither F3 entries nor
the F3 + F6 options screen. Enhanced Debug stays, without imitating that screen:

- **Unified metrics** (Mob Count, Food HUD) work as in §6: Off, Overlay and
  Always, with their colors.
- **Vanilla's F3 text** takes the same default palette and the same saved
  colors, under the same entry ids. Unified tells the lines apart by the fixed
  English beginnings Minecraft writes in code, never by translated text. A line
  it does not know, such as one from another mod, stays vanilla. Nothing is
  added that the version does not show.
- **Colors** are chosen in Unified Settings, on the page of Enhanced
  Statistics, under the metrics: one row per entry, with the same picker.
- With Enhanced Debug disabled the F3 overlay is vanilla's.
- Which vanilla lines appear cannot be chosen: that is the later options screen.

The configuration file is the same in every version: colors saved on a later
version for entries this one lacks are kept.

## 7. First metric: entity count by block and type

### 7.1 Target

The count applies to the mob under the crosshair (`Minecraft.hitResult` is
an entity hit and the entity is a living `Mob`). Nothing is counted
without one: the F3 line reads "Mobs in block: no mob targeted" and no
label is drawn.

### 7.2 Block membership rule [Approved 2026-12-21: exact rule; rule and mob definition Approved 2026-12-22]

An entity belongs to block `B` when `Entity.blockPosition()` equals `B`.
That is the floor of its feet coordinates (x, y, z).

- **Neighbouring blocks:** a mob standing at x = 0.95 is in block x = 0;
  at x = 1.05 it is in block x = 1. A bounding box that overlaps the next
  block does not count there.
- **Vertical separation:** a mob at y = 101.2 is in the block above a mob
  at y = 100.0, even when their boxes touch.

The targeted block is the target's own block position.

### 7.3 What is counted, grouping and order

- **Counted:** living, non-player `Mob`s in the client's level.
- **Not counted:** players, items, experience orbs, projectiles, armor
  stands and other non-mob entities.
- **Grouping:** by registered `EntityType`. Named and unnamed mobs of one
  type form one group, and modded types work the same way.
- **Names:** the type's localized name. A name blanked by a resource pack
  is recovered as Target Info does, falling back to the registry path.
- **Order:** count descending, then name, then type id.
- **No cap:** no value is hard-coded or capped. 24 is not special, and
  this is not a cramming calculation.

### 7.4 Presentation [Approved 2026-12-22]

- **Label:** a single label above the targeted group, drawn in the metric's
  color on a translucent background:
  - `Piglin ×24` when one type fills the block;
  - `Piglin ×20 (24 in block)` for the targeted type in a mixed block.
  
  It is a HUD element anchored to the block centre, 0.3 blocks above the
  tallest counted mob, and projected with
  `GameRenderer.projectPointToScreen`. It is clamped to the screen and
  skipped when the point is behind the camera. It never draws through walls
  or for blocks other than the target's: there is no ESP.
- **F3 lines:** `Mobs in block X Y Z: <total>`, then one `  <Type>: <n>` line
  per type.
- **Target Info:** Target Info's panel sits at the top centre, while the
  label sits at the group. The ED-DEBUG scenario checks they do not overlap
  at the default layout.

### 7.5 Visibility

The label and lines follow the metric's mode (§6.2). They are hidden when:
- the HUD is hidden (F1);
- any screen is open (label only) **[Approved 2026-12-22]**;
- reduced debug info is on (the `reduced_debug_info` game rule, or the
  accessibility option).

### 7.6 Multiplayer

Only entities the client tracks are counted. That works the same in
singleplayer and on Fabric, Paper and vanilla servers, and needs no Unified
Server. A server can limit what a client tracks (view and entity tracking
distances, plugins that hide entities). Multiplayer counts may therefore be
incomplete. They are what the client knows, not an authoritative server
count.

### 7.7 Cost and invalidation

- **Cost:** one bounded query (`getEntitiesOfClass` over one block) per
  client tick while the metric is visible. There is no per-frame scan, and
  no scan of other blocks or groups.
- **Recount at once:**
  - when the target changes (another entity, or none);
  - when the level changes.
- **Within a tick:** entity movement, spawns and removals.
- **Cleared:**
  - on disconnect;
  - when the metric is hidden;
  - when the feature is disabled.

## 8. Compatibility

- **Sodium** (test-only, Q-AT4-2): Sodium adds FPS percentiles through its
  own extension of vanilla's displayer. Enhanced Debug keeps that object
  intact (§4.1), and the Fast acceptance runs pass with Sodium and Entity
  Culling on 26.3 and 26.4. Lines Sodium adds through its extension keep
  their vanilla color.
- **Other debug mods:** mods that add F3 entries through vanilla's
  registry keep working and can be colored. Mods that replace the overlay
  or its text drawing may bypass the colors. No blanket incompatibility is
  declared; an observed conflict is recorded once it has been verified.
- **Preserved:**
  - Target Info, Food HUD (its F3 line is a metric since ED2.1),
    Enhanced Statistics, debug charts and shortcuts;
  - Unified Settings, configuration portability, enable/disable;
  - language and resource reload.
- **No protocol or server change.**

## 9. Validation

### 9.1 Automated

- Unit tests:
  - `RgbTest`;
  - `DebugTintTest`;
  - `MetricModeAndRegistryTest`;
  - `EnhancedDebugUnitTest`: palette ids and categories, map validation,
    the descriptor, metric defaults, group order, no cap.
- Real-game scenario **ED-DEBUG**: `EnhancedDebugGameTest`, run first and
  then after a real restart (`enhanceddebugrestart`), Fabric 26.3 and 26.4,
  baseline and optimized. It records the color each F3 text is drawn
  with, through `DebugTint.record`, which is test-only and off by default.
  It covers:
  - vanilla colors while off;
  - the palette;
  - a third-party entry, before and after it is colored;
  - live custom colors;
  - the swatches: their presence, the renderer rows without swatches, and
    layout at GUI scales 1–4;
  - the picker: live preview, Done, Cancel, Reset, restore defaults with
    confirmation, and the search kept;
  - an unchanged `debug-profile.json`;
  - the metric section: Always, Overlay and Off in the settings panel and in
    the overlay;
  - the metric's color, and its independence from Enhanced Statistics;
  - counts: none, 1, 24, 30, mixed, named, neighbours, vertical, movement,
    removal, rapid switching;
  - Target Info beside the label;
  - reduced debug info;
  - `pt_br`;
  - disabling: the controls and colors are removed and the saved colors
    are kept;
  - persistence after the restart.
- Regressions: AT2-STATS, AT2-TARGET, AT2-FOOD and AT1-SETTINGS.

### 9.2 Acceptance criteria

- ED1-AC-1: off draws vanilla colors and no swatches.
- ED1-AC-2: the default palette per §5.3.
- ED1-AC-3: a custom color applies at once and persists across a restart.
- ED1-AC-4: Reset and Restore palette defaults.
- ED1-AC-5: modes, profiles and shortcuts are unchanged.
- ED1-AC-6: layout at GUI scales 1–4.
- ED1-AC-7: unknown entries keep their look until colored.
- ED1-AC-8: `en_us` and `pt_br`.
- ED1-AC-9: colors are kept while the feature is disabled.
- ED2-AC-1: Off, Overlay and Always behave as in vanilla.
- ED2-AC-2: the metric color.
- ED2-AC-3: persistence.
- ED2-AC-4: independence from Enhanced Statistics.
- ED2-AC-5: no duplicate drawing.
- ED2-AC-6: counts of none, 1, 24 and more.
- ED2-AC-7: mixed blocks.
- ED2-AC-8: named and unnamed mobs are one group.
- ED2-AC-9: neighbouring and vertical blocks.
- ED2-AC-10: movement, removal and rapid switching.
- ED2-AC-11: reduced debug info and HUD hiding.
- ED2-AC-12: Target Info coexistence.

Multiplayer: the PO verified real Paper multiplayer (§9.4). Fabric and
vanilla dedicated servers stay in manual QA (ED-10). The counting code has
no singleplayer-specific path.

ED2.1 adds:
- ED21-AC-1: the Food HUD line is drawn exactly once.
- ED21-AC-2: no `qol_unified:food_hud` row on the F3 + F6 screen.
- ED21-AC-3: both metrics appear in the Unified debug metrics section.
- ED21-AC-4: both default to Overlay in a fresh configuration.
- ED21-AC-5: explicit preferences are migrated per §6.6.
- ED21-AC-6: Off, Overlay and Always work per metric, independently.
- ED21-AC-7: each metric's color applies and persists.
- ED21-AC-8: Settings search finds both metrics.
- ED21-AC-9: Food HUD, Enhanced Debug and Enhanced Statistics lifecycles.
- ED21-AC-10: `en_us` and `pt_br`.

### 9.3 Evidence (2026-12-21)

Validation plan `ed02b` (AT4.2) ran on the dirty tree over `afe0898`,
before the commits. Evidence is local, under `build/acceptance/` and
`build/validation/ed02b/`. The plan passed its 4 tasks, and the Fast runs
passed all 18 scenarios.

- **Unit tests:**
  - client/fabric: 778 on 26.3 and 770 on 26.4;
  - client/common: 76;
  - libs/core: 16;
  - acceptance tools: 109.
  
  All pass.
- **Fast 26.3** `run-7khzs1_4`: ED-DEBUG, AT2-STATS and AT1-SETTINGS,
  each baseline and optimized; AT2-TARGET, AT2-FOOD and AT2-SETTINGS
  optimized. 9/9 PASS.
- **Fast 26.4** `run-142wnco0`: the same 9 scenarios, 9/9 PASS.
- **Distribution:** built fresh by each run, and verifyDist passed.
  verifyDist's negative tests pass (62 scenarios). SHA-256:

  | JAR | SHA-256 |
  | --- | --- |
  | `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `e4a76584316ab882cdee0e18ca3b5577af5f2202ea2633c4c048abffc320323a` |
  | `unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `f10941f5f51a08c455585e955fd366013e9d8268ca1aeade6e595c9716452879` |
  | `unified-server-26.3.0-alpha.1-SNAPSHOT.jar` | `964dfd106bf5fda648991a01941c32b25565ff46c34c21e90dbedf0eda4edca3` (unchanged by ED) |
  | `unified-server-26.4.0-alpha.1-SNAPSHOT.jar` | `a6833a01aca95236dd7cfa9e4d840738f10af86ead982644f30b2c67d67ee5a6` (unchanged by ED) |

- **Framebuffer evidence**, in each ED-DEBUG `screenshots/` folder:
  - `01-f3-vanilla`: feature off;
  - `02-f3-palette`;
  - `03-f3-custom`;
  - `04-f3f6-swatches`, and `04b` at scales 1 and 4;
  - `05-picker`: live preview;
  - `07-restore-confirm`;
  - `10-metric-section-always`;
  - `20-one-piglin`, `21-piglin-24`, `22-mixed`, `23-neighbours`: the live
    count;
  - `24-with-target-info`;
  - `25-reduced-debug-info`;
  - `26`–`28`: `pt_br`;
  - `30-after-restart`.
- **Before the fix:** a first plan (`ed02`) found the Sodium crash on 26.4
  (§4.1). Its 26.4 results predate the fix and are superseded. One of its
  scenarios was also disturbed by a concurrent Gradle build, so that run is
  invalid evidence, not a product failure.

### 9.4 Manual QA (PO, 2026-12-22)

The PO validated Enhanced Debug by hand: **21 PASS, 0 FAIL**. That
included counting real mobs in a Piglin farm on the PO's own Paper server.
The checks are recorded in the
[manual QA backlog](../../qa/pending-manual-tests.md#enhanced-debug-ed0ed2).

| Area | Checks (all PASS) |
| --- | --- |
| F3 customization | default palette readability; F3 + F6 color selectors; preset and hexadecimal colors; individual and complete palette restoration; Off, Overlay and Always; GUI scales; persistence after a restart; vanilla behavior with Enhanced Debug off |
| Mob counting | metric configuration in Enhanced Statistics; a real farm; mixed mob types; live updates; neighbouring blocks excluded; Target Info coexistence; the three visibility modes; F1 |
| Compatibility | real Paper multiplayer; `en_us` and `pt_br`; Food HUD debug information; Sodium; other HUDs |

Not covered by that report, and still pending: Fabric and vanilla
dedicated servers, reduced debug info by hand, and third-party debug-entry
registration by hand. The automated scenarios cover the last two (§9.1).
The PO tested the Food HUD line before ED2.1 moved it into the registry;
ED2.1's own manual checks are ED-16 to ED-18.

### 9.5 ED2.1 validation

- Unit tests: `DebugMetricMigrationTest` (every row of §6.6, invalid
  shapes, the debug-profile reader) and `DebugMetricMigrationLoadTest`
  (the real load path: backup, schema 2, `debug-profile.json` unchanged,
  no second migration, fresh defaults). Also the updated
  `EnhancedDebugUnitTest` and `FoodHudFeatureTest`.
- ED-DEBUG adds:
  - both metrics at Overlay by default;
  - Settings search for both metric names, landing on Enhanced Statistics;
  - the food line drawn once, in its default and a custom color;
  - Always and Off per metric, independently;
  - the line hidden while the Food HUD is off;
  - no F3 + F6 entry.
- AT2-FOOD (FH-AC-8): no vanilla entry, Overlay by default, one line with
  the sent values, and none while the Food HUD is off.
- Regressions: AT2-STATS, AT2-TARGET, AT1-SETTINGS, AT2-SETTINGS (Fast,
  `--feature enhanced_debug --feature settings`), Fabric 26.3 and 26.4.
- Results: see §9.6.

### 9.6 ED2.1 evidence (2026-12-22)

Validation plan `ed21` (AT4.2), on implementation commit `7318ce3`:
2/2 tasks passed, 18/18 scenarios PASS, 12 min 18 s. Evidence is local,
under `build/acceptance/` and `build/validation/ed21/`.

- **Unit tests:** client/fabric 787 on 26.3 and 781 on 26.4; acceptance
  tools 109; website 3. All pass.
- **Fast 26.3** `run-1aiemo7z` (clean tree): ED-DEBUG, AT2-STATS and
  AT1-SETTINGS, each baseline and optimized; AT2-TARGET, AT2-FOOD and
  AT2-SETTINGS optimized. 9/9 PASS.
- **Fast 26.4** `run-m06ggcuh`: the same 9 scenarios, 9/9 PASS. The runner
  marked its tree dirty because this documentation, a `cases.json` path
  entry and the website text were being edited during the run. None of
  them is in the client JAR.
- **Distribution:** built fresh by each run; verifyDist passed.

  | JAR | SHA-256 |
  | --- | --- |
  | `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `b8bd8e0d477a554b79a9dd5e0ae2abaf837b57ccf3e0d4439d181a90db921c18` |
  | `unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `c342ae82c40a3a448bddb536be4afe02e2a86502bd0388148f327b787fe23dc9` |
  | `unified-server-26.3.0-alpha.1-SNAPSHOT.jar` | `964dfd106bf5fda648991a01941c32b25565ff46c34c21e90dbedf0eda4edca3` (unchanged) |
  | `unified-server-26.4.0-alpha.1-SNAPSHOT.jar` | `a6833a01aca95236dd7cfa9e4d840738f10af86ead982644f30b2c67d67ee5a6` (unchanged) |

- **Framebuffer evidence** (ED-DEBUG `screenshots/`):
  - `09b-search-food-metric`: Settings search lists the metric under
    Enhanced Statistics;
  - `15b-food-metric-always`: the food line, once, in its custom color
    with the overlay closed. On 26.4 it is under its group title; on 26.3
    there is no title (§12).

  AT2-FOOD `09-f3`: the line with the overlay, by default.
- **Not run:** no complete Shulker Access matrix and no release
  qualification (out of scope). The migration of a real pre-ED2.1
  configuration is covered by unit tests and manual case ED-17, not by a
  game test.

## 10. Limitations

- Multiplayer counts cover only tracked entities (§7.6).
- The block rule uses feet positions. A mob visibly spanning two blocks
  counts in one.
- In 26.3 a metric group has no title or accent: the first line names it
  (§12).
- Overlay replacements by other mods may ignore colors (§8).
- Every metric, the Food HUD line included, needs Enhanced Debug on. With
  Enhanced Debug off the Food HUD shows no F3 line (formerly it could, as a
  vanilla entry).
- Migration limits in §6.6.

## 11. Decisions [Approved 2026-12-22, PO]

The PO approved all seven decisions proposed on 2026-12-21:

1. Enhanced Debug is enabled by default. The entity-count metric was
   approved as Off by default, then **superseded the same day by ED2.1:
   Overlay by default** (§6.6).
2. The current default palette (§5.3) and its vanilla-color exceptions.
3. Feet-position block membership (§7.2) and the definition of a mob as a
   living non-player `Mob` (§7.3).
4. The contextual screen-space group label (§7.4, §7.5).
5. The current Unified metric settings layout (§6.3) and its restoration
   behavior.
6. Color swatches integrated into F3 + F6 while Enhanced Debug is enabled
   (§4.5, §5.1).
7. Enhanced Debug is in the REL1 candidate scope, subject to the
   consolidated manual QA and the existing release gates
   ([release plan](../../development/release-plan.md#2-first-release-scope)).

ED2.1 adds:

8. Every Unified-owned debug metric goes through the shared registry and
   the Unified debug metrics section (§6.1).
9. The Food HUD's F3 line is a metric, Overlay by default (§6.5).
10. The entity count defaults to Overlay (§6.6).
11. Both metrics are in Unified Settings search (§6.3).

**Preserved infrastructure.** The `HudOccupancy` registry
(`unified.qol.core.gui.HudOccupancy`) stays as reusable infrastructure for
future HUD customization. It is not removed as unused.

## 12. Remaining items

| Item | Status |
| --- | --- |
| Unified metric settings in Settings search | Done in ED2.1 (§6.3) |
| Missing metric group title on 26.3 | Open; 26.3 groups have no title API ([BL-ED1](../../development/technical-backlog.md#a13-enhanced-debug-remaining-items)) |
| Multiplayer manual qualification | Real Paper multiplayer passed (§9.4); Fabric and vanilla dedicated servers pending (ED-10) |
| Existing server CI timeout | Resolved 2026-12-22 ([BL-SC9](../../development/technical-backlog.md#a13-enhanced-debug-remaining-items)) |
| Consolidated manual QA | Pending before release; no case is marked passed without the PO's report |
