# Discovery: optional Unified server companion

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Written 2026-12-03 under the PO's brief "Optional Server Companion
Architecture Discovery" and its addendum "Conditional Cache Validation".
Research and specification only: **no production code, no Gradle module, no
build change**. Everything proposed here is **[Proposed]** unless marked
otherwise; decisions are listed in [§18](#18-open-product-owner-decisions).

**Status (updated 2026-12-03):** the PO decided Q-SC1 to Q-SC12 (§18).
**SC1 is done:** the wire contract is implemented and tested in
`libs/protocol` ([protocol V1](../specifications/unified-server-protocol-v1.md),
now [Approved]). Two details changed from §8 during SC1: `HELLO` carries only
the protocol range (the server advertises its enabled capabilities and the
client filters), and queries refer to capabilities by their index in
`WELCOME`, so every client frame fits 256 bytes. **SC2 is done (2026-12-03):**
Unified Server Fabric (`mods/server`) and QoL's client half, with the exact
trial spawner cooldown ([architecture §8](../architecture/unified-server-companion.md#8-sc2-implementation-fabric-2026-12-03)).
Channel discovery was verified for Fabric and Paper (`minecraft:register` in
the play phase; protocol §1.1), so §8's handshake needed no change.
**SC3 (2026-12-03): security, performance and distribution work done;
real-network validation Blocked** (the Minecraft EULA is accepted only by
the user, by hand). Simulated-load measurements replace §11.1's estimates
and meet §11.2's per-request, memory and bandwidth targets; the 0.5 ms
budget is a target, not the "hard stop" §11.2 assumed, for refused frames
([architecture §9](../architecture/unified-server-companion.md#9-sc3-validation-fabric-2026-12-03)).
**SC3.1 (2026-12-03):** overload hardening (Q-SC13 approved): frames are
admitted or dropped before decoding, and a flood gets one reply per quiet
window ([architecture §10](../architecture/unified-server-companion.md#10-sc31-overload-hardening-2026-12-03)).
**SC4 (2026-12-03):** Unified Server Paper implemented; Paper's plugin
messaging verified in bytecode (main thread, `minecraft:register`
announcement Fabric reads), real-network test Blocked on the EULA
([architecture §11](../architecture/unified-server-companion.md#11-sc4-unified-server-paper-2026-12-03)). SC5–SC6 are pending;
nothing is released.

Companion documents:

- Architecture: [unified-server-companion](../architecture/unified-server-companion.md)
- Wire protocol: [unified-server-protocol-v1](../specifications/unified-server-protocol-v1.md)
- Inputs: [Jade parity audit](target-info-jade-parity-audit.md),
  [Target Info spec](../qol/specifications/target-info-v1.md) §18–§21,
  [monorepo](../architecture/monorepo.md),
  [vanilla world compatibility](../architecture/vanilla-world-compatibility.md).

Evidence labels: **Verified** (read in Minecraft 26.3 bytecode, the Fabric
API jar in the Gradle cache, Jade's source at `7c57c36`, Unified's source, or
an official page cited inline), **Inferred** (follows from verified facts),
**Unverified** (needs an experiment in SC1–SC4).

## Contents

1. [Existing architecture](#1-existing-architecture)
2. [Dedicated server versus integrated server](#2-dedicated-server-versus-integrated-server)
3. [Fabric server feasibility](#3-fabric-server-feasibility)
4. [Paper plugin feasibility](#4-paper-plugin-feasibility)
5. [Vanilla compatibility](#5-vanilla-compatibility)
6. [Alternative A: dual-sided QoL](#6-alternative-a-dual-sided-qol)
7. [Alternatives B to D: separate modules](#7-alternatives-b-to-d-separate-modules)
8. [Shared protocol](#8-shared-protocol)
9. [Communication models](#9-communication-models)
10. [Conditional cache validation (addendum)](#10-conditional-cache-validation-addendum)
11. [Performance model and budgets](#11-performance-model-and-budgets)
12. [Server-thread safety](#12-server-thread-safety)
13. [Security and privacy](#13-security-and-privacy)
14. [Candidate provider matrix](#14-candidate-provider-matrix)
15. [Distribution and versioning](#15-distribution-and-versioning)
16. [Recommendation and rejected approaches](#16-recommendation-and-rejected-approaches)
17. [Roadmap and benchmark plan](#17-roadmap-and-benchmark-plan)
18. [Open Product Owner decisions](#18-open-product-owner-decisions)

## 1. Existing architecture

Verified in the repository at `f944fce`:

| Item | Today |
| --- | --- |
| Gradle projects | `:mods:qol`, `:mods:optimizations`, `:libs:settings`, `:tests:settings-runtime` (`settings.gradle.kts`); `spikes/` holds separate disposable builds |
| QoL metadata | `"environment": "client"`, one `client` entrypoint, client Mixins, depends on `fabric-api` and nests `unified_settings` |
| Settings library | `"environment": "client"`; depends on `fabric-key-mapping-api-v1`, `fabric-screen-api-v1`; Kotlin UI (`UnifiedSettingsScreen`, `NavList`, …) imports `net.minecraft.client.*` |
| Distribution | root `syncDist` copies the production JARs of `:mods:qol`, `:mods:optimizations`, `:libs:settings` into `dist/` |
| CI | one workflow per module (`qol.yml`, `optimizations.yml`, `settings.yml`), path-filtered, `./gradlew :mods:<m>:build` on Ubuntu with Java 25 |
| Versions | `minecraft_version=26.3`, `loader_version=0.20.1`, `loom_version=1.19.4`, `fabric_api_version=0.166.2+26.3` (root `gradle.properties`) |
| Rules that bind this work | AGENTS.md *Client-side only* ("no custom packets that require a server-side mod"), *Vanilla world compatibility* [Approved 2026-11-28], *Dependencies*, *Startup performance*; monorepo *Independence* and *One shared library* [Approved 2026-11-26] |

Target Info today (TP1–TP3) reads only synced client data; every
server-only value is documented as unavailable (spec §18–§21, audit §4).

**Consequence:** an optional companion with its own packets is compatible
with the *letter* of "no custom packets that **require** a server-side mod"
only if every packet is optional. The rule and the *One shared library*
rule should still be amended explicitly by the PO before SC1 (Q-SC1, Q-SC2).

## 2. Dedicated server versus integrated server

| Environment | What runs | Who can host companion code |
| --- | --- | --- |
| Singleplayer (and "Open to LAN") | The client process starts an integrated `MinecraftServer`; client and server talk through an in-memory `Connection` using the same packets (Verified: the vanilla client path is the normal packet listener) | Any Fabric mod loaded **in the client process** whose `environment` is `*` (a mod marked `client` is loaded too, but its server-side registration must not assume a dedicated server) |
| Local dedicated server | A separate JVM (Fabric or Paper) | Only code installed **in that server**. Same machine grants nothing: it is ordinary multiplayer |
| Remote dedicated server | Same as above | Same as above |

The client never reads integrated-server objects directly (the rule TP1–TP3
already follow). In singleplayer, server-backed data must still cross the
normal packet boundary, so behavior is identical to a dedicated server and
tested once.

## 3. Fabric server feasibility

Verified in `fabric-networking-api-v1` 6.4.1 (Gradle cache) and
[Fabric networking docs](https://docs.fabricmc.net/develop/networking)
(26.3, read 2026-12-03):

- Payloads are registered with `PayloadTypeRegistry.serverboundPlay()` and
  `clientboundPlay()` on both sides; receivers with
  `ServerPlayNetworking.registerGlobalReceiver(type, handler)`.
- `ServerPlayNetworking.canSend(player, type)` tells whether a client
  registered a channel (Fabric sends `minecraft:register` lists; it also has
  `c:register` / `c:version` common packets for the configuration phase).
- Handlers run on the **server thread**: `ServerPlayNetworkAddon` checks
  `isOnReceiveThread()` and otherwise `schedule`s through
  `MinecraftServer.execute` (Verified in bytecode; the docs do not state it).
- Lifecycle: `ServerPlayConnectionEvents.JOIN / DISCONNECT`,
  `ServerLifecycleEvents` (stopping) for cleanup.
- Data access is direct: `TrialSpawner.getStateData()` (package fields
  through an accessor), `AbstractHorse.getOwnerReference()` (server field),
  `MinecraftServer.services().nameToIdCache().get(UUID)` (local map, no
  network; Verified in TP1).

**Feasible.** A server-side Fabric mod needs `fabric-networking-api-v1` and
`fabric-lifecycle-events-v1`, no client classes and, for the MVP, at most
read-only accessors.

## 4. Paper plugin feasibility

From [Paper plugin messaging](https://docs.papermc.io/paper/dev/plugin-messaging)
and Paper API Javadoc `paper-api 26.3.build.258-stable`
([jd.papermc.io](https://jd.papermc.io/paper/)), read 2026-12-03; Paper 26.3
builds exist ([fill.papermc.io](https://fill.papermc.io/v3/projects/paper)):

- Channels: `Messenger.registerIncomingPluginChannel` /
  `registerOutgoingPluginChannel`; names are namespaced keys of
  `[a-z0-9/._-]` with a colon. `Player.getListeningPluginChannels()` and
  `PlayerRegisterChannelEvent` expose what the client registered.
- "Paper only sends a plugin message to a player if their connection has
  registered the channel" (`minecraft:register`); otherwise the message is
  silently dropped. A plugin that registers an incoming channel receives
  every message on it, from any client: it must not trust them.
- `Messenger.MAX_MESSAGE_SIZE` = 1 048 576 (clientbound). Serverbound custom
  payloads are capped by Minecraft at 32 767 bytes
  (`ServerboundCustomPayloadPacket.MAX_PAYLOAD_SIZE`, Verified; the vanilla
  clientbound cap is 1 048 576).
- Data through the **public API, no NMS** for the MVP candidates:
  `TrialSpawner.getCooldownEnd()`, `getCooldownLength()`,
  `getTrackedPlayers()`, `isOminous()`; `Tameable.getOwnerUniqueId()`
  (horses are `Tameable`); `Vault.getRewardedPlayers()` /
  `hasRewardedPlayer`; `Furnace.getCookTime/getCookTimeTotal/getBurnTime`;
  `BrewingStand.getBrewingTime/getFuelLevel`; `Beehive.getEntityCount()`;
  `Villager.getRestocksToday()`; `Ageable.getAge`, `Animals.getLoveModeTicks`.
- Unverified: the thread of `onPluginMessageReceived` (Paper documents
  neither; SC4 must confirm it is the main thread or hop to it), whether
  Paper announces a plugin's incoming channels to the client with
  `minecraft:register` at join (needed for the client's `canSend` check),
  and whether `OfflinePlayer.getName()` for an unknown UUID never performs a
  web lookup (Javadoc: "null if we have not seen a name"). **SC4 update
  (2026-12-03), verified in Paper 26.3 build 273 bytecode:** the listener
  runs on the main thread (`ensureRunningOnSameThread` before dispatch),
  and Paper announces incoming channels with `minecraft:register` at join
  ([architecture §11.2](../architecture/unified-server-companion.md#112-networking-verified-in-paper-263-build-273-bytecode)).
  `OfflinePlayer.getName()` remains unverified (SC5).
- Folia (regionized threads) is out of scope; Paper's single main thread is
  assumed.

**Same-protocol interoperability: feasible with one condition.** A Fabric
payload is a channel identifier plus the bytes written by its
`StreamCodec`; a Paper plugin message is a channel plus a `byte[]`. They are
the same on the wire **if the codec uses only plain encodings** (VarInt,
UTF-8 strings, longs, UUIDs) and never registry-dependent Minecraft types
(`RegistryFriendlyByteBuf` holders, `ItemStack`, `Component`, NBT). The
protocol therefore lives in a pure-Java library (§8). End-to-end Fabric
client ↔ Paper server must be proven in SC4 (Unverified until then).

## 5. Vanilla compatibility

| Case | Behavior |
| --- | --- |
| Unified client on an unmodified vanilla (or Paper/Fabric without companion) server | The server never registers the channel, so the client's `canSend` is false and it **sends nothing**; Target Info stays client-only (TP1–TP3). Even if a payload were sent, vanilla discards unknown payloads (`DiscardedPayload`, Verified) |
| Vanilla client on a server with the companion | Joins and plays normally. The server never sends a companion payload unsolicited; it only answers clients that sent a handshake. The only cost is the server's channel registration list at join (a few bytes, shared with every Fabric mod) |
| Companion code inside an actual vanilla server JAR | **Impossible**: vanilla loads neither Fabric mods nor plugins. Never promised |

## 6. Alternative A: dual-sided QoL

Make `qol_unified` `"environment": "*"` with a `main` entrypoint that
registers server receivers.

- Dedicated servers would load QoL: its client Mixins must be split into a
  client-only config, and its nested `unified_settings` (client-only,
  depends on `fabric-screen-api-v1`, a client module) would fail dependency
  resolution or have to be made optional (Inferred from the metadata).
- Every server operator would install a client QoL JAR carrying UI,
  textures, translations and ~60 client features to run a few hundred lines
  of server code; QoL's version would couple to the server's.
- It breaks the product promise "client-side QoL" and the AGENTS.md rule.
- Advantage: singleplayer works with one JAR.

**Rejected** for dedicated servers. Its one advantage is kept differently
(§16: the companion is loadable in the client process).

## 7. Alternatives B to D: separate modules

| Criterion | B: Fabric companion mod | C: Paper plugin only | D: shared protocol + Fabric and Paper adapters |
| --- | --- | --- | --- |
| Compatibility | Fabric servers, integrated server, LAN | Paper only; **no singleplayer** | All three |
| Runtime overhead | Minimal (one receiver; work only on request) | Same | Same per platform |
| Artifacts | 1 | 1 | 2 adapters (+ protocol nested in each and in QoL) |
| Maintenance | Low; Yarn/Mojang names | Paper API stable across versions; NMS only if needed | Highest, but the duplicated part is only data extraction |
| API stability | Fabric API networking stable since 1.20.5 | Bukkit API very stable | Both |
| Testing | Fabric game tests (dedicated + integrated) | Needs a Paper test server | Both, plus a shared codec test suite |
| Distribution | Modrinth/CurseForge mod | Hangar/Modrinth plugin | Both |
| Integrated server | Yes | No | Yes |
| Security | Same rules | Same rules | Same rules, written once |
| Versioning | Own version | Own version | Protocol version decoupled from artifact versions |
| Adding providers | One class | One class | One class per platform; the wire contract once |

**D is the target shape, delivered B-first:** the PO's deployments use
Paper and the PO prefers Fabric; only D serves both without coupling.
Shared code is limited to what is genuinely identical: wire codecs, limits,
rate limiter, request validation policy and revision computation. Data
extraction stays per platform (Fabric reads Minecraft fields, Paper reads
the Bukkit API). No "platform abstraction layer" over Minecraft objects.

## 8. Shared protocol

Full contract: [unified-server-protocol-v1](../specifications/unified-server-protocol-v1.md).
Summary [Proposed]:

- One channel, `unified:companion`, framed messages with a 1-byte type; one
  channel keeps Paper registration and Fabric payload registration trivial.
- Client-initiated handshake (`HELLO` → `WELCOME`) with protocol version
  range, a server-issued random session id, the provider list with schema
  versions, and the server's limits. No `WELCOME` within 5 s: no companion
  this session.
- `QUERY` for one target (block position or entity id + UUID) and a set of
  providers, each with the client's known revision; `RESULT` with a status
  per provider (`OK`, `NOT_MODIFIED`, `UNAVAILABLE`, `DENIED`,
  `UNSUPPORTED`), `BUSY` with a retry hint.
- Plain encodings only; request ≤ 256 bytes, response ≤ 4 KiB (far below
  the 32 767 / 1 048 576 limits). Unknown message types and providers are
  ignored, never fatal.
- Time values are **absolute game ticks** of the target's level, never
  remaining-time text (§10).

## 9. Communication models

Estimates, not measurements (§11 explains the unit costs):

| Model | Server work | Network | Freshness | Cleanup risk | Verdict |
| --- | --- | --- | --- | --- | --- |
| A Continuous push (nearby blocks and entities every N ticks) | Grows with players × nearby targets, **paid even when nobody looks** | Highest; mostly unused | Good | Tracking state per player | Rejected |
| B Request/response on target change | One lookup per target change; zero when idle | Small, bursty | Good at request time; time values stay correct when anchored to ticks | None beyond rate state | **Base model** |
| C Subscriptions with change events | Listeners per target; needs hooks (Mixins) on block-entity and entity changes | Lowest when idle | Best | Listener leaks on unload, dimension change, disconnect | Deferred |
| D Hybrid: B + client cache with TTL + client-observed invalidation + absolute timestamps | As B, fewer repeats | As B, fewer repeats | Good | Client-side only (bounded cache) | **Recommended** |

Hybrid details: the client asks once per target; it re-asks only when (1)
the TTL of that provider expires while still targeted, or (2) the client
itself observes a relevant synced change (for example the trial spawner's
block state changes to `cooldown`), which costs the server nothing to
announce. Server push (`INVALIDATE`) is reserved in the protocol as
[Deferred].

Example load (estimate): 30 players switching target once per second →
30 queries/s ≈ 1.5 per tick. Push of 20 nearby targets per player every
second → 600 lookups/s whether or not anyone looks.

## 10. Conditional cache validation (addendum)

### 10.1 Message counts

| Flow | Round trips on unchanged data | On changed data | Server reads |
| --- | --- | --- | --- |
| Plain request/response | 1 | 1 | Full read, full encode |
| Conditional request (client sends known revision; `NOT_MODIFIED` or data) | 1 | 1 | Full read; encode skipped when equal |
| Server sends hashes first, client fetches on mismatch | 1 (hash) | 2 (hash, then fetch) | Read to hash, then read again to send |
| Server push of revisions (subscription) | 0 after subscribing | 1 push + maybe fetch | Needs change events |

Conditional request strictly dominates "hash first": same round trips when
unchanged, one fewer when changed, one read instead of two.

### 10.2 Change detection

| Strategy | Server CPU | Network traffic | Freshness | Complexity | Suitability |
| --- | --- | --- | --- | --- | --- |
| Deterministic content hash of the response | Read + serialize + hash every check | Saves bytes only if the payload is larger than the `NOT_MODIFIED` frame | Exact | Low | Large payloads only (future summaries) |
| Server-maintained revision counter | Cheapest per check | Minimal | Exact | Needs a hook on every mutation path (Mixins on block entities and entities) | Deferred; not worth the hooks for V1 |
| Fingerprint of selected fields | Read only the fields that matter (a few loads + mix) | Minimal | Exact for those fields | Low | **V1 revision function** where conditional is used |
| TTL (client) | None while fresh | None while fresh | Bounded staleness | Lowest | Static or slow data (owners) |
| Event-driven invalidation (client-observed) | None | Only the re-query | Good | Low | Data with a visible synced trigger (trial spawner state, tame flag) |
| Subscription notifications | Listener upkeep | Lowest | Best | High (leaks) | Deferred |
| Conditional request | As fingerprint | As fingerprint | Exact at request | Low | Medium-size payloads |
| Hybrid (TTL + client trigger + absolute ticks) | Lowest overall | Lowest overall | Good | Low | **MVP** |

A hash is not free: computing it requires reading the same fields the
response needs. For the MVP payloads (a tick value, a UUID, a name of at most
16 characters: 20–40 bytes) a `NOT_MODIFIED` frame (≈ 8 bytes) saves at
most ~30 bytes per repeat, which is negligible against the 20–60 bytes of
TCP/IP and Minecraft framing per packet. **Conclusion:** the protocol V1
carries a `knownRevision` per provider so future large providers can use
it, but the MVP providers answer with plain data (revision = fingerprint,
`NOT_MODIFIED` allowed but not required).

### 10.3 Dynamic values

Send stable references, never countdown text:

- Trial spawner: `cooldownEndsAt` in the level's game time. The client
  computes `remaining = end − clientLevel.getGameTime()`; the client's game
  time is synced by `ClientboundSetTimePacket` (Inferred: it already drives
  the day/night cycle), so both stop together during server pauses and
  `/tick freeze` (TP2 found game time stops while frozen), and lag shows as
  slower countdown, never as a wrong end.
- Furnaces and brewing (later): progress + total + the game tick of the
  reading; the client interpolates and re-queries on block-state change
  (`lit`) or TTL.
- Breeding and growth (later): `age` and the reading tick; the client
  derives the end tick.

Resynchronization: a new session id after reconnect or server restart
invalidates everything; chunk unload or dimension change drops matching
entries; a state change observed client-side forces a re-query.

### 10.4 Cache keys and late responses

Key = (session id, dimension, target, provider id, schema version), where
target = block position **plus** the block state id at request time, or
entity UUID (never the reused network id alone). Each `QUERY` carries a
request id; the client displays a `RESULT` only if it matches the current
target generation, and otherwise caches it only if its key is still valid.
Caches are memory-only, bounded (256 entries per session), cleared on
disconnect.

### 10.5 Authorization

A matching revision never skips validation: the server authorizes every
`QUERY` (capability, dimension, loaded chunk, distance, provider policy,
rate) **before** comparing revisions; a denied request answers `DENIED`, not
`NOT_MODIFIED`.

### 10.6 Per-provider choice

| Provider | Mechanism |
| --- | --- |
| Trial spawner exact cooldown | Request on target and on client-observed state change; absolute end tick; client interpolation; TTL 10 s while cooling down |
| Horse-family owner, offline owner name | Request once per entity per session; TTL 60 s; no revision needed |
| Vault "already unlocked by you" | Request on target; client-observed state change; TTL 5 s |
| Furnace, brewing (later) | Absolute ticks + client interpolation; re-query on `lit` change; TTL 5 s |
| Container summary (Deferred, sensitive) | Conditional request with fingerprint (largest payload) |

## 11. Performance model and budgets

### 11.1 Unit cost estimates (not measured)

Per `QUERY` on the server thread: decode ≤ 64 bytes; a few comparisons
(capability, dimension, distance squared); `isLoaded(pos)` (chunk map hash
lookup, no load); `getBlockEntity` (hash lookup) or entity lookup by id;
reading 1–5 fields; encoding ≤ 64 bytes; one packet. Each step is
hash-lookup or field-read scale, so the whole request is estimated in the
low microseconds; the budget below leaves an order of magnitude of margin.
SC3 measured them (simulated load, one machine): warm p99 16–44 µs per
answered query, cold p99 175 µs ([architecture §9.3](../architecture/unified-server-companion.md#93-results-one-run-warm-unless-stated)).

### 11.2 Provisional budgets [Proposed]

| Budget | Value | Why |
| --- | --- | --- |
| Server-thread time per request | ≤ 50 µs p99 | 10× margin over the estimate; 100 requests = 5 ms is still 10 % of a 50 ms tick, but see the global budget |
| Aggregate companion time per tick | ≤ 0.5 ms (1 % of a tick), hard stop | Over budget: queue nothing, answer `BUSY`; optional data waits, the tick does not |
| Requests per player | 4/s sustained, burst 8 (token bucket) | A player rarely changes target more than 2–3 times per second; Jade allows one per 50 ms (20/s), which is more than needed |
| Global requests per tick | 64 | 30 active players at 4/s = 6 per tick; 10× headroom |
| Request size | ≤ 256 bytes | Target + provider list + revisions |
| Response size | ≤ 4 KiB (MVP < 128 bytes) | Bounded; containers excluded |
| Bandwidth per active player | ≤ 1 KiB/s sustained | 4 responses/s × 128 bytes, plus framing |
| Server memory | ≤ 256 bytes per participating player (rate state, session) + nothing per non-participant | No caches on the server in V1 |
| Client cache | ≤ 256 entries, ≈ 64 KiB | Bounded LRU, memory only |
| Timeouts | Handshake 5 s; query 1 s, then "unavailable" for that target for 5 s | Never block rendering; fall back to client-only lines |

Non-participating players: zero per-tick work, zero state, zero payloads.

### 11.3 Overload behavior

Rate-limited or over budget: answer `BUSY(retryAfterTicks)` (or drop
silently when even that would exceed budget); the client keeps client-only
lines and retries after the hint. Malformed or oversize frames: discard,
count, and after a threshold stop answering that session (never kick: a
buggy client must not lose gameplay).

## 12. Server-thread safety

World, block-entity and entity reads happen on the server thread (Fabric
handlers already run there; Paper is assumed main-thread, verified in SC4).
The MVP values are a few primitives, so they are read and encoded directly
on the server thread; there is nothing worth moving off-thread. For future
large payloads the rule is: capture an immutable snapshot of primitives on
the server thread, then encode elsewhere; **never** read the world from
another thread. Netty write is already asynchronous.

## 13. Security and privacy

Every `QUERY` is validated in this order; the first failure answers without
reading data:

1. Session negotiated, provider enabled by server policy and requested in
   the negotiated set.
2. Rate limit and global budget.
3. Dimension equals the player's current level.
4. Target: block position loaded (`isLoaded`, never loads a chunk) and
   within `blockInteractionRange() + 1`; or entity id resolves in the
   player's level, its UUID matches, it is not removed, and it is within
   `entityInteractionRange() + 1` and tracked for that player.
5. Block or entity type matches the provider (a cooldown request on a
   furnace is `UNSUPPORTED`).
6. Provider-specific permission (policy per category).

Categories [Proposed]:

| Category | Examples | Default |
| --- | --- | --- |
| Public state | Trial spawner cooldown, vault state | On |
| Identity | Horse owner, offline owner name | On, can be disabled by the operator (Q-SC6) |
| Personal | Vault "already unlocked by you" (only about the asking player) | On |
| Timers | Furnace, brewing, breeding, growth | Off in V1; later On |
| Sensitive inventories | Container contents, ender chest | **Off and not implemented in V1**; future design must require an authorized open menu or an explicit operator opt-in and respect protection plugins (Q-SC7) |

No arbitrary positions or UUIDs: only targets within interaction range in
the player's own level; no chunk loads; no profile web lookups (owner names
come from the server's local cache only); no data about other players
beyond what vanilla shows them in game.

## 14. Candidate provider matrix

Distinguishes technically accessible, safe and worthwhile. Cost:
**L** = field reads; **M** = small collection walk; **H** = inventory walk.

| Provider | Existing client availability | Server data source | Fabric feasibility | Paper API feasibility | NMS needed? | Sensitivity | Expected cost | Priority |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Trial spawner exact cooldown | State only (TP2) | `TrialSpawnerStateData.cooldownEndsAt` | Yes (accessor) | `TrialSpawner.getCooldownEnd()` | No | Public | L | **MVP** |
| Trial spawner mobs or waves left | None | `currentMobs`, `totalMobsSpawned`, config | Yes | Partial (`getTrackedEntities`; totals via configuration, Experimental) | Maybe | Public | M | P2 |
| Horse-family owner | "Tamed" (TP1) | `AbstractHorse.owner` | Yes | `Tameable.getOwnerUniqueId()` | No | Identity | L | **MVP** |
| Offline owner names | Session memory, local cache (TP1) | Server name cache (`nameToIdCache`) | Yes | `OfflinePlayer.getName()` (cache; Unverified no web) | No | Identity | L | **MVP** |
| Vault "already unlocked by you" | Only "available" (TP2) | `VaultServerData.rewardedPlayers` | Yes | `Vault.hasRewardedPlayer` | No | Personal | L | MVP candidate (Q-SC5) |
| Breeding cooldown, growth time | None | `AgeableMob.age`, `Animal.inLove` | Yes | `getAge`, `getLoveModeTicks` | No | Public | L | P2 |
| Villager restock | None | `lastRestockGameTime`, `numberOfRestocksToday` | Yes | `getRestocksToday` (time Unverified) | Maybe | Public | L | P3 |
| Furnace progress and fuel | Lit flag | `AbstractFurnaceBlockEntity` fields | Yes | `Furnace.getCookTime/…` | No | Timers | L | P2 |
| Brewing progress and fuel | None | `BrewingStandBlockEntity` | Yes | `getBrewingTime`, `getFuelLevel` | No | Timers | L | P2 |
| Beehive bee count | Honey only | `BeehiveBlockEntity.stored` | Yes | `getEntityCount()` | No | Public | L | P2 |
| Comparator output | Mode, powered | `ComparatorBlockEntity.output` | Yes | Not in API (Unverified) | Likely | Public | L | P3 |
| Zombie villager conversion time | "Converting" flag (candidate) | `villagerConversionTime` | Yes | `getConversionTime()` (Unverified) | No | Public | L | P3 |
| Container inventory summary | None | Inventories | Yes | Yes | No | **Sensitive** | H | Deferred, deny by default |
| Status effects of other entities | Particles | Effects map | Yes | Yes | No | Public/identity | M | P3 |

Not worthwhile now: command block contents (operator data), item frames and
armor stands (already synced), chiseled bookshelf titles (low value).

## 15. Distribution and versioning

- Artifacts after approval: `unified-server-fabric` (Fabric mod,
  `environment: "*"`), `unified-server-paper` (Paper plugin). The protocol
  library is nested (Loom `include` / shaded) into both and into QoL; it is
  never a separate download.
- QoL keeps working alone; it gains only the client half of the protocol.
- Protocol version is independent of artifact versions; compatibility is by
  negotiated protocol range and per-provider schema versions (spec §2), so
  patch releases on either side interoperate.
- Tags: `server-fabric/v…`, `server-paper/v…`, `protocol/v…` (if released
  separately) following the [versioning policy](../development/versioning.md).
- `dist/` and CI: unchanged until SC2 is approved; then each new module gets
  its own workflow and is added to `syncDist` explicitly (Q-SC8).
- A Paper install needs only the Paper JAR (no Fabric Loader); the Fabric
  mod needs no Paper classes.

## 16. Recommendation and rejected approaches

**Recommended [Proposed]:**

1. Alternative **D** (shared protocol + adapters), built **Fabric first**:
   `libs/protocol` (pure Java, no Minecraft or loader classes) and
   `mods/server` (Fabric companion), then `plugins/paper` (Paper adapter).
   Paths and names in the [architecture document](../architecture/unified-server-companion.md).
2. The Fabric companion is `environment: "*"` so it also serves the
   **integrated server** when present in the client's mods folder; whether
   QoL nests it (singleplayer works out of the box) or players install it
   separately is Q-SC4 (decided: installed separately in V1).
3. Communication: **hybrid request/response** with client TTL, client-
   observed invalidation and absolute tick values; conditional revisions in
   the protocol but optional for the MVP.
4. MVP providers: trial spawner exact cooldown, horse-family owner, offline
   owner names; vault "already unlocked by you" if the PO agrees (Q-SC5;
   decided: deferred beyond the MVP).
5. Server policy configuration owned by the companion, not by Unified
   Settings (§17 of the architecture document): Settings is client-only.

**Rejected:**

- Dual-sided QoL (§6).
- Paper-only (no singleplayer, against the Fabric preference).
- Continuous push and subscriptions in V1 (§9).
- Hash-first validation (§10.1).
- Reading integrated-server objects from the client (bypasses the boundary
  and behaves differently from multiplayer).
- Implementing or copying Jade's protocol, or answering Jade clients.
- Any web profile lookup on the server for names.

## 17. Roadmap and benchmark plan

Refined milestone order [Proposed] (the brief's SC3 merges into SC2: an
integrated server is a Fabric server in the same process, so one
implementation covers both and both are tested together):

| Milestone | Scope | Exit criteria |
| --- | --- | --- |
| SC0 | This discovery and specification | PO approval of Q-SC1 to Q-SC4 at least (done 2026-12-03) |
| SC1 | `libs/protocol`: codecs, limits, handshake state machine, rate limiter, revision helper; pure unit tests incl. fuzzing of malformed frames | All frames round-trip; oversize and unknown frames rejected; no Minecraft classes on the classpath |
| SC2 | Fabric companion PoC with **one** provider (trial spawner cooldown), dedicated and integrated server; QoL client integration behind a client setting, default per Q-SC9 | Vanilla client unaffected; QoL without companion unchanged; game test on integrated server; dedicated-server smoke test |
| SC3 | Benchmarks and security hardening on Fabric (moved before Paper so Paper copies proven limits) | Budgets of §11.2 met with the load cases below; fuzz and abuse tests pass |
| SC4 | Paper adapter, same protocol | Fabric client ↔ Paper 26.3 test server works; vanilla client on Paper unaffected; plugin disable cleans up |
| SC5 | Remaining MVP providers (horse owner, offline names, vault), one at a time | Each with unit, game and manual tests |
| SC6 | Mixed-population validation and release readiness | Manual QA on the PO's test servers; docs; CI |

Benchmark and test plan (for SC3/SC6; targets, not results):

| Case | Setup | Metrics |
| --- | --- | --- |
| 1, 10, 30 players with Unified | Fabric dedicated server; simulated clients through Fabric's fake-player API plus direct handler invocation for load, and 1–2 real clients for end to end | MSPT (spark), companion time per tick (counter + JFR events), requests/s, `BUSY` rate, bytes/s |
| 100 players, 10 with Unified | Same | Per-tick time of non-participants must be zero; join cost |
| 100 players, none with Unified | Same | Baseline equality with the companion absent (within noise) |
| Rapid target switching | 20 target changes/s per client | Rate limiter behavior; client shows only current target |
| Repeated same target | Cached on client | Queries per minute per target |
| Many block entities | 10 000 trial spawners/furnaces loaded | No scans: cost independent of count |
| Chunk unloads, dimension changes | Scripted | No leaks (heap after 1 h), no errors |
| Lag and backpressure | Artificial 100 ms ticks | `BUSY` instead of tick growth |

Tools: spark (`/spark profiler`, `/spark tps`), JFR with allocation
profiling, JMH for codec microbenchmarks (only if SC1 shows a need; JMH is a
new dependency to approve).

## 18. Open Product Owner decisions

Decided by the PO on 2026-12-03 in the brief "SC1: Optional Server Protocol
Foundation". The approvals do not authorize SC2–SC6.

- **Q-SC1 [Approved 2026-12-03]** Optional server-side components are
  allowed in the monorepo. QoL remains client-side and independent; AGENTS.md
  *Client-side only* now reads accordingly.
- **Q-SC2 [Approved 2026-12-03]** A second shared library, `libs/protocol`
  (plain Java). It exists since SC1.
- **Q-SC3 [Approved 2026-12-03]** Separate Fabric and Paper server adapters
  sharing one protocol; Fabric first.
- **Q-SC4 [Approved 2026-12-03, revised 2026-12-11]** The companion is
  **not** bundled into QoL in V1. Singleplayer users may install the Fabric
  companion separately; integrated-server convenience is revisited later.
  **Revised by the PO on 2026-12-11 (SC8):** Unified Client alone provides
  authoritative data from its own integrated server, in singleplayer and as
  LAN host (the host only), through the shared core `unified_server_common`;
  Unified Server Fabric stays a separate download for dedicated servers and
  LAN guests ([architecture §14](../architecture/unified-server-companion.md)).
- **Q-SC5 [Approved 2026-12-03]** Vault history ("already unlocked by you")
  is deferred beyond the first MVP.
- **Q-SC6 [Approved 2026-12-03]** Owner identity providers may be enabled by
  default for appropriate non-sensitive information, subject to explicit
  server policy.
- **Q-SC7 [Approved 2026-12-03]** Container contents are excluded from V1.
- **Q-SC8 [Approved 2026-12-03]** Future separately distributed artifacts:
  **Unified Server Fabric** and **Unified Server Paper**.
- **Q-SC9 [Approved 2026-12-03]** The client may automatically use
  negotiated capabilities when its relevant feature is enabled, respecting
  user preferences.
- **Q-SC10 [Approved 2026-12-03]** Integrated servers initially use the same
  request budgets as dedicated servers (no singleplayer-owner exemption,
  unlike Jade).
- **Q-SC11 [Approved 2026-12-03]** Server-specific **JSON** configuration,
  separate from Unified Settings.
- **Q-SC12 [Approved 2026-12-03]** The Paper API is an approved dependency
  of the future Paper module, `compileOnly`: it is never bundled in the
  plugin artifact.
- **SC3 decisions [Approved 2026-12-03]** (PO, SC3 brief): the Minecraft
  EULA is accepted only by the user, by hand; server companions are
  collected in `dist/server/`; the 0.5 ms/tick budget stays until
  measurements justify a change; rate-limited warnings may name the player,
  never payloads, provider results or other personal information.
- **Q-SC13 [Approved 2026-12-03]** Refusing frames (`BUSY`, malformed,
  ignored) cost about 0.5–1 µs each outside the time budget, so a flood of
  800 frames per tick took up to 2.5 ms per tick (SC3). The PO approved
  dropping excessive or abusive frames silently when needed to protect
  server performance (SC3.1 brief). Implemented in SC3.1: early admission
  before decoding, one `BUSY` or `FAILURE` per quiet window, silent drops
  otherwise ([protocol §7.1](../specifications/unified-server-protocol-v1.md#71-admission-and-silent-drops-approved-2026-12-03-q-sc13),
  [architecture §10](../architecture/unified-server-companion.md#10-sc31-overload-hardening-2026-12-03)).
