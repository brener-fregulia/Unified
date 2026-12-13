# Armor HUD V1 (FR1)

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).

**[Approved 2026-12-10]** Part of **FR1, Final QoL Refinements Before Feature
Freeze**, the last QoL refinement milestone the Product Owner approved before
the first-release feature freeze ([roadmap](../../../ROADMAP.md),
[release plan](../../development/release-plan.md)). §1 to §5 are the PO brief;
§6 to §9 record how it was implemented and checked. §10 is the FR1.1
refinement (slot backgrounds, number position and size), **[Approved
2026-12-11]** by the PO.

Implementation status: **implemented 2026-12-10**, refined 2026-12-11
(FR1.1, §10); manual QA pending (AH-01 to AH-07 in the
[manual QA backlog](../../qa/pending-manual-tests.md)).
Not homologated by the PO.

## 1. Identity [Approved 2026-12-10]

| Item | Value |
| --- | --- |
| Feature id | `armor_hud` |
| Name | "Armor HUD" / "HUD de Armadura" |
| Category | HUD & Information |
| Default | ON |
| Apply mode | LIVE (on, off and the setting apply at once) |

## 2. Behaviour [Approved 2026-12-10]

- **AH-R1.** Four slots, helmet, chestplate, leggings and boots, from left to
  right, beside the offhand slot.
- **AH-R2.** The real equipped stacks are drawn with vanilla's item rendering:
  Elytra, carved pumpkins, heads, modded equipment, the enchantment glint and
  vanilla's durability bar.
- **AH-R3.** A piece that is missing leaves its slot empty; the others never
  move. Nothing is drawn while no piece is worn.
- **AH-R4.** The strip uses the hotbar's own sprite (no custom textures) and
  sits at the hotbar's height, on the offhand side: left of the offhand slot
  for a right-handed player, mirrored to the right of it for a left-handed
  one. Its position does not depend on whether the offhand holds anything.
- **AH-R5.** It never overlaps the offhand slot, the hotbar, the attack
  indicator, health, armor, food or other Unified HUD elements (§6.1).
