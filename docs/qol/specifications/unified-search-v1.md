# Unified Search V1

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).
Written by US0 (2026-12-10), **approved by the Product Owner (PO) on
2026-12-10** together with all eleven decisions of §14 and the technical
refinements of the US0 review (§5.3 native results, §6.2 reload versus lazy
work, §9 host invalidation, §11.3 game tests, §11.4 JEI lifecycle).
**[Approved 2026-12-10]** unless a paragraph says otherwise.

| Milestone | Status |
| --- | --- |
| US0 Discovery and specification | **Completed and approved** 2026-12-10 |
| US1 Core (§6.1 fold, §5 matcher, §8 aliases, §9 snapshots, §13 corpus) | **Implemented** 2026-12-10, awaiting PO approval; Minecraft-free, not visible to players |
| US2 Integrations (adapters, Mixins, English names, feature, JEI) | **Pending** (needs its brief) |

Unified Search is **not a player-facing feature yet**: no adapter, Mixin,
feature registration or setting exists until US2. Evidence and
alternatives: [US0 discovery](../../discovery/unified-search-item-discovery.md)
(cited as "D§n").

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
- **Typos.** `elyrta` finds Elytra; `pederniera` finds Pederneira, but only
  when nothing else was found (§5.3). Terms of three characters or fewer are
  never fuzzy.
- **Strict parts stay strict.** `#tag`, `namespace:path` and JEI prefixes
  are passed to the host unchanged and never fuzzy-matched.
- **No result.** If neither the host nor Unified finds anything, the
  interface shows its normal empty state.
- **Disabled.** With the feature off, every interface behaves exactly as
  without Unified, JEI included (§11.4).

## 4. Query semantics per interface

### 4.1 Creative inventory (D§3)

| Raw query | Native handling (unchanged) | Unified |
| --- | --- | --- |
| empty | tab items | nothing |
| starts with `#` | tag search | nothing (strict; the matcher is not called) |
| contains `:` | identifier search | nothing (strict; the matcher is not called) |
| other text | whole-text substring of tooltip lines | strong matches always; fuzzy only if native and strong are both empty (§5.3) |

