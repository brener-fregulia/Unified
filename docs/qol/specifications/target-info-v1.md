# Target Info V1 (M1.4)

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).
Approved by the Product Owner on 2026-11-23 (§0). Proposals not listed in §0
keep their label.

A client-side overlay that names the block or entity under the crosshair and
shows a small amount of useful context, inspired by the behavior of Jade and
WTHIT (themselves descendants of WAILA). No third-party code, textures or
translations are used.

## 0. Approval [Approved 2026-11-23]

- Identity: `target_info`, HUD & Information, M1.4, enabled by default, LIVE,
  100% client-side; no server mod, packets or gameplay changes.
- Scope: every row marked **V1** in §3. TI-AC-1 to TI-AC-17 approved, with
  the clarifications below.
- Q-TI1 approved. Q-TI2 approved.
- Q-TI3: smooth progress through a narrowly scoped, read-only accessor Mixin.
- Q-TI4: on tier failure show the status mark and a short requirement text,
  only when a reliable minimum tier is known; otherwise no tier text.
- Q-TI5: fixed top-center, moved below boss bars.
- Q-TI6: hearts up to 10 hearts (max health 20); numeric above.
- Q-TI7: players show the name only, no health.
- Q-TI8: friendly mod display name, namespace as fallback.
- Q-TI9: Jade and WTHIT conflicts, after confirming their Fabric ids from the
  published JARs.
- Q-TI10: keep the eight boolean settings of §9, all LIVE.
- Q-TI11: Future rows stay [Deferred].
- Indicator rules: green check when the held tool suits the shown
  mining/harvesting behavior; red cross only when it fails a verified
  correct-drops requirement; no mark when no requirement exists or it cannot
  be determined. A hand-harvestable block is never marked wrong just because
  a faster tool exists. The game's own tool checks are the final authority;
  a named tier never implies a custom tool's suitability.

## 1. Feature identity [Approved 2026-11-23]

| Item | Proposal |
| --- | --- |
| Feature id | `target_info` (replaces the placeholder `inspector` in the [feature catalog](../product/feature-catalog.md)) |
| Category | HUD & Information (`hud_information`) |
| Default | Enabled |
| Lifecycle | LIVE enable/disable (rendering-only; nothing to restore) |
| Side | 100% client-side; no packets, no server component, no gameplay change |

*Note (2026-12-05, repository audit): the "Side" row is the 2026-11-23
decision. Since SC2 (2026-12-03, Q-SC1 and Q-SC9 [Approved]) Target Info
also speaks the optional companion protocol, but only when the server
registers its channel; without a companion it is still 100% client-side
and sends nothing (§22).*

### 1.1 Goals [Approved 2026-11-23]

- G-1 Identify the targeted block or entity, with icon, localized name and
  source namespace.
- G-2 Tell the player which tool type breaks the block well, whether the held
  item obtains its drops, and the required tier, using the game's own rules.
- G-3 Show mining progress on the targeted block.
- G-4 Show a few cheap, client-known states (honey level, redstone, crops,
  and similar).
- G-5 Show entity health and, for tamed animals, the owner when resolvable.
- G-6 Look and feel close to Jade: compact, top-center, adaptive size.

### 1.2 Non-goals [Approved 2026-11-23]

- Anything that needs data the server does not send to a vanilla client
  (container contents, furnace progress, bee occupants, hidden NBT).
- A public plugin API for other mods.
- Network requests of any kind (profile lookups, version checks).
- Exhaustive Jade parity; each extra provider must justify itself.

## 2. Sources and versions researched

