# Unified Settings Integration (M2.0.3 discovery)

> **MDA-R0 (2026-12-08):** Settings becomes an internal system of the one
> Unified client [Approved 2026-12-08]. Provider discovery (Fabric
> entrypoints, NeoForge `modproperties`), the fixed-name platform class, the
> nested `unified_settings` mod and its independent version are proposed for
> removal; the workspace, preferences file, experimental gate, key and
> Options button stay ([consolidation discovery §7](../discovery/unified-consolidation-java-rust.md#7-settings-simplification)).
> **Implemented in R1 (2026-12-08): see [§26](#26-internal-settings-system-r1-implemented-2026-12-08).**
> **Written in Java since R2.3 (2026-12-09): see [§27](#27-settings-in-java-r23-implemented-2026-12-09).**
> §1–§25 are the history of the separately installed library.

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
The product direction in §1 was approved by the Product Owner on 2026-11-26.
Everything else is **[Proposed]** unless §17 records a decision. Nothing
here is implemented.

> **Status note (2026-12-05, repository audit):** the two sentences above
> describe this document as written on 2026-11-26 (§1–§17). The library was
> implemented afterwards and is now `1.3.0` (contract 1.2), nested in QoL
> and Optimizations: see §18 (runtime spike), §19 (foundation), §20
> (integrated workspace), §21 (shared switch), §22 (Home) and §23
> (experimental gate). Where §2–§16 and §18–§23 differ, the implementation
> records win.

## 1. Product requirements [Approved 2026-11-26]

- One shared settings screen for the installed Unified mods.
- Each mod stays independently installable. The screen shows only installed
  mods and only available features; nothing appears as a placeholder.
- Unified: QoL's settings work without Optimizations, and Optimizations'
  settings work without QoL. Graphics joins later.
- Each mod owns its configuration, validation and persistence. No mandatory
  dependency between QoL and Optimizations.
- Changes apply immediately (auto-apply) where supported.
- Hierarchy: Unified Settings → mod → category → feature → settings. For
  example, Unified: Optimizations → Network → Fast IP Ping.
- Entry points: one configurable key (proposed default `U`), one button in
  Minecraft's Options screen, the same screen from any installed mod. No
  duplicate keys, buttons or competing screens. Existing QoL settings and key
  preferences are not lost.

## 2. Current state (verified in the repository, 2026-11-26)

- **QoL Core:** `CoreRuntime`, `FeatureRegistry`, `FeatureLifecycle`, and
  `ConfigurationService`, which writes `config/qol_unified/config.json`
  atomically with backups.
- **Descriptors:** `FeatureDescriptor` (id, category, default, toggle mode,
  settings, conflicts, `SettingsRule`) and `SettingDescriptor` (Boolean,
  Integer, Enum, Map).
- **The workspace:** `SettingsScreen` with `SettingsNavigation`, `NavList`,
  `PanelList`, `FeaturePanel`, `SettingRows` and `FeatureSwitch`. It works
  through one `SettingsDraft`, committed after every valid change
  ([settings-ux-v1.md §18](../qol/design/settings-ux-v1.md)).
- **Feature hooks into the workspace:**
  - `FeatureComparisons` (Food HUD, Shulker, Target Info samples);
  - `FeatureActions` (Keyboard Map and Sound Control tool screens);
  - `DraftScreen`, which Sound Control's preview follows.
- **Entry points:**
  - One QoL key mapping, `key.qol_unified.open_settings`, unbound by default,
    in the "Unified: QoL" category; it opens the workspace in game or on the
    title screen.
  - No Options-screen button.
  - Sound Control adds its own button to Music & Sound.
- **Optimizations:** no Core, settings or persistence yet. It owns
  `config/unified_optimizations/`.
- **Fabric facts:**
  - All mods share one class loader (Knot). Two different mod JARs containing
    the same class name collide, and which copy loads is undefined.
  - Nested ("jar-in-jar") mods with the same mod id, carried by several
    mods: Fabric's documentation does not describe how they are resolved.
    Fabric Loader 0.20.1's resolver (`ModResolver`, `ModPrioSorter`)
    selects one candidate per mod id and orders candidates by version, which
    indicates that the highest nested version loads. It also contains a
    "duplicate mod" error path. **Verified at runtime in M2.1.0 (§18):** one
    copy loads, namely the highest version that satisfies every `depends`
    range.
  - Key mappings must be registered during client initialization.
  - Custom entrypoints (`FabricLoader.getEntrypointContainers(name, type)`)
    list the mods that declare one, without classpath scanning.
- **Key `U`:** no vanilla 26.3 default binding (scancode 24, `KEY_U`, appears
  in none of the `Options` defaults).

## 3. Alternatives

### A. Shared settings library, nested in each mod [Proposed: recommended]

- **What it is:** a small library mod, `unified_settings` (Kotlin, module
  `:libs:settings`, its own version). It holds:
  - the settings contract;
  - the workspace screen (generalized from QoL's);
  - the one key mapping;
  - the Options button.
- **Packaging:** every Unified mod **includes it as a nested JAR**
  (`include(project(":libs:settings"))`). That one copy loads depends on the
  loader's de-duplication of nested mods (§2, R6).
- **At runtime:**
  - Fabric loads exactly one copy: the highest bundled version that satisfies
    every installed mod's `depends` range (§18), bundled by any installed
    Unified mod. That copy registers the key, the button and the screen.
  - Each mod contributes through a custom entrypoint, `unified-settings`.
- **Classloader:** one copy, one mod id, no duplicate classes.
- **Players:** install nothing extra. A Unified mod alone still carries the
  library.
- **Version skew:** the loader picks the highest version allowed by every
  range (§18). The contract
  changes only additively within a major version, and each mod declares
  `"unified_settings": ">=x.y <(x+1)"` in `depends`. An incompatible
  combination then fails at startup with Fabric's clear message instead of at
  runtime.
- **Ownership:** unambiguous. The single loaded library owns the key, button
  and screen; the mods own their data.
- **Cost:** it changes the monorepo rule "no shared runtime library" (Q-US1).
  QoL's workspace code moves into the library behind a provider contract.

### B. Optional cross-mod integration with per-mod fallback UIs [Proposed: not recommended]

- **What it is:** each mod keeps its own screen, key and button. When several
  are installed, one becomes the coordinator, for example the first
  alphabetically, or the one with a marker entrypoint. It hides the others'
  keys and buttons and shows a combined view.
- **Problems:**
  - The combined view needs shared types. Without a shared library they must
    be duplicated (class collisions) or reached reflectively (fragile,
    against project rules).
  - Every mod ships a full settings UI: duplicated code, plus drift between
    mods released at different times.
  - Hiding another mod's already-registered key mapping is not possible
    cleanly: key mappings are registered at startup and persist in
    `options.txt`. That leaves two keys.
  - Election order and version skew between two coordinators are
    hard-to-test edge cases.

### C. Dedicated, separately installed settings mod [Proposed: not recommended]

- **What it is:** a standalone "Unified Settings" mod that the player installs.
- **If required:** every mod depends on it, which is an extra install. A mod
  installed without it fails to start.
- **If optional:** each mod still needs its own fallback UI, which brings back
  B's duplication and two-key problem.

It is effectively A without the nesting, with a worse installation
experience.

### Comparison

| Criterion | A (nested library) | B (fallback + coordinator) | C (separate mod) |
| --- | --- | --- | --- |
| Runtime dependencies for players | None extra (nested) | None | One extra mod |
| Duplicate code | None | Full UI in every mod | None (if required) |
| Duplicate keys/buttons | Impossible (one copy) | Hard to avoid | None (if required) |
| Independent distribution | Yes | Yes | Weakened |
| Failure isolation | Per provider (try/catch at the contract) | Per mod | Per provider |
| Upgrading one mod alone | Yes; the newest library wins and stays compatible | Coordination drift | Needs the separate mod updated too |
| Graphics later | Add an entrypoint | Third coordinator candidate | Add an entrypoint |
| Classloader risk | None (one mod id) | High if types are shared | None |
| Complexity | One small library and one contract | Election plus duplicated UIs | Like A, plus an install step |

## 4. Recommendation [Proposed]

**A, the shared library nested in each mod.** It is the only option that gives
one key, one button and one screen without an extra install or duplicated
UIs, and it relies on a standard Fabric mechanism (nested JARs and
de-duplication by mod id). It adds no framework: one interface, one
entrypoint name and one screen.

## 5. Dependency diagram [Proposed]

```text
          build time (Gradle)                           runtime (Fabric Loader)
 :mods:qol ─────────┐                          unified-qol.jar ──┐ nested unified_settings 1.2
                    ├─ compileOnly + include ─►                  ├──► one unified_settings (1.2) loaded
 :mods:optimizations┘   :libs:settings         unified-optimizations.jar ┘ nested unified_settings 1.1
                                                       │
 QoL never depends on Optimizations;                    unified_settings ──entrypoint "unified-settings"──►
 Optimizations never depends on QoL.                      QoL provider, Optimizations provider (each owns its data)
```

## 6. Registration and ownership contract [Proposed]

Kotlin interfaces in `unified.settings.api` (Java-callable), roughly:

```kotlin
interface SettingsProvider {           // a mod's entrypoint "unified-settings"
    val module: ModuleInfo             // id, translated name, order (QoL 10, Optimizations 20, Graphics 30)
    fun categories(): List<CategoryInfo>
    fun features(): List<FeatureEntry> // descriptors: id, category, name/description keys, switch, settings
    fun session(): SettingsSession     // a fresh draft over the mod's own configuration
}

interface SettingsSession {            // owned and implemented by the mod
    fun value(feature: String, key: String): Any?
    fun set(feature: String, key: String, value: Any?): Validation  // field-level errors, incl. cross-field rules
    fun commit(): CommitResult         // validate → save → apply, entirely inside the mod
    fun revert()
    fun status(feature: String): FeatureStatusInfo
}
```

- **Setting types:** the contract's types mirror QoL's `SettingDescriptor`
  kinds (Boolean, Integer with range, Enum, Map summary) and `SettingsRule`
  violations.
- **QoL:** QoL adapts its Java descriptors and `SettingsDraft` to the
  contract. Its Core is unchanged.
- **Optimizations:** implements a small store of its own when its first
  setting is approved (Q-US8).
- **Discovery:** once, on the first opening of the screen, through
  `getEntrypointContainers("unified-settings", SettingsProvider::class.java)`.
  Cached for the session; no scanning and no repeated reflection.
- **Failure isolation:** every provider call is wrapped. A provider that
  throws shows its module with an error line, it is logged with the mod id,
  and the other modules keep working.
- **Extensions:** comparisons and tool actions (Keyboard Map, Sound Control)
  become optional provider capabilities, so QoL keeps them.
- **Live preview:** Sound Control's preview, which follows the shown draft,
  needs a "draft shown / hidden" callback on the session (risk R2).

## 7. Keybinding coordination [Proposed]

- **One key:** the loaded library registers `key.unified_settings.open`,
  "Open Unified Settings", in a "Unified" category, default **`U`**
  (Q-US2). The mods register no settings key of their own.
- **Moving QoL's old key** (`key.qol_unified.open_settings`, unbound by
  default):
  - On the first start with the library, if the player had bound the old
    key, the library assigns that binding to the new key once.
  - The library reads the old value from `options.txt` through vanilla's
    loaded options before it is lost (Q-US3).
  - Players who never bound it simply get `U`.
- **Keyboard Map** lists the new key automatically, as with every key
  mapping.

## 8. Options button [Proposed]

- **Placement:** the loaded library adds one "Unified Settings…" button to
  Minecraft's Options screen through `ScreenEvents.AFTER_INIT`. It goes in
  the grid area that vanilla leaves free, laid out from the screen's own
  widgets, never fixed coordinates (Q-US4).
- **No duplicates:** only one library copy exists.
- **Unchanged:** Sound Control's Music & Sound button.
- **Placement since FR1.1:** centered between the top controls and the grid;
  see §29.1.

## 9. Installation scenarios [Proposed]

| Installed | Behavior |
| --- | --- |
| QoL only | The library nested in QoL loads. Key, button and screen show "Unified: QoL" only. Everything QoL has today. |
| Optimizations only | The library nested in Optimizations loads. Its features only, once it has settings. Until then: the module's description and "no settings yet", no placeholder features. |
| Both | One library (the newer copy). Both modules, ordered QoL, Optimizations. One key, one button. |
| Neither | Nothing (the library exists only inside a Unified mod). |
| Graphics later | It adds the nested library and one provider. |
| Mismatched versions | The loader picks the highest library version that every mod's range allows. Compatible within a major version; unsatisfiable ranges give Fabric's startup error naming the mods (§18). |

## 10. Configuration ownership [Proposed]

- **Data stays with each mod.** The library never reads or writes a
  configuration file. Each `SettingsSession` talks to its own mod's storage:
  - QoL: `ConfigurationService`, `config/qol_unified/config.json`;
  - Optimizations: `config/unified_optimizations/config.json`, when it exists.
- **No shared file and no migration.** QoL's schema is unchanged.
- **Commits are per module.** A save failure is shown in that module's panel
  with Retry and Undo, and never blocks or reverts another module.
  Validation messages stay at the field.
- **Removing a mod** removes its provider. The others are unaffected and
  nothing of the removed mod is touched.

## 11. UI design [Proposed]

- **Baseline:** QoL's approved workspace, unchanged in look: the same
  sidebar, panel, switch, rows, comparisons, auto-apply and single Back.
- **Sidebar:** module groups above categories, for example "▼ Unified: QoL"
  then its categories, collapsible like categories today. With one module
  installed, the module row may be omitted (Q-US6).
- **Panel header:** shows the owning module next to the feature name.
- **Search:** covers every installed module; results show their module.
- **Keep:** keyboard navigation, narration and the responsive drawer.

## 12. Lifecycle and performance [Proposed]

- **Startup:** the library initializer registers the key mapping and the
  Options hook (cheap). Providers are only read when the screen first opens.
- **Data:** settings are read from each mod's already-loaded configuration.
  No background threads, no per-frame work, no scanning.
- **Disable vs removal:** disabling a feature is per mod, as today. Removing a
  mod means its provider simply does not exist.
- **Shutdown:** nothing to do. Each mod has already persisted its own
  commits.

## 13. Acceptance criteria [Proposed]

1. **US-AC-1:** QoL alone: one key (default `U`), one Options button, and the
   workspace with all QoL features as today.
2. **US-AC-2:** Optimizations alone: the same key and button. The screen
   shows only Unified: Optimizations, with no QoL code loaded.
3. **US-AC-3:** both installed: exactly one key mapping and one Options
   button, and one library copy in the loader's mod list.
4. **US-AC-4:** the hierarchy is module → category → feature, and only
   available features appear.
5. **US-AC-5:** search finds features and settings of both modules and shows
   their owner.
6. **US-AC-6:** each module's settings persist only to its own file.
   Restarting keeps both.
7. **US-AC-7:** auto-apply per module, as in QoL today.
8. **US-AC-8:** a simulated save failure in one module shows Retry and Undo
   there and leaves the other module's changes and file untouched.
9. **US-AC-9:** a provider that throws is isolated with an error line, and
   the rest works.
10. **US-AC-10:** an old QoL custom binding carries over to the new key once,
    and players without one get `U`.
11. **US-AC-11:** Keyboard Map lists the key, and Sound Control's specialized
    screen and preview behave as today.
12. **US-AC-12:** removing one mod leaves the other's settings and file
    intact.
13. **US-AC-13:** with two different library versions nested, the highest
    one that every range allows (normally the newest)
    loads and both providers work; an incompatible major version is refused
    at startup with a clear message.

## 14. Testing plan [Proposed]

- **Unit tests (library):**
  - module ordering and the navigation tree;
  - search across modules;
  - failure isolation with a throwing fake provider;
  - commit isolation between two fake sessions;
  - the key carry-over logic on recorded `options.txt` values.
- **Game tests:** a library run configuration with the QoL and Optimizations
  modules selectable, covering three scenarios: QoL only, Optimizations
  only, both.
  - Each asserts the key count, the Options button count, the tree, search,
    persistence and save-failure isolation.
  - Version skew: an older library JAR added through `fabric.addMods`.
- **Regression:** the existing QoL settings, Keyboard Map and Sound Control
  scenarios, then the full QoL suite once when the integration lands.
- **Targeted testing policy:** focused runs during development, the full
  run at milestone closure.

## 15. Risks [Proposed]

- **R1: contract drift.** A provider compiled against a newer library than
  the loaded one cannot happen if each mod's `depends` lower bound is the
  contract version it was compiled against (§18.4).
  A careless breaking change inside a major version would break older mods.
  Mitigation: additive-only rule and a compatibility test with the previous
  library JAR.
- **R2: Sound Control's preview** depends on QoL's `DraftScreen` and
  `SettingsDraft`. The contract needs a session-visible hook, or the
  specialized screen keeps its own path. To be resolved in the
  implementation spec.
- **R3: the move of QoL's UI code** into the library is the largest change.
  Visual regressions are covered by the existing settings screenshots.
- **R4: carrying over a key binding** touches the player's options. It must
  happen once, only when the old key was customized, and through vanilla's
  options API.
- **R6 [Resolved by the M2.1.0 spike, §18]: nested-library de-duplication
  is not documented by Fabric.** It is
  inferred from Loader 0.20.1's resolver code (§2). Before any other M2.1
  work, a spike builds two mods nesting different `unified_settings`
  versions and confirms that exactly one, the highest, loads (US-AC-13). If
  it does not, the recommendation is revisited before any code moves.
- **R5: `U` may clash with other mods.** Keyboard Map shows conflicts, and
  the key stays rebindable.

## 16. Next milestone [Proposed]

**M2.1, Unified Settings library:**

0. Spike for R6: confirm nested-library de-duplication with two test mods.
1. Create `:libs:settings` (Kotlin), with the contract, the screen
   generalized from QoL's, the key and the Options button.
2. Nest it in both mods and make QoL a provider.
3. Give Optimizations a provider that shows the module.

Optimizations' own settings follow with its first approved feature (Fast IP
Ping, after its open decisions).

## 17. Decisions

Recorded on 2026-11-26 (M2.1.0 brief). Approval of the product decisions
does not authorize implementing the shared workspace: that waits for the
spike result (§18) and a separate implementation brief.

- **Q-US1 [Approved 2026-11-26, conditional]:** alternative A, subject to
  runtime validation (§18). This amends the monorepo rule "no shared runtime
  library" for exactly one library, `unified_settings`, once the condition
  is met.
- **Q-US2 [Approved 2026-11-26]:** default key `U`.
- **Q-US3 [Approved 2026-11-26]:** preserve a custom binding of QoL's old
  settings key through a one-time migration to the new key.
- **Q-US4 [Approved 2026-11-26]:** one "Unified Settings…" button in
  Minecraft's Options screen.
- **Q-US5 [Approved 2026-11-26]:** module order QoL, Optimizations,
  Graphics.
- **Q-US6 [Approved 2026-11-26]:** hide the module navigation layer when only
  one Unified mod is installed.
- **Q-US7 [Approved 2026-11-26]:** library name "Unified Settings (Library)",
  independently versioned.
- **Q-US8 [Approved 2026-11-26]:** Optimizations owns its own minimal
  configuration persistence, with no dependency on QoL's Core.

## 18. Runtime spike results (M2.1.0, 2026-11-26)

### 18.1 Setup

- **Location:** `spikes/unified-settings-nesting/`, a separate Gradle build
  that never touches the production modules. Run it with
  `./gradlew -p spikes/unified-settings-nesting :runner:runSpike<Scenario>`
  after `./gradlew :mods:qol:jar :mods:optimizations:jar`.
- **Versions:** the monorepo's own Minecraft 26.3, Loader 0.20.1, Loom
  1.19.4, Fabric API and Fabric Language Kotlin, read from the root
  `gradle.properties`.
- **Library:** `unified_settings` in three versions with the same classes:
  - 1.0.0: contract `describe()`;
  - 1.1.0: adds `order()` with a default, an additive change;
  - 2.0.0: `describe()` removed and `title()` required, a breaking change.

  Each version registers one unbound key mapping (the production `U` key is
  not registered) and lists providers from the `unified-settings`
  entrypoint, catching each provider's failures.
- **Parents:** stand-ins that nest one library version each, the same way
  Loom's `include` does (`META-INF/jars/` plus a `jars` entry; compared with
  a real `include` build).
  - `spike_parent_a` is compiled against contract 1.0.
  - `spike_parent_b` is compiled against 1.1 and overrides `order()`.
- **Real mods:** copies of the production Unified: QoL and Unified:
  Optimizations JARs with the library nested into them. The production
  artifacts are only read.
- **Runner** (`spike_runner`): after the client starts, it records:
  - the loaded mod list;
  - each `unified_settings` instance, its version and its parent;
  - the library's init count;
  - the providers' answers;
  - how many copies of the library class exist;
  - how many spike key mappings exist.

  It writes these to `spike-result.txt` in the scenario's disposable run
  directory and closes the game.

### 18.2 Results (actual runtime, not compilation)

Unless a row says otherwise, every run had 1 library instance, init count 1,
1 library class copy, 1 key mapping, and no Fabric warnings.

| Scenario | Nested versions | Loaded | Providers |
| --- | --- | --- | --- |
| ParentsA100B110 | A 1.0.0, B 1.1.0 | **1.1.0** (from B) | Both work (A order 100 by default, B 20) |
| ParentsA110B100 (reversed) | A 1.1.0, B 1.0.0 | **1.1.0** (from A) | Both work |
| ParentsSameVersion | A 1.1.0, B 1.1.0 | 1.1.0 | Both work |
| BreakingWithRange (both `>=1.0.0 <2.0.0`) | A 1.0.0, B 2.0.0 | **1.0.0**: 2.0.0 is excluded by both ranges | Both work; B, compiled against 1.1, is served 1.0 |
| BreakingNoRange (no `depends`) | A 1.0.0, B 2.0.0 | **2.0.0** | Both fail with `AbstractMethodError`; the library's catch isolates them and the game runs |
| BreakingConflictingRanges (A `<2.0.0`, B `>=2.0.0`) | A 1.0.0, B 2.0.0 | Nothing: **startup refused** | Fabric's "Incompatible mods found!" names both mods and their ranges |
| QolOnly | QoL 1.0.0 | 1.0.0 (from `qol_unified`) | QoL starts normally (8 features) |
| OptimizationsOnly | Optimizations 1.1.0 | 1.1.0 (from `unified_optimizations`) | Optimizations starts normally |
| QolAndOptimizations | QoL 1.0.0, Optimizations 1.1.0 | 1.1.0 (from Optimizations) | Both start normally |
| QolAndOptimizationsReversed | QoL 1.1.0, Optimizations 1.0.0 | 1.1.0 (from QoL) | Both start normally |

The parents call the library's static API, and every run reported the
loaded version. Neither real mod has a dependency on the other; the mod list
shows only what each scenario installed.

### 18.3 Actual Fabric Loader behavior

- **One copy:** nested mods with the same id are reduced to one copy. There
  was no duplicate-mod error, no duplicate classes and no second
  initialization.
- **Which version:** the copy is the **highest version that satisfies every
  installed mod's `depends` range**, not simply the highest nested version
  (BreakingWithRange).
- **Unsatisfiable ranges** stop the game at startup with a clear message.
  This is the desired failure.
- **Without a range,** the highest version loads even when it breaks older
  providers. Ranges are therefore mandatory.

### 18.4 Contract rules for the implementation [Proposed]

1. **Lower bound = the contract version compiled against.** Each mod
   declares `"unified_settings": ">=<compiled contract> <<next major>"`.
   BreakingWithRange shows why: a mod compiled against 1.1 can otherwise be
   served 1.0, and any 1.1-only call would fail with `NoSuchMethodError`.
2. **Additive changes only** within a major version. New interface methods
   need defaults, and nothing public is removed or changed. 1.0 providers
   worked unchanged on 1.1.
3. **The library isolates every provider call** (verified with
   `AbstractMethodError`) and sorts providers by the approved module order
   (Q-US5). Entrypoint order is not something to rely on.
4. **The library's initializer stays idempotent and cheap.** It ran exactly
   once in every scenario.

### 18.5 Conclusion

**Alternative A remains viable** and meets the condition of Q-US1: one
instance, one initialization, one key mapping, and both parents reach the
selected API. Incompatibilities surface either at startup (ranges) or as
isolated provider failures.

**Remaining risks:**

- The spike library is Java; the production library will be Kotlin, so its
  `depends` must include Fabric Language Kotlin, which both mods already
  require.
- Mod-list UIs such as Mod Menu will show the nested library; the name is
  approved in Q-US7.
- The key-binding migration (Q-US3) and the Options button are untested
  until implemented.
- No implementation is authorized until a separate brief.

**Recommended first implementation step:** create `:libs:settings` (Kotlin,
version 1.0.0) containing only the contract and the coordinator (key `U`,
Options button, provider discovery and ordering). Nest it in both mods with
`include` and the range rule above. Then generalize QoL's workspace into it
in a later step.

## 19. Foundation (M2.1.1, implemented 2026-11-26)

### 19.1 Library

`:libs:settings`, mod id `unified_settings`, "Unified Settings (Library)",
version **1.0.0**, Kotlin, client-only.

- **Depends on:** Loader, Minecraft 26.3, Java 25, Fabric Language Kotlin,
  and Fabric API's key-mapping, screen and lifecycle modules.
- **Never depends on:** a Unified mod.

| Package | Content |
| --- | --- |
| `unified.settings.api` | `UnifiedSettingsProvider` (contract 1.0), `SettingsCategory`, `ModuleOrder` (QoL 10, Optimizations 20, Graphics 30), `Capabilities` (reserved names), `ContractVersion` |
| `unified.settings.registry` | `ProviderRegistry` and `ModuleEntry`: discovery, ordering, failure isolation |
| `unified.settings.ui` | `UnifiedSettingsScreen` (the temporary shell) and `ButtonPlacement` |
| `unified.settings` | `UnifiedSettingsClient`: the key and the Options button |

### 19.2 Contract 1.0

```kotlin
interface UnifiedSettingsProvider {          // Fabric entrypoint "unified-settings", one per mod
    val moduleId: String                     // the mod's Fabric id
    val nameKey: String                      // translation key of the module name (owned by the mod)
    val order: Int                           // ModuleOrder
    fun categories(): List<SettingsCategory> = emptyList()
    fun openSettings(parent: Screen?): Screen?   // the mod's current screen; null = nothing to configure
    fun capabilities(): Set<String> = emptySet()
}
```

- **Java:** implementable directly (`getModuleId()` and so on). Members
  with defaults are real default methods; QoL's provider is Java and a unit
  test covers this.
- **Deliberately absent:** feature descriptors, drafts and commits. Those
  belong to M2.1.2's workspace contract and will be additions with
  defaults, so contract 1.x stays compatible.
- **Discovery:** `ProviderRegistry.modules()` reads
  `getEntrypointContainers("unified-settings", …)` once, when the screen
  first opens, and caches it.
  - **Order:** `order`, then mod id.
  - **Failures:** a provider that throws while being created or read is
    logged with its mod id and listed as failed; the others work.

### 19.3 Packaging (exact declarations)

Both mods:

- `implementation(project(":libs:settings"))`, to compile against it.
- `include(project(":libs:settings"))`, which nests
  `META-INF/jars/unified-settings-1.0.0.jar` with a `jars` entry. No
  library class is copied into the mod's own JAR.
- `"unified_settings": ">=1.0.0 <2.0.0"` in `depends`. The build computes
  it from the library version compiled against: `>=<that> <<next
  major>.0.0`.
- `"unified-settings": [<provider class>]` in `entrypoints`.
- In development, Loom registers the library as its own mod
  (`sourceSet("main", ":libs:settings")`).

Unified: Optimizations therefore now needs Fabric API at runtime (the
library's key-mapping, screen and lifecycle modules). It also compiles with
Fabric API for development runs.

### 19.4 Entry points

- **Key:** `key.unified_settings.open`, "Open Unified Settings", default
  physical **`U`**, in the "Unified" category. Registered only by the
  library, so it exists once. It opens the shell when no screen is open.
- **Legacy key (temporary, removed in M2.1.2, §20.6):** Unified: QoL still registers
  `key.qol_unified.open_settings` (unbound by default), unchanged. With QoL
  installed there are therefore **two settings keys** in this stage: the
  shared one and QoL's legacy one. Duplicates are not eliminated yet; M2.1.2
  migrates a custom binding once (Q-US3) and removes the legacy key.
- **Options button:** "Unified Settings…" ("Configurações do Unified…"),
  added in `ScreenEvents.AFTER_INIT` of `OptionsScreen`.
  - `ButtonPlacement` takes the first spot that overlaps no widget: beside
    the Done button in the footer (left, then right), otherwise the header
    corners. If nothing fits, no button is added.
  - After a resize the old button is found by its translation key and
    replaced, so there is never a second one.
  - It is a vanilla button, so keyboard focus and narration work. It opens
    the shell with the Options screen as parent.

### 19.5 Temporary shell

`UnifiedSettingsScreen` is the integration shell, not the final workspace.

- **What it shows:** the title, one button per installed module in order,
  and Back. Escape and Back return to the parent.
- **QoL:** its button opens the existing workspace with the shell as
  parent. Its Back returns to the shell.
- **Optimizations:** shows "Unified: Optimizations has no configurable
  features yet."
- **Deferred:** Q-US6 (hiding the module layer with a single mod) applies
  to M2.1.2's workspace; the shell always lists the modules.
- **Configuration:** untouched by the library. QoL keeps
  `config/qol_unified/config.json`, its descriptors and auto-apply.
  Optimizations keeps its own directory and still has no settings file.

### 19.6 Validation

- **Unit tests (library):** 9.
  - Ordering by module order, never load order.
  - Equal-order tie-break.
  - Failure isolation for creation and identity reads.
  - One entry per module.
  - Defaults usable from Java.
  - Button placement at four window/scale combinations, the narrow-footer
    fallback, and "nothing rather than an overlap".
- **Runtime:** `:tests:settings-runtime` loads the **real production
  JARs** through `fabric.addMods`; the library is only on its compile
  classpath. The three scenarios QolOnly, OptimizationsOnly and Both all
  passed. Each checks:
  - exactly one `unified_settings`, version 1.0.0, nested in an installed
    mod;
  - exactly one `key.unified_settings.open` with default `U` and no other
    default-`U` binding;
  - the legacy QoL key only with QoL;
  - exactly one Options button, overlapping nothing, at GUI scales 1–2 at
    854×480 and 1–4 at 1920×1080, rebuilt on every scale change (a resize);
  - module order;
  - QoL opens its workspace and Back returns to the shell and then to
    Options;
  - Optimizations shows its "no configurable features yet" message;
  - `U` in a singleplayer world opens the shell and Escape returns to the
    game.
- **Logs:** no Mixin, class-loading or resolution errors.
- **QoL regressions run:** its Settings and Keyboard Map game tests pass
  with the library loaded in development.

### 19.7 Remaining for M2.1.2

- One merged workspace: module groups in the sidebar (hidden with a single
  module, Q-US6), QoL's panels hosted through an extended contract (feature
  descriptors, session, commit results as additions with defaults), and
  search across modules.
- Migrate a custom binding of `key.qol_unified.open_settings` to
  `key.unified_settings.open` once, then remove the legacy key (Q-US3).
- Sound Control's preview hook (R2) and Keyboard Map/Sound Control action
  screens through the contract.
- Optimizations' own minimal persistence once it has a setting (Q-US8).

## 20. Integrated workspace (M2.1.2, implemented 2026-11-26)

The PO rejected the M2.1.1 module-selection screen after manual testing. `U`
and Options → Unified Settings… now open one workspace directly.

### 20.1 UI ownership

| Owner | Responsibility |
| --- | --- |
| Library (`unified.settings.ui`) | `UnifiedSettingsScreen`: title, search, sidebar (`NavList`, `WorkspaceNavigation`), compact drawer below 400 GUI px, layout breakpoints (120/150/170 px sidebar, 400 px panel, centered on wide screens), footer message line, Back, Retry/Undo after a failed save, provider-failure isolation; the `U` key (in game and on the title screen) and the Options button. |
| Module (`SettingsWorkspace`) | Feature list and categories, the feature panel (switch, status, description, comparison, tools, setting rows), values, validation, persistence and applying. |

The frame is QoL's approved workspace code moved into the library (layout
constants, sidebar rendering, narration, search normalization). QoL's panel
code (`FeaturePanel`, `PanelList`, `FeatureSwitch`, `SettingRows`) stays in
QoL, unchanged, because it is bound to QoL's descriptors and draft. Moving
those controls into the library would need a descriptor/session contract;
that is left **[Open]** (Q-US9) until a second module has settings.

### 20.2 Contract 1.1 (library 1.1.0)

Additive, every new member has a default; 1.0 providers keep working.

- `UnifiedSettingsProvider.workspace(): SettingsWorkspace?` (default null):
  one session per opened workspace screen.
- `SettingsWorkspace`: `features()`, `attach(WorkspaceHost)`, `opened()`
  (every rebuild, e.g. back from a tool screen), `panel(featureId,
  PanelArea)`, `beforeRebuild()`, `flagged()`, `saveFailed()`,
  `retrySave()`, `undoChange()`, `closed()`.
- `WorkspaceHost`: footer message, rebuild requests.
- `PanelArea`: bounds, font, parent screen for tool screens, the setting a
  search result should reveal, `add(widget)`.
- `WorkspaceFeature` / `WorkspaceSetting`: ids, translation keys and
  translated texts for search.
- `openSettings` is no longer called for a module that offers a workspace.

The library never reads or writes module configuration. Every provider call
is wrapped: a throw is logged with the module id; that module shows "Could not
be loaded" (or a panel error) and the others keep working.

### 20.3 Navigation

- Both mods: `Unified: QoL` and `Unified: Optimizations` top-level groups,
  expandable (click, Enter, Left/Right). Optimizations shows a disabled
  "No configurable features yet" row; no placeholder features.
- One mod: its group row is omitted; categories are shown directly, exactly
  as before (Q-US6).
- Optimizations only: the workspace says "Unified: Optimizations has no
  configurable features yet." No QoL class is loaded.
- Search spans all modules; results are listed under their owning module
  group (module rows only when more than one module is installed); modules
  without matches are hidden. Feature ids are qualified by module.

### 20.4 QoL adapter

`QolWorkspace` holds a `SettingsDraft` per session and commits each valid
change through QoL's Configuration Service (validate, save, apply), exactly
as the former `SettingsScreen`. Pending invalid number text, sidebar flags,
save failure with Retry/Undo, the read-only message, Retry disable and the
restart message are unchanged. `QolWorkspace.open(parent, featureId)` is the
contextual entry point. Sound Control's preview follows the draft of the
shown screen through `QolWorkspace.draftShown`, so Live Preview and rollback
end when the workspace closes. Keyboard Map and Sound Control open over the
workspace and return to the same selected feature and scroll position.

Removed from QoL: `SettingsScreen`, `NavList`, `SettingsNavigation` (moved
to the library) and their now-unused translation keys.

### 20.5 Configuration

Unchanged: `config/qol_unified/config.json`, its schema and auto-apply. No
global config and no migration.

### 20.6 Key binding migration

QoL no longer registers `key.qol_unified.open_settings`; only
`key.unified_settings.open` (default `U`) remains. `LegacyKeyMigration`
reads options.txt (read-only) during QoL's client initialization, before
anything saves options. If the legacy line names a key and the shared key is
still at its default, at client start it calls `KeyMapping.setKey`,
`KeyMapping.resetMapping()` and `Options.save()`. Minecraft's save drops the
unregistered legacy line, so the migration runs once. A customized shared key
is never overwritten. Errors leave the bindings as they were. Limitation: if
the player had bound the legacy key while the shared key was customized, the
legacy binding is dropped (logged).

### 20.7 Validation

See the M2.1.2 report: library, QoL and Optimizations unit tests; every QoL
game-test scenario; the three runtime scenarios with the production JARs
(including migration from a seeded options.txt and search across modules);
screenshots of combined, single-mod, narrow and ultrawide layouts.

## 21. Library 1.2.0: shared switch (M2.2, 2026-11-26)

- `unified.settings.ui.FeatureSwitch`: the ON/OFF switch, drawn like the
  approved QoL switch, for module panels. Unified: Optimizations uses it; QoL
  keeps its own identical switch (unchanged in this milestone).
- Contract unchanged (1.1). The library version moves to 1.2.0 because mods
  compiled against the new class need `>=1.2.0`; both mods now declare
  `>=1.2.0 <2.0.0`.
- With both mods installed the workspace shows
  `Unified: Optimizations → Network → Fast IP Ping` and
  `→ Performance → FastQuit`; the "No configurable features yet" note no
  longer appears for Optimizations.

## 22. Home and opening behavior (implemented 2026-11-30)

Requested by the PO on 2026-11-30: the workspace no longer opens on QoL →
HUD & Information → Food HUD. It opens on a Home page, or on the last
selected feature when the player prefers that. Library-only change; contract
unchanged (1.1), library version unchanged (1.2.0, unreleased), no provider
changes.

### 22.1 Navigation

- A permanent **Home** row (⌂) is the first sidebar row, above the module
  and category rows, for one module or several. It stays listed while
  searching, so Home is one click away without closing the screen; selecting
  it keeps the search text.
- **Fixed above the scrolling list (2026-11-30).** The Home row is drawn as
  its own button above the sidebar list, which starts one row lower, so a
  restored or selected feature near the end of a long sidebar never scrolls
  Home out of view. `WorkspaceNavigation.rows()` still lists Home first, and
  the row is the same `NavList.RowButton` (mouse, Enter/Space, Tab, narration,
  selection marker); the compact drawer shows it at the top of the drawer.
  Game test: `SettingsWorkspaceGameTest.homeStaysVisible` at every window size
  and scale with the full sidebar.
- Home is selected when the workspace opens without a contextual feature.
  `WorkspaceNavigation` no longer falls back to "the first feature".
- Leaving Home: a feature row, a category or module click (which selects its
  first feature, as before), a search (the panel follows the first match),
  or Home's **Open** button (`openModule`: the module's first feature, its
  category expanded).
