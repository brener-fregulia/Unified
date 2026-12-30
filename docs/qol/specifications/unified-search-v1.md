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
| US1 Core (§6.1 fold, §5 matcher, §8 aliases, §9 snapshots, §13 corpus) | **Completed and approved** by the PO 2026-12-10 (US2 brief) |
| US2 Integrations (adapters, Mixins, English names, feature, Arabic fold) | **Implemented** 2026-12-10, awaiting PO approval and manual QA (§16); JEI part moved to RV3 |
| RV3 Recipe viewers (JEI, REI) | **Implemented** 2026-12-22 for Fabric 26.3 and 26.4 (§17); Q-USR13 **[Approved 2026-12-22]** |

Unified Search is **player-visible since US2** in the vanilla creative
inventory and recipe book (feature `unified_search`, on by default). Its
manual QA (US-01 to US-06) is pending: implemented is not homologated.
Evidence and alternatives: [US0 discovery](../../discovery/unified-search-item-discovery.md)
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
17. [Recipe viewers (RV3)](#17-recipe-viewers-rv3-2026-12-22)

## 1. Scope

Unified Search improves item discovery in existing search interfaces. V1
(first release) covers:

| Interface | Required? |
| --- | --- |
| Vanilla creative inventory search tab | Yes |
| Vanilla recipe book search (crafting table, inventory, furnaces and other recipe-book screens) | Yes |
| JEI and REI item search | Optional, only through their public APIs and only while installed (RV3, §17). EMI has no official 26.x build |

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
  **Revised 2026-12-10 (US2.1):** Inventory Search now reuses Unified
  Search's matching (§4.5).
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
  are passed to the host unchanged and never fuzzy-matched (US2: a query
  whose first non-blank character is `#`, or that contains `:`, is left to
  the host in both vanilla interfaces).
- **No result.** If neither the host nor Unified finds anything, the
  interface shows its normal empty state.
- **Disabled.** With the feature off, every interface behaves exactly as
  without Unified (game test C39). JEI is not touched by US2 at all (§11.4).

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

**As built (US2).** `CreativeSearchMixin` wraps, with Mixin Extras
`@WrapOperation`, the single `SearchTree.search(String)` call in
`CreativeModeInventoryScreen.refreshSearchResults` (verified in the 26.3
code: the creative name tree or, after a leading `#`, the tag tree). The
wrapper calls vanilla first with unchanged arguments, then
`CreativeSearchAdapter` classifies the raw search-box text
(`SearchQueries`: empty, blank, leading `#` or any `:` → vanilla's list is
returned as is, the matcher is not called) and appends Unified matches with
`ResultMerge`. Host entries are the `ItemStack` objects of the creative
search tab, the exact list vanilla's tree indexes (`List.copyOf` of the
search tab's display items, passed to
`SessionSearchTrees.updateCreativeTooltips`); vanilla returns those same
objects, so deduplication compares **object identity**: two enchanted books
or potions are equal-looking but distinct entries and both stay; an item id
or `ItemStack.equals` is never used. Limitation: an entry that is not in
the search tab (a stack only some other tab lists) is not searchable, as in
vanilla.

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

