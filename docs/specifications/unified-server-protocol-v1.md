# Specification: Unified server protocol V1

Status: **[Proposed]** in full (2026-12-03); not implemented. Context:
[discovery](../discovery/unified-server-companion.md) and
[architecture](../architecture/unified-server-companion.md). Open details
are marked **[Open]**.

## 1. Transport

- One custom payload channel: **`unified:companion`** [Proposed]. Valid as a
  Fabric `Identifier` and as a Paper plugin channel (`[a-z0-9/._-]` with a
  colon).
- Each payload carries one **frame**: `u8 type` followed by the type's
  fields. One frame per payload; no fragmentation.
- Encodings (identical through Fabric `StreamCodec`s over `FriendlyByteBuf`
  and Paper `byte[]`):

| Type | Encoding |
| --- | --- |
| `u8` | 1 byte |
| `varint` | Minecraft VarInt (LEB128, max 5 bytes, signed as two's complement) |
| `i64` | 8 bytes big-endian |
| `uuid` | two `i64`, most significant first |
| `string(n)` | `varint` byte length, UTF-8, at most `n` bytes |
| `list<T>(n)` | `varint` count ≤ `n`, then items |
| `bool` | `u8` 0 or 1 |

  No NBT, `Component`, `ItemStack`, registry holders or
  `RegistryFriendlyByteBuf` features. Identifiers are `string(64)`.
- Size limits: serverbound frame ≤ **256** bytes, clientbound frame ≤
  **4096** bytes [Proposed]. Minecraft's own caps (32 767 serverbound,
  1 048 576 clientbound; Verified in 26.3) are never approached. A frame
  over the limit, with trailing bytes or a failed decode is discarded.

## 2. Versioning and capability negotiation

- `protocol` is a single integer, starting at **1**, independent of artifact
  versions. It changes only when frame layouts change incompatibly.
- Each provider has an `id` (`string(64)`, e.g.
  `unified:trial_spawner_cooldown`) and a `schema` (`varint`). New fields
  get a new schema; servers may answer several schemas.

### Handshake (client-initiated)

1. The client sends `HELLO` only if the server registered the channel
   (Fabric `canSend`). Servers without the companion are never contacted.
2. The server answers `WELCOME`. It never sends anything before `HELLO`.
3. No `WELCOME` within **5 s**: companion absent for this connection; no
   retry until the next join.

| Frame | Dir | Type | Fields |
| --- | --- | --- | --- |
| `HELLO` | C→S | 0x01 | `varint minProtocol`, `varint maxProtocol`, `list<string(64)>(32) wantedProviders` |
| `WELCOME` | S→C | 0x02 | `varint protocol` (chosen, or 0 = `INCOMPATIBLE`), `i64 sessionId` (random), `list<provider>(32)`, `limits` |
| `QUERY` | C→S | 0x10 | see §3 |
| `RESULT` | S→C | 0x11 | see §3 |
| `BUSY` | S→C | 0x12 | `varint requestId`, `varint retryAfterTicks` |
| `INVALIDATE` | S→C | 0x20 | **[Deferred]**, reserved |
| `BYE` | either | 0x7F | no fields; ends the session (optional; disconnect also ends it) |

`provider` = `string(64) id`, `varint schema`, `u8 targetKind` (1 block,
2 entity). `limits` = `varint requestsPerSecond`, `varint burst`,
`varint maxResponseBytes`.

The server announces only providers it supports **and** that its policy
enables **and** that the client asked for. Unknown provider ids in `HELLO`
are ignored. A second `HELLO` in the same connection replaces the session.

## 3. Queries and results

`QUERY` fields:

| Field | Encoding |
| --- | --- |
| `requestId` | `varint`, increasing per session |
| `dimension` | `string(64)` level id |
| `target` | `u8 kind`; block: `i64` packed position + `varint` block state id seen by the client; entity: `varint` network id + `uuid` |
| `providers` | `list<(string(64) id, varint schema, i64 knownRevision)>(8)`; `knownRevision` 0 = none |

`RESULT` fields: `varint requestId`, then
`list<(string(64) id, u8 status, i64 revision, data)>(8)`, where `data` is
present only for status `OK`.

| Status | Code | Meaning | Client action |
| --- | --- | --- | --- |
| `OK` | 0 | Data follows | Show; cache |
| `NOT_MODIFIED` | 1 | Data equals `knownRevision` | Keep cached data; refresh TTL |
| `UNAVAILABLE` | 2 | Target missing, unloaded, wrong type or out of range | Drop cache entry; client-only lines |
| `DENIED` | 3 | Policy or permission refuses | Do not ask again for this target this session |
| `UNSUPPORTED` | 4 | Provider or schema not offered | Do not ask again this session |