- Contextual entry points that name a feature (`QolWorkspace.open(parent,
  featureId)`) still open that feature. A call with a module id and no
  feature is not contextual.
- Everything else (collapsible modules and categories, scroll, keyboard and
  mouse navigation, Back/Escape, tool screens over the workspace, the compact
  drawer) is unchanged.

### 22.2 Home panel

Drawn by the library in the panel area (`HomeList`, a scrolling list like a
module panel). Nothing on it reads or writes a module's settings.

1. Heading "Unified Settings" and one line of introduction.
2. **Installed modules**, in the established order (`ModuleOrder`: QoL,
   Optimizations, then future providers): the module name, its description
   and an **Open** button. Only modules whose provider is actually loaded
   appear. The description is the module's own
   `modmenu.descriptionTranslation.<moduleId>` translation (every Unified mod
   already ships it); a module without that key shows no description. A
   module without features, or one that failed, shows the existing "No
   configurable features yet" or "Could not be loaded" note instead of the
   button.
3. **Preferences**: "When Unified Settings opens" with a two-value control,
   **Home** / **Last feature**. A change is saved and applied at once, and the
   panel stays on Home. A failed save keeps the previous value and shows a
   red footer message.

No news, update checks, versions, telemetry, external links or placeholder
features.

### 22.3 Storage: `config/unified_settings/config.json`

