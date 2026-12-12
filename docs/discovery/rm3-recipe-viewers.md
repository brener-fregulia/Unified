# RM3 — Recipe viewer interoperability

**[Approved 2026-12-11]** JEI, REI and EMI integration is mandatory wherever
the upstream viewer is available for a supported Minecraft/loader tuple.
The [exact publication matrix](mv0-compatibility.md) is the initial test
inventory. An unverified tuple needs a publisher/Maven/CurseForge check and
a recorded disposition before closing REL1. Each viewer is optional for
the player and tested independently. No dependency is authorized by RM3.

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