Data layouts V1 (schema 1) [Proposed]:

| Provider | Data |
| --- | --- |
| `unified:trial_spawner_cooldown` | `bool coolingDown`, `i64 cooldownEndsAt` (level game time), `i64 serverGameTime` at reading |
| `unified:tame_owner` | `bool known`; if known `uuid owner`, `bool nameKnown`, `string(16) name` if known |
| `unified:vault_rewarded` **[Open, Q-SC5]** | `bool rewardedForYou` (only about the requesting player) |

Time values are absolute ticks of the target's level; the client computes
remaining time from its synced level game time and never receives
countdown text.

## 4. Validation (server, in order)

The first failing step answers without reading target data:

1. Session exists and the provider was negotiated; else `UNSUPPORTED`.
2. Per-player token bucket and global per-tick budget; else `BUSY` (or a
   silent drop when the budget for `BUSY` frames is also spent).
3. `dimension` equals the player's current level; else `UNAVAILABLE`.
4. Block: position loaded without loading (`isLoaded`) and within
   `blockInteractionRange + 1` of the player's eye. Entity: id resolves in
   the player's level, UUID matches, not removed, within
   `entityInteractionRange + 1`. Else `UNAVAILABLE`.
5. Target type matches the provider; else `UNAVAILABLE`.
6. Provider policy and category permission; else `DENIED`.
7. Read data, compute revision; `NOT_MODIFIED` if equal to `knownRevision`.

A matching revision never bypasses steps 1–6.

## 5. Revisions and caching

- `revision` is a 64-bit fingerprint of the provider's primitive fields
  (fixed field order, a fixed mixing function defined in `:libs:protocol`),
  never 0. It is deterministic across platforms, so the Fabric and Paper
  adapters produce the same value for the same data.
- Servers **may** always answer `OK` instead of `NOT_MODIFIED`; MVP
  providers are small enough that this is acceptable.
- Client cache: memory only, at most 256 entries, LRU; key = (`sessionId`,
  dimension, target incl. block state id or entity UUID, provider id,
  schema). Cleared on disconnect, server change and session change.
- TTL per provider (client): trial spawner 10 s, tame owner 60 s, vault 5 s
  [Proposed]. A client-observed synced change of the target (block state,
  tame flag) invalidates immediately.

## 6. Limits

| Limit | Value [Proposed] |
| --- | --- |
| Serverbound frame | 256 bytes |
| Clientbound frame | 4096 bytes |
| Providers per query | 8 |
| Requests per player | 4/s, burst 8 |
| Requests per tick (global) | 64 |
| Companion server time per tick | 500 µs, then `BUSY` |
| Handshake timeout | 5 s |
| Query timeout | 1 s, then that target counts as unavailable for 5 s |
| Client cache | 256 entries |

## 7. Errors, timeouts and cancellation

- Malformed, oversize or unknown frames: discarded and counted. After 32
  in one session the server ends the session silently (no kick).
- Unknown frame types and unknown fields after a known layout are not
  allowed in V1 (strict); additive changes use new frame types or schemas.
- Cancellation is implicit: a new `QUERY` supersedes older ones; the server
  does not track pending queries (each is answered within the tick it is
  handled). The client ignores a `RESULT` whose `requestId` is not the
  latest for the current target generation.
- Disconnect, `BYE`, server stop or plugin disable: all per-session state is
  freed; no persistence.

## 8. Permission boundaries

- Only targets within interaction range in the player's own level; no
  arbitrary positions or UUIDs; never loads chunks.
- Owner names only from the server's local profile cache; no web lookups.
- "Personal" providers answer only about the requesting player.
- Container contents are not part of V1 and not specified (Q-SC7).

## 9. Backward compatibility

- Clients and servers negotiate the highest common `protocol` in
  `[min, max]`; no overlap gives `INCOMPATIBLE` and both sides stay
  client-only silently (one log line each).
- Adding a provider or schema needs no protocol bump.
- Frame type codes and status codes are never reused.

## 10. Acceptance criteria for SC1 (codec library)

- AC-P1: every frame round-trips; encoding matches the tables above byte
  for byte (golden vectors shared by Fabric and Paper tests).
- AC-P2: oversize, truncated, trailing-byte and unknown-type frames are
  rejected without exceptions escaping.
- AC-P3: handshake chooses the highest common protocol; no overlap gives 0.
- AC-P4: token bucket and per-tick budget behave as §6 in pure tests.
- AC-P5: the library compiles and tests without Minecraft, Fabric, Paper or
  Netty on the classpath.