Adapter order of work (refinement approved 2026-12-10): run the native
search; run Unified strong matching; keep the native results first in
native order; append the Unified matches that are not already present
(compared by the adapter's host-entry identity, never by item id), ranked
(§5.4); call the matcher with `hostHasResults = true` whenever the native
list is not empty, so fuzzy matching runs only when both are empty. Fuzzy
matching never removes or reorders native results.

### 4.2 Recipe book (D§4)

| Raw query | Native | Unified |
| --- | --- | --- |
| empty | no filter | nothing |
| contains `:` | identifier search | nothing |
| other text | substring of result tooltip lines | matcher over the eligible collections' result items |

The matching set becomes native set ∪ Unified set; vanilla then applies the
tab's known collections, `hasAnySelected`, the craftable filter and its own
order. Unified never changes which collections exist, their order or the
easter egg in `checkSearchStringUpdate`.

**Eligibility contract (refinement approved 2026-12-10).** The adapter
passes the matcher an eligibility predicate over snapshot positions: a
position is eligible only when vanilla could show that collection now (known
recipe, `hasAnySelected`, and the craftable filter when it is on). Only
eligible entries match, and only they decide whether the fuzzy fallback
runs; `hostHasResults` is computed over the same eligible set. So an
unknown or filtered recipe can neither appear nor suppress a relevant fuzzy
result, and the craftable filter keeps working. The snapshot may contain
every collection of the tab; eligibility changes do not require a rebuild.

### 4.3 JEI (D§6)

US2 registers, through `IModPlugin.registerIngredientAliases`, for every
item stack JEI lists: its English name (only when the active language is not
English) and its curated aliases for the active language plus
language-neutral aliases (`AliasCatalog.aliasesFor`). JEI's tokenizer,
prefixes (`@ # $ % ^ &`), quotes, negation, OR, ordering and options are
untouched; JEI's own `searchIngredientAliases` option can turn the aliases
off. If JEI is absent, the plugin class is never loaded. The Unified fuzzy
matcher is never used inside JEI.

### 4.4 What Unified may normalize

Only the ordinary text of §4.1/§4.2 (the whole query when no native
operator applies). Never: a `#` term, a query containing `:`, JEI
input, quoted or escaped text in any host. The adapter classifies the query
(US2); the core (`ItemQuery`) receives only ordinary text and has no query
syntax of its own.

## 5. Matching and ranking

Implemented by `ItemMatcher` (US1).

### 5.1 Fields per entry

`local` (active-language item name; the hover name too when it differs:
a renamed item), `english` (English item name, absent with English active or
without an English translation), `aliases` (for the item id and the active
language, then neutral ones). A field equal to an earlier one (same folded
and lower-case text) is dropped; empty fields are skipped. The item id is
kept on the entry for alias lookup and diagnostics but is **not** a
searchable field: identifiers stay with the host's `:` syntax (Q-USR5).

### 5.2 Strong tiers

The query is split into terms on Unicode whitespace (§6.1). An entry
matches strongly if **every** term matches some field (different terms may
match different fields: `picareta diamond`); its tier is the weakest term's
tier:

| Tier | Term matches |
| --- | --- |
| T1 exact | a whole field (`elytra` = English `Elytra`; `isqueiro` = alias) |
| T2 word prefix | the text of a field at its start or right after a word separator (`elitro` → `Élitros`; `flint` → `Flint and Steel`) |
| T3 substring | anywhere in a field (`itros`) |

Per term, the best match over all fields counts, comparing first the
lower-case form with diacritics (`SearchFold.lowerCase`) and then the folded
form. An entry is **unfolded** when every term's best match needed no
folding. The English field and aliases are **not** ranked below the local
field.

### 5.3 Fuzzy fallback (D§11)

**Runs only when the host found nothing and no eligible entry matched
strongly**, judged over the whole eligible set, never per entry (Q-USR4;
the native-results condition is the PO's refinement of 2026-12-10). Then
each term without a strong match must be within the bound of a whole word
of some field (words split on space, `-`, `'`, `’`), using optimal string
alignment distance (insert, delete, substitute, adjacent swap), counted in
Unicode code points:

| Term length (code points) | Max edits |
| --- | --- |
| ≤ 3 | 0 (no fuzzy) |
| 4–7 | 1 |
| ≥ 8 | 2 |

Every term must still match, strongly or fuzzily; a short term that does
not match strongly makes the entry fail. No prefix-fuzzy. The computation is
bounded (`BoundedEditDistance`): length-difference rejection, a diagonal
band of width `2 × max + 1`, values capped at `max + 1`, and an early exit
once two consecutive rows exceed the bound (the adjacent swap reads two rows
back, so one row is not enough for OSA). It is checked against an
independent full-matrix oracle. Identifiers, tags and operators are never
fuzzy.

### 5.4 Ranking and determinism

The comparator (`SearchMatch.RANKING`), in order:

1. tier: T1, T2, T3, then fuzzy;
2. unfolded before folded;
3. fewer total edits (fuzzy only; strong matches have 0);
4. host order (snapshot position: search-tab index, recipe-tab order).

Host order is unique within a snapshot, so the order is total. Nothing
depends on hashing, time, randomness, threads or object identity; the same
inputs give the same results in the same order. The creative adapter uses
this ranking for its appended matches only; the recipe-book adapter uses
the match set and keeps vanilla's order.

## 6. Normalization and languages

### 6.1 Fold and tokens (D§9, BL-US2, Q-USR8)

One implementation for every Unified Client search, `SearchFold` in
`client/common` (`unified.client.text`), used by Search Core
(`SearchText.fold`, which delegates), Unified Settings
(`WorkspaceNavigation.normalize`, which delegates) and Unified Search:

1. NFD;
2. remove combining diacritics of U+0300–036F, U+1AB0–1AFF, U+1DC0–1DFF,
   U+20D0–20FF, U+FE20–FE2F only;
3. collapse Unicode whitespace and space separators (no-break space
   included) to one space and trim (Settings keeps its spacing as typed and
   only trims);
4. NFC;
5. lower case with `Locale.ROOT`;
6. **Hangul syllables written as conjoining jamo** (US1 refinement, see
   below).

`SearchFold.lowerCase` is the same without step 2 (for the unfolded
preference). ASCII text skips the Unicode steps.

**Korean.** Before US1 every search decomposed all text, so Hangul was
always compared as jamo and a syllable still being composed by an input
method (`다이아모` while typing `다이아몬드`) matched. NFC alone would have
recomposed it and broken that. Step 6 restores exactly the previous Korean
behaviour without touching the Japanese, Indic and Thai corrections (it
adds no mark). Complete syllables, syllable sequences, typed conjoining
jamo and an incomplete last syllable match as before; a final consonant that
will move to the next syllable (`남` while typing `나무`) and standalone
compatibility jamo (`ㅁ`) did not match before and still do not.

**Words and terms.** Query terms split on Unicode whitespace; repeated terms
count once; a term that folds to nothing (a lone diacritic) is dropped.
Field words split folded text on space, `-`, `'`, `’`.

**Limits (accepted policy, not linguistic truth).** No NFKC, transliteration,
stemming, phonetics or locale-specific case rules. Accent folding can merge
words (`Maçã` = `Maça`; ranked apart by the unfolded preference). `ł`, `ß`,
dotless `ı`, `ø` and Greek final `ς` are letters of their own. Edit
distance counts code points, not user-perceived characters. **Arabic** vowel
marks, shadda and hamza signs are outside the five blocks, so they are kept:
a query typed without them no longer finds the 10 of 1,658 Arabic item
names that carry harakat and the 414 that contain hamza-bearing letters
(`أخضر` is not found by `اخضر`), which the previous fold allowed. This
follows the approved block list; whether to add Arabic marks to it is
**[Open]** (Q-USR12, BL-US3).

### 6.2 Languages and when work happens

- Active language: the item name `Component` resolved as the game shows it.
- English: the item name's translation key resolved in an English map
  loaded with `ClientLanguage.loadFrom(resourceManager, ["en_us"], false)`
  (includes resource packs and mods), reduced to the keys of indexed items.
  Literal or argument-built names without an English key use the active
  string; renamed items keep their custom name as `local`.

Three kinds of work, kept apart (clarification approved 2026-12-10):

| Work | When | Cost |
| --- | --- | --- |
| English names and alias catalog | at each resource reload, **including the one during game start** and every language change | unmeasured; not zero startup cost |
| Per-host snapshot (prepare and fold every entry) | lazily, on the first plain-text query after the generation changed | unmeasured |
| Per query | each keystroke: prepare the query, one pass over the snapshot | unmeasured |

No claim of zero startup overhead is made; measurement waits for the
benchmark policy's conditions.

### 6.3 More languages (future)

Additional searchable languages (for example pt_PT for pt_BR players) are
**not** in V1; adding one later is a configuration of §6.2's loader, not a
redesign (Q-USR2).

## 7. Architecture

As implemented in US1 (Minecraft-free, ordinary JUnit) and planned for US2.
No new Gradle project; Search Core stays in `client/fabric` with the rest of
QoL; only the shared fold moved to `client/common`, which the Fabric client
already compiles and Settings already lives in.

| Unit | Package | Minecraft-free | Status | Responsibility |
| --- | --- | --- | --- | --- |
| `SearchFold` | `unified.client.text` (`client/common`) | yes | US1 | §6.1 fold for every search |
| `SearchText` (delegates), `SearchQuery`, `SearchableText` | `unified.qol.search` | yes | US1 (fold only) | existing Search Core contracts, unchanged |
| `ItemQuery` | `unified.qol.search.match` | yes | US1 | terms with lower-case and folded forms, fuzzy bound |
| `SearchField`, `SearchEntry<K>`, `FieldKind` | same | yes | US1 | immutable prepared fields; `K` is the adapter's host object |
| `SearchSnapshot<K>`, `SearchGeneration` | same | yes | US1 | immutable entries in host order; generation and staleness |
| `ItemMatcher`, `MatchTier`, `SearchMatch<K>`, `SearchResult<K>` | same | yes | US1 | §5 tiers, eligibility, native-aware fuzzy fallback, ranking |
| `BoundedEditDistance` | same | yes | US1 | bounded OSA, approved bounds |
| `AliasParser`, `AliasCatalog`, `AliasEntry`, `AliasCategory`, `AliasProblem` | `unified.qol.search.alias` | yes (Gson only) | US1 | §8 format, validation, immutable catalog |
| `UnifiedSearchFeature`, `UnifiedSearchSettings` | `unified.qol.feature.unifiedsearch` | no | US2 | feature lifecycle and descriptor |
| `ItemTerms`, `EnglishNames` | same | no | US2 | stack → fields; English map per reload |
| `CreativeSearchAdapter`, `RecipeBookSearchAdapter` | same | no | US2 | §4.1, §4.2 split and merge |
| `JeiAliasPlugin` | same (`jei_mod_plugin` entry point) | no | US2 | §4.3; loaded only by JEI |
| `CreativeSearchMixin`, `RecipeBookSearchMixin` | `unified.qol.mixin` | no | US2 | wrap the single `SearchTree.search` call in each screen with Mixin Extras `@WrapOperation` (Q-USR10) |

Core API for US2:

```java
SearchEntry<K> e = SearchEntry.of(host, itemId, localNames, englishOrNull,
        aliases.aliasesFor(itemId, language));
SearchSnapshot<K> s = SearchSnapshot.of(entries, generation);   // host order
if (!s.isCurrent(currentGeneration)) { /* rebuild */ }
SearchResult<K> r = ItemMatcher.search(s, ItemQuery.of(text),
        hostHasResults, eligiblePosition);                       // r.fuzzy()
```

Data flow: resource reload → `EnglishNames` + `AliasCatalog`, generation
`nextResources()` → first plain-text query on a host → `SearchSnapshot`
→ each keystroke: adapter classifies the query (§4) → native search →
`ItemMatcher.search` → merge per host rules.

## 8. Aliases

- Resources in the client JAR, under the QoL namespace like every QoL
  resource: `assets/qol_unified/search/aliases/<language>.json` and, if
  ever approved, `neutral.json` (US1 placed them there instead of the
  proposed `assets/unified_client/`, which holds no resources).
- Schema version 1:

  ```json
  {"schemaVersion": 1,
   "aliases": {"minecraft:flint_and_steel": [
     {"alias": "Isqueiro", "category": "historical", "source": "..."}]}}
  ```

  Keys: `alias` (required), `category` (required: `historical`,
  `regional`, `community`, `abbreviation`), `source` (required for
  `historical`). Recognizing a category does not approve publishing in it
  (Q-USR3).
- Keyed by item id (any namespace); several aliases per item and one alias
  for several items are allowed. An id of a mod that is not installed is
  valid and simply never looked up.
- **Validation policy** (`AliasParser`, every rejection reported, nothing
  dropped silently): the whole file is rejected when it is not strict JSON
  (a repeated key included), not an object, has another or no
  `schemaVersion`, no `aliases` object or an unknown top-level key; an item
  key is rejected when it is not a `namespace:path` identifier or its value
  is not an array; an entry is rejected for an unknown key, a missing or
  non-string `alias`/`category`, an unknown category, a blank, padded or
  control-character alias, an alias using host syntax (`:` or a leading
  `#`), a blank `source`, a `historical` alias without a source, or a
  repeated alias (folded) of the same item. Valid entries of the same file
  are kept. Game-data checks (`AliasParser.check`: an alias equal to the
  current name, an unknown `minecraft:` id) take that data as plain maps;
  unit tests run them on the shipped file with verified 26.3 fixture data.
- `AliasCatalog` is immutable; `aliasesFor(itemId, language)` returns the
  language's aliases then neutral ones, folded repeats once, in file order.
  A reload replaces the whole catalog.
- **Initial catalog (shipped):** pt_BR `Isqueiro` →
  `minecraft:flint_and_steel`, `historical`, source: official Minecraft
  1.8.9 pt_BR language file, key `item.flintAndSteel.name` (`Pederneira` by
  1.12.2; the exact version of the change is not pinned; E3). No other
  alias, no neutral file. `Pederneira` is not an alias: it is the current
  name.

## 9. Indexing and lifecycle

| Event | Effect |
| --- | --- |
| Resource reload (includes every language change) | rebuild `EnglishNames` and `AliasCatalog`; `generation.nextResources()`; existing snapshots become stale |
| The host's entries changed or may have changed (creative tab contents rebuilt, tags updated, recipe book refreshed) | `generation.nextHost()`; snapshot becomes stale |
| First plain-text query on a host with no current snapshot | build snapshot (synchronously on the render thread in V1, D§12) |
| Keystroke | match against the current snapshot only; no folding of entries |
| Eligibility change (recipe book craftable filter, tab switch within one list) | no rebuild; a new eligibility predicate (§4.2) |
| Feature disabled | adapters return native results; snapshots dropped |
| Disconnect / shutdown | snapshots dropped with their host |

**Host invalidation (refinement approved 2026-12-10).** Adapters do not
rely on a list's object identity to detect changes: Minecraft may reuse a
mutable list or rebuild equal content in the same object. They bump the host
generation from authoritative lifecycle events (the vanilla rebuild calls of
D§3/D§4) and may also invalidate explicitly. A size comparison alone is
never sufficient; a cheap content hash may add evidence but is not a
correctness guarantee. `SearchSnapshot.isCurrent(generation)` is the only
staleness test; a stale snapshot is never searched.

Snapshots and entries are immutable (input lists are copied; caller changes
do not reach them) and replaced whole. No persistent cache, no background
worker.

## 10. Configuration and Unified Settings

**[Approved 2026-12-10]** (Q-USR1, Q-USR9, Q-USR11), implemented in US2
with the existing QoL `FeatureDescriptor`; no new settings framework or file
(the feature's entry lives in `config/qol_unified/config.json` like every
QoL feature). Nothing of this exists in US1.

| Item | Decision |
| --- | --- |
| Id | `unified_search` |
| Name | "Unified Search" / "Busca Unificada" |
| Category | `inventory` |
| Default | ON |
| Apply mode | LIVE (hooks installed once, active only while enabled; Inventory Search precedent) [Proposed detail] |
| Maturity | STABLE after applicable QA |
| Settings in V1 | the enable switch only |
| Conflicts | none known; JEI is integrated, not a conflict |

Apply/Cancel follow the workspace's existing rules; a LIVE switch takes
effect on the next query (JEI: §11.4).

## 11. Compatibility

### 11.1 Other mods

- JEI absent: no JEI class is loaded. JEI present: aliases only (§4.3).
- Mods that also wrap the creative or recipe-book search call: Mixin Extras
  `@WrapOperation` (Q-USR10) chains with them; a `@Redirect` would
  conflict. Mod list to check in US2 manual QA.
- Modded items: covered if their mod provides `en_us` names and adds them to
  the search tab or recipe book.

### 11.2 Disabled feature

Identical to vanilla: no extra results, no snapshot kept.

### 11.3 Existing Search Core consumers

The fold change (§6.1) changes results of Unified Settings, Keyboard Map,
Sound Control, Enhanced Statistics and Inventory Search only for text with
marks outside the five blocks: Japanese voicing marks, Indic and Thai signs
(those searches become correct) and Arabic marks (§6.1 limits, Q-USR12).
Latin, Greek, Cyrillic and Korean results are unchanged. Query syntax,
tokenization, filtering, ordering, configuration and lifecycles of those
features are unchanged; none of them gains English names, aliases, fuzzy
matching or Unified ranking (Q-USR7).

Validation (resolved contradiction, approved 2026-12-10: US1 changes shipped
behaviour, so it runs targeted game tests although its new code needs no
game):

- every existing unit test passes unchanged; new unit tests cover the fold
  in both consumers' entry points;
- `:client:fabric:runGameTestInventorysearch` and
  `:client:fabric:runGameTestEnhancedstats` pass;
- `:client:fabric:runGameTestSettings` runs too, because it exercises the
  Settings search (accent-free query) that now uses the shared fold.

### 11.4 JEI lifecycle (US2 investigation, approved requirement)

Disabling Unified Search must also remove its influence on JEI results. US2
must determine, with evidence, whether JEI's public alias API supports
dynamic removal of registered aliases, refresh after a language change,
reload-based updates, re-registration when the feature is re-enabled,
Unified Settings' Apply/Cancel semantics, and correct behaviour after JEI's
own reloads. Live JEI behaviour is not claimed before that. If the public
API cannot follow the feature's lifecycle, US2 reports the evidence and the
alternatives (for example a reload or restart requirement, or deferring the
JEI integration) for a PO decision; US1 chose none of them.

## 12. Acceptance criteria

| # | Criterion | Milestone | Status |
| --- | --- | --- | --- |
| US-AC1 | §6.1 fold implemented for every consumer; §11.3 regression requirements met | US1 | Met (unit and game tests, US1 report) |
| US-AC2 | Matcher implements §5 tiers, native-aware fuzzy fallback, eligibility and determinism; every corpus case of §13 marked "unit" passes | US1 | Met |
| US-AC3 | Alias catalog format and validation (§8) with the initial entry | US1 | Met |
| US-AC4 | Core classes free of Minecraft and loader types | US1 | Met (imports: JDK, JSpecify, Gson, `SearchFold`) |
| US-AC5 | Creative and recipe-book adapters per §4.1, §4.2; native results unchanged in content and order | US2 | Pending |
| US-AC6 | Recipe availability, craftable filter and tab order unchanged (game test) | US2 | Pending |
| US-AC7 | English names follow resource packs and language changes; no stale results after a reload or host change (§9) | US2 | Pending |
| US-AC8 | Feature off ⇒ vanilla behaviour (game test), JEI included (§11.4) | US2 | Pending |
| US-AC9 | JEI present ⇒ aliases registered, JEI syntax intact; JEI absent ⇒ no JEI class loaded; §11.4 answered; or a documented PO decision to ship without JEI | US2 | Pending |
| US-AC10 | Translations en_us and pt_br for every new key; `verifyDist` passes with the new Mixins and entry point | US2 | Pending |
| US-AC11 | Manual QA cases of §16 recorded (pending until the PO runs them) | US2 | Pending |

## 13. Regression corpus and tests

### 13.1 Corpus format

Plain data in `client/fabric/src/test/resources/unified-search/corpus/`:
`cases.tsv` (one case per row: id, active language, query, expected kind
`strong`/`fuzzy`/`empty`, ids that must be included, order rule
`any`/`ordered`/`exact`, ids that must not appear, level `unit`/`game`,
note) and `names.tsv` (47 vanilla items in 9 languages, verified 26.3 names
picked by hand for these cases, plus the modded fixture item; not a copy of
Mojang language files). `UnifiedSearchCorpusTest` runs every `unit` case on
a snapshot built as the US2 adapter will (local name, English name unless
English is active, shipped aliases), host order = `names.tsv` order, native
results empty. `game` cases run in US2 on real assets.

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

### 13.3 US1 clarifications

Recorded in US1 from the approved rules (§5); no behaviour changed:

- **C05:** `elyrta` matches nothing strongly in the whole set, so the
  fallback is eligible; with any strong or native result it would not run.
- **C12:** Flint is T1 (its English name is exactly `flint`), Flint and
  Steel T2 (word prefix), so Flint ranks first although Flint and Steel is
  earlier in host order.
- **C15:** apple and mace are both T1 folded (host order), golden and
  enchanted golden apple T2 folded; no map; no fuzzy (strong results exist).
- **C16:** apple (T1 unfolded) before mace (T1 folded) before the T2
  apples: the unfolded preference applies within a tier only.
- **C36:** "deterministic order = host order" means tier first, host order
  within a tier: Torch (T1 English) first, then Redstone Torch and Soul Torch
  (T2) in host order.
- **C13, C14:** the core has no identifier or tag syntax; the adapter does
  not call it for such queries (§4.4). As unit evidence, `ItemMatcherTest`
  shows identifiers are not plain-text fields.
- **C40, C42** keep their game level; unit analogues cover eligibility
  (`ItemMatcherTest`) and language generations (`SearchSnapshotTest`).

### 13.4 Tests

- **US1 (done):** 35 `unit` corpus cases plus a case-id check; fold tests
  (Latin, Greek, Cyrillic, Turkish, Vietnamese, Japanese, Hindi, Thai,
  Korean, Arabic limit, canonical equivalence, whitespace, identifiers);
  Settings and Search Core consumer regressions; tiers, ranking and strict
  comparator order; native-results and strong-results suppression of the
  fallback; eligibility; multilingual fields; variants sharing an id;
  bounded OSA against an independent full-matrix oracle (exhaustive strings
  up to length 5 over three letters, 20,000 seeded random pairs including
  supplementary characters, band edges) and an unrestricted
  Damerau-Levenshtein oracle showing the OSA restriction; alias parsing,
  validation and the shipped file; snapshot immutability and generations;
  a deterministic 10,000-entry synthetic set (correctness, termination,
  stable order, no duplicates; no timing).
- **US1 results (2026-12-10):** `client/common` 54 and `client/fabric` 540
  unit tests pass (fresh runs; 10 and 71 of them new); the game tests
  `runGameTestInventorysearch`, `runGameTestEnhancedstats` and
  `runGameTestSettings` pass on their first run, one instance at a time with
  the 30 FPS cap; `collectJars`, `verifyDist` and `verifyDistNegative` pass
  (the client JAR contains the core classes and `pt_br.json`, no test or
  spike file, no new Mixin, entry point or dependency).
- **US2 (game tests, one instance, 30 FPS cap, existing gate):** creative
  search with the feature on and off, recipe book with filters, language
  switch, resource reload, host invalidation, modded fixture item, native
  syntax (`#`, `:`), `verifyDist`. JEI: a development-only game test with
  JEI on the development class path if feasible, else manual QA. Packaged
  smoke test through the existing `tests/packaged` harness.

## 14. Product Owner decisions

All eleven US0 decisions are **[Approved 2026-12-10]** (PO, US1 brief).
Registration, Settings, JEI and Mixin decisions are directions for US2 and
were not implemented in US1.

| Id | Question | Approved resolution | Applies in |
| --- | --- | --- | --- |
| Q-USR1 | Identity | id `unified_search`, "Unified Search" / "Busca Unificada", category `inventory` | US2 |
| Q-USR2 | Languages searched | the active Minecraft language plus English | US1 (fields), US2 (loading) |
| Q-USR3 | Alias sources | verified historical aliases; community aliases only when the PO approves each one; no bulk import of sibling-locale names, no speculative abbreviations | US1 (catalog) |
| Q-USR4 | Fuzzy policy | OSA, length bounds 0/1/2, fallback only (§5.3) | US1 |
| Q-USR5 | Identifier search | native identifier and structured syntax preserved; ids are not plain-text fields | US1, US2 |
| Q-USR6 | JEI scope | optional, through JEI's official alias API only | US2 |
| Q-USR7 | Inventory Search | only the normalization correction; no English names, aliases, fuzzy matching, ranking or operators | US1 |
| Q-USR8 | Shared fold | corrected for every existing consumer, Unified Settings included | US1 |
| Q-USR9 | Default and maturity | ON; STABLE after applicable QA | US2 |
| Q-USR10 | Mixin style | Mixin Extras `@WrapOperation` preferred for the vanilla adapters | US2 |
| Q-USR11 | Configuration | the enable switch only in V1 | US2 |

PO refinements of the US0 review, also approved 2026-12-10: fuzzy fallback
suppressed when the host has native results (§4.1, §5.3); recipe-book
eligibility (§4.2); host invalidation without relying on list identity
(§9); startup wording (§6.2); targeted game tests for the fold (§11.3); the
JEI lifecycle investigation (§11.4).

Raised by US1:

| Id | Question | Options | Recommendation | Blocks |
| --- | --- | --- | --- | --- |
| Q-USR12 **[Open]** | Arabic marks (BL-US3): the approved block list keeps Arabic harakat, shadda and hamza signs, so `اخضر` no longer finds `أخضر` (414 of 1,658 Arabic item names contain hamza-bearing letters; 10 carry harakat), which the old fold allowed | (a) keep the approved list (current); (b) also remove Arabic marks U+064B–U+065F and U+0670 (hamza-bearing letters then match their bare forms) | (b): these marks are optional in everyday Arabic typing, like Latin accents; small, testable change | Nothing in US2; should be settled before release |

Already decided elsewhere and not asked again: the official name, the
target interfaces, JEI optionality, Java 25, no native code, feature freeze
after Unified Search ([product brief](../product/unified-search.md)).

## 15. Implementation split: US1 and US2

**US1 — Unified Search Core (implemented 2026-12-10):** shared fold
(`SearchFold`) for every consumer, `ItemQuery`, `SearchEntry`,
`SearchSnapshot`, `SearchGeneration`, `ItemMatcher` with tiers,
eligibility and native-aware fuzzy fallback, `BoundedEditDistance`, alias
format, parser, validation and the initial catalog resource, the corpus and
the consumer regressions. Nothing is registered, wired or visible to
players.

**US2 — Unified Search Integrations (pending):** `EnglishNames` and
`ItemTerms` (resource reload, language changes), feature and descriptor
(§10), translations, the two Mixins (`@WrapOperation`) and adapters
honouring §4.1 (native first, dedupe by host identity, `hostHasResults`),
§4.2 (eligibility predicate) and §9 (host generation from lifecycle
events), loading the alias resources through the resource manager, the JEI
alias plugin and the §11.4 investigation, game tests (§13.4), packaging
contract and manual QA. Exit: US-AC5 to US-AC11. Neither milestone needs V1
(26.4); V1 later touches only the adapters and Mixins (D§14).

## 16. Manual QA

Cases US-01 to US-06 in the
[manual QA backlog](../../qa/pending-manual-tests.md#unified-search-unified_search-planned-us2):
blocked until US2 is implemented, then pending until the PO runs them.
