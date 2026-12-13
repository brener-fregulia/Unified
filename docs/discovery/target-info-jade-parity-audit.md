# Discovery: Target Info and Jade feature parity audit

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Written 2026-12-02 under the PO's brief "Target Info / Jade Feature Parity
Audit". Research and planning only: **no Target Info behavior changed**.
Spec: [target-info-v1](../qol/specifications/target-info-v1.md) (§18 records
this audit). Backlog: [BL-TI1 to BL-TI7](../development/technical-backlog.md#a8-target-info-parity).

**Implementation status (updated 2026-12-02):** TP1 (owner correctness,
BL-TI1) is implemented: [target-info-v1 §19](../qol/specifications/target-info-v1.md#19-tp1-tame-and-owner-accuracy-implemented-2026-12-02).
I-1 and I-2 are fixed; I-3 is improved (session memory and Minecraft's local
name cache, otherwise "Tamed (owner name unavailable)") but offline owners
are still not named as Jade names them. Correction found during TP1:
camels need no taming (`Camel.isTamed()` always returns `true`), so they get
no ownership row; the horse rows in §4.6, §6 and §8 apply to the other
`AbstractHorse` types.

TP2 (Trial Chambers, BL-TI2) is implemented: [target-info-v1 §20](../qol/specifications/target-info-v1.md#20-tp2-trial-chambers-implemented-2026-12-02).
Spawner state, Ominous and synced mob; vault state, Ominous and "Reward
available to you". The planned "already unlocked" line was dropped: absence
from the connected set also means out of range, out of sight or spectating,
and vault ranges are not synced (§7.3 refined). No cooldown time is shown
without a server companion; with Unified Server Fabric installed on the server
(or in the same singleplayer profile) the exact remaining cooldown is shown
(SC2, [target-info-v1 §22](../qol/specifications/target-info-v1.md#22-sc2-server-backed-trial-spawner-cooldown-implemented-2026-12-03)).
TP3 (vanilla blocks, BL-TI3) is implemented: [target-info-v1 §21](../qol/specifications/target-info-v1.md#21-tp3-vanilla-block-information-implemented-2026-12-03):
mob spawner mob, note and instrument, composter, hopper enabled or disabled
by redstone (not "locked"), cauldron levels and unstable TNT. Remaining block
candidates are listed in §21.6 there. TP4 (client-synced entity details, lectern and jukebox) is implemented 2026-12-13: [target-info-v1 §24](../qol/specifications/target-info-v1.md#24-tp4-client-synced-entity-details-implemented-2026-12-13). TP5 remains pending.

**TI-D2 (2026-12-11):** owner mechanisms (Jade and WTHIT re-read
upstream), a vanilla sync audit for the remaining candidates, a provider
matrix and proposed companion schemas:
[TI-D2 discovery](target-info-provider-discovery-ti-d2.md). TP4 stays
client-only; server-only values map to the proposed TI-O1, TI-B1 and TI-E1
batches.

Server-only values (class **C4**, BL-TI5, BL-TI7): an optional server
companion was researched on 2026-12-03 (SC0, all [Proposed], nothing
implemented): [discovery](unified-server-companion.md) with its provider
matrix in §14, [architecture](../architecture/unified-server-companion.md)
and [protocol V1](../specifications/unified-server-protocol-v1.md). SC1 (the
protocol library) is done since 2026-12-03; until a companion and its
providers exist (SC2–SC5), every C4 value stays unavailable in Target Info.

Evidence labels:

- **Verified:** read in Jade's source at the commit below, in the Minecraft
  26.3 merged client jar (`javap -p -c`), or in Unified's source and tests.
- **Inferred:** follows from verified facts; not run in game.
- **Unverified:** needs a game session or the PO's environment.

## Contents

1. [Jade version and source](#1-jade-version-and-source)
2. [Unified Target Info today](#2-unified-target-info-today)
3. [Data classes](#3-data-classes)
4. [Comparison matrix](#4-comparison-matrix)
5. [Missing information](#5-missing-information)
6. [Incorrect or misleading information](#6-incorrect-or-misleading-information)
7. [Trial Spawner and Vault deep dive](#7-trial-spawner-and-vault-deep-dive)
8. [Tamed animal owner deep dive](#8-tamed-animal-owner-deep-dive)
9. [Jade networking and Paper](#9-jade-networking-and-paper)
10. [Presentation](#10-presentation)
11. [Performance](#11-performance)
12. [Implementation batches](#12-implementation-batches)
13. [Acceptance criteria](#13-acceptance-criteria)
14. [Test strategy](#14-test-strategy)
15. [Open questions](#15-open-questions)

## 1. Jade version and source

| Item | Value |
| --- | --- |
| Repository | [Snownee/Jade](https://github.com/Snownee/Jade), branch `26.3-fabric` |
| Commit | `7c57c36d4fd01ee8e0236329d485824b61f75865` (2026-11-13) |
| Version | `mod_version=26.3.5`, `minecraft_version=26.3`, Fabric API `0.160.5+26.3` (`gradle.properties`) |
| License | CC BY-NC-SA 4.0 (spec §2). Read as a research reference; **no Jade code, text or assets are copied** |
| Files read | `addon/vanilla/*` (40 providers), `addon/universal/*` (4), `addon/harvest/HarvestToolProvider`, `addon/core/*` (4), `util/ClientProxy`, `util/PlayerNameLookup`, `impl/*Accessor*`, `network/*` (names only) |

Jade's model (Verified): each provider has a **client** part that draws
lines, and optionally a `StreamServerDataProvider` part that runs on the
server, answering `RequestBlockPacket` / `RequestEntityPacket` with extra
data (`ReceiveDataPacket`). The server part only exists where Jade is
installed on the server: **always in singleplayer** (integrated server),
and only on remote servers that run Jade (or a compatible plugin, §9).

49 providers investigated: 40 vanilla, 4 universal, 1 harvest, 4 core.
22 of them have a server part.

## 2. Unified Target Info today

Read from source (`mods/qol/src/main/java/unified/qol/feature/targetinfo/`)
and tests (`DetailsTest`, `TargetInfoFeatureTest`, `ToolAdviceTest`,
`TargetInfoGameTest`), not from documentation. 17 information providers:

| # | Provider | Source | Data |
| --- | --- | --- | --- |
| U1 | Name and icon | `TargetResolver.block` / `entity` | `Block.getName`, pick item; entity name, item-entity stack name |
| U2 | Mod name | `ModNames.displayName` | registry namespace, Fabric metadata |
| U3 | Harvest tool, tier, ✔/✘ mark, "Requires" line | `ToolAdvice`, probe cache (256 states) | `isCorrectToolForDrops`, `getDestroySpeed` |
| U4 | Breaking progress | renderer + read-only accessor | `MultiPlayerGameMode` (client prediction) |
| U5 | Honey level | `BlockDetails.honey` | `HONEY_LEVEL` |
| U6 | Redstone wire power | `BlockDetails.wire` | `POWER` |
| U7 | Lever | `BlockDetails.lever` | `POWERED` |
| U8 | Button | `BlockDetails.button` | `POWERED` |
| U9 | Redstone lamp | `BlockDetails.lamp` | `LIT` |
| U10 | Repeater delay, powered, locked | `BlockDetails.repeater` | `DELAY`, `POWERED`, `LOCKED` |
| U11 | Comparator mode, powered | `BlockDetails.comparator` | `MODE`, `POWERED` |
| U12 | Crop growth (`CropBlock`, nether wart, cocoa, sweet berries) | `BlockDetails.growth` | `AGE` |
| U13 | Placed Shulker Box, last-seen contents | `ShulkerSnapshots` | menus the player opened (spec §17) |
| U14 | Entity health (hearts ≤ 20, numbers above) | `EntityDetails.health` | synced health, max health |
| U15 | Owner of `OwnableEntity` | `EntityDetails.owner` | synced owner reference → loaded entity → tab list; else "Owner: unknown player" |
| U16 | Item entity count | `TargetResolver.entity` | stack count |
| U17 | Players: name only | privacy rule Q-TI7 | — |

The game test covers wolf owner named (owner online), unknown UUID → "unknown
player", untamed → no line, `show_owner` off. It never covers horses,
offline owners or multiplayer.

## 3. Data classes

| Class | Meaning |
| --- | --- |
| **C1** Client available | A vanilla client receives it (block state, synced entity data, synced attributes, block-entity update tag) |
| **C2** Client derivable | Reliably computed from C1 data and client state |
| **C3** Client approximate | An estimate that can be wrong; must be labeled as such |
| **C4** Server required | Not sent to vanilla clients; needs a server component |
| **C5** Uncertain | Not enough evidence |

**Singleplayer vs multiplayer.** In singleplayer the integrated server is in
the same process, which is why Jade's server parts always work there. Unified
treats singleplayer exactly like a remote server: C4 stays C4, and Unified
never reads the integrated server's objects to fill in data.

## 4. Comparison matrix

Unified status: **OK** (implemented and correct), **Incomplete**,
**Incorrect**, **Missing**, **N/A**, **Unverified**. Jade support is
**Yes** only where its 26.3 code confirms it; "(srv)" = Jade's server part
supplies the data.

### 4.1 General block information

| Feature | Jade support | Unified status | Data source | Client-only | Priority | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| Block name, icon | Yes | OK | block state, pick item | C1 | — | Keep |
| Mod name | Yes | OK | namespace, loader metadata | C1 | — | Keep |
| Registry id | Yes (core name, advanced tooltips) | Missing | registry key | C1 | P3 | Optional, behind a setting |
| Harvest tool and tier | Yes | OK (with "Requires") | tool component, tags | C1 | — | Keep |
| Breaking progress | Yes | OK (client prediction) | `MultiPlayerGameMode` | C1 | — | Keep |
| Generic block-state list | Yes (opt-in) | Missing | block state | C1 | P3 | Keep curated providers |
| Fluid under crosshair | Yes (`BlockDisplayProvider`) | Missing | fluid ray cast | C1 | P3 | Future (spec Q-TI11) |
| Block face, distance | Yes (core, off by default) | Missing | hit result | C1 | P3 | Not needed |
| Falling block entity | Yes | Missing (shows entity name) | entity block state | C1 | P3 | Low value |

### 4.2 Containers and storage

| Feature | Jade support | Unified status | Data source | Client-only | Priority | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| Container contents (chest, barrel, hopper, dispenser…) | Yes (srv, `ItemStorageProvider`) | N/A (non-goal) | server inventory | **C4** | P3 | Never assume; optional server module only |
| Shulker Box contents | Yes (srv) | OK as "last seen" (U13) | menus opened this session | C3 (labeled) | — | Keep |
| Ender Chest | Yes (srv, own inventory) | N/A | server | C4 | P3 | No |
| Chiseled bookshelf books | Yes (srv, `ShelfProvider`) | Missing | `SLOT_OCCUPIED_PROPERTIES` give occupied slots (C1); book names C4 | C1 count, C4 names | P2 | Occupied count only |
| Hopper locked | Yes (srv, reads `ENABLED`) | Missing | `HopperBlock.ENABLED` | **C1** | P1 | "Locked" when disabled |
| Lectern book | Yes (srv) | Missing | `HAS_BOOK` C1; title C4 (no update packet) | C1/C4 | P2 | "Has book" only |
| Jukebox record | Yes (srv) | Missing | `HAS_RECORD` C1; record C4 (no update packet) | C1/C4 | P2 | "Has record" only |
| Campfire items | Yes (client) | Missing | update tag items | C1 (times Unverified) | P3 | Items only |

### 4.3 Machines and workstations

| Feature | Jade support | Unified status | Data source | Client-only | Priority | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| Furnace, blast furnace, smoker items and progress | Yes (srv) | N/A | no update packet | C4 | P3 | Optional server module |
| Fuel / burn time | Yes (srv) | N/A | server | C4 | P3 | Same |
| Brewing stand fuel and time | Yes (srv) | N/A | server | C4 | P3 | Same |
| Composter level | No dedicated provider | Missing | `ComposterBlock.LEVEL` | C1 | P1 | "Level n/8", "Ready" at 8 |
| Cauldron level | No | Missing | `LayeredCauldronBlock.LEVEL` | C1 | P2 | "Level n/3" |
| Beehive honey | Yes | OK | `HONEY_LEVEL` | C1 | — | Keep |
| Bee count | Yes (srv) | N/A (spec row 13) | no update packet | C4 | P3 | Never show 0 as fact |
| Enchanting power (bookshelf, table total) | Yes (client) | Missing | blocks around the table | C2 | P2 | Table: bookshelf power |
| Crop growth | Yes | Incomplete (no stems, pitcher, cave vines…) | `AGE` properties | C1 | P3 | Extend list |
| Command block | Yes (srv, operators) | N/A | server | C4 | — | No |

### 4.4 Redstone

| Feature | Jade support | Unified status | Data source | Client-only | Priority | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| Lever, repeater, comparator mode | Yes | OK | block state | C1 | — | Keep |
| Button, lamp | No | OK (Unified extra) | block state | C1 | — | Keep |
| Redstone wire power | Yes | OK | `POWER` | C1 | — | Keep |
| Comparator output strength | Yes (srv) | N/A (documented) | block entity, not synced | C4 | P3 | No |
| Calibrated sculk sensor input | Yes (srv) | N/A | server signal | C4 | P3 | No |
| Daylight detector, target, pressure plates `POWER` | No | Missing | `POWER` properties | C1 | P2 | Same "own state" rule as wire |
| Note block pitch and instrument | Yes | Missing | `NOTE`, `INSTRUMENT` | C1 | P1 | "Note 12 (F♯), Harp" |
| TNT unstable | Yes | Missing | `TntBlock.UNSTABLE` | C1 | P2 | Warning line |
| Observer, other states | No | Missing | `POWERED` | C1 | P3 | Low value |

### 4.5 Spawners and Trial Chambers

| Feature | Jade support | Unified status | Data source | Client-only | Priority | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| Spawner mob type | Yes (client display entity) | Missing | `SpawnerBlockEntity` update packet | C1 | P1 | "Spawner: Zombie" |
| Minecart spawner mob | Yes | Missing | entity spawner data | C1 (Inferred) | P3 | With the block provider |
| Trial spawner mob type | Yes (client) | Missing | update tag `spawn_data` | C1 | P1 | As spawner |
| Trial spawner state | **No** | Missing | `TrialSpawnerBlock.STATE` (6 states) | **C1** | **P1** | "Waiting for players", "Active", "Cooling down"… |
| Ominous trial spawner | **No** (only the name) | Missing | `TrialSpawnerBlock.OMINOUS` | C1 | P1 | "Ominous" |
| Trial spawner remaining cooldown | Yes (**srv only**) | **With companion (SC2)** | `cooldownEndsAt`, server-only | **C4**; exact via the optional Unified Server companion | P2 | Like Jade, only with a server part; client never estimates (§7) |
| Remaining mobs or waves | No | Missing | `currentMobs`, `totalMobsSpawned` server-only | C4 | P3 | No |
| Vault state, Ominous vault | **No** | Missing | `VaultBlock.STATE`, `OMINOUS` | C1 | P1 | "Active", "Ominous" |
| Vault: can I still unlock it? | **No** | Missing | `VaultSharedData.connectedPlayers` (synced, players in range **not yet rewarded**) | **C2** (in range) | **P1** | §7.3 |
| Vault reward preview | No | Missing | `VaultSharedData.displayItem` | C1 | P3 | Optional |

### 4.6 Entities

| Feature | Jade support | Unified status | Data source | Client-only | Priority | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| Name, type | Yes | OK | entity | C1 | — | Keep |
| Health, max health | Yes | OK | synced data | C1 | — | Keep |
| Absorption | Yes (srv) | Missing | not synced for mobs | C4 | P3 | No |
| Armor value | Yes (client) | Missing | `armor` attribute (syncable) | C1 | P1 | "Armor 8" |
| Status effects (other entities) | Yes (srv) | N/A | only particles synced | C4 | P3 | No |
| Owner of wolf, cat, parrot, Nautilus (`TamableAnimal`) | Yes (srv in singleplayer; client name lookup otherwise) | **Incomplete**: offline owner → "unknown player" | `DATA_OWNERUUID_ID` (UUID synced) | C1 UUID, C2 name if online or loaded | **P0** | §8 |
| Owner of horse, donkey, mule, llama, camel (`AbstractHorse`) | Yes (**srv only**) | **Incorrect by omission**: no line, reads as untamed | owner field **not synced**; tame flag synced | C1 "tamed", C4 owner | **P0** | "Tamed" line, owner not available (§8) |
| Pet armor (wolf armor, horse armor, harness) | Yes (srv) | Missing | equipment sync (Inferred) | C1 item; durability Inferred | P2 | Item name |
| Baby / adult | Yes | Missing | `AgeableMob.DATA_BABY_ID` | C1 | P2 | "Baby" |
| Growth time, breeding cooldown, "in love" | Yes (srv) | N/A | `age`, `inLove` server-only | C4 | P3 | No timers |
| Villager profession, level | Yes (client) | Missing | `DATA_VILLAGER_DATA` | C1 | P1 | "Armorer, Journeyman" |
| Villager restock | Yes (srv) | N/A | `lastRestockGameTime` server-only | C4 | P3 | No |
| Zombie villager converting, profession | Yes (time srv) | Missing | `DATA_CONVERTING_ID`, villager data | C1 flag; time C4 | P2 | "Converting" without time |
| Horse speed, jump, health; llama strength | Yes (client) | Missing | syncable attributes; `Llama.DATA_STRENGTH_ID` | C1 | P1 | Stats lines |
| Wolf anger | No | Missing | `Wolf.DATA_ANGER_END_TIME` | C2 (Inferred) | P3 | "Angry" |
| Item frame item, armor stand equipment, painting variant | Yes (client) | Missing | synced entity data | C1 | P2 | Item name; variant name |
| Item tooltip for item entities | Yes | Incomplete (count only) | item stack | C1 | P3 | Optional |
| Chicken egg, armadillo scute, sniffer timers | Yes (srv) | N/A | server | C4 | P3 | No |
| Player head owner | Yes | Missing | `SkullBlockEntity` update packet | C1 | P3 | Name only |
| Waxed sign, copper golem weathering | Yes (srv / client) | Missing | sign update packet; entity data | C1 (Inferred) | P3 | Low value |
| Players | (name, health) | OK by policy (name only) | — | — | — | Keep (Q-TI7) |

## 5. Missing information

Grouped by verified impact on play, most valuable first:

1. **Trial Chambers** (the PO's case): trial spawner state, Ominous flag, mob
   type; vault state, Ominous flag and the player's own "can still unlock"
   status. All C1/C2, none shown today, and Jade shows none of them except
   the mob type and (with its server part) the cooldown.
2. **Owners**: tamed-but-owner-unknown for horses, llamas and camels; offline
   owners of wolves and cats.
3. **Entity stats**: armor, villager profession and level, horse stats,
   baby flag.
4. **Block states**: spawner mob, note block, composter, hopper locked,
   cauldron, TNT unstable, has book or record, own-power of daylight
   detectors and plates.
5. **Server-only values** (furnaces, containers, bees, timers, effects):
   not available client-only; documented, not shown.

## 6. Incorrect or misleading information

| ID | Finding | Evidence | Severity |
| --- | --- | --- | --- |
| I-1 | **Tamed horses, donkeys, mules, llamas and camels show no owner line at all**, the same as an untamed animal. `AbstractHorse` implements `OwnableEntity`, but its `owner` is a plain field, never synced; `getOwnerReference()` is null on the client. Only the tame flag (`DATA_ID_FLAGS`) is synced | Verified (`javap`) | P0 (misleading by omission) |
| I-2 | **Spec claims are wrong:** target-info-v1 §4 says the owner reference is synced, §7.2 says "for `TamableAnimal`, and other `OwnableEntity` types". True only for `TamableAnimal` (wolf, cat, parrot, Nautilus); false for `AbstractHorse` and `Vex` | Verified | P0 (documentation) |
| I-3 | An **offline** owner of a wolf or cat shows "Owner: unknown player" where Jade shows the name. Not false, but a regression compared with Jade from the player's view | Verified (code paths, §8) | P0 per brief (regression vs Jade) |
| I-4 | The PO's exact observation is not reproduced: the game test shows the owner name for a wolf whose owner is online | Unverified | Needs Q-TI16 |

No other provider was found to show a false value. Values Unified documents
as client predictions (breaking progress) or "last seen" (Shulker Box) are
labeled correctly.

## 7. Trial Spawner and Vault deep dive

### 7.1 What exists in 26.3 (Verified)

- Block state: `TrialSpawnerBlock.STATE` ∈ `INACTIVE`,
  `WAITING_FOR_PLAYERS`, `ACTIVE`, `WAITING_FOR_REWARD_EJECTION`,
  `EJECTING_REWARD`, `COOLDOWN`; `TrialSpawnerBlock.OMINOUS`.
- `TrialSpawnerStateData` (server): `cooldownEndsAt`, `nextMobSpawnsAt`,
  `totalMobsSpawned`, `currentMobs`, `detectedPlayers`, `nextSpawnData`.
- `TrialSpawnerStateData.getUpdateTag(state)` sends only
  `next_mob_spawns_at` (**only when `ACTIVE`**) and `spawn_data`.
  **`cooldownEndsAt` is never sent to clients.**
- `cooldownEndsAt` is set in `TrialSpawnerState.tickAndGetNext` to the game
  time plus `TrialSpawner.getTargetCooldownLength()`
  (`DEFAULT_TARGET_COOLDOWN_LENGTH` = 36000 ticks, 30 min), and again in
  `resetAfterBecomingOminous`. The length is per spawner (block-entity
  data, not in the update tag); the `TRIAL_SPAWNER_CONFIG` registry is a
  worldgen registry, not in the synchronized list (Verified by its position
  in `RegistryDataLoader`; Inferred meaning).

### 7.2 Answers

| # | Question | Answer |
| --- | --- | --- |
| 1 | What does Jade read? | `MobSpawnerCooldownProvider`: server side, `spawnerData.cooldownEndsAt − level.getGameTime()` when the state is `COOLDOWN` and `canSpawnInLevel` |
| 2 | Exact remaining cooldown on the client? | **No.** Not in the update tag or block state |
| 3 | Server component needed? | **Yes**: Jade's server part (always present in singleplayer) |
| 4 | Can the client reconstruct it? | Only approximately: if the client sees the block state change into the cooldown phase, end ≈ that game time + 36000. Wrong when the spawner has a custom length or was already cooling when first seen |
| 5 | Disconnect / reconnect | Any observation is lost (no persistence allowed); state is known again from the block state, time is not |
| 6 | Chunk unload / reload | Same: the observation is lost unless kept in a session cache keyed by dimension and position; a reload shows the state only |
| 7 | Not cooling down | Jade does not request data and shows nothing |
| 8 | Normal vs Ominous | Jade shows neither the state nor the Ominous flag; only the name and mob (`MobSpawnerProvider`) and, with its server part, the cooldown |
| 9 | Paper without Jade's server part | Jade requests, nobody answers, **no cooldown line** (Inferred from `decodeFromData(...).orElse(-1)` and the `cooldown >= 0` check). So the PO's cooldown observation was in singleplayer or on a server with Jade's protocol |
| 10 | Unified client-only | State and Ominous: exact (C1). Remaining time: not available (C4). An observed estimate (C3) is possible but must be labeled |

**Recommendation [Proposed]:** show the **state** ("Cooling down") and
"Ominous" exactly. For time, default to **no time** ("time unknown"); an
optional "≈ 24 min (estimated, seen starting)" only when this client saw the
transition in the current session and the spawner was in view since,
labeled as an estimate (Q-TI14). Never show a precise countdown.

### 7.3 Vault (beyond Jade)

- `VaultBlock.STATE` ∈ `INACTIVE`, `ACTIVE`, `UNLOCKING`, `EJECTING`, and
  `OMINOUS` (C1).
- `VaultBlockEntity` sends `shared_data` in its update tag: `displayItem`,
  `connectedPlayers`, `connectedParticlesRange` (Verified).
- `VaultSharedData.updateConnectedPlayersWithinRange` keeps the players the
  vault detects **minus** `VaultServerData.getRewardedPlayers()` (Verified:
  the filter returns false when the player is in the rewarded set).
- So, while the vault is `ACTIVE` and the local player is within its range:
  UUID in `connectedPlayers` → **can still unlock**; not in it → **already
  unlocked by you** (C2). Outside the range nothing is known.
- This is the **player-specific reward eligibility**, distinct from the
  trial spawner's **global cooldown**; the two are never mixed.
- Jade has no vault provider. Edge cases (creative and spectator players,
  detection timing) are Unverified and need a game test.

## 8. Tamed animal owner deep dive

### 8.1 What the client receives (Verified)

| Entities | Owner data on the client |
| --- | --- |
| `TamableAnimal`: wolf, cat, parrot, Nautilus (`AbstractNautilus`) | `DATA_OWNERUUID_ID`: `Optional<EntityReference<LivingEntity>>`, synced → **UUID available** |
| `AbstractHorse`: horse, donkey, mule, llama, trader llama, camel, skeleton and zombie horses | `owner` field, **not synced** → no UUID; tame flag synced (`DATA_ID_FLAGS`) |
| `Vex` (`OwnableEntity` via `getOwner`) | `owner` field, not synced |

No owner **name** is ever sent. `EntityReference.getEntity(level, class)`
resolves through `Level.getEntityInAnyDimension` / `getPlayerInAnyDimension`,
which on the client only finds entities loaded in the current level.

### 8.2 How Jade resolves a name (Verified, `AnimalOwnerProvider`, `ClientProxy`, `PlayerNameLookup`)

1. **Server part** (singleplayer, or a server with Jade): the owner entity's
   name if loaded on the server, else `PlayerNameLookup.get(uuid, server
   services)`: the server's name cache, then an asynchronous **Mojang
   profile fetch** (`profileResolver().fetchById`).
2. **Client fallback:** `ClientProxy.lookupPlayerName(uuid)` uses
   `Minecraft.services()`: the client's name-to-id cache, then the same
   asynchronous **profile fetch from the client to Mojang**; then a loaded
   player. Not found → `"???"` cached.
3. It never asks the server for horses unless its server part exists:
   without it, horses get no owner line in Jade either.

### 8.3 Answers

| # | Question | Answer |
| --- | --- | --- |
| 1 | Owner data sent to vanilla clients | UUID for `TamableAnimal` only; nothing for `AbstractHorse` |
| 2 | UUID available? | Wolves, cats, parrots, Nautiluses: yes. Horse family: no |
| 3 | Name available? | No; only via a loaded entity, the tab list, a local cache, or a web lookup |
| 4 | How Jade resolves it | Server data, else client name cache, else Mojang profile fetch from the client |
| 5 | Owner offline | Jade: yes, through the profile fetch or cache (online-mode UUIDs). Unified: "unknown player" |
| 6 | Server provider? | Yes (`StreamServerDataProvider`), used whenever the client lookup fails or returns `???` |
| 7 | Unified local resolution | Loaded entity, then tab list (`getPlayerInfo`). Both correct and offline-safe |
| 8 | Profile unavailable | Unified: "unknown player". Jade: no line, or `???` |
| 9 | Safe client-only fallback | Yes: "Tamed (owner offline or unknown)" without a name; never a UUID, never a guess |
| 10 | Why Jade showed the owner | Most likely one of: (a) singleplayer, where Jade's server part answers, including horses; (b) an offline wolf or cat owner, resolved by Jade's Mojang profile fetch, which Unified's approved non-goal forbids (spec §1.2: "Network requests of any kind (profile lookups…)"); (c) a horse, for which Unified shows nothing. Which one applied is Q-TI16 |

**Recommendation [Proposed]:**

- `TamableAnimal` with a resolved name: unchanged.
- `TamableAnimal`, name not resolvable: "Owner: offline or unknown player"
  (wording change only).
- `AbstractHorse` tamed: a "Tamed" line, plus "owner not sent by the server"
  only in the detailed form; never a name.
- Optional, off by default, only if the PO revises the non-goal (Q-TI12): a
  name from the **local** name cache (`Minecraft.services().nameToIdCache()`,
  no network). A Mojang web lookup stays excluded unless the PO explicitly
  approves it.

## 9. Jade networking and Paper

- Jade's packets (`ClientHandshakePacket`, `ServerHandshakePacket`,
  `RequestBlockPacket`, `RequestEntityPacket`, `ReceiveDataPacket`,
  `ShowOverlayPacket`) exist only between a Jade client and a Jade server.
  Unified does not implement or copy this protocol.
- Third-party Paper plugins that speak Jade's protocol are reported by the
  community; none was verified, and nothing was installed on or changed on
  the PO's Paper server (Unverified).
- So the PO's observations depend on server-side support (cooldown, horse
  owner) or on Jade's client web lookup (offline owners).
- **Future option, separate (BL-TI7):** an optional Unified server
  component could answer the same questions (cooldown, horse owner,
  container contents, furnace progress). It would never be required, and
  Target Info would work fully without it.

## 10. Presentation

| Element | Jade pattern (observed in code) | Recommendation for Unified [Proposed] |
| --- | --- | --- |
| Timers | `seconds(ticks, tickRate)` | Exact timers only from C1/C2 data; estimates prefixed "≈" and suffixed "(estimated)"; unknown said in words |
| Progress | Progress arrow between items (furnace) | Unified's own bar (existing mining bar style) for C1 progress only |
| States | Colored success / danger / info text | Keep Unified's plain lines; state words, not colors only |
| Owner | "Owner: name" | Keep; distinct texts for "unknown" and "not sent by the server" |
| Spawner | Replaces the title: "Spawner (Zombie)" | A second line "Spawns: Zombie", title unchanged |
| Icons | Small item icons (blaze powder, clock) | Avoid icon-only information; text first |
| Warnings | Danger color (TNT unstable) | One short line; color through Theme Engine tokens later |

Theme Engine integration (BL-TH1) styles the overlay later; out of scope.

## 11. Performance

- Providers run once per frame for one target. Rules [Proposed]:
  block-state and entity-data reads only; no allocation when the target and
  its values did not change (cache the last lines per target and state);
  no new ray casts.
- Vault eligibility: one `Set.contains` on a synced set.
- Trial spawner estimate (if approved): one map entry per observed spawner,
  in memory, bounded (for example 64), cleared on disconnect; no disk.
- Owner names: tab-list and cache lookups are hash lookups; no network
  unless Q-TI12 approves it, then asynchronous, cached and rate-limited.

## 12. Implementation batches

Order chosen from the audit's impact (§5, §6), not from the brief's example
order.

| Batch | Scope | Data | Risk | Tests | Acceptance | Client-only limits |
| --- | --- | --- | --- | --- | --- | --- |
| TP1 (BL-TI1) Owner correctness **[Implemented 2026-12-02]** | Fix spec claims (I-2); horse-family "Tamed" line; clearer unknown-owner wording | Tame flag, owner UUID, tab list | Low | Unit: owner states; game test: tamed horse, offline owner | TP-AC-1, 2, 3 | No horse owner name; no offline names without Q-TI12 |
| TP2 (BL-TI2) Trial Chambers **[Implemented 2026-12-02]** | Trial spawner state, Ominous, mob; vault state, Ominous, "can unlock" / "already unlocked" | Block states, update tags, `connectedPlayers` | Medium (state wording, range rule) | Game test with a placed spawner and vault in each state | TP-AC-4, 5, 6 | No exact cooldown |
| TP3 (BL-TI3) Block states **[Implemented 2026-12-03]** (core six; the rest are §21.6 candidates) | Spawner mob, note block, composter, hopper locked, cauldron, TNT unstable, has book or record, own power of detectors and plates, more crops | Block states, spawner update packet | Low | Unit per provider; one game-test scene | TP-AC-7 | Book and record names not shown |
| TP4 (BL-TI4) Entity info | Armor, villager profession and level, horse stats, baby, zombie converting, pet armor, item frame item | Synced data, attributes | Low–medium (horse stat formulas) | Unit; game test per entity | TP-AC-7 | No timers |
| TP5 (BL-TI2, optional) Cooldown estimate | Only after Q-TI14 | Observed transitions | Medium (misleading risk) | Unit: estimate lifecycle | TP-AC-5 | Estimate only |
| Later (BL-TI5, BL-TI7) | Server-only values, optional server companion ([SC0 discovery](unified-server-companion.md)) | — | — | — | — | Never required |

## 13. Acceptance criteria

[Proposed] for the batches:

- TP-AC-1 No owner name is shown unless it was resolved locally (loaded
  entity, tab list, or an approved cache); a UUID is never shown as a name;
  no unrelated player is ever named.
- TP-AC-2 A tamed horse-family animal never looks untamed.
- TP-AC-3 Unknown-owner wording distinguishes "offline or unknown" from "not
  sent by the server".
- TP-AC-4 Trial spawner and vault states and the Ominous flag match the block
  state in every state.
- TP-AC-5 No remaining cooldown is shown as exact; any estimate is labeled
  and absent after reconnect or unseen transitions.
- TP-AC-6 Vault eligibility shown only when derivable (vault `ACTIVE`, player
  in range); never inferred outside it; never mixed with spawner cooldown.
- TP-AC-7 Every new line comes from C1/C2 data listed in §4; nothing from the
  integrated server; nothing assumed about private inventories.
- TP-AC-8 No allocation per frame for an unchanged target; no new ray
  casts; no network requests (unless Q-TI12).
- TP-AC-9 Existing behavior (U1 to U17) unchanged; existing tests green.
- TP-AC-10 No world, save, inventory or server-authority change.

## 14. Test strategy

- **Unit (pure):** each provider's value-to-line mapping; owner resolution
  states; vault eligibility decision table; estimate lifecycle (if any).
- **Game test** (`TargetInfoGameTest`, focused runs only): place trial
  spawners and vaults and force states with commands; tame a horse and a
  wolf; owner online, offline (fake UUID), absent; compare screenshots.
  The test asserts that no C4 value appears.
- **Manual QA** (TI-01 to TI-05 in the
  [QA backlog](../qa/pending-manual-tests.md)): the PO's Paper server
  without Jade's server part, singleplayer with Jade side by side.

## 15. Open questions

Recorded in [target-info-v1 §15](../qol/specifications/target-info-v1.md#15-decisions-the-resolution-of-each-is-recorded-in-0):
Q-TI12 to Q-TI17.

## Sources

- Jade `26.3-fabric` at `7c57c36`: `src/main/java/snownee/jade/addon/vanilla/AnimalOwnerProvider.java`,
  `MobSpawnerCooldownProvider.java`, `MobSpawnerProvider.java`,
  `HorseStatsProvider.java`, `VillagerProfessionProvider.java`,
  `RedstoneProvider.java`, `FurnaceProvider.java`, `BrewingStandProvider.java`,
  `BeehiveProvider.java`, `StatusEffectsProvider.java`, `MobBreedingProvider.java`,
  `MobGrowthProvider.java`, `VillagerRestockProvider.java` and the rest of
  `addon/`; `util/ClientProxy.java`, `util/PlayerNameLookup.java`;
  `network/` (file names).
- Minecraft 26.3 merged client jar (`javap`): `TamableAnimal`,
  `AbstractHorse`, `Vex`, `EntityReference`, `TrialSpawner`,
  `TrialSpawnerState`, `TrialSpawnerStateData`, `TrialSpawnerBlock`,
  `VaultBlock`, `VaultBlockEntity`, `VaultSharedData`, `VaultState`,
  `Attributes`, `Villager`, `ZombieVillager`, `Llama`, `AgeableMob`,
  `Wolf`, block classes in §4, `RegistryDataLoader`, `Services`,
  `Minecraft`.
- Unified: `mods/qol/src/main/java/unified/qol/feature/targetinfo/`,
  `mods/qol/src/test/java/unified/qol/feature/targetinfo/`,
  `mods/qol/src/devFixtures/java/unified/qol/dev/TargetInfoGameTest.java`.
