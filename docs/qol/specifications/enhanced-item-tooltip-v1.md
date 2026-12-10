# Enhanced Item Tooltip V1 (FR1)

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).

**[Approved 2026-12-10]** Part of **FR1, Final QoL Refinements Before Feature
Freeze**, the last QoL refinement milestone the Product Owner approved before
the first-release feature freeze ([roadmap](../../../ROADMAP.md),
[release plan](../../development/release-plan.md)). §1 to §5 are the PO brief;
§6 to §9 record how it was implemented and checked.

Implementation status: **implemented 2026-12-10**; manual QA pending
(ET-01 to ET-06 in the [manual QA backlog](../../qa/pending-manual-tests.md)).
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
  books are covered. The enchanting table, anvil and other screens keep their
  own text.
- **ET-R8.** "Use Roman numerals" on: Roman numerals for both numbers;
  off: Arabic ("Unbreaking 3/3"). The format applies to these lines only.
- **ET-R9.** With "Show maximum enchantment levels" off, the line is vanilla's
  ("Unbreaking III", "Mending"), regardless of the numeral setting.
- **ET-R10.** Lines are built at the construction boundary, never by parsing
  translated text.

## 5. Out of scope

Other advanced-tooltip details, tooltip layout changes, other screens'
enchantment text.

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
- Screenshots: `client/fabric/build/run-gametest-itemtooltip/screenshots/`.

## 8. Limitations

- Mods that build enchantment lines without `ItemEnchantments.addToTooltip`
  (custom tooltips) are not changed.
- Tooltips shown before a world is loaded have no enchantment registry; they
  are not affected.

## 9. Open questions

None.
