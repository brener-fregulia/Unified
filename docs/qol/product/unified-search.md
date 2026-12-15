# Unified Search: product brief

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).
Recorded by RM0 from the Product Owner (PO) brief of 2026-12-10. This is a
product brief, **not a specification**. Player-facing since US2 (vanilla
creative inventory and recipe book), manual QA pending.

> **Status (2026-12-10):** US0 [discovery](../../discovery/unified-search-item-discovery.md)
> and the [Unified Search V1 specification](../specifications/unified-search-v1.md)
> are **approved** with all questions of §6 resolved (specification §14,
> Q-USR1–Q-USR11 [Approved]). **US1** (Minecraft-free core: shared fold,
> matcher, fuzzy fallback, aliases, corpus) is approved. **US2 implemented**
> the feature `unified_search` (on by default) in the vanilla creative
> inventory and recipe book and the Arabic fold correction (Q-USR12); PO
> approval and manual QA US-01–US-06 are pending. **US2.1** (2026-12-10,
> Q-USR7 revised) made Inventory Search reuse the same matching, with tag
> and identifier queries and a wider field. **JEI is not shipped:**
> its public alias API cannot follow the feature switch or a language
> change until JEI restarts; the PO decides (Q-USR13, specification
> §11.4). Corrections
> from US0: `isqueiro` **is** a verified historical pt_BR name (official in
> 1.8.9, replaced by `Pederneira` by 1.12.2; discovery §10), and Search
> Core's fold damages Japanese, Hindi and Thai text (discovery §9).

## 1. Identity [Approved 2026-12-10]

- Official name: **Unified Search**. It replaces every earlier proposed name
  (Better Search, Smart Search).
