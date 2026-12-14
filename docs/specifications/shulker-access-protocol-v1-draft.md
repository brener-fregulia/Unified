# Shulker Access protocol extension (Protocol V1), draft

**[Proposed]** SA1 draft (2026-12-14) of the additive Protocol V1
extension approved in principle by Q-SA1 [Approved 2026-12-14, PO]: one
narrowly scoped inventory-write capability.

It follows the conventions of [Protocol V1](unified-server-protocol-v1.md)
and the SC9.2 extension pattern
([administration specification §5](unified-server-administration-v1.md#5-protocol-extensions-sc92)):

- typed frames;
- request ids with replay;
- per-session limits;
- no free text.

Product behaviour and safety rules are in
[Shulker Access V1](../qol/specifications/shulker-access-v1.md) (§5–§8).
Frame ids and codes below are proposals until the PO approves this
draft; vectors are added when it is implemented (SA2).

## 1. Capability and negotiation

- **Extension capability:** `unified:shulker_access`, schema 1. It is
  granted in `WELCOME` like `unified:admin`.
- **Granted only when** the server's policy `providers.shulker_access` is on
  **and** the player holds `unified.shulker_access`. On the integrated host
  it is granted to the owner only (Q-SA4, Q-SA9).
- **Removal:** a provider turned off while the server runs, or a revoked
  permission, is reported through `OFFER_CHANGED` when the client
  negotiated it. Otherwise it takes effect at the next negotiation.
  Requests are checked on every frame either way.
- **Compatibility:** a client without the capability never sends these
  frames. A server without it never receives them: a V1 server answers an
  unknown type as today, and the client never sends without the grant.

## 2. Frames

| Frame | Type | Direction | Fields |
| --- | --- | --- | --- |
| `SA_STATE_REQUEST` | `0x40` | C→S | `varint requestId`, `varint menuToken`, `varint slot` |
| `SA_STATE` | `0x41` | S→C | `varint requestId`, `u8 status`, then on `OK`: `i64 token`, `varint tokenTtlTicks` |
| `SA_ACTION` | `0x42` | C→S | `varint requestId`, `i64 token`, `u8 op`, `u8 inner` (0–26), `varint other`, `u8 amount` |
| `SA_RESULT` | `0x43` | S→C | `varint requestId`, `u8 status`, `u8 detail`, then on `OK`: `i64 nextToken` |

Limits:

- Serverbound frames stay far below the 256-byte limit; the largest is about 30 bytes.
- No `ItemStack`, component, NBT, registry id, block position or text appears in any field.

### 2.1 Fields

- **`menuToken`:** the vanilla `containerId` the client sees. On Paper it
  is the same window id as sent to the client. It is only a hint: the
  server binds tokens to its own menu object and generation, never to
  this number (§3).
- **`slot`:** the raw slot index of the box in the open menu.
- **`op`:**

  | Code | Op |
  | --- | --- |
  | 1 | `EXTRACT` |
  | 2 | `INSERT` |
  | 3 | `SWAP` |
  | 4 | `QUICK_MOVE_OUT` |
  | 5 | `QUICK_MOVE_IN` |

  Codes 6 and above are reserved: 6 for `SORT` (Inventory Sort). Unknown
  ops get `INVALID`.
- **`other`:**
  - 0 means the cursor.
  - n ≥ 1 means raw parent slot n − 1, for `QUICK_MOVE_IN` only.
  - `QUICK_MOVE_OUT` ignores it.
- **`amount`:**

  | Code | Amount |
  | --- | --- |
  | 0 | all |
  | 1 | one |
  | 2 | half (rounded up, vanilla) |

  The server computes exact counts; the client never sends a count.

### 2.2 Statuses (`SA_STATE`, `SA_RESULT`)

| Status | Code | Meaning |
| --- | --- | --- |
| `OK` | 0 | Applied (or token issued) |
| `DENIED` | 1 | No permission, policy off, or a Paper listener cancelled |
| `INVALID` | 2 | Followed by `detail`: 1 frame, 2 slot, 3 op or amount, 4 item not allowed in a box, 5 nothing to move, 6 target full, 7 request id |
| `STALE` | 3 | The token or the state it is bound to changed; nothing was written |
| `BUSY` | 4 | Rate limit |
| `UNAVAILABLE` | 5 | Not offered now (provider off), or an apply failure that was rolled back |

## 3. Tokens

- **Value:** a random non-zero 63-bit value issued by the server. It
  carries no information. The client stores it opaquely and echoes it.
- **Binding** (server side, all must match):
  - the connection and the session id;
  - the menu or view object;
  - the server's menu generation counter (Verified: a vanilla `containerId` is reused after 100 opens);
  - the raw slot;
  - the exact source stack.
- **Lifetime:**
  - 600 ticks (30 s) from issue.
  - **Single use:** an `OK` consumes the token and returns `nextToken` for the same box.
  - It dies when the menu closes, the session ends or the server stops.
- **Bounds:** at most 8 live tokens per player; the oldest is dropped
  first. A token never survives a restart: tokens are kept in memory only
  and never persisted.
- **Acquisition:** the client asks with `SA_STATE_REQUEST` when it opens
  the panel or starts quick access on a box. It asks again after any
  failure and after `nextToken` expires.

## 4. Ordering, idempotency and replay

- **Request ids** increase per session, shared by `SA_STATE_REQUEST` and
  `SA_ACTION`. A lower id that the server no longer remembers is
  `INVALID` (detail 7).
- **One action in flight per box.** The client queues the rest. The server
  processes frames in arrival order on its main thread, one at a time.
- **Replay.** The server remembers the last 16 action request ids per
  session with their results. A repeated id returns the remembered status
  and is **never applied again**.
- **Authorization before replay.** The current authorization is checked
  **before** a remembered result is returned. A revoked player gets
  `DENIED`, not the old `OK` and `nextToken`; the remembered `nextToken`
  is invalidated.

## 5. Rate limits and admission

- **Per-session bucket:** 20 actions per second, burst 64 (Q-SA16,
  proposed). `SA_STATE_REQUEST` counts at half weight.
- **Admission:** the frames pass the existing V1 admission and time
  budget before decoding (protocol §7.1).
- **Floods:** unauthorized frames are dropped silently after the first
  `DENIED` per second.

## 6. Server validation order

The order is the one in [Shulker Access V1 §6](../qol/specifications/shulker-access-v1.md#6-safety-invariants-proposed):

1. authorization;
2. token bindings;
3. parent;
4. source;
5. item rules;
6. plan and conservation;
7. Paper event, then full revalidation;
8. apply with rollback and read-back;
9. broadcast.

The first failure answers and nothing is written.

## 7. Synchronization

- **Contents.** The server never sends item data in these frames. Box
  contents and the cursor reach the client only through vanilla menu
  synchronization (Verified on Fabric and Paper).
- **Order.** `SA_RESULT` and the vanilla updates can arrive in either
  order. The client rules are in Shulker Access V1 §7.
- **Unconfirmed is not successful.** No `SA_RESULT` within 5 s means
  "unknown": the client re-acquires a token and shows vanilla state.

## 8. Not in this extension

- arbitrary slot or component writes;
- item creation;
- remote containers (block positions);
- operations outside the open menu;
- several boxes per request;
- client prediction.

Each would need a new PO decision. `SORT` (op 6) is reserved for the
Inventory Sort redesign and is not part of schema 1.
