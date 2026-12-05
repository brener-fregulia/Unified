# Discovery: Unified GUI themes and full vanilla screen theming

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Written 2026-12-02 under the PO's brief "MG4 GUI Theming & Modular Screen
Architecture Discovery" (backlog [BL-TH1 to BL-TH11](../development/technical-backlog.md#a5-gui-themes)).
Documentation and research only: **no production GUI code changes**.

Evidence labels, as in the [modular GUI discovery](modular-inventory-gui.md):

- **Verified:** read in the Minecraft 26.3 client bytecode (the merged
  `minecraft-merged-…-26.3.jar` in the Loom cache, `javap -p -c`), in its
  bundled assets, in the Fabric API 0.166.2+26.3 jars, or in this repository.
- **Inferred:** follows from verified facts or public documentation; not
  checked in game.
- **Unverified:** not checked; needs a test or the PO's environment.

Specification: [unified-gui-themes-v1](../qol/specifications/unified-gui-themes-v1.md).

**Status (2026-12-05):** no theme is implemented; TH0 (spec approval and
answers to Q-TH1 to Q-TH11) has not happened. The approved scope is complete
vanilla screens (inventories, containers, furnaces, workstations and other
block screens), not only Unified-owned widgets.
Separate rendering research (depth, motion vectors, jitter):
[minecraft-rendering-temporal-data](minecraft-rendering-temporal-data.md).

## Contents