- The **last planned new QoL feature before the first official release**;
  the feature freeze follows it ([release plan §2](../../development/release-plan.md#2-first-release-scope)).
- Purpose: improve item discovery and search behavior in existing Minecraft
  search interfaces, and optionally integrate with search mechanisms that
  other mods provide.
- Feature id `unified_search`, category and pt-BR display name: **[Proposed]**,
  decided in US0 (the id follows the
  [identifier rules](feature-catalog.md#identifier-rules-approved-2026-11-21)).

### 1.1 Distinct from Inventory Search and Search Core

| | Inventory Search (`inventory_search`) | Unified Search |
| --- | --- | --- |
| Searches | Items inside open inventories and containers (highlights slots and counts matching units, including supported nested contents under US2.3 [Approved 2026-12-15]) | Item discovery in supported search interfaces (creative inventory, recipe book, optional JEI) |
| Status | Implemented 2026-11-28 | Not started |

Both may reuse **Search Core V1**, the internal matching layer that already
folds case and accents for Settings, Keyboard Map, Sound Control, Enhanced
Statistics and Inventory Search
([search architecture §7](../../discovery/unified-search-architecture.md#7-implementation-search-core-v1)).
Reuse is preferred where technically appropriate, provided existing features
see no regression **[Approved 2026-12-10]**.

## 2. Proposed V1 capabilities

Product requirements for discovery **[Approved 2026-12-10 as direction]**;
thresholds, algorithms and exact behavior **[Open]** until US0.

### 2.1 Multilingual matching

Search with the active Minecraft language, English names, stable item
identifiers (where applicable) and, where practical, mixed-language terms.

- `elytra` finds the item shown in Brazilian Portuguese;
- `elitro` finds it too (accent-insensitive, prefix of the displayed name);
- `minecraft:elytra` finds it where identifier matching is supported.

**Verified 2026-12-10** from the Minecraft 26.3 language assets in the local
Loom cache (`minecraft/lang/pt_br.json`): the pt-BR name of
`item.minecraft.elytra` is **"Élitros"** (plural), so `elitro` matches as a
prefix, not as a whole word. US0 re-checks against 26.4.

The interface language never changes because the user searched in another
language. Minecraft's and mods' own language resources are used where
appropriate; the full translation catalog is not duplicated (for example,
only the English names of searchable items are loaded besides the active
language, and only once per resource reload).

### 2.2 Unicode normalization

To investigate: case-insensitive and accent-insensitive matching,
appropriate Unicode normalization (Search Core V1 uses NFD, strips
combining marks and lowercases with `Locale.ROOT`), locale-sensitive edge
cases, tokenization and whitespace normalization. Meaningful distinctions
must survive where necessary for non-Latin scripts and identifiers (for
example, `:` and `_` in ids; scripts where stripping marks changes meaning).

### 2.3 Historical, alternative and popular aliases

A curated alias mechanism, keyed by stable item identifiers, maintainable
and extensible per language. Historical names are recorded as historical
only after verification; none is invented.

Example from the PO: `isqueiro` and `pederneira` should both find Flint and
Steel in Portuguese. **Verified 2026-12-10** (26.3 assets, local Loom
cache):

| Language file | `item.minecraft.flint_and_steel` |
| --- | --- |
| `pt_br.json` | **Pederneira** (the current pt-BR name: no alias needed) |
| `pt_pt.json` | **Isqueiro** (the current European Portuguese name) |

So `isqueiro` is a verified alternative Portuguese name (pt-PT), but **not
yet verified as a historical pt-BR name**. US0 decides whether aliases may
come from sibling locales (pt-PT for pt-BR) and verifies any historical
claim from a dated source (for example, an older Minecraft language file)
before labelling it historical.

### 2.4 Fuzzy matching

To investigate: Levenshtein, Damerau-Levenshtein (transpositions) and other
bounded approximate matching. Conservative: tolerate realistic typing errors
without flooding results. Consider term length, maximum edit distance,
relative similarity, and the precedence exact → prefix → substring →
token-level → fuzzy fallback, with stable result ordering. Exact English
names and exact aliases are not penalised merely because they differ from
the interface language. No final threshold is chosen before testing
representative queries.

### 2.5 Search quality and regression corpus

US1 builds a regression corpus covering: exact item searches; accented and
unaccented queries; English searches under other locales; aliases;
typographical errors; transposed characters; multiple terms; very short
queries; queries with no legitimate result; ambiguous names; modded items;
existing structured operators of each host interface. Relevance comes before
the number of matches.

## 3. Integrations

**[Approved 2026-12-10]** targets for the first release:

| Interface | Status |
| --- | --- |
| Vanilla creative inventory search | Target |
| Vanilla recipe book search | Target |
| JEI search | Target, **subject to actual compatibility and feasibility** |

Future candidates: REI, EMI and other mods with searchable item interfaces
(US3+).

Rules **[Approved 2026-12-10]**:

- Every external integration is optional; Unified works without JEI, REI or
  EMI, and none becomes a mandatory dependency.
- The host interface's syntax, operators, filters and semantics are
  preserved (for example JEI's prefix operators, the creative tab's `#tag`
  search).
- No single interception mechanism is assumed for every interface. Public
  extension APIs are preferred; narrowly scoped compatibility hooks only when
  necessary.
- If a target integration is unavailable on the selected Minecraft version,
  US0/US2 documents the blocker and asks the PO; support is never invented.

## 4. Architecture direction [Approved 2026-12-10]

Prefer: one shared search engine or reusable matching layer;
loader-independent logic where practical; interface-specific adapters;
precomputed normalized search data; correct index invalidation, resource
reload and language-change handling; modded content; deterministic results;
safe fallback to the host's own search when an integration is unsupported.

Avoid: rebuilding the whole index per keystroke; repeated language-file
parsing; unbounded edit-distance computation; excessive temporary
allocation; render-thread blocking; significant startup cost (the index is
built lazily, not at mod initialisation); premature native code.

Java 25 first. Rust acceleration is investigated only if measurements show a
useful opportunity (Search Core V1 measured matching of 10,000 entries at
about 0.5 ms with cached folding).

## 5. Milestones [Proposed]

| Id | Scope | Exit |
| --- | --- | --- |
| **US0** | Discovery and specification (done 2026-12-10 against Minecraft 26.3, since V1 now follows US2): host interfaces, JEI availability and API, language data access, normalization, alias data format, fuzzy-matching options, QA cases | Spec `docs/qol/specifications/unified-search-v1.md` approved by the PO |
| **US1** | Shared search engine and regression corpus | Corpus passes; no regression in Search Core consumers |
| **US2** | Vanilla creative and recipe-book integrations; optional JEI integration | Game tests, manual QA cases, packaging checks |
| **US3+** | Further integrations (REI, EMI, others) and improvements | After the first release |

The ids do not collide with milestone ids in use. Questions of this feature
use the prefix **Q-USR** (Q-US1 to Q-US5 already belong to Unified
Settings).

## 6. Open questions for US0

> **All resolved and approved 2026-12-10**; resolutions in the
> [specification §14](../specifications/unified-search-v1.md#14-product-owner-decisions).
> The questions below are kept as asked.

- **Q-USR1 [Open]** Feature id, category, display names (en-US, pt-BR).
- **Q-USR2 [Open]** Which languages besides the active one are searched by
  default (English only, or a configurable list), and whether that is a
  setting.
- **Q-USR3 [Open]** Alias sources: may sibling locales (pt-PT for pt-BR)
  provide aliases; where alias data lives; how contributors add one.
- **Q-USR4 [Open]** Fuzzy-matching algorithm and thresholds (after the
  corpus exists).
- **Q-USR5 [Open]** Whether identifier search (`minecraft:elytra`) is always
  on or behind a prefix, so it does not clash with host operators.
- **Q-USR6 [Open]** JEI: is a version for the target Minecraft available,
  and does its public API allow extending search? If not, does US2 ship
  without it?
- **Q-USR7 [Open]** Whether Inventory Search adopts the new matching rules
  (multilingual, aliases, fuzzy) in V1 or later. *(Resolved in the specification §14: not
  in V1; revised by the PO on 2026-12-10, US2.1: Inventory Search reuses the
  matching.)* *(Resolved in the specification §14: not
  in V1; revised by the PO on 2026-12-10, US2.1: Inventory Search reuses the
  matching.)*

**RM3 [Approved 2026-12-11].** The earlier release boundary is superseded.
See the [recipe viewer compatibility plan](../../discovery/rm3-recipe-viewers.md).
