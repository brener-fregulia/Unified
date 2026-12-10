# Unified Search V1

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).
Written by US0 (2026-12-10). **Not implemented.** The name, purpose,
first-release integrations and architecture direction are **[Approved
2026-12-10]** ([product brief](../product/unified-search.md)); everything
else in this specification is **[Proposed]** until the Product Owner (PO)
approves it, in whole or per decision of §14. Evidence and alternatives:
[US0 discovery](../../discovery/unified-search-item-discovery.md) (cited as
"D§n").

## Contents

1. [Scope](#1-scope)
2. [Non-goals](#2-non-goals)
3. [Behaviour](#3-behaviour)
4. [Query semantics per interface](#4-query-semantics-per-interface)
5. [Matching and ranking](#5-matching-and-ranking)
6. [Normalization and languages](#6-normalization-and-languages)
7. [Architecture](#7-architecture)
8. [Aliases](#8-aliases)
9. [Indexing and lifecycle](#9-indexing-and-lifecycle)
10. [Configuration and Unified Settings](#10-configuration-and-unified-settings)
11. [Compatibility](#11-compatibility)
12. [Acceptance criteria](#12-acceptance-criteria)
13. [Regression corpus and tests](#13-regression-corpus-and-tests)
14. [Product Owner decisions](#14-product-owner-decisions)
15. [Implementation split: US1 and US2](#15-implementation-split-us1-and-us2)
16. [Manual QA](#16-manual-qa)

## 1. Scope

Unified Search improves item discovery in existing search interfaces. V1
(first release) covers:

| Interface | Required? |
| --- | --- |
| Vanilla creative inventory search tab | Yes |
| Vanilla recipe book search (crafting table, inventory, furnaces and other recipe-book screens) | Yes |
| JEI ingredient list search | Optional, only through JEI's public alias API (§4.3), only if JEI is installed |

Capabilities in every supported interface: the active language and English
names, accent- and case-insensitive matching for Latin, Greek and Cyrillic
text, curated aliases, conservative typo tolerance (vanilla interfaces
only), identifiers where the host already supports them. The native search
keeps working exactly as before; Unified only **adds** matches.

## 2. Non-goals

- Replacing or reordering vanilla's own results; new query operators;
  changing recipe availability or the craftable filter.
- Searching ingredients in the recipe book (vanilla indexes results only).
- Fuzzy matching, folding or ranking **inside JEI** (deferred, D§6.4 J2).
- REI, EMI or other integrations (US3+).
- More than two searchable languages; user-defined aliases; resource-pack
  alias overrides; persistent caches.
- Inventory Search changes beyond the shared-fold fix (§11.3, Q-USR7).
- Any network access, native code, new dependency or new Gradle project.

## 3. Behaviour

- **Active language plus English.** A query matches an item's name in the
  active game language **or** its English name. With English active, only
  one language is indexed. The interface language never changes.
- **Accents and case.** `elitro` finds `Élitros`; `BALDE DE AGUA` finds
  `Balde de Água`. Displayed names are never altered.
- **Aliases.** `isqueiro` finds Flint and Steel (verified historical pt_BR
  name, D§10).
- **Typos.** `elyrta` finds Elytra; `pederniera` finds Pederneira. Short
  queries (≤3 letters) are never fuzzy.
- **Strict parts stay strict.** `#tag`, `namespace:path` and JEI prefixes
  are passed to the host unchanged and never fuzzy-matched.
- **No result.** If neither the host nor Unified finds anything, the
  interface shows its normal empty state.
- **Disabled.** With the feature off, every interface behaves exactly as
  without Unified.

## 4. Query semantics per interface

### 4.1 Creative inventory (D§3)

| Raw query | Native handling (unchanged) | Unified |
| --- | --- | --- |
| empty | tab items | nothing |
| starts with `#` | tag search | nothing (strict) |
| contains `:` | identifier search | nothing (strict) |
| other text | whole-text substring of tooltip lines | runs the matcher on the text (§5) |

Result list = native results in native order, then Unified-only matches
(not already present, compared by stack identity in the search-tab list)
in Unified rank order (§5.3), ties broken by search-tab order.

### 4.2 Recipe book (D§4)

| Raw query | Native | Unified |
| --- | --- | --- |
| empty | no filter | nothing |
| contains `:` | identifier search | nothing |
| other text | substring of result tooltip lines | matcher over each collection's result items |

The matching set becomes native set ∪ Unified set; vanilla then applies the
tab's known collections, `hasAnySelected`, the craftable filter and its own
order. Unified never changes which collections exist, their order or the
easter egg in `checkSearchStringUpdate`.

### 4.3 JEI (D§6)

US2 registers, through `IModPlugin.registerIngredientAliases`, for every
item stack JEI lists: its English name (only when the active language is not
English) and its curated aliases for the active language plus
language-neutral aliases. JEI's tokenizer, prefixes (`@ # $ % ^ &`),
quotes, negation, OR, ordering and options are untouched; JEI's own
`searchIngredientAliases` option can turn the aliases off. If JEI is
absent, the plugin class is never loaded.

### 4.4 What Unified may normalize

Only the ordinary text of §4.1/§4.2 (the whole query when no native
operator applies). Never: a `#` term, a query containing `:`, JEI
input, quoted or escaped text in any host.

## 5. Matching and ranking

### 5.1 Fields per entry

`local` (active-language item name; the hover name too when renamed),
`english` (English item name, absent with English active), `aliases`
(folded, for the item id and active language plus neutral), `id` (exact
string, strict). All folded with §6.1 except `id`.

### 5.2 Strong tiers

A query is split into terms (§6.1). An entry matches strongly if **every**
term matches some field (`local`, `english`, an alias); its tier is the
weakest term's tier:

| Tier | Term matches |
| --- | --- |
| T1 exact | a whole field, folded (`elytra` = English `elytra`; `isqueiro` = alias) |
| T2 word prefix | the start of a word in a field (`elitro` → `elitros`) |
| T3 substring | anywhere in a field (`itros`) |

Within a tier, a match against the unfolded lower-case form ranks above a
folded-only match (so `maçã` ranks apple above mace). The English field and
aliases are **not** ranked below the local field.

### 5.3 Fuzzy fallback (D§11)

Runs only when no entry matches strongly. Each term without a strong match
must be within the bound of a whole word of some field, using optimal
string alignment distance (insert, delete, substitute, adjacent swap):

| Term length (code points) | Max edits |
| --- | --- |
| ≤ 3 | 0 (no fuzzy) |
| 4–7 | 1 |
| ≥ 8 | 2 |

Fuzzy entries rank below all strong entries (only reachable when there are
none), by total edits, then host order. The distance computation is
bounded (early exit on length difference and on a row minimum above the
bound). Identifiers, tags and operators are never fuzzy.

### 5.4 Determinism

Same inputs (host list, language data, aliases, query) → same results in
the same order. No randomness, no time dependence; ties end in host order
(search-tab index; recipe-tab order).

## 6. Normalization and languages

### 6.1 Fold and tokens (D§9)

- Fold: NFD → remove combining diacritics only (U+0300–036F, U+1AB0–1AFF,
  U+1DC0–1DFF, U+20D0–20FF, U+FE20–FE2F) → collapse Unicode whitespace
  (including no-break space) → NFC → lower-case `Locale.ROOT`.
- Words for prefix and fuzzy matching: split folded text on spaces, `-`,
  `'` and `’`. Query terms split on spaces only (as `SearchQuery` does).
- No NFKC, no locale-specific case mapping, no stemming, no transliteration
  between scripts. Limitations of D§9 are accepted.

### 6.2 Languages

- Active language: the item name `Component` resolved as the game shows it.
- English: the item name's translation key resolved in an English map
  loaded with `ClientLanguage.loadFrom(resourceManager, ["en_us"], false)`
  on each resource reload (includes resource packs and mods), reduced to
  the keys of indexed items. Literal or argument-built names without an
  English key use the active string; renamed items keep their custom name
  as `local`.

### 6.3 More languages (future)

Additional searchable languages (for example pt_PT for pt_BR players) are
**not** in V1; adding one later is a configuration of §6.2's loader, not a
redesign (Q-USR2).

## 7. Architecture

Packages **[Proposed]** (no new Gradle project; `client/fabric` like the
rest of QoL; the Minecraft-free part could later move to `client/common`
with R4):

| Unit | Package | Minecraft-free | Responsibility |
| --- | --- | --- | --- |
| `SearchText` (changed) | `unified.qol.search` | yes | §6.1 fold |
| `SearchQuery`, `SearchableText` (kept) | same | yes | existing contracts unchanged |
| `MatchTier`, `ItemMatcher`, `MatchResult` | `unified.qol.search.match` | yes | §5 tiers, fuzzy fallback, ordering |
| `BoundedEditDistance` | same | yes | OSA with bound and early exit |
| `AliasCatalog`, `AliasParser` | `unified.qol.search.alias` | yes | §8 load, validate, look up by id and language |
| `SearchEntry`, `SearchSnapshot` | `unified.qol.search.match` | yes | immutable prepared fields per host entry, generation |
| `UnifiedSearchFeature`, `UnifiedSearchSettings` | `unified.qol.feature.unifiedsearch` | no | feature lifecycle and descriptor |
| `ItemTerms`, `EnglishNames` | same | no | stack → fields; English map per reload |
| `CreativeSearchAdapter`, `RecipeBookSearchAdapter` | same | no | §4.1, §4.2 split and merge |
| `JeiAliasPlugin` | same (`jei_mod_plugin` entry point) | no | §4.3; loaded only by JEI |
| `CreativeSearchMixin`, `RecipeBookSearchMixin` | `unified.qol.mixin` | no | wrap the single `SearchTree.search` call in each screen |

Data flow: resource reload → `EnglishNames` + `AliasCatalog` (language
generation N) → first plain-text query on a host → `SearchSnapshot` (host
list, N) → each keystroke: adapter classifies the query (§4) →
`ItemMatcher` → merge per host rules.

## 8. Aliases

- Resources in the client JAR: `assets/unified_client/search/aliases/<language>.json`
  and `neutral.json` (exact path final in US1).
- Format: `{"schemaVersion": 1, "aliases": {"minecraft:flint_and_steel":
  [{"alias": "isqueiro", "category": "historical", "source": "pt_BR 1.8.9
  item.flintAndSteel.name"}]}}`. Categories: `historical` (source
  required), `regional`, `community`, `abbreviation`.
- Keyed by item id (any namespace); several aliases per item and one alias
  for several items are allowed. Unknown ids at run time are ignored
  (modded items not installed); `minecraft:` ids are validated in tests.
- Validation (unit test, build fails): JSON shape, blank or duplicate
  aliases, an alias equal to the item's current name in that language, a
  `historical` alias without a source, an unknown `minecraft:` id.
- Initial catalog (US1, small, for the corpus): pt_BR `isqueiro` →
  `minecraft:flint_and_steel` (historical, verified). Further entries only
  with a verifiable source or PO approval (Q-USR3).

## 9. Indexing and lifecycle

| Event | Effect |
| --- | --- |
| Resource reload (includes every language change) | rebuild `EnglishNames` and `AliasCatalog`; language generation +1; existing snapshots become stale |
| Vanilla rebuilds a host list (creative tab contents, tags update, recipe book refresh) | new list identity; snapshot becomes stale |
| First plain-text query on a host with no current snapshot | build snapshot (synchronously on the render thread in V1, D§12) |
| Keystroke | match against the current snapshot only; no folding of entries |
| Feature disabled | adapters return native results; snapshots dropped |
| Disconnect / shutdown | snapshots dropped with their host |

Snapshots are immutable and replaced atomically; a stale snapshot is never
used. No persistent cache, no startup work.

## 10. Configuration and Unified Settings

**[Proposed]**, using the existing QoL `FeatureDescriptor`; no new settings
framework or file (the feature's entry lives in
`config/qol_unified/config.json` like every QoL feature).

| Item | Proposal |
| --- | --- |
| Id | `unified_search` |
| Name | "Unified Search" / "Busca Unificada" |
| Category | `inventory` |
| Default | ON (Q-USR9) |
| Apply mode | LIVE (hooks installed once, active only while enabled; Inventory Search precedent) |
| Maturity | STABLE (Q-USR9) |
| Settings in V1 | none besides the switch (Q-USR11). Candidate later: "Search English names", "Typo tolerance", per-interface switches |
| Conflicts | none known; JEI is integrated, not a conflict |

Apply/Cancel follow the workspace's existing rules; a LIVE switch takes
effect on the next query.

## 11. Compatibility

### 11.1 Other mods

- JEI absent: no JEI class is loaded. JEI present: aliases only (§4.3).
- Mods that also wrap the creative or recipe-book search call: a
  `@WrapOperation`-style hook chains with them; a `@Redirect` would
  conflict. Mod list to check in US2 manual QA.
- Modded items: covered if their mod provides `en_us` names and adds them to
  the search tab or recipe book.

### 11.2 Disabled feature

Identical to vanilla: no extra results, no snapshot kept.

### 11.3 Existing Search Core consumers

The fold change (§6.1) changes results of Inventory Search, Sound Control,
Enhanced Statistics and Keyboard Map only for text whose marks are not
combining diacritics (Japanese voicing marks, Indic and Thai signs): those
searches become correct. Requirements:

- every existing unit test keeps passing unchanged;
- new tests: Latin, Greek, Cyrillic results unchanged; `タイヤ` no longer
  matches `ダイヤモンド`; Hindi pairs no longer collide; Korean still
  matches partially typed syllables;
- `runGameTestInventorysearch` and `runGameTestEnhancedstats` pass;
- the Settings workspace copy (`WorkspaceNavigation.normalize`) gets the
  same fix in US1 only if the PO approves (Q-USR8).

## 12. Acceptance criteria

| # | Criterion | Milestone |
| --- | --- | --- |
| US-AC1 | §6.1 fold implemented; §11.3 regression requirements met | US1 |
| US-AC2 | Matcher implements §5 tiers, fuzzy fallback and determinism; every corpus case of §13 marked "unit" passes | US1 |
| US-AC3 | Alias catalog format and validation (§8) with the initial entry | US1 |
| US-AC4 | Core classes free of Minecraft and loader types | US1 |
| US-AC5 | Creative and recipe-book adapters per §4.1, §4.2; native results unchanged in content and order | US2 |
| US-AC6 | Recipe availability, craftable filter and tab order unchanged (game test) | US2 |
| US-AC7 | English names follow resource packs and language changes; no stale results after a reload | US2 |
| US-AC8 | Feature off ⇒ vanilla behaviour (game test) | US2 |
| US-AC9 | JEI present ⇒ aliases registered, JEI syntax intact; JEI absent ⇒ no JEI class loaded; or a documented PO decision to ship without JEI | US2 |
| US-AC10 | Translations en_us and pt_br for every new key; `verifyDist` passes with the new Mixins and entry point | US2 |
| US-AC11 | Manual QA cases of §16 recorded (pending until the PO runs them) | US2 |

## 13. Regression corpus and tests

### 13.1 Corpus format

Plain data for JUnit (`client/fabric/src/test/resources/unified-search/corpus/`),
one case per row: id, active language, host, query, entries that must be
included (in order where it matters), entries that must not appear, tier,
level (`unit` or `game`). Unit fixtures use a small table of verified 26.3
names (the ids below) written into the test resources by hand, not a copy
of Mojang language files. Game cases run in a game test on the real
assets.

### 13.2 Cases

Names verified in 26.3 assets (D§5, D§9). "Lang" is the active language.

| Id | Lang | Query | Must include | Must not include | Tier / note | Level |
| --- | --- | --- | --- | --- | --- | --- |
| C01 | pt_br | `elytra` | elytra | — | T1 English | unit |
| C02 | pt_br | `élitros` | elytra | — | T1 local | unit |
| C03 | pt_br | `elitro` | elytra | — | T2 folded prefix | unit |
| C04 | pt_br | `ELITROS` | elytra | — | T1 case | unit |
| C05 | pt_br | `elyrta` | elytra | anything when a strong match exists | fuzzy, transposition | unit |
| C06 | pt_br | `eltyra` | elytra | — | fuzzy | unit |
| C07 | pt_br | `elytr` | elytra | powered_rail | T2, no prefix-fuzzy | unit |
| C08 | pt_br | `isqueiro` | flint_and_steel | — | T1 alias (historical) | unit |
| C09 | pt_br | `pederneira` | flint_and_steel | — | T1 local | unit |
| C10 | pt_br | `pederniera` | flint_and_steel | — | fuzzy | unit |
| C11 | pt_br | `pedrneira` | flint_and_steel | — | fuzzy, deletion | unit |
| C12 | pt_br | `flint` | flint_and_steel, flint | — | T2 English | unit |
| C13 | pt_br | `minecraft:elytra` | — (Unified adds nothing) | — | strict, host-native | game |
| C14 | pt_br | `#minecraft:logs` | — (host-native tag search) | — | strict | game |
| C15 | pt_br | `maca` | apple, golden_apple, enchanted_golden_apple, mace | any map | T1/T2 folded; no fuzzy | unit |
| C16 | pt_br | `maçã` | apple ranked before mace | — | unfolded before folded | unit |
| C17 | pt_br | `picareta diamante` | diamond_pickaxe | diamond_sword | two terms | unit |
| C18 | pt_br | `picareta diamnate` | diamond_pickaxe | — | fuzzy one term | unit |
| C19 | pt_br | `diamond pickaxe` | diamond_pickaxe | — | English multi-term | unit |
| C20 | pt_br | `picareta diamond` | diamond_pickaxe | — | mixed language | unit |
| C21 | pt_br | `cat` | cat_spawn_egg | bat_spawn_egg, cut_copper | short: substring only | unit |
| C22 | pt_br | `bwo` | — | bow | ≤3 letters: no fuzzy | unit |
| C23 | any | `xyzzy` | — (empty) | everything | no result | unit |
| C24 | pt_br | `copper` | copper items | hopper | strong ⇒ no fuzzy | unit |
| C25 | pt_br | `coper` | copper items | — | fuzzy | unit |
| C26 | en_us | `diamnod` | diamond items | — | fuzzy; English only indexed | unit |
| C27 | en_us | `totme` | totem_of_undying | boats | fuzzy 5 letters | unit |
| C28 | ja_jp | `タイヤ` | — | diamond items | fold keeps voicing marks | unit |
| C29 | ja_jp | `ダイヤ` | diamond items | — | T2/T3 | unit |
| C30 | ja_jp | `elytra` | elytra (エリトラ) | — | English under non-Latin | unit |
| C31 | ru_ru | `лед` | ice (Лёд) | — | ё folded | unit |
| C32 | el_gr | `ελυτρα` | elytra (Έλυτρα) | — | tonos folded | unit |
| C33 | hi_in | `काँच` | glass | shears | Indic signs kept | unit |
| C34 | tr_tr | `iksir` | potion (İksir) | — | dotted capital I | unit |
| C35 | pt_br | `  balde   de agua ` | water_bucket | — | whitespace | unit |
| C36 | pt_br | `torch` | torch, redstone_torch, soul_torch | — | deterministic order = host order | unit |
| C37 | pt_br | `livro encantado` | every enchanted book variant | — | variants share names | game |
| C38 | pt_br (modded test item `unified_test:test_gem`, English "Test Gem", pt_br "Gema de Teste") | `test gem` | that item | — | modded English | unit + game (dev fixture) |
| C39 | pt_br | same as C01 with the feature disabled | — (vanilla result: empty) | elytra | disabled = vanilla | game |
| C40 | pt_br | recipe book, "craftable only" on, `isqueiro` without materials | — | flint_and_steel | filter preserved | game |
| C41 | pt_br | recipe book, `elytra` | — (no recipe exists) | — | no recipe invented | game |
| C42 | pt_br → en_us switch | `pederneira` after switching to English | — (English only) | flint_and_steel | language change invalidates | game |

US1 may add cases; changing an expectation needs a note in the corpus and,
for behaviour changes, PO approval.

### 13.3 Tests

- **US1 (unit, no game):** fold (Latin, Greek, Cyrillic, Japanese, Hindi,
  Thai, Korean, whitespace, identifiers), tokenization, tiers, ordering and
  tie-breaks, bounded distance (including bound exits and transposition),
  fuzzy fallback activation, alias parsing and validation, snapshot
  generation and staleness, all "unit" corpus cases, existing Search Core
  tests unchanged. Functional bounded-behaviour tests (for example a
  10,000-entry synthetic list terminates and returns the same results twice)
  are allowed; they assert correctness, never time.
- **US2 (game tests, one instance, 30 FPS cap, existing gate):** creative
  search with the feature on and off, recipe book with filters, language
  switch, resource reload, modded fixture item, native syntax (`#`, `:`),
  `verifyDist`. JEI: a development-only game test with JEI on the
  development class path if feasible, else manual QA. Packaged smoke test
  through the existing `tests/packaged` harness.

## 14. Product Owner decisions

| Id | Question | Options | Recommendation | Blocks |
| --- | --- | --- | --- | --- |
| Q-USR1 | Identity | id `unified_search`, "Unified Search" / "Busca Unificada", category `inventory` | As proposed | US2 (US1 can start) |
| Q-USR2 | Languages searched | (a) active + English only; (b) configurable list; (c) all languages | (a) for V1: the approved minimum, smallest memory and noise | US1 |
| Q-USR3 | Alias sources and initial catalog | (a) verified historical only; (b) also sibling-locale names (pt_PT for pt_BR); (c) also community names with PO approval per entry | (a) plus (c) case by case; (b) later with §6.3 | US1 |
| Q-USR4 | Fuzzy policy | (a) OSA, bounds 0/1/2, fallback only (§5.3); (b) Levenshtein; (c) always-on fuzzy | (a): E2 evidence | US1 |
| Q-USR5 | Identifier search | (a) leave to native `:` syntax; (b) also match bare id paths in plain text | (a): vanilla already supports `:`; (b) adds noise | US2 |
| Q-USR6 | JEI scope | (a) alias API (English + curated aliases); (b) also search-storage replacement (folding, fuzzy); (c) no JEI in V1 | (a); ship without JEI only if US2 finds a blocker | US2 |
| Q-USR7 | Inventory Search adopting new rules (English names, aliases, fuzzy) | (a) not in V1 (only the fold fix); (b) in V1 | (a): feature freeze, smaller risk | US1 |
| Q-USR8 | Fix the shared fold for all consumers (D§9) | (a) fix Search Core and Settings' copy in US1; (b) new fold only for Unified Search; (c) leave as is | (a): a real defect in shipped features, low regression risk with §11.3 tests | US1 |
| Q-USR9 | Default and maturity | (a) ON, STABLE after QA; (b) OFF; (c) EXPERIMENTAL | (a): additive, no data risk; release needs its QA anyway | US2 |
| Q-USR10 | Mixin style | (a) Mixin Extras `@WrapOperation` (bundled with Fabric Loader, chains with other mods); (b) plain `@Redirect` | (a) if the PO accepts Mixin Extras as a platform library (no new dependency in the build file is expected, to be verified in US2) | US2 |
| Q-USR11 | Settings beyond the switch | (a) none in V1; (b) "Search English names" and "Typo tolerance" switches; (c) per-interface switches | (a): sensible defaults, less configuration | US2 |

Already decided elsewhere and not asked again: the official name, the
target interfaces, JEI optionality, Java 25, no native code, feature freeze
after Unified Search ([product brief](../product/unified-search.md)).

## 15. Implementation split: US1 and US2

**US1 — Unified Search Core** (no Minecraft code, no game launch needed):
corrected fold (if Q-USR8 a), tokenization, `ItemMatcher` with tiers and
fuzzy fallback, `BoundedEditDistance`, alias format, parser, validation and
initial catalog resource, `SearchEntry`/`SearchSnapshot` with generations,
the corpus "unit" cases, existing-consumer regression tests. Exit: US-AC1 to
US-AC4.

**US2 — Unified Search Integrations:** `EnglishNames` and `ItemTerms`,
feature and descriptor, translations, the two Mixins and adapters, JEI
plugin entry point, game tests and packaging contract, manual QA cases.
Exit: US-AC5 to US-AC11.

Why this boundary (same as the brief's, with one change): the alias
**resource file and loader** belong to US1 because validation is pure; only
the reload wiring (reading it from the resource manager) is US2.
Dependencies: US2 needs US1's matcher API; neither needs V1 (26.4). V1
later touches only the adapters and Mixins (D§14).

## 16. Manual QA

Cases US-01 to US-06 in the
[manual QA backlog](../../qa/pending-manual-tests.md#unified-search-unified_search-planned-us2):
pending until US2 is implemented and the PO runs them.
