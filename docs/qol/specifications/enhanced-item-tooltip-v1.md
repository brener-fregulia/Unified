# Enhanced Item Tooltip V1 (FR1)

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).

**[Approved 2026-12-10]** Part of **FR1, Final QoL Refinements Before Feature
Freeze**, the last QoL refinement milestone the Product Owner approved before
the first-release feature freeze ([roadmap](../../../ROADMAP.md),
[release plan](../../development/release-plan.md)). §1 to §5 are the PO brief;
§6 to §9 record how it was implemented and checked. §10 is the FR1.1
enchantment-adjusted attack damage, **[Approved 2026-12-11]** by the PO.

Implementation status: **implemented 2026-12-10**, attack damage added
2026-12-11 (FR1.1, §10); manual QA pending (ET-01 to ET-08 in the
[manual QA backlog](../../qa/pending-manual-tests.md)).
Not homologated by the PO.

## 1. Identity [Approved 2026-12-10]

| Item | Value |
| --- | --- |
| Feature id | `enhanced_item_tooltip` |
| Name | "Enhanced Item Tooltip" / "Informações Avançadas de Itens" |
| Category | Inventory |
| Default | ON |
| Apply mode | LIVE |

With the feature off, every tooltip is exactly vanilla's.

## 2. Settings [Approved 2026-12-10]

| Key | Label | Default | Apply | Notes |
| --- | --- | --- | --- | --- |
| `show_durability` | "Show durability" / "Mostrar durabilidade" | ON | LIVE | §3 |
| `show_max_enchantment_levels` | "Show maximum enchantment levels" / "Mostrar nível máximo dos encantamentos" | ON | LIVE | §4 |
| `use_roman_numerals` | "Use Roman numerals" / "Usar números romanos" | ON | LIVE | §4; requires `show_max_enchantment_levels` |
| `show_enchantment_damage_bonus` | "Show enchantment damage bonus" / "Mostrar bônus de dano dos encantamentos" | ON | LIVE | §10 (FR1.1); independent of the others |

`use_roman_numerals` uses EH1's dependency mechanism
(`FeatureDescriptor.requires`): while maximum levels are off its control is
greyed out and has no effect, and its saved value is kept.

## 3. Durability [Approved 2026-12-10]