Owned by the library (`unified.settings.config.WorkspacePreferences`), not by
QoL or Optimizations; no module setting is stored there.

```json
{
  "schemaVersion": 1,
  "opening_behavior": "home",
  "last_module": "qol_unified",
  "last_feature": "sound_control"
}
```

| Key | Values | Default |
| --- | --- | --- |
| `opening_behavior` | `home`, `last_feature` | `home` |
| `last_module`, `last_feature` | stable ids (`^[a-z0-9][a-z0-9_.-]{0,63}$`), never translated names | none |

- Loaded on the first workspace open, not at game start. Loading never
  fails: a missing file, broken JSON or an invalid field gives that field's
  default. A module id without a feature id (or the reverse) is not a
  selection.
- The last feature is remembered whenever a feature panel is shown, in both
  modes, and written only when it changed. A failed write is logged.
- Writes are atomic (temporary file, then an atomic move) and keep unknown
  keys. A broken file is renamed to `config.json.invalid` on the first
  write. A file with a newer `schemaVersion` is read where possible and never
  overwritten.
- Deleting the file only resets these preferences. It is client
  configuration, irrelevant to worlds
  ([vanilla world compatibility](vanilla-world-compatibility.md)).

### 22.4 Restoring the last feature

With `last_feature`, the workspace opens on the stored (module, feature)
pair only if that module is installed and still lists that feature id. A
disabled feature is still listed, so it is restored. Otherwise (module
removed, feature removed or renamed, module failed to load) it opens on
Home. It never matches by list position, and never by feature id across
modules. The restored feature's module and category are expanded.

