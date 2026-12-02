# Unified GUI themes V1

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).
Written 2026-12-02 under the PO's brief "MG4 GUI Theming & Modular Screen
Architecture Discovery". Backlog: [BL-TH1 to BL-TH11, BL-CP1](../../development/technical-backlog.md#a5-gui-themes).
Research: [GUI themes discovery](../../discovery/unified-gui-themes.md).
Builds on [modular-inventory-gui-v1](modular-inventory-gui-v1.md) (layout
MG1 to MG3 done) and replaces its §6 theme model where they differ.

**Nothing in this spec is implemented.** Each section is labeled:

- **[Approved]:** product requirements the PO stated (with date).
- **[Proposed]:** architecture awaiting approval; not to be implemented
  until approved.
- **Verified:** technical facts checked in Minecraft 26.3 bytecode, assets
  or Fabric API (details and method in the discovery).
- **[Open]:** questions for the PO (§15).

## Contents

1. [Product requirements](#1-product-requirements-approved)
2. [Verified technical findings](#2-verified-technical-findings)
3. [Theme identities](#3-theme-identities-proposed)
4. [Theme Engine](#4-theme-engine-proposed)
5. [Screen-family adapters](#5-screen-family-adapters-proposed)
6. [Glass rendering and fallbacks](#6-glass-rendering-and-fallbacks-proposed)
7. [Layout integration](#7-layout-integration-proposed)
8. [Resource-pack and mod precedence](#8-resource-pack-and-mod-precedence-proposed)
9. [Configuration](#9-configuration-proposed)
10. [Accessibility](#10-accessibility-proposed)
11. [Performance budget](#11-performance-budget-proposed)
12. [Acceptance criteria](#12-acceptance-criteria-proposed)
13. [Test plan](#13-test-plan-proposed)
14. [Implementation roadmap](#14-implementation-roadmap-proposed)
15. [Open Product Owner questions](#15-open-product-owner-questions)
16. [Out of scope](#16-out-of-scope)

## 1. Product requirements [Approved]

From 2026-12-01 ([backlog §A5](../../development/technical-backlog.md#a5-gui-themes)):

- PR-1 Themes **Vanilla** (default), **Dark** and a third theme, now named
  **Glass** (renamed from "Transparent" on 2026-12-02).
- PR-2 Shared semantic style tokens; consistent Unified GUI contributions;
  accessible contrast; `en_us` and `pt_br` labels; no gameplay change; no
  world data; safe fallback to Vanilla; correct at every GUI scale and
  resolution.

From 2026-12-02 (this brief):

- PR-3 A complete, modular theming system for Minecraft's inventory-related
  interfaces: player inventory, chests (single, double, trapped, copper),
  Shulker Boxes, barrels, Ender Chests, hoppers, dispensers and droppers,
  furnaces, Blast Furnaces, smokers, Brewing Stands, Crafting, Smithing and
  Cartography Tables, anvils, grindstones, stonecutters, Enchanting Tables,
  looms, and other vanilla screens with custom backgrounds. Broad
  architectural coverage; not necessarily every screen in V1; incremental
  milestones.
- PR-4 **Vanilla** preserves Minecraft's appearance and is the
  compatibility fallback; Unified additions blend with it.
- PR-5 **Dark** is a cohesive dark theme (dark neutrals, clearly separated
  slots, high-contrast text, subtle borders, consistent progress bars,
  readable tooltips, consistent Unified widgets), not uniformly black.
- PR-6 **Glass** is an original, Minecraft-compatible glassmorphism
  material inspired by Liquid Glass and frosted glass: translucent,
  frosted, blurred when feasible, soft highlights, luminous edges, layered
  depth, soft shadows, coherent across slots, buttons, tabs and panels,
  readable over bright and dark worlds. It must not just remove the
  background, and never copies Apple's artwork or implementation.
- PR-7 A small, extensible Theme Engine that separates theme identity,
  semantic tokens, screen-specific rendering, layout geometry and feature
  behavior. Themes never affect inventory transactions.
- PR-8 Screen-family adapters: no giant Mixin for every container; vanilla
  screen instances are not replaced unless necessary; vanilla input, slots,
  synchronization, accessibility and tooltips preserved.
- PR-9 The MG1–MG3 layout stays: Tabs, then Search, then the vanilla
  container. Coordinator = geometry; Theme Engine = appearance; adapters =
  screen-specific visuals; features = behavior and input.
- PR-10 With themes off, vanilla and resource-pack appearance are
  preserved. A predictable precedence policy; compatibility and opt-out
  over forcing Unified graphics onto other mods' screens; no universal
  compatibility claim; KI-IS1 stays open until verified.
- PR-11 A performance budget per theme kind; no invented results; no
  avoidable allocations or shader compilation in ordinary GUI rendering.
- PR-12 Accessibility: text contrast, item icon visibility, slot
  boundaries, focus, selected tabs, tooltips, color blindness, reduced
  transparency, reduced motion, UI scale, narration. Glass has a safe
  high-contrast fallback.
- PR-13 Configuration in Unified's existing JSON persistence: `vanilla`,
  `dark`, `glass`; default `vanilla`; no redundant storage; portable.
- PR-14 No native code or custom renderer for visual styling.

## 2. Verified technical findings

Summary; evidence in the [discovery §2](../../discovery/unified-gui-themes.md#2-minecraft-263-gui-rendering-findings).

- V-1 Every container screen draws its whole panel, **slot frames
  included**, as one texture `blit` in `extractBackground`; dynamic parts
  (progress, flames, bubbles) are GUI-atlas sprites drawn in the same
  method.
- V-2 The background is its own GUI stratum; Fabric's
  `ScreenEvents.afterBackground` runs right after it.
- V-3 Container screens are "in-game UI": vanilla dims the world with a
  `0xC0101010`–`0xD0101010` gradient and **never blurs** behind them.
- V-4 Vanilla blur (`blurBeforeThisStratum`) is **whole-screen only**,
  allowed **once per frame** (a second call throws), six full-screen box
  blur passes, radius from the player's Menu Background Blur option
  (default 5, 0 = off).
- V-5 `GuiGraphicsExtractor` can blit any GPU texture view; GUI pipelines
  blend translucently; tooltips accept a style identifier.
- V-6 Label colors are hard-coded (`0xFF404040`); no resource controls them.
- V-7 Resource packs replace GUI textures by identifier;
  `Resource.sourcePackId()` tells which pack won. Vanilla High Contrast is a
  built-in resource pack.
- V-8 No vanilla reduced-motion or reduced-transparency option exists.
- V-9 All GPU work goes through the backend-neutral `renderpearl` API
  (OpenGL and Vulkan).

## 3. Theme identities [Proposed]

| Theme | Panel | Slots | Text | Backdrop | Unified widgets |
| --- | --- | --- | --- | --- | --- |
| `vanilla` | Vanilla textures, untouched | Vanilla | Vanilla colors | Vanilla dim | Vanilla greys (today's look) |
| `dark` | Original dark-neutral art (charcoal, not black), subtle 1 px borders | Mid-grey wells with a darker frame, clearly separated | Light (≥ 4.5:1) | Vanilla dim | Dark tokens |
| `glass` | Original translucent frosted art: tinted body, light top and left edges, soft outer shadow | Near-opaque wells so items read on any world | Light, on a tinted layer | Vanilla dim, plus blur when enabled (§6) | Glass tokens and materials |

Original art only. Theme assets keep vanilla's UV layout so vanilla's own
drawing code places them.

## 4. Theme Engine [Proposed]

### 4.1 Layers

| Layer | Owner | Content |
| --- | --- | --- |
| Theme identity | Settings library (Q-TH1) | Ids, localized names, fallback to `vanilla` |
| Tokens and materials | Settings library, Minecraft-free | Fixed maps per theme |
| Screen-family adapters | QoL | Asset substitution, label color, backdrop (§5) |
| Layout | QoL Core (MG1–MG3) | Rows and rectangles; theme-agnostic |
| Features | QoL features | Behavior; read tokens for their own widgets |

### 4.2 Tokens

Extends [modular-inventory-gui-v1 §6](modular-inventory-gui-v1.md#6-theme-model-proposed):

- Surfaces: `surface.background`, `surface.raised`, `surface.border`,
  `surface.shadow`, `surface.highlight`.
- Text: `text.primary`, `text.secondary`, `text.disabled`, `text.label`
  (container titles), `text.shadow` (on or off).
- Accent and state: `accent.selected`, `accent.hover`, `accent.match`,
  `state.disabled`, `focus.ring`.
- Slots: `slot.well`, `slot.frame`, `slot.highlight`.
- Progress: `progress.fill`, `progress.track`.
- `overlay.opacity`.

A theme is a fixed map token → ARGB. No inheritance, selectors or styling
language. Unknown theme or missing token → the Vanilla value.

### 4.3 Materials

A material is a small record the drawing code interprets: `panel`,
`raised` (tabs, buttons), `slot_well`, `field` (search), `tooltip`,
`backdrop`. Each has fill colors, edge colors (light and dark edge),
shadow, and for `backdrop` one of `none`, `dim`, `blur`. Vanilla and Dark
use `dim`; Glass uses `blur` when allowed (§6), else `dim`.

### 4.4 Assets

Themed textures and sprites live in Unified's namespace by convention,
`<namespace>:textures/gui/theme/<theme>/<vanilla path>`, so the adapter
derives a themed identifier from the vanilla one. A missing themed file means
the vanilla asset is used for that asset only.

### 4.5 Live switching

Components read the current theme at draw time. A change applies on the
next frame: no resource reload, no screen re-init, no relayout.

## 5. Screen-family adapters [Proposed]

### 5.1 Contract

- One adapter per family (§5.3), registered once at client start; no
  shared mega-Mixin.
- Claims **exact vanilla classes** (`getClass() ==`), never subclasses
  from other mods.
- Substitutes only the **identifier argument** of the family's background
  `blit` and decoration `blitSprite` calls (Mixin `WrapOperation`), and the
  label color. It never adds, removes or reorders vanilla calls, never moves
  geometry, never touches slots, menus, items, packets or input.
- Draws its material backdrop (§6) through the background stratum.
- Fails safe: any exception disables that adapter for the session, logged
  once with the feature id; the screen renders vanilla.
- Can be disabled per family.

### 5.2 Shared components

Slot highlight sprites, tooltip style, vanilla buttons and scrollers inside
claimed screens, and the recipe book are handled once, not per family. The
recipe book is themed only when its host family is (TH5).

### 5.3 Support matrix

| Family | Screens | V1 milestone | Notes |
| --- | --- | --- | --- |
| F1 Storage | Chests (single, double, trapped, copper), barrel, Ender Chest, Shulker Box, hopper, dispenser, dropper | **TH3** (Dark), **TH4** (Glass) | Where Tabs and Search live; no dynamic decorations |
| F2 Player inventory | Inventory | TH5 | Player model, recipe book, effects |
| F3 Furnaces | Furnace, Blast Furnace, Smoker | TH6 | Progress sprites; recipe book |
| F4 Crafting | Crafting Table, Crafter | TH6 | Crafter slot toggles |
| F5 Item combiners | Anvil, Smithing Table | TH7 | Rename field, error icon |
| F6 Simple workstations | Grindstone, Stonecutter, Loom, Cartography Table | TH7 | Lists, scrollers, previews |
| F7 Brewing | Brewing Stand | TH7 | Bubbles and fuel sprites |
| F8 Enchanting | Enchanting Table | TH7 | Animated book; glyph text |
| F9 Special | Beacon, Merchant, mounts, Creative inventory | After V1, per screen | Creative inventory is the highest-risk screen |

## 6. Glass rendering and fallbacks [Proposed]

| Level | What | When |
| --- | --- | --- |
| G0 Solid | Glass shapes, opaque | Reduced transparency on, or vanilla High Contrast on |
| G1 Translucent | Translucent themed art + vanilla dim | Glass default when blur is off (Menu Background Blur = 0) |
| G2 Whole-screen blur | G1 + vanilla blur (`blurBeforeThisStratum`) under the panel stratum | Menu Background Blur > 0 and no other blur requested this frame (Q-TH5) |
| G3 Selective blur | Blur only behind panels, from a downsampled copy | Only after spike E-TH3 and PO approval |
| G4 Advanced | Refraction, edge distortion, transitions | Research (BL-TH11) |

- Never call vanilla blur when it was already requested this frame;
  degrade to G1 instead.
- Text always sits on a tinted layer, never directly on the blurred world.
- Blur strength is vanilla's option; no second blur slider in V1.

## 7. Layout integration [Proposed]

- Themes never change row sizes; the coordinator is unaware of themes.
- Tabs and Search read tokens and materials for their faces, fields and
  page buttons (TH1, TH2).
- Family adapters may draw decoration around the coordinator's allocated
  rows (read-only geometry), never claim space.
- Future contributions (filter rows, toolbars, contextual actions,
  information panels) declare rows to the coordinator and draw with
  materials; nothing in the Theme Engine is specific to Tabs or Search.

## 8. Resource-pack and mod precedence [Proposed]

1. Theme `vanilla`: Unified changes no vanilla asset.
2. For each asset an adapter would substitute: if the winning resource is
   not from the vanilla pack, **the pack wins** and the vanilla identifier is
   kept. Decided on resource reload and cached. Vanilla High Contrast counts
   as a pack. (Q-TH4.)
3. Resource packs may restyle Unified's own themed assets.
4. Other mods' screens (subclasses, replacements) are never themed by
   default.
5. Overlays drawn by other mods (recipe viewers, Inventory Profiles Next)
   stay as they are; no promise of visual consistency with them.
6. KI-IS1 stays Open.

## 9. Configuration [Proposed]

| Preference | File | Key | Values | Default | V1? |
| --- | --- | --- | --- | --- | --- |
| Theme | `unified_settings/config.json` (Q-TH1) | `gui_theme` | `"vanilla"`, `"dark"`, `"glass"` | absent → `vanilla` | Yes |
| Reduce transparency | same | `gui_reduce_transparency` | boolean | absent → `false` | Yes (Q-TH9) |
| Per-family off switch | `qol_unified/config.json` | `ui.theme.families.<family>.enabled` | boolean | absent → `true` | Only if Q-TH6 asks for it |
| Opacity, tint, blur strength, reduced motion | — | — | — | — | Later |

- Stable ids only; explicit choices only; unknown fields kept; atomic save;
  additive keys, no `schemaVersion` change; portable between Windows 11 and
  Linux; no pixels or machine data
  ([portability contract](../../architecture/unified-config-portability.md#3-shared-contract-for-module-configuration-proposed)).
- No separate theme file.

## 10. Accessibility [Proposed]

- A-1 Text ≥ 4.5:1 against the material behind it in every theme,
  checked against the worst backdrop (white and black) for Glass.
- A-2 Slot frames, focus ring, selected tab, progress indicators ≥ 3:1
  against neighbors.
- A-3 Slot wells mid-luminance in every theme, so item icons stay visible.
- A-4 Focus and selection by outline or shape, never color only; no
  information by hue alone.
- A-5 Reduced transparency (Unified) and High Contrast (vanilla) → Glass G0.
- A-6 Menu Background Blur 0 → no blur.
- A-7 No animation in V1. Any later animation has an off switch and never
  delays input.
- A-8 Correct at GUI scales 1–6 and 320×240 scaled; art on the GUI pixel
  grid.
- A-9 Tooltips readable in every theme (themed tooltip style).
- A-10 Narration and keyboard navigation unchanged.

## 11. Performance budget [Proposed]

Targets, not results (no theme code exists).

| Kind | Budget |
| --- | --- |
| Static themed textures | GUI frame time within noise of vanilla; same draw count; 0 allocations per frame |
| Translucent panels | ≤ 0.1 ms GPU at 2560×1440 on the reference machine |
| Whole-screen blur | ≤ vanilla pause-menu blur at the same radius |
| Selective blur | ≤ whole-screen blur; ≤ 2 MB extra GPU memory at 1440p |
| Theme switch | ≤ 1 frame; no resource reload |
| Shader compilation | Never on the first inventory open (precompile on resource load) |
| Resource reload | Unified assets add ≤ 5 % to reload time |

Measured with GPU timestamps and Tracy in a development game test, on
OpenGL and Vulkan, on the reference machine and the PO's lower-end hardware.

## 12. Acceptance criteria [Proposed]

- AC-T1 `vanilla`: screenshots identical to Unified disabled, with and
  without a GUI resource pack.
- AC-T2 Theme switch applies on the next frame without reload; unknown
  value → `vanilla`.
- AC-T3 Every claimed family: slots, labels, progress and tooltips in place;
  clicks, Shift-click, drag, Mouse Tweaks and Search behave exactly as in
  `vanilla` (item totals and client/server menus equal).
- AC-T4 A resource pack overriding a family's texture → that family shows
  the pack.
- AC-T5 A subclass of a claimed vanilla screen is not themed.
- AC-T6 Glass never calls vanilla blur twice in a frame; with blur 0 there
  is no blur; reduced transparency or High Contrast → solid.
- AC-T7 Contrast targets of §10 met by unit test on tokens.
- AC-T8 Budgets of §11 met or reported.
- AC-T9 Adapter failure → vanilla rendering and one log line with the
  feature id.

## 13. Test plan [Proposed]

- **Unit (Minecraft-free):** token completeness per theme; contrast
  ratios; id parsing and fallback; themed identifier derivation; precedence
  decision table.
- **Game tests (focused, per milestone):** screenshots per family and theme
  at 1920×1080 scale 2 and 427×240; inventory interaction regression
  (existing Tabs and Search tests); resource-pack precedence with a test
  pack; blur guard.
- **Manual QA** (added to the [QA backlog](../../qa/pending-manual-tests.md)
  when the first milestone is implemented): Windows 11 and CachyOS, OpenGL
  and Vulkan, scales 2–4, bright and dark worlds, popular GUI resource
  packs, JEI or REI, Inventory Profiles Next (KI-IS1).

## 14. Implementation roadmap [Proposed]

Each milestone is a separate task with its own approval.

| Milestone | Content | Exit |
| --- | --- | --- |
| TH0 | This spec approved; §15 answered | PO approval |
| TH1 | Theme Engine core: identity, tokens, materials, `gui_theme`; Vanilla maps; Tabs and Search read tokens. Pixel-identical in `vanilla` | Unit tests; AC-T1 for Unified widgets |
| TH2 | Dark and Glass (G0, G1) for Unified-owned widgets only (old MG4) | Screenshots; AC-T2, AC-T7 |
| TH3 | Adapter framework, precedence rules, family F1 in Dark | AC-T1, T3, T4, T5, T9 for F1 |
| TH4 | F1 in Glass with G2 blur guard; reduce transparency | AC-T6; blur cost measured |
| TH5 | F2 player inventory; shared slot highlight, tooltip style, recipe book | F2 screenshots; recipe-book regression |
| TH6 | F3 furnaces, F4 crafting | Progress sprites in every theme |
| TH7 | F5 to F8 | Per-family screenshots |
| TH8 | Spike E-TH3 selective blur on OpenGL and Vulkan → PO decision | Measurements, not shipped |
| Later | F9 screens one by one; BL-TH11 research | Separate approval |

TH1 and TH2 together replace milestone MG4 of
[modular-inventory-gui-v1 §14](modular-inventory-gui-v1.md#14-implementation-milestones-proposed).

## 15. Open Product Owner questions

| ID | Status | Question |
| --- | --- | --- |
| Q-TH1 | [Open] | Theme preference, tokens and materials owned by the Settings library (recommended) or by QoL? |
| Q-TH2 | [Open] | Glass opacity: fixed per theme in V1 (recommended) or a player slider? |
| Q-TH3 | [Open] | Does the theme also apply to the Unified Settings workspace? |
| Q-TH4 | [Open] | Precedence: resource packs win over themes per asset (recommended), themes win, or a player option? |
| Q-TH5 | [Open] | Glass blur in V1: vanilla whole-screen blur following Menu Background Blur (recommended), no blur until selective blur is proven, or selective only? |
| Q-TH6 | [Open] | One theme choice covering every supported screen (recommended), or a separate switch for vanilla screens and per-family switches? |
| Q-TH7 | [Open] | Family order after F1: player inventory, then furnaces and crafting (recommended)? |
| Q-TH8 | [Open] | Who produces the original themed textures (about 20 screens × 2 themes): the PO or an artist, or agents generating them from simple shapes? |
| Q-TH9 | [Open] | Ship `gui_reduce_transparency` in V1 (recommended), or rely on vanilla High Contrast only? |
| Q-TH10 | [Open] | Are Dark and Glass full-screen themes experimental features behind the experimental gate at first (recommended)? |
| Q-TH11 | [Open] | Do themes also restyle Unified HUD overlays (Target Info, Food HUD)? |

## 16. Out of scope

Production code; new dependencies; native code or a custom renderer;
copying Apple or other mods' assets; themes for non-container screens
(books, signs, command blocks, menus); other mods' screens; per-player
custom themes or theme files; animation; server-side behavior.