| Source | Version | Status |
| --- | --- | --- |
| Jade (Fabric) | 26.3.5+fabric, released 2026-10-02 ([Modrinth](https://modrinth.com/mod/jade/versions)) | Latest 26.3 release found; license CC BY-NC-SA 4.0 |
| WTHIT (Fabric/Quilt) | 21.0.0 for 26.3, 2026-11-08 ([CurseForge](https://www.curseforge.com/minecraft/mc-mods/wthit/files/all)) | Latest 26.3 release found |
| WAILA | Historical only | Concepts, no version researched |
| Minecraft | 26.3 (`minecraft-merged-deobf-26.3.jar`, inspected with `javap`) | Verified signatures cited below |

An unofficial "experimental" WTHIT 26.3 port also exists on GitHub; it is
not the upstream project and is ignored.

Jade behavior below comes from public feature descriptions and the author's
general knowledge of the mod; rows marked **unverified** were not checked
against the 26.3 build. Fabric mod ids `jade` and `wthit` are the commonly
documented ids and must be confirmed from each JAR's `fabric.mod.json`
before a conflict declaration ships (Q-TI9).

## 3. Feature comparison matrix

Complexity: S (small), M (medium), L (large). "Server" means a server-side
component (Jade/WTHIT on the server) is needed for reliable results.

| # | Feature | Jade behavior | 26.3 client data | Server | Cx | Rec. |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | Block name and icon | Confirmed | `Minecraft.hitResult`, block state, `Block.getName()`, pick item | No | S | **V1** |
| 2 | Mod attribution | Confirmed (mod name from loader) | Registry namespace; mod name via Fabric Loader metadata | No | S | **V1** |
| 3 | Harvest tool icons | Confirmed | `BlockTags.MINEABLE_WITH_*`, `SWORD_EFFICIENT` | No | M | **V1** |
| 4 | Correct-tool / tier check | Confirmed | `ItemStack.isCorrectToolForDrops`, `BlockState.requiresCorrectToolForDrops`, `INCORRECT_FOR_*_TOOL` tags | No | M | **V1** |
| 5 | Breaking progress | Confirmed | `MultiPlayerGameMode` (see §5.3) | No | S–M | **V1** |
| 6 | Block state properties | Confirmed (generic list, opt-in) | Full block state is synced | No | S | Future (generic dump); V1 only curated providers |
| 7 | Redstone details | Confirmed | Block-state properties; comparator output is server-side | No (states) | S | **V1** (subset) |
| 8 | Container contents | Confirmed, needs Jade on server | Not synced (`ChestBlockEntity` has no update packet) | **Yes** | — | **Exclude** |
| 9 | Furnace progress | Confirmed, needs server | Not synced (`AbstractFurnaceBlockEntity` has no update packet) | **Yes** | — | **Exclude** |
| 10 | Crop growth | Confirmed | `AGE` properties | No | S | **V1** |
| 11 | Fluid info | Confirmed (optional) | Fluid state from a fluid-mode ray cast | No | M | Future |
| 12 | Beehive honey | Confirmed | `BeehiveBlock.HONEY_LEVEL` property, `MAX_HONEY_LEVELS` | No | S | **V1** |
| 13 | Beehive occupants | Confirmed, needs server | `BeehiveBlockEntity.getOccupantCount()` exists but the block entity is not synced; client value is always 0 | **Yes** | — | **Exclude** |
| 14 | Entity health | Confirmed | `LivingEntity` health / max health are synced entity data | No | S | **V1** |
| 15 | Tamed owner | Confirmed | `TamableAnimal.DATA_OWNERUUID_ID` synced; name only via tab list | No (partial) | M | **V1** (see §7.2) |
| 16 | Villager profession / level | Confirmed (unverified detail) | Villager data is synced | No | S | Future |
| 17 | Entity armor / equipment | Confirmed (unverified detail) | Visible equipment is synced | No | M | Future |
| 18 | Spawner mob | Confirmed | `SpawnerBlockEntity` has an update packet | No | M | Future |
| 19 | Status effects on entity | Unverified | Only partially synced (particles/colour) | Mostly | — | Exclude |
| 20 | Overlay theming / position | Confirmed, extensive | — | No | M | V1 minimal (§8) |
| 21 | Plugin API | Confirmed | — | — | L | **Exclude** (internal only) |
| 22 | Item frame / armor stand content | Confirmed (unverified detail) | Synced entity data | No | S | Future |

## 4. Minecraft 26.3 data availability (verified with `javap`)

- **Target.** `Minecraft.hitResult` (block, entity or miss) and
  `Minecraft.crosshairPickEntity` are computed every frame by vanilla
  (`GameRenderer.pick`). Reusing them means no extra ray cast. Vanilla's pick
  ignores fluids; fluid targets need a separate cast (hence Future).
- **Block-state properties** are always synced to clients; every value in
  §6 comes from them.
- **Block entities.** `BlockEntity.getUpdatePacket()` is null unless a class
  overrides it. `ChestBlockEntity` and `SpawnerBlockEntity` override it;
  `AbstractFurnaceBlockEntity` and `BeehiveBlockEntity` do not. Chests
  sync only what the client renders (not contents): contents arrive only
  through an open container menu.
- **Entities.** Health, custom name, tame flag and owner reference are synced
  `EntityDataAccessor`s. `OwnableEntity.getOwner()` resolves only entities
  loaded on the client. **Correction (2026-12-02, §18):** the owner reference
  is synced only for `TamableAnimal` (wolf, cat, parrot, Nautilus). The
  horse family (`AbstractHorse`: horses, donkeys, mules, llamas, camels)
  keeps its owner in a server-only field; only its tame flag is synced.
- **Players.** `ClientPacketListener.getPlayerInfo(UUID)` returns tab-list
  entries, a local lookup with no network request.

## 5. Tool and tier semantics [Proposed]

### 5.1 Three separate questions

| Question | Game rule used | Never inferred from |
| --- | --- | --- |
| Q1 **Faster?** Is the held item faster than the hand on this block? | `ItemStack.getDestroySpeed(state) > 1.0` (from the `minecraft:tool` component, `Tool.getMiningSpeed`) | Item names |
| Q2 **Drops?** Does breaking yield the block's drops? | If `BlockState.requiresCorrectToolForDrops()` is false: always yes. Else `ItemStack.isCorrectToolForDrops(state)` (`Tool.isCorrectForDrops`) | A material table |
| Q3 **Tier.** Which tier is needed? | The lowest tier whose `INCORRECT_FOR_<tier>_TOOL` tag does not contain the block (wooden, gold, stone, copper, iron, diamond, netherite) | Hardcoded block lists |

Faster breaking and correct drops are reported separately because they
differ: on cobweb a sword is faster and drops string, while shears drop the cobweb itself;
leaves need no tool for drops but shears and hoes are faster.

### 5.2 Display

- **Recommended tool icons.** One vanilla item icon per category whose tag
  contains the block: pickaxe (`MINEABLE_WITH_PICKAXE`), axe, shovel, hoe,
  sword (`SWORD_EFFICIENT`), plus shears for blocks the shears item mines
  faster (derived from the shears' tool component, not a list). Several
  icons sit side by side, e.g. leaves → hoe + shears.
- **Icon material.** Each icon uses the minimum tier from Q3 (iron pickaxe
  icon for diamond ore), or wooden when no tier is required.
- **Mark on the held item** (one mark, right of the icons):
  - ✔ green: the held item is a recommended tool and passes Q2.
  - ✘ red: the block requires a correct tool and the held item fails Q2
    (stone with bare hand, obsidian with an iron pickaxe). The tooltip text
    names the required tier when the category matched but the tier failed.
  - No mark: no tool needed and none recommended.
- **No tool information** when the block is in no tool tag and does not
  require a correct tool (torch, flowers) or breaks instantly (destroy
  speed 0).

Expected results: grass block → shovel; stone → pickaxe, ✘ by hand;
obsidian → diamond pickaxe, ✘ with iron, ✔ with diamond or netherite.

Modded blocks are handled automatically when the mod uses the vanilla tags
and tool component; others show no recommendation rather than a guess.

### 5.3 Mining progress

- `MultiPlayerGameMode.isDestroying()` and `getDestroyStage()` are public;
  `destroyBlockPos` and `destroyProgress` are private.
- `getDestroyStage()` gives 10 steps only. A smooth bar needs read access to
  `destroyProgress` and `destroyBlockPos` through an accessor Mixin
  (read-only, no behavior change). Q-TI3 decides.
- Shown only when `isDestroying()` and the destroy position equals the
  targeted position; hidden the same frame otherwise.
- **Multiplayer.** The client predicts progress itself and the server
  decides the actual break. Server-side differences (lag, plugins changing
  speed, attribute mismatches) can make the bar finish early or late. It is
  a client prediction and labeled as such in the docs, never "server
  progress".
- Creative mode and instant breaks show no bar.

## 6. Block-state providers [Proposed]

All values read directly from synced block-state properties.

| Provider | Blocks | Shows | V1? |
| --- | --- | --- | --- |
| Honey | beehive, bee nest | `Honey 3/5` (`HONEY_LEVEL`/`MAX_HONEY_LEVELS`) | V1 |
| Redstone wire | redstone dust | `Power 7` (`POWER`: the wire's own signal level) | V1 |
| Lever | lever | On / Off (`POWERED`) | V1 |
| Button | buttons | Pressed / Released (`POWERED`) | V1 |
| Repeater | repeater | Delay 1–4 ticks, Powered, Locked | V1 |
| Comparator | comparator | Mode compare/subtract, Powered (not output strength: stored in the server-side block entity) | V1 |
| Lamp | redstone lamp | On / Off (`LIT`) | V1 |
| Crops | crops with `AGE`, nether wart, cocoa, sweet berries | `Growth 57%` or `Mature` | V1 |
| Composter | composter | `Level 4/8` | Future |
| Cauldron | water / powder snow cauldron | `Level 2/3` | Future |
| Doors, trapdoors, gates | | Open / Closed | Future (visible in-world) |
| Facing | any | Direction | Exclude (low value) |

**Power wording.** "Power" in V1 is only the targeted block's own state
(wire `POWER`, `POWERED`/`LIT` flags). Received signal
(`Level.getBestNeighborSignal`) could be computed from client states but may
differ from the server for unloaded or plugin-altered neighbors; it is not
shown in V1 and never labelled as the same thing.

## 7. Entity information [Proposed]

### 7.1 Living entities

- Name: custom name if set, else the localized type name.
- Source namespace of the entity type.
- Health as heart icons (vanilla HUD heart sprites), half hearts honored.
  Above 20 max health (10 hearts): numeric `❤ 34 / 40` instead of rows.
- Max health is shown in the numeric form only.

### 7.2 Owners

- Owner reference (UUID) is synced for `TamableAnimal` only. *Correction
  2026-12-02: this line first said "and other `OwnableEntity` types", which
  is wrong for `AbstractHorse` and `Vex` ([§18](#18-jade-parity-audit-2026-12-02)).*
- Name resolution, local only: (1) the owner entity if loaded, (2) the tab
  list `getPlayerInfo(uuid)`. Otherwise show `Owner: unknown player`.
  *Superseded 2026-12-02 by TP1 ([§19](#19-tp1-tame-and-owner-accuracy-implemented-2026-12-02)):
  tame status, session memory, Minecraft's local name cache, and "Tamed" /
  "Tamed (owner name unavailable)" instead of "unknown player".*
- A UUID is never displayed. No profile or web lookup.
- Untamed animals show no owner line.

### 7.3 Other entities

- Items on ground: item name and count. Minecarts, boats, item frames,
  armor stands: name and namespace only in V1.
- **Players (privacy-conservative):** display name only; no health, no
  equipment, no ping (Q-TI7).

## 8. Visual layout [Proposed]

```
        ┌─────────────────────────────────────────┐
        │ [icon]  Stone                 ⛏ ✘       │
        │         Minecraft                        │
        │         Honey 3/5                        │  (only when present)
        │▔▔▔▔▔▔▔▔▔▔▔▔▔▔▔▔▔                         │  progress bar, 1 px
        └─────────────────────────────────────────┘
```

- Horizontally centered, 4 GUI px below the top edge; does not overlap the
  boss bar (moves below it when bars are present).
- Translucent dark background (about 75% opacity) with a 1 px subtle
  border, drawn with plain fills (no copied textures).
- 16 px item icon left; name white; namespace on its own line in blue
  italics, the conventional mod-name style; tool icons and mark right.
- Width and height follow the content; no empty rows.
- Hidden when the target is air or a miss, while a screen is open, when
  the HUD is hidden (F1) or the debug screen is shown.
- GUI scales 1–4: everything scales with the GUI; long names truncate with
  an ellipsis at 40% of the screen width.

## 9. Configuration [Proposed]

Uses existing Core setting descriptors; all LIVE.

| Setting | Type | Default |
| --- | --- | --- |
| `show_blocks` | boolean | true |
| `show_entities` | boolean | true |
| `show_tools` | boolean | true |
| `show_mining_progress` | boolean | true |
| `show_block_details` (honey, redstone, crops) | boolean | true |
| `show_health` | boolean | true |
| `show_owner` | boolean | true |
| `show_source` (namespace line) | boolean | true |

No position setting in V1 (top-center fixed; Q-TI5).

## 10. Technical architecture [Proposed]

Internal only, within the existing modular monolith:

- `TargetInfoFeature`: descriptor and settings; one HUD render callback
  registered at client init (Fabric HUD API), returning immediately when
  disabled.
- `TargetResolver`: reads `hitResult` / `crosshairPickEntity`; returns a
  small `Target` record; no ray casts.
- Providers, an explicit ordered list in code (no discovery):
  `BlockInfoProvider`, `ToolInfoProvider`, `MiningProgressProvider`,
  `BlockStateProvider`, `EntityInfoProvider`. Each adds lines to a reusable
  `TooltipModel`.
- `TargetInfoRenderer`: measures and draws the model.
- Pure logic (tool evaluation, line building, layout math) kept separate so
  it can be unit-tested; game tests cover live rendering.
- Optional read-only accessor Mixin for smooth progress (Q-TI3). No other
  Mixins expected.

## 11. Performance considerations [Proposed]

- Reuse vanilla's per-frame hit result; never cast again.
- Rebuild the model only when the target identity changes (position +
  block state, or entity id) or once per client tick for changing values
  (health, progress, states); render from the cached model every frame.
- Cache per block state: name component, namespace, tool categories, tier.
  The cache is bounded and cleared on disconnect and resource reload.
- No allocation per frame beyond the draw calls; item icons use vanilla's
  item renderer.
- Nothing is scanned at startup; caches fill lazily.
- No FPS claims; a profiling pass (spark or the debug pie) is part of
  implementation QA.

## 12. Compatibility [Proposed]

| Mod | Fabric id | Conflict | Proposal |
| --- | --- | --- | --- |
| Jade | `jade` (to confirm, Q-TI9) | Duplicate overlay at the same place | Declare as known conflict; by Core policy `target_info` auto-disables while Jade is present unless the player re-enables it |
| WTHIT | `wthit` (to confirm) | Duplicate overlay | Same |
| Other inspectors (e.g. older WAILA forks) | — | — | Not declared until found |

No `breaks` entry in `fabric.mod.json`; the player keeps the choice.

## 13. Acceptance criteria [Proposed]

- TI-AC-1 Looking at stone, grass block, oak log, torch shows the correct
  localized name and icon in en_us and pt_br.
- TI-AC-2 Vanilla blocks show `Minecraft`; a dev-fixture modded block shows
  its mod name.
- TI-AC-3 Stone → pickaxe; grass block → shovel; oak log → axe; torch and
  flowers → no tool information.
- TI-AC-4 Stone: ✘ by hand, ✔ with a wooden pickaxe. Obsidian: ✘ with iron,
  ✔ with diamond and netherite. Iron ore: ✘ with wooden, ✔ with stone.
- TI-AC-5 Leaves show both hoe and shears; cobweb shows sword and shears.
- TI-AC-6 Progress bar appears only while breaking the targeted block,
  reaches full on break and disappears the same frame breaking stops or the
  target changes; breaking time is unchanged with the feature on or off.
- TI-AC-7 Beehive honey shows `0/5` to `5/5`; no bee count is shown.
- TI-AC-8 Redstone wire shows its power 0–15; lever, button, lamp states
  and repeater/comparator properties match the block state.
- TI-AC-9 Wheat shows growth from 0% to `Mature`.
- TI-AC-10 A sheep shows name and hearts; a tamed wolf shows its owner's
  name when the owner is online; untamed wolf has no owner line; no UUID is
  ever shown. Extended by TP1-AC-1 to TP1-AC-6 (§19.6).
- TI-AC-11 Air, sky and open screens show nothing; F1 hides the overlay.
- TI-AC-12 Readable, centered, inside the screen at GUI scales 1–4 and
  854×480 to 3440×1440; no overlap with boss bars.
- TI-AC-13 Works on a vanilla-protocol server with no server mod; no packet
  is sent by the feature.
- TI-AC-14 Every setting applies without restart; disabling the feature
  removes the overlay immediately.
- TI-AC-15 All text uses translation keys in en_us and pt_br.
- TI-AC-16 With Jade installed, the conflict is reported and no duplicate
  overlay appears by default.
- TI-AC-17 Food HUD, Chat Heads and Keyboard Map game tests still pass.

## 14. QA checklist [Proposed]

Automated (disposable `build/run-gametest-*` folders): a game test places
the blocks above in a test world, aims the camera at each, and captures
screenshots at GUI scales 1–4; one run with Jade added through an optional
`-PjadeJar` property for the comparison/conflict check.

Manual (Product Owner, Prism and the Paper server; no server, plugin,
authentication or world changes):

1. Look at stone, grass, logs, ores, obsidian, leaves, torch; check icons
   and ✔/✘ with several tools.
2. Break blocks; watch the bar; stop midway; switch targets.
3. Find a beehive; check honey; tame a wolf; check owner with and without
   the owner online.
4. Place redstone dust, lever, button, repeater, comparator, lamp.
5. Toggle every setting; change GUI scale and language.
6. Compare side-by-side with Jade 26.3.5 in a disposable profile.
7. Confirm Food HUD, Chat Heads and Keyboard Map still work.

## 15. Decisions (the resolution of each is recorded in §0)

- **Q-TI1 [Approved 2026-11-23]** Approve id `target_info` (replacing `inspector`),
  milestone M1.4, default enabled.
- **Q-TI2 [Approved 2026-11-23]** Approve the V1 scope in §3 (rows marked V1).
- **Q-TI3 [Approved 2026-11-23]** Smooth progress via a read-only accessor Mixin, or
  10-step progress from `getDestroyStage()` without a Mixin.
- **Q-TI4 [Approved 2026-11-23]** Tool marks: ✔/✘ glyphs only, or also a short text
  ("Needs diamond") on tier failure.
- **Q-TI5 [Approved 2026-11-23]** Fixed top-center position in V1, or add a vertical
  offset setting.
- **Q-TI6 [Approved 2026-11-23]** Heart rows vs numeric health threshold (proposed: >10
  hearts → numeric).
- **Q-TI7 [Approved 2026-11-23]** Player targets: name only (proposed), or also health.
- **Q-TI8 [Approved 2026-11-23]** Show the mod display name (Fabric Loader metadata) or the
  raw namespace.
- **Q-TI9 [Approved 2026-11-23]** Confirm Jade/WTHIT mod ids from their JARs and approve
  the soft conflict declaration.
- **Q-TI10 [Approved 2026-11-23]** Whether the setting list in §9 is small enough, or
  merge `show_health`/`show_owner` into one entity-details toggle.
- **Q-TI11 [Deferred]** Fluids, villagers, equipment, spawners, composter,
  cauldron, generic state dump.

- **Q-TI12 [Approved 2026-12-02]** Offline owners: keep "unknown player" (today, per the
  non-goal "no profile lookups"), allow the client's **local** name cache
  (no network), or approve an opt-in Mojang profile lookup as Jade does?
  *Resolution (PO, TP1 brief):* local sources only: synced data, the local
  player, the player list, loaded entities and Minecraft's existing local
  name cache; a memory-only, bounded session memory is allowed. No Mojang or
  other HTTP lookup; the §1.2 non-goal stays.
  *TI-D2 note (2026-12-11, [Proposed]):* an optional companion could name
  offline and horse-family owners from the **server's** local user cache
  (no network on either side), through one entity-targeted
  `unified:entity_owner` capability; the client-only rules above stay
  unchanged ([TI-D2 §2](../../discovery/target-info-provider-discovery-ti-d2.md#2-animal-ownership)).
- **Q-TI13 [Approved 2026-12-02]** Wording: "Tamed" for horse-family animals whose owner the
  server does not send, and "Owner: offline or unknown player" for
  unresolved wolf and cat owners?
  *Resolution (PO, TP1 brief):* "Tamed" / "Domado" when the owner identity is
  not available; a separate wording that the owner name is unavailable when
  the UUID is known; never "unknown player" as if it named someone. Implemented
  as "Tamed (owner name unavailable)" / "Domado (nome do dono indisponível)" (§19).
- **Q-TI14 [Open]** Trial spawner cooldown: state only, "time unknown"
  (recommended), or also a labeled session estimate when the transition was
  observed? *Partly decided by the PO's TP2 brief [Approved 2026-12-02]:
  "Cooling down" without any countdown or estimate in TP2 ([§20](#20-tp2-trial-chambers-implemented-2026-12-02)). A
  session estimate stays open as TP5, subject to separate approval.*
- **Q-TI15 [Approved 2026-12-02]** Show vault eligibility ("You can unlock this vault" /
  "Already unlocked by you") derived from the synced connected-players set,
  only while the vault is active and the player in range?
  *Resolution (PO, TP2 brief):* only when reliable synchronized data supports
  it; missing data is never ineligibility; neutral or omitted otherwise.
  Implemented as a single positive line, "Reward available to you"; no
  "already unlocked" line, because absence from the set is not proof ([§20.4](#20-tp2-trial-chambers-implemented-2026-12-02)).
- **Q-TI16 [Open]** Where was the PO's comparison made (singleplayer or the
  Paper server; Jade on the server or not), and which animal and owner state
  (online, offline, horse) showed the wrong owner?
- **Q-TI17 [Open]** Approve the batch order TP1 to TP4 of the
  [audit §12](../../discovery/target-info-jade-parity-audit.md#12-implementation-batches),
  and record an optional Unified server component (BL-TI7) as research only?
  *Note 2026-12-03:* the server component's research (SC0) is written in
  [unified-server-companion](../../discovery/unified-server-companion.md),
  with [architecture](../../architecture/unified-server-companion.md) and
  [protocol V1](../../specifications/unified-server-protocol-v1.md), all
  [Proposed]. Target Info stays 100 % client-side; server-backed lines
  (exact trial spawner cooldown, horse owners, offline owner names) are not
  implemented. The PO decided Q-SC1 to Q-SC12 on 2026-12-03 and SC1 (the
  plain-Java protocol library) is done; Target Info integration starts no
  earlier than SC2. *Update 2026-12-03 (SC2):* the exact trial spawner
  cooldown is implemented as an optional server-backed line ([§22](#22-sc2-server-backed-trial-spawner-cooldown-implemented-2026-12-03));
  every other line stays client-side.

## 16. Implementation notes [Implemented 2026-11-23]

### 16.1 Code

Package `feature/targetinfo`:

- `TargetInfoSettings`, `TargetInfoFeature`: descriptor, eight LIVE
  booleans, Jade and WTHIT conflicts; the HUD element is registered once on
  the first enable (`TargetInfoHooks`, after the vanilla boss bar element)
  and returns at once while the feature is inactive.
- Pure, unit-tested rules: `ToolAdvice` (§5), `BlockDetails` (§6),
  `EntityDetails` (health and owner, §7), `OverlayRules` (suppression, boss
  bar offset, progress gating), `DetailLine`.
- `TargetResolver`: reads `Minecraft.hitResult` only (no ray cast); probes
  the vanilla tools of each category and tier with `getDestroySpeed` and
  `isCorrectToolForDrops`, cached per block state (LRU, 256 entries, cleared
  when the level changes). Mod names come from Fabric Loader metadata, with
  the namespace as fallback.
- `TargetInfoRenderer`: rebuilds the view when the game tick, the target
  (block position or entity) or the settings change; mining progress is read
  every frame. Fills, vanilla item icons, vanilla heart sprites and font
  glyphs only; no new textures.
- Fabric mod ids verified from the published JARs' `fabric.mod.json`:
  Jade 26.3.5+fabric → `jade`; WTHIT 21.0.0 (26.3) → `wthit`.

### 16.2 Mixins (read-only accessors, no injections)

| Id | Target | Reads |
| --- | --- | --- |
| TI-1 | `MultiPlayerGameMode` | `destroyProgress`, `destroyBlockPos` |
| TI-2 | `BossHealthOverlay` | `events` (only its size) |

TI-2 is the read-only minimum for the approved "adjusting for boss bars"
rule, because vanilla exposes no boss-bar count. **[Approved 2026-11-23]** by
the Product Owner after implementation: it must stay a read-only accessor that
reads only the size of `events`, and stays covered by the boss-bar game test
and `DetailsTest.overlaySitsBelowBossBars`.

### 16.3 Tool semantics as built

- A category is shown when its best vanilla tool breaks the block faster
  than the hand, or, for blocks that require a correct tool, when any of its
  tiers passes the drop check. Its icon is the lowest passing tier (wooden
  when no tier is required; shears have none).
- Mark: blocks requiring a correct tool get ✔ or ✘ from
  `held.isCorrectToolForDrops(state)`, the final authority also for modded
  tools. Hand-harvestable blocks get ✔ only when the held item is faster,
  never ✘.
- "Requires: <tool>" appears only after a failed check with exactly one
  correct category (cobweb, where sword and shears both pass, shows none).
- Verified results (game test): stone → wooden pickaxe; grass → shovel;
  oak log → axe; iron ore → stone pickaxe; diamond ore → iron pickaxe;
  obsidian → diamond pickaxe (✘ with iron, ✔ with diamond and netherite);
  oak leaves → hoe, sword and shears; cobweb → sword and shears (✘ by hand);
  torch and poppy → nothing.

### 16.4 Tests

- Unit: `ToolAdviceTest`, `DetailsTest`, `TargetInfoFeatureTest` (LIVE
  toggles, Jade/WTHIT conflict default and explicit choice); the
  localization test covers every `TargetInfoTexts` key.
- Client game test `runGameTestTargetinfo` (disposable world): every
  block, tool and state above, smooth progress (a new value each tick) and
  its cancellation, Creative, honey 0–5, redstone, wheat and nether wart,
  sheep hearts, tamed wolf owner, unknown owner, iron golem numeric health,
  sky, F1, open screen, two boss bars, GUI scales 1–4 at 1920×1080, every
  setting and the feature toggle.
- Optional `runGameTestTargetinfoJade -PjadeJar=<path>`: Jade loaded, the
  feature starts disabled by the conflict, the same scenes with Jade alone,
  then with both after an explicit enable.

### 16.5 Comparison with Jade 26.3.5 (screenshots, same scenes)

- Matched: top-center panel, icon left, name, blue italic mod name, tool
  icons right with a check or cross, the same tool set on leaves (hoe,
  sword, shears), hearts for small mobs, owner line, honey level.
- Intentional differences: ours adds a short "Requires: Diamond Pickaxe"
  line on a failed check; the mod name is the second line (Jade puts it
  last); a 4 px top margin; the mark is beside the icons rather than over
  them; mobs above 10 hearts show numbers (Jade draws hearts).
- Not comparable: in singleplayer Jade also runs on the integrated server
  and shows the bee count ("Bees: 0"); ours never shows it (§3 row 13).
- Unverified: Jade on a server without Jade; WTHIT side by side.

### 16.6 Known limitations

- Multiplayer mining progress is the client's prediction; the server
  decides the actual break.
- Owner names resolve only when the owner is loaded nearby or in the player
  list; otherwise "unknown player". *Updated by TP1 (§19.7).*
- Thin blocks (redstone dust, young crops) are targeted only where vanilla's
  outline shape is hit, as with the vanilla crosshair.
- Entities have no icon; tamed wolves (40 health) show numeric health.
- Not covered automatically: a real Paper server, other mods' blocks, and
  WTHIT side by side.

## 17. Placed Shulker Box contents [Implemented 2026-11-27]

Target Info shows a representative item on a placed Shulker Box's icon, drawn
like Shulker Preview's slot icon (the actual item, half size, top-right
quadrant of the box icon), plus a "Contents as last seen" line.

### 17.1 What the client can know (verified in 26.3 with `javap` and a game test)

- `ShulkerBoxBlockEntity` does not override `getUpdateTag`/`getUpdatePacket`;
  `BaseContainerBlockEntity.getUpdateTag` returns an **empty** tag. A placed
  box's items are therefore never sent to clients: not in chunk data, not in
  block-entity updates.
- **Singleplayer** uses the same network path: the client's block entity is
  empty while the integrated server's holds the items (asserted by the game
  test). Reading the integrated server's world from client code would work
  only in singleplayer and is not done.
- **Multiplayer (vanilla or Paper):** identical; nothing more is sent.
- **The only legitimate source** is the box's own menu while the player has
  it open (`ShulkerBoxMenu`, filled by the server's container packets).
- A box never opened in this session is **unknown**: no icon, no guess.

### 17.2 Last-seen snapshots (`ShulkerSnapshots`)

A cache is necessary: without it nothing could ever be shown.

- **Attribution:** when the player uses a placed Shulker Box (Fabric
  `UseBlockCallback`, observing only) and a `ShulkerBoxScreen` opens within
  20 ticks while that block is still a Shulker Box, the menu belongs to that
  position. Otherwise nothing is recorded.
- **Capture:** the menu's 27 container slots are copied when the screen
  closes, through Shulker Preview's own summary builder
  (`ShulkerContents.summaryOf`).
- **Scope:** memory only, bounded (512), keyed by dimension and position,
  cleared on every join and disconnect, so nothing crosses servers or worlds.
  Never written to disk.
- **Invalidation:** a Mixin observes `ClientLevel.sendBlockUpdated`; any
  change of block at a remembered position (broken, replaced, recolored)
  drops its snapshot.
- **Never current:** the contents can change after closing (hoppers, other
  players, commands), so the overlay says "Contents as last seen".
- Nothing is recorded while Target Info is off.

### 17.3 Selection and settings

- The icon comes from `ShulkerSummary.iconStack`, Shulker Preview's rule: the
  first occupied slot by default, or the predominant item when the player's
  Shulker Preview `slot_icon_source` is "predominant". The stored choice is
  followed even while Shulker Preview itself is off.
- No new setting. Target Info's master switch controls display and recording.
- An empty box shows no icon and no line.

### 17.4 Validation

`runGameTestTargetinfo`, section `placedShulkers`: unknown before opening
(client block entity empty, server's full); first occupied (dirt) after
open and close; predominant (stone) after changing the preference, and back;
a replaced box is unknown again; an empty box shows nothing; all 16 dye
colors; Target Info off draws and records nothing. A dedicated-server run was
not needed for the data boundary: the singleplayer client receives exactly
what a dedicated server sends (verified above).

### 17.5 Limitations

- Only boxes opened by this player in this session have an icon.
- The icon can be out of date after the box was closed (labelled).
- A server plugin that opens a Shulker-type menu of its own in response to
  using a box would be attributed to that box. The snapshot would still be
  labelled "last seen" and would drop on any block change.

## 18. Jade parity audit (2026-12-02)

Audit against Jade `26.3-fabric` (`7c57c36`, 26.3.5) source and the 26.3
client bytecode: [target-info-jade-parity-audit](../../discovery/target-info-jade-parity-audit.md).
Research only; **no behavior changed**. Summary:

- **Incorrect or misleading:** tamed horse-family animals show no owner line
  (owner not synced, I-1); §4 and §7.2 claimed it was synced (I-2,
  corrected above); offline wolf and cat owners read "unknown player"
  where Jade shows a name through its server part or a client Mojang
  profile lookup (I-3).
- **Trial Chambers:** the spawner state, the Ominous flag, the spawned mob,
  the vault state and the player's own vault eligibility are all
  client-available and not shown (Jade does not show the states either).
  The remaining spawner cooldown (`cooldownEndsAt`) is **server-only**: Jade
  shows it only through its server part (always present in singleplayer).
- **Client-available gaps:** spawner mob, note block, composter, hopper
  locked, armor, villager profession and level, horse stats and others
  (audit §4).
- **Server-only (not shown client-only):** container and furnace contents,
  brewing, bee count, comparator output, status effects of other entities,
  breeding, growth, restock and conversion timers.
- Backlog [BL-TI1 to BL-TI7](../../development/technical-backlog.md#a8-target-info-parity);
  questions Q-TI12 to Q-TI17 (§15); manual cases TI-01 to TI-05 in the
  [QA backlog](../../qa/pending-manual-tests.md).

## 19. TP1: tame and owner accuracy [Implemented 2026-12-02]

Batch TP1 of the [Jade parity audit](../../discovery/target-info-jade-parity-audit.md#12-implementation-batches),
backlog BL-TI1. Product decisions from the PO's TP1 brief (Q-TI12, Q-TI13
[Approved 2026-12-02]). Only the owner line changed; no other provider.

### 19.1 Data sources (Verified, Minecraft 26.3 `javap`)

| Entities | Tame status | Owner UUID on the client |
| --- | --- | --- |
| Wolf, cat, parrot, Nautilus, zombie Nautilus (`TamableAnimal`) | `isTame()`: synced `DATA_FLAGS_ID` bit 4 | `getOwnerReference()`: synced `DATA_OWNERUUID_ID` |
| Horse, donkey, mule, llama, trader llama, skeleton and zombie horse (`AbstractHorse`) | `isTamed()`: synced `DATA_ID_FLAGS` bit 2 | none: `owner` is a server-only field, null on the client |
| Camel, camel husk (`Camel extends AbstractHorse`) | **none**: camels need no taming and `Camel.isTamed()` always returns `true` (Verified), so it carries no information; treated as not tame | none |
| Other `OwnableEntity` (for example `Vex`, modded types) | a synced owner reference, if any | as the type syncs it |

The integrated server's objects are never read: singleplayer behaves like a
remote server.

### 19.2 Name resolution (local only)

In order, the first non-blank answer wins:

1. **Live:** the local player (UUID match), the owner entity loaded on this
   client (`EntityReference.getEntity`, a player's profile name), the
   player list (`getPlayerInfo(uuid)`).
2. **Session memory:** a name found by step 1 for an owner of a targeted
   animal earlier in this connection.
3. **Minecraft's local name cache:** `Minecraft.services().nameToIdCache().get(uuid)`,
   an in-memory map lookup with no network call (Verified: `CachedUserNameToIdResolver.get(UUID)`
   reads `profilesByUUID` only). Read, never written or copied.

Never: a Mojang or other HTTP request, a custom packet, a server component,
a UUID shown as a name, or a guess.

### 19.3 Session memory

`OwnerNames`: RAM only, at most 256 entries (least recently used dropped),
cleared on every join and disconnect. It holds only owners resolved live
while the player looked at their animal; the player list is never copied,
and nothing is written to disk.

### 19.4 Display

| State | en_us | pt_br |
| --- | --- | --- |
| Not tame | no line | no line |
| Tame, owner name known | `Owner: Alex` | `Dono: Alex` |
| Tame, owner UUID known, name not known locally | `Tamed (owner name unavailable)` | `Domado (nome do dono indisponível)` |
| Tame, no owner UUID on the client (horse family, or none set) | `Tamed` | `Domado` |

One row at most. "Owner: unknown player" and its key are removed. An animal
is never called wild; the `show_owner` setting governs the row.

### 19.5 Architecture

- `TameOwnership` (pure): tame flag + optional UUID + resolver → `Wild`,
  `Tamed`, `OwnerUnavailable` or `Owned`.
- `OwnerNames` (pure): source order and session memory.
- `TargetResolver.ownerLine`: the only Minecraft-facing code (tame flag per
  family, sources, text). `TargetInfoHooks` clears the memory on join and
  disconnect. `EntityDetails.Owner` was removed.
- Cost: run once per client tick for the targeted entity only; hash lookups.

### 19.6 Acceptance criteria and validation

- TP1-AC-1 Tame `TamableAnimal`, owner online or loaded: `Owner: <name>`.
  *Game test (wolf, Nautilus).*
- TP1-AC-2 Owner UUID known, no local name: `Tamed (owner name unavailable)`;
  the UUID never appears. *Game test, unit.*
- TP1-AC-3 Tame horse, llama: `Tamed`, never a name, even in singleplayer
  with the local player as owner. *Game test.*
- TP1-AC-4 Untamed wolf, Nautilus, horse, llama: no line; a camel shows no
  ownership row before or after `tameWithName`. *Game test.*
- TP1-AC-5 Session memory: an owner seen online keeps the name after logging
  off; cleared on reconnect; bounded; Minecraft's cache read but not copied;
  live names win; animals of different owners never share a name. *Unit
  (`TameOwnershipTest`).*
- TP1-AC-6 No network request, no persistence, no other provider changed.
  *Code review.*

Manual cases TI-06 and TI-07 in the [QA backlog](../../qa/pending-manual-tests.md)
cover Paper multiplayer and real offline owners.

### 19.7 Limitations

- Horse-family owners are never named client-only (server-only field).
- Camels show no ownership row: vanilla gives them no tame state the
  client could read.
- An owner who left before the player looked at their animal this session,
  and is not in Minecraft's local name cache, shows `Tamed (owner name
  unavailable)`.
- Minecraft's local name cache can hold a name the player has since changed;
  it is still that UUID's last locally known name.
- Jade parity is not claimed: Jade can name offline owners through its
  server part or a Mojang lookup, which Unified does not use.

## 20. TP2: Trial Chambers [Implemented 2026-12-02]

Batch TP2 of the [Jade parity audit](../../discovery/target-info-jade-parity-audit.md#12-implementation-batches),
backlog BL-TI2. Product rules from the PO's TP2 brief [Approved 2026-12-02].
Lines appear under the block name, governed by `show_block_details`; no new
setting, no new layout.

### 20.1 Data sources (Verified, Minecraft 26.3 `javap`)

| Information | Source on the client | Synced? |
| --- | --- | --- |
| Trial spawner state | block state `TrialSpawnerBlock.STATE` (`trial_spawner_state`) | Yes |
| Trial spawner Ominous | block state `TrialSpawnerBlock.OMINOUS` | Yes |
| Next mob | `TrialSpawnerStateData.nextSpawnData`, from the block entity update tag `spawn_data`; its `id` resolved in the entity registry | Yes (update tag) |
| Cooldown end, cooldown length, wave counts, detected players | `cooldownEndsAt`, the per-spawner config, `totalMobsSpawned`, `currentMobs`, `detectedPlayers` | **No** (server only) |
| Vault state | block state `VaultBlock.STATE` (`vault_state`) | Yes |
| Vault Ominous | block state `VaultBlock.OMINOUS` | Yes |
| Connected players | `VaultSharedData.connectedPlayers`, update tag `shared_data` | Yes |
| Rewarded players, activation ranges, key item | `VaultServerData.rewardedPlayers`, `VaultConfig` | **No** |

Two read-only accessor Mixins: `TrialSpawnerStateDataAccessor` (field
`nextSpawnData`) and `VaultSharedDataAccessor` (package-private
`getConnectedPlayers()`). No injection; behavior unchanged. The next mob is
read directly, never through `getOrCreateDisplayEntity`, which on the client
creates spawn data from the client's unsynced default config (it has no
spawn potentials, so it would yield an id-less entry, but it is not used).

### 20.2 Trial spawner lines

| State (`trial_spawner_state`) | en_us | pt_br |
| --- | --- | --- |
| `inactive` (no mob to spawn) | State: Inactive | Estado: Inativo |
| `waiting_for_players` (no player detected yet, or spawning not allowed here, e.g. Peaceful) | State: Waiting for players | Estado: Aguardando jogadores |
| `active` | State: Active | Estado: Ativo |
| `waiting_for_reward_ejection` | State: Preparing reward | Estado: Preparando recompensa |
| `ejecting_reward` | State: Ejecting reward | Estado: Ejetando recompensa |
| `cooldown` | State: Cooling down | Estado: Em recarga |

Then `Ominous` / `Sombrio` only for Ominous spawners (vanilla pt_br uses
"Sombrio/Sombria" for Ominous items), then `Mob: <name>` / `Criatura: <name>`
when a synced `spawn_data` names a registered entity type. A state name this
version does not know shows no state row. The title stays the vanilla block
name ("Trial Spawner" / "Gerador do Desafio").

### 20.3 Cooldown

`cooldownEndsAt` is never sent to clients, and the cooldown length is per
spawner and server-only. TP2 shows `Cooling down` and **no time, countdown or
estimate**. An estimate is TP5, subject to separate approval (Q-TI14). Since
SC2 an **exact** remaining time appears only when an optional Unified Server
companion answers ([§22](#22-sc2-server-backed-trial-spawner-cooldown-implemented-2026-12-03));
the client still never estimates one.

### 20.4 Vault lines and eligibility

`State: Inactive / Active / Unlocking / Ejecting reward` (pt_br: `Inativo /
Ativo / Destrancando / Ejetando recompensa`), then `Ominous`, then at most
`Reward available to you` / `Recompensa disponível para você`.

Semantics (Verified): while the vault is `inactive` or `active`, the server
refreshes `connectedPlayers` at most every 20 ticks as the players its
detector finds in range (activation range when inactive, deactivation range
when active; non-spectators in line of sight) **minus** the players already
rewarded, and the vault is `active` exactly when that set is not empty.
While `unlocking` or `ejecting` the set is not refreshed.

Rule: `Reward available to you` only when the state is `active` **and** the
local player's UUID is in the synced set. Every other case shows nothing:
absence from the set can mean already rewarded, out of range, out of sight
or spectating, and the ranges are not synced, so "already claimed" is never
claimed. A visually active vault alone (active for another player) shows no
reward line. The synced set is read as it is now; it is not stored, so it is
never a claim history.

### 20.5 Unavailable or replaced block entities

The block state rows always come from the block state. If the block entity is
not loaded, not yet received or of another type, the mob row and the reward
row are omitted. A reload or reconnect re-sends both update tags with the
chunk, so they are current again.

### 20.5a Refresh fix found by the TP2 game test

The view was rebuilt once per change of the level's game time. Game time
stops while a server's ticking is frozen (`/tick freeze`), so a block that
changed under the crosshair kept its old lines. The view is now rebuilt once
per **client** tick (a counter in `TargetInfoHooks`, outside the rendering
classes so early ticks load nothing). Same cost; no other behavior changes.

### 20.6 Singleplayer and multiplayer

Every value comes from what a vanilla or Paper server sends to any client;
the integrated server's objects are never read, so singleplayer shows the
same as a remote server. Neither needs anything installed on the server.

### 20.7 Acceptance criteria and validation

- TP2-AC-1 Each of the six spawner states and four vault states shows its own
  label. *Unit; game test (spawner states pinned with `tick freeze`).*
- TP2-AC-2 Ominous spawners and vaults show `Ominous`; normal ones show no
  such row. *Unit; game test.*
- TP2-AC-3 The mob row appears only from synced `spawn_data`. *Unit; game
  test (with and without `spawn_data`).*
- TP2-AC-4 `Cooling down` never comes with a number or time. *Unit; game test.*
- TP2-AC-5 `Reward available to you` appears when the real server lists the
  player, and disappears after the player is recorded as rewarded, with no
  replacement "claimed" row. *Game test (server ticking normally); unit.*
- TP2-AC-6 Missing block entity, stale states and unknown state names add no
  row. *Unit.*
- TP2-AC-7 TP1 owners and the other block and entity rows are unchanged.
  *Existing unit and game tests.*

Manual cases TI-08 to TI-12 in the [QA backlog](../../qa/pending-manual-tests.md)
cover real Trial Chambers, reconnects, chunk reloads and the Paper server.

### 20.8 Limitations

- No remaining cooldown, wave or mob counts (server-only); the remaining
  cooldown only with a server companion (§22).
- No "already unlocked by you" (not derivable); the key item a vault needs is
  not shown (its config is server-only).
- The mob row shows the spawner's synced next mob; a custom spawner with
  several mob types shows the next one only.
- Jade parity is not claimed: Jade shows a cooldown through its server part,
  and no state, Ominous flag or vault information.

## 21. TP3: vanilla block information [Implemented 2026-12-03]

Batch TP3 of the [Jade parity audit](../../discovery/target-info-jade-parity-audit.md#12-implementation-batches),
backlog BL-TI3, from the PO's TP3 brief. Rows appear under the block name,
governed by `show_block_details`; layout unchanged.

### 21.1 Data sources (Verified, Minecraft 26.3 `javap`)

| Block | Class and field | Source | Remote multiplayer | When unavailable | Exactness |
| --- | --- | --- | --- | --- | --- |
| Mob spawner | `BaseSpawner.nextSpawnData` (private; read by accessor Mixin `BaseSpawnerAccessor`), its `id` resolved in the entity registry | Block entity update tag `SpawnData` (`SpawnerBlockEntity.getUpdateTag` = custom data minus `SpawnPotentials`) | Yes | No block entity: no row; no usable `id`: `Mob: unknown` | Exact (the spawner's next mob) |
| Note block | `NoteBlock.NOTE` (0–24), `NoteBlock.INSTRUMENT` (`NoteBlockInstrument`, `isTunable()`) | Block state | Yes | Unknown instrument: no instrument row | Exact |
| Composter | `ComposterBlock.LEVEL` (0–8, `READY` = 8) | Block state | Yes | — | Exact level; no time |
| Hopper | `HopperBlock.ENABLED` (false while powered) | Block state | Yes | — | Exact |
| Water and powder snow cauldron | `LayeredCauldronBlock.LEVEL` (1–3) | Block state | Yes | — | Exact |
| Lava cauldron | `LavaCauldronBlock` (always full) | Block class | Yes | — | Exact |
| Empty cauldron | `CauldronBlock` | Block class | Yes | — | Exact |
| TNT | `TntBlock.UNSTABLE` | Block state | Yes | — | Exact |

The integrated server's objects are never read. The spawner's mob is read
directly from the synced field; `getOrCreateDisplayEntity` is never called,
because it creates spawn data when it is missing. Nothing is written to any
block entity.

### 21.2 Lines

| Block | en_us | pt_br |
| --- | --- | --- |
| Mob spawner | `Mob: Skeleton`, or `Mob: unknown` | `Criatura: Esqueleto`, `Criatura: desconhecida` |
| Note block, tunable instrument | `Note: F♯ (12)`, `Instrument: Harp` | `Nota: Fá♯ (12)`, `Instrumento: Harpa` |
| Note block on or under a head | `Instrument: Zombie Head` (Minecraft's own head names; no note row: heads play one fixed sound) | `Instrumento: Cabeça de Zumbi` |
| Composter | `Compost: 4/7`; level 8 `Ready to collect` | `Composto: 4/7`, `Pronto para coletar` |
| Hopper | `Enabled` / `Disabled by redstone` | `Ativado` / `Desativado por redstone` |
| Cauldron | `Empty`; `Level: 2/3`; lava `Full` | `Vazio`; `Nível: 2/3`; `Cheio` |
| TNT | unstable only: `Unstable: ignites when broken` | `Instável: acende ao ser quebrada` |

Note names follow the note block's scale: note 0 is F♯ and each step is a
semitone, so names repeat every 12 notes and the number tells the octaves
apart (0, 12, 24 are all F♯). pt_br uses solfège (Fá♯, Sol, Lá…). Instrument
names are Unified's own keys: vanilla 26.3 has no translations for them. The
cauldron's content is not repeated: the block name already says it ("Water
Cauldron", "Caldeirão de Água"). The hopper is never called "Locked": a
powered hopper stops moving items, which is not a container lock. TNT
`unstable` means a player breaking it outside Creative primes it
(`TntBlock.playerWillDestroy`, Verified).

### 21.3 Deliberately omitted

- Spawner delay and spawn countdown: `Delay` is in the update tag, but the
  client counts it down on its own (`BaseSpawner.clientTick`), so it is not
  authoritative.
- Spawner range, counts and potentials (`SpawnPotentials` is removed from the
  update tag).
- Hopper, composter and cauldron contents or timers: server-only or not
  meaningful (a composter turns ready on a scheduled tick).
- Primed TNT fuse: an entity, TP4 scope.
- Vanilla limitation (Verified, `BaseSpawner.load`): an update without
  `SpawnData` leaves the client's previous mob in place. A spawner replaced
  by an empty spawner within the same tick can therefore keep the old name
  until the chunk is reloaded. Normal play never does this.

### 21.4 Architecture

`BlockProviders` holds one small reader per block family in a fixed list,
checked in order (first match wins); each reads the synced state or block
entity and hands plain values to the pure `BlockDetails` / `TrialChambers`.
The former `details` chain and the TP2 reader moved there unchanged. No new
framework, setting or packet.

### 21.5 Acceptance criteria and validation

- TP3-AC-1 Each provider in §21.2 shows its row from the synced state. *Unit;
  game test.*
- TP3-AC-2 Spawner: known mob named; no usable id: `Mob: unknown`; no block
  entity: no row; never a delay. *Unit; game test.*
- TP3-AC-3 Note: 0, 12 and 24 are F♯ with their number; a head instrument
  shows no note. *Unit; game test with a real head placed on top.*
- TP3-AC-4 Composter 0–7 and ready; cauldron empty, partial, full, lava. *Unit;
  game test.*
- TP3-AC-5 Hopper follows a real redstone block; never `Locked`. *Game test.*
- TP3-AC-6 TNT: no row when stable, one row when unstable, no number. *Unit;
  game test.*
- TP3-AC-7 Every new key exists in en_us and pt_br; TP1, TP2 and the older
  rows unchanged; no duplicate rows. *Unit; game test.*

Manual cases TI-13 to TI-18 in the [QA backlog](../../qa/pending-manual-tests.md).

### 21.6 Candidates (not implemented) [Proposed]

Client-available and useful, recorded for a later batch:

- Respawn anchor charges (`RespawnAnchorBlock.CHARGE`, block state).
- Own power of daylight detectors, target blocks and weighted pressure
  plates (`POWER`).
- Lectern has a book, jukebox has a record (`HAS_BOOK`, `HAS_RECORD`; titles
  server-only).
- Chiseled bookshelf occupied slots (`SLOT_*_OCCUPIED`).
- More crops: stems, pitcher crop, torchflower, cave vines berries.

## 22. SC2: server-backed trial spawner cooldown [Implemented 2026-12-03]

Implemented by the PO's brief "SC2: Fabric Server Companion & First
End-to-End Provider" (2026-12-03). Architecture:
[unified-server-companion](../../architecture/unified-server-companion.md);
wire contract: [protocol V1](../../specifications/unified-server-protocol-v1.md)
(capability schema in §13 there).

### 22.1 Behavior

- TP2's lines are unchanged. When the targeted trial spawner's synced state
  is `cooldown` **and** the connection negotiated
  `unified:trial_spawner_cooldown` with a Unified Server companion, one line
  is added right after `State: Cooling down`:

| Server answer | en_us | pt_br |
| --- | --- | --- |
| Counting down | Cooldown ends in 29:58 | Recarga termina em 29:58 |
| Server ticking frozen (`/tick freeze`) | Cooldown paused, 29:58 left | Recarga pausada, faltam 29:58 |

- Times are `m:ss` or `h:mm:ss`, rounded up to whole seconds, converted
  from game ticks at the level's current tick rate (`/tick rate`).
- The client counts down from the server's snapshot with its own synced
  level game time (`TimedSnapshot`, protocol §9). It never makes a value up:
  no line without a valid answer, and none once the snapshot is elapsed,
  inconsistent (more than 40 ticks behind, or the clock went backwards) or
  older than its time-to-live plus grace. In all those cases the panel
  shows TP2's `Cooling down` alone.
- Without a companion (vanilla, Paper without the plugin, a disabled
  companion or provider, a protocol mismatch, a timeout) Target Info behaves
  exactly as TP2, with no request sent.
- Target Info disabled: no handshake is started and no query is sent; a
  session already open on that connection stays idle until it ends.

### 22.2 Requests and cache

- One query per target identity: session id, dimension, position, block
  (`minecraft:trial_spawner`) and a **target generation**. The generation
  changes when the session, dimension, position or block state changes, or
  when the previous target resolution did not ask for the line (the player
  looked elsewhere, the spawner left the cooldown state or was replaced, or
  the panel was hidden). Late answers for an older generation are dropped
  (`RequestTracker`).
- Cache: in memory only, at most **256** entries (LRU), keyed by that
  identity (no string hashing); cleared on disconnect, server switch or
  session end. Time-to-live **10 s**: while the player keeps looking, the
  entry is revalidated with its revision (the server answers
  `NOT_MODIFIED` when nothing changed) and the old value is shown for at
  most 2 s more meanwhile.
- After `UNAVAILABLE`, a timeout (1 s), an undecodable answer or an
  elapsed/inconsistent snapshot: no new query for that target for 5 s.
  After `BUSY`: the server's retry hint; since SC3 consecutive `BUSY`
  replies double the wait from 50 ms up to 5 s (a longer hint wins; any
  `RESULT` resets it), and since SC3.1 no query is sent to that server, for
  any target, until the wait ends (the server drops the session's frames
  meanwhile, protocol §7.1). After `DENIED` or `UNSUPPORTED`:
  not again for that target in the session.
- The client never exceeds the rate in `WELCOME` (token bucket, default
  4/s, burst 8). No request every tick, no polling, no push.
- A change that none of the generation triggers reveal (for example a
  spawner replaced by an identical cooldown state while a screen hid the
  panel) is corrected by the revision check within 10 s.

**SC8.1 query discipline (2026-12-11, regression-tested).** A QUERY is sent
only for a target that has server data (a trial spawner in its cooldown
state with block details shown; a placed Shulker Box), only while the
overlay is drawn (Target Info enabled, HUD visible, no screen open), only
for a capability the session negotiated, and only when the cached answer's
TTL has passed or a retry is due, with at most one request waiting for the
target. Ordinary blocks, chests, entities and every target without a
companion send nothing. A request the connection did not accept is not
recorded. The handshake (HELLO) is control traffic, sent once per connection
from a client tick after the client's own channel registration
([architecture §14.7](../../architecture/unified-server-companion.md#147-sc81-bug-sc8-01-paper-never-answered-2026-12-11)).

### 22.3 Code

- `unified.qol.core.companion.CompanionClient` (Core, shared by future
  server-backed providers): payload registration at client start, receiver
  and connection hooks installed when Target Info is first enabled, HELLO
  only once the server announced `unified:companion`
  (`minecraft:register`, Fabric and Paper both send it in the play phase),
  5 s handshake timeout, per-connection state, listener per capability.
- `feature.targetinfo.ServerCooldowns`: the cache and generation logic of
  §22.2; `TrialChambers.cooldownRemaining/cooldownFrozen/duration` (pure);
  `BlockProviders.trialSpawner` asks only in the cooldown state.
- The protocol library is nested (`include`) and loads once with the
  companion (verified at run time, §22.4).

### 22.4 Acceptance criteria and validation

| ID | Criterion | Result 2026-12-03 |
| --- | --- | --- |
| SC2-AC-1 | QoL alone: unchanged TP2 lines, no session, no request | Passed: `tests/server-runtime` QolOnly (singleplayer) and the focused `runGameTestTargetinfo` |
| SC2-AC-2 | QoL with the companion: exact time shown, `State` line kept | Passed: Companion scenario, singleplayer (`Cooldown ends in 30:00` within 30 min ± 1 s) |
| SC2-AC-3 | No repeated query while an answer is fresh | Passed: 0 queries in the 60 ticks after the first answer |
| SC2-AC-4 | A changed spawner never shows the previous value | Passed: cooldown → idle → new 1-minute cooldown shows ≤ 1:00 (this check found and fixed a stale-generation bug during SC2) |
| SC2-AC-5 | A client without QoL never negotiates or queries | Passed: ServerOnly scenario, singleplayer (0 sessions, 0 queries) |
| SC2-AC-6 | One protocol library copy with both mods | Passed: one `io_github_brener_fregulia_protocol` in all scenarios |
| SC2-AC-7 | Real network connection to a dedicated server | **Not run:** the harness has the case (`TestWorldBuilder.createServer()` and `connect()`), but it runs only when `eula.txt` in the run directory says `eula=true`, which the agent does not set on anyone's behalf. Server-side behavior on a dedicated server is covered by the companion's game tests |
| SC2-AC-8 | Durations, rounding, tick rate, line placement | Passed: `TrialChambersTest` (2 new tests) |

Manual cases: [QA backlog](../../qa/pending-manual-tests.md), SC2-01 to
SC2-08 (Pending).

### 22.5 Limitations

- Only the trial spawner cooldown; owners, vault history and containers are
  not server-backed (later milestones, or out of scope per Q-SC7).
- The companion must be installed on the server, or, for singleplayer, in
  the same profile as QoL; it is never bundled into QoL (Q-SC4). **Revised
  by SC8 (§23):** singleplayer and the LAN host no longer need it.
- No separate client toggle: per Q-SC9 the line is used automatically while
  Target Info is enabled.
- Paper servers: no plugin yet (SC4), so Paper behaves like vanilla.

## 23. SC8: authoritative placed Shulker Box summaries [Implemented 2026-12-11]

**[Approved 2026-12-11]** Brief SC8 (PO). Architecture and server side:
[unified-server-companion.md §14](../../architecture/unified-server-companion.md);
capability: [protocol §15](../../specifications/unified-server-protocol-v1.md).

### 23.1 Sources

- **Singleplayer and LAN host:** Unified Client's own integrated-server host
  answers the host player (on by default); LAN guests stay client-only
  unless the host installed Unified Server Fabric.
- **Remote servers:** Unified Server Fabric or Paper, only when the
  administrator set `providers.shulker_summary` to true (off by default).
- **Otherwise:** the §17 last-seen snapshot, unchanged.

### 23.2 Behaviour

- Asked only while a Shulker Box is targeted and the session granted the
  capability (`ServerShulkerSummaries`); the first query carries no
  revision, later ones the cached revision every second while targeted
  (`NOT_MODIFIED` when unchanged; a changed box is sent in full at once).
  Answers are kept per target identity (session, dimension, position,
  block and generation) and shown for at most 3 seconds without a fresh
  answer.
- **Display:** the representative item on the box icon by the Shulker
  Preview `slot_icon_source` choice (first occupied by default, or
  predominant), drawn as before; Shulker Preview's two slot-overlay bars
  (item capacity blue, red when full; occupied slots turquoise; rows 13–14
  of the icon, 13 px); and the line "Contents: N/27 slots · M items"
  ("Conteúdo: N/27 slots · M itens"), or "Contents: empty". The server
  sends item ids only, so the icon is the plain item (no enchantment glint
  or other components).
- **Precedence:** an authoritative summary always replaces the last-seen
  snapshot and its "Contents as last seen" line. `DENIED` hides the
  snapshot too, for that position and block until the session ends.
  `UNAVAILABLE` (pending loot, out of reach, unloaded) and a missing
  capability fall back to the snapshot.
- No new setting: Target Info's switch controls asking and display; the
  icon follows the Shulker Preview preference even while Shulker Preview
  is off (§17.3).

### 23.3 Validation

`runGameTestTargetinfo`: every earlier scene runs client-only (host
suspended, development hook `IntegratedHost.suspendForDevelopment`), then
`authoritativeShulkers` in a second world: an unopened box is known
(screenshot `33-shulker-authoritative`), the preference applies, a change
while targeted arrives within the revalidation, an empty box shows
"Contents: empty" without icon or bars, and a box locked after being seen
shows nothing about its contents (`34-shulker-denied`). Runtime scenarios
with the production JARs: [architecture §14.6](../../architecture/unified-server-companion.md).
Manual QA: SC8-01 to SC8-05.

### 23.4 Limitations

- The bars come from the capacity in basis points: they can differ from
  Shulker Preview's by one pixel when the fill sits within 0.01 % above a
  pixel boundary.
- Item ids longer than the protocol's 64-byte limit (some modded items)
  make the summary unavailable; the snapshot is shown instead.
- LAN guests and remote players without an opted-in companion keep the
  last-seen behaviour.

## 24. TP4: client-synced entity details [Implemented 2026-12-13]

Batch TP4 of the [Jade parity audit](../../discovery/target-info-jade-parity-audit.md)
and [TI-D2](../../discovery/target-info-provider-discovery-ti-d2.md) (§3,
§9), from the PO's brief "MV2.2 Completion + RM2 + TP4" (2026-12-13).
Every value is already on a vanilla client; nothing is queried, so these
rows work the same in singleplayer, on vanilla servers and with or without
a companion. Shared code for 26.3 and 26.4 Fabric, no version adapter.

### 24.1 Data sources (Verified with `javap` and the decompiled classes, identical on 26.3 and 26.4)

| Row | Source | Exactness |
| --- | --- | --- |
| Profession, level | `VillagerDataHolder.getVillagerData()` (`DATA_VILLAGER_DATA`): profession holder, level 1–5; villagers and zombie villagers | Exact |
| Converting | `ZombieVillager.isConverting()` (`DATA_CONVERTING_ID`) | Exact; the remaining time is server-only and never shown |
| Strength | `Llama.getStrength()` (`DATA_STRENGTH_ID`, 1–5); llamas and trader llamas | Exact |
| Speed, jump | Synced attributes `movement_speed`, `jump_strength`, `gravity` of horses, donkeys, mules, skeleton and zombie horses | Exact attributes; derived values below |
| Armor, toughness | Synced attributes `armor`, `armor_toughness` (equipment modifiers included) | Exact |
| Baby | `LivingEntity.isBaby()` (synced baby flag) | Exact |
| Lectern, jukebox | Block states `HAS_BOOK`, `HAS_RECORD` | Exact; page, book text and disc stay server-only |

An attribute the entity does not have gives no row. Players keep the
privacy rule of §7.3 (name only).

### 24.2 Formulas

- **Speed (blocks per second)** = `movement_speed × 0.98 / (1 − 0.6 × 0.91) × 20`.
  Each ridden tick adds the attribute scaled by the rider's forward input
  (`LivingEntity.aiStep` multiplies it by 0.98) and the ground keeps
  `0.6 × 0.91` of the horizontal velocity (default block friction times
  `BASE_HORIZONTAL_AIR_DRAG`); on normal ground
  `getFrictionInfluencedSpeed` adds no factor. The same formula gives the
  player's 4.317 blocks/s walk for 0.1. Ordinary ground only: ice, soul
  sand, water and effects on the rider are not modelled.
- **Jump (blocks)**: the highest point of a fully charged ridden jump
  (`executeRidersJump` sets the vertical velocity to `jump_strength`), then
  per tick: move, subtract `gravity`, keep 98 %. The same simulation gives
  the player's 1.2522-block jump for 0.42. Jump Boost is not included (mob
  effects are not synced to other clients).
- Both are rounded to one decimal, like health.
- **Measured in game on both targets**: the game test rides a horse with
  speed 0.25 and jump 0.8 on flat stone: 10.792953 blocks/s and
  3.970818 blocks, against 10.792953 and 3.970818 from the formulas.
- Llamas show strength only (they cannot be steered). Camels and camel
  husks show neither speed nor jump: they dash instead of a charged jump.

### 24.3 Lines

| Target | en_us | pt_br |
| --- | --- | --- |
| Villager, zombie villager | `Profession: Farmer`, `Level: Apprentice (2/5)` (vanilla `merchant.level.N` names); unemployed `Profession: None`; no level for unemployed and nitwits | `Profissão: Agricultor`, `Nível: Aprendiz (2/5)`, `Profissão: Nenhuma` |
| Zombie villager being cured | `Converting to a villager` | `Convertendo em aldeão` |
| Horse family | `Speed: 9.7 blocks/s`, `Jump: 3.1 blocks` | `Velocidade: 9.7 blocos/s`, `Salto: 3.1 blocos` |
| Llama | `Strength: 4/5` | `Força: 4/5` |
| Any living entity with armor | `Armor: 5`, `Armor Toughness: 2` (vanilla attribute names; only above zero) | `Armadura: 5`, `Resistência da Armadura: 2` |
| Young mob | `Baby` (adults get no row) | `Filhote` |
| Lectern | `Has a book` / `No book` | `Com livro` / `Sem livro` |
| Jukebox | `Has a music disc` / `No music disc` | `Com disco de música` / `Sem disco de música` |

### 24.4 Settings

New `show_entity_details` (boolean, default on, LIVE): hides every entity
row above; health, owner and source keep their own settings. Lectern and
jukebox follow `show_block_details`. An existing configuration without the
key keeps working and gets the default; no migration.

### 24.5 Validation

- Unit: `EntityInfoTest` (formulas against the player's walk and jump,
  rounding, villager, llama, armor, baby, converting, lectern, jukebox,
  every key in en_us and pt_br); `TargetInfoFeatureTest` (descriptor).
- Game test `runGameTestTargetinfo` (AT2-TARGET), 26.3 and 26.4: villager
  (farmer, nitwit, unemployed), converting zombie villager with a diamond
  helmet, baby zombie, baby and adult sheep, horse, llama, camel, the setting,
  pt_br, lectern and jukebox states, the ridden speed and jump measurement,
  and, with the integrated server's companion session open, **zero QUERY
  frames** for villager, horse, llama, lectern and jukebox targets.
- Manual cases TI-19 to TI-21 in the [QA backlog](../../qa/pending-manual-tests.md).

### 24.6 Not in TP4

Owner names (`entity_owner`), block progress and entity timers (TI-O1,
TI-B1, TI-E1) stay proposals of TI-D2. Pet armor (wolf armor, horse armor)
appears through the armor attribute; item frame contents from the audit's
TP4 row are not part of this brief.

**TP4 approval [Approved 2026-12-13]:** the PO approved the wording above,
the absence of an adult row and the horse-stat limitations as implemented
(brief "TI-O1 — Target Info Entity Ownership").

## 25. TI-O1: server-backed entity owners [Implemented 2026-12-13]

Batch TI-O1 of [TI-D2](../../discovery/target-info-provider-discovery-ti-d2.md)
(§5.1, §9; decisions D1–D3 [Approved 2026-12-13]). The owner row of §19
keeps its wording and its `show_owner` setting; the companion only fills in
what the client cannot know.

**Order of resolution.** For a tamed animal (wild animals never ask):

1. Local sources, as in §19: the local player, a loaded player or owner
   entity, the player list, this session's learned names and the client's
   own user cache. A wolf, cat, parrot or nautilus whose owner the client
   can name sends **no query**.
2. Only when that fails (always for the horse family, which never syncs an
   owner; or an owner UUID nobody local knows) and only while the overlay
   shows the animal, with a session that granted `unified:entity_owner`
   ([Protocol V1 §16](../../specifications/unified-server-protocol-v1.md#16-capability-unifiedentity_owner-schema-1-ti-o1)),
   the client asks for **that targeted animal** (network id, UUID, type).
   There is no way to ask for an arbitrary UUID.
3. The server's owner UUID is first resolved locally again; otherwise the
   server's name is shown and learned for the session (§19 name memory).

**Display.** `Owner: <name>` when a name is known; otherwise the TP1
wording: `Tamed (owner name unavailable)` when an owner UUID is known
(including from the server), `Tamed` for the horse family without an
answer. A UUID is never shown.

**Caching and traffic.** Answers are cached per animal UUID for the
session (at most 256, least recently used first), revalidated after the
60 s TTL with the answer's revision while still targeted (`NOT_MODIFIED`
for an unchanged owner). UNAVAILABLE and timeouts retry after 5 s;
DENIED and UNSUPPORTED stop asking about that animal for the session. At
most one request is outstanding for the target (SC8.1). Everything is
cleared when the session ends (disconnect, reconnect, world change). A
change of owner within the TTL can therefore show the previous owner for up
to 60 s.

**Server policy.** `providers.entity_owner` and
`providers.entity_owner_names` (live, both on by default; companion
architecture §17). No external HTTP, profile service, blocking disk read,
chunk loading or world mutation on any platform.

**Platforms.** Fabric Client 26.3 and 26.4; Unified Server Fabric 26.3 and
26.4; the integrated host on both; Unified Server Paper 26.3. Paper 26.4
remains blocked (MV2.2). In singleplayer the client and the integrated
server share one user cache, so a name the server would withhold can still
be known locally.

**Validation (2026-12-13).** Protocol vectors and codec tests; provider
game tests on a dedicated server (`EntityOwnerGameTest`, 26.3 and 26.4:
offline cached owner, unavailable name, horse family, names withheld,
provider off live, invalid and stale targets); the host scene in
AT2-TARGET (local owner with zero queries, untamed horse with zero queries,
horse owner, offline cached owner, unknown owner, names withheld, provider
off, `show_owner` off with zero queries); and `OwnerScenario` over real TCP
in AT3-FABRIC-TCP (26.3, 26.4) and AT3-PAPER-TCP (26.3). Reconnect is
covered by the session reset (§22) and AT3's reconnect steps. A second
real remote player owning the animal is manual case TI-22.

## 26. TI-B1: server block progress [Implemented 2026-12-13]

Batch TI-B1 of [TI-D2](../../discovery/target-info-provider-discovery-ti-d2.md)
(§5.2, §6; D4, D6), from the PO's brief "TI-B1 — Target Info Block
Progress" (2026-12-13). Rows are added after the block's client-synced rows
(§21) and only with **Block details** and the new **Block progress**
setting (`show_block_progress`, default on) both on.

| Block | Rows (English) | Asked when |
| --- | --- | --- |
| Furnace, blast furnace, smoker | `Cooking: 35%, 0:07 left`; `Fuel: 96%, 1:17 left` (`Fuel: 1:17 left` when the total is unknown) | the block state is lit |
| Brewing stand | `Brewing: 50%, 0:10 left` (`Brewing: 0:10 left` without a total); `Fuel: 19 uses` | always |
| Beehive, bee nest | `Bees: 2/3`, after the honey row | always |
| Comparator | `Output: 9` (Fabric servers) | always |
| Lectern | `Page 2 of 5`, after "Has a book" | it holds a book |

Portuguese: `Cozinhando`, `Combustível`, `Preparando`, `Abelhas`, `Saída`,
`Página %s de %s`, `(pausado)`.

**Rules.** A percentage appears only when the server sent the total.
Countdowns are extrapolated locally from the `TimedSnapshot` (§22 rules);
a countdown that has run out or whose clock looks inconsistent is omitted
until the next answer, never guessed; a frozen server shows
`0:07 (paused)`. Without a companion, with the provider off or for an
answer not yet received, only the client-synced rows appear.

**Traffic.** Only the targeted eligible block, only while shown; at most
one pending request; cached per target identity (session, dimension,
position, block, generation; at most 256). The generation changes whenever
the synced block state changes (lit, bottles, honey, powered, book), so
those changes re-ask at once. Revalidation with the revision after a TTL of
10 s (furnace, brewing), 5 s (beehive, lectern) or 2 s (comparator); after
a countdown elapses the client re-asks 1 s later (the next item of a
cycle). UNAVAILABLE and timeouts retry after 5 s; DENIED and UNSUPPORTED
stop for that target. Batching does not apply: no eligible block has a
second capability.

**Limitations.** A change the block state does not show (input removed
from a lit furnace, a bee entering, a comparator's input, a turned page)
appears after at most one TTL. Paper: no fuel percentage and no comparator
row.

**TI-E1 corrections (2026-12-13).** *Stalled furnace:* vanilla resets the
cook progress of a lit furnace that cannot smelt (full or mismatched
result slot, no recipe) on its next tick, so the server sends no cook
snapshot and the cooking row disappears within one TTL instead of counting
down. In the single tick before that reset, Fabric detects the stall
exactly (vanilla's own check through the public recipe API) and sends the
cook snapshot frozen, shown `(paused)`; Paper detects it partially
(`FurnaceInventory.canSmelt` or a full result stack; a different item in
the result slot is not seen), so a Paper answer from that one tick may
still count down. *Paper comparator:* answered `UNAVAILABLE` (the
information is technically unavailable, not denied by policy); the client
keeps a bounded negative cache (at most 256 places, 60 s) for comparator
`UNAVAILABLE` answers only, so it does not re-ask on every look; every
other `UNAVAILABLE` still retries after 5 s.

**Validation (2026-12-13).** Vectors and codec tests; formatter tests;
`BlockProgressGameTest` on Fabric 26.3 and 26.4 (furnace cycles,
interruption, exhausted fuel, brewing, bees, comparator changes, lectern
pages without text, revisions, invalid and stale targets, live switch);
the host scene in AT2-TARGET; `ProgressScenario` over real TCP in
AT3-FABRIC-TCP (26.3, 26.4) and AT3-PAPER-TCP (26.3). Manual case TI-23.

## 27. TI-E1: server entity timers [Implemented 2026-12-13]

Batch TI-E1 of [TI-D2](../../discovery/target-info-provider-discovery-ti-d2.md)
(§5.3, §6; D5, D6), from the PO's brief "TI-E1 — Target Info Entity
Timers" (2026-12-13); accepted by the PO on 2026-12-13 with its six design
deviations ([TI-D2](../../discovery/target-info-provider-discovery-ti-d2.md),
[Approved 2026-12-13]). Rows follow the client-synced entity rows (§24), only
with **Entity details** and the new **Entity timers** setting
(`show_entity_timers`, default on) both on.

| Rows (English) | Mob | Source |
| --- | --- | --- |
| `Grows up in 18:20` | growing baby (not age-locked) | server |
| `Can breed again in 4:10` | adult animal after breeding | server |
| `In love: 0:25 left` | animal in love mode | server |
| `Cured in at most 2:40` | zombie villager being cured | server (an upper bound: iron bars and beds speed it up at random) |
| `Next egg in 3:05` / `Next scute in 6:00` | adult chicken (not a jockey) / armadillo (Fabric servers) | server |
| `Restocks today: 1` | villager with a trading profession | server |
| `Age locked` | mob locked with a golden dandelion | synced flag (no companion needed), or the server |

Portuguese: `Cresce em`, `Pode procriar de novo em`, `Apaixonado: faltam`,
`Curado em no máximo`, `Próximo ovo em`, `Próxima escama em`,
`Reabastecimentos hoje`, `Idade travada`.

**Rules.** An absent field gives no row; nothing is guessed. Countdowns
follow §22 (`TimedSnapshot`): extrapolated locally, omitted once run out or
inconsistent, `(paused)` on a frozen server. A synced vanilla age lock
always suppresses the growing-up row. Never UUIDs, NBT or player data.

**Traffic.** Asked only for an ageable mob or a zombie villager being
cured, only while it is shown, never for other entities. Cached per entity
UUID (at most 256): revision revalidation after 10 s while a countdown is
present, 30 s for counters only (restocks, lock); re-asked 1 s after a
countdown elapses; `UNAVAILABLE` and timeouts retry after 5 s; `DENIED` and
`UNSUPPORTED` stop for that entity. **Batching:** when the owner (§25) and
the timers of the same entity both need asking in one resolution, they go
in one QUERY with two items (shared target key and request id); each
answer goes to its own cache, revision and TTL.

**Platform differences.** Paper (public API only): no armadillo scute row;
the age lock is Bukkit's own flag (the client's synced vanilla flag still
governs the growing-up row). Paper 26.4 remains blocked (MV2.2).

**Validation (2026-12-13).** Vectors and codec tests; formatter tests;
`EntityTimersGameTest` on Fabric 26.3 and 26.4 (growing and locked babies,
breeding and love, conversion, chicken and armadillo, restocks, batched
owner and timers, invalid targets, live switch); the host scene in
AT2-TARGET; `TimersScenario` over real TCP in AT3-FABRIC-TCP and
AT3-PAPER-TCP. Manual case TI-24.

**Acceptance evidence (2026-12-13, local-first runner, frozen artifacts,
source 54a2856 plus the TI-E1 working tree).** Server game tests 49/49 on
26.3 and 26.4. AT2-TARGET PASS on 26.3 (`run-mztw06rx`) and 26.4
(`run-cgdv1345`); AT3-FABRIC-TCP PASS on 26.3 (`run-3dyvdfgx`) and 26.4
(`run-ppjyiokn`, `--online`); AT3-PAPER-TCP PASS on 26.3 (`run-3dyvdfgx`).
Paper 26.4 BLOCKED (MV2.2). SHA-256:

| Artifact | SHA-256 |
| --- | --- |
| `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `fc75042d4defaffb347248416191fafd00cf1da5560c367d66934bec70ed9d56` |
| `unified-server-fabric-26.3.0-alpha.1-SNAPSHOT.jar` | `a1cd0cf8392496568bee34e7a5d33e19ea4d2c19f083d32f1bc43174f5d9efcd` |
| `unified-server-paper-26.3.0-alpha.1-SNAPSHOT.jar` | `e0bf216484bf83c6270ae6d6d0838cca2d79fbac1bc0cd1ac298c668f2f0b4be` |
| `unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `ca03ab4a2d98b77eeab06796cac8e3d9751da045b970e00bbe4a24a8b31dcfe3` |
| `unified-server-fabric-26.4.0-alpha.1-SNAPSHOT.jar` | `07fd405090a2c583fa8c57b5ef567fa63a1536c3276e818c8fa4dbab39ddce9b` |

## 28. BUG-TI-01: Target Info and the Player List [Implemented 2026-12-14]

*Reconstructed 2026-12-16 (DOC-TI-01) from the implementation (`bde4e89`), the changelog and the acceptance case
`TI-PLAYERLIST-TCP`; the original section was lost with the file's accidental truncation in `bde4e89`.*

**Problem.** On multiplayer servers vanilla shows the Player List while its key is held, in the same upper-centre
region that §8 gives to the Target Info panel, so the two overlapped (reported by the PO on their own server).

**Behavior [Approved, PO report 2026-12-14].**

- While vanilla shows the Player List, Target Info draws nothing. The cached view, the settings snapshot and the
  providers are kept, so it draws again on the first frame after the list closes.
- "Shown" is vanilla's own decision (the Player List key binding as remapped, the server kind, the listed players and
  the list objective), read from the `visible` field of `PlayerTabOverlay` through a read-only Mixin accessor
  (`PlayerTabOverlayAccessor`); Target Info never recomputes it. Vanilla sets the flag later in the frame, so the
  answer is the previous frame's. With a remapped key, holding the old key alone hides nothing.
- Singleplayer, where vanilla does not show the list for one player, is unchanged. No setting, packet or server
  request was added; the rest of the HUD (hotbar included) is unaffected.

**Validation.** Automated case `TI-PLAYERLIST-TCP` (real dedicated server over TCP, fixture `fabric-26.3`, suite
`at3`; scenario `PlayerListScenario`): TI-PL-01 visible before, TI-PL-02 suppressed while the list is shown, TI-PL-03
restored after it closes, TI-PL-04 remapped binding, TI-PL-05 hotbar unchanged. Keys go through Fabric's test input,
the list state is vanilla's flag, and the panel is checked in real screenshots. It passed in the Fast runs on 26.3
and 26.4 on 2026-12-16. Manual case TI-PL-M1: **Passed by the PO on 2026-12-16** (including remapping).

## 29. BUG-TI-02, BUG-TI-02.1 and BUG-TI-02.2: entity titles [Implemented 2026-12-16]

**Rule [Approved, PO briefs 2026-12-16].** A non-player entity's title is its custom name when that name has
visible text (not empty, not whitespace-only; a name that merely looks like a registry identifier is a legitimate
name and is kept). Otherwise it is the vanilla entity-type text (`EntityType.getDescription()`), resolved by the
active language and resource packs; there is no catalog of our own. Players, dropped items and blocks keep their
titles. Client-only: no server request, protocol change or setting. Code: `EntityTitles`.

**BUG-TI-02 (blank title).** Vanilla `Entity.getName()` returns a custom name as it is, so an empty custom name gave
a blank title; reproduced in-game before the fix (a wolf with `CustomName:""`). Whether the PO's Paper 26.3 server
sends empty custom names for unnamed tameables was not observed by the agent.

**PO manual result, 2026-12-16 (Paper 26.3, `pt_br`), partial.** The empty title was corrected, but the fallback
showed the raw identifier `skeleton_horse` instead of a localized name. Not acceptable in any language.

**BUG-TI-02.1 investigation.** The identifier `skeleton_horse` is not vanilla text: the only code that produced a
bare registry path was the last-resort branch of the BUG-TI-02 fix, taken when the entity-type text had no visible
character. Real-game checks in a clean environment could not reproduce it: on Fabric 26.3 and 26.4 (singleplayer,
`AT2-TARGET`) and on the real Paper 26.3 fixture over TCP (`AT3-PAPER-TCP`), the rendered titles equal the
vanilla language-file entries in `en_us` and `pt_br` (for example "Cavalo-Esqueleto"), including tamed and
identifier-like custom names. The server therefore does not supply the identifier in that environment. The cause
that remains is on the PO's client: the active language or a resource pack giving `entity.minecraft.skeleton_horse` a
blank string. **This is a hypothesis, not confirmed.** *(Confirmed by BUG-TI-02.2, §29.2: a resource pack.)* Correction (verified): when the type text is blank, the en_us
entry of the same key from the loaded resources is shown, and only if that is blank too the registry path; each such
case logs `Feature target_info: the active language gives entity type ... a blank name` once per type with the
description, custom name and what is shown, so the PO's log identifies the real cause if the title is still wrong.

**BUG-TI-02.1 validation (superseded in part by §29.5).** Unit: `EntityNameTest`. Client (`AT2-TARGET`, Fast, Fabric 26.3 and 26.4): wolf, cat, horse, skeleton
horse, pig, cow and sheep, each in `en_us`, `pt_br`, `en_us` switched without restarting, unnamed, empty, blank,
"Grumm", identifier-like and removed names, asserting the exact title from the vanilla language file read straight
from the resources; a blank `pt_br` translation injected for the skeleton horse shows the en_us text (that
synthetic injection replaced the game's whole `Language` and never a real pack stack, so it could not catch §29.2;
§29.5 replaces it). Paper 26.3
(`AT3-PAPER-TCP`, `EntityTitleScenario`): the same matrix plus tamed wolves, cats, horses and skeleton horses.
Framebuffer evidence is saved by both. `TI-PLAYERLIST-TCP` (§28) still passes.

### 29.1 BUG-TI-02.2: PO evidence (2026-12-16)

With the BUG-TI-02.1 build in `pt_br`, the horse showed `Horse` and the skeleton horse `Skeleton Horse`, both on the
PO's Paper 26.3 server and in a local singleplayer Creative world. Other Target Info labels were translated. The
server is not needed to trigger it. BUG-TI-02 stays open until the PO passes TI-NM-M1
([QA backlog](../../qa/pending-manual-tests.md)).

### 29.2 Root cause (Verified on the PO's instance, read-only, 2026-12-16)

Collected from the Prism instance the PO plays on ("SERVER BDR26"), without changing anything in it:

- Minecraft 26.3, Fabric Loader 0.20.1, `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` (SHA-256 `4991ca67…2c792`,
  installed 2026-12-16 13:36, the BUG-TI-02.1 build). `options.txt`: `lang:pt_br`.
- Enabled resource packs, lowest to highest priority: vanilla, LowOnFire, Better Leaves, Fresh Animations, Fast Better
  Grass, Connected Paths, Continuity (2 built-in), crops-3d, Weskerson's 3D Items, FA+All Extensions, Low Shield,
  Round Trees, Enhanced Boss Bars, **Recolourful Containers 3.1.4**, Enchanted Books. The log's last
  `Reloading ResourceManager` line lists the same order.
- Every enabled pack and every mod JAR (31 mods, none a language or name mod) was scanned for language files that
  define the horse-family, wolf or cat keys. Only **Recolourful Containers 3.1.4** does. In each of its language files
  (`pt_br` and `en_us` included) `entity.minecraft.horse`, `skeleton_horse`, `donkey`, `mule` and `zombie_horse` are
  `" "` (EN QUAD, a space character). The same files blank about sixty container titles. That fits a GUI pack
  that draws its own container titles, since the horse inventory screen titles itself with the entity name; this
  purpose is an inference, not stated by the pack.
- `latest.log` (session started 13:36): `Feature target_info: the active language gives entity type horse a blank name
  … showing the en_us text`, and the same for `skeleton_horse`.

So the effective `pt_br` text of these keys is blank because of the resource pack. The language loader and other mods
are not involved. The BUG-TI-02.1 fallback then searched only `en_us`, skipped the pack's blank `en_us` entry and
showed the vanilla English text. The vanilla `pt_br` text ("Cavalo", "Cavalo-Esqueleto") was loaded but never
consulted. That part was Unified's defect. The earlier `skeleton_horse` identifier is consistent with the BUG-TI-02
build, which had no English fallback; that log was not available to confirm it.

### 29.3 Rule: title hierarchy [Approved, PO brief BUG-TI-02.2, 2026-12-16]

1. A custom name with visible text (identifier-like names included).
2. The entity-type text the game resolves (active language, every resource pack and mod). It stays a translatable
   component, so it follows the language.
3. When that text is blank: the highest-priority entry with visible text in the active language's lower layers (a
   lower-priority pack or a mod).
4. Then the original vanilla entry of the active language. It is the bottom layer of the same stack, so steps 3 and
   4 are one walk from the top layer down.
5. Then the en_us entry, chosen the same way (highest-priority entry with visible text).
6. The registry path only when no layer has readable text.

"Visible text" uses the same test as custom names: at least one character that is not whitespace, a space separator
or a control character. Layers are read exactly as `ClientLanguage.loadFrom` loads them: every namespace's
`lang/<code>.json`, each resource stack from the lowest-priority pack to the highest, parsed with vanilla's
`Language.loadFromJson`. That covers modded entities in their own namespace and keys defined in another namespace's
file. Nothing is hardcoded. The game's `Language`, vanilla nameplates, the horse inventory title and every other
screen keep the pack's text. Only Target Info's title recovers. When the active language is English or does not
exist (the game then shows English), only steps 5 and 6 apply after step 2. Code: `EntityTitles`,
`TranslationRecovery`, `TranslationLayers` (in `unified.qol.core.text` since SA3.3, shared with Inventory Tabs'
container names).

### 29.4 Performance and diagnostics

- **No cost while titles have text.** Steps 1–2 are what Target Info already did.
- **One read per language load.** The first blank title after a load reads the active language's and en_us's files
  once. Only the keys whose effective text is blank are kept (a few dozen with the PO's pack), each with its
  recovered text and evidence. Every later lookup is a map read; nothing is parsed per frame or per entity.
- **Invalidation.** The cache is tied to the identity of the `Language` instance the game installs on every
  language reload: a language change, a resource-pack change or F3+T. The next blank title after a reload reads the
  files again. Only a weak reference to the old instance is kept.
- **Bounded log.** One `Feature target_info: entity type <path> has a blank name in <language> (blank entry from pack
  <id>); showing …` line per type and language, at most 256 in a session. It names the pack that blanked the name
  and the layer used.

### 29.5 BUG-TI-02.2 validation

**Unit.** `TranslationLayersTest`: lower layer over a blank top, highest-priority readable layer rather than
vanilla, every layer blank, untracked keys not stored, modded keys. `EntityNameTest` also covers U+2000.

**Client, real resource packs** (`AT2-TARGET`, `TargetInfoGameTest.resourcePackNames`). The test writes three packs
into the test profile:

- `unified_ti_blank` (highest): blanks horse, skeleton horse, donkey, zombie horse (U+2000), mule and wolf (`""`) in
  `pt_br` and `en_us`, as the PO's pack does.
- `unified_ti_names` (below it): readable `pt_br` mule and cat names and an `en_us` cat name.
- `unified_ti_language`: defines the language `qa_ti`, whose only entry is a blank horse.

Expected texts come from the vanilla pack's own files (`getVanillaPackResources()`) and the test packs' files on
disk, never from the merged language or Unified code. Checked with exact rendered-title assertions (the title
Target Info drew) and framebuffer screenshots (`21e-pack-*`):

- `pt_br`: horse "Cavalo", skeleton horse "Cavalo-Esqueleto", donkey "Burro", wolf "Lobo" (vanilla `pt_br`); mule
  "Mula do Pacote" (the lower pack's readable entry, not vanilla); cat "Gata do Pacote" (a meaningful override,
  step 2). Each type was also tested named ("Grumm"), with an identifier-like name and with the name removed.
- Outside Target Info, the game's language still returns the blank entries and `EntityTypes.HORSE`'s description
  is still U+2000.
- One language read serves all those titles and frames. F3+T (`reloadResourcePacks`) reads the files exactly once
  more and gives the same titles.
- `en_us` (switched without restart): vanilla English for the blanked types, "Pack Cat" for the cat.
- `qa_ti`: the horse shows the vanilla `en_us` "Horse" (no readable `qa_ti` layer).
- After the blank pack is removed: the pack override and vanilla titles come back through step 2, with no language
  read.

The earlier en_us/pt_br matrix (wolf, cat, horse, skeleton horse, pig, cow, sheep) still runs unchanged.

**Runs (2026-12-16, Fast, `--feature target_info`, direct launch, hash-verified distribution JARs rebuilt from this
change, `verifyDist` passed on both targets):**

| Run | Target | Client JAR SHA-256 | Verdicts |
| --- | --- | --- | --- |
| `run-i5mylv6p` | Fabric 26.3 | `b2025429…c2ed495f` | 5 PASS (`AT2-TARGET` optimized; `AT1-SETTINGS` and `TI-PLAYERLIST-TCP` optimized and baseline) |
| `run-if3e7x_o` | Fabric 26.4 | `fb6c1dda…f5ba6e6a` | 5 PASS (same cases) |

Each run logged 22 BUG-TI-02.2 title checks with no mismatch, plus one `Feature target_info` diagnostic line per
type and language naming `file/unified_ti_blank` (or `file/unified_ti_language`) as the source of the blank entry.
`TI-PLAYERLIST-TCP` is the BUG-TI-01 regression (§28) over real TCP.

An earlier 26.3 attempt (`run-1o7araku`) froze the stale BUG-TI-02.1 JAR from `dist/` (SHA-256 `4991ca67…`, the
same build as the PO's). Its game stopped with `NoClassDefFoundError`, so the run failed and nothing passed on the
wrong artifact. The distribution was rebuilt before the runs above.

**Not done:** the PO's own instance was not modified or launched. Its pack set was not reproduced as a whole; the
regression reproduces the mechanism (blank `pt_br` and `en_us` entries above vanilla) in a disposable profile.

### 29.6 Limitations

- Vanilla's `DeprecatedTranslationsInfo` key renames are not replayed in the recovery walk. A pack that still uses a
  renamed key's old name is not consulted for that key. No such case is known for entity names.
- Recovery reads the client's resources only. A server that sends its own entity names (custom names) is shown as
  sent (step 1).

## 30. Enhanced Debug coexistence (ED2) [Implemented 2026-12-21]

Enhanced Debug's entity count ([Enhanced Debug V1](enhanced-debug-v1.md) §7)
draws a small label above the targeted group of mobs.

- **Localization:** it reuses Target Info's entity-name fallback
  (`TranslationRecovery`) for localized type names.
- **Layout:** the label never covers Target Info's panel. Target Info
  publishes the panel's area each frame it is drawn, through the Core's
  `HudOccupancy`. The label moves below any area it would overlap.
  Target Info itself is unchanged: it draws where it always did.
- **Coverage:** the ED-DEBUG scenario checks both are drawn in the same
  frame without overlapping.