### 22.5 Validation

- Library unit tests: `WorkspaceNavigationTest` (Home row, Home default,
  Open, Home during a search, fallbacks for a missing feature, a missing
  module, a lone feature id and the same id in another module) and
  `WorkspacePreferencesTest` (defaults, persistence by id, no rewrite when
  unchanged, invalid fields, broken and newer files, every workspace key in
  en_us and pt_br).
- QoL game test `gameTestSettings` (`SettingsWorkspaceGameTest.home`): Home
  by default, Open, the Home row, Home during a search, home mode ignoring
  the last feature, switching the preference without navigating, the shared
  file's content, restoration after reopening, missing-feature and
  missing-module fallbacks, a contextual entry winning, QoL's configuration
  untouched, and pt_br. `gameTestSettingsrestart` opens on Home after a real
  restart. The whole settings scenario was also run once with the
  Optimizations JAR added (both modules).
- Optimizations game test (`runGameTestFastipping`): Optimizations-only
  Home lists only Optimizations; Open selects Fast IP Ping.

## 23. Experimental features (library 1.3.0, contract 1.2; implemented 2026-12-01)

Requested by the PO on 2026-12-01. One global preference on Home,
**Enable experimental features** / **Habilitar funcionalidades
experimentais**, default **No**. It is an **eligibility gate**, not a bulk
switch: it decides whether features a module classifies as experimental may
run at all; each feature still follows its own ON/OFF choice.

