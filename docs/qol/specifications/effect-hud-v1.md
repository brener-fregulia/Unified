# Effect HUD V1 (EH1)

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).

**[Approved 2026-12-10]** The Product Owner approved EH1 as the one
additional QoL feature allowed before the first-release feature freeze
([roadmap](../../../ROADMAP.md), [release plan](../../development/release-plan.md)):
an **approved pre-freeze exception**. Its addendum (number format setting) is
part of the same approval and milestone. The requirements in §1 to §7 are the
PO brief; §8 to §11 record how they were implemented and checked.

Implementation status: **implemented 2026-12-10**; manual QA pending
(EH-01 to EH-08 in the [manual QA backlog](../../qa/pending-manual-tests.md)).
Not homologated by the PO. See §12 for the EH2 expiration warning.

## 1. Goal and requirements

**[Approved 2026-12-10]** Enhance vanilla's status-effect panels at the top
right of the HUD without replacing them.

| Id | Requirement [Approved 2026-12-10] |
| --- | --- |
| **EH-R1** | Feature id `effect_hud`, "Effect HUD" / "HUD de Efeitos", category HUD & Information, enabled by default, client-side only. |
| **EH-R2** | Keep vanilla's panels: backgrounds (normal and ambient), icons, positions, ordering, spacing, the beneficial and harmful rows, the expiration blink and every visibility rule. Hidden icons never become visible. |
| **EH-R3** | A small duration bar inside each panel's bottom edge: the lit part is the remaining duration, the elapsed part stays visible and darker, it shrinks from right to left and never covers the icon. |
| **EH-R4** | The effect's level in the panel's top-right corner. |
| **EH-R5** | No permanent effect names, no numerical countdown, no colors or positioning options. |
| **EH-R6** | Infinite effects never show a decreasing bar. |
| **EH-R7** | No networking, no Unified Server dependency, no change to effect mechanics, no change to the inventory's effect panel. |
| **EH-R8** | When the feature is off, rendering is exactly vanilla. |

## 2. Vanilla behaviour in Minecraft 26.3 (investigation)

Read from the decompiled 26.3 client:

- `net.minecraft.client.gui.Hud.extractEffects(GuiGraphicsExtractor, DeltaTracker)`
  draws the panels (the HUD moved from `Gui` to `Hud` in 26.x). It returns
  early when the player has no effects or the open screen shows effects
  itself; it iterates the active effects in reverse natural order and draws
  only instances whose `showIcon()` is true. Beneficial effects fill the top
  row from the right (25 px apart), the others the row below (+26 px); the
  demo adds 15 px. Each panel is the 24 × 24 `hud/effect_background` (or
  `hud/effect_background_ambient`) sprite drawn with the untinted
  `blitSprite`, then the 18 × 18 icon at +3, +3 with the **tinted**
  `blitSprite(pipeline, sprite, x, y, w, h, color)`; the tint carries the
  blink alpha of non-ambient effects ending within 200 ticks.
- `MobEffectInstance` keeps only the **remaining** duration (`getDuration()`),
  `-1` for infinite (`INFINITE_DURATION`, `isInfiniteDuration()`), and the
  amplifier clamped to 0–255 (`MIN_AMPLIFIER`, `MAX_AMPLIFIER`). The
  original duration is not kept anywhere, on the server or the client.
- The client counts down every tick (`tickClient` → `tickDownDuration`);
  server updates replace the instance. `update(takeOver)` keeps a weaker,
  longer instance as a **hidden effect** when a stronger, shorter one
  arrives; when the stronger one reaches 0 the hidden one takes over with
  its own remaining duration and amplifier.
- The `/effect give` command accepts `seconds` 1–1000000 or `infinite` and
  `amplifier` 0–255 (`EffectCommands`), so levels run from 1 to 256.
  `hideParticles` also hides the icon (the five-argument constructor sets
  `showIcon = visible`).

## 3. Duration baseline [Approved 2026-12-10]