**As built (US2).** `RecipeBookSearchMixin` wraps the single
`SearchTree.search(String)` call in `RecipeBookComponent.updateCollections`
(verified in 26.3). At that call vanilla has taken the selected tab's
collections (`ClientRecipeBook.getCollection`) and removed those without a
recipe usable in this screen (`hasAnySelected`: for example 3×3 recipes in
the 2×2 inventory grid); the craftable filter is the method's second
argument and is applied by vanilla after the search. The wrapper reads both
with Mixin Extras `@Local` (the second `List` local and the second
`boolean` argument) and changes neither: a snapshot position is eligible
when its collection is in that list (identity) and, with the filter on,
`hasCraftable()`. `hostHasResults` is "vanilla's result contains an
eligible collection". Vanilla's result plus the eligible Unified matches
goes back to vanilla, which keeps its own order, tabs and filter; Unified's
ranking is not used here. Snapshot entries: one per distinct result item of
each collection (`RecipeDisplayEntry.resultItems` with
`SlotDisplayContext.fromLevel`, as vanilla's tree indexes results only), all
with the collection as host entry, so a collection matches when any of its
result items matches and appears once. The book holds only recipes the
server made known, so an unknown recipe is never in the snapshot; game test
evidence: §13.4. The leading-`#` rule applies here too (vanilla has no tag
search in the book; a `#` query is plain text to vanilla and left to it).

### 4.3 JEI (D§6)

**Superseded by RV3 ([§17](#17-recipe-viewers-rv3-2026-12-22)).** Aliases
cannot be removed or refreshed (§11.4), so they were never used. The US0
design below is kept as history.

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

### 4.5 Inventory Search (US2.1, Q-USR7 revised 2026-12-10)

Inventory Search (`inventory_search`) marks slots of open containers; since
US2.1 it reuses this specification's matcher, English names and aliases
through the shared `unified.qol.search.item` package. Plain text: V1's own
substring rule acts as the host's native result, Unified's strong matches
are added, and the fuzzy fallback runs only when both find nothing among the
screen's slots (the §4.1 rule, with slots instead of creative entries).
`#tag` and `namespace:path` queries are handled by Inventory Search itself,
strictly, with the creative inventory's conventions (`ItemQuerySyntax`).
Details, field width and tests:
[inventory-search-v1 §15.11](inventory-search-v1.md#1511-unified-search-matching-and-adaptive-width-us21-2026-12-10).
The two features are independent: each retains the shared data while
enabled (§9).

### 4.6 Enhanced Statistics (ES2, 2026-12-15)

Enhanced Statistics' search box uses the same matcher while Unified Search is
on, in every tab: names in the active language and English, the item aliases of
§8 on the Items tab only, stable identifiers (`namespace:path`, strict),
registry tags on the Items tab (`#tag`, strict), accents, case, any word order
and the conservative fuzzy fallback of §5.3, judged over the rows the tab's
filters allow. It narrows rows and never reorders them. With Unified Search off
the tab keeps its basic search. Details and limits (no aliases for statistics or
entities): [enhanced-statistics-v1.md](enhanced-statistics-v1.md) §16.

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
   U+20D0–20FF, U+FE20–FE2F, and the optional Arabic marks U+064B–0655 and
   U+0670 (US2, Q-USR12, below);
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

**Arabic (US2, Q-USR12, BL-US3).** The US1 list kept every Arabic mark,
so `اخضر` no longer found `أخضر`, which the pre-US1 fold allowed. US2
removes exactly the marks that are optional in everyday typing, chosen from
their Unicode names and decompositions, not the whole proposed range:

| Code points | Unicode names | Removed? | Why |
| --- | --- | --- | --- |
| U+064B–0652 | fathatan, dammatan, kasratan, fatha, damma, kasra, shadda, sukun | yes | vowel, nunation and gemination marks, normally omitted when typing |
| U+0653–0655 | maddah above, hamza above, hamza below | yes | the parts NFD splits off `آ أ إ ؤ ئ` (and Persian/Urdu `ۀ ۂ ۓ`); typing the bare letter is the usual spelling variant |
| U+0670 | superscript alef | yes | a vowel mark like the harakat |
| U+0656–065F | subscript alef, inverted damma, noon ghunna mark, zwarakay, small-v signs, dot below, reversed damma, fatha with two dots, wavy hamza below | **no** | signs of other languages written in Arabic script (Kashmiri, Pashto, …), some of them part of a letter; used by no Minecraft 26.3 language |
| U+0621 hamza, U+0640 tatweel, U+0671 alef wasla, U+0629 teh marbuta, U+0649 alef maksura | letters and the kashida | **no** | letters (or a typographic sign), not marks |

Evidence (US2, 26.3 language files, every `item.minecraft.*` and
`block.minecraft.*` key): ar_sa has 2,807 such names, 950 with a
hamza- or madda-bearing letter (`أ` 864, `ؤ` 42, `ئ` 39, `إ` 19, `آ` 4)
and 53 with harakat, shadda or superscript alef; fa_ir has 397 and 52;
zlm_arab (Jawi) 32 and 0. No other 26.3 language uses U+0600–06FF marks.
With the new policy **no two item or block names of ar_sa or zlm_arab fold
to the same text**; in fa_ir the only new equality is `پر` (feather) with
`پُر` ("full", the bundle tooltip `item.minecraft.bundle.full`, not an
item name). Recall restored: `اخضر` finds `أخضر`, `اليترا` finds
`إليترا` (Elytra), `مسمد` finds `مسمِّد` (Composter); the reverse works too
(`أبيض` finds the bare spelling `زجاج ابيض` of White Stained Glass).
Kept limits: teh marbuta, alef maksura and Persian or Urdu letters are not
folded (`تفاحه` is not `تفاحة`; the fuzzy fallback still finds it with one
edit, C47); a standalone hamza `ء` is a letter and is kept.

**Limits (accepted policy, not linguistic truth).** No NFKC, transliteration,
stemming, phonetics or locale-specific case rules. Accent folding can merge
words (`Maçã` = `Maça`, `پر` = `پُر`; ranked apart by the unfolded
preference). `ł`, `ß`, dotless `ı`, `ø` and Greek final `ς` are letters of
their own. Edit distance counts code points, not user-perceived
characters.

### 6.2 Languages and when work happens

- Active language: the stack's hover name as the game shows it (a custom
  name or written book title when present) and its item name when that
  differs (`ItemTerms`); formatting codes stripped.
- English (`EnglishNames`, US2): the item name `Component`
  (`ItemStack.getItemName()`, never a custom name) resolved against the
  English table built by `ClientLanguage.loadFrom(resourceManager,
  ["en_us"], false)`, the same call and pack order the game uses for its
  own language, so vanilla, mod and resource-pack translations are included
  and a resource pack's override wins (game test). The active `Language`
  instance is never replaced and no stack is changed. The table is the full
  English map (not reduced to item keys: the indexed items are only known
  per host, later), held only while the feature is on and the active
  language is not English (or not available, where the game itself shows
  English). Its memory cost is that of the game's own language table and
  is not measured.

  **Dynamic names (US2 audit).** In 26.3 an item's name is its
  `ITEM_NAME` component unless the item class overrides `getName`; the
  overrides are potions and tipped arrows (`PotionContents.getName`, a key
  without arguments), shields with a base colour, the lodestone compass
  (keys without arguments) and the named player head (a key with the
  player name as argument). `EnglishNames` resolves translation keys
  without arguments and literal text, with their siblings: plain items,
  blocks, potions, splash and lingering potions, tipped arrows, coloured
  shields and the lodestone compass get English names. Not rebuilt, so
  searched by their active-language names only: names with arguments
  (named player heads), templates containing `%`, missing keys without a
  fallback, and score, selector, key-bind or NBT contents. Banners,
  enchanted books and written books: their name is the item's (`Banner`,
  `Enchanted Book`, `Written Book`); patterns, enchantments and titles are
  tooltip lines or custom names that vanilla's own search covers; a
  written book's title or a renamed item's custom name is a `local` field
  only.

Three kinds of work, kept apart (clarification approved 2026-12-10):

| Work | When | Cost |
| --- | --- | --- |
| English names and alias catalog | at each resource reload, **including the one during game start** and every language change, while the feature is on (US2: also on the first search after the feature is turned on; US2.1: while Unified Search or Inventory Search is on, both on by default) | unmeasured; not zero startup cost |
| Per-host snapshot (prepare and fold every entry) | lazily, on the first plain-text query after the generation changed | unmeasured |
| Per query | each keystroke: prepare the query, one pass over the snapshot | unmeasured |

No claim of zero startup overhead is made; measurement waits for the
benchmark policy's conditions.

### 6.3 More languages (future)

Additional searchable languages (for example pt_PT for pt_BR players) are
**not** in V1; adding one later is a configuration of §6.2's loader, not a
redesign (Q-USR2).

## 7. Architecture

As implemented in US1 (Minecraft-free, ordinary JUnit) and US2. No new
Gradle project, dependency or Mixin configuration; Search Core stays in `client/fabric` with the rest of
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
| `UnifiedSearchFeature`, `UnifiedSearchSettings` | `unified.qol.feature.unifiedsearch` | no | US2 | feature lifecycle (LIVE flag; switching invalidates) and descriptor |
| `ItemSearchResources` (US2: `UnifiedSearchResources`), `SearchLanguage` | `unified.qol.search.item` since US2.1 (shared, owned by no feature) | no | US2, US2.1 | reload listener `qol_unified:item_search` (`ResourceLoader`, after `LANGUAGES`), client tag event, generation, English table and alias catalog; retained by each enabled feature that searches items |
| `EnglishNames`, `ItemTerms`, `ItemQuerySyntax` (US2: `SearchQueries`) | same | `ItemQuerySyntax` yes | US2, US2.1 | English name of a `Component`; stack → `SearchEntry`; plain / identifier / tag classification and strict id matching |
| `HostEntries` | `unified.qol.feature.unifiedsearch` | no | US2.1 | creative stacks and recipe results → entries (split from `ItemTerms`) |
| `SearchHost`, `SearchHosts`, `UnifiedSearchTrees` | same | `SearchHost` yes | US2 | per-host generation and lazy snapshot; the two hosts of one connection, attached to its `SessionSearchTrees` |
| `SearchQueries`, `ResultMerge` | same | yes | US2 | §4.4 classification; identity merge after the host's results |
| `CreativeSearchAdapter`, `RecipeBookSearchAdapter`, `SearchFailures` | same | no | US2 | §4.1, §4.2; a failure is logged once per host and leaves vanilla's result |
| `CreativeSearchMixin`, `RecipeBookSearchMixin` | `unified.qol.mixin` | no | US2 | wrap the single `SearchTree.search` call in each screen with Mixin Extras `@WrapOperation` (Q-USR10) |
| `SessionSearchTreesMixin` | same | no | US2 | host events: `@Inject` at the head of `updateCreativeTooltips` and `updateRecipes`; adds the hosts to the connection's search trees |
| `JeiAliasPlugin` | — | — | **not built** | replaced by RV3's adapters (§17) |

Core API for US2:

```java
SearchEntry<K> e = SearchEntry.of(host, itemId, localNames, englishOrNull,
        aliases.aliasesFor(itemId, language));
SearchSnapshot<K> s = SearchSnapshot.of(entries, generation);   // host order
if (!s.isCurrent(currentGeneration)) { /* rebuild */ }
SearchResult<K> r = ItemMatcher.search(s, ItemQuery.of(text),
        hostHasResults, eligiblePosition);                       // r.fuzzy()
```

Data flow (US2): resource reload → resource generation + 1, then (feature
on) `EnglishNames` + `AliasCatalog` → host event (`updateCreativeTooltips`,
`updateRecipes`) → host generation + 1 → first plain-text query on that
host → `SearchSnapshot` for (resource, host) generation → each keystroke:
native search → adapter classifies the query (§4) → `ItemMatcher.search`
→ merge per host rules. Mixin Extras is the copy bundled with Fabric Loader
0.20.1 (0.5.5 in the development runtime), already used by other QoL
Mixins; no dependency was added.

## 8. Aliases

- Resources in the client JAR, under the QoL namespace like every QoL
  resource: `assets/qol_unified/search/aliases/<language>.json` and, if
  ever approved, `neutral.json` (US1 placed them there instead of the
  proposed `assets/unified_client/`, which holds no resources).
- **Loading (US2).** Read from the mod's own JAR through the class path
  (`Class.getResourceAsStream`), not through the resource manager, so a
  resource pack **cannot** add, replace or remove aliases (resource-pack
  alias overrides are outside V1, §2), while resource-pack overrides of
  item **translations** are honoured (§6.2). At each resource reload while
  the feature is on (and on the first search after it is turned on), the
  active language's file and `neutral.json` are parsed, if present; the
  language code must match `[a-z0-9_]{1,32}` or no file is read. Problems
  are logged once per load as a warning with the feature id and the
  rejected locations; valid entries are kept; an unreadable file means no
  aliases from it. Vanilla search is never affected.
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
| Event (26.3, as built in US2) | Effect |
| --- | --- |
| Client resource reload: game start, F3+T, resource pack change, language change (`LanguageSelectScreen` calls `reloadResourcePacks`) | `UnifiedSearchResources` reload listener (after the game's `LANGUAGES` listener): resource generation + 1, language data dropped and, feature on, reloaded; every snapshot is stale |
| Creative search tab rebuilt (`CreativeModeInventoryScreen.tryRebuildTabContents`: first open, feature flags, operator tab or permission changes) | `SessionSearchTrees.updateCreativeTooltips` → creative host generation + 1, new entry list |
| Recipe book rebuilt (`ClientPacketListener.refreshRecipeBook`: join, recipes added or removed, book settings) | `SessionSearchTrees.updateRecipes` → recipe host generation + 1, new collection list |
| Tags updated (`handleUpdateTags`) | nothing: tags are not searched by Unified, and the creative name tree keeps its list |
| First plain-text query on a host with no current snapshot | build snapshot synchronously on the render thread (D§12) |
| Keystroke | match against the current snapshot only; no folding of entries |
| Eligibility change (recipe book craftable filter, tab, grid size) | no rebuild; a new eligibility predicate per search (§4.2) |
| Feature disabled or enabled (Settings, LIVE) | resource generation + 1, the current connection's snapshots dropped; while off the adapters return vanilla's result without calling the matcher. US2.1: the shared data is retained while Unified Search or Inventory Search is on and dropped only when neither is |
| Client tags synchronised (US2.1, `CommonLifecycleEvents.TAGS_LOADED`, client side) | generation + 1 (Inventory Search reads tags again) |
| Disconnect / client shutdown | the hosts live in the connection's `SessionSearchTrees` and are dropped with it; nothing persists |

Every event above runs on the render thread (packet handlers are
re-dispatched there; the reload listener's apply step runs there), as do
both searches, so no lock, worker or asynchronous build is used. Vanilla
builds its own trees on a background executor from the same immutable
lists; Unified reads only those lists and its own data.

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
QoL feature). Implemented in US2 (`UnifiedSearchSettings`,
`Features`, translation keys `qol_unified.feature.unified_search.name`,
`.description`, `.note` in en_us and pt_br).

| Item | Decision |
| --- | --- |
| Id | `unified_search` |
| Name | "Unified Search" / "Busca Unificada" |
| Category | `inventory` (Q-USR1); **`search`** ("Search" / "Busca") since US2.2 [Approved 2026-12-10, PO brief], shared with Inventory Search; id, configuration and saved choice unchanged |
| Default | ON |
| Apply mode | LIVE (hooks installed once, active only while enabled; Inventory Search precedent; implemented US2) |
| Maturity | STABLE after applicable QA. In code the feature declares `FeatureMaturity.STABLE`, the only maturity under which a default-ON feature runs (`EXPERIMENTAL` runs only behind the global experimental switch); like every QoL feature before its manual QA, its **PO homologation is pending** (US-01 to US-06) and is recorded in the documentation, not in the enum |
| Settings in V1 | the enable switch only |
| Conflicts | none known; JEI is integrated, not a conflict |

Apply/Cancel follow the workspace's existing rules; a LIVE switch takes
effect on the next query (JEI: §11.4). **As built:** the workspace has no
Apply/Cancel step since M1.7.1 (auto-apply, Back instead of Done/Cancel,
[M0 spec](m0-platform-foundations.md)); toggling the switch saves the
configuration and applies it at once through `CoreRuntime.saveAndApply`,
so there is no draft to cancel. Existing configuration files need no
change: a file without a `unified_search` entry gets the default (ON), and
unknown entries are kept (existing configuration tests and the `main`
game test). The description names the two vanilla interfaces, the active
language plus English, accents, verified historical names and the
typo-when-nothing-found rule, and the note says Inventory Search and JEI's
search are not changed; it claims neither JEI support nor equal support
for every language or dynamic name.

## 11. Compatibility

### 11.1 Other mods

- JEI and REI: optional adapters since RV3 (§17). The client JAR contract
  forbids any viewer class and any dependency on a viewer.
- Mods that also wrap the creative or recipe-book search call: Mixin Extras
  `@WrapOperation` (Q-USR10) chains with them; a `@Redirect` would
  conflict. **Tested configurations (US2):** Fabric Loader 0.20.1, Fabric
  API 0.166.2+26.3, Minecraft 26.3, with Unified alone (development game
  tests with the development fixture mod) and the packaged client JAR with
  Fabric API only (§13.4). No other mod was tested; no broader modpack
  compatibility is claimed.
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
matching or Unified ranking (Q-USR7; for Inventory Search revised by US2.1,
§4.5).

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

**US2 result: blocked; JEI integration not shipped; PO decision Q-USR13.**
Investigated in JEI `jei-26.3-fabric-31.24.0.132.jar` (the US0 artifact,
SHA-512 verified against Modrinth in US0; the version current for 26.3 on
Fabric), by reading its public API and its Fabric start-up classes with
`javap` (no JEI code copied, no JEI added to the build):

- The only alias entry point is `IModPlugin.registerIngredientAliases(
  IIngredientAliasRegistration)`, whose methods only **add**
  (`addAlias`, `addAliases`); no public type removes, replaces or refreshes
  an alias (the runtime `IIngredientManager` only reads them with
  `getIngredientAliases`).
- JEI calls plugin registration only when its runtime starts
  (`ClientLifecycleHandler.startJei`): after the client's recipes are
  synchronised (joining a world, a data-pack reload), and from its
  `jei:lifecycle` reload listener, which is registered for **server data**
  (`PackType.SERVER_DATA`). Its **client resources** listener
  (`jei:resources_reload`) only rebuilds the ingredient filter
  (`IngredientFilter.rebuildItemFilter`) and does not register aliases
  again.
- Consequences: turning Unified Search off cannot remove registered
  aliases until JEI restarts (world rejoin or `/reload`); turning it on
  cannot add them before that; a language change (a client resource reload)
  leaves the English names computed for the previous language, and
  switching from English to another language would leave JEI without
  English aliases until the next restart. JEI's own `searchIngredientAliases`
  option and its query syntax would keep working (the API is purely
  additive); whether JEI shows aliases elsewhere (for example in tooltips)
  was not examined, because no integration was built.
- Every workaround is a product-visible compromise reserved to the PO
  (brief §15.5): a restart or rejoin requirement, triggering a reload, an
  extra setting, a switch that leaves JEI aliases active while saying it is
  off, or JEI internals (`Internal.getRestartJeiRunnable` is not public
  API).

Options for Q-USR13: (A) **defer JEI** to after the first release, keep
the vanilla integrations (recommended; nothing misleading ships); (B)
register at JEI start only while the feature is on and document that JEI
follows the switch and the language **after the next world join or
`/reload`**; (C) on each switch or language change, ask the player to
rejoin, or trigger a reload, to apply it to JEI. (B) and (C) need the PO's
approval of a lifecycle exception; none is implemented.

**RV2 (2026-12-22): a public way exists.** The analysis above is right for
aliases, and the game confirms it: a registered alias stays searchable with
Unified Search off. But JEI (since 30.13) also lets a plugin wrap its search
storage, and REI has input methods. An isolated prototype with both followed
the switch, the language and reloads live on Fabric 26.3 and 26.4. The
contract that replaces options A–C is **[Approved 2026-12-22]** (Q-USR13,
option 0) and implemented by RV3 ([§17](#17-recipe-viewers-rv3-2026-12-22)).

US1 text, kept:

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
| US-AC5 | Creative and recipe-book adapters per §4.1, §4.2; native results unchanged in content and order | US2 | Met (game test `runGameTestUnifiedsearch`, 2026-12-10): native entries identical and first, no duplicates, 21 creative and 9 recipe-book queries |
| US-AC6 | Recipe availability, craftable filter and tab order unchanged (game test) | US2 | Met (game test `runGameTestUnifiedsearch`, 2026-12-10): 2×2 eligibility (`botas`), unknown recipe hidden, C40, materials, 3×3 table, C41 |
| US-AC7 | English names follow resource packs and language changes; no stale results after a reload or host change (§9) | US2 | Met (game test `runGameTestUnifiedsearch`, 2026-12-10): pt_br → en_us → pt_br, test resource pack on and off, operator tab host change |
| US-AC8 | Feature off ⇒ vanilla behaviour (game test), JEI included (§11.4) | US2 | Met (game test `runGameTestUnifiedsearch`, 2026-12-10) for vanilla (C39 and a vanilla baseline for every query); JEI and REI: §17, `RV3-JEI` and `RV3-REI` |
| US-AC9 | Viewer present ⇒ its search follows the switch and its syntax is intact; viewer absent ⇒ no viewer class loaded; §11.4 answered | US2, RV3 | Met by RV3 (§17.6) for JEI and REI on Fabric 26.3 and 26.4 |
| US-AC10 | Translations en_us and pt_br for every new key; `verifyDist` passes with the new Mixins and entry point | US2 | Met: `DescriptorTranslationsTest`; `verifyDist` requires the feature, the three Mixins and `pt_br.json` and forbids `mezz/`; `verifyDistNegative` passes; no new entry point |
| US-AC11 | Manual QA cases of §16 recorded (pending until the PO runs them) | US2 | Met: US-01–US-04 and US-06 pending; US-05 rewritten by RV3 |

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
| C38 | pt_br (modded test item `unified_test:test_gem`, English "Test Gem", pt_br "Gema de Teste"; in the game test the development fixture's `qol_unified_dev:test_gem`) | `test gem` | that item | — | modded English | unit + game (dev fixture) |
| C39 | pt_br | same as C01 with the feature disabled | — (vanilla result: empty) | elytra | disabled = vanilla | game |
| C40 | pt_br | recipe book, "craftable only" on, `isqueiro` without materials | — | flint_and_steel | filter preserved | game |
| C41 | pt_br | recipe book, `elytra` | — (no recipe exists) | — | no recipe invented | game |
| C42 | pt_br → en_us switch | `pederneira` after switching to English | — (English only) | flint_and_steel | language change invalidates | game |

| C43 | ar_sa | `اليترا` | elytra (`إليترا`) | — | T1 folded: hamza below removed (US2, Q-USR12) | unit |
| C44 | ar_sa | `الماس` | diamond, diamond_pickaxe (`ألماس…`) | — | hamza above removed | unit |
| C45 | ar_sa | `مسمد` | composter (`مسمِّد`) | — | shadda and kasra removed; exact | unit |
| C46 | ar_sa | `أبيض` | white_stained_glass (bare `ابيض`) | — | reverse direction | unit |
| C47 | ar_sa | `تفاحه` | apple, golden_apple | — | teh marbuta kept: fuzzy fallback only | unit |

US1 may add cases; changing an expectation needs a note in the corpus and,
for behaviour changes, PO approval. C43–C47 were added by US2 with the
approved Arabic correction.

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
- **US2 results (2026-12-10).** Unit: `client/common` 55 and
  `client/fabric` 560 tests pass (fresh runs, without the build cache; 1
  and 20 new, the corpus now 40 unit cases plus the id check). New game
  test `runGameTestUnifiedsearch` (`UnifiedSearchGameTest`, development
  fixture mod with `qol_unified_dev:test_gem` and a paper whose lore is
  `elitrso`): for every query the feature is turned off for a vanilla
  baseline and on again, and the Unified list must start with exactly
  vanilla's entries (same objects, same order) with no entry twice.
  Creative (pt_br): C01, C03, C05, C06, C08, C09, C11, C12, C15, C17, C19,
  C20, C22, C24, C36, C37 (128 enchanted books, all native), C38 (`test
  gem`; `gema de teste` native), C13, C14 (identical to vanilla), and the
  native-results rule (`elitrso` finds only the paper through its lore,
  vanilla's own tooltip search, so no fuzzy Elytra). Host change: the
  operator items tab turned on and off (`command block` found only while
  shown). Recipe book (survival, all recipes taken, five granted): 2×2
  `isqueiro`, `flint and steel`, `pederneira`, `pedrneira`, `torch`,
  `tocha`, `minecraft:flint_and_steel`; `botas` gives Oak Button
  (`Botão de Carvalho`, one edit) because vanilla's Iron Boots needs a
  3×3 grid and is not eligible; an untaken recipe is never shown; C40 with
  the craftable filter, then with materials; 3×3 crafting table: `botas`
  gives Iron Boots only (native result suppresses the fallback); C41.
  Languages: C42, C26, C27 in en_us, then back to pt_br. Resource pack
  (generated in the test game directory): English `Wingsuit Test` for the
  Elytra is searched and `elytra` no longer finds it; removed, English is
  back. C39 and a re-enable without restart. Screenshots: creative
  `elytra`, recipe book `isqueiro`, resource pack. Existing game tests:
  `Inventorysearch`, `Enhancedstats`, `Main`, `Restart` pass on their first
  run; `Settings` failed on its first run ("Inventory Tabs switch locked")
  because the sixth Inventory row pushed Inventory Tabs below the sidebar's
  visible area and the test's click selected Shulker Preview (diagnostic
  screenshot); the test now scrolls the sidebar with the wheel as a player
  would, and passes. Packaged smoke (`tests/packaged/settings.sh start
  fabric client`: production client JAR, Fabric API, no JEI): `Client
  passed`, including a new step where `elyrta` typed in the creative
  search finds the Elytra. BL-T1 did not occur (one Inventory Search run).
- **US2.1 results (2026-12-10).** Unit: `client/common` 55 and
  `client/fabric` 569 tests pass (fresh, without the build cache; new
  `SlotItemMatcherTest`, `ItemQuerySyntaxTest` tag and identifier cases,
  width cases in `SearchFieldLayoutTest`; `CombinedInventoryLayoutTest` and
  `UnifiedSearchSettingsTest` updated). Game tests, one instance at a time
  with the 30 FPS cap: `Inventorysearch` (with the new `unifiedMatching`,
  `independence`, `longQueries`), `Unifiedsearch`, `Inventorytabs`,
  `Mousetweaks`, `Settings`, `Enhancedstats`, `Main` pass. Before that
  sequence, `Inventorysearch` was run three times while the new scenarios
  were written; two runs failed on the test's own mistakes (an assertion
  made while the wrong query was active; a double chest that did not
  connect), not on product behaviour. Packaged smoke (production JAR,
  Fabric API, no JEI): failed once because the new step's Ctrl+F (a held
  Control through the test input API) did not reach the screen as a
  modified key; the step now clicks the field and passes, finding
  `#minecraft:logs` → the oak log only. BL-T1 did not occur.
- **US2 plan (game tests, one instance, 30 FPS cap, existing gate):** creative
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
| Q-USR1 | Identity | id `unified_search`, "Unified Search" / "Busca Unificada", category `inventory` (moved to `search` by US2.2, 2026-12-10) | US2 |
| Q-USR2 | Languages searched | the active Minecraft language plus English | US1 (fields), US2 (loading) |
| Q-USR3 | Alias sources | verified historical aliases; community aliases only when the PO approves each one; no bulk import of sibling-locale names, no speculative abbreviations | US1 (catalog) |
| Q-USR4 | Fuzzy policy | OSA, length bounds 0/1/2, fallback only (§5.3) | US1 |
| Q-USR5 | Identifier search | native identifier and structured syntax preserved; ids are not plain-text fields | US1, US2 |
| Q-USR6 | JEI scope | optional, through JEI's official alias API only | US2 |
| Q-USR7 | Inventory Search | only the normalization correction; no English names, aliases, fuzzy matching, ranking or operators. **Revised 2026-12-10 by the PO (US2.1 brief):** Inventory Search reuses Unified Search's matching core, language data and aliases, with registry identifier and tag queries (§4.5) | US1; US2.1 |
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
| Q-USR12 **[Approved 2026-12-10]** (US2 brief) | Arabic marks (BL-US3): the approved block list keeps Arabic harakat, shadda and hamza signs, so `اخضر` no longer finds `أخضر` (414 of 1,658 Arabic item names contain hamza-bearing letters; 10 carry harakat), which the old fold allowed | (a) keep the approved list; (b) also remove Arabic marks U+064B–U+065F and U+0670 | The brief approved the smallest justified correction: **implemented in US2** as U+064B–0655 and U+0670 only (§6.1 evidence); U+0656–065F kept | — |

Raised by US2:

| Id | Question | Options | Recommendation | Blocks |
| --- | --- | --- | --- | --- |
| Q-USR13 **[Approved 2026-12-22: option 0; option 2 only as a documented fallback]** | JEI integration: JEI's public alias API is registration-only and re-registers only on JEI restarts (world join, `/reload`), so aliases cannot follow the switch or a language change (§11.4) | (A) defer JEI after the first release; (B) register at JEI start while on, documenting that JEI follows changes after the next rejoin or `/reload`; (C) ask for a rejoin or trigger a reload on each change | (A): ships nothing misleading; vanilla integrations are complete without it. (0) JEI's public search storage and REI's input method, live ([RV2](../../discovery/rm3-recipe-viewers.md#recommendation-for-q-usr13-and-rv3rv4)) | Implemented by RV3 (§17) |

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

**US2 — Unified Search Integrations (implemented 2026-12-10, except JEI;
as built in §4, §6.2, §7–§10, §13.4):** `EnglishNames` and
`ItemTerms` (resource reload, language changes), feature and descriptor
(§10), translations, the two Mixins (`@WrapOperation`) and adapters
honouring §4.1 (native first, dedupe by host identity, `hostHasResults`),
§4.2 (eligibility predicate) and §9 (host generation from lifecycle
events), loading the alias resources (as built: from the JAR's class path,
§8), the JEI
alias plugin and the §11.4 investigation, game tests (§13.4), packaging
contract and manual QA. Exit: US-AC5 to US-AC11. Neither milestone needs V1
(26.4); V1 later touches only the adapters and Mixins (D§14).

## 16. Manual QA

Cases US-01 to US-06 in the
[manual QA backlog](../../qa/pending-manual-tests.md#unified-search-unified_search-us2):
pending since US2 (2026-12-10) until the PO runs them. US-05 covers JEI
and REI since RV3.

## RM3 follow-up (2026-12-11)

**[Approved]** JEI, REI and EMI integration is required at REL1 wherever
available on supported Minecraft/loader tuples. Q-USR13 was decided on
2026-12-22 (§17). Deferring JEI as a whole no longer
satisfies the release scope. See the [RV plan](../../discovery/rm3-recipe-viewers.md)
for public API alternatives and autonomous migration of US-05.

## US2.3 · Inventory result identities [Approved 2026-12-15, PO brief]

Extend §4.5 with [quantity aggregation](inventory-search-v1.md#1513-us23--matching-quantities-approved-2026-12-15-po-brief).
Preserve strict identifier and tag matching and the single screen-wide
strong-match decision for fuzzy fallback. Retain physical occurrences
beneath distinct search entries. A match from both substring and Unified
rules contributes once. The field, Shulker Preview and SA2 read these
same results. No tooltip-local search or change to ranking or settings.

## 17. Recipe viewers (RV3, 2026-12-22)

**[Approved 2026-12-22]** by the PO: Q-USR13 option 0 and Q-RV1 to Q-RV4
([decisions](../../discovery/rm3-recipe-viewers.md#recommendation-for-q-usr13-and-rv3rv4)).
**[Implemented 2026-12-22]** for Fabric 26.3 and 26.4. The other loaders and
EMI are §18. Release qualification is RV4.

### 17.1 Contract

1. **On:** the viewer finds everything it finds alone, in its own order,
   plus what Unified Search finds for each word: the English name, folded
   accents, historical aliases and, when nothing else matches, one typo.
2. **Off:** exactly the viewer's own results.
3. **Live:** the switch, a language change and a resource or data reload
   take effect at once, also for text already typed. Nothing restarts.
4. **Grammar stays the viewer's:** tags, `@mod`, quotes, exclusion, `|`,
   `namespace:path`, filters and shortcuts. Unified looks only at plain words.
5. **No** Mixin into a viewer, internal class, bundled class, required
   dependency or edit of a viewer's configuration.
6. JEI and REI are each supported alone. Installed together they must not
   crash; how their own interfaces collide is not Unified's to solve.

### 17.2 As built

| Class | Role |
| --- | --- |
| `unified.qol.viewer.UnifiedJeiPlugin` | The `jei_mod_plugin` entry point. Wraps JEI's default storage of names and adds elements by name; reports the tabs column as an extra GUI area |
| `unified.qol.viewer.UnifiedReiPlugin` | The `rei_client` entry point. Offers the input method `unified_client:unified_search`; focuses REI's field |
| `unified.qol.core.gui.RecipeViewers` | Core registry that the features ask. It names no viewer type |
| `ViewerSearch`, `TermNames`, `ViewerNotices` in `unified.qol.feature.unifiedsearch` | Live state per viewer, matching one word against item names, and the lines in Unified Settings |

- **Loading.** Only the viewer reads its entry point, so without it the
  adapter class is never loaded. `ComponentBoundariesTest` keeps viewer types
  inside the two adapters.
- **Lazy.** Names are prepared at the first search that needs them and
  dropped when the language, the resources, the items or the switch change.
- **Failure.** An API that is missing or throws stops the integration for the
  session, is logged once, and leaves the viewer's own search.
- **Unified Settings → Unified Search** has one line per installed viewer:
  in use, how to choose it (REI), or not available.

### 17.3 REI: the player chooses Unified (Q-RV2)

Right-click the filter button beside REI's search field, open **Input
Methods** and choose **Unified**, the first entry. REI keeps the choice.
Unified never writes it.

- REI 26.3.825 and 26.4.827 draw their submenus **without text** (also their own "search
  field position" one). The entry still works, and Unified Settings confirms
  the choice, so the instructions mention the position.
- Until a method was ever chosen, REI shows its own hint that alternative
  input methods exist, because Unified offers one for every language. *Ignore*
  in that hint dismisses it.

### 17.4 Ctrl+F

| Installed | Ctrl+F on a container screen |
| --- | --- |
| None | Inventory Search |
| JEI | JEI's own shortcut |
| REI | Unified focuses REI's search, which has no default key (fixes BL-RV1) |
| Both | JEI's |
| Any, with its panel hidden | Inventory Search |

The key never swaps the hovered item into the offhand.

### 17.5 Limits

- Items are matched by displayed name: items that share one are listed
  together (the 22 music discs in Portuguese).
- JEI keeps **one** storage replacement. If another mod installs its own
  later, JEI's search is that mod's and Unified Settings says so.
- REI's method cannot see REI's own results, so a typo is forgiven even when
  REI found something for the word.
- **Tabs column with REI:** not offered. REI keeps an invisible box over the
  upper left margin that takes every click
  ([Inventory Tabs](inventory-tabs-v1.md#tab-placement-and-recipe-viewers-q-sa32-3)).

### 17.6 Validation

Suite `rv3` on the packaged client with the official viewer JARs, real input,
Portuguese and English: `RV3-NONE`, `RV3-JEI`, `RV3-REI`, `RV3-JEI-REI` and
`RV3-JEI-REPLACED` (another mod replaces JEI's storage). Results are in the
[RV3 record](../../discovery/rm3-recipe-viewers.md#rv3-implementation-2026-12-22).

## 18. EMI and the other loaders (RV4, 2026-12-29)

Scope **[Approved 2026-12-29]**: EMI on Minecraft 1.21 and 1.21.1, and JEI
and REI on NeoForge and Forge wherever an official build exists. The contract
of §17.1 stays the same for every viewer and loader.

### 18.1 One adapter, every loader

The adapters are in `:client:common` (`unified.qol.viewer`) and are compiled
once. Only the way a viewer finds them differs.

| Viewer | Fabric | NeoForge | Forge |
| --- | --- | --- | --- |
| JEI | entry point `jei_mod_plugin` | `@JeiPlugin` | `@JeiPlugin`, 1.21.1 only |
| REI | entry point `rei_client` | `@REIPluginLoaderClient`, in `UnifiedReiNeoForge` | No official build |
| EMI | entry point `emi`, 1.21 and 1.21.1 | `@EmiEntrypoint`, 1.21 and 1.21.1 | No official build |

- Nothing is bundled and nothing is required. Without the viewer its adapter
  class is never loaded.
- JEI's search needs the API of the JEI builds for 1.21.1, 1.21.11 and
  26.1.2 or later. JEI builds for other releases lack it: there JEI keeps its
  own search, and Unified has no JEI adapter.

### 18.2 EMI keeps its own search

EMI's public API lets a mod add search aliases only while EMI reloads
(`EmiRegistry.addAlias`), and offers no way to remove them. The contract's
live switch (§17.1, points 2 and 3) cannot be met with it, and Unified uses no
EMI internals. So, as decided in Q-USR13:

- EMI's search is EMI's own. Unified Settings says that the integration is not
  available for EMI. Unified Search still works in every Unified field.
- Unified tells EMI which areas its own widgets use, so EMI's panels do not
  cover them.
- **Ctrl+F belongs to EMI** whenever it is installed. EMI's API does not tell
  whether its panel is hidden, so Inventory Search does not take the key back
  then, unlike with JEI and REI.

- EMI 1.1.24 can log `Error when attempting to search` with a
  `ConcurrentModificationException` in its own `EmiTagKey`, on Fabric and
  NeoForge: two of its threads fill one cache. EMI catches it, and typing again
  searches again. No Unified code is involved.

### 18.3 REI on Fabric 1.21.2 and 1.21.3

REI 17.0.807 needs Architectury, whose version for Minecraft 1.21.2 and
1.21.3 is 14.0.4. Its Fabric build announces a key **release** as a second key
press (`MixinKeyboardHandler.wrapKeyReleased` fires `KEY_PRESSED_PRE`; 15.0.3,
for 1.21.4, fires `KEY_RELEASED_PRE`). REI's Ctrl+O, which shows or hides its
panel, therefore undoes itself as soon as the key is released.

The cause is in Architectury and does not involve Unified. Unified does not
work around it: that would mean changing how Architectury or REI handle keys,
and no public API offers it. **On Fabric 1.21.2 and 1.21.3** Ctrl+O does not
keep REI's panel hidden. Search, the panel itself and Unified's fields work.

### 18.4 REI on NeoForge: one plugin object

On Fabric REI's entry point is one object for the whole game. On NeoForge REI
creates a class annotated `@REIPluginClient` twice while mods load, once for
each of its two plugin lists, and the first object would stay idle. Unified
therefore uses REI's annotation for providers, `@REIPluginLoaderClient`, whose
`REIPluginProvider` always answers with the same plugin (2026-12-29).

NeoForge collects reload listeners once, and up to 1.21.4 it does so before
the key mappings with which Unified starts. The loader adapter therefore adds
one listener in the mod's constructor and forwards to the listeners that the
components register later (§9; Forge does the same).

REI 26.3.825 on NeoForge 26.3 opens NeoForge's "loaded with 1 warning" screen
at every start, because REI uses the annotation `@OnlyIn`, which NeoForge
ignores there. The player continues with a click; Unified changes nothing about it.

REI needs Architectury, whose build for 1.21.11 names a lambda by the number it
has in the installed NeoForge game. The development game is recompiled and
numbers it differently, so REI cannot start there. Its evidence for 1.21.11
comes from the installed game with the packaged client
(`tests/packaged/settings.sh start neoforge game-viewers-rei`).

**REI's own menu crashes on NeoForge 26.2 to 26.4.1.** REI 26.2.820, 26.3.825
and 26.4.827 call a constructor of `GuiGraphicsExtractor.ScissorStack` that is
private in the game, and their access transformer names one that no longer
exists. A submenu of the filter button, where the player would choose Unified's
input method, therefore ends the game with an `IllegalAccessError`. These are
REI's newest builds for NeoForge (checked 2026-12-30).

| NeoForge game | REI | State |
| --- | --- | --- |
| 26.2, 26.3, 26.4, 26.4.1 | 26.2.820, 26.3.825, 26.4.827, 26.4.827 | **Confirmed**: the game ended with that error in the installed game with the packaged client (26.3 on 2026-12-29, the others on 2026-12-30) |
| 1.21 to 1.21.11, 26.1.2 | The pinned builds in the [ledger](../../development/qualification-ledger.md#recipe-viewers) | Not affected: the scenario opens that menu and passes |
| 26.1, 26.1.1 | No REI build for NeoForge is pinned | Not tested |

Fabric is not affected.

**Decision Q-REI [Approved 2026-12-30], implemented the same day.** With exactly
those REI versions on NeoForge (`ReiFaults`), Unified offers REI no input method,
and Unified Settings says that its search is off there, why, and that the
submenus must not be opened. REI answers a choice of Unified saved earlier with
its default method. REI's own search, `Ctrl+F`, the panels and every other
Unified feature work as before. Unified changes nothing in REI, not even its
configuration. Another REI version is treated as working, so each new build is
checked before it is pinned. The scenario passes with this on all four games of the
first row, in the installed game with the packaged client (2026-12-30).

### 18.5 Qualification

The table of every pinned viewer build, Minecraft release and loader, with the
latest verdict, is generated from the evidence:
[Recipe viewers](../../development/qualification-ledger.md#recipe-viewers).