### 23.1 Ownership and storage

- Owned by the library: `config/unified_settings/config.json`, key
  `experimental_features_enabled` (boolean, default `false`; any value other
  than the JSON boolean `true` reads as `false`). Same file rules as §22.3:
  atomic write, unknown keys kept, never written over a newer schema, schema
  version unchanged (1). No module stores a copy.
- API: `unified.settings.api.ExperimentalFeatures` — `enabled()`,
  `setEnabled(Boolean)` (throws `IOException`; listeners run only after a
  successful write) and `addListener(Runnable)`. Client thread only.

### 23.2 Classification

- Each module classifies its own features explicitly. QoL: `Feature.maturity()`
  returns `FeatureMaturity.STABLE` (default) or `EXPERIMENTAL`. Never
  inferred from age, version, spec status, tests or language.
- Initial classification [Approved 2026-12-01]: **Inventory Tabs is
  EXPERIMENTAL** (recently implemented, IT-01 to IT-11 pending, server and UI
  compatibility unvalidated). Every other QoL feature and both Optimizations
  features (FastQuit, Fast IP Ping) stay STABLE. Optimizations has no
  experimental feature, so it needs no code change; it can use the same API
  when it has one.
- **Superseded 2026-12-10 (RM0):** Inventory Tabs becomes Internal /
  Development in R3, physically excluded from Preview and Production
  ([release plan §4.1](../development/release-plan.md#41-inventory-tabs-becomes-development-only-approved-2026-12-10-superseded-2026-12-23)).
  Until R3 lands the code and this section's runtime rules are unchanged.
  Whether the global switch stays visible with no experimental feature is
  Q-REL4.
- The workspace learns the classification through
  `SettingsWorkspace.experimental(featureId)` (contract 1.2, default `false`).
  The sidebar shows such a feature as "Name (Experimental)". The default
  only affects this label: running and locking are the module's own, so a
  provider that does not answer cannot unlock anything.

### 23.3 Runtime (QoL)

- `CoreRuntime.start` reads the gate before any feature starts, and only when
  an experimental feature is registered (otherwise the library file is not
  read at startup).
- Desired state of an experimental feature = gate ON **and** its resolved
  choice (player choice, or default with conflict defaults applied, CMP-2).
  With the gate OFF it is never enabled; `enable()` is not called.
- A change on Home calls the listener, `CoreRuntime.refreshExperimentalGate()`,
  which starts or stops experimental features at once through the normal
  lifecycle (LIVE features; Inventory Tabs hides its tabs on the next tick).
  Stable features are not touched.
- Stored choices are never rewritten by the gate. The player's switch is
  locked while the gate is OFF (`SettingsDraft.canToggle` is false, and
  `setEnabled` refuses any change).

### 23.4 Precedence

A feature runs only when every applicable condition allows it:

1. The feature exists and its module is installed and loaded.
2. **Experimental gate** (experimental features only): ON.
3. **The feature's own choice**: the explicit player choice, or its default.
4. **Detected-mod conflicts**: the approved CMP rules (conflict default OFF
   unless the player chose ON explicitly). The gate never overrides them.
5. The lifecycle succeeds (enable failures, UNKNOWN state and restart-required
   rules are unchanged).

### 23.5 Upgrade from earlier builds

Inventory Tabs was on by default since 2026-11-30. After this change:

- With no stored choice: it does not run (gate OFF). When the player turns the
  gate ON, it follows its approved default (ON). Turning the gate ON is the
  explicit opt-in; the missing choice is not stored or treated as consent.
- With a stored ON or OFF: kept as is; ON runs only while the gate is ON.
- New experimental features should default to individually OFF unless the PO
  approves otherwise (Inventory Tabs keeps its approved default ON; see
  Q-EX1).

### 23.6 UI

- Home → Preferences: "Enable experimental features" with **No / Yes** and a
  short warning that experimental features may change and their testing may
  be incomplete. Saved and applied at once; no confirmation dialog. A failed
  save keeps the previous value and shows the red footer message. The
  workspace rebuilds, so sidebar labels and panels follow without reopening.
- Locked feature panel: the switch shows the stored choice in gray and does
  nothing; status "Unavailable: experimental features are off"; hint row
  "Experimental feature under development. Enable experimental features on
  Home to use it." (also the switch tooltip). With the gate ON the status
  reads "Experimental" next to Active/Inactive and the switch works.

### 23.7 Versions

Library 1.2.0 → **1.3.0** (new public API), contract 1.1 → **1.2** (only
additions with defaults; 1.1 providers keep working). Both mods' computed
`depends` become `>=1.3.0 <2.0.0` because they are built with 1.3.0.

### 23.8 Tests

Unit: `WorkspacePreferencesTest` (default OFF, persistence, unknown keys,
non-boolean values, newer file never written, translations),
`ExperimentalGateTest` (gate OFF never enables and keeps the choice, gate ON
follows each choice, no bulk enable, OFF stops at once, no startup read
without experimental features). Game tests: `SettingsWorkspaceGameTest`
(Home No/Yes, locked and unlocked panel, live update, QoL config not
rewritten), `settingsrestart` (gate read before Inventory Tabs starts),
`InventoryTabsGameTest` (gate OFF stops an open screen's tabs).

### 23.9 Open questions

- **Q-EX1 [Open]:** Should Inventory Tabs default to individually OFF, so that
  turning the gate ON enables nothing by itself?
- **Q-EX2 [Open]:** When Inventory Tabs is promoted to STABLE (after IT-01 to
  IT-13 pass), does it keep default ON?
- Registered 2026-12-01 in the
  [technical backlog](../development/technical-backlog.md#a4-experimental-features)
  (BL-EX1 to BL-EX4): the PO's direction is that new experimental features
  default individually OFF, the gate never enables one by itself, stored
  choices are kept, and promotion never overwrites a stored choice. Not
  implemented; the rules of §23.5 still describe the current build.

## 24. Multi-loader foundation (MDA1c, implemented 2026-12-08)

First production module of the multi-loader architecture
([multiloader-native-architecture.md](multiloader-native-architecture.md),
[discovery §21](../discovery/multiloader-rust-first.md#21-mda1c-settings-multi-loader-foundation-2026-12-08)).
Directions followed, as approved by the PO (MDA1a–MDA1c briefs): common code
compiled with Loom, Fabric adapter with Loom, NeoForge adapter with
ModDevGradle, thin loader interfaces, Kotlin 2.4.21, Kotlin for Forge on
NeoForge and Fabric Language Kotlin on Fabric, no Architectury or Sinytra
Connector runtime dependency, no native code, unchanged Fabric behavior and
mandatory configuration compatibility.

### 24.1 Layout

| Project | Contents |
| --- | --- |
| `:libs:settings` (`libs/settings/`) | Version and name only (`gradle.properties`), an aggregate `build` |
| `:libs:settings:common` | Everything loader-independent: contract (`api/`), `WorkspacePreferences`, `ProviderRegistry`, workspace UI, `SettingsEntry`, `SettingsPlatform`, translations, unit tests |
| `:libs:settings:fabric` | `UnifiedSettingsClient`, Fabric `LoaderSettingsPlatform`, `fabric.mod.json`; compiles the common sources with them into `unified-settings-<v>.jar` |
| `:libs:settings:neoforge` | `UnifiedSettingsNeoForge`, NeoForge `LoaderSettingsPlatform`, `neoforge.mods.toml`; packages the common classes into `unified-settings-neoforge-<v>.jar` |

Moved without change: every file of `api/`, `config/`, `registry/`, `ui/`,
the translations and the unit tests. Changed: `WorkspacePreferences` (the
configuration directory) and `ProviderRegistry` (provider discovery) call
`SettingsPlatform`; `UnifiedSettingsClient` delegates to `SettingsEntry`
and keeps its public API (`KEY_OPEN`, `OPTIONS_BUTTON`, `MOD_ID`,
`getOpenKey()`, `isOptionsButton`), which Unified: QoL's key migration uses.

### 24.2 What stays identical on Fabric (Verified)

Mod id `unified_settings`, version 1.3.0, JAR name `unified-settings-1.3.0.jar`,
Kotlin module name, `fabric.mod.json`, translation keys, the `unified-settings`
entrypoint, the key (`key.unified_settings.open`, default U, category
`unified_settings:unified`), the Options button and its placement, the file
`config/unified_settings/config.json` and its schema 1, contract 1.2. The
Fabric JAR differs only by the new classes `platform/*` and
`ui/SettingsEntry`. Q-EX1 and Q-EX2 and the Inventory Tabs default are not
touched.

### 24.3 NeoForge

- **Providers** [Approved 2026-12-08, Q-MDA19, MDA1c brief]:
  `[modproperties.<modid>] unified_settings_provider = "<class>"` (or a list)
  in the providing mod's `neoforge.mods.toml`; metadata only, no scanning.
  Fabric metadata is never read on NeoForge.
- **Entry points:** `RegisterKeyMappingsEvent` (key and category),
  `ClientTickEvent.Post`, `ScreenEvent.Init.Post` (Options button, replaced
  after a re-init), `ScreenEvent.KeyPressed.Post` (title-screen key).
- **Threads:** the mod constructor runs on a `modloading-worker` thread and
  only adds listeners; the key mapping is created inside its registration
  event; ticks, screens and keys run on the render thread; providers and
  preferences load lazily under the existing locks, and `SettingsPlatform`
  resolves through JVM class initialization, so no initialization order or
  thread is assumed.
- **Client only:** `@Mod(dist = CLIENT)` and client-side dependencies.
- **Packaging:** a NeoForge Unified mod will nest the JAR with `jarJar`;
  the JarJar identifier is `io.github.brener_fregulia.unified_settings:neoforge`
  so it never collides with another project named `neoforge`. NeoForge loads
  one copy when several are present (Verified with a nested and a standalone
  copy).

### 24.4 Tests

| Test | Fabric | NeoForge |
| --- | --- | --- |
| Unit tests (common) | 30, run by CI | same classes |
| Runtime, development client | `:tests:settings-runtime` QoL only, Optimizations only, Both; QoL `settings`, `settingsrestart` | `:tests:settings-neoforge-runtime:runClient` |
| Runtime, packaged install | `tests/packaged/settings.sh start fabric both` | `… start neoforge nested`, `duplicate` |
| Missing Kotlin runtime | `… fabric no-kotlin` | `… neoforge no-kotlin` |

The NeoForge smoke test (no client game-test API exists on NeoForge) drives
the client from ticks and checks: one `unified_settings` of the built
version, Kotlin from Kotlin for Forge, one key with default U, provider
discovery from `modproperties`, the existing file read (status, opening
behavior, remembered feature, experimental gate), one Options button before
and after a re-init that overlaps nothing, the button opening the workspace
on the remembered feature, the session callbacks (attach, opened, panel,
closed once on cancel), the experimental gate off and on with listeners and
with every other value and an unknown key kept, the key opening the
workspace from the title screen (a posted key event, not physical input),
return paths, no world, clean shutdown. Not exercised on NeoForge: the key in
a world (needs a world), GUI scales and window sizes, a real module's
draft/apply (no NeoForge Unified module exists yet). Manual checks:
[pending manual tests](../qa/pending-manual-tests.md).

## 26. Internal Settings system (R1, implemented 2026-12-08)

Settings is part of Unified Client (`unified_client`); its code lives in
`client/common` (`unified.settings`) and ships inside the client JAR.

| Before (library 1.3.0, contract 1.2) | Since R1 |
| --- | --- |
| Nested Fabric mod `unified_settings`, own version, `settings_range` dependency, `settings/v…` tags | Internal package; the client version only. `unified_settings` is now a `breaks` (Fabric) / `incompatible` (NeoForge) target, so an old JAR stops the game before loading |
| Providers found through the Fabric `unified-settings` entrypoint or NeoForge `[modproperties] unified_settings_provider` | `ClientBootstrap` registers each component's provider explicitly: `ProviderRegistry.register(componentId, supplier)`. Registration closes when the workspace first resolves its modules (a later one is logged and ignored); providers are still created lazily and isolated on failure |
| `SettingsPlatform` found by class name (`LoaderSettingsPlatform`, `Class.forName`), each adapter shipping one | `SettingsSystem.install(configDir)`, called by the bootstrap before any component starts; no reflection |
| Fabric entry point `UnifiedSettingsClient` (key, tick, Options button, title-screen key) | The same wiring in `FabricClientPlatform.registerSettingsEntry()`, called once by the bootstrap; NeoForge: `NeoForgeClientPlatform` |
| Provider contract versions (1.0–1.2, `ContractVersion`) | Internal interfaces `UnifiedSettingsProvider`, `SettingsWorkspace`, `WorkspaceHost`, unchanged apart from dropping the entrypoint constant and contract version |

Unchanged: the workspace and its navigation, Home, search, `FeatureSwitch`,
draft/apply/cancel, the experimental gate, `WorkspacePreferences` (file
`config/unified_settings/config.json`, schema 1, atomic writes, unknown keys
kept, newer schema never overwritten), the key `key.unified_settings.open`
(default U) in category `unified_settings:unified`, the Options button,
translation keys and the `assets/unified_settings/` namespace. Stored
module ids stay the component ids `qol_unified` and `unified_optimizations`.
Two module groups (QoL, then Optimizations) are always present, so Q-US6
(hiding the module layer for one module) no longer happens; no Graphics
group appears.

### 26.1 Tests

| Test | Fabric | NeoForge (interim adapter) |
| --- | --- | --- |
| Unit tests | `:client:common` 36 (Settings 30, bootstrap 6) | same classes |
| Runtime, development client | `:tests:settings-runtime:runGameTestClient` (production client JAR); QoL `settings`, `settingsrestart` | `:tests:settings-neoforge-runtime:runClient` |
| Runtime, packaged install | `tests/packaged/settings.sh start fabric client`, `upgrade` (and `old` as the reference) | `… start neoforge client` |
| Legacy artifact | `… fabric legacy` (old QoL JAR next to the client) | `… neoforge legacy` (old Settings JAR) |
| Missing dependency | `… fabric no-fabric-api` (before R2.4 also `no-kotlin`, which since R2.4 must start) | — (before R2.4 `no-kotlin`; see §28) |

The NeoForge smoke test now runs next to the interim `unified_client`
NeoForge mod (Settings only, never distributed) and registers its synthetic
provider explicitly from its constructor; it checks one `unified_client` of
the built version and no legacy mod, then the §24.4 checks. The former
QoL-only and Optimizations-only installation scenarios no longer exist.

## 27. Settings in Java (R2.3, implemented 2026-12-09)

The 13 Kotlin files of `unified.settings` (`api` 3, `config` 1, `registry` 1,
`ui` 8) are now Java 25 with no preview features
([consolidation discovery §24](../discovery/unified-consolidation-java-rust.md#24-r23-implementation-record-settings-in-java)).
Packages, class names, the configuration file and its format, translation
keys, the key binding, the Options button and the registration order are
unchanged. What a Java caller sees changed only where Kotlin had generated
names:

| Kotlin | Java (since R2.3) |
| --- | --- |
| `FeatureSwitch(Component, Boolean, (Boolean) -> Unit)`; Java callers returned `kotlin.Unit.INSTANCE` | `FeatureSwitch(Component, boolean, Consumer<Boolean>)` (Q-R15) |
| `WorkspaceNavigation.rows((String, String) -> Boolean)` | `rows(BiPredicate<String, String>)` |
| `NavList.setRows(…, (Row) -> Component, …)` | `Function<Row, Component>`; `NavList.Action` kept |
| `WorkspacePreferences.openingSelection(): Pair<String, String>?` | `@Nullable Selection` record (`moduleId()`, `featureId()`) |
| data classes `ModuleEntry`, `Row`, `Module`, `Feature`, `Setting`, `Rect`, `WorkspaceFeature`, `WorkspaceSetting`, `SettingsCategory` (`getX()` accessors) | records (`modId()`, `available()`, `kind()`, …); the former default arguments are overloaded constructors |
| `getExperimentalFeaturesEnabled()`, `OpeningBehavior.getId()` | `isExperimentalFeaturesEnabled()`, `id()` |
| `rememberFeature`, `setOpeningBehavior`, `setExperimentalFeaturesEnabled`, `ExperimentalFeatures.setEnabled` threw `IOException` undeclared | declare `throws IOException` |
| Interfaces `UnifiedSettingsProvider`, `SettingsWorkspace`, `PanelArea`, `WorkspaceHost` | Java interfaces with the same method names (`getModuleId`, `getX`, …) and `default` methods; implementations unchanged |

Kept on purpose: Kotlin's `trim()` (Unicode whitespace and space
separators) for search queries, so a no-break space still clears a search;
the first-feature order of categories; the stable provider sort; the
isolated provider failures; `config.json` written with the same layout and
key order. Nullable types carry JSpecify `@Nullable` (Q-R14).

### 27.1 Tests

`:client:common` has 44 unit tests (was 36): the four Kotlin test classes
translated case by case, plus 8 for Kotlin semantics (Unicode trim, record
defaults and equality, category order, unmodifiable provider order, a
provider without an id, opening-behavior ids, a file written by the Kotlin
build read and rewritten in the same layout, a new file's layout). The
runtime, packaged and NeoForge checks of §26.1 are unchanged.

## 28. No Kotlin runtime (R2.4, implemented 2026-12-09)

Settings needs no Kotlin runtime on either loader: the Fabric client no
longer declares Fabric Language Kotlin, and the interim NeoForge mod no
longer declares Kotlin for Forge (it was already a `javafml` mod, NeoForge's
own Java language provider; only the `kotlinforforge` dependency entry was
removed). Behaviour, files, keys and translations are unchanged.

| Packaged scenario (`tests/packaged/settings.sh`) | Since R2.4 |
| --- | --- |
| `fabric client`, `upgrade`, `no-fabric-api` | run without Fabric Language Kotlin |
| `fabric no-kotlin` | must **start** (was: refused); also asserts that no Kotlin mod was loaded |
| `fabric with-kotlin` | Fabric Language Kotlin installed as another mod could need it: must start (coexistence) |
| `fabric old`, `legacy` | keep Fabric Language Kotlin, which the former JARs required, so the outcome stays the conflict |
| `neoforge client`, `no-kotlin` | run without Kotlin for Forge; the report must say `kff.loaded=false`, `kotlin.present=false` |
| `neoforge with-kotlin` | Kotlin for Forge installed: must start, report `kff.loaded=true` |
| `neoforge legacy` | keeps Kotlin for Forge (the former Settings JAR needs it); still refused as incompatible |

The NeoForge smoke test no longer requires Kotlin for Forge; it reports
whether Kotlin for Forge and `kotlin.Unit` are present and checks that
`unified_client` declares no `kotlinforforge` dependency.

## 29. Settings accessibility and Mod Menu (FR1.1, implemented 2026-12-11)

Pre-release integration refinement requested by the PO after manual QA
(FR1.1 brief, 2026-12-11) **[Approved 2026-12-11]**. Not a new QoL feature:
how the existing workspace is reached and how its sidebar is remembered.
No new user-facing setting.

### 29.1 Options screen button

Replaces the placement of §8 and Q-US4's first implementation, which put the
button beside Done or, when that did not fit (Full HD at the automatic GUI
scale), alone in the top-left corner.

- **Preferred spot.** Centered between the top controls (FOV, Online) and
  the main grid, as wide as the grid's two columns and aligned with them
  (`ButtonPlacement.betweenRows`). Everything is derived from the screen's
  actual widgets at the current size and GUI scale: widgets are grouped into
  rows by vertical overlap, the first free band from the top that holds the
  button with at least 4 GUI px above and below is used, and the button takes
  the horizontal extent of the row just below that band. Done never counts as
  that row. No absolute coordinates.
- **Vanilla 26.3 layout (verified in the decompiled `OptionsScreen`):** a 61
  px header (title, then the FOV slider and Online button, 150 px each, 8 px
  apart), the grid of 150 px buttons with 4 px horizontal and bottom padding
  at `min(header + 30, height − footer − grid height)`, and a 33 px footer.
  The band is 42 GUI px at normal heights and 38 at the smallest (240), so the
  20 px button always fits; the screen itself is not changed.
- **Fallback.** When the band is missing, taken by another mod's widget, or
  narrower than the label (+20 px), the earlier spots are used: beside Done,
  then a header corner; when nothing fits, no button rather than an overlap.
- **Resizing.** Fabric API fires `ScreenEvents.AFTER_INIT` after a resize and
  a GUI-scale change too (vanilla only re-arranges the Options layout); the
  adapter removes the earlier button (found by its translation key) and
  places it again, so there is always exactly one.
- **Keyboard.** The Fabric adapter inserts the button into the screen's
  widget list in reading order (`ButtonPlacement.tabIndex`): Tab goes FOV →
  Online → Unified Settings → Skin Customization …; arrow keys use vanilla's
  spatial navigation; Enter and Space activate it. The interim NeoForge
  adapter (not distributed) can only append, so there Tab reaches it last.
- **Unchanged:** the translated label (`unified_settings.options_button`,
  "Unified Settings…" / "Configurações do Unified…"), the workspace it opens
  (`UnifiedSettingsScreen` with the Options screen as parent, so Back returns
  to Options), and the vanilla Options screen itself.

Tests: `ButtonPlacementTest` models the vanilla geometry and checks
1920×1080, 3440×1440, 2560×1080, 1280×720, 854×480 and 640×480 at every
GUI scale Minecraft allows (centered, 308 px wide and aligned with the
columns, vertically centered in the band, no overlap, Tab index), the
smallest 320×240 screen, the fallbacks (a widget in the band, a label wider
than the columns, no grid, rows too close) and the Done/header spots.
`SettingsWorkspaceGameTest.optionsButton` (game test `settings`) opens the
real Options screen at 1920×1080, 3440×1440, 1280×720 and 854×480 at every
available GUI scale, resizes the window and changes the GUI scale while it is
open, and checks one button, between the rows, aligned with both columns,
centered, inside the screen, unclipped and overlapping nothing; Tab order
Online → button → Skin Customization; Enter and the mouse open the workspace
and Back returns to Options; the Portuguese label. Screenshots
`settings-50-options-*` to `settings-53-options-pt-br`.

### 29.2 Optional Mod Menu integration (Fabric)

- **Version (verified 2026-12-11):** Mod Menu **21.0.3** (2026-12-10), the
  newest release for Minecraft 26.3 on Modrinth (project `modmenu`; 21.0.0
  to 21.0.3 are the 26.3 releases), published on
  `maven.terraformersmc.com` as `com.terraformersmc:modmenu:21.0.3`; the
  Maven JAR's SHA-1 (`fbab3672…0278`) and SHA-512 equal Modrinth's file. It
  requires only Fabric Loader and Fabric API modules and nests Text
  Placeholder API itself. `modmenu_version` in the root `gradle.properties`.
- **API:** `ModMenuApi.getModConfigScreenFactory()` through the `modmenu`
  entry point in `fabric.mod.json`:
  `unified.client.fabric.UnifiedModMenu`, whose factory is
  `UnifiedSettingsScreen::new`. The parent Mod Menu passes becomes the
  workspace's parent, so Back and Escape return to that Mod Menu screen.
  It is the same screen, preferences file and providers as the U key and the
  Options button: no second Settings instance or configuration
  infrastructure.
- **Optional, never bundled.** `compileOnly` in `client/fabric`; no
  `depends`, `recommends` or `suggests` entry; nothing nested. Fabric Loader
  instantiates `modmenu` entry points only when Mod Menu asks for them, so
  without Mod Menu the adapter, and every Mod Menu type, is never loaded.
  No Mixin touches Mod Menu. `ComponentBoundariesTest` keeps every other
  class from naming a Mod Menu type; `verifyDist` requires the adapter
  class and forbids `com/terraformersmc/` classes and any descriptor
  relationship to `modmenu` (negative scenarios 20b–20d,
  [packaging guard](../development/packaging-guard.md)).
- **Isolated development runtime.** The JAR reaches a game only through the
  `modMenuRuntime` configuration, copied by `prepareModMenuRuntime` for the
  `gameTestModmenu` run (`fabric.addMods`), which also turns Mod Menu's
  update checker off so the test makes no network request. Every other run
  and packaged scenario starts Unified without Mod Menu.
- **Both entries remain.** With Mod Menu installed, the Options button and
  the U key still open the workspace (with their own parents).
- **Fabric only.** NeoForge has no Mod Menu; the interim NeoForge adapter is
  unchanged. A NeoForge config-screen extension point, if wanted for R4's
  universal distribution, is a separate decision.

Tests: game test `modmenu` (`ModMenuGameTest`, the only run with Mod Menu):
one Unified `modmenu` entry point of the adapter class; in Mod Menu's list,
filtering "Unified", selecting its row and pressing its Configure button
opens the workspace; the same shared preferences object and providers
(listed once each); Back and Escape return to the very Mod Menu screen; one
Options button with Mod Menu installed, and its Back returns to Options.
Screenshots `modmenu-01-mod-list` to `modmenu-04-options-with-mod-menu`.
Packaged (`tests/packaged/settings.sh start fabric with-modmenu`, production
JAR plus the official Mod Menu JAR): Unified starts, Mod Menu finds the
entry point and `ModMenu.getConfigScreen("unified_client", parent)` opens the
workspace, whose Back returns to `parent`; every other Fabric scenario now
asserts that Mod Menu was not loaded.

### 29.3 Persistent sidebar expansion

The sidebar used to reset whenever the workspace reopened (modules open,
categories closed). It now comes back as the player left it, across reopening
and restarts, whatever the entry point (U key, Options, Mod Menu,
contextual). No new setting; independent of the opening behavior (§22).

- **Storage:** the shared preferences file (§22.3), additive, same
  `schemaVersion` 1:

  ```json
  "sidebar_expansion": {
    "modules": { "qol_unified": false },
    "categories": { "qol_unified/hud_information": true, "qol_unified/audio": false }
  }
  ```

  Keys are stable ids (a module id, or `<module id>/<category id>`), never
  translated names or list positions; values are booleans. Writes merge
  into the stored object: entries not changed, entries of modules or
  categories that are not installed now (removed or renamed), invalid
  entries and unknown keys inside the object are all kept. A file without
  the key, or from an older build, behaves as before (no saved choice).
  Written only when a value changed; atomic, as every write of this file; a
  failed write is logged and the sidebar keeps working.
- **Defaults** for anything without a saved choice, including newly added
  modules and categories: modules expanded, categories collapsed (the
  earlier behaviour). Saved entries for missing modules or categories are
  ignored.
- **What is saved:** only the player's own expand and collapse actions
  outside a search: clicking a module or category row, Left/Right on a
  focused row, and Home's Open (its module and its first feature's
  category). Collapsing keeps the selection as before.
- **What is not saved:** what a search opens (every result while searching,
  and a chosen result's category, which still stays open for that session
  after the query is cleared, §22); the module and category a selection
  opens; and the path to a restored or contextual feature.
- **Opening:** Home never expands anything by itself (a collapsed module
  stays collapsed). When the last feature is restored (§22.4), or a
  contextual entry point names a feature, its module and category are
  opened for that session so it stays reachable, without changing the saved
  choices.

Tests: `WorkspaceNavigationTest` (restored state, Home opens nothing, a
restored feature's path for the session only, toggles recorded by id, search
records nothing and clearing restores, Open, unknown entries ignored) and
`WorkspacePreferencesTest` (file without the key, saving by id merged with
kept unknown, removed and invalid entries, read back, no rewrite when
unchanged, newer file never overwritten). Game tests:
`SettingsWorkspaceGameTest.home` (no saved state: modules open, categories
closed), `.sidebarPersistence` (collapsing Unified: QoL and reopening on
Home, independent categories, a search and clearing it saves nothing,
last-feature mode opens the path without overwriting the saved collapse,
the same state through the Options button; screenshots `settings-60` to
`settings-62`), `settingsrestart` (the state left by the first run after a
real restart; `settings-29-sidebar-after-restart`), and `ModMenuGameTest`
(a collapse made in the workspace opened from Mod Menu shows when opening
from Options).

> **SC9.3 (2026-12-14):** module rows left the sidebar (§31). Module
> expansion in the saved `sidebar_expansion.modules` is still read and
> written unchanged for compatibility, but no longer changes what the
> sidebar shows; category expansion works as above.

## 31. Module selector and contextual sidebar (SC9.3, implemented 2026-12-14)

**[Approved 2026-12-14]** by the PO's SC9.3 navigation addendum. Details
the implementation chose were approved by the PO brief SC9.3.1
(2026-12-14) where marked **[Approved 2026-12-14, SC9.3.1]**; Home's
placement was separately **[Approved 2026-12-14, IS1]**.

### 31.1 Layout

- A persistent horizontal **module selector** (`ModuleTab`) under the
  search box lists the registered modules in `ModuleOrder`: Unified: QoL,
  Unified: Optimizations, Unified Server (Graphics later). Tabs share the
  workspace width and truncate with "..." at small sizes; the active tab is
  highlighted and underlined. The selector appears only with two or more
  modules **[Approved 2026-12-14, SC9.3.1]**.
- The **left sidebar** shows Home, then only the active module's
  categories and features. The content area, footer and transaction
  behaviour are unchanged.
- The registry is the only source of tabs: no hardcoded count, no tab for
  an unavailable or unregistered module, no Graphics placeholder;
  profile-based visibility (Development-only features) is unchanged.

### 31.2 Behaviour

- Exactly one module is active. Selecting a tab restores that module's
  remembered page, else its first feature; a module without features shows
  its note (no settings, or the provider failed).
- **Page memory per module:** `last_feature_by_module` (an object, module
  id to feature id) in `config/unified_settings/config.json`, written
  additively (schema 1, unknown keys kept). An existing file without it is
  seeded from `last_module`/`last_feature`, which stay written for
  compatibility. The opening behaviour preference (Home or last feature) is
  unchanged.
- **Drafts:** switching modules never applies, saves or discards anything;
  each module keeps its unsaved edits until the player applies or undoes
  them, or the screen closes with the existing close rules.
- **Keyboard:** Tab reaches the selector; Left and Right on a focused tab
  move to the previous or next module (wrapping) and keep focus on the
  selector; Enter or Space activates. Narration reads "Module: <name>".
- **Search [Approved 2026-12-14, SC9.3.1]:** a query searches every module, and results are
  grouped under module headers; choosing a result activates its module.
  Clearing the query returns to the active module's sidebar.
- Home stays a workspace-level row above the module's categories
  **[Approved 2026-12-14, IS1]**; its Open buttons activate a module.

### 31.3 Tests

`WorkspaceNavigationTest` (the sidebar shows only the active module, each
module remembers its page, search groups results by module and a result
activates its module, a module without features shows its note) and
`WorkspacePreferencesTest` (per-module pages saved and seeded). Game test
`SettingsWorkspaceGameTest.moduleNavigation` on 26.3 and 26.4: tab order
from the registry, English and Portuguese labels, contextual sidebar per
module, independent page memory, Right on a focused tab (focus kept,
wrapping), an unsaved QoL draft kept across module switches with no file
written, per-module pages saved, the Unified Server Overview before a
world, and 854x480 and 640x480 windows at GUI scales 2–4 (every tab inside
the window and usable); screenshots `settings-70` to `settings-74`.