Because only the remaining duration exists, the bar's full length is a
client-side **baseline** (`EffectDurationTracker`, Minecraft-free), keyed by
the effect type and fed once per client tick from the player's active
effects (`ClientTickEvents.END_CLIENT_TICK`). Game ticks only; no
wall-clock time.

| Situation | Baseline |
| --- | --- |
| First observation (newly applied) | the observed duration |
| Already active when joining a world | the first observed duration: the bar starts full (shown to players as the feature's note) |
| Ordinary decrement, any reduction | unchanged |
| Increase of more than 20 ticks (refresh, extension, beacon or conduit re-application) | the new duration |
| Increase of up to 20 ticks (client and server countdowns drifting) | grows to the new duration only if larger |
| Amplifier change (replacement, a hidden instance taking over) | the new duration |
| Infinite | none (§4) |
| 0 or invalid duration | forgotten |
| Effect no longer active (expiry, removal, milk, death) | forgotten |
| Disconnect, joining a world, no player, feature disabled | everything forgotten; on re-enable the first observation is the baseline again |

Progress is `remaining / baseline`, clamped to 0–1, 0 when the baseline is
not positive (no division by zero); an effect drawn before its first
observation counts as full. The lit width is `ceil(progress × 18)`, at least
1 pixel while any time remains.

## 4. Infinite effects [Approved 2026-12-10]

An infinite effect gets a **full dashed bar** (two light pixels, one dim,
across the 18 px): full, so it is never read as a countdown, and dashed, so
it is not mistaken for a freshly applied finite effect. No extra symbol is
added.

## 5. Rendering [Approved 2026-12-10]

- **Hook (`HudEraMixin`, per Minecraft target since MV2.2):** one MixinExtras `@WrapOperation` on the
  tinted `blitSprite` call in `Hud.extractEffects`, the icon. The original
  call is made unchanged, then `EffectHudRenderer.decorate` draws on the
  same panel (panel origin = icon position − 3). Panels vanilla skips
  (hidden icons, screens that show effects, the hidden HUD, nothing active)
  are never reached; positions, order, rows, ambient backgrounds,
  resource-pack sprites and modded effects stay vanilla's. Nothing vanilla
  draws is moved, hidden or redrawn.
- **Bar:** row 21 of the panel, columns 3–20 (inside the border, under the
  icon). Track and elapsed part `0xFF0B0B0B` (darker than the 0x212121
  interior), remaining part `0xFFD2D2D2`, lit from the left, so it shrinks
  from right to left.
- **Level:** right-aligned at column 22, top row 2, white with the font's
  shadow. Labels wider than 20 px are scaled down to 20 px (CCLVI is about
  0.75×); never cut, never switched to another format.
- The bar and the level ignore the blink alpha: they stay readable while the
  icon blinks.

## 6. Settings [Approved 2026-12-10]

LIVE, in the existing configuration (no new file or framework); existing
configurations get the defaults; unknown entries are kept.

| Key | en_us / pt_br | Default |
| --- | --- | --- |
| `show_duration_bar` | Show duration bar / Mostrar barra de duração | ON |
| `show_effect_level` | Show effect level / Mostrar nível do efeito | ON |
| `use_roman_numerals` | Use Roman numerals / Usar números romanos | ON |
| `expiration_warning` (EH2, §12) | Expiration warning / Aviso de expiração | ON |

- The addendum recommended `useRomanNumerals`; setting keys must match
  `^[a-z][a-z0-9_]{0,63}$`, so the key is `use_roman_numerals`.
- OFF shows Arabic numerals 1–256. While "Show effect level" is OFF the level
  is hidden whatever the format, the format control is shown **inactive**
  (greyed), and its value is kept for when the level is shown again.
- Settings had no dependent-control convention. EH1 adds the smallest one:
  `FeatureDescriptor.requires` maps a setting to a boolean of the same
  feature (validated at construction); the panel shows the control inactive
  while that boolean is off (`SettingRows`). The value is still stored and
  validated as usual.

## 7. Levels and numerals [Approved 2026-12-10]

`EffectLevels` (Minecraft-free): level = clamp(amplifier, 0, 255) + 1;
Roman numerals are conventional subtractive notation (for example 1 I,
4 IV, 10 X, 50 L, 100 C, 255 CCLV, 256 CCLVI); the converter covers 1–3999
and rejects other values.

## 8. Files

- `feature/effecthud/`: `EffectHudFeature`, `EffectHudSettings`,
  `EffectHudHooks` (tick and connection callbacks, installed on first
  enable), `EffectHudState`, `EffectDurationTracker`, `EffectLevels`,
  `EffectHudRenderer`.
- `mixin/HudEraMixin` (per Minecraft target, MV2.2) in `qol_unified.mixins.json` (the packaging
  contract requires the configuration file, unchanged).
- `core/FeatureDescriptor.requires`, `ui/screen/SettingRows`.
- Since FR1 (2026-12-10) `EffectLevels` delegates to the shared
  `core/text/RomanNumerals` (also used by Enhanced Item Tooltip), with
  unchanged output, and the bar and level drawing are reused by the Settings
  comparison (`EffectHudComparison`).

## 9. Validation

- Unit tests: `EffectLevelsTest` (every level 1–256 in both formats,
  canonical and unique numerals, brief examples, clamping),
  `EffectDurationTrackerTest` (new, join, refresh, extension, reduction,
  drift, amplifier replacement, hidden takeover, beacon sawtooth, infinite,
  expired and invalid durations, cleanup), `EffectHudSettingsTest`
  (descriptor, dependency, live switch, disable clears tracking, geometry),
  `EffectHudConfigTest` (defaults for older files, persistence, unknown
  entries), `FeatureDescriptorTest` (`requires` validation).
- Game test `runGameTestEffecthud` (`EffectHudGameTest`): several
  beneficial and harmful effects at levels I–III; amplifiers 9, 49, 99, 254
  and 255 in both formats; progress after 100 of 200 ticks; refresh and
  extension; amplifier replacement; hidden instance takeover; removal;
  infinite effects; hidden icons never decorated; each option off; both off;
  GUI scales 1–4 and auto; feature off (no decoration) and on again; the
  Settings page with the format control active and inactive; leaving the
  world clears tracking. Only harmless effects in a peaceful world.
- Screenshots: `client/fabric/build/run-gametest-effecthud/screenshots/`.
- Packaged smoke (`tests/packaged/settings.sh start fabric client`, production
  JAR): Luck 255 is drawn as CCLVI with a full bar.
- Regression game tests: Settings, Food HUD and Target Info pass.

## 10. Limitations

- An effect already active when joining starts with a full bar (§3).
- A refresh of 20 ticks or less over the remaining duration is treated as
  drift and does not restart the bar.
- Other mods that replace vanilla's effect HUD bypass the hook; nothing is
  drawn then.
- The inventory's effect panel is unchanged (EH-R7).

## 11. Open questions

None.

## 12. EH2 expiration warning [Approved 2026-12-15, PO brief]

Add one independent LIVE boolean, `expiration_warning`, enabled by default
including in older files. Show its localized description under the label.

| Locale | Label | Description |
| --- | --- | --- |
| en_us | Expiration warning | Highlights effects with less than 5 seconds remaining. |
| pt_br | Aviso de expiração | Destaca efeitos com menos de 5 segundos restantes. |

For each visible panel in §5 use the current client effect's remaining ticks
directly. Only 1–99 ticks qualify, including harmful and beneficial effects.
At 100 or more, zero, infinite duration, removal or renewal above the
threshold the outline is absent on the next draw. The bar baseline in §3
does not control this warning.

Draw a subtle one-pixel red outline inside the existing 24 × 24 edge.
Opacity varies smoothly once per second using the existing render clock.
Keep the icon blink, labels, bar, ordering, visibility and layout intact.
No stored warning state, timers, extra render pass or gameplay changes.
Show one expiring sample in the enhanced Settings comparison only.

Check the exact boundary and pulse with unit tests and exercise mixed
durations, refresh, removal, expiry, opt-out, persistence, localization
and existing decorations with AT2-EFFECT and configuration tests.
See [EH2 evidence](../../qa/eh2.md).
