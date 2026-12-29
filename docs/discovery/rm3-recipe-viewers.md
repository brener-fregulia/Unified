# RM3 — Recipe viewer interoperability

**[Approved 2026-12-11]** JEI, REI and EMI integration is mandatory wherever
the upstream viewer is available for a supported Minecraft/loader tuple.
The [exact publication matrix](mv0-compatibility.md) is the initial test
inventory. An unverified tuple needs a publisher/Maven/CurseForge check and
a recorded disposition before closing REL1. Each viewer is optional for
the player and tested independently. No dependency is authorized by RM3.

**RV1–RV3 done for Fabric 26.3 and 26.4 (2026-12-22).** The PO approved the
contract and Q-RV1 to Q-RV4 on 2026-12-22; Unified Client now carries
optional JEI and REI adapters
([specification](../qol/specifications/unified-search-v1.md#17-recipe-viewers-rv3-2026-12-22)).
RV4 started on 2026-12-29 (EMI on 1.21 and 1.21.1, NeoForge and Forge:
[specification §18](../qol/specifications/unified-search-v1.md#18-emi-and-the-other-loaders-rv4-2026-12-29)).

- [RV1 inventory](#rv1-inventory-2026-12-22)
- [RV2 evaluation in the game](#rv2-evaluation-in-the-game-2026-12-22)
- [Recommendation for Q-USR13 and RV3–RV4](#recommendation-for-q-usr13-and-rv3rv4)
- [RV3 implementation](#rv3-implementation-2026-12-22)
- [Earlier RM3 plan (2026-12-11)](#api-evidence-and-restrictions)

## RV1 inventory (2026-12-22)

Source: the publishers' own Modrinth projects, Maven repositories and source
repositories, read on 2026-12-22. Hashes were computed from the downloaded files
and match Modrinth's SHA-512.

| Minecraft | Fabric artifact | Status | License | File and SHA-256 |
| --- | --- | --- | --- | --- |
| 26.3 | [Just Enough Items (JEI)](https://github.com/mezz/JustEnoughItems) `31.25.0.136` | beta, 2026-12-05 | MIT | `jei-26.3-fabric-31.25.0.136.jar`<br>`7665547a829a2a4dc81c642e8b700e8c02e0029d7484853c1313991d112a0cce` |
| 26.3 | [MezzConfig](https://github.com/mezz/MezzConfig) `0.7.6` | beta, 2026-12-20 | MIT | `mezz_config-26.3-fabric-0.7.6.jar`<br>`e2000edde218440568ea913cefda165cbed1c6fe6a799b2ab37f0a31b1196f6a` |
| 26.3 | [MezzConfigGUI](https://github.com/mezz/MezzConfigGui) `mc26.3-0.6.6` | beta, 2026-11-12 | MIT | `mezz_config_gui-26.3-fabric-mc26.3-0.6.6.jar`<br>`b8d0bd95e43a5c419104faf22778b84420a2b09cfd264eca7b8a0858ddbab519` |
| 26.3 | [Roughly Enough Items (REI)](https://github.com/shedaniel/RoughlyEnoughItems) `26.3.825+fabric` | release, 2026-12-13 | MIT | `RoughlyEnoughItems-26.3.825.jar`<br>`3730d59fa662a9ebe67f41dc9a7c0cf7216c3026579b2a91c35eb47ec88a0190` |
| 26.3 | [Architectury API](https://github.com/architectury/architectury) `22.1.8+fabric` | release, 2026-12-22 | LGPL-3.0-only | `architectury-fabric-22.1.8.jar`<br>`0d4b08c6984e65c5894b9affee93ac050e713ba203684bdcc202b5f78ab04838` |
| 26.3 | [Cloth Config API](https://github.com/shedaniel/ClothConfig/) `26.3.172+fabric` | release, 2026-12-13 | LGPL-3.0-only | `cloth-config-fabric-26.3.172.jar`<br>`2e992b7e2311c4c652b64798924f24e021b4207314bc80e3e7a6ee99a0143529` |
| 26.4 | [Just Enough Items (JEI)](https://github.com/mezz/JustEnoughItems) `32.5.0.18` | beta, 2026-12-20 | MIT | `jei-26.4.1-fabric-32.5.0.18.jar`<br>`14f274c59977b786a181492bb1206604e45d1ad00cabfbafd982d0b859594f66` |
| 26.4 | [MezzConfig](https://github.com/mezz/MezzConfig) `0.7.6` | beta, 2026-12-20 | MIT | `mezz_config-26.4.1-fabric-0.7.6.jar`<br>`6b3c11ea83df96c6bcceca4e5cf08e4e57da77d1a1759c55f772fd5208b15243` |
| 26.4 | [MezzConfigGUI](https://github.com/mezz/MezzConfigGui) `mc26.4.1-0.6.8` | beta, 2026-12-20 | MIT | `mezz_config_gui-26.4.1-fabric-mc26.4.1-0.6.8.jar`<br>`35be023728251b1908db191ba0ef47504d56c07060484807f8fef27e455af0d7` |
| 26.4 | [Roughly Enough Items (REI)](https://github.com/shedaniel/RoughlyEnoughItems) `26.4.827+fabric` | release, 2026-12-20 | MIT | `RoughlyEnoughItems-26.4.827.jar`<br>`c707c8d0926ae052466c377d245eb9b9b4013a9d6a870a648c5918c357c0aa56` |
| 26.4 | [Architectury API](https://github.com/architectury/architectury) `23.2.3+fabric` | release, 2026-12-14 | LGPL-3.0-only | `architectury-fabric-23.2.3.jar`<br>`a7d9069ee090054821ad79544f13d70b639e027561421b5a845fa27c5930bfcd` |
| 26.4 | [Cloth Config API](https://github.com/shedaniel/ClothConfig/) `26.4.173+fabric` | release, 2026-12-13 | LGPL-3.0-only | `cloth-config-fabric-26.4.173.jar`<br>`a3b446ec213d497910e974ff6885fcda4f82d86d6f1caf2cca7593125943e909` |

| Viewer | Fabric 26.3 and 26.4 | NeoForge 26.3 and 26.4 | Forge 26.3 and 26.4 |
| --- | --- | --- | --- |
| JEI | Available; the publisher marks these builds **beta** | Beta | None found |
| REI | Available, **release** | Beta | None found |
| EMI | **No official build.** The newest official one is 1.1.24 for Minecraft 1.21.1 | None | None |

- **Dependencies.** JEI requires MezzConfig and Fabric API; MezzConfigGUI is
  optional. REI requires Architectury, Cloth Config and Fabric API. The
  project's Fabric API and Loader pins satisfy all of them.
- **Public API artifacts** (compile only):
  - JEI: `mezz.jei:jei-26.3-common-api:31.25.0.136` and
    `mezz.jei:jei-26.4.1-common-api:32.5.0.18`, from `maven.blamejared.com`;
  - REI: `me.shedaniel:RoughlyEnoughItems-api:26.3.825` and `26.4.827`, plus
    `me.shedaniel.cloth:basic-math:0.6.1` for its rectangles, from
    `maven.shedaniel.me`.
- **Upstream restrictions.** The MIT parts allow use with attribution.
  Architectury and Cloth Config are LGPL-3.0-only. Nothing is redistributed: the
  JARs are test fixtures pinned by SHA-256 in
  `tests/acceptance/compatibility-mods.json`, and no viewer class enters a
  Unified JAR. JEI's 26.4 file is named after Minecraft 26.4.1 and accepts
  `>=26.4 <26.5`.
- **EMI disposition [Approved 2026-12-22, Q-RV4]:** `NOT_APPLICABLE` on 26.3 and 26.4, because
  no official build exists. Unofficial forks and bridges were not evaluated and
  do not count. Recheck before REL1; 1.21.1 belongs to MV-Legacy.
- **Not checked here:** NeoForge and Forge at run time, 26.1, 26.2 and
  1.21.x. Those cells keep their [MV0](mv0-compatibility.md) status.

## RV2 evaluation in the game (2026-12-22)

**Prototype.** `:tests:recipe-viewers`, a development-only module that no
product JAR contains and no workflow builds. It compiles against the API
artifacts alone, uses no Mixin and reads no viewer internals. It ran with the
packaged Unified Client and the official viewer JARs, with Portuguese
selected, in a real world and a real chest screen.

| Case | 26.3 | 26.4 |
| --- | --- | --- |
| `RV2-JEI` (JEI alone) | **PASS** | **PASS** |
| `RV2-REI` (REI alone) | **PASS** | **PASS** |
| `RV2-JEI-REI` (both installed) | **PASS** | **PASS** |

Runs: `run-tyvascch` (26.3) and `run-03jimdqf` (26.4), commit `913c97a`. Command:
`python3 tests/acceptance/runner.py --suite rv2 [--minecraft 26.4] --online`
(at that commit; RV3 replaced the prototype and its suite).
These are discovery evidence, not formal acceptance.

### How each viewer is reached

**JEI: wrap the search storage.** The aliases that blocked Q-USR13 are not
needed. JEI has a second public entry point:

```java
// mezz.jei.api.IModPlugin
void registerAdvancedSearch(IAdvancedSearchRegistration registration);
// mezz.jei.api.registration.IAdvancedSearchRegistration
ISearchStorageBuilderFactory getDefaultSearchStorageBuilderFactory(); // since JEI 30.15.0
void replaceSearchStorage(ISearchStorageBuilderFactory factory);      // since JEI 30.13.0
// mezz.jei.api.search.ISearchStorage<T>
void getSearchResults(String token, Consumer<Collection<T>> results);
```

The prototype delegates everything to JEI's default storage. For the name
index only, it adds the elements whose name Unified Search also finds, and
only while the feature is on. JEI asks once per term and combines the terms
itself, so its grammar still applies.

**REI: an input method.** REI's `InputMethod` (public, marked experimental)
turns a typed term into what REI matches:

```java
// me.shedaniel.rei.api.client.plugins.REIClientPlugin
void registerInputMethods(InputMethodRegistry registry);
// me.shedaniel.rei.api.client.search.method.InputMethod<T>
Iterable<T> expendFilter(String filter);
boolean contains(String str, T filter);
```

**Refresh.** A client tick compares the switch and the item search
generation (language, resources, tags) with what the current data was built
from. When they differ, it rebuilds the data and runs the current search
again: through `REIOverlay.queueReloadSearch()` on REI, and on JEI by clearing
and restoring the filter text, because JEI has no public "search again".

### Results

| Question | JEI | REI |
| --- | --- | --- |
| Live on and off with the search text kept, no reload | **Works.** The open list changes at once; plugins are not restarted | **Works**, same |
| Portuguese alias (`isqueiro`) and typo (`elyrta`) | Found only while on | Found only while on |
| English name with Portuguese selected (`elytra`) | Found only while on | REI finds it alone: it searches identifiers by default |
| Terms in both languages (`picareta diamond`) | Found only while on | Found alone, for the same reason |
| Registered aliases | **Static**: still found with Unified Search off, as Q-USR13 said | Not used |
| Tag queries (`#logs` in JEI, `$logs` in REI) | Unchanged | Unchanged |
| Combined with `@mod`, `\|` and quotes | Respected | Respected |
| Exclusion (`-term`) | Also removes what Unified adds | REI keeps the item, **with or without Unified**: a negated term passes if any of name, tooltip or identifier lacks the word |
| Language change | Follows; plugins are not restarted | Same |
| Resource reload and `/reload` | Follows; `/reload` restarts plugins once | Same |
| Recipes and uses by API, Escape back to the chest | Works | Works |
| `R` over a slot | Opens recipes | Opens recipes |
| Typing `r`, `u`, `a` in Inventory Search | Stays in the field | Stays in the field |
| `Ctrl+F` | Focuses JEI's search | **Focuses nothing**: REI has no default key for it, and Unified gives the shortcut up whenever a viewer is installed |
| Unified tabs and search field against the item panel | No overlap | No overlap, nor with REI's own search field |
| Exclusion areas | Honoured: the list moves below the area | Honoured: the list becomes narrower |
| Shulker Preview, item tooltip, tab selection | Work beside the panel | Same |

Placement covers GUI scales 1 to 4 where the window allows them, at
1920×1080, 1280×720 and 854×480: nine combinations, on a single chest with two
Shulker Box tabs.

**Both viewers installed.** The game starts, every check above passes for
each viewer, and Unified's adapters do not disturb each other. The viewers do
conflict with **each other**: their item panels are drawn over one another, and
which of them answers `R` changed from run to run on the same version. Unified
cannot fix that.

### Limits found

- **Items are matched by their displayed name**, because JEI's stored elements
  are opaque. In vanilla (Portuguese) one name is shared: the 22 music discs
  are all "Disco Musical", so a match on one lists all 22. Modded items were not
  measured.
- **JEI allows one replacement.** Its documentation says the last plugin that
  replaces the storage wins, so another mod using the same hook (for example a
  pinyin search) would disable Unified's additions, or the reverse. Nothing
  breaks, but it cannot be combined.
- **REI allows one selected input method.** The player chooses it in REI's
  settings and there is no public call to select it. The test wrote REI's own
  configuration file; a product must not. Players of a pinyin or similar method
  would have to give it up.
- **JEI before 30.13** has no such hook. By the MV0 census that includes the
  JEI build for Minecraft 26.1. 1.21.x must be checked target by target in
  MV-Legacy.
- **Typo tolerance.** Unified applies it only when nothing else matches. The
  JEI wrapper can see JEI's own results and keep that rule; REI's input method
  cannot.
- **Not evaluated:** NeoForge, the creative and survival inventory screens,
  double chests, the recipe book open beside a viewer, large modpacks, search
  speed (benchmarks are suspended), and screen readers.

## Recommendation for Q-USR13 and RV3–RV4

| Option | Live switch | Cost and risk |
| --- | --- | --- |
| **0. Public search hooks (recommended)**: JEI storage wrapper, REI input method | **Yes, shown in the game** | Two small adapters. JEI's hook is recent and REI's is experimental, so each pinned version needs a check. REI needs one choice by the player |
| 1. Registration-only aliases with a documented boundary | No: changes wait for a rejoin or `/reload` | JEI only; no typo tolerance; a switch that says "off" while aliases still work |
| 2. A Unified-owned search surface that hands the item to the viewer | Yes, everywhere | A new interface to design, translate and test. The hand-off itself works (recipes and uses by API). Best kept as the fallback for JEI versions without the hook |
| 3. Upstream proposals | Later | Worth making, but no release date. For JEI: a public "search again" and combinable storages. For REI: additive term expansion that does not replace the player's input method |

**Proposed contract (Q-USR13, option 0):**

1. With Unified Search on, a viewer finds everything it finds alone plus
   Unified's matches; with it off, exactly what it finds alone. The change is
   immediate and nothing is reloaded.
2. The viewer keeps its grammar, order, tags, mod filter and shortcuts.
3. No Mixin into a viewer, no internal class and no edit of a viewer's
   configuration. A viewer without the needed API gets no search integration,
   and Unified Settings says so.
4. Each viewer is supported alone. JEI and REI together must not crash, and is
   not presented as a supported combination.

**RV3** built this ([record](#rv3-implementation-2026-12-22)). **RV4 (needs a
brief):** the same scenarios as release qualification for every advertised
tuple, NeoForge included once its client exists.

**Decisions [Approved 2026-12-22, PO brief]:**

| Id | Question | Decision |
| --- | --- | --- |
| **Q-USR13 [Approved]** | The contract above | Option 0; option 2 only as an explicitly documented fallback (not needed so far) |
| **Q-RV1 [Approved]** | Compile-only dependencies on the JEI and REI API artifacts and their two Maven repositories in the client | Yes, compile-only |
| **Q-RV2 [Approved]** | REI: ask the player to select "Unified" as REI's input method, or leave REI's search alone and integrate only layout and keys? | Offer it as an option with clear instructions; never change REI's configuration |
| **Q-RV3 [Approved]** | Do beta viewer builds qualify? JEI's 26.3 and 26.4 builds are all beta | Yes, by exact tested version |
| **Q-RV4 [Approved]** | EMI `NOT_APPLICABLE` on 26.x | Yes, recheck before REL1 |

## RV3 implementation (2026-12-22)

What was built is in the
[specification](../qol/specifications/unified-search-v1.md#17-recipe-viewers-rv3-2026-12-22).
The prototype became the permanent suite `rv3` in `tests/recipe-viewers`; its
probes only observe the viewers through their public API.

**Results** (commit `6b3daa7`, plan `rv3`, 2026-12-22; 34 scenarios, all PASS):

| Case | 26.3 baseline / optimized | 26.4 baseline / optimized |
| --- | --- | --- |
| `RV3-NONE` | PASS / PASS | PASS / PASS |
| `RV3-JEI` | PASS / PASS | PASS / PASS |
| `RV3-REI` | PASS / PASS | PASS / PASS |
| `RV3-JEI-REI` | PASS / PASS | PASS / PASS |
| `RV3-JEI-REPLACED` | PASS / PASS | PASS / PASS |
| `AT1-SETTINGS` | PASS / PASS | PASS / PASS |
| Regressions: `AT2-UNIFIED-SEARCH`, `AT2-INVENTORY-SEARCH`, `AT2-TABS`, `AT2-SETTINGS`, `SA2-FABRIC` | PASS | PASS |

Runs: `run-gkjy4576` and `run-c7rf0azs` (26.3), `run-356f1qqa` and
`run-y044fe9w` (26.4). Command:
`python3 tests/acceptance/runner.py --profile fast --feature recipe_viewers [--minecraft 26.4]`.

### Found while building it

- **REI, click handling.** `InternalWidgets$LateRenderableWidget`, the wrapper
  around REI's (normally invisible) "recipes not full" warning, answers every
  click inside its bounds: about x 12–115 and y 10–84 at 1280 × 720, scale 3.
  A Unified tab there was highlighted on hover but never received the click.
  Seen on 26.3.825; the wrapper class is the same in 26.4.827. Hence no tabs
  column with REI. Worth reporting upstream.
- **REI, submenus** are drawn without text in 26.3.825 and 26.4.827.
- **REI compiles the typed text with the input method of that moment**, so
  Unified empties and restores the text when the method or the switch changes.
  JEI needs the same because it keeps the last result.
- **JEI alone lists everything for `word -word`** when `word` matches
  nothing. With Unified the word does match, so the exclusion leaves nothing.
- **Both installed:** each viewer's search follows Unified. Their panels cover
  one another and both answer `Ctrl+O`.

### Minecraft 1.21 to 1.21.10 on Fabric (2026-12-29)

Official releases on Modrinth, and what the scenarios showed (development checks, not release qualification):

| Minecraft | REI | JEI | EMI |
| --- | --- | --- | --- |
| 1.21.10, 1.21.9 | 21.9.813 | 1.21.10 only, beta 26.3.0.31, no search API to extend | None |
| 1.21.8, 1.21.7, 1.21.6 | 20.0.811 | None | None |
| 1.21.5 | 19.0.809 | None | None |
| 1.21.4 | 18.0.815 | None | None |
| 1.21.3, 1.21.2 | 17.0.807 | None | None |
| 1.21.1 | 16.0.799 | 19.76.1.484: same search API as 27.x, so Unified's plugin is built there | 1.1.24 |
| 1.21 | 16.0.799 | The same file names 1.21, but the MezzConfig it requires accepts 1.21.1 only: it cannot load | 1.1.12 |

Results are in the [handoff](../development/pre-rel1-handoff.md#desktop-session-of-2026-12-29).

- **Architectury 14.0.4** (Minecraft 1.21.2 and 1.21.3), which REI needs there, reports every key release as one more
  key press (`MixinKeyboardHandler.wrapKeyReleased` fires the pressed event; 15.0.3 is right). REI's own `Ctrl+O`
  therefore undoes itself for every player, with or without Unified. The scenario sends the press alone there.
- **EMI** has no adapter in Unified; whether it gets one for two versions is open ([restrictions](#api-evidence-and-restrictions)).

### Not covered

NeoForge, large modpacks, screen readers, search speed (benchmarks are
suspended) and Minecraft 26.4.1 (Q-RR4).

## API evidence and restrictions

| Viewer | Public entry points and observations | Upgrade risk |
| --- | --- | --- |
| JEI | `IModPlugin` and `@JeiPlugin`. `IIngredientAliasRegistration` adds aliases during registration. The prior 26.3 audit found runtime interfaces read aliases and cannot remove or replace them. `IGuiHandlerRegistration` exposes GUI integration. Check `IJeiRuntime` lifecycle and live capabilities per pin | Legacy API artifact coordinates, loader-specific discovery and 26.4 beta. Keep native query syntax, ingredient focus and overlay toggle. No internal index mutations |
| REI | `REIClientPlugin`, `EntryRegistry`, `SearchProvider` and `ExclusionZones` are published source surfaces. Verify whether the pinned API supports alias registration/rebuild and whether search providers are intended extension points. Entry-stack registration alone does not establish search compatibility | REI major lines and transitive dependencies change across targets. Recheck alias lifecycle, tooltip aggregation and plugin metadata on each |
| EMI | `EmiPlugin`, `EmiRegistry` and `EmiApi`. Public registry supports alias registration and exclusion areas. Screen bounds API is marked experimental. Prove how searches rebuild after resource/locale reload and whether aliases can be removed | Upstream supported-version listing ends at 1.21.1 at this census. Newer forks do not automatically qualify as official EMI. Verify compatibility bridges independently |

[JEI developer wiki](https://github.com/mezz/JustEnoughItems/wiki),
[JEI alias API](https://github.com/mezz/JustEnoughItems/blob/26.3/Common/src/api/java/mezz/jei/api/registration/IIngredientAliasRegistration.java),
[REI client API](https://github.com/shedaniel/RoughlyEnoughItems/tree/26.2/api/src/main/java/me/shedaniel/rei/api/client),
[EMI registry API](https://github.com/emilyploszaj/emi/blob/1.21/xplat/src/main/java/dev/emi/emi/api/EmiRegistry.java),
[EMI supported versions](https://modrinth.com/mod/emi/versions).

JEI and EMI repositories publish MIT licenses. REI's 26.2 license file
lists MIT and records bundled Auto Config as Apache-2.0. Confirm each
resolved release, transitive library, API binary and distribution channel
before fixture installation or dependency approval. Compile against official
public APIs, resolve runtime mods as external test fixtures, and keep all
viewer classes, resources and translations out of Unified archives.
[JEI repository](https://github.com/mezz/JustEnoughItems),
[REI license](https://github.com/shedaniel/RoughlyEnoughItems/blob/26.2/LICENSE),
[EMI repository](https://github.com/emilyploszaj/emi).

## Q-USR13 and behavior [Proposed]

*Superseded in part by [RV2](#recommendation-for-q-usr13-and-rv3rv4)
(2026-12-22); kept as the plan of 2026-12-11.*

The [existing JEI investigation](../qol/specifications/unified-search-v1.md#114-jei-lifecycle-us2-investigation-approved-requirement)
blocks the existing instant toggle semantics for registration-only aliases.
Deferring JEI itself no longer satisfies REL1. Prefer a public live alias
API if verified, or a separate Unified-owned search surface or recipe
handoff with immediate toggle and language refresh. If native viewer aliases
are mandatory and lack public removal, ask the PO to approve an explicit
viewer reload/rejoin boundary and localized pending-state UI. No forced
reloads. Compare the options on JEI, REI and EMI before approving parity.

- Share alias IDs, locale rules and Unicode corpus with Unified Search.
  Update a Unified-owned index on language/resource changes. Feed only
  approved aliases into viewer indices and preserve viewer grammar, native
  ordering and filters. Do not assume typo tolerance or folding inside all
  viewers.
- Place adapters by viewer API family, Minecraft version and loader.
  A missing or unsupported viewer is diagnosed locally. For a supported
  viewer, expose only the verified capabilities and record test variants.
- Coordinate inventory field bounds, viewer exclusion rectangles,
  tooltip precedence, keyboard focus and keybinding conflicts through
  existing UI coordination. Preserve Esc, mouse wheel, viewer shortcuts,
  recipe and uses actions, and feature-off behavior under each active
  overlay. Avoid synchronous expensive registry rebuilds during typing.

## Batches and autonomous evidence [Proposed]

1. **RV1** Pin per-tuple artifacts, API version ranges, transitive mods
   and licenses; verify missing cells using multiple publisher outlets.
   Start with the anchor rows, then API families and remaining tuples.
2. **RV2** Test public hooks and settle Q-USR13 and equivalent viewer
   lifecycle semantics. Compare startup, rejoin/reload, toggle and locale
   changes with English, Portuguese, accents and non-Latin corpus cases.
3. **RV3** Add independently loadable adapters and geometry/tooltip/key
   conflict checks. Validate one viewer at a time (and no viewer), then each
   supported pair and triple where upstream supports coexistence. Determine
   support from documentation/metadata and isolated launches. On coexistence
   assert no duplicate hooks, key handling or aliases, and persistent usable
   focus after toggling. Missing upstream combinations get an evidence-backed
   disposition. Document priority only after PO approval.
4. **RV4** Run exact shipped SHA across the full applicable matrix with
   machine-readable results. Add repro fixtures for upstream API breakage
   and optional-mod isolation without forcing all viewers.

**[Open]** Approve what counts as viewer integration parity, Q-USR13
reload versus Unified-owned interaction, how beta and archived viewers
qualify, and whether to pursue upstream API changes for uncovered
capabilities. Exact release-by-release API signature checks and runtime
coexistence remain unverified in this documentation milestone.
