# Shulker Access protocol extension (Protocol V1)

**Status.** SA1 draft (2026-12-14), revised and **implemented in SA2**
(2026-12-14) with the PO's protocol safety corrections 1–7 from the SA2
brief. Q-SA1 [Approved 2026-12-14, PO] approved this as an additive
Protocol V1 extension: one narrowly scoped inventory-write capability.
The frame layout, codes and limits below are **[Proposed]** until the PO
reviews SA2. They are implemented in `libs/protocol`
(`unified.protocol.shulker`, `ShulkerDesk`) with byte vectors in
`vectors-v1.txt`.

It follows the conventions of [Protocol V1](unified-server-protocol-v1.md)
and the SC9.2 extension pattern
([administration specification §5](unified-server-administration-v1.md#5-protocol-extensions-sc92)):

- typed frames;
- request ids with replay;
- per-session limits;
- no free text.

Product behaviour is in
[Shulker Access V1](../qol/specifications/shulker-access-v1.md); its safety
rules are in §6 and §7.

## 1. Capability and negotiation

- **Extension capability.** `unified:shulker_access`, schema 1 on the integrated host and [schema 2](#schema-2-approved-2026-12-17-po) on dedicated Fabric. It is
  granted in `WELCOME` like `unified:admin`, and only by an endpoint that
  has an engine attached (`CompanionEndpoint.attachShulkerAccess`).
- **Negotiation is independent** of every provider and of the other
  extensions. Attaching or detaching the engine changes the offer and is
  announced with `OFFER_CHANGED` to clients that declared it. The client
  lists it in `SCHEMAS`, like `unified:admin`.
- **Who is offered it in SA2.** Only Unified Client's integrated host,
  for its owner (Q-SA4, Q-SA9). LAN guests never reach the host's
  receiver. The engine checks ownership on every frame.
  - Unified Server Fabric (SA3) and Paper (SA4) never attach it in SA2.
  - Their policy and permission rules (Shulker Access V1 §8) apply when they do.
- **Without the grant,** an `SA_*` frame from a session counts as
  malformed (V1 failure handling), as for `unified:admin`.
- **Compatibility.** A client without the capability never sends these
  frames, and an older server never offers it.

## 2. Frames

| Frame | Type | Direction | Fields |
| --- | --- | --- | --- |
| `SA_STATE_REQUEST` | `0x40` | C→S | `varint requestId`, `u8 containerId`, `varint stateId`, `u8 slot` |
| `SA_STATE` | `0x41` | S→C | `varint requestId`, `u8 status`, [`u8 detail` if `INVALID`], [`i64 token` if `OK`], `varint stateId` |
| `SA_ACTION` | `0x42` | C→S | `varint requestId`, `i64 token`, `u8 containerId`, `varint stateId`, `i32 cursor`, `u8 op`, `u8 slot`, `u8 inner`, `u8 other`, `u8 amount` |
| `SA_RESULT` | `0x43` | S→C | `varint requestId`, `u8 status`, [`u8 detail` if `INVALID`], [`i64 token` if `OK`], `varint stateId` |

**Limits.**

- The largest frame is 27 bytes.
- No `ItemStack`, component, NBT, registry id, block position, count or text appears in any field.

### 2.1 Fields

- **`containerId`** (0–255): the vanilla id of the menu the player sees.
  It is a check, not an identity: the server binds tokens to its own
  menu **object** (§3).
- **`stateId`** (0–32767): the menu's vanilla state id as the client
  observed it when the player acted (§4.1). In `SA_STATE` and
  `SA_RESULT` it is the server's state id. After `OK` it is the state id
  after the write.
- **`slot`:** the raw menu slot of the box.
- **`cursor`:** the cursor digest the client observed (§4.2).
- **`op`:**

  | Code | Op |
  | --- | --- |
  | 1 | `EXTRACT` |
  | 2 | `INSERT` |
  | 3 | `SWAP` |
  | 4 | `QUICK_MOVE_OUT` |
  | 5 | `QUICK_MOVE_IN` |

  Code 6 is reserved for `SORT` (Inventory Sort); it and higher codes
  are rejected as a malformed frame.
- **`inner`:** an inner slot 0–26, or 255 meaning "the first fitting
  slots". 255 is used by `INSERT` (quick access) and `QUICK_MOVE_IN`,
  which accepts only 255 for all; a single transfer (SA3.4) also names a
  cell.
- **`other`:** the raw parent slot of `QUICK_MOVE_IN`, or the player slot
  of a [single transfer](#sa34-single-item-transfers-approved-2026-12-18-po-q-sa33-1);
  0 otherwise.
- **`amount`:**

  | Code | Amount |
  | --- | --- |
  | 0 | all |
  | 1 | one (`INSERT`; `QUICK_MOVE_OUT` and `QUICK_MOVE_IN` only as a negotiated [single transfer](#sa34-single-item-transfers-approved-2026-12-18-po-q-sa33-1)) |
  | 2 | half, rounded up (`EXTRACT` only) |

  The server computes exact counts.

### 2.2 Statuses

**`FAULT` gives no guarantee about what was written.** A failure may leave partial changes. An ordinary pre-write refusal changes nothing. A verified rollback restores the previous values even though writes occurred. Never retry an uncertain outcome.

| Status | Code | Meaning |
| --- | --- | --- |
| `OK` | 0 | Token issued, or the operation was applied and read back |
| `DENIED` | 1 | Not allowed now: not the owner, a spectator, or the session was disabled by a `FAULT`. Also the answer to a **replay** for a player no longer allowed |
| `INVALID` | 2 | Followed by `detail`: see the table below |
| `STALE` | 3 | The token, the menu, the observed state id or the observed cursor is not the server's now |
| `BUSY` | 4 | Rate limit or global budget; not remembered |
| `UNAVAILABLE` | 5 | No engine attached, or a write failed and its rollback was **proven** by read-back |
| `FAULT` | 6 | A write failed and the restored state could not be proven. The server resent the whole menu and disabled Shulker Access for the session |

`INVALID` details:

| Detail | Meaning |
| --- | --- |
| 1 | Frame |
| 2 | Slot |
| 3 | Op or amount |
| 4 | Item not allowed in a box |
| 5 | Nothing to move: no-ops are refused, so every `OK` changed the state |
| 6 | Target full |
| 7 | Request id |
| 8 | Source is not an accessible box |
| 9 | Unsupported parent |

## 3. Tokens

- **Value.** A random non-zero 64-bit value from `SecureRandom`. It
  carries no information; the client echoes it opaquely.
- **Binding** (correction 1). A token stands for:
  - the session;
  - the menu **object**: a reused vanilla `containerId` (SA1 F2) names a new object, so an old token never matches it (Verified, SA2 R2);
  - the `Slot` object and raw index;
  - the source stack object and semantic copies of all parent slots
    (including the box) and the cursor, checked with `ItemStack.matches`
    at application. These detect post-issue differences only.
- **A token alone authorizes nothing** (correction 2). Every action must
  also carry an observed state id and cursor equal to the server's
  (§4). See the SA3 limits below.
- **Single use.** Any action consumes its token, whatever the outcome.
  `OK` returns a fresh token bound to the written box.
- **Lifetime.**
  - Tokens die with the menu, the session (BYE, disconnect, a new HELLO), detaching the engine, or a server stop.
  - They are never persisted.
  - [Approved 2026-12-16, PO, Q-SA21] At age 600 authoritative server ticks return STALE. Only a new deliberate interaction may request another token after expiry.
- **Bound.** At most 8 live tokens per session; the oldest is forgotten
  first.

## 4. Observation, ordering and completion

### 4.1 State id (slots)

The server calls `broadcastChanges()` first and then requires
`stateId == menu.getStateId()`. Any server-side slot change the client
has not yet received advances the server's state id, so the action is
`STALE`. The state id covers every slot of the menu: the box, the
`QUICK_MOVE_OUT` destinations and the `QUICK_MOVE_IN` source
(correction 1).

A vanilla click the client predicted **correctly** does not advance the
server's state id. The client therefore holds every input on the menu
while a request is in flight. It starts a request only when no other
mouse button is held and no vanilla drag is in progress (Shulker Access
V1 §7). This limits local races but cannot establish remote observation.

### 4.2 Cursor digest

Vanilla sends the cursor (`ClientboundSetCursorItemPacket`) without
advancing the state id (Verified in the 26.3 bytecode of
`ServerPlayer$1.sendCarriedChange`). The action therefore carries a
digest of the observed cursor, and the server compares it with its own
(correction 1).

- **Digest:** an `int` fold of:
  - the item id;
  - the count;
  - vanilla's own per-component hashes (`HashedPatchMap`, the hashes vanilla click packets compare), in component-id order;
  - removed components.
- **Values:** 0 means an empty cursor.
- **Hash generators:**
  - the client uses its connection's generator;
  - the server builds the generator vanilla builds for remote slots (`CRC32C` `HashOps` over the player's registries).
- **Collision:** distinct cursors can have the same fold and state id.
- **Paper (SA4)** must provide an equivalent from the Bukkit API or an approved alternative.

### 4.3 One outstanding mutation per parent menu

Correction 3:

- The client sends at most one request per menu and waits for its completion.
- The server processes frames one at a time on its main thread, in arrival order with vanilla packets.

### 4.4 Completion

Correction 4:

- **Order.** Vanilla's slot and cursor updates for a write are sent **before** `SA_RESULT`, on the same connection.
- **`OK` completes** once the client's menu state id has **reached** the `stateId` in the result, on vanilla's 15-bit wrapping counter.
- **Every `OK` advances the state id,** because a no-op is refused (`INVALID 5`).
- **Refusals complete at once.**
- **Unknown outcome.** No completion within **5 s** makes the outcome unknown. The client:
  - says so;
  - forgets its tokens;
  - shows the server's state;
  - **never retries, resends or replays** the action (correction 5).
- **Late answers.** A result that arrives later is ignored.

### 4.5 Request ids and replay

- Ids increase per connection and are shared by both serverbound frames.
- The server remembers the last 16 answers per session.
- **Order of checks for each frame** (correction 7):
  1. a `FAULT`-disabled session gets `DENIED`;
  2. **current authorization**, so a replay never reaches a player who is no longer allowed;
  3. charge the session bucket including replay and old ids (SA3, 2026-12-16). Over budget gives `BUSY`, which is not remembered;
  4. an identical remembered request gets its remembered answer and is **never applied again**;
  5. a changed request reusing an id or a lower, unremembered id is `INVALID 7`;
  6. then the frame is processed.

## 5. Rate limits and admission

- **Per-session bucket:** 20 frames per second, burst 64 (Q-SA16, initial experimental ceilings).
- **Global budgets:** both serverbound frames first pass the server's global request and time budgets, before decoding, as admin frames do. Over budget, they are decoded only to answer `BUSY`.

## 6. Server order for an action

1. Authorization, bucket and replay (§4.5).
2. Token lookup and consumption.
3. Menu identity:
   - the same menu object;
   - `containerId`;
   - the slot object;
   - `stillValid`.
4. `broadcastChanges()`, then the observed state id and cursor digest.
5. Source: the same box copy; one accessible box (Shulker Access V1 §6).
6. Plan with the shared planner. Refusals are `INVALID`.
7. Conservation and limits over every place the plan touches.
8. Resolve physical addresses, reject aliases and unknown storage, prepare the dirty state and revalidate.
9. Publish preallocated references and check the resulting references inside the controlled boundary. On abort restore the original references before exposing any result.
10. Notify storage and call `broadcastChanges()`. Schema 2 also sends a full sync. After observable commit, failure means `FAULT`, best-effort resync and session disable. Never restore an observable transfer.
11. On success return `OK` with the new state id and a fresh revision.

## 7. Not in this extension

- arbitrary slot or component writes;
- item creation;
- remote containers (block positions);
- operations outside the open menu;
- several boxes per request;
- client prediction.

Each would need a new PO decision. `SORT` (op 6) is reserved for the
Inventory Sort redesign and is not part of schema 1.

## SA3 dedicated observation [Approved direction, PO 2026-12-16]

Dedicated writes require an additional negotiated observation schema under
V1. Older peers and unknown schemas retain read-only behavior. See the schema 2 implementation below.

Order a fresh server revision after a complete vanilla synchronization.
Bind it to the connection, session, open menu generation, source slot and
stack identity, full semantic slot copies and carried stack. Invalidate
on any relevant change, including predicted clicks without state advance,
source replacement, menu transitions, permission loss and disconnect.
Recheck the authoritative snapshot and revision at issue and application.
Require a fresh deliberate action after invalidation. An observation
response cannot authorize automatic replay of an earlier intent.

Schema 1 cannot establish this. The 15-bit counter repeats after 32768
increments, predicted updates can leave it unchanged and cursor-only
updates need no increment. Equality of two 32-bit folds does not establish
equality of any individual field. A snapshot at issuance alone cannot
detect a change before issuance or a delayed gesture against a reused
counter. Neither revision nor digest proves rendering by an untrusted peer.
The server must always derive the operation from its own state.

### Observable changes [Approved 2026-12-17, PO]

Invalidate revisions on relevant observable changes. An internal operation
that reverts before observation and leaves the exact relevant semantics
and identities unchanged need not invalidate (including the failed hopper
transfer in the SA3 audit). Source replacement, menu generation changes,
permission revocation and disconnect still invalidate. Recheck the live
authoritative snapshot at issue and action. The planner uses those exact
values, so a transient non-observable change cannot redirect the operation
or alter conservation. Neither counter nor digest proves equality.

### Schema 2 [Approved 2026-12-17, PO]

Dedicated Fabric offers schema 2 of `unified:shulker_access` only to
authorized clients when enabled. Explicit SCHEMAS declaration is required
before use. No new frame layout. The nonzero opaque token in SA_STATE
and SA_RESULT doubles as the single-use server observation revision.
Send a complete vanilla menu sync before issuing either revision. Bind the
revision to that connection, session, menu generation, source reference,
physical storage and complete semantic snapshot. A request for observation
never dispatches a pending mutation on its reply. The next action requires
a deliberate gesture. Replay of an expired observation cannot refresh it.
Invalidate on menu close/init, relevant visible changes, revocation or
disconnect. Preserve existing expiry, rate limits and replay high-water mark.
Schema 1 remains for the integrated host. A remote peer with no common
schema keeps Preview. An observation establishes packet order and an
authoritative target, never what the remote player rendered.

## SA3.4 single-item transfers [Approved 2026-12-18, PO, Q-SA33-1]

The PO approved extending Protocol V1 with negotiated single-item
transfers between a box's contents and the player's inventory, for
Mouse Tweaks' wheel (Q-SA33-1). The approval does not weaken any safety
rule above. Implemented 2026-12-18.

### Capability

- **`unified:shulker_single_transfer`**, schema 1, an extension capability
  of its own next to `unified:shulker_access`. It is not a new protocol
  version and not a new `unified:shulker_access` schema: schemas 1 and 2
  and their grants are unchanged.
- **Offered** in `WELCOME` only when Shulker Access is offered and the
  attached engine supports it (`ShulkerDesk.Backend.singleTransfers()`).
  `ShulkerEngine` (integrated host and Unified Server Fabric) does.
  Unified Server Paper has no Shulker Access before SA4 and never offers it.
- **Used** only after the client declares it in `SCHEMAS` (V1 E3).
  Unified Client declares it from SA3.4 on.
- **No new frame or field.** A single transfer is an `SA_ACTION` with
  `amount` 1 (one) on op 4 or 5, which earlier codecs rejected as
  malformed. Nothing is ever sent with that meaning before both sides
  agreed on it.

### Encoding

| Op | `inner` | `other` | `amount` | Meaning |
| --- | --- | --- | --- | --- |
| 4 `QUICK_MOVE_OUT` | the cell 0–26 | a player storage slot of the menu | 1 | one item from the cell into that slot |
| 5 `QUICK_MOVE_IN` | a cell 0–26, or 255 | a player storage slot of the menu | 1 | one item from that slot into the cell, or into the first fitting cell |

- **Codec.**
  - `other` must be nonzero and differ from `slot`.
  - op 4 with 255 is malformed.
  - Existing rules are unchanged: op 4 with `amount` 0 needs `other` 0; op 5 with `amount` 0 needs 255.
- **The server validates every endpoint on its own state:**
  - `other` must be a slot of the open menu holding the player's own main inventory or hotbar (container slots 0–35); never the parent, the box's own slot, armor, offhand or crafting slots;
  - it must allow modification by the player;
  - for op 5 it must allow pickup.
  - Otherwise: `INVALID` 2 (slot).
- **Planner** (`ShulkerPlanner.transferOne`). Exactly one item moves, keeping every component.
  - The destination must be empty and accept it, or hold the same item and components with room under the smaller of the slot's limit and the stack's maximum.
  - Into the box: `mayEnterBox` applies.
  - Refusals: 5 nothing, 4 not allowed, 2 slot, 6 full.
  - The cursor is never touched.
  - Conservation, limits and the parent-change check are those of every other op.
- **Refusal without negotiation.**
  - A single transfer from a session that did not declare the capability, or to an engine that does not support it, is answered `INVALID` 3 (op).
  - It still consumes the token (§3) and counts as a refused frame.
  - Older servers reject the frame as malformed before any state is read.
- **Rate limits, budgets, replay and expiry** are those of every `SA_ACTION` (§4, §5). Each step is one request; there is no batch.

### Vectors

`vectors-v1.txt` adds the following.

- **Valid:**
  - `sa_action_single_in` (op 5, 255, ONE);
  - `sa_action_single_in_cell` (op 5, cell 4);
  - `sa_action_single_out` (op 4, cell 4).
- **Invalid:**
  - `sa_single_out_no_destination` (other 0);
  - `sa_single_out_auto` (op 4 with 255);
  - `sa_single_out_to_box` and `sa_single_in_self` (other equals slot).

The former invalid `sa_quick_in_partial` is now the valid
`sa_action_single_in`. Its validity depends on the negotiation above,
checked by `ShulkerDeskTest`.

### Compatibility matrix

| Client \ Server | No companion (vanilla, Fabric without Unified Server) | Paper (Unified Server Paper, before SA4) | Unified Server Fabric before SA3.4 | Unified Server Fabric / integrated host SA3.4 |
| --- | --- | --- | --- | --- |
| Unified Client before SA3 (schema 1 only) | No session or no Shulker Access; Preview | No Shulker Access; Preview | Dedicated: no common schema, no access; Preview | Dedicated: no common schema, no access; Preview. Integrated: schema 1, no single transfers |
| Unified Client SA3–SA3.3 | Preview only | Preview only, no tab | Schema 2; tabs; the wheel refused | Schema 2 (dedicated) or 1 (integrated); tabs; the extension is offered but not declared, so never used; the wheel refused |
| Unified Client SA3.4 | Preview only, no tab; every interaction vanilla | Preview only, no tab | Schema 2; tabs; the extension not offered, so the wheel refused with the lock notice | Schema 2 or 1 plus single transfers; the wheel moves one item per step |

Inventory Tabs availability depends only on interactive Shulker Access
(SA3.3), never on this optional extension.

### Gesture scheduling (Q-SA33-2) [Approved direction 2026-12-18, PO; reading below Proposed]

The PO decided that silently skipping a gesture's steps is not the final
behavior. The gesture should preserve the user's intent when the operation
can later be validated and executed safely, and never replay stale slot
references, observations or requests. When continuing is unsafe it should
stop with contextual feedback.

Unified Client therefore keeps a gesture's **intents** (which cell, which
player slot, which item), not constructed requests.

- **Each request is built when its step runs:**
  - from the state the client shows then;
  - under a revision issued for exactly that state.
- **A fresh observation is asked for when needed:**
  - when the client holds no revision for the box;
  - when the menu moved past the client's last own answer (a vanilla click of the gesture, a server update of a player slot, another source);
  - the step's request is built only after the observation answered.
- **The schema 2 sentence.** "A request for observation never dispatches a pending mutation on its reply. The next action requires a deliberate gesture."
  - The reading is that an intent the player expressed in the same gesture still counts as deliberate.
  - It is rebuilt from scratch after the observation, never re-aimed or replayed.
  - **[Proposed] This reading needs the PO's confirmation.** Without it, the earlier SA3.3 behavior (such steps skipped) is the fallback.

### Proposals for the remaining vanilla interactions [Proposed, not implemented]

Interaction parity needs three operations that V1 cannot express safely
today. Until the PO approves them, those inputs over a shown box are
refused with the lock notice and change nothing.

1. **`SWAP_PLAYER`** (op 7). Swaps a cell with a hotbar slot 0–8 or the offhand: `inner` the cell, `other` the menu slot or an offhand marker.
   - One token, an atomic exchange, both stacks' components kept.
   - `mayEnterBox` applies to the incoming stack.
   - Covers the number keys and the offhand key.
2. **`DROP`** (op 8). Drops one (amount 1) or all (amount 0) of a cell into the world, as vanilla's drop key does from a slot.
   - The server spawns the item entity.
   - Its conservation check would include that entity.
   - The client checks it in acceptance through the world's item entities.
3. **`SPREAD`.** Vanilla's left drag splits the cursor evenly over several slots.
   - It must be one atomic operation over a set of cells, otherwise an interrupted sequence would leave a different split than the player drew.
   - A 27-cell set does not fit the 27-byte `SA_ACTION` layout (a 4-byte cell mask would make 31 bytes).
   - So it needs either a new frame (`SA_SPREAD`, `0x44`) or a larger action layout. Both are protocol decisions for the PO.

Each would be offered as its own negotiated capability, like the single
transfer, so older peers never misinterpret it.
