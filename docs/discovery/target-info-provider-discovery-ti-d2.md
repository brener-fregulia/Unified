# Discovery: Target Info providers and animal ownership (TI-D2)

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Written 2026-12-11 under the PO's brief "SC8.1 + TI-D2", stage 2.
**Discovery and documentation only:** no provider, capability, codec or
Target Info behaviour was implemented or changed. Everything proposed here
is **[Proposed]** until the PO decides (§10). Protocol V1 stays unchanged
until REL1 ([administration spec](../specifications/unified-server-administration-v1.md)).

Builds on: the [Jade parity audit](target-info-jade-parity-audit.md)
(TP1–TP5, 2026-12-02), the [server companion discovery](unified-server-companion.md)
§14 (SC0 provider matrix), [protocol V1](../specifications/unified-server-protocol-v1.md),
[target-info-v1](../qol/specifications/target-info-v1.md) §19–§23, and the
SC8.1 query-discipline record
([architecture §14.7](../architecture/unified-server-companion.md#147-sc81-bug-sc8-01-paper-never-answered-2026-12-11)).

Evidence labels:

- **Verified:** read in bytecode (`javap -p -c`) of the Minecraft 26.3
  merged deobfuscated jar, of Paper 26.3 build 273 (server jar and
  `paper-api-26.3.build.273-stable`), or in upstream source at the commit
  named; or in Unified's source.
- **Inferred:** follows from verified facts; not run.
- **Estimated:** byte sizes by layout arithmetic over protocol V1's
  primitive encodings (§1 of the protocol); not encoded by a codec.
- **Unverified:** needs a game session, a real server or a decision.

## Contents

1. [Summary](#1-summary)
2. [Animal ownership](#2-animal-ownership)
3. [What vanilla already sends](#3-what-vanilla-already-sends)
4. [Provider matrix](#4-provider-matrix)
5. [Proposed capability schemas](#5-proposed-capability-schemas)
6. [Network efficiency](#6-network-efficiency)
7. [Security and privacy](#7-security-and-privacy)
8. [Platform findings](#8-platform-findings)
9. [Implementation batches](#9-implementation-batches)
10. [Product Owner decisions](#10-product-owner-decisions)
11. [Sources](#11-sources)

## 1. Summary

- **Ownership.** For wolves, cats, parrots and nautiluses vanilla sends the
  owner UUID; for the horse family it sends only the tame flag. No owner
  name is ever sent. Jade names offline owners with a **Mojang profile
  fetch** (client and server), and WTHIT always uses a direct HTTP request
  to Mojang's session server. Unified keeps its no-web-lookup rule. With a
  companion, a server can name an owner from its **own local user cache**
  without any network call, and this works on online-mode and offline-mode
  servers for every player who has joined (§2).
- **Consolidate** the two reserved owner capabilities into one
  entity-targeted capability, `unified:entity_owner` (§2.6). A name is only
  ever answered for an entity the player is looking at, never for a UUID
  the client chooses.
- **Many candidates need no server.** Villager profession and level,
  armor, baby state, horse speed and jump, llama strength, zombie-villager
  "converting", lectern "has book" and jukebox "has record" are all synced
  to vanilla clients (§3). They belong to client-only batch TP4, not to the
  companion.
- **Server-only values** (furnace, blast furnace and smoker progress and
  fuel, brewing progress and fuel, beehive occupants, comparator output,
  growth and breeding timers, zombie-villager conversion time, egg and
  scute timers, villager restocks, trial spawner waves, effects on mobs)
  fit three proposed capabilities of at most 81 data bytes each
  (Estimated), plus an optional mob-effects list (≤ 406). All are served
  on request, only while targeted, and countdowns use `TimedSnapshot`
  instead of polling (§5, §6).
- **Recommended order:** client-only entity info (TP4), then
  `entity_owner`, then block timers, then entity timers. Release placement
  is a PO decision (§10).

## 2. Animal ownership

### 2.1 Vanilla data (Verified, Minecraft 26.3)

| Entities | Class | Owner on the client |
| --- | --- | --- |
| Wolf, cat, parrot, nautilus (`AbstractNautilus extends TamableAnimal`) | `TamableAnimal` | `DATA_OWNERUUID_ID`, an `EntityDataAccessor<Optional<EntityReference<LivingEntity>>>`: **UUID synced** |
| Horse, donkey, mule, llama, trader llama, skeleton and zombie horses (camels need no taming, TP1) | `AbstractHorse implements OwnableEntity` | `private EntityReference<LivingEntity> owner`, a plain field: **not synced**; the tame bit in `DATA_ID_FLAGS` is synced |

No owner **name** is sent for either group. On the client,
`OwnableEntity.getOwner()` resolves only entities loaded in the client's
level.

### 2.2 Jade (Verified upstream, `Snownee/Jade` branch `26.3-fabric`)

Files: `addon/vanilla/AnimalOwnerProvider.java`, `util/ClientProxy.java`,
`util/PlayerNameLookup.java`, `network/ClientHandshakePacket.java`,
`network/ServerHandshakePacket.java`, `addon/vanilla/VanillaPlugin.java`.
Read as a research reference; nothing copied.

- **Client.** Jade reads the UUID from `getOwnerReference()`. It prefers a
  name the server sent; otherwise it calls `PlayerNameLookup.get(uuid,
  Minecraft.services())`. That checks an in-memory map, then the client's
  `nameToIdCache()`, then starts an **asynchronous
  `profileResolver().fetchById(uuid)`** (a Mojang profile request) on a
  background executor. Duplicate fetches are suppressed. A failure is
  remembered as `"???"`, with no expiry visible. A loaded player's name is
  used directly. The line is hidden until a name exists.
- **Server part** (only where Jade runs on the server, which includes
  singleplayer's integrated server): for any `OwnableEntity`, Jade uses the
  owner entity's name if it is loaded in that level. Otherwise it uses the
  same `PlayerNameLookup` chain with the server's services: user cache,
  then a Mojang profile fetch. It sends a **name `Component`**, never the
  UUID.
- **Requests.** Jade asks the server when the client lacks the UUID (the
  horse family) or the name is unresolved or `"???"`.
- The parity audit's §8.2 reading (2026-12-02, commit `7c57c36`) agrees.

### 2.3 WTHIT (Verified upstream, `badasintended/wthit` commit `bc005d46cc774b0dc2cbbb9525c25a513cc7ee6d`)

Files: `plugin/vanilla/provider/PetOwnerProvider.java`,
`provider/data/PetOwnerDataProvider.java`, `provider/HorseProvider.java`,
`config/Options.java`, `VanillaClientPlugin.java`, `VanillaCommonPlugin.java`.

- **Server part:** sends the owner **UUID** for any `OwnableEntity` (so the
  horse family too), and only when the server's `pet.owner` option is on.
  It makes no name lookup.
- **Client:** takes the server's UUID, else `getOwner()`. It then names the
  owner with a direct **asynchronous HTTP GET to
  `sessionserver.mojang.com/session/minecraft/profile/<uuid>`**, cached for
  the session in a never-evicted map. It shows a "loading" line while
  waiting, and `"???"` on failure (hidden with `pet.hide_unknown_owner`).
- **Defaults:** `pet.owner` **off**; `pet.hide_unknown_owner` off.
  `HorseProvider` shows jump height and speed only (both on by default).

### 2.4 Behaviour by case

Unified today is TP1 (target-info-v1 §19): loaded entity, then the player
list, then session memory, then Minecraft's local client name cache; never
the network. "Proposed" means Unified with `unified:entity_owner` (§2.6)
on a server that grants it.

| Case | Unified today | Unified, proposed | Jade | WTHIT |
| --- | --- | --- | --- | --- |
| Wolf/cat/parrot/nautilus, owner online and nearby | Name (loaded entity or player list) | Same; **no query** | Name | Name (Mojang HTTP) |
| …, owner online elsewhere (other dimension, far away) | Name (player list) | Same; no query | Name | Name (Mojang HTTP) |
| …, owner offline, seen earlier this session | Name (session memory) | Same; no query | Name | Name (Mojang HTTP) |
| …, owner offline, never seen by this client | "Tamed (owner name unavailable)", unless the local client cache knows the name | **Server user-cache name**, if the owner ever joined this server (Inferred: entries kept up to 1,000 most recently used, expiring after 1 month, per `CachedUserNameToIdResolver` constants) | Name via the client cache or a Mojang fetch (online-mode UUIDs) | Mojang HTTP; `"???"` for offline-mode UUIDs |
| Owner absent from every cache | Same as above | "owner name unavailable"; **never a UUID, never a guess** | `"???"` or no line | `"???"` |
| Horse family, any owner | "Tamed" without an owner | Owner name from the server, or "owner name unavailable" | Name only with Jade's server part | Name only with WTHIT on the server and `pet.owner` on |
| Online-mode server | As above | Server cache holds real names | Works (Mojang) | Works (Mojang) |
| Offline-mode server | As above | **Works**: the server caches every joining player (`PlayerList.placeNewPlayer` adds them, Verified) | Mojang fetch fails, `"???"` | `"???"` |
| `show_owner` off | No owner line | **No line and no query** | — | — |

### 2.5 Server-side name sources (Verified, no network)

- **Fabric** (Mojang mappings): `server.services().nameToIdCache().get(uuid)`
  is `CachedUserNameToIdResolver.get(UUID)`, a `Map.get` on
  `profilesByUUID` plus an access stamp. **No network.** Players are added
  on login. Limits: `GAMEPROFILES_MRU_LIMIT = 1000` and
  `GAMEPROFILES_EXPIRATION_MONTHS = 1` (constants; how expiry applies on
  load is Inferred). `services().profileResolver().fetchById` **is** a
  Mojang request and must never be used.
- **Paper:** `Tameable.getOwnerUniqueId()` covers `AbstractHorse`, `Wolf`,
  `Cat`, `Parrot` and `AbstractNautilus` (all extend `Tameable`, Verified
  in the API). For the name, use
  `Bukkit.createProfile(uuid).completeFromCache(...)`. In
  `com.destroystokyo.paper.profile.CraftPlayerProfile.completeFromCache(boolean, boolean)`
  it reads Paper's filled-profile cache and `nameToIdCache().get(UUID)`;
  the method contains **no** `profileResolver`, `fetchBy…`, session-service
  or HTTP call (bytecode search). Parameter semantics are Inferred.
  **Avoid** `getOfflinePlayer(uuid).getName()`: for an offline player it
  falls back to `CraftOfflinePlayer.getData()`, which loads the player's
  data file (`PlayerDataStorage.load`), a disk read on the main thread.
- **Integrated server (SC8 host):** the same Fabric path in the client's
  own process, answering only its host (SC8 rules).

### 2.6 Consolidating `unified:tame_owner` and `unified:owner_name` [Proposed]

Both ids are reserved in `Capabilities` and advertised by nothing.

| Option | For | Against |
| --- | --- | --- |
| A. Keep both: `tame_owner` (UUID for a targeted horse) and `owner_name` (name for a UUID) | Mirrors the original SC0 split | `owner_name` keyed by a UUID is an **arbitrary UUID→name lookup service**, which the brief forbids. A horse needs two capabilities and grants, and possibly two round trips |
| B. Keep both, both entity-targeted | No UUID lookup | Two grants, two revisions, two operator switches for one line of text; a wolf whose name is unknown still needs only one of them |
| **C. One entity-targeted `unified:entity_owner`** (recommended) | One target, one answer, one revision, one cache entry; no UUID input at all; covers both groups | Retires two reserved ids (no wire change: nothing advertises them) |

Recommendation: **C.** The operator keeps a separate choice for names
through a policy option (`providers.entity_owner` plus
`entity_owner.names`, defaults in §10). The client keeps `show_owner` as
the only player-facing switch: off means no line and no query.

### 2.7 Client behaviour [Proposed]

1. Resolve locally first (TP1 order). Query **only** when: `show_owner` is
   on, the entity is tamed, the session granted `entity_owner`, and local
   resolution failed (wolf group), or the entity is in the horse family.
2. Answers carry the owner UUID too, so the client can say "you" for the
   local player and reuse TP1's session memory. The UUID is **never
   displayed**.
3. A name from the server joins the session memory (RAM only, bounded to
   256, cleared on join and disconnect; TP1 rules), keyed by owner UUID.
   A horse's answer is cached per entity UUID for the session, with a
   long TTL (§6).
4. `UNAVAILABLE`, `DENIED` and timeouts keep today's wording: "Tamed
   (owner name unavailable)".

## 3. What vanilla already sends

Verified in the 26.3 jar: block entities that override neither
`getUpdatePacket` nor `getUpdateTag` send nothing to clients; entity data
accessors are synced; attributes marked `setSyncable` are sent through
`ClientboundUpdateAttributesPacket`.

| Candidate | Synced to vanilla clients? | Evidence |
| --- | --- | --- |
| Beehive occupants | **No** (honey level only, block state) | `BeehiveBlockEntity`: no update packet; `stored` list server-only |
| Furnace, blast furnace, smoker progress and fuel | **No** (lit flag only) | `AbstractFurnaceBlockEntity`: no update packet; `litTimeRemaining`, `litTotalTime`, `cookingTimer`, `cookingTotalTime` |
| Brewing stand time and fuel | **No** (bottle slots in block state) | `BrewingStandBlockEntity`: no update packet; `brewTime`, `fuel` |
| Comparator output strength | **No** | `ComparatorBlockEntity.output`, no update packet |
| Lectern | `HAS_BOOK` yes; page and book **no** | no update packet |
| Jukebox | `HAS_RECORD` yes; which disc **no** (Inferred: the sound event names it while playing) | no update packet |
| Trial spawner state, Ominous, mob | **Yes** (TP2) | block state, update tag |
| Trial spawner waves (`currentMobs`, `totalMobsSpawned`) | **No** | parity audit §7 |
| Campfire items, decorated pot | Yes | update tag (`getUpdateTag`) |
| Villager profession, type, level | **Yes** | `Villager.DATA_VILLAGER_DATA` |
| Villager restock | **No** | `lastRestockGameTime`, `numberOfRestocksToday` fields |
| Horse speed, jump | **Yes** | `MOVEMENT_SPEED`, `JUMP_STRENGTH` `setSyncable` |
| Llama strength | **Yes** | `Llama.DATA_STRENGTH_ID` |
| Armor (any living entity) | **Yes** | `ARMOR`, `ARMOR_TOUGHNESS` `setSyncable` |
| Baby / adult | **Yes** | `AgeableMob.DATA_BABY_ID` |
| Growth time, breeding cooldown, in love | **No** | `AgeableMob.age`, `forcedAge`; `Animal.inLove` |
| Zombie villager converting | Flag **yes**, time **no** | `DATA_CONVERTING_ID`; `villagerConversionTime` |
| Effects on other entities | **No** (particles only) | `LivingEntity.DATA_EFFECT_PARTICLES`; `activeEffects` server-only; `ServerEntity` sends no effect packets; players get their own |
| Chicken egg timer | **No** | `Chicken.eggTime` |
| Armadillo scute timer | State **yes**, time **no** | `ARMADILLO_STATE`; `scuteTime` |
| Other containers (chest, barrel…) | **No** | server inventories; contents excluded by Q-SC7 |

## 4. Provider matrix

Data class as in the parity audit (C1 synced, C2 derivable, C4 server
only). Paper accessors are Verified in `paper-api-26.3.build.273-stable`.
Fabric and NeoForge read vanilla fields with Mojang names (NeoForge
Inferred; no NeoForge companion exists, §8). Sizes are **Estimated** data
bytes (§5); "—" means client-only, so nothing is sent.

| Provider | Usefulness | Data source | Class | Fabric | Paper | Privacy | Complexity | Capability | Data size | Refresh | Default | Priority |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Villager profession, level | High | `DATA_VILLAGER_DATA` | C1 | — | — | Public | Low | none | — | per frame | on | **P1** (TP4) |
| Armor, toughness | Medium | attributes | C1 | — | — | Public | Low | none | — | per frame | on | P1 (TP4) |
| Baby | Medium | `DATA_BABY_ID` | C1 | — | — | Public | Low | none | — | per frame | on | P2 (TP4) |
| Horse speed, jump; llama strength | High | attributes, `DATA_STRENGTH_ID` | C1 (unit conversion Unverified) | — | — | Public | Medium (formulas need a game test) | none | — | per frame | on | **P1** (TP4) |
| Zombie villager "converting" | Medium | `DATA_CONVERTING_ID` | C1 | — | — | Public | Low | none | — | per frame | on | P2 (TP4) |
| Lectern has book, jukebox has record | Low | block state | C1 | — | — | Public | Low | none | — | per frame | on | P3 (TP3 leftovers) |
| **Owner of a tamed animal** | **High** (parity I-1, I-3) | `getOwnerReference()` + user cache | C1 UUID / C4 | `nameToIdCache().get` | `getOwnerUniqueId`, `completeFromCache` | **Identity** (§7) | Low | `unified:entity_owner` | ≤ 35 | 60 s TTL + revision | server on, names on (Q-SC6) | **P0** |
| Furnace family progress, fuel | High | `AbstractFurnaceBlockEntity` | C4 | fields | `getCookTime`, `getCookTimeTotal`, `getBurnTime` (no total burn time in the API: fuel shown as remaining only, or NMS) | Public (no items) | Low | `unified:block_progress` (kind 1) | ≤ 43 | snapshot; TTL 10 s | on | P1 |
| Brewing time, fuel | Medium | `BrewingStandBlockEntity` | C4 | fields | `getBrewingTime`, `getFuelLevel` | Public | Low | `unified:block_progress` (kind 2) | ≤ 18 | snapshot; TTL 10 s | on | P2 |
| Beehive occupants | Medium | `stored.size()` | C4 | field | `Beehive.getEntityCount`, `getMaxEntities` | Public | Low | `unified:block_progress` (kind 3) | 3 | TTL 5 s + revision | on | P2 |
| Comparator output | Low | `ComparatorBlockEntity.output` | C4 | field | **none** in the API (`Comparator` has no methods): block power reads or NMS | Public (observable with redstone) | Low–medium | `unified:block_progress` (kind 4) | 2 | TTL 2 s + revision | on | P3 |
| Growth, breeding cooldown, in love | Medium | `AgeableMob.age`, `Animal.inLove` | C4 | fields | `Ageable.getAge`, `getAgeLock`, `Animals.getLoveModeTicks` | Public | Low | `unified:entity_timers` | ≤ 81 (all fields) | snapshot; TTL 10 s | on | P2 |
| Zombie villager conversion time | Medium | `villagerConversionTime` | C4 | field | `ZombieVillager.getConversionTime` | Public | Low | `unified:entity_timers` | (included) | snapshot | on | P2 |
| Chicken egg, armadillo scute | Low | `eggTime`, `scuteTime` | C4 | fields | `Chicken.getEggLayTime`; armadillo Unverified | Public | Low | `unified:entity_timers` | (included) | snapshot | on | P3 |
| Villager restocks today | Low | `numberOfRestocksToday` | C4 | field | `Villager.getRestocksToday` | Public | Low | `unified:entity_timers` | (included) | TTL 30 s + revision | on | P3 |
| Trial spawner waves | Low | `TrialSpawnerStateData` | C4 | fields | partial (SC0 §14) | Public | Medium | extend `trial_spawner_cooldown` (schema 2, **after REL1**: V1 schemas frozen) or a new capability | ≤ 11 | with cooldown | on | P3 |
| Effects on mobs | Low | `activeEffects` | C4 | field | `LivingEntity.getActivePotionEffects` | Public for mobs; **players excluded** (Q-TI7) | Medium (list size) | `unified:mob_effects` | ≤ 5 × 81 (Estimated, capped) | snapshot | **off** | P3 |
| Lectern page, jukebox disc | Low | block entities | C4 | fields | `Lectern.getPage`, `Jukebox.getRecord` | Page: low; **book text never** | Low | `unified:block_progress` (kind 5; disc deferred) | ≤ 12 | TTL 10 s | on | P3 |
| Container fill level (chests…) | Low | analog signal | C4 | `getAnalogOutputSignal` | block API | **Sensitive** (reveals contents state; BL-SC8a) | Low | — | — | — | — | **Not recommended** (Q-SC7 spirit) |

## 5. Proposed capability schemas

All **[Proposed]**. Encodings use protocol V1 primitives; target kinds
and validation steps 1–10 are unchanged (block targets for block
capabilities, entity targets `networkId + uuid + entityType` for entity
capabilities, both already in V1). `TS` = `TimedSnapshot`
(`u8 + i64 + varint + u8`, ≤ 15 bytes). Revisions: 64-bit FNV-1a over the
encoded data, as for the Shulker summary, except where noted. All new
capabilities are additive under Protocol V1: a client or server that does
not know an id ignores it (§4 of the protocol).

### 5.1 `unified:entity_owner`, schema 1 (entity target)

| Field | Encoding | Rule |
| --- | --- | --- |
| `owned` | `bool` | the entity is tamed and has an owner reference |
| `owner` | `uuid` | present when `owned`; never displayed |
| `name` | `string(16)` | present when `owned`, names are enabled by policy, and the name comes from the owner entity in the server or the server's **local** user cache; absent otherwise |

At most 1 + 16 + 1 (presence) + 17 = **35 bytes** (Estimated; vanilla
player names are ≤ 16 characters). Revision: FNV-1a of the data. Only
`OwnableEntity` targets (`TamableAnimal`, `AbstractHorse`); anything else
is `UNAVAILABLE`. `Vex` and other non-animal owners are excluded.

### 5.2 `unified:block_progress`, schema 1 (block target)

One schema with a `kind` byte, so the furnace family, the brewing stand,
the beehive, the comparator and the lectern share one grant, one operator
switch and one client cache path.

| `kind` | Block | Fields |
| --- | --- | --- |
| 1 | furnace, blast furnace, smoker | `lit bool`; if lit `fuel TS` (remaining burn), `fuel_total varint` (0 when unknown, e.g. Paper without NMS); `cooking bool`; if cooking `cook TS` (remaining = total − timer), `cook_total varint` |
| 2 | brewing stand | `fuel u8` (0–20); `brewing bool`; if brewing `brew TS` |
| 3 | beehive, bee nest | `occupants u8`, `capacity u8` |
| 4 | comparator | `output u8` (0–15) |
| 5 | lectern | `has_book bool`; if so `page varint`, `pages varint` |

Largest: kind 1, 1 + 1 + 15 + 5 + 1 + 15 + 5 = **43 bytes**
(Estimated; `kind` byte included). Kind 2 ≤ 18, kind 3 = 3, kind 4 = 2,
kind 5 ≤ 12. Snapshots count down only while the block keeps the same
state. When the state changes (fuel runs out, an item is removed), the
revision changes and the TTL re-check corrects the client. No item, stack,
recipe or book text is ever sent. Jukebox disc: deferred (sound already
names it; low value).

### 5.3 `unified:entity_timers`, schema 1 (entity target)

A `u8` presence mask, then each present field in order:

| Bit | Field | Encoding | Entities |
| --- | --- | --- | --- |
| 0 | `grow_up` | `TS` (remaining baby ticks) | `AgeableMob` babies, not age-locked |
| 1 | `breed_cooldown` | `TS` | adult `Animal` with `age > 0` |
| 2 | `in_love` | `TS` | `Animal` with `inLove > 0` |
| 3 | `conversion` | `TS` | converting `ZombieVillager` |
| 4 | `egg` / `scute` | `TS` | `Chicken` (not a jockey), `Armadillo` |
| 5 | `restocks_today` | `u8` | `Villager` with a profession |
| 6 | `age_locked` | — (flag only) | `AgeableMob` |

Worst case for one entity is about 1 + 3 × 15 + 1 = **47 bytes**
(Estimated: no entity has more than three timers at once). Up to
1 + 5 × 15 + 1 + 4 = 81 bytes would be the theoretical maximum. Revision:
FNV-1a over the data with each snapshot's reference tick zeroed, so an
unchanged countdown answers `NOT_MODIFIED`.

### 5.4 `unified:mob_effects`, schema 1 (entity target, off by default)

`list(5)` of `{id effect, u8 amplifier, TS or infinite}`. Never for
players. Up to 5 × (65 + 1 + 15) + 1 = 406 bytes (Estimated), within the
448-byte answer limit. P3; listed for completeness.

## 6. Network efficiency

Rules that the SC8.1 regression tests already enforce stay the base
([architecture §14.7](../architecture/unified-server-companion.md#147-sc81-bug-sc8-01-paper-never-answered-2026-12-11)):
query only while targeted, while the overlay is drawn, for a negotiated
capability, at most one pending per target, and no phantom requests.

| Class | Examples | Policy [Proposed] |
| --- | --- | --- |
| **Static per target** | owner | Cache for the session per entity UUID; TTL 60 s with revision (`NOT_MODIFIED` costs the frame only); owner names in TP1's session memory, so other pets of the same owner need no new name |
| **Predictable countdown** | cooking, brewing, growth, conversion, egg | One `TimedSnapshot`; the client counts down locally; re-query on TTL (10 s), on `ELAPSED`, or when the client sees a state change (lit flag, block state); **never** per frame |
| **Discrete counter** | occupants, comparator, restocks, lectern page | TTL 2–30 s by volatility, plus revision |
| **Client-synced** | TP4 values | No query; read synced data per frame |

- **Batching:** a `QUERY` carries up to 8 capability items for one target.
  A targeted tamed horse with timers asks `entity_owner` and
  `entity_timers` in **one frame**; an untamed animal never asks for the
  owner.
- **Gates before any query:** the feature setting for that line,
  `SHOW_BLOCK_DETAILS` / entity details, and a cheap client predicate
  (the block is a furnace and lit, the entity is an `AgeableMob`, the
  animal is tamed). These are the SC8.1 zero-query rules extended to the
  new targets.
- **No generic polling:** no background refresh of targets the player is
  not looking at; no subscription or push in Protocol V1.
- **Byte counts:** the SC8 article measured an unchanged revisioned
  re-check at 84 bytes against 114 without a revision, for a 36-byte
  payload ([engineering note](../engineering/sc8-revision-caching.md)).
  Owner (≤ 35 bytes) and block progress (≤ 43) are in the same range,
  so the same break-even reasoning applies (Theoretical analysis). No
  timing was measured; benchmarks stay suspended.

## 7. Security and privacy

- **No arbitrary UUID lookup.** Every capability is targeted. A name is
  answered only for an entity that passes V1 validation: same dimension,
  loaded chunk (never loading one), within reach, matching identity, and
  permitted by policy. The client can never submit a UUID to resolve.
- **No web lookups,** neither client nor server: only the server's own
  user cache and loaded players (§2.5). `profileResolver().fetchById`,
  session-service calls and `getOfflinePlayer(uuid).getName()` (disk read)
  are excluded. A web lookup would need a new PO decision (spec §1.2
  non-goal).
- **Never invent names.** If there is no cached name, the field is absent
  and the client says "owner name unavailable". The UUID is never shown.
- **Enumeration risk** is bounded by reach, rate limits and the per-tick
  budget. It equals what a player could learn by walking around: a pet's
  owner name, which vanilla already identifies by UUID for the wolf group.
- **Offline-mode servers:** names come from what players typed on login.
  Unified shows them as-is, as the tab list does.
- **No world changes:** read-only accessors; no chunk loads, no loot
  generation, no NBT exposure, no inventory reads (furnace items stay
  excluded).
- **Players:** effects, timers and owner data never target players (Q-TI7).
- **Operator control:** each capability is a provider switch (SC9.1 live
  configuration applies, including `BYE`/`UNSUPPORTED` when disabled live).
  Owner names have their own switch (§2.6).

## 8. Platform findings

| Platform | Finding |
| --- | --- |
| **Fabric** (dedicated and integrated host) | Every field in §4 is reachable with Mojang names. Private fields (`cookingTimer`, `stored`, `output`, `age`, `eggTime`…) need accessors (access wideners or Mixin accessors in the server module, already the pattern for `cooldownEndsAt`) |
| **Paper** | Public API for owner UUID and cached name, furnace cook time and total, burn time (no total), brewing, beehive count and capacity, age and love ticks, conversion time, egg time, restocks, lectern page. **Missing:** comparator output, furnace total burn time, armadillo scute time (Unverified). Those either fall back (field absent) or wait for an approved NMS decision. Avoid disk-reading `OfflinePlayer` paths |
| **NeoForge** | No NeoForge server companion exists (planned with the per-platform server JARs). The same vanilla fields apply (Inferred); the client half is shared Java |
| **Vanilla client or server** | Unchanged: no companion, no query; TP4 lines work everywhere |

## 9. Implementation batches

| Batch | Scope | Needs a server | Risk | Release placement |
| --- | --- | --- | --- | --- |
| **TP4** | Villager profession and level, armor, baby, horse speed and jump, llama strength, zombie "converting"; lectern and jukebox flags | No | Low–medium (unit conversions need a game test) | Candidate for REL1 (PO, §10 D5) |
| **TI-O1** | `unified:entity_owner` on Fabric, Paper and the integrated host; client query rules §2.7; retire the reserved ids | Optional companion | Low | Candidate for REL1 (parity P0; PO) |
| **TI-B1** | `unified:block_progress`: furnace family, brewing stand, beehive, comparator (Fabric; Paper without comparator), lectern page | Optional companion | Low | Post-release unless the PO approves |
| **TI-E1** | `unified:entity_timers` | Optional companion | Low–medium (snapshot semantics per timer) | Post-release unless the PO approves |
| Later | Trial spawner waves (schema 2 after REL1), mob effects, jukebox disc | Optional companion | Medium | Post-release |

Each batch needs its own PO brief, specification section, unit and
protocol vector tests, a Target Info game-test scene, and query-discipline
assertions in the SC8.1 style (zero queries for unrelated targets).

## 10. Product Owner decisions

| ID | Question | Recommendation |
| --- | --- | --- |
| **D1** | Consolidate `tame_owner` and `owner_name` into one entity-targeted `unified:entity_owner` (§2.6)? | Yes (option C) |
| **D2** | Owner names from the server's local user cache only, never a web lookup, on both companions? | Yes |
| **D3** | Defaults: `entity_owner` on, names on (Q-SC6), operator switch for names | Yes |
| **D4** | Furnace and brewing: progress and fuel only, no items (Q-SC7)? | Yes |
| **D5** | Release placement: TP4 and TI-O1 before REL1; TI-B1 and TI-E1 after, or also before? | TP4 and TI-O1 before REL1 (they close the parity regressions); the rest when the PO asks |
| **D6** | Paper gaps (comparator, total burn time): leave absent, or approve targeted NMS access? | Leave absent; no NMS in V1 |
| **D7** | Mob effects: implement at all? | Defer (P3) |
| **D8** | Container fill level: never? | Not recommended (privacy; BL-SC8a) |

**PO decisions [Approved 2026-12-13]** (brief "TI-O1 — Target Info Entity
Ownership"):

- **D1** approved: one consolidated, entity-targeted `unified:entity_owner`;
  the reserved `unified:tame_owner` and `unified:owner_name` are retired.
- **D2** approved: names from the server's local cache and online players
  only; no external profile lookups.
- **D3** approved: provider on and names on by default, with separate
  operator controls (`providers.entity_owner`,
  `providers.entity_owner_names`; the second replaces the `entity_owner.names`
  spelling proposed in §5.1 because configuration keys have one section).
- **D4** approved: furnace and brewing progress and fuel only, no inventory
  contents (TI-B1).
- **D5** approved: TI-O1, TI-B1 and TI-E1 are all required before REL1.
- **D6** approved: unavailable Paper fields stay absent; no new NMS access.
- **D7** deferred: mob effects.
- **D8** deferred: container fill information.
- TP4's wording, the absence of an adult row and the horse-stat limitations
  ([target-info-v1 §24](../qol/specifications/target-info-v1.md#24-tp4-client-synced-entity-details-implemented-2026-12-13))
  are approved as implemented.

TI-O1 is implemented in [target-info-v1 §25](../qol/specifications/target-info-v1.md#25-ti-o1-server-backed-entity-owners-implemented-2026-12-13)
and [Protocol V1 §16](../specifications/unified-server-protocol-v1.md#16-capability-unifiedentity_owner-schema-1-ti-o1).

## 11. Sources

- Minecraft 26.3 merged deobfuscated jar (Loom cache), `javap -p -c`:
  `TamableAnimal`, `AbstractHorse`, `AbstractNautilus`, `OwnableEntity`,
  `CachedUserNameToIdResolver`, `UserNameToIdResolver`, `ProfileResolver`,
  `Services`, `PlayerList`, `Attributes`, `ServerEntity`, `AgeableMob`,
  `Animal`, `Villager`, `ZombieVillager`, `LivingEntity`, `Chicken`,
  `Armadillo`, `Llama`, `Bee`, and the block entities in §3.
- Paper 26.3 build 273: `com.destroystokyo.paper.profile.CraftPlayerProfile`,
  `org.bukkit.craftbukkit.CraftOfflinePlayer`, `CraftServer`; API
  `paper-api-26.3.build.273-stable`: `Tameable`, `AbstractHorse`,
  `AbstractNautilus`, `Furnace`, `BrewingStand`, `Beehive`/`EntityBlockStorage`,
  `Ageable`, `Animals`, `ZombieVillager`, `Villager`, `Comparator`,
  `TrialSpawner`, `Chicken`, `Lectern`, `Jukebox`, `PlayerProfile`, `Server`.
- Jade, branch `26.3-fabric` (read 2026-12-11; the parity audit pinned
  `7c57c36`): the files in §2.2.
- WTHIT at `bc005d46cc774b0dc2cbbb9525c25a513cc7ee6d`: the files in §2.3.
- Unified: `OwnerNames`, `TargetInfoSettings`, `CompanionLink`,
  `Capabilities`, protocol V1 §1–§9 and §13–§15.

**TI-B1 implemented (2026-12-13)** in [target-info-v1 §26](../qol/specifications/target-info-v1.md#26-ti-b1-server-block-progress-implemented-2026-12-13)
and [Protocol V1 §17](../specifications/unified-server-protocol-v1.md#17-capability-unifiedblock_progress-schema-1-ti-b1).
Differences from the §5.2 sketch, **flagged for PO approval**: kind 2 adds
`brew_total varint` after the brew snapshot (0 = unknown) so a percentage
is shown only with a known total; the lectern's "no book" case is
`has_book = false`; Paper answers a comparator `DENIED` (no public API, D6)
so the client does not keep retrying an `UNAVAILABLE` answer. *Superseded in
TI-E1 (PO brief, 2026-12-13):* Paper answers `UNAVAILABLE`, and the client
keeps a bounded 60 s negative cache for comparators only.

**TI-E1 implemented (2026-12-13)** in [target-info-v1 §27](../qol/specifications/target-info-v1.md#27-ti-e1-server-entity-timers-implemented-2026-12-13)
and [Protocol V1 §18](../specifications/unified-server-protocol-v1.md#18-capability-unifiedentity_timers-schema-1-ti-e1).
Differences from the §5.3 sketch, **[Approved 2026-12-13]** by the PO with
TI-E1's acceptance (all six, and the TI-B1 corrections): bit 4 is one
`lay` snapshot whose meaning (egg or scute) follows the entity type; bit 7
is reserved; the conversion snapshot is documented and shown as an upper
bound ("Cured in at most"); the age-lock row also comes from the synced
vanilla flag without a companion, and that flag always suppresses the
growing-up row; a breeding cooldown is sent even when the mob is
age-locked (vanilla keeps counting it down); timers apply to every ageable
mob (villagers and other non-animal ageable mobs get growing up only).
