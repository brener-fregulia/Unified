# Discovery US0: Unified Search, item discovery in search interfaces

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Discovery of 2026-12-10 (brief "US0 — Unified Search Discovery &
Architecture"), started at `6a9873c` (= `origin/main`, clean). **Discovery,
specification and isolated experiments only**: no production source, Mixin,
setting, configuration schema, version, tag or release changed; Minecraft
was not launched and no benchmark was run.

The specification it produces is
[Unified Search V1](../qol/specifications/unified-search-v1.md). The product
direction is in the [product brief](../qol/product/unified-search.md); the
earlier [Search Core discovery](unified-search-architecture.md) (2026-11-28)
stays the record of Search Core V1.

> **Approved by the PO on 2026-12-10** (Q-USR1–Q-USR11). This record is kept
> as written; where US1 refined or corrected it, the
> [specification](../qol/specifications/unified-search-v1.md) is
> authoritative: the fold also keeps Hangul as jamo so partial Korean
> syllables still match (spec §6.1), Arabic marks are kept by the approved
> block list (Q-USR12 [Open], BL-US3), fuzzy fallback is also suppressed by
> native host results (spec §5.3), alias files live under
> `assets/qol_unified/search/aliases/` (spec §8), and host invalidation does
> not rely on list identity (spec §9).

Evidence labels: **Verified** (read or run first-hand here, 2026-12-10, with
the source), **Inferred** (reasoned from verified facts, not run),
**Unverified** (assumed or reported, not checked), **Proposed** (a technical
recommendation awaiting PO approval), **Open**.

Sources used:

- Repository code at `6a9873c` (`client/fabric`, `client/common`).
- Minecraft 26.3 client classes from Loom's `minecraft-merged.jar`
  (`~/.gradle/caches/fabric-loom/26.3/`), decompiled with Vineflower 1.12.0
  into the session scratch directory (not committed). The 26.3 game code is
  unobfuscated, so class and method names below are Mojang's.
- Minecraft 26.3 language assets from Loom's asset index `26.3-34`, and older
  official pt_BR files from Mojang's public asset servers (experiment E3).
- JEI `jei-26.3-fabric-31.24.0.132.jar` from Modrinth (SHA-512 verified
  against Modrinth's published hash), inspected with `javap`; JEI's GitHub
  branch `26.3` at `fc2204cbd21dfd72a59e3e1c7fde0a06b97a1147` (2026-12-05);
  license MIT (`LICENSE.txt` and `fabric.mod.json`). No JEI code is copied.
- Experiments E1–E3 in [`spikes/unified-search-us0/`](../../spikes/unified-search-us0/README.md).

## Contents

1. [Summary](#1-summary)
2. [Existing Search Core audit](#2-existing-search-core-audit)
3. [Creative inventory search in 26.3](#3-creative-inventory-search-in-263)
4. [Recipe book search in 26.3](#4-recipe-book-search-in-263)
5. [Language resources](#5-language-resources)
6. [JEI](#6-jei)
7. [Future integrations: REI, EMI](#7-future-integrations-rei-emi)
8. [Integration alternatives](#8-integration-alternatives)
9. [Unicode normalization (experiment E1)](#9-unicode-normalization-experiment-e1)
10. [Aliases and historical names (experiment E3)](#10-aliases-and-historical-names-experiment-e3)
11. [Fuzzy matching (experiment E2)](#11-fuzzy-matching-experiment-e2)
12. [Indexing, threading and lifecycle](#12-indexing-threading-and-lifecycle)
13. [Performance analysis without measurement](#13-performance-analysis-without-measurement)
14. [Migration-sensitive areas](#14-migration-sensitive-areas)
15. [Recommended architecture](#15-recommended-architecture)
16. [Open questions and uncertainties](#16-open-questions-and-uncertainties)

## 1. Summary

- **Search Core is reusable but not item-ready** (§2): it folds and
  substring-matches prepared fields; it has no ranking, no fuzzy matching,
  no multilingual fields and no aliases. Its fold also **damages Japanese,
  Hindi and Thai text** by removing every Unicode mark (E1, **Verified**): a
  pre-existing defect in five shipped consumers.
- **Vanilla creative and recipe-book searches share one engine**
  (`FullTextSearchTree`, §3–§4): the whole query, lower-cased only, is one
  substring searched in tooltip lines; `#` selects tag search (creative
  only); a `:` switches to identifier search. No folding, no tokens, no
  English names. **In pt_BR, `elytra` finds nothing natively** (Verified by
  code reading: plain text never searches ids).
- **Both vanilla interfaces can be extended additively** (§8): Unified adds
  its own matches to the native result, never removes one. The recipe book
  uses search only as a membership filter over the tab's known recipes, so
  adding matches can never reveal a hidden recipe (Verified).
- **English names are available without changing the language**
  (`ClientLanguage.loadFrom`, public static, honours resource packs and mod
  translations, §5).
- **JEI 31.24.0.132 exists for 26.3 on Fabric and NeoForge** and has a
  public **ingredient alias API** (`IModPlugin.registerIngredientAliases`)
  that can add English names and curated aliases without touching JEI's
  query syntax (§6). Fuzzy matching inside JEI would need its advanced
  search-storage API and is not recommended for V1.
- **Fuzzy policy (E2):** optimal string alignment (Damerau with adjacent
  transpositions), whole-token, length-bounded (≤3: 0, 4–7: 1, ≥8: 2), run
  **only when strong matching finds nothing**. Plain Levenshtein misses
  transpositions; prefix-fuzzy and looser bounds flood results.
- **Historical alias verified:** `Isqueiro` was the official pt_BR name of
  Flint and Steel in 1.8.9; `Pederneira` since at least 1.12.2 (E3).

## 2. Existing Search Core audit

### 2.1 Structure (Verified, `6a9873c`)

| Class | Location | Role |
| --- | --- | --- |
| `SearchText` | `client/fabric/src/main/java/unified/qol/search/` | `fold(String)`: NFD (skipped for ASCII), remove every code point of type Mn, Me, Mc, collapse whitespace (including no-break space), lower-case `Locale.ROOT`. Pure, thread-safe, allocates |
| `SearchableText` | same | Immutable list of folded fields; `contains(term)` = term inside any one field; equality by fields |
| `SearchQuery` | same | Folded query plus space-split terms; `matchesAll` (every term in some field), `matchesPhrase` (whole text in one field), `afterPrefix` (consumer prefixes such as `key:`) |
| `SlotSearchIndex<T>` | `unified/qol/feature/inventorysearch/` | Per-screen incremental index: re-prepares a slot only when its snapshot changes; full rebuild when the context (language code) changes; caches the last `SlotMatches` per query and version. Minecraft-free (`T` generic) |
| `ItemSearchFields` | same | Inventory Search's fields per stack: hover name, item name in the current language, registry id, visible enchantment names |
| `WorkspaceNavigation.normalize` | `client/common/src/main/java/unified/settings/ui/` | **Separate copy** for the Settings workspace (Settings lives in `client/common`, Search Core in `client/fabric`): NFD, removes `\p{M}+`, lower-case ROOT, trims but does **not** collapse inner whitespace |

### 2.2 Consumers (Verified)

| Consumer | Rule | Ordering |
| --- | --- | --- |
| Unified Settings workspace | Own `normalize`; whole query as one substring of name, description, id, setting labels, keys, option labels | Workspace order |
| Keyboard Map (`BindingFilter`) | `SearchQuery.text()` as one phrase per field; `key:` prefix | Catalog order |
| Sound Control (`SoundSearch`) | `matchesAll`; minimum query length 2; category and namespace filters | Name, then id |
| Enhanced Statistics (`StatsView`) | `matchesAll` over name and id | Consumer sort with id tie-break |
| Inventory Search | `matchesAll` over `ItemSearchFields` | Slots keep their place (highlight only) |

Tests (Verified, run 2026-12-10): `SearchCoreTest` (11), `SlotSearchIndexTest`
(7), `SoundSearchTest` (6), `StatsViewTest` (6), `InventorySearchSettingsTest`
(2), `SearchFieldLayoutTest` (7), `WorkspaceNavigationTest` (13), plus the
`runGameTestInventorysearch` and `runGameTestEnhancedstats` game tests (not
run in US0).

### 2.3 Findings

- **No ranking, fuzzy matching, aliases or second language.** Every consumer
  is a boolean filter; ordering belongs to the consumer.
- **Threading:** pure functions; indexes are owned by one screen on the
  render thread. No global cache, no background work.
- **Allocation (code inspection):** folding allocates one `StringBuilder`
  and strings per field; matching does not allocate (indexed loops, cached
  `SlotMatches`). Folding is the hot spot, which is why consumers fold once
  per data change (Search Core discovery §2).
- **Defect (E1, Verified): removing every `\p{M}` changes meaning outside
  Latin, Greek and Cyrillic scripts.** Japanese voicing marks (U+3099,
  U+309A), Indic vowel signs (Mc/Mn) and Thai vowel and tone marks are
  marks. `ダイヤモンド` (diamond) folds to `タイヤモント`, so the query `タイヤ`
  ("tire") matches 16 diamond items; in Hindi 8 pairs of distinct item names
  fold to the same string (`काँच` glass = `कैंची` scissors). The fold also
  leaves Hangul decomposed into jamo (consistent on both sides, so matches
  still work). The Settings copy has the same mark rule. This affects
  Inventory Search, Sound Control, Enhanced Statistics, Keyboard Map and
  Settings today in those languages.
- **Reusable as is:** `SearchQuery` term splitting, `SearchableText` as the
  per-entry field holder, the "fold once, match many" discipline,
  `SlotSearchIndex`'s generation idea.
- **To extend (US1):** a corrected fold (§9), a ranked matcher with
  match tiers and fuzzy fallback, multi-language fields, an alias catalog.
- **To keep separate:** adapter-specific query syntax (`key:`, `#`, `:`),
  consumer ordering, Inventory Search's highlight semantics.

## 3. Creative inventory search in 26.3

### 3.1 Implementation (Verified, decompiled)

- `CreativeModeInventoryScreen.refreshSearchResults()` clears the item list,
  then: empty query → the selected tab's display items; query starting with
  `#` → strip it, `searchTrees.creativeTagSearch()`, and compute the visible
  tag list (`updateVisibleTags`: path substring, or `namespace:path` with
  both substrings); otherwise `creativeNameSearch()`. The tree is queried
  with `searchTerm.toLowerCase(Locale.ROOT)` and **all** results are added in
  the tree's order; scroll resets to 0. Called from `charTyped`, key
  presses and tab changes.
- `SessionSearchTrees` (one per `ClientPacketListener`) holds three
  `CompletableFuture<SearchTree<…>>`: creative names, creative tags, recipe
  collections. Each update **builds the tree on `Util.backgroundExecutor()`**,
  cancels the previous future, and is remembered as a reloader;
  `creativeNameSearch()` **joins** the future on the calling (render)
  thread.
- Name tree: `FullTextSearchTree` over the search tab's display items
  (`CreativeModeTabs.searchTab().getDisplayItems()`, copied with
  `List.copyOf`). Plain text = every non-empty tooltip line of the stack
  (`getTooltipLines(TooltipContext, null, TooltipFlag.NORMAL.asCreative())`,
  formatting stripped, trimmed); identifiers = the item's registry key.
- `IdSearchTree.search(text)`: a `:` anywhere → identifier search with
  namespace = text before it, path = text after it (both trimmed); without a
  colon → `searchPlainText`. **`FullTextSearchTree.searchPlainText` searches
  only tooltip text, not ids**; its identifier search intersects namespace
  matches with (path matches ∪ name matches).
- `SuffixArray.search`: substring match of the whole string (spaces
  included) against every indexed string; results are de-duplicated and
  returned in **insertion order** (creative search tab order).
- Rebuild triggers: `tryRebuildTabContents` (feature flags, operator tab
  permission, registry access change) → `updateCreativeTooltips` and
  `updateCreativeTags`; `ClientPacketListener.handleUpdateTags` →
  `updateCreativeTags`; `ClientPacketListener.updateSearchTrees()` →
  `rebuildAfterLanguageChange()` (re-runs every registered builder), called
  from `Minecraft`'s language reload callback.

### 3.2 Native syntax (Verified)

| Query | Meaning |
| --- | --- |
| `text` | Whole query (spaces kept) is a case-insensitive substring of some tooltip line, in the active language. No accent folding, no tokenization |
| `#path` / `#ns:path` | Tag search (tag ids) |
| `ns:path` | Identifier search: namespace substring AND (id path substring OR tooltip substring) |

No negation, quoting or OR exists. `@mod` is **not** vanilla syntax.

### 3.3 Consequences

- `elytra` under pt_BR: no tooltip line contains it and plain text never
  searches ids → **no result** (Inferred from Verified code; to be
  confirmed by a US2 game test). `minecraft:elytra` and `:elytra` do work.
- `elitro` under pt_BR: `Élitros` lower-cases to `élitros`; `elitro` is not
  a substring → no result.
- Variants are separate stacks in the tab (enchanted books per level,
  potions, paintings…); each has its own tooltip lines.
- Modded items appear if their mod adds them to the search tab.

## 4. Recipe book search in 26.3

### 4.1 Implementation (Verified, decompiled)

- `RecipeBookComponent.updateCollections(resetPage, isFiltering)`:
  1. start from `book.getCollection(selectedTab.getCategory())` (the
     player's known recipe collections for the tab);
  2. drop collections with `!hasAnySelected()` (none fits this menu);
  3. if the query is non-empty: `searchTrees().recipes().search(query
     lower-cased)` into a set, and **keep only collections in that set**;
  4. if filtering ("craftable only"): drop `!hasCraftable()`;
  5. hand the list, **in tab order**, to `RecipeBookPage`.
- `checkSearchStringUpdate()` lower-cases the field and updates only when
  the text changed; it also contains the `excitedze` easter egg that
  switches the language to `en_pt` (must keep working).
- Recipe tree (`SessionSearchTrees.updateRecipes`, from
  `ClientPacketListener.refreshRecipeBook`): `FullTextSearchTree` over
  `ClientRecipeBook.getCollections()`; plain text = tooltip lines of every
  recipe's **result** items (`TooltipFlag.NORMAL`, not creative);
  identifiers = result item ids. Ingredients are **not** indexed. Built on
  the background executor like the creative trees.
- Syntax: same `FullTextSearchTree` rules (text, `ns:path`); **no `#`**.

### 4.2 Consequences

- Search is a **membership filter**: whatever Unified adds to the matching
  set can only keep collections that vanilla would show without a query.
  Unknown recipes, recipes not fitting the menu, and the craftable filter
  stay exactly as vanilla decides (Verified by the order of steps).
- Ordering is the tab's; a search never reorders.
- A collection groups several recipes; it matches if any result item
  matches.

## 5. Language resources

Verified (decompiled `LanguageManager`, `ClientLanguage`):

- On every resource reload `LanguageManager.onResourceManagerReload` builds
  the stack `["en_us", <selected>]` (only `en_us` when English is selected)
  and calls `ClientLanguage.loadFrom(resourceManager, stack, rtl)`: for each
  code and **every namespace**, all `lang/<code>.json` resources in pack
  order are merged (resource packs override, mods contribute), then
  deprecated keys are applied; the result is an immutable `Map.copyOf`.
  `Language.inject` makes it global; the reload callback rebuilds search
  trees.
- `ClientLanguage.loadFrom` is **public static**: calling it with
  `List.of("en_us")` yields an English-only language from the same resource
  manager, honouring resource packs and mod translations, without changing
  the active language (**Verified as an API**; not run in game).
- Selecting a language triggers `Minecraft.reloadResourcePacks()`
  (`LanguageSelectScreen`), so a language change is always a resource
  reload.
- Size: vanilla `en_us.json` has 8,559 keys, 2,804 of them `item.*` or
  `block.*` (Verified, 26.3). The item list (`assets/minecraft/items/*.json`)
  has 1,658 entries.

English name of a stack: the item name is a `Component`
(`DataComponents.ITEM_NAME`, usually a `TranslatableContents` key such as
`item.minecraft.elytra`). Resolving that key in the English map gives the
English name; components with arguments, literal names or custom names
(renamed items) fall back to the active-language string. Inferred; US2
verifies on variants (potions, banners, player heads).

Alternatives compared:

| Option | Assessment |
| --- | --- |
| A. `ClientLanguage.loadFrom(rm, ["en_us"], false)` on reload, keep only keys used by indexed items | **Recommended [Proposed]**: authoritative, includes packs and mods, one parse per reload, map discarded after extracting names |
| B. Read only vanilla `en_us.json` from the client JAR | Misses mods and packs |
| C. Temporarily `Language.inject` English | Global side effect, thread-unsafe, rejected |
| D. Ship English names in Unified | Duplicates Mojang data, misses mods, rejected |

Loading every language by default is not justified (no requirement); more
searchable languages are a future option (spec §6.3).

## 6. JEI

### 6.1 Availability (Verified 2026-12-10, Modrinth API)

| JEI | Minecraft | Loaders | Type | Date |
| --- | --- | --- | --- | --- |
| 31.24.0.132 | 26.3 | Fabric, NeoForge | release | 2026-11-29 |
| 31.25.0.136 | 26.3 | Fabric, NeoForge | beta | 2026-12-05 |
| 32.2.0.2 | 26.4 | Fabric (listed) | beta | 2026-12-09 |

Fabric JAR dependencies (its `fabric.mod.json`): `mezz_config >=0.6.10
<1.0.0`, Fabric Loader ≥0.19.0, Fabric API ≥0.156.3+26.3, Java ≥25. JEI
shades Apache Lucene (`mezz.jei.modshade.org.apache.lucene`).

### 6.2 Public API (Verified, `javap` of 31.24.0.132)

- `IModPlugin` (Fabric entry point `jei_mod_plugin`) with
  `registerIngredientAliases(IIngredientAliasRegistration)`,
  `registerAdvancedSearch(IAdvancedSearchRegistration)`,
  `onRuntimeAvailable(IJeiRuntime)` and others.
- `IIngredientAliasRegistration.addAlias(Item, String)`,
  `addAlias(ItemStack, String)`, `addAliases(Item, Collection<String>)` and
  typed variants.
- `IAdvancedSearchRegistration.replaceSearchStorage(ISearchStorageFactory |
  ISearchStorageBuilderFactory)` and `getDefaultSearchStorageBuilderFactory()`;
  `ISearchStorage<T>.getSearchResults(String, Consumer<Collection<T>>)`.
- `IIngredientFilter.setFilterText / getFilterText /
  getFilteredIngredients` (runtime).

### 6.3 Internals relevant to compatibility (Verified, bytecode)

- Prefixes (`ElementPrefixParser`): `@` mod names, `#` tags, `$` tooltips,
  `%` creative tabs, `^` colours, `&` identifiers; each configurable
  (`SearchMode` ENABLED, REQUIRE_PREFIX, DISABLED).
- Tokenizer (`SearchTokenizer`): `"` quotes, `-` negation, `|` OR, `\`
  escape.
- Aliases: stored per ingredient UID; at index time
  `ListElementInfo.createNames` adds each alias, lower-cased with JEI's
  locale (`Translator.toLowercaseWithLocale`), to the **unprefixed name**
  search, only when the JEI option `searchIngredientAliases` is on. No
  translation step is applied to alias strings in this path.
- JEI lists an ingredient's aliases in its tooltip
  (`IngredientGridTooltipHelper.addIngredientAliasesToTooltip`, label
  "Search Aliases:"); when it is shown (always, or only with a key or
  option) is **Unverified**.

### 6.4 Feasibility

| Approach | Assessment |
| --- | --- |
| **J1. Alias registration** (English names when the active language is not English; curated aliases) | **Recommended for US2 [Proposed]**. Public API; JEI keeps its syntax, prefixes, ranking and Lucene index; prefixed searches are unaffected because aliases feed only unprefixed names. Costs: aliases may appear in JEI tooltips; no fuzzy matching or Unified folding inside JEI; whether aliases re-register on language change is **Unverified** (JEI reloads its runtime on resource reload: to verify in US2) |
| J2. `replaceSearchStorage` wrapping the default factory to add folding or fuzzy | Public but deep: applies to every prefix's storage, interacts with Lucene and JEI's tokenizer; high regression risk. **Deferred** (US3+) |
| J3. Mixins into JEI internals | Rejected: breaks with every JEI release |

The vanilla integrations never depend on JEI; the JEI adapter is loaded
only when JEI is present (optional entry point), so JEI stays optional.
26.3 compatibility is established by artifacts and API, **not yet by a
running game** (US2).

## 7. Future integrations: REI, EMI

Not investigated in depth (out of first-release scope). Architectural
implications only: both have their own query languages and plugin APIs;
the recommended architecture (§15) keeps the matcher free of any host
syntax and gives each host a small adapter that either contributes terms
(alias-like) or filters/merges results, so REI and EMI need no core change.
Whether their APIs allow extra searchable terms is **Open** (US3+).

## 8. Integration alternatives

| Option | Creative | Recipe book |
| --- | --- | --- |
| Replace vanilla search | Rejected: loses native semantics and other mods' expectations | Rejected |
| Add terms to vanilla's tree (extra "tooltip lines") | Possible (the tree builder takes a name function), but the tree only does case-sensitive-lowered substring; no folding, fuzzy or ranking. Would require changing the builder lambda | Same |
| **Merge supplemental results after the native search** | **Recommended [Proposed]**: native results first in native order, Unified-only matches appended; native behaviour identical when Unified adds nothing | **Recommended [Proposed]**: union of the native match set and Unified's matches, then vanilla's own filters and order |

Both hooks sit at the single call `SearchTree.search(String)` inside
`refreshSearchResults` and `updateCollections` (one narrow Mixin each,
for example a `@WrapOperation` provided by Mixin Extras, which Fabric Loader
bundles; whether the project may use Mixin Extras is a PO decision, Q-USR10;
plain `@Redirect` works too).

## 9. Unicode normalization (experiment E1)

E1 runs the production `SearchText.fold` (compiled unchanged) and a
candidate rule on samples and on all 1,658 item names in 17 languages
(output in the spike README).

**Candidate rule [Proposed]:** NFD → remove only code points in the
combining-diacritics blocks (U+0300–036F, U+1AB0–1AFF, U+1DC0–1DFF,
U+20D0–20FF, U+FE20–FE2F) → whitespace collapse → **NFC recomposition** →
lower-case `Locale.ROOT`.

| Sample | Production | Candidate |
| --- | --- | --- |
| `Élitros` | `elitros` | `elitros` |
| `Έλυτρα` (el) | `ελυτρα` | `ελυτρα` |
| `Лёд` (ru) | `лед` | `лед` |
| `İksir` (tr) | `iksir` | `iksir` |
| `ダイヤモンド` (ja) | `タイヤモント` | `ダイヤモンド` |
| `हीरा` (hi) | `हर` | `हीरा` |
| `หินเหล็กไฟ…` (th) | vowels removed | unchanged |
| `minecraft:elytra`, `#minecraft:logs` | unchanged | unchanged |

Name collisions after folding (distinct names that become equal): pt_BR 1
(`Maça` mace = `Maçã` apple) in both; hi_IN **8 → 0**; every other tested
language 0 → 0. The candidate keeps every Latin, Greek and Cyrillic benefit
and removes the non-Latin damage.

Known limitations (documented, accepted): `Maça`/`Maçã` and `й`/`и`
conflate (more matches, mitigated by ranking exact unfolded matches first);
Turkish dotless `ı` stays distinct from `i`; Polish `ł`, German `ß`,
ligatures and full-width forms are not folded (NFKC is not applied: `²`
must stay distinct from `2`); Greek final `ς` is not mapped to `σ`;
`toLowerCase(Locale.ROOT)` is locale-independent by design. No claim of
universal language correctness is made.

Display strings are never changed: folded keys are stored next to the
originals. Identifier syntax is preserved (`:`, `_`, `/`, `.` and `-` are
not touched) and fuzzy matching never applies to identifiers.

Changing the shared fold changes existing consumers in ja, hi, th and
similar languages (Hangul keys become recomposed; both sides change
together, so Korean matching is unaffected). This is a deliberate bug fix
with regression requirements (spec §11.3), and needs PO approval (Q-USR8).

## 10. Aliases and historical names (experiment E3)

E3 reads official pt_BR language files from Mojang's asset servers:

| Version | Flint and Steel | Elytra |
| --- | --- | --- |
| 1.8.9 (`pt_BR.lang`) | **Isqueiro** | — (not in game) |
| 1.12.2 | Pederneira | Élitros |
| 1.13.2, 1.16.5, 1.20.1 | Pederneira | Élitros |
| 26.3 (Loom assets) | Pederneira | Élitros |

So `isqueiro` is a **verified historical pt_BR name** (official in 1.8.9;
replaced by 1.12.2; the exact version of the change is not pinned) and the
**current pt_PT name**. `pederneira` is the current pt_BR name and needs no
alias.

Format **[Proposed]**: one JSON resource per language plus one
language-neutral file, keyed by item id, each alias with a category
(`historical`, `regional`, `community`, `abbreviation`) and, for
`historical`, a mandatory source (version and language file). Shipped
inside the client JAR under `assets/unified_client/search/aliases/`; a
validation test rejects unknown ids (for `minecraft:` ids, checked against
the item list), duplicates, blank aliases, aliases equal to the item's own
current name, and `historical` entries without a source. Resource-pack
overrides and user-defined aliases are possible later and **not in V1**.

## 11. Fuzzy matching (experiment E2)

E2 compares four policies on 27 queries against the 1,658 real names
(pt_BR active plus English). Strong match = every query token is a
substring of a folded name. Fuzzy = remaining tokens within the policy's
edit bound of a **whole** name token. Counts are items returned by fuzzy
matching alone.

| Query (intent) | Strong | OSA conservative | Levenshtein conservative | OSA + prefix | OSA loose |
| --- | --- | --- | --- | --- | --- |
| `elyrta` (transposition) | 0 | **1 ✓** | 0 ✗ | 1 ✓ | 1 ✓ |
| `diamnod` (transposition) | 0 | 16 ✓ | 0 ✗ | 16 ✓ | 16 ✓ |
| `swrod` (transposition) | 0 | 7 ✓ (swords) | 0 ✗ | 7 ✓ | 39 |
| `totme` (transposition) | 0 | 1 ✓ | 0 ✗ | 1 ✓ | 22 |
| `pedrneira` (deletion) | 0 | 1 ✓ | 1 ✓ | 1 ✓ | 1 ✓ |
| `picareta diamnate` | 0 | 1 ✓ | 1 ✓ | 1 ✓ | 1 ✓ |
| `bwo` (3 letters) | 0 | 0 | 0 | 0 | 1 |
| `elytr` (typing) | 1 ✓ | 0 | 0 | 1 noise (powered rail) | 1 noise |
| `cat` | 3 | 0 | 0 | 0 | 30 noise |
| `maca` | 4 ✓ | 20 noise (mapas) | 20 | 33 | 160 |
| `copper` | 132 ✓ | 2 noise (hopper) | 2 | 2 | 4 |
| `xyzzy` | 0 | 0 | 0 | 0 | 0 |

Conclusions **[Proposed]**:

- **OSA (Damerau with adjacent transpositions)**: Levenshtein misses the
  most common typing error.
- **Length bound** ≤3 letters: no fuzzy; 4–7: 1 edit; ≥8: 2 edits. Looser
  bounds flood short queries.
- **Whole-token comparison**, no prefix-fuzzy (it adds noise while the
  player is still typing, when prefix matching already works).
- **Fallback only:** fuzzy runs only when strong matching (exact, prefix,
  substring over names and aliases) returns nothing for the whole query;
  otherwise `maca` would add 20 maps and `copper` would add hoppers.
- Fuzzy matches rank below every strong match and are ordered by total
  edits, then the host's order.
- Bounded algorithm: early exit when the length difference or a whole DP
  row exceeds the bound; never over identifiers, tags or operators.

The thresholds are justified by these cases, not tuned on measured speed;
US1 turns the cases into the regression corpus and may adjust bounds only
with corpus evidence.

## 12. Indexing, threading and lifecycle

- **What to index per host entry** (a creative stack; a recipe collection's
  result stacks): folded active-language name (the stack's item name and
  hover name), folded English name, folded aliases of its item id, the id.
  Vanilla's tooltip-line index stays vanilla's.
- **Immutable snapshot per host list**: built once per (host list identity,
  language generation, alias generation); replaced, never mutated; queries
  read one snapshot. Simple and safe to hand between threads.
- **Generations:** the language generation increments on every resource
  reload (language change included), when the English map and aliases are
  rebuilt; the host list identity changes when vanilla rebuilds its trees
  (tab contents, tags, recipe book). Stale snapshots are discarded by
  comparing generation and identity.
- **Threading:** vanilla builds its trees on `Util.backgroundExecutor()` from
  `ItemStack`s and joins on the render thread (Verified). US2 may follow the
  same pattern (build future, cancel the previous one, join on first query,
  publish only if the generation is still current) or build synchronously on
  the render thread at the first query. **[Proposed]: synchronous first,
  asynchronous only if a future measurement shows a visible stall**; both
  read only immutable inputs (copied stack list, immutable language maps,
  immutable alias catalog). Worker threads never touch screens or mutable
  game state.
- **Disable:** the adapters check the feature switch per query; with the
  feature off the hooks return the native result unchanged and the
  snapshot is dropped, so nothing stale remains. Shutdown and disconnect
  drop snapshots with the `SessionSearchTrees` they belong to.

## 13. Performance analysis without measurement

No measurement was taken (benchmark campaigns are suspended,
[policy](../benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10)).
Engineering expectations, to be measured when campaigns resume:

| Aspect | Expectation (analysis) |
| --- | --- |
| Index build | O(N × fields × length) folding, once per generation; N = host entries (creative search tab ≈ thousands of stacks with variants; recipe collections fewer) |
| Strong query | O(N × fields × terms) substring tests over prepared strings, no allocation per entry |
| Fuzzy fallback | Only on zero strong results; per term O(T × k × L) with banded early exit (T = distinct name tokens, k ≤ 2) |
| Memory | Folded strings for two languages plus aliases per entry; English map discarded after extraction |
| Startup | None: nothing is built before the first search |
| Render thread | One build per generation (or none if asynchronous); per keystroke only matching |

Metrics to collect later: index build time per host and language, query
latency per keystroke (strong and fuzzy), retained memory, allocation per
query, creative screen open time with and without the feature.

## 14. Migration-sensitive areas

Verified 26.3 names that may change in 26.4 or later: `SessionSearchTrees`,
`FullTextSearchTree`, `IdSearchTree`, `SuffixArray`,
`CreativeModeInventoryScreen.refreshSearchResults` / `updateVisibleTags`,
`RecipeBookComponent.updateCollections` / `checkSearchStringUpdate`,
`ClientLanguage.loadFrom`, `LanguageManager`, `ItemStack.getItemName`,
`DataComponents.ITEM_NAME`, `TooltipFlag`, and JEI's API major version (31
for 26.3, 32 for 26.4). Everything else (normalization, matching, fuzzy,
aliases, corpus) is Minecraft-free.

## 15. Recommended architecture

**[Proposed]**, detailed in the [specification](../qol/specifications/unified-search-v1.md#7-architecture):

```text
unified.qol.search            (Minecraft-free, unit-tested; extends Search Core)
  SearchText                  corrected fold (§9)
  SearchQuery, SearchableText existing contracts kept
  match/                      MatchTier, ItemMatcher (strong tiers + OSA fallback), BoundedEditDistance
  alias/                      AliasCatalog (immutable), AliasParser + validation
unified.qol.feature.unifiedsearch   (Minecraft-aware, small)
  UnifiedSearchFeature, UnifiedSearchSettings    feature and descriptor
  ItemTerms                   stack → active name, English name, id, aliases
  EnglishNames                reload-time English map (ClientLanguage.loadFrom)
  SearchSnapshot              immutable per-host index + generation
  CreativeSearchAdapter, RecipeBookSearchAdapter, JeiAliasPlugin (optional entry point)
unified.qol.mixin             two narrow Mixins at the SearchTree.search calls
```

Data flow: reload → English map + aliases (generation N) → first query on
a host → snapshot (host list, N) → per keystroke: adapter splits native
syntax, passes plain text to the matcher, merges results per host rules.

No new Gradle project, dependency, native code, database, network access or
background service. The core stays loader-independent, so R4 (NeoForge)
needs only the adapters' hooks.

## 16. Open questions and uncertainties

Product Owner decisions are listed in the
[specification §14](../qol/specifications/unified-search-v1.md#14-product-owner-decisions).
Technical uncertainties for US2:

- Whether vanilla's creative search-tab list keeps its identity between
  rebuilds (affects snapshot invalidation; fallback: compare size and a
  cheap content hash).
- English-name resolution for component-built names (potions, banners,
  player heads, written books).
- JEI: alias tooltip visibility; alias refresh on language change; behaviour
  of the 31.25 beta and of JEI 32 (26.4).
- Exact game-test coverage possible for creative and recipe-book screens
  with Fabric's client game-test API (precedent: Inventory Search and
  Enhanced Statistics game tests).

**US2 answers (2026-12-10; the text above is kept as US0 wrote it).**
Recorded in the [specification](../qol/specifications/unified-search-v1.md):

- Search-tab list identity: not relied on. Unified hooks
  `SessionSearchTrees.updateCreativeTooltips` and `updateRecipes` and
  advances a host generation at each call (spec §9).
- Component-built names: translation keys without arguments and literal
  text are resolved in English (potions, tipped arrows, coloured shields,
  lodestone compass); names with arguments (named player heads) are not;
  banners, enchanted and written books are named by their item (spec §6.2).
- JEI: aliases cannot be refreshed on a language change or removed when the
  feature is off, because JEI re-registers plugins only when its runtime
  restarts; the integration is not shipped and awaits Q-USR13 (spec
  §11.4). Tooltip visibility and the 31.25 beta and JEI 32 were not
  examined.
- Game tests: creative and recipe-book screens are fully testable with
  Fabric's client game-test API through development-only accessors
  (`runGameTestUnifiedsearch`, spec §13.4).
- Arabic marks (Q-USR12, raised by US1): U+064B–0655 and U+0670 are now
  folded; evidence in spec §6.1.