- **AH-R6.** It is hidden with the rest of the hotbar: F1, spectator mode
  (vanilla's spectator bar replaces the hotbar) and screens that hide the HUD.
  Survival, Adventure and Creative show it.
- **AH-R7.** When the screen is too narrow for the strip to fit beside the
  offhand slot, it is not drawn (a safe fallback; no clipping, no overlap).
- **AH-R8.** Positioning lives in one pure class (`ArmorHudLayout`), so a
  future customisable HUD can replace it. No HUD editor, movable widget,
  alert or colour coding is part of V1.

## 3. Setting [Approved 2026-12-10]

| Key | Label | Default | Apply |
| --- | --- | --- | --- |
| `show_slot_backgrounds` | "Show slot backgrounds" / "Mostrar molduras dos slots" | OFF | LIVE |
| `show_numeric_durability` | "Show numeric durability" / "Mostrar durabilidade numérica" | OFF | LIVE |
| `numeric_durability_position` | "Numeric durability position" / "Posição da durabilidade numérica": Above, Below | Above | LIVE |
| `numeric_durability_scale` | "Numeric durability scale" / "Tamanho da durabilidade numérica": 50%, 75%, 100% | 75% | LIVE |

The last three rows are FR1.1 (§10). With the FR1.1 defaults the strip has
no slot frames and numbers, when on, are 75 % of the font size.

- **AH-R9.** With the setting on, each damageable piece shows its remaining
  durability (maximum minus damage) as a compact white number with a shadow,
  centred above its slot, outside the strip: it never covers the icon or the
  durability bar. Numbers wider than the room shrink to fit (§6.2).
- **AH-R10.** Pieces without durability (a carved pumpkin, a head, an
  unbreakable item) get no number; no durability is invented.

## 4. Out of scope [Approved 2026-12-10]

Alerts, warning colours, movable or customisable widgets, extra settings, a
HUD editor.

## 5. Compatibility

Client-side only; nothing is sent to a server or written into worlds. Other
mods that replace the vanilla hotbar bypass the hook (the strip follows
vanilla's hotbar extraction).

## 6. Implementation

### 6.1 Geometry

Vanilla 26.3 (`Hud.extractItemHotbar`): hotbar 182 × 22 at
`(center − 91, height − 22)`; the offhand slot sprite is 29 wide at
`center − 120` (left) or `center + 91` (right); the attack indicator, when
shown on the hotbar, sits on the side opposite the offhand.

The strip is 82 × 22 (hotbar border, four 20 px slots, right border) with a
7 px gap from the offhand slot's outer edge:

- offhand on the left: `x = center − 120 − 7 − 82`;
- offhand on the right: `x = center + 120 + 7`;
- `y = height − 22`.

It is not drawn when `x < 2`, `x + 82 > width − 2` or the screen is shorter
than 22 px. At GUI widths of 422 px or more it always fits; for example
854 × 480 fits at GUI scales 1 and 2 (427 px; the game offers no higher scale
there), 640 × 480 at scale 2 (320 px) does not, and 1920 × 1080 fits at
scales 1 to 4. Health, armor, food, air and mount
icons sit above the hotbar (x within ±91 of the centre); the strip and its
numbers (9 px above the strip, at most a slot wide) lie entirely outside that
span, so they cannot overlap whatever their height. Chat ends at
`height − 40`, above the numbers (`height − 31` to `height − 22`).

### 6.2 Numbers

Each number is centred on its slot; at most 15 px wide (a 20 px slot minus a
5 px gap between neighbours). Up to three digits fit at full size, except
wide ones like `407`, which shrink slightly, as do four-digit values such as
modded maximums.

### 6.3 Files

- `feature/armorhud/`: `ArmorHudSettings`, `ArmorHudFeature`,
  `ArmorHudLayout` (pure geometry), `ArmorHudRenderer`, `ArmorHudComparison`.
- `mixin/HudEraMixin` (per Minecraft target since MV2.2; `Hud.extractItemHotbar`, at return) in
  `qol_unified.mixins.json`.
- Shared: `core/item/ItemDurability` (remaining and maximum durability, also
  used by Enhanced Item Tooltip).

## 7. Validation

- Unit tests: `ArmorHudLayoutTest` (positions for both hands, mirroring, no
  overlap with the hotbar or offhand slot for GUI widths 422 to 4000, the
  narrow fallback at 284 and 421, number scaling, descriptor),
  `ArmorHudConfigTest` (defaults for existing files, persistence),
  `ItemDurabilityTest`.
- Game test `runGameTestArmorhud` (`ArmorHudGameTest`): nothing worn; a full
  set (enchanted, half-worn, nearly broken, undamaged); an occupied and an
  empty offhand; a missing chestplate; Elytra and a carved pumpkin; numbers
  off by default, on (values checked: `_,32,5,65`, `407,591,5,65`,
  `407,591,-,65`) and off again at once; left-handed with and without an
  offhand item; 854 × 480 at GUI 1, 640 × 480 at GUI 2 (hidden),
  1920 × 1080 at GUI 2 to 4; F1, spectator and creative; the feature off and
  on again.
- Screenshots: `client/fabric/build/run-gametest-armorhud/screenshots/`.

## 8. Limitations

- The strip is hidden, not moved, when it does not fit (§6.1).
- Mods that replace the vanilla hotbar bypass it.
- A future customisable HUD would replace `ArmorHudLayout`; not part of V1.

## 9. Open questions

None.

## 10. FR1.1 refinement: slot visibility and durability labels [Approved 2026-12-11]

### 10.1 Brief [Approved 2026-12-11]

- **AH-R11.** "Show slot backgrounds" (default OFF). Off: only the item
  icons, glint and durability bars; no hotbar frame and nothing for an empty
  slot, whose position stays reserved so the other pieces never move. On: the
  FR1 hotbar-style frame.
- **AH-R12.** "Numeric durability position" (Above, default; Below) and
  "Numeric durability scale" (50 %, 75 % default, 100 %). Both are greyed
  out, their values kept, while "Show numeric durability" is off (which stays
  OFF by default).
- **AH-R13.** Numbers below the pieces are never clipped at the screen's
  bottom edge.
- **AH-R14.** Left-handed mirroring, the place beside the offhand slot, GUI
  scaling and the narrow-screen fallback are unchanged; the Settings
  comparison follows every setting; existing configuration files keep
  working.
- Out of scope: arbitrary positions, dragging, a HUD editor.

### 10.2 Implementation

- `ArmorHudLayout.Style(backgrounds, numbers, below, scale)` describes the
  look; `place(width, height, offhandOnLeft, style)` keeps x exactly as in
  §6.1.
- **Drawn box.** Numbers sit against the box that is drawn: the strip
  (`y … y + 22`) with backgrounds, the icons (`y + 3 … y + 19`) without.
  Above: the number's box ends on the drawn box's top edge. Below: it starts
  1 px under the drawn box's bottom edge.
- **Below without clipping.** The strip is raised by
  `lift = max(0, boxBottom + 1 + ceil(9 × scale) − 22)` GUI px (with
  backgrounds 5, 8 and 10 px for 50, 75 and 100 %; without, 3, 5 and 7 px),
  so the numbers end at the bottom edge. The lift depends only on the style,
  never on which pieces are worn, so slots do not move as armor changes; the
  raised strip stays below the chat (`height − 40`) and outside the ±91 px
  span of the vital-stat rows. With numbers above (or off) nothing moves.
- **Size.** The chosen scale (0.5, 0.75 or 1) multiplies the font; a number
  still wider than 15 px at that size shrinks further to fit (§6.2).
- **Settings page.** The descriptor's `requires` map ties position and size
  to `show_numeric_durability`, the mechanism Effect HUD and Enhanced Item
  Tooltip already use: the controls are inactive, the stored values
  untouched.
- **Comparison.** `ArmorHudComparison` passes the same `Style` the HUD uses
  (`ArmorHudRenderer.style(settings)`) and reserves room above and below the
  strip.
- **Compatibility.** Files written before FR1.1 load unchanged: the new keys
  take their defaults, `show_numeric_durability` keeps its value. Note that
  the default look changes for existing users: frames are off unless turned
  on.

### 10.3 Validation

- Unit tests: `ArmorHudLayoutTest` (numbers above never move the strip; below
  lifted just enough and never clipped across six GUI sizes, both hands,
  both background modes and all three sizes; mirroring and the narrow
  fallback for every style; the chosen scale still shrinks to fit;
  descriptor and `requires`), `ArmorHudConfigTest` (an FR1 file gets the new
  defaults and keeps its choice; position and size kept while numbers are
  off).
- Game test `ArmorHudGameTest.refinements()`: defaults; no backgrounds with
  an empty slot (positions unchanged); backgrounds on at once at the same
  place; all 12 combinations of backgrounds, position and size with values
  and placement checked; below at 100 % on 1920 × 1080 at GUI 1 to 4 and
  left-handed; the choices saved; on the Settings page position and size
  inactive while numbers are off and active when on; the comparison draws
  with the same style. Screenshots `armorhud-20-…` to `armorhud-27-…`.