- **ET-R1.** Damageable items show "Durability: X / Y" / "Durabilidade: X / Y"
  (vanilla's own `item.durability` translation) without F3+H, undamaged ones
  included. X is maximum minus damage, Y the maximum, both from the stack's
  components.
- **ET-R2.** Not shown for items without durability, unbreakable items, or
  items whose tooltip display hides the damage component.
- **ET-R3.** Never duplicated: with F3+H, vanilla adds the same line itself
  for damaged stacks, so the feature adds it only for undamaged ones. No
  registry ids, component counts or other advanced details are added.
- **ET-R4.** The line sits where vanilla puts its own durability line: after
  the attributes, before the advanced details.

## 4. Enchantment levels [Approved 2026-12-10]

- **ET-R5.** With "Show maximum enchantment levels" on, each enchantment line
  of an item's or enchanted book's tooltip reads `Name level/maximum`:
  "Unbreaking III/III", "Efficiency IV/V", "Mending I/I" (single-level
  enchantments show their level too).
- **ET-R6.** The maximum is the enchantment definition's `max_level` from the
  loaded registry, so modded and datapack enchantments work; nothing is
  hard-coded. Levels above the maximum are shown as they are, never clamped
  ("Sharpness X/V").
- **ET-R7.** Localized names, vanilla's order (the tooltip-order tag first),
  colours (gray, red for curses) and visibility rules are preserved; enchanted
  books are covered. The anvil and other screens keep their own text; the
  enchanting table follows ET-R11 (ET1.1, 2026-12-12).
- **ET-R8.** "Use Roman numerals" on: Roman numerals for both numbers;
  off: Arabic ("Unbreaking 3/3"). The format applies to these lines only.
- **ET-R9.** With "Show maximum enchantment levels" off, the line is vanilla's
  ("Unbreaking III", "Mending"), regardless of the numeral setting.
- **ET-R10.** Lines are built at the construction boundary, never by parsing
  translated text.

### 4.1 ET1.1: enchanting table offers [Approved 2026-12-12, PO brief]

Regression found by the PO in gameplay: enchanted books read "Estocada 3/3"
but the enchanting table offer read "Estocada III . . . ?".

- **ET-R11.** The enchantment in each enchanting table offer tooltip (vanilla's
  clue, "%s . . . ?") uses the same formatter as ET-R5 to ET-R9, with the same
  settings: "Estocada 3/3 . . . ?" (Arabic), "Estocada III/III . . . ?"
  (Roman), vanilla's "Estocada III . . . ?" with maximum levels or the feature
  off. The maximum comes from the loaded registry (ET-R6), custom and
  datapack enchantments included.
- **ET-R12.** Only that name and level change. The uncertainty suffix, the
  lapis and level costs, the level requirement, availability colours (gray or
  red), the white clue line and its gray (or red, for curses) name, and every
  translation stay vanilla's.
- **ET-R13.** The offer is the one the server synchronized. Nothing is
  predicted or computed client-side, offers without a clue stay hidden, and
  no server query is added.

## 5. Out of scope

Other advanced-tooltip details, tooltip layout changes, other screens'
enchantment text (the anvil, villager trades); the enchanting table is in
scope since ET1.1.

## 6. Implementation

- `ItemStackDurabilityMixin` (T-1): an injection before the single
  `TooltipFlag.isAdvanced()` call of `ItemStack.addDetailsToTooltip`, where
  vanilla's advanced block (its own durability line) starts; adds the line
  under ET-R1 to ET-R3.
- `ItemEnchantmentsTooltipMixin` (T-2): a `@WrapOperation` on both
  `Enchantment.getFullname` calls in `ItemEnchantments.addToTooltip` (the
  tooltip-order entries, then the others). The enhanced line is built like
  `getFullname`: the definition's description, merged with gray or red
  (curse tag), then the level text. Enchanted books use the same component
  type (stored enchantments), so they are covered.
- `EnchantmentScreenClueMixin` (T-3, ET1.1): a `@WrapOperation` on the single
  `Enchantment.getFullname` call in `EnchantmentScreen.extractRenderState`
  (the offer clue), delegating to the same `ItemTooltipLines.enchantment`;
  verified against the 26.3 bytecode (one call, inside the clue's
  `container.enchant.clue` component).
- **Multi-version ports:** T-2 and T-3 are both part of this feature's
  port surface. Every port re-applies T-3 to that version's offer-clue
  construction and runs the ET1.1 game-test step
  ([portability table](../../architecture/multi-version-client.md#existing-feature-portability)).
- Numerals: the shared `core/text/RomanNumerals` (1 to 3999, Arabic outside
  that range; component levels are 1 to 255, so always Roman when chosen).
- Durability: the shared `core/item/ItemDurability`.
- Files: `feature/itemtooltip/` (`EnhancedItemTooltipSettings`,
  `EnhancedItemTooltipFeature`, `ItemTooltipLines`,
  `EnhancedItemTooltipComparison`), the two Mixins in
  `qol_unified.mixins.json`.

## 7. Validation

- Unit tests: `ItemTooltipLinesTest` (durability rules including F3+H;
  level text: at, below and above the maximum, single level, 255, datapack
  maximum, beyond Roman range, both formats; the numeral dependency and kept
  preference; descriptor), `EnhancedItemTooltipConfigTest`,
  `RomanNumeralsTest`, `ItemDurabilityTest`.
- Game test `runGameTestItemtooltip` (`ItemTooltipGameTest`), reading the
  real tooltip lines of real stacks in normal and F3+H modes: damaged,
  undamaged, Elytra and nearly broken armor; stone, unbreakable and
  damage-hidden items (no line); exactly one line with F3+H; no registry id
  without F3+H; setting and feature off. Enchantments: four on one tool, an
  enchanted book, a curse (red), above-maximum levels (10/5, 255/2), a
  development datapack enchantment (`qol_unified_dev:test_focus`, maximum 7,
  shipped only in the development fixtures); Arabic at once; maximum levels
  off gives vanilla's lines in the same order; the Arabic preference kept;
  feature off.
- ET1.1 (same game test, AT2-TOOLTIP): a survival player at level 30 opens a
  real enchanting table with three lapis. The offers are set on the client
  menu as the server's data slots deliver them: Lunge 3 (maximum), Sharpness 2
  (not maximum) and the datapack Test Focus 3 of 7 (cost 31, unaffordable).
  A development-only Mixin captures the exact tooltip the screen hands to the
  renderer. The test asserts Arabic "Lunge 3/3 . . . ?", "Sharpness 2/5",
  "Test Focus 3/7", Roman "III/III", "II/V", "III/VII", vanilla clues with
  maximum levels off (both numeral settings) and with the feature off. The
  enchanted book "Lunge 3/3" matches. Every non-clue line equals vanilla's
  ("1 Lapis Lazuli", "1 Enchantment Level", "Level Requirement: 31"), every
  part keeps vanilla's colour and the uncertainty suffix stays. A clue-less offer
  shows no tooltip. In pt_br, "Estocada 3/3 . . . ?", "Afiação 2/5",
  "1 Lápis-Lazúli", vanilla "Estocada III . . . ?". Screenshots 15 to 18.
- Screenshots: `client/fabric/build/run-gametest-itemtooltip/screenshots/`.

## 8. Limitations

- Mods that build enchantment lines without `ItemEnchantments.addToTooltip`
  (custom tooltips) are not changed, and neither are enchanting screens
  that replace vanilla's offer tooltip.
- Tooltips shown before a world is loaded have no enchantment registry; they
  are not affected.

## 9. Open questions

None.

## 10. FR1.1: enchantment-adjusted attack damage [Approved 2026-12-11]

### 10.1 Brief [Approved 2026-12-11]

- **ET-R10.** A weapon's attack damage line shows the enchantments' bonus:
  `Attack Damage: 8 + 2.5 = 10.5` ("Dano de Ataque: 8 + 2.5 = 10.5"), the
  bonus in one consistent secondary colour. The existing line is enhanced,
  never duplicated; every other line keeps vanilla's text and format.
- **ET-R11.** Setting "Show enchantment damage bonus" (ON, LIVE); off, the
  vanilla line comes back at once.
- **ET-R12.** Base damage from the actual item and its attribute modifiers;
  bonuses from the registered enchantment definitions (datapack and modded
  ones included); no hardcoded Sharpness formula, no double counting,
  fractional values kept; nothing mutated; no fake entities, simulated
  attacks or server communication.
- **ET-R13.** Conditional bonuses (Smite, Bane of Arthropods, anything that
  depends on the target) are never presented as unconditional; those that
  cannot be evaluated without a target are left out, and that limitation is
  documented (§10.4).
- Out of scope: a per-enchantment colour system.

### 10.2 Calculation

Vanilla 26.3: `ServerPlayer.getEnchantedDamage` calls
`EnchantmentHelper.modifyDamage(level, weapon, target, source, damage)`,
which, for each enchantment on the weapon in the item's enchantment order,
runs every `minecraft:damage` effect whose requirements match the
target on one running value (`Enchantment.modifyDamageFilteredValue`;
effects `add`, `multiply`, `set`, `exponential`, `all_of`,
`remove_binomial`). `Player.attack` adds `enchanted − base` (scaled by the
attack charge) to the attribute damage.

The tooltip does the same with what a tooltip can know:

1. **Base.** Only the line vanilla shows with a player and its base: the
   `ADD_VALUE` modifier `minecraft:base_attack_damage` of
   `minecraft:attack_damage` with the default display. The base is exactly
   vanilla's figure, `modifier + player.getAttributeBaseValue(attack_damage)`
   (netherite sword 7 + 1 = 8).
2. **Effects.** `EnchantmentDamage` reads the stack's `ItemEnchantments` and
   each enchantment's `minecraft:damage` effects from the registry the server
   synchronised (the enchantment registry is sent with its full definition,
   so datapack changes are seen). Effects **with requirements are skipped**.
   Unconditional `add`, `multiply`, `set` and `exponential` become steps,
   evaluated with the definition's own `LevelBasedValue` at the stack's level
   (above-maximum levels included); `all_of` is expanded.
3. **Unknown or random.** An unconditional `remove_binomial` (random) or an
   effect kind this code does not know makes the result unknown: vanilla's
   line stays unchanged, never a guess.
4. **Arithmetic.** `AttackDamageBonus.apply` runs the steps in order on one
   `float`, as the game does; the bonus is `total − base`. Values use
   vanilla's attribute format (`#.##`, `Locale.ROOT`), so 2.5 stays 2.5 and
   8 stays 8. A bonus that rounds to 0 keeps vanilla's line; a negative one
   shows as `8 - 1 = 7`.

Sharpness I–V (`add`, linear 1 + 0.5 per level above the first) therefore
gives +1, +1.5, +2, +2.5, +3; Sharpness IV on a netherite sword gives
`8 + 2.5 = 10.5`.

### 10.3 Implementation

- `ItemStackAttackDamageMixin` (T-3): a `@WrapOperation` on the
  `forEachModifier(EquipmentSlotGroup, TriConsumer)` call in
  `ItemStack.addAttributeTooltips`, wrapping the consumer so each modifier's
  display passes through `ItemTooltipLines.attributeDisplay`. For the base
  attack damage modifier with an unconditional bonus, that returns vanilla's
  own `Display.override(line)`; vanilla still writes headers, order and every
  other line. No line is added or removed.
- The line: `" " + translatable("qol_unified.feature.enhanced_item_tooltip.attack_damage",
  attribute name, base, bonus, total)` in vanilla's dark green; the bonus
  (`+ 2.5`) in blue, vanilla's own colour for a positive attribute bonus. The
  attribute name is vanilla's translation ("Attack Damage", "Dano de
  Ataque").
- The settings comparison now uses a worn netherite sword with Sharpness IV,
  Unbreaking III and Mending, and shows the main-hand block built by the same
  display code (vanilla: `8 Attack Damage`; QoL ON: the enhanced line).

### 10.4 Limitations

- Target-dependent bonuses (Smite, Bane of Arthropods, Impaling, datapack
  requirements of any kind, including non-target ones such as weather or
  chance) are left out; the line shows only what applies to every target.
- The base is the item's own damage, as vanilla's line shows it; Strength,
  Weakness and other attribute modifiers on the player are not included, so
  a `multiply` effect applies to that base only.
- The bonus is for a fully charged attack; vanilla scales it by the attack
  charge.
- Mace Density and Breach (`smash_damage_per_fallen_block`,
  `armor_effectiveness`) and other effect components are not attack damage
  and are not shown.
- Without a player (a tooltip with no world) vanilla shows the modifier
  alone; it is left unchanged.

### 10.5 Validation

- Unit tests `AttackDamageBonusTest`: unenchanted, Sharpness I–V, netherite
  Sharpness IV `8 + 2.5 = 10.5`, axe and wooden sword, levels 10 and 255,
  fractional values (0.5, 0.1, 0.33, rounding to nothing), order of add and
  multiply, set, the same effect twice, penalties, NaN and infinity;
  `ItemTooltipLinesTest.descriptor`.
- Game test `ItemTooltipGameTest.attackDamage()` with the real registry:
  Sharpness I–V on a diamond sword; netherite Sharpness IV; unenchanted;
  diamond axe Sharpness V; Smite V and Bane of Arthropods V (vanilla line);
  Sharpness X; dev datapack enchantments (`test_edge`: fractional add plus a
  conditional add left out; `test_multiplier`; `test_chance`,
  `remove_binomial`: vanilla line); mace with Density and Breach; F3+H (one
  identical line); the stack unchanged; the bonus's colour; the setting off
  (only the damage line differs) and the feature off. Screenshots
  `itemtooltip-11-…` to `itemtooltip-14-…`; the comparison in
  `settings-21d-enhanced_item_tooltip-comparison-qol-side`.
