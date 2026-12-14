# Specification: Unified server protocol V1

Status: the wire contract below is **[Approved 2026-12-03]** (Q-SC1 to Q-SC12,
recorded in the [discovery §18](../discovery/unified-server-companion.md#18-open-product-owner-decisions))
and its codec is **implemented in SC1** (2026-12-03) as the plain-Java
library `:libs:protocol`. **SC2 (2026-12-03)** uses it on Fabric: Unified
Server Fabric (`mods/server`) and Unified: QoL speak it, with one capability,
`unified:trial_spawner_cooldown` (§13). **SC3 (2026-12-03)** measured and
hardened the Fabric side without changing the wire contract; **SC3.1**
added early admission and silent drops (§7.1, Q-SC13), which change when
the server replies but not the frames
([architecture §9](../architecture/unified-server-companion.md#9-sc3-validation-fabric-2026-12-03)).
**SC4 (2026-12-03)** adds Unified Server Paper (`plugins/paper`) with the
same frames, limits and admission, through the shared
`CompanionEndpoint`; no wire change (§1.2). Further providers are SC5. Values marked **[Proposed]** may still be
tuned by SC3 measurements.

Context: [discovery](../discovery/unified-server-companion.md),
[architecture](../architecture/unified-server-companion.md).

## 1. Transport

- One custom payload channel: **`unified:companion`**
  (`ProtocolLimits.CHANNEL`). Valid as a Fabric identifier and as a Paper
  plugin channel (`[a-z0-9/._-]` with a colon).
- Each payload carries exactly one **frame**: `u8 type` followed by that
  type's fields and nothing else (trailing bytes are rejected). No
  fragmentation, no Java or Kotlin serialization, no NBT, `Component`,
  `ItemStack` or registry-aware types. Adapters pass the payload bytes to
  `Codec` unchanged.
- Primitive encodings (`WireWriter` / `WireReader`), identical to
  Minecraft's `FriendlyByteBuf` for the same types, so a Fabric payload and a
  Paper `byte[]` are the same bytes:

| Type | Encoding | Decoder rules |
| --- | --- | --- |
| `u8` | 1 byte | — |
| `bool` | `u8` | 0 or 1 only |
| `varint` | Minecraft VarInt, 1–5 bytes | non-negative, minimal (no overlong forms), ≤ 5 bytes |
| `i32`, `i64` | big-endian two's complement | — |
| `uuid` | `i64` most significant, `i64` least significant | nil rejected where a UUID identifies an entity |
| `string(n)` | `varint` byte length, UTF-8 | length ≤ `n` and ≤ bytes remaining **before** allocation; invalid UTF-8 rejected |
| `id` | `string(64)` holding `namespace:path` | namespace `[a-z0-9_.-]+`, path `[a-z0-9_.-/]+`, total ≤ 64 bytes, explicit namespace |
| `list<T>(n)` | `varint` count, items | count ≤ `n` and ≤ remaining bytes ÷ smallest item size **before** allocation |
| `revision` | `bool present`, then `i64` if present | see §5 |
| `bytes(n)` | `varint` length, raw bytes | as `string(n)` |

## 2. Limits

| Limit | Value | Notes |
| --- | --- | --- |
| Serverbound frame | 256 bytes | Minecraft allows 32 767; the worst valid `QUERY` is 239 bytes (tested) |
| Clientbound frame | 4096 bytes | Minecraft and Paper allow 1 048 576; the worst valid `RESULT` and `WELCOME` fit (tested) |
| Capabilities per `WELCOME` | 32 | |
| Items per `QUERY` / answers per `RESULT` | 8 | |
| Data per answer | 448 bytes | eight full answers fit in one clientbound frame |
| Busy hint | ≤ 60 000 ms | |
| Block coordinates | \|x\|, \|z\| ≤ 30 000 000; −2048 ≤ y ≤ 2047 | world border and packed block position range |

Size limits are checked by the codec itself, never left to the transport.

## 3. Frames

Type codes are stable and never reused. Unknown codes, including the
reserved `0x20`, are rejected as `UNKNOWN_TYPE`. A frame received from the
wrong direction is rejected as `WRONG_DIRECTION`.

| Frame | Code | Direction | Fields |
| --- | --- | --- | --- |
| `HELLO` | `0x01` | C→S | `varint minProtocol`, `varint maxProtocol` (1 ≤ min ≤ max) |
| `WELCOME` | `0x02` | S→C | `varint protocol` (≥ 1), `i64 sessionId` (≠ 0), `list<grant>(32)`, `varint requestsPerSecond` (1–20), `varint burst` (1–64), `varint maxQueryItems` (1–8) |
| `VERSION_MISMATCH` | `0x03` | S→C | `varint serverMinProtocol`, `varint serverMaxProtocol` |
| `QUERY` | `0x10` | C→S | `varint requestId` (≥ 1), `id dimension`, `target`, `list<item>(8)` (≥ 1, unique grant indexes) |
| `RESULT` | `0x11` | S→C | `varint requestId` (≥ 1), `list<answer>(8)` (unique grant indexes) |
| `BUSY` | `0x12` | S→C | `varint requestId` (≥ 1), `varint retryAfterMillis` (≤ 60 000) |
| `FAILURE` | `0x13` | S→C | `varint requestId` (0 = not tied to a query), `u8 code` |
| `BYE` | `0x7F` | both | none |
| `INVALIDATE` | `0x20` | — | **[Deferred]**, reserved, rejected in V1 |

Structures:

- `grant` = `id capability`, `varint schema` (≥ 1), `u8 targetKind`
  (1 block, 2 entity). A grant's **index** is its position in the
  `WELCOME` list; queries and results refer to capabilities by that index,
  which keeps every client frame under 256 bytes.
- `target` = `u8 kind`, then for a block `i32 x`, `i32 y`, `i32 z`,
  `id blockType`; for an entity `varint networkId`, `uuid` (not nil),
  `id entityType`.
- `item` = `varint grantIndex` (< 32), `revision known`.
- `answer` = `varint grantIndex`, `u8 status`; only when status is `OK`:
  `revision`, `bytes(448) data`.
- `FAILURE` codes: `1 MALFORMED` (a frame of this session failed to
  decode; further frames in the next 250 ms are dropped unread, §7.1), `2 NOT_NEGOTIATED` (no or closed session: stop querying until the
  next join), `3 INTERNAL`. No free text crosses the wire.

| Status | Code | Meaning | Client action |
| --- | --- | --- | --- |
| `OK` | 0 | Data (and optional revision) follow | Show; may cache |
| `NOT_MODIFIED` | 1 | Data equals the client's known revision | Keep its data; refresh its age |
| `UNAVAILABLE` | 2 | Target missing, unloaded, replaced, out of reach, of another type, or the provider has nothing | Client-only lines |
| `DENIED` | 3 | Server policy or permission refuses | Do not ask again for this target this session |
| `UNSUPPORTED` | 4 | Grant index not negotiated, or no longer offered (a provider turned off while the server runs, SC9.1) | Do not ask again this session |

Provider data layouts belong to each capability's schema and are specified
with the provider (SC5). The identifiers in `Capabilities` are
`unified:trial_spawner_cooldown` (§13), `unified:shulker_summary` (§15) and
`unified:entity_owner` (§16). The earlier reservations `unified:tame_owner`
and `unified:owner_name` never had a provider and are **retired**
[Approved 2026-12-13, TI-D2 D1]: one entity-targeted capability replaces
them, so no UUID-keyed name lookup can exist. A peer that still lists a
retired id simply finds it not granted (additive, §4).

## 4. Capability negotiation

1. The client sends `HELLO` only when the server registered the channel
   (Fabric `canSend`, Paper's `minecraft:register`). A server without the
   companion is never contacted; a vanilla client is never asked to
   negotiate.
2. The server answers with `WELCOME` (the highest protocol both ranges
   contain) or `VERSION_MISMATCH` (no overlap). It never sends anything
   before a `HELLO`, and a player without a session gets no reply to any
   other frame.
3. `WELCOME` advertises **every capability the server's policy enables**,
   with the schema it answers. The client keeps only those it implements
   with the same schema (`ClientSession`); unknown ids and other schemas are
   ignored. Using a usable capability remains the client's choice (its
   feature settings, Q-SC9).
4. No `WELCOME` within 5 s, a `VERSION_MISMATCH`, or a `WELCOME` outside the
   client's range: no companion for this connection; no retry until the
   next join (`ClientHandshake`).
5. A second `HELLO` replaces the session. `BYE`, disconnect, server stop or
   plugin disable end it. `NOT_NEGOTIATED` tells the client to stop.

Change from the SC0 proposal: `HELLO` no longer lists wanted capabilities;
the server advertises its enabled set and the client filters. This keeps
`HELLO` at 3 bytes and needs no client-side size planning.

## 5. Revisions (conditional requests)

- A revision is an **opaque provider-defined `i64`** or absent. The protocol
  only compares for equality; it is not a hash the protocol computes, and
  no provider is required to supply one. Small providers simply always
  answer `OK` with data.
- A client may send the revision of data it holds; the server answers
  `NOT_MODIFIED` only when the provider's current revision is present and
  equal. An absent revision never matches.
- **Lifecycle:** a revision is meaningful only within one session, one
  target identity and one capability schema. Clients must discard it on
  disconnect, session change, dimension change, target change or schema
  change. Servers keep no revision state in V1.
- **Limitations:** equal revisions say nothing about authorization or
  about anything the provider did not fingerprint; servers that cannot
  produce a stable revision answer full data.
- **Authorization first:** the server runs steps 1–8 of §6 before
  extracting and comparing; a refused query answers `DENIED` or
  `UNAVAILABLE`, never `NOT_MODIFIED`.

## 6. Server validation order

Fixed in `ValidationStep` and enforced by `Admission` (steps 1 and 3,
before decoding; §7.1), `ServerInbound` (step 2) and `QueryPipeline`
(steps 4–10). The first failure decides the reply; no provider data is read
before step 9. Since SC3.1 (Q-SC13) steps 1 and 3 run on the frame's first
byte, before the rest is decoded; every admitted frame is still fully
decoded and passes steps 2 and 4–10, so early rejection never skips a check
for a frame that is processed.

| Step | Check | Implemented by | Failure reply |
| --- | --- | --- | --- |
| 1 | Negotiated session (only a `HELLO` is read without one); each grant index granted | library | Dropped without a session; `NOT_NEGOTIATED` for a closed one; `UNSUPPORTED` per item |
| 2 | Frame size and format | library | `FAILURE MALFORMED`, then the session is quiet for 250 ms; closed after 32 |
| 3 | Per-player rate, global per-tick count, per-tick time budget (queries only) | library | One `BUSY`, then the session is quiet until its hint |
| 4 | Dimension is the player's level | adapter (`TargetChecks`) | all `UNAVAILABLE` |
| 5 | Target loaded, **without loading** | adapter | all `UNAVAILABLE` |
| 6 | Within interaction reach | adapter | all `UNAVAILABLE` |
| 7 | Target exists with the expected type; capability suits the target kind | adapter + library | `UNAVAILABLE` |
| 8 | Provider policy and permission | adapter | `DENIED` |
| 9 | Data extraction on the server thread | adapter | `UNAVAILABLE` (also on exception or data over 448 bytes) |
| 10 | Bounded reply | library | — |

Steps 4–9 need the live world and are **not implemented** until SC2 (Fabric)
and SC4 (Paper). Schema validation alone authorizes nothing.

## 7. Rate and time limits

Three separate mechanisms, none of which implies the others:

| Mechanism | Default | Bounds | Class |
| --- | --- | --- | --- |
| Per-player token bucket | 4/s, burst 8 | how often one player may ask | `TokenBucket` |
| Global request count | 64 per server tick | how many queries a tick processes | `RequestBudget` |
| Optional processing time | 0.5 ms per server tick | aggregate measured time | `TimeBudget` |

Counting requests does not bound CPU. The time budget is checked before a
query is admitted and cannot interrupt work in progress, so a tick may
exceed it by one admitted frame's cost (a cold JVM's first frames can take
milliseconds). Since SC3.1 it is charged with the adapter's whole measured
server-thread time for every admitted frame (decoding, validation, reply),
not only query processing. Frames dropped by admission are not charged:
they cost a map lookup and a comparison. Work done by Minecraft, Fabric or
Paper before the adapter's handler runs (network read, packet decoding,
scheduling) and JVM garbage collection are outside every budget.

### 7.1 Admission and silent drops [Approved 2026-12-03, Q-SC13]

The PO approved dropping excessive frames silently to protect the server.
`Admission` decides from the session, the frame's first byte and the
budgets, before decoding:

| Situation | Server behavior |
| --- | --- |
| No session, frame is not a `HELLO` | Dropped: no decoding, reply, state or log |
| `HELLO` within 1 s (20 ticks) of the player's last answered one | Dropped (adapter; the throttle entry is removed on disconnect, not on `BYE`) |
| Session is quiet (see below) | Dropped unread, any type |
| `QUERY`, player's bucket empty | One `BUSY` with the bucket's hint; the session is quiet until then |
| `QUERY`, global request count or time budget spent | One `BUSY` (50 ms); the session is quiet for 50 ms |
| `QUERY` within every limit | Decoded and answered (steps 2, 4–10) |
| Malformed frame in a session | `FAILURE MALFORMED`; quiet for 250 ms; session closed after 32 (no Minecraft disconnect) |
| Disconnect | Session and `HELLO` throttle entry removed |

A *quiet* session's frames are dropped without decoding or reply until the
time it was told (`BUSY` hint) or 250 ms after a `FAILURE`. A client that
honors hints never sends during a quiet window, so normal clients see no
change; a flood costs one reply per window instead of one per frame.
Nothing is queued and no player is punished beyond the window. Identity is
the server's own connection (the player), never a session id from the
frame, so no third party can make the server drop another player's frames.
Clients treat a silent drop as a timeout (§8) and, after `BUSY`, send
nothing to that server until the wait ends, for any target.
All three take the time or tick from the caller (injectable monotonic clock,
adapter tick number): no scheduler, thread or tick hook. Per-player state
exists only for negotiated sessions. Integrated servers use the same values
(Q-SC10).

## 8. Request identity, stale responses and timeouts

- Every `QUERY` has a `requestId`, increasing per session; `RESULT`, `BUSY`
  and `FAILURE` echo it.
- The client pairs each id with a `TargetKey`: session id, dimension, target
  identity (block position **and** block type, or entity network id **and**
  UUID **and** type) and the client's **target generation**, which it bumps
  whenever it starts looking at a target or observes a synced change of it.
- `RequestTracker` classifies a response as `CURRENT` (pending and equal to
  the current key: may be displayed), `STALE` (pending for an earlier key:
  must not be displayed) or `UNKNOWN` (never issued, already answered,
  evicted or timed out: ignored). So equal coordinates alone never make a
  response valid: a replaced block, a reused entity network id with another
  UUID, another dimension or a new session all fail the match.
- At most 8 pending ids; each expires after 1 s, after which the client
  shows client-only lines. Dimension change and disconnect clear everything.
- Cancellation is implicit: a newer query supersedes older ones; the server
  keeps no pending state and answers each query within the call.

## 9. Temporal data

Time-dependent providers send a `TimedSnapshot` inside their data:
`u8 clock`, `i64 referenceTick`, `varint remainingTicks`, `u8 flags`
(bit 0 = frozen; other bits must be 0).

- **Clock** `1 = LEVEL_GAME_TIME`: the target level's game time, advanced
  once per processed server tick and synced to clients
  (`ClientboundSetTimePacket.gameTime`, verified in 26.3). It is not
  wall-clock time and not one of 26.3's world clocks (`WorldClock`, which
  `/time` changes). It is the only clock in V1.
- The client extrapolates with its own synced copy of that clock:
  `remaining − max(0, observed − reference)`, reported as `COUNTING`,
  `ELAPSED` (reached zero: re-query, claim nothing), `FROZEN` (the server's
  clock was frozen at the reading: show the value without counting) or
  `INCONSISTENT` (client clock more than 40 ticks behind the reference).
- It is a **snapshot, not a synchronized timer**; displays must not imply
  otherwise.

| Situation | Behavior |
| --- | --- |
| Integrated server paused | Game time stops on both sides; the estimate stops too |
| Dedicated server lag | Game time advances per processed tick, so the countdown slows with the server, never ends early |
| `/tick freeze` | `FROZEN` flag at reading; if frozen later, the client's clock stops as well |
| Server restart, reconnect | New session: every snapshot is discarded and re-queried |
| Chunk unload | Next query answers `UNAVAILABLE`; the client drops the snapshot when it stops seeing the target |
| `/time set`, `/time add` | Act on world clocks, not game time; no effect |
| Game-time rollback or a different level | `INCONSISTENT`: discard and re-query |

## 10. Backward compatibility

- Negotiation picks the highest common `protocol`; no overlap gives
  `VERSION_MISMATCH` and both sides stay client-only silently.
- Adding a capability or a schema needs no protocol change.
- V1 frames have no optional trailing fields; extensions use new frame
  types, new capabilities or new schemas. Frame type, status, failure,
  target kind and clock codes are never reused.
- **Versioning [Approved 2026-12-11]:** all protocol development before
  the first public release (REL1) stays under Protocol V1; no V2 is
  introduced for compatibility with unpublished development builds. REL1
  fixes the official V1 contract. After REL1, backward-compatible
  extensions may stay within V1, a breaking change needs a new version,
  and multi-version and independent schema negotiation stay
  ([administration specification §6](unified-server-administration-v1.md#6-protocol-versioning-and-compatibility)).
- **SC9.1 (2026-12-11, Q-SC18 [Approved]):** `UNSUPPORTED` also means "no
  longer offered" for a provider turned off while the server runs; a
  policy denial stays `DENIED`. No wire change: frames, codes and vectors
  are unchanged.
- **SC9.2 (2026-12-13, PO brief):** additive V1 extensions implemented:
  `OFFER_CHANGED` (`0x21`), `SCHEMAS` (`0x22`), `ADMIN_REQUEST` (`0x30`)
  and `ADMIN_RESULT` (`0x31`), each negotiated as an extension capability
  (`unified:offer_changed`, `unified:schemas`, `unified:admin`) in the
  `WELCOME` grants. `HELLO`, `WELCOME`, `QUERY` and every V1 code are
  unchanged; a V1 client ignores the extension ids (E3) and is never sent
  an extension frame. Wire details, limits and decisions: the
  [administration specification §5](unified-server-administration-v1.md#5-protocol-extensions-sc92);
  vectors in the SC9.2 section of `vectors-v1.txt`.
- **SA1 (2026-12-14, [Proposed]):** a draft additive extension for Shulker
  Access (`unified:shulker_access`, frames `0x40`–`0x43`), the first
  narrowly scoped inventory-write capability (Q-SA1 [Approved 2026-12-14]):
  [draft](shulker-access-protocol-v1-draft.md). **Implemented in SA2
  (2026-12-14)** for Unified Client's integrated host only; layout and
  codes [Proposed] until the PO reviews SA2; vectors in the SA2 section
  of `vectors-v1.txt`.

### 1.1 Fabric payload and channel discovery (SC2, Verified)

- **SC8.1 (2026-12-11, Verified in bytecode):** the client sends HELLO only
  after it has sent its own channel registration. A Fabric client handles
  the server's `minecraft:register` on the network thread but sends its
  own registration after the JOIN callbacks, and Paper drops plugin
  messages on channels the client has not registered; a HELLO sent from
  JOIN could therefore lose its WELCOME. HELLO now leaves from the first
  client tick after JOIN. Servers should not assume the client's
  registration precedes HELLO (Paper holds the reply until it does). No
  wire change.

- Fabric: one `CustomPacketPayload` per mod holding the frame bytes, with
  `Type<CustomPacketPayload>` on `unified:companion`, registered for
  serverbound and clientbound **play** only if not already registered: in
  singleplayer QoL and the companion run in one process, and whichever
  registers first owns the codec. Readers use the shared
  `unified.protocol.wire.FrameCarrier` interface, never the concrete record.
  The codec writes the frame raw and, when reading, keeps at most
  `MAX_CLIENTBOUND_FRAME + 1` bytes and never throws (a decoding exception
  would disconnect the player); `Codec` then rejects what is invalid.
- Discovery: a client sends `HELLO` only once the server announced
  `unified:companion` with `minecraft:register`. Fabric
  (`fabric-networking-api-v1` 6.4.1) sends it in the play phase when the
  client is ready; Paper 26.3 (`CraftPlayer.sendSupportedChannels`, called
  from `PlayerList.placeNewPlayer`) sends its registered incoming channels
  the same way. QoL therefore checks `ClientPlayNetworking.canSend` at join
  and again when the server registers channels; no handshake change was
  needed.

### 1.2 Paper plugin messaging (SC4)

Verified in the Paper 26.3 build 273 server JAR (bytecode) and the Paper
API; the end-to-end run against a real Paper server is the SC4 network
test (architecture §11).

- The plugin registers `unified:companion` as an incoming and outgoing
  plugin channel. Unknown custom payloads reach Paper as
  `DiscardedPayload` with their raw bytes; `handleCustomPayload` handles
  `minecraft:register`/`unregister` itself and passes everything else to
  `Messenger.dispatchIncomingMessage`, which calls the plugin's listener
  with the same bytes a Fabric server would get: one frame, no length
  prefix. A Paper reply (`Player.sendPluginMessage`) is a clientbound
  custom payload holding the frame raw, which QoL's codec reads like a
  Fabric reply. No adjustment of the protocol was needed.
- Discovery is unchanged: Paper announces every registered incoming
  channel in one `minecraft:register` payload when the player joins
  (`PlayerList.placeNewPlayer` → `CraftPlayer.sendSupportedChannels`,
  channel names separated by `0`), the same format Fabric's
  `RegistrationPayload` reads, so `ClientPlayNetworking.canSend` becomes
  true and QoL sends `HELLO`. No polling and no client change.
- Paper sends a plugin message only to a client that registered the
  channel itself (`CraftPlayer.sendPluginMessage` checks the connection's
  channel set): vanilla clients never receive a frame. A Fabric client
  with QoL announces `unified:companion` with `minecraft:register` once
  its receiver exists.
- Threads: `handleCustomPayload` calls
  `PacketUtils.ensureRunningOnSameThread` before dispatching, so the
  listener runs on the server's main thread with one vanilla task per
  packet, as on Fabric. The plugin rechecks `isPrimaryThread()` and drops
  anything else.
- Sizes: Paper keeps whole serverbound payloads up to Minecraft's custom
  payload limit (32,767 bytes) before the plugin sees them; the plugin
  cannot cap that copy at 257 bytes as Fabric's codec does (§7). Admission
  still reads only the first byte, and `Codec` rejects frames above 256
  bytes. Outgoing frames (at most 4,096 bytes) are far below Paper's
  outgoing limit.

## 11. Interoperability vectors

`libs/protocol/src/test/resources/unified/protocol/vectors-v1.txt` holds
byte-level vectors produced by an encoder written independently of the Java
codec: 14 valid frames and data blocks that must encode and decode exactly,
and 43 invalid ones with the expected rejection reason (SC2 added two valid
and three invalid `unified:trial_spawner_cooldown` data blocks). Fabric and Paper
adapter tests reuse the file.

## 12. Acceptance criteria for SC1

| ID | Criterion | Result 2026-12-03 |
| --- | --- | --- |
| AC-P1 | Every frame round-trips byte for byte against the shared vectors | Passed (`VectorsTest`) |
| AC-P2 | Oversize, truncated, trailing-byte, unknown-type, wrong-direction, bad-enum, bad-id, bad-UUID, bad-target, hostile-length and duplicate frames are rejected; no other exception escapes for random or mutated input | Passed (`VectorsTest`, `WireTest`, `FuzzTest`) |
| AC-P3 | Negotiation picks the highest common version; mismatch, timeout and unknown capabilities degrade to client-only | Passed (`NegotiationTest`) |
| AC-P4 | Token bucket, request budget and time budget behave as §7 with a fake clock | Passed (`RateLimitTest`, `PipelineTest`) |
| AC-P5 | Validation order of §6; a matching revision never bypasses permission | Passed (`PipelineTest`, `InboundTest`) |
| AC-P6 | Late and replaced-target responses are never `CURRENT` | Passed (`RequestTrackerTest`) |
| AC-P7 | The library builds and tests with no Minecraft, Fabric, Paper, Kotlin or Netty dependency | Passed (`runtimeClasspath` empty) |

## 13. Capability `unified:trial_spawner_cooldown`, schema 1 (SC2)

Target kind: block (`minecraft:trial_spawner`). Category: public state.
Implemented in `unified.protocol.capability.TrialSpawnerCooldown`.

| Field | Encoding | Rule |
| --- | --- | --- |
| `cooling_down` | `bool` | the server-side block state is `cooldown` |
| `snapshot` | `TimedSnapshot` (§9), clock `LEVEL_GAME_TIME` | present **only** when `cooling_down`; `remaining` = `max(0, cooldownEndsAt − gameTime)`, `frozen` when the server's ticking is frozen and not stepping |

Nothing else is sent (no cooldown length, configuration, players or mobs).
At most 16 bytes. Revision: `cooldownEndsAt × 2 + frozen` while cooling
down, `−1` otherwise, so it changes exactly when the end tick or the frozen
flag changes (unchanged while the time simply runs). The client never shows
an elapsed or inconsistent snapshot as exact.

## 14. Acceptance criteria for SC2 (Fabric)

| ID | Criterion | Result 2026-12-03 |
| --- | --- | --- |
| AC-S1 | Capability data round-trips against the shared vectors; malformed data rejected | Passed (`VectorsTest`, `TrialSpawnerCooldownTest`) |
| AC-S2 | Negotiation, session lifecycle (HELLO throttle, BYE, disconnect), mismatch | Passed (companion game tests on a headless dedicated game-test server, frames through `CompanionServer.receive`) |
| AC-S3 | Validation order: dimension, loaded chunk without loading, reach, block identity, permission; read-only | Passed (game tests: block entity NBT and block state unchanged, unloaded chunk stays unloaded) |
| AC-S4 | Per-player rate, global per-tick and time budgets; malformed-frame session close isolates one player | Passed (game tests) |
| AC-S5 | End to end over Fabric networking with production JARs | Passed in singleplayer (integrated server, in-memory connection); the dedicated-server real-network run was **not executed** (see Target Info §22.4, SC2-AC-7) |

## 15. Capability `unified:shulker_summary`, schema 1 (SC8)

**[Approved 2026-12-11]** Target kind: block (any Shulker Box, the client
names the exact block). Category: container summary, **off by default on
remote companions** (`providers.shulker_summary`); always answered for an
integrated server's owner. Implemented in
`unified.protocol.capability.ShulkerBoxSummary`. No frame changes.

| Field | Encoding | Rule |
| --- | --- | --- |
| `total_slots` | `u8` | 27 (schema 1 accepts no other size) |
| `used_slots` | `u8` | non-empty slots, 0–27 |
| `total_items` | VarInt | sum of the counts, ≥ `used_slots`, ≤ 1,000,000 |
| `capacity` | VarInt | `⌊Σ min(count ÷ maxStackSize, 1) ÷ 27 × 10 000⌋` with each stack's own limit (a broken limit counts as one full slot); 10,000 **only** when every slot is full; ≥ 1 when not empty |
| `first_item` | `id` | present only when `used_slots > 0`: the item of the first occupied slot (0–26) |
| `same_item` | `bool` | present only when `used_slots > 0`: the predominant item is `first_item` |
| `predominant_item` | `id` | present only when not `same_item`: the kind with the largest total ignoring components, ties to the kind seen first |

All fields are zero and no id is present exactly when the box is empty.
At most 143 bytes. Nothing else is sent: no slot list, per-kind counts,
components, names or NBT.

**Revision:** 64-bit FNV-1a (offset `0xcbf29ce484222325`, prime
`0x100000001b3`) over the encoded data, so it changes exactly when a
presented field changes. Equality only, after authorization (§5): a
denied or unavailable query never answers `NOT_MODIFIED`.

**Provider rules (every platform):** step 7 requires the named block to be
a Shulker Box with its block entity; step 8 (`permitted`) requires the
policy (or the integrated server's owner) and the access the server can
check without side effects: the box's lock, spawn protection and the world
border (Paper: any lock and the spawn radius withhold, conservatively);
step 9 returns no data while a loot table is pending, so loot is never
generated. The box is never opened or modified. Vectors: `shulker_*` in
`vectors-v1.txt`.

## 16. Capability `unified:entity_owner`, schema 1 (TI-O1)

**[Approved 2026-12-13]** ([TI-D2 §5.1, D1–D3](../discovery/target-info-provider-discovery-ti-d2.md#10-product-owner-decisions)).
Target kind: entity (`Target.Entity`: network id, UUID and type). Category:
ownership, **on by default** (`providers.entity_owner`), with names
separately controlled (`providers.entity_owner_names`, on by default).
Implemented in `unified.protocol.capability.EntityOwner`. No frame changes.

Data:

```text
bool    owned
if owned:
  uuid  owner          never nil
  bool  hasName
  if hasName:
    string(16) name    1–16 UTF-8 bytes, not blank
```

`owned` is false for a wild animal or a tamed one without an owner
reference. The revision is the 64-bit FNV-1a of the data (as §15), so an
unchanged owner and name is answered `NOT_MODIFIED`. Client TTL: 60 s.

Server rules, after the common checks of §6 (dimension, loaded, reach,
type, policy):

1. The entity is found **among loaded entities only** (Fabric: the
   player's level by network id; Paper: `World.getEntity(UUID)`), and must
   match the queried UUID, network id and type. Nothing is loaded.
2. Reach is vanilla's entity interaction range plus the usual 1-block
   buffer, measured to the entity's bounding box.
3. Eligible: tamable animals (wolf, cat, parrot, nautilus) and the horse
   family; camels are excluded (always "tamed"). A player, a pig or any
   other entity is `UNAVAILABLE`. Arbitrary UUID lookups do not exist.
4. The name comes from the owner online on that server, then the server's
   own local user cache (Fabric: `Services.nameToIdCache().get(UUID)`;
   Paper: `PlayerProfile.completeFromCache()`). Never a profile service,
   web request, player data file or blocking disk read. With
   `providers.entity_owner_names` off the name is omitted.
5. Read-only: no entity, chunk or world state changes.

Vectors: `entity_owner_*` in `vectors-v1.txt`.

## 17. Capability `unified:block_progress`, schema 1 (TI-B1)

**[Implemented 2026-12-13]** ([TI-D2 §5.2](../discovery/target-info-provider-discovery-ti-d2.md#52-unifiedblock_progress-schema-1-block-target);
D4, D6). Target kind: block. **On by default** (`providers.block_progress`).
Implemented in `unified.protocol.capability.BlockProgress`. No frame
changes. At most 48 bytes.

```text
u8 kind
1 furnace, blast furnace, smoker:
    bool lit; if lit: TS fuel (remaining burn), varint fuel_total (0 = unknown)
    bool cooking; if cooking: TS cook (remaining), varint cook_total (> 0)
2 brewing stand:
    u8 fuel (uses); bool brewing; if brewing: TS brew (remaining), varint brew_total (0 = unknown)
3 beehive, bee nest: u8 occupants, u8 capacity (1..255, occupants <= capacity)
4 comparator: u8 output (0..15)
5 lectern: bool has_book; if has_book: varint page (zero-based), varint pages (page < pages)
```

TS is a `TimedSnapshot` in the level's game time (§9). Cooking is reported
only while lit: unlit progress falls back and is not a countdown. The
revision is the FNV-1a of the data with each snapshot replaced by its end
tick and frozen flag, so an unchanged process is `NOT_MODIFIED` however
old the client's reading. Unknown `kind`: `BAD_ENUM`.

Server rules after §6: loaded block only, exact block type, one of the five
families. Read-only; never items, inventory contents, recipes, book text or
other NBT on the wire. Fabric reads the furnace and brewing counters from
the block entity's in-memory save output (no disk, no Mixin) and the
lectern's page count from the book component's page list size. Paper uses
public API only: furnace `fuel_total` is 0 (unknown) and comparators are
answered `UNAVAILABLE` (D6; corrected in TI-E1: technically unavailable,
not denied by policy). A lit furnace that cannot smelt sends its cook
snapshot frozen (exact on Fabric, partial on Paper); vanilla then resets
its progress, so no cook snapshot follows.

Vectors: `block_progress_*` in `vectors-v1.txt`.

## 18. Capability `unified:entity_timers`, schema 1 (TI-E1)

**[Implemented 2026-12-13]** ([TI-D2 §5.3](../discovery/target-info-provider-discovery-ti-d2.md)).
Target kind: entity. **On by default** (`providers.entity_timers`).

Data: `u8 mask`, then each present field in bit order: bit 0 `grow_up`
TS, bit 1 `breed_cooldown` TS, bit 2 `in_love` TS, bit 3 `conversion` TS
(an upper bound), bit 4 `lay` TS (chicken egg or armadillo scute, by entity
type), bit 5 `restocks_today u8`, bit 6 `age_locked` (flag only), bit 7
reserved (`BAD_VALUE`). TS is the §5 `TimedSnapshot` in level game time; at
most 78 bytes. Revision: FNV-1a with each snapshot replaced by its end tick
(counting) or remaining ticks (frozen) and its frozen flag.

Server rules: loaded entity, network id and UUID match, exact type, an
ageable mob or a zombie villager; never a player. Read-only. Fabric uses
public getters and the entity's in-memory save output for the private
conversion, scute and restock counters. Paper: public API only, no scute
(D6). Vectors: `entity_timers_*`.