1. [Starting point](#1-starting-point)
2. [Minecraft 26.3 GUI rendering findings](#2-minecraft-263-gui-rendering-findings)
3. [Screen families](#3-screen-families)
4. [Full-screen theming options](#4-full-screen-theming-options)
5. [One mechanism for Vanilla, Dark and Glass?](#5-one-mechanism-for-vanilla-dark-and-glass)
6. [Glass rendering approaches](#6-glass-rendering-approaches)
7. [Theme Engine shape](#7-theme-engine-shape)
8. [Layout integration](#8-layout-integration)
9. [Compatibility and precedence](#9-compatibility-and-precedence)
10. [Performance](#10-performance)
11. [Accessibility](#11-accessibility)
12. [Configuration](#12-configuration)
13. [Risks](#13-risks)
14. [Experiments](#14-experiments)
15. [Recommendation](#15-recommendation)

## 1. Starting point

- HEAD `d089586` (MG3 done). The layout coordinator owns geometry above the
  container ([modular-inventory-gui-v1 §18](../qol/specifications/modular-inventory-gui-v1.md#18-mg3-implementation-record-shared-snapshot-and-inventory-tabs-2026-12-02)).
- No theme or token layer exists. Unified widgets draw with ARGB literals
  (121 literals in 20 QoL and Settings files, counted 2026-12-01).
- The earlier theme model ([modular-inventory-gui-v1 §6](../qol/specifications/modular-inventory-gui-v1.md#6-theme-model-proposed))
  covers only Unified-owned components (BL-TH1). The full vanilla reskin was
  "separate, not MVP" (BL-TH2). This brief makes full vanilla theming a
  requirement and renames the third theme from **Transparent** to **Glass**.

## 2. Minecraft 26.3 GUI rendering findings

### 2.1 Frame order (Verified, `GameRenderer.render`)

1. Clear the main target's color and depth (depth cleared to `0.0`).
2. `renderLevel` (world, hand, entity outline), then post effects.
3. Clear the main depth again.
4. `GuiRenderer.render()`: the HUD and the open screen, both from one
   `GuiRenderState` built during extraction.

The GUI is extracted first (`extractRenderState` methods fill a
`GuiRenderState` of strata and elements), then drawn in one batch by
`GuiRenderer.draw` into the **main render target**. A screen never draws
directly; it records elements.

### 2.2 Strata and the container screen (Verified)

`Screen.extractRenderStateWithTooltipAndSubtitles`:
`nextStratum()` → `extractBackground` → `nextStratum()` →
`extractRenderState` → deferred elements. So the background is its own
stratum, under everything the screen draws next.

`AbstractContainerScreen.extractRenderState` → `extractContents`:
`Screen.extractRenderState` (widgets), then a pose translated by
`leftPos, topPos`, `extractLabels`, the slot highlight back sprite,
`extractSlots`, the slot highlight front sprite; then the carried item and
the tooltip.

Fabric's `ScreenEvents.afterBackground(screen)` is injected after the
`extractBackground` call in `extractRenderStateWithTooltipAndSubtitles`
(Verified, `fabric-screen-api-v1` `ScreenMixin`): it runs **after** the
container texture is recorded, in the background stratum.

### 2.3 Container backgrounds (Verified)

- `AbstractContainerScreen.isInGameUi()` returns `true`, so
  `Screen.extractBackground` takes the in-game branch:
  `extractTransparentBackground` = a full-screen `fillGradient` from
  `0xC0101010` to `0xD0101010`. **Container screens never blur** the world;
  only menus (title, options) call `extractBlurredBackground`.
- Each screen class then draws its whole panel as **one texture**:
  `blit(RenderPipelines.GUI_TEXTURED, <texture>, leftPos, topPos, …)`.
  Slot frames, arrows, flame outlines and borders are **baked into** that
  texture. `ContainerScreen` blits `generic_54.png` in two parts (rows, then
  the player inventory at v = 126).
- Dynamic parts are **sprites** from the GUI atlas, drawn in the same
  `extractBackground`: for example `AbstractFurnaceScreen` draws
  `litProgressSprite` (13 px tall, cropped by `getLitProgress`) and
  `burnProgressSprite` (24 px wide, cropped by `getBurnProgress`) with
  `blitSprite`.
- 23 background textures in `textures/gui/container/`: anvil, beacon,
  blast_furnace, brewing_stand, cartography_table, crafter, crafting_table,
  dispenser, enchanting_table, furnace, gamemode_switcher, generic_54,
  grindstone, hopper, horse, inventory, loom, nautilus, shulker_box, smithing,
  smoker, stonecutter, villager.
- Sprites in `textures/gui/sprites/container/` grouped by screen (anvil 4,
  beacon 7, blast_furnace 3, brewing_stand 4, bundle 13, cartography_table 6,
  crafter 4, creative_inventory 31, enchanting_table 10, furnace 3,
  grindstone 2, horse 2, inventory 5, loom 7, slot 31, smithing 2, smoker 3,
  stonecutter 6, villager 10) plus `slot_highlight_back` and
  `slot_highlight_front` (animated `.mcmeta`).
- Labels: `AbstractContainerScreen.extractLabels` draws the title and the
  inventory label in the hard-coded color `0xFF404040`; subclasses
  (inventory, anvil, beacon, merchant, creative) override it. **No resource
  controls label colors.**

### 2.4 Drawing API available to themes (Verified, `GuiGraphicsExtractor`)

- `fill`, `fillGradient` (vertical), `outline`, `enableScissor` /
  `disableScissor`, `nextStratum`.
- `blit` from a texture `Identifier` (any namespace, so a mod can ship its
  own), and `blit(GpuTextureView, GpuSampler, …)` from **any GPU texture**,
  including one a mod renders itself.
- `blitSprite` from the GUI atlas, honoring `.mcmeta` scaling
  (`stretch`, `tile`, `nine_slice`).
- Tooltips take an optional style `Identifier` (`setTooltipForNextFrame(…,
  Identifier)`), so tooltip frames are already themable by sprite.
- Pipelines: `GUI`, `GUI_TEXTURED`, `GUI_TEXT` use translucent blending;
  `GUI_TEXTURED_PREMULTIPLIED_ALPHA` and `GUI_INVERT` also exist. Alpha in
  fills and textures therefore works with no new pipeline.

### 2.5 Vanilla blur (Verified)

- `GuiGraphicsExtractor.blurBeforeThisStratum()` →
  `GuiRenderState.blurBeforeThisStratum()`, which throws
  `IllegalStateException("Can only blur once per frame")` on a second call.
- `GuiRenderer.draw` draws every element before that stratum, clears the
  depth, calls `GameRenderer.processBlurEffect()`, then draws the rest.
- `processBlurEffect` runs the post chain `minecraft:blur` on the **whole**
  main target: three iterations of a horizontal and a vertical separable box
  blur (six full-screen passes, through an internal `swap` target).
- `post/box_blur.fsh` samples between texels with bilinear filtering;
  radius = the uniform `Radius` if ≥ 0.5, else the global `MenuBlurRadius`
  (from Options → Accessibility → Menu Background Blur; default 5,
  `GameRenderer.MAX_BLUR_RADIUS` = 10). `extractBlurredBackground` skips the
  blur when the option is 0.
- There is no mask, scissor or region parameter: **vanilla blur is
  whole-screen only**, once per frame.

### 2.6 Render targets and GPU API (Verified)

- The main target is RGBA8 color plus `D32_FLOAT` depth, both created with
  usage `COPY_DST | COPY_SRC | TEXTURE_BINDING | RENDER_ATTACHMENT`.
- `CommandEncoder` offers `copyTextureToTexture` with a source and
  destination rectangle, render passes on any texture view, clears and GPU
  timestamps (`writeTimestamp`, `TimerQuery`).
- Post chains are data (`assets/<ns>/post_effect/*.json`): a mod can ship
  its own chain and shaders and get them from `ShaderManager.getPostChain`.
- Everything above goes through the backend-neutral `renderpearl` API with
  OpenGL and Vulkan backends ([graphics discovery §2](unified-graphics-rust-vulkan.md#2-minecraft-263-rendering-architecture-verified-from-bytecode)).
  Code written against it runs on both (Inferred; each backend must still be
  tested).

### 2.7 Resources (Verified)

- Textures are looked up by `Identifier` through the resource manager, so
  any resource pack above vanilla replaces them. `Resource.sourcePackId()`
  says which pack supplied the winning file.
- Fabric `ResourceLoader.registerBuiltinPack(id, mod, PackActivationType)`
  (`NORMAL`, `DEFAULT_ENABLED`, `ALWAYS_ENABLED`) registers a built-in pack
  a player can enable and order like any pack.
- Vanilla's **High Contrast** accessibility option is itself a built-in
  resource pack (tooltip "High Contrast resource pack is not available.").
  Any GUI texture override interacts with it.

### 2.8 Accessibility options in vanilla (Verified, `Options`)

`highContrast`, `highContrastBlockOutline`, `menuBackgroundBlurriness`,
`textBackgroundOpacity`, `darkMojangStudiosBackground`. **No reduced-motion
or reduced-transparency option exists**; Unified would have to provide one
if needed.

## 3. Screen families

Superclasses and drawing methods read from the bytecode (Verified). "Assets"
are what the theme must restyle.

| Family | Screens | Base class | Assets drawn | Special cases |
| --- | --- | --- | --- | --- |
| F1 Storage | Chest, trapped and copper chests, barrel, Ender Chest, double chest (`ContainerScreen`, 1–6 rows); Shulker Box; hopper; dispenser and dropper | `AbstractContainerScreen` | `generic_54`, `shulker_box`, `hopper`, `dispenser` | None: panel and slots only. Unified Tabs and Search live here. |
| F2 Player inventory | `InventoryScreen` | `AbstractRecipeBookScreen` | `inventory` + 5 sprites | Player model, recipe book (own textures), status effects |
| F3 Furnaces | Furnace, Blast Furnace, Smoker | `AbstractFurnaceScreen` | 3 textures, 3 sprites each (lit, burn progress) | Progress sprites cropped each frame; recipe book |
| F4 Crafting | Crafting Table; Crafter | `AbstractRecipeBookScreen`; `AbstractContainerScreen` | `crafting_table`; `crafter` + 4 sprites | Crafter: disabled slots, redstone indicator |
| F5 Item combiners | Anvil, Smithing Table | `ItemCombinerScreen` | `anvil`, `smithing` + sprites | Anvil rename field; error icon; smithing armor-stand preview |
| F6 Simple workstations | Grindstone, Stonecutter, Loom, Cartography Table | `AbstractContainerScreen` | 4 textures + sprites | Recipe and pattern lists with scrollers; banner and map previews |
| F7 Brewing | Brewing Stand | `AbstractContainerScreen` | `brewing_stand` + 4 sprites | Bubbles, fuel and progress |
| F8 Enchanting | Enchanting Table | `AbstractContainerScreen` | `enchanting_table` + 10 sprites | Animated book model; enchantment glyph text |
| F9 Special | Beacon, Merchant (villager), horse and Nautilus mounts, Creative inventory | various | `beacon`, `villager`, `horse`, `nautilus`; creative tabs (31 sprites) | Custom buttons, trade list, entity preview, creative tabs and search |
| Not containers | Lectern and books, signs, command blocks, structure blocks | `BookViewScreen`, edit screens | — | Out of scope for inventory theming |

Recipe book (`RecipeBookComponent`), bundle tooltips, tooltips and slot
highlights are **shared components** that several families use.

## 4. Full-screen theming options

| | A. Resource pack | B. Runtime texture substitution | C. Theme-aware drawing adapters | D. Hybrid |
| --- | --- | --- | --- | --- |
| How | Unified ships built-in packs (Dark, Glass) overriding `textures/gui/container/*` and sprites | At the `blit` of the panel texture and the `blitSprite` of decorations, swap the `Identifier` for a themed one in Unified's namespace | The adapter cancels the vanilla background and draws panel, slot frames and decorations itself from `Slot` positions and screen state | Themed textures (as B) for static art; drawing (as C) for dynamic materials, blur backdrops and Unified widgets |
| Switch theme | Pack toggle + **full resource reload** (seconds; Inferred) | Next frame | Next frame | Next frame |
| Resource packs | Mixed into the player's pack order; a user pack above wins silently, below loses silently | Unified decides per family (§9); themed textures are themselves pack-overridable | Ignores packs for drawn parts | As B |
| Dark | Yes | Yes | Yes, but decorations (arrows, flames, bubbles) must be redrawn per screen | Yes |
| Glass blur | **No** (a texture cannot sample the world) | Translucent art only | Yes (backdrop pass) | Yes |
| Label colors | **No** (hard-coded) | Needs a small hook anyway | Yes | Small hook |
| Other mods' screens | Affected whenever they reuse vanilla textures | Only screens an adapter claims | Only claimed screens | Only claimed screens |
| Maintenance per Minecraft update | Art redone when vanilla art changes | Art + one hook per family | Code per screen decoration; most fragile | Art + one hook per family |
| Mixins | None | One small `WrapOperation` per family on the texture argument | Cancel or wrap `extractBackground` per family | As B |

**Recommendation [Proposed]: D**, implemented as B for static art plus
drawn materials where B cannot reach:

- Each family adapter wraps only the `Identifier` argument of its own
  background `blit` and decoration `blitSprite` calls. It never moves, adds
  or removes a call, so geometry, slots and order stay vanilla.
- Unified ships original themed textures in its own namespace with **the
  same UV layout** as vanilla's, so vanilla's blit coordinates keep working.
- Labels get their color from the theme through one hook on the label
  drawing color.
- Materials that textures cannot express (Glass backdrop, highlights) are
  drawn behind or over the panel by the adapter.

Option A was rejected for switching cost, silent precedence and no blur;
option C for maintenance: every decoration would be redrawn in code.

## 5. One mechanism for Vanilla, Dark and Glass?

- **Vanilla:** no substitution at all. The adapters do nothing, so vanilla
  and resource-pack appearance stay exact (the precedence baseline).
- **Dark:** fully served by texture substitution plus label colors. No
  blending beyond what the art has.
- **Glass:** shares the substitution mechanism (its textures are
  translucent: frosted tint, light edges, slot wells), but **adds a backdrop
  layer** behind the panel: dimming, and blur when enabled (§6). Dark's
  solution therefore does **not** cover Glass blur.

So the three themes share one adapter per family. Glass adds one optional,
separately testable backdrop step.

## 6. Glass rendering approaches

### A. Translucent material, no blur (Feasible, Verified API)

- Translucent themed textures and fills (`GUI_TEXTURED`, `GUI` blend
  translucent), vertical gradients for sheen, 1 px light top-left edges and
  darker bottom-right edges for depth, soft shadows as a few stacked
  low-alpha fills or a nine-slice shadow sprite.
- The vanilla in-game background already darkens the world with
  `0xC0101010`–`0xD0101010` (§2.3), so a translucent panel sits on a dimmed
  backdrop. Readability over bright worlds comes from that dimming plus an
  opaque-enough slot well behind each item (§11).
- Cost: the same draw count as vanilla's single panel blit plus a few fills.
- Without blur it reads as tinted glass, not frosted glass.

### B. Background blur

| Variant | How | Feasible? | Notes |
| --- | --- | --- | --- |
| B1 Whole-screen (vanilla) | The adapter calls `blurBeforeThisStratum()` in the background stratum, before its panel | **Yes**, no new shader, both backends (Verified API; not run) | Blurs the world **and the HUD**, as the pause menu does. Respects Menu Background Blur (0 = off). Must not call it twice in one frame: guard by checking the render state first (accessor), else another mod's blur would crash the game |
| B2 Selective, panel-only | Before `GuiRenderer.draw`, copy the main color under the panel rectangles into a Unified texture (half or quarter size), blur it with a Unified post chain, then the panel `blit`s that texture (`blit(GpuTextureView, …)`) at its own rectangle | **Plausible** (all APIs exist, Verified); needs a Mixin at the start of GUI drawing because no Fabric hook exists there | The world outside the panel stays sharp. Copies the world only (the HUD is not in the copy yet), so the HUD disappears under the panel instead of being blurred. Panel rectangles come from extraction, which finishes before drawing |
| B3 Per-layer | B2 repeated per panel layer (recipe book, tooltip) | Research | Multiplies copies and passes |

**Masking:** vanilla blur has no mask, and the GUI scissor only clips GUI
elements; it is not applied to the post chain. Selective blur therefore means
sampling a blurred copy inside the panel (B2), not masking the vanilla blur.

**Render-pass order:** the world is complete when `GuiRenderer.render` starts
(§2.1). B1 runs inside the GUI pass (vanilla's split). B2 runs once, before
the first GUI draw.

**Backends:** B1 is vanilla code on both. B2 uses only `renderpearl` API
calls (`copyTextureToTexture`, render passes, a post chain), so it is
backend-neutral by construction; differences in texture origin and Y
orientation between OpenGL and Vulkan are **Unverified** and must be
covered by a test on both backends.

**Memory (calculation):** a quarter-size RGBA8 copy at 2560×1440 is
640×360×4 B ≈ 0.9 MB, ×2 for ping-pong ≈ 1.8 MB. Vanilla's own `swap`
target is full-size: ≈ 14.7 MB at 2560×1440.

### C. Advanced effects (research only, BL-TH11)

| Effect | Needs | Assessment |
| --- | --- | --- |
| Dynamic highlights (sheen following the cursor) | Fills or gradients positioned by mouse | Cheap; animation rules (§11) apply |
| Animated transitions (open, close, tab switch) | Per-frame alpha or offset | Cheap; must honor reduced motion; never delays input |
| Edge distortion, refraction | B2's backdrop texture plus a displacement shader per panel (own `RenderPipeline`) | Custom pipeline, maintenance per Minecraft update |
| Layer-specific blur | B3 | Costly |
| Depth-aware effects | World depth, which is cleared before the GUI (§2.1); a copy before the clear | Ties into [temporal data research](minecraft-rendering-temporal-data.md#2-depth); not for GUI V1 |

No native code and no custom renderer is needed for any Glass level up to
B2.

## 7. Theme Engine shape

Five layers, each with one owner [Proposed]:

| Layer | Content | Knows about |
| --- | --- | --- |
| 1. Theme identity | `vanilla`, `dark`, `glass`; display names; fallback | Nothing below |
| 2. Tokens and materials | Semantic colors (`surface.*`, `text.*`, `accent.*`, `slot.*`, `focus.ring`, `shadow`, `highlight`), and per-theme **materials**: `panel`, `slot_well`, `raised`, `backdrop` (none, dim, blur) | Identity |
| 3. Screen-family adapters | Map vanilla assets to themed ones, label colors, backdrop for their panel | Tokens, vanilla screen classes |
| 4. Layout geometry | The MG1–MG3 coordinator | Nothing about themes |
| 5. Feature behavior | Tabs, Search, Mouse Tweaks: input, menus, packets | Read tokens only for their own widgets |

- Tokens are a fixed map per theme (no inheritance, selectors or styling
  language), Minecraft-free and unit-testable (contrast checks).
- Assets are named by convention in Unified's namespace, for example
  `qol_unified:textures/gui/theme/dark/container/furnace.png`, so a missing
  file falls back to vanilla for that asset alone.
- Typography stays Minecraft's font; themes change only text color and
  shadow.

## 8. Layout integration

- The coordinator stays the only owner of **where** rows go; themes never
  change sizes, so a theme switch needs no relayout (consistent with
  [modular-inventory-gui-v1 §4](../qol/specifications/modular-inventory-gui-v1.md#4-layout-rules-proposed)).
- Features keep owning **behavior** (Tabs switching, Search input).
- The Theme Engine owns **appearance**: features ask it for colors or
  materials when they draw their widgets.
- Screen adapters own the **vanilla panel's** appearance only.
- Future contributions (filter rows, toolbars, contextual actions,
  information panels, decorations) declare a row to the coordinator and draw
  with materials. A "decoration" that is not a row (a frame around the
  stack) is a theme material drawn by the family adapter around the
  coordinator's allocated rectangles; it reads geometry, never writes it.
- Glass rows (Tabs, Search) sit inside the backdrop when B1 is used. With
  B2 they need their own backdrop rectangles, passed from the snapshot.

## 9. Compatibility and precedence

| Situation | Finding | Policy [Proposed] |
| --- | --- | --- |
| Theme `vanilla` | Adapters do nothing | Vanilla and resource packs exactly as without Unified |
| Resource pack replaces a container texture | `Resource.sourcePackId()` names the pack (Verified API) | **The pack wins** for that asset: the adapter keeps vanilla's `Identifier`. Checked on resource reload, cached |
| Vanilla High Contrast pack | It is a built-in pack (Verified) | Treated like any pack: its assets win. Glass also switches to its solid fallback while High Contrast is on (§11) |
| Resource pack textures Unified's own themed assets | Unified's namespace is pack-overridable | Allowed: pack authors can restyle Dark or Glass |
| Mod subclasses a vanilla screen | Many mods extend `AbstractContainerScreen` | Adapters match **exact vanilla classes**, not `instanceof`; subclasses are untouched |
| Mod replaces a screen | Different class | Untouched |
| Mod draws overlays directly (JEI, REI, EMI, Inventory Profiles Next buttons) | Drawn after the background stratum (Inferred) | Drawn over themed panels as today. Not blurred by B1 (later strata), Unverified until tested |
| Mods that alter GUI sprites through packs | Same as packs | Pack wins |
| Mods that redirect the same `blit` | Mixin conflicts possible | `WrapOperation` chains with other wrappers (Inferred from MixinExtras behavior); test with known GUI mods |
| KI-IS1 (Inventory Profiles Next button) | Layout issue, not theming | Stays **Open** until verified |
| Per-family opt-out | — | Each family adapter can be disabled independently (failure or config), falling back to vanilla |

Unified does not claim compatibility with every GUI mod. When in doubt, the
adapter does nothing.

## 10. Performance

No measurements were run (no theme code exists). Figures below are
calculations or plans, not results.

| Kind | Expected cost | Budget [Proposed] |
| --- | --- | --- |
| Static theme textures (Dark, Glass art) | Same number of blits as vanilla; +1 texture per family in memory (≈ 256×256×4 B = 256 KB each) | No measurable change in GUI frame time (within run-to-run noise); 0 allocations per frame |
| Translucent panels and fills | A few extra quads | ≤ 0.1 ms GPU at 2560×1440 on the reference machine |
| Whole-screen blur (B1) | Vanilla's own cost: 6 full-screen passes; at radius 5 each pixel takes 6 bilinear fetches per pass, 36 in all (calculation from `box_blur.fsh`); ≈ 133 M fetches per frame at 2560×1440 | Not above vanilla's pause-menu blur at the same radius |
| Selective blur (B2) | One region copy + downsampled passes over panel area only | ≤ B1 cost; ≤ 2 MB extra GPU memory at 1440p |
| Advanced effects | Custom pipelines | Separate budget per experiment |
| Theme switch | Token lookup; textures load lazily on first use | ≤ 1 frame, no resource reload |
| Shader compilation | B2 adds pipelines; `PipelineCache` compiles on first use | Precompile on resource load, never on the first inventory open |

Measurement plan: GPU timestamps (`CommandEncoder.writeTimestamp`) and
Tracy zones in a development game test; draw-call counts from a RenderDoc
capture (`ENABLE_VULKAN_RENDERDOC_CAPTURE=1` on Vulkan); both backends;
the reference machine plus the PO's lower-end hardware; resource reload time
with and without Unified assets.

## 11. Accessibility

- **Text contrast:** ≥ 4.5:1 for labels and Unified text against the
  material behind them; **non-text** (slot frames, focus ring, selected tab)
  ≥ 3:1 (WCAG 2.2 SC 1.4.3 and 1.4.11, used as targets).
- **Item icons:** items are drawn by vanilla and cannot be recolored; slot
  wells stay mid-luminance in every theme (Dark: mid-grey wells, not black;
  Glass: an almost opaque well behind each item).
- **Glass readability:** text never sits directly on blurred world; it sits
  on a tinted layer whose contrast is checked against the worst case
  (white or black backdrop).
- **Reduced transparency:** a Unified option, and vanilla High Contrast,
  switch Glass to its solid variant (same shapes, opaque).
- **Reduced motion:** vanilla has no option (§2.8); V1 has no animations, so
  none is needed yet. Any future animation ships with an off switch.
- **Blur:** follows vanilla's Menu Background Blur; 0 means no blur.
- **Focus and selection:** outline or shape, never color alone.
- **Color blindness:** no information carried by hue alone.
- **UI scale:** art on the GUI pixel grid like vanilla; checked at scales 1
  to 6.
- **Narration:** unchanged; themes touch no widget semantics.

## 12. Configuration

- One choice: `gui_theme` = `vanilla` | `dark` | `glass`, default
  `vanilla`, unknown → `vanilla`.
- Where: the Settings library's `config/unified_settings/config.json`, next
  to `experimental_features_enabled` (workspace-wide, also used by the
  Settings workspace and future modules). QoL reads it. This was Q-TH1's
  recommendation and nothing found here changes it.
- V1 options: the theme and `reduce_transparency` (boolean, default false).
  Opacity, blur strength and tint strength are **not** V1: blur strength
  already exists in vanilla, and sliders multiply the accessibility checks.
- Portability: stable ids only, explicit choices only, additive keys, no
  pixels or machine data ([portability contract](../architecture/unified-config-portability.md#3-shared-contract-for-module-configuration-proposed)).
  No separate theme file.

## 13. Risks

| ID | Risk | Mitigation |
| --- | --- | --- |
| R-TH1 | Every Minecraft update can change textures, UVs or screen code | Families added one at a time; assets keep vanilla UVs; game test screenshots per family |
| R-TH2 | Original art for ~20 screens × 2 themes is a large asset effort | Families in order of use; procedural slot wells only where art is missing |
| R-TH3 | Second `blurBeforeThisStratum` call crashes the game | Check before calling; never call twice |
| R-TH4 | Glass unreadable over bright worlds | Dim backdrop, opaque wells, contrast tests, solid fallback |
| R-TH5 | Mixin conflicts with other GUI mods on the same calls | `WrapOperation` only on the texture argument; exact-class matching; per-family off switch |
| R-TH6 | Copyright: Liquid Glass is Apple's design | Original art and shaders; no Apple assets, names or code; "inspired by" only in docs |
| R-TH7 | Selective blur differs between OpenGL and Vulkan | Experiment E-TH3 on both before any commitment |
| R-TH8 | Players expect resource packs to win; others expect the theme to win | Documented rule (§9) and PO question |

## 14. Experiments

Run 2026-12-02 (read-only):

- **E-TH1 Bytecode survey.** `javap` on `Screen`, `AbstractContainerScreen`,
  every class in `client.gui.screens.inventory`, `GuiGraphicsExtractor`,
  `GuiRenderer`, `GuiRenderState`, `GameRenderer`, `RenderPipelines`,
  `RenderTarget`, `CommandEncoder`, `Options`, `Resource`. Results in §2–§3.
- **E-TH2 Assets.** Listed `textures/gui/container`, the GUI sprites, and
  read `post_effect/blur.json` and `shaders/post/box_blur.fsh`.
- **Fabric API.** Read `ScreenEvents`, `ScreenMixin`,
  `LevelRenderEvents`, `ResourceLoader`, `PackActivationType` from the
  0.166.2+26.3 jars.

Proposed, not run (each needs code in a development source set):

- **E-TH3 Selective blur spike** on OpenGL and Vulkan: B2 on the chest
  screen; GPU time, memory, orientation.
- **E-TH4 Whole-screen blur guard:** B1 with another blur requester on the
  same frame.
- **E-TH5 Dark F1 prototype:** one themed `generic_54` and label colors;
  screenshot comparison; resource-pack precedence with a test pack.
- **E-TH6 Contrast tool:** unit test computing token contrast ratios.

## 15. Recommendation

[Proposed]

1. **Theme Engine** as a small token and material map (Minecraft-free), with
   `gui_theme` in the Settings library.
2. **First** theme Unified-owned widgets (Tabs, Search, page buttons): no
   vanilla screen touched (BL-TH1, old MG4).
3. **Then** full screens through **family adapters** that substitute
   texture and sprite identifiers with original themed assets (option D),
   starting with family F1 (the storage screens where Tabs and Search live),
   then F2 and F3.
4. **Glass** = translucent themed art + dimmed backdrop in V1; whole-screen
   vanilla blur (B1) as its blur when Menu Background Blur > 0; selective
   blur (B2) only after spike E-TH3.
5. **Resource packs win** over themes for any asset they supply; adapters
   claim exact vanilla classes only.
6. Advanced glass effects stay research (BL-TH11).

## Sources

- Local, Verified: `.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-1b0498e74c/26.3/`
  (`javap`, assets), Fabric API 0.166.2+26.3 module jars in the Gradle cache
  (`fabric-screen-api-v1`, `fabric-rendering-v1`,
  `fabric-resource-loader-v1`).
- [WCAG 2.2](https://www.w3.org/TR/WCAG22/) success criteria 1.4.3 and
  1.4.11 (contrast targets).
