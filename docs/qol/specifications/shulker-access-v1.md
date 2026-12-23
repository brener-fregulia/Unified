# Shulker Access V1

Interactive access to vanilla Shulker Boxes while they stay inside another
inventory, which itself stays open. Applies to Unified Client, the
integrated-server host and Unified Server (Fabric and Paper).

- **Status:** SA1 specification and runtime feasibility (2026-12-14);
  **SA2 implemented** on the integrated host, Fabric 26.3 and 26.4
  (2026-12-14, §17), awaiting PO review.
- **Release:** REL1 candidate within its qualified scope [Approved
  2026-12-23, PO]; SA3 to SA5 are implemented ([SA5](../../qa/sa5.md)).
- **Discovery:** [SA0](../../discovery/shulker-access-sa0.md).
- **Protocol draft:** [Shulker Access protocol extension](../../specifications/shulker-access-protocol-v1-draft.md).
- **Evidence:** [evidence](shulker-access-v1/evidence/) and [screenshots](shulker-access-v1/screenshots/).

The decisions in §1 and the SA2 brief's closures in §15 are
**[Approved 2026-12-14, PO]**. The SA3 brief and PO follow-up
(2026-12-16) supersede the earlier decisions where marked. Other
requirements remain **[Proposed]**. SA2
implements §5–§7 and §10 for the integrated host only, in Unified Client;
SA3 adds the controlled Fabric adapter and dedicated schema 2 under
the [2026-12-17 scope](#controlled-publication-approved-2026-12-17-po).
See [qualification evidence](../../qa/sa3.md#controlled-publication).
SA4 adds Unified Server Paper on Paper 26.3 build 273 through an approved
NMS adapter that reuses the same engine (§9, [SA4 evidence](../../qa/sa4.md)). The SA1
prototypes remain development-only code in `tests/server-runtime` (§14).

Evidence labels:

- **Verified:** observed at run time by the SA1 prototypes.
- **Static:** read from bytecode or API signatures.
- **Inferred:** a conclusion from verified or static facts.
- **Open:** a question for the PO.

## Contents

1. Approved decisions
2. Product requirements
3. Verified platform feasibility matrix
4. Architecture
5. Operations
6. Safety invariants
7. Synchronization and client behaviour
8. Authorization and configuration
9. Paper specifics
10. User interface
11. Future Inventory Sort integration
12. Autonomous acceptance requirements
13. Accessibility and localization
14. SA1 runtime evidence
15. PO decisions
16. Batches SA2–SA5
17. SA2 implementation and acceptance

## 1. Approved decisions [Approved 2026-12-14, PO]

| Id | Decision |
| --- | --- |
| Q-SA1 | One additive Protocol V1 inventory-write capability, narrowly scoped to Shulker Access |
| Q-SA2 | Parents: player inventory, chests, double chests, trapped chests, barrels, Ender Chests |
| Q-SA3 | Hotbar access through the inventory screen only |
| Q-SA4 | On for the singleplayer owner; dedicated-server policy off by default; explicit permissions required |
| Q-SA5 | Server-issued opaque state tokens, not cross-platform hashes |
| Q-SA6 | Paper: a cancellable Unified-specific event, with no synthetic vanilla click events. Protection-plugin limits are documented. All relevant state is revalidated after the listeners run |
| Q-SA7 | No speculative client writes or prediction in V1 |
| Q-SA8 | Future Inventory Sort integration goes through the shared safe-operation infrastructure |
| Q-SA9 | LAN guests are deferred, with an explicit future authorization path kept |
| Q-SA10 | Quick access plus a full 9×3 panel with adaptive placement |

## 2. Product requirements [Approved 2026-12-14, PO]

- Ordinary vanilla Shulker Box items keep every existing component.
- A Shulker Box never enters a Shulker Box, by any operation.
- Vanilla item eligibility and stack limits apply.
- Loot is never generated from an unresolved loot-table box; such a box is not accessible.
- The parent inventory stays open.
- A server without authorization keeps today's read-only Shulker Preview.

Feature id **`shulker_access`** [Proposed], in the Inventory category,
under Unified Client QoL.

## 3. Verified platform feasibility matrix

Runtime results come from the SA1 prototypes, run through the acceptance
runner with frozen production JARs, silent audio, the 30 FPS cap and
HDMI-A-1 placement (§14).

| Capability | Fabric 26.3 (integrated) | Fabric 26.4 (integrated) | Paper 26.3-273 (TCP, Bukkit API only) |
| --- | --- | --- | --- |
| Component round trip of a component-heavy box and contents. Contents include enchantments, name, lore, damage, custom data, repair cost, a bundle with contents, a potion, a 99-stack item, a written book, dyed and trimmed armour, and fireworks. The box itself has a name, lore, rarity and custom data | **Verified** (network codec, save codec, `CONTAINER` rebuild; `ItemStack.matches`) | **Verified** | **Verified** (`serializeAsBytes` and `deserializeBytes`, `ItemContainerContents` rebuild; `ItemStack.equals`) |
| Byte encoding is canonical | **No, Verified:** re-encoding changed the bytes of the box and the sword in 2 of 7 runs | No differences seen in 3 runs; same codec: **Inferred** not canonical | **No, Verified:** box and sword |
| Slot positions kept by the API | Verified | Verified | **Verified** (`contents()` has 27 entries, empties included) |
| Vanilla slot sync after a server-side change of the box in an open parent | **Verified**: the client's copy equals the server's | **Verified** | **Verified**: the client box equals its earlier copy minus the moved stack, every component kept |
| Vanilla cursor sync | **Verified** | **Verified** | **Verified** |
| State id after a write | **Verified**: the server's advances and the client receives it (1→2) | **Verified** | Not exposed by the API (Static) |
| Exact parent and source identification | **Verified**: menu object, generation, `containerId`, slot index, slot stack object | **Verified** | **Verified**: view object (stable while open), open/close generation, raw slot, semantic copy |
| Token lifecycle: single use, other session, expiry, per-player cap 8 | **Verified** | **Verified** | Single use **Verified**; others Inferred (same code shape) |
| Reused vanilla container id does not revive a token | **Verified**: id 1 came back after 100 reopenings; old token STALE | **Verified** | **Verified**: reopened view of the same chest is STALE |
| Source replaced by an identical copy | **Verified** STALE (slot object changed) | **Verified** | **Verified**: still valid. A semantically identical copy cannot be told apart, and that is harmless |
| Source relocated, removed | **Verified** STALE | **Verified** | **Verified** STALE |
| Second viewer changes the box | **Verified** STALE. The change reaches the first client. The second viewer was a second server menu on the same container | **Verified** | **Verified** STALE (change through the block inventory) and synced to the viewer |
| Conservation; rollback on an injected failure between the two writes | **Verified** | **Verified** | **Verified** |
| G7 (no box in a box) | **Verified** DENIED, nothing moved | **Verified** | **Verified** |
| Bundle allowed, with its contents | **Verified** | **Verified** | Inferred |
| Stack limit (`max_stack_size` 99) | **Verified** 60 + 39, 11 left on the cursor | **Verified** | Inferred |
| Loot-table box not eligible, no loot generated | **Verified** | **Verified** | **Verified** (not eligible) |
| Parents | Player inventory and hotbar, chest, double chest (54), barrel, trapped chest, Ender Chest: **Verified** | Same, **Verified** | Chest, barrel, Ender Chest, player inventory (raw 36): **Verified**. Double and trapped chests are Inferred (same Bukkit view types) |
| Cancellable event; listener mutation revalidated | n/a | n/a | **Verified**: cancel gives DENIED with nothing written. A listener that moved the box gives STALE after the event, and only the listener's own move stands |
| Dedicated Fabric server over TCP | Inferred: same server code as integrated; network encoding round trip Verified | Inferred | n/a |
| Two real clients on one chest | Not run (SA3 acceptance) | Not run | Not run; SA4 replaced the prototype (§9) |
| Paper 26.4 | — | — | Blocked: no stable Paper build |

## 4. Architecture [Proposed]

One **server-authoritative operation engine** with two client front ends:
quick access (§10.2) and the 9×3 panel (§10.3).

- **Fabric and the integrated host:** the engine lives in `server/common`.
- **Paper [Approved 2026-12-19, PO, A2]:** the same `server/common` engine through a Paper NMS adapter limited to Shulker Access (§9).
- **Shared code:** a platform-neutral planner (`libs/protocol` or `libs/core`) computes plans and conservation checks.

The parent menu is always the vanilla one. The engine updates the source
box's `CONTAINER` component (copy-on-write) and the cursor or affected
parent slots. Quick extraction may span several destinations. Vanilla menu synchronization carries the
result. There is no second menu, no virtual container and no write-back
container that outlives an operation. This is the dupe class SA0 §5
rejected.

## 5. Operations [Proposed]

Each request is one typed operation, applied in one server-thread call:

| Op | Effect | V1 |
| --- | --- | --- |
| `EXTRACT` | Inner slot → cursor (all, or half when the gesture asks) | Yes (prototype verified "all") |
| `INSERT` | Cursor → inner slot (all or one), merging identical stacks up to the limit | Yes (prototype verified "all", merge and limit) |
| `SWAP` | Cursor ↔ inner slot (cursor item eligible) | Yes |
| `QUICK_MOVE_OUT` | Inner slot → parent, by vanilla quick-move order for the parent's other section | Yes |
| `QUICK_MOVE_IN` | A parent slot → first fitting inner slots | Yes |
| `SORT` | Box-internal permutation and merge | No (§11) |

Selection is **client state only** and never sent, unlike the bundle's
`ServerboundSelectBundleItemPacket`.

Never available:

- arbitrary slot writes or item, component or NBT data from the client;
- operations on a parent that is not the player's open menu;
- block positions or remote containers;
- operations on more than one source box per request.

## 6. Safety invariants [Proposed]

These refine SA0 §9 with the SA1 results. They are checked in order,
before any write, on the server thread. The first failure aborts with no
change.

1. **Authorization.**
   - The session is negotiated, the policy is on and the permission is held **now**.
   - The per-session rate limit is not exceeded.
   - Authorization is checked again before a replayed result is returned (protocol draft §5).
2. **Token.** It exists (single use, expires at age 600 server ticks under Q-SA21: protocol draft §3), and it is bound to the following, all equal:
   - the connection and the session;
   - the open menu object (Fabric) or view object (Paper);
   - the menu **generation**: a server counter per opened menu, so a reused vanilla `containerId` never revives a token (Verified);
   - the raw source slot;
   - the exact source stack: the same slot stack object on Fabric; on Paper an equal copy (`ItemStack.equals`, every component).

   **Never byte equality:** the encodings are not canonical (§3).

   **SA2 (corrections 1 and 2):** the action also carries the menu state
   id and a cursor digest the client observed; both must equal the
   server's after `broadcastChanges()`. These are mismatch checks only.
   Neither establishes exact client observation. Dedicated Fabric binds
   a menu generation as well as the object and full semantic snapshot.
3. **Parent.**
   - The parent is still valid (`stillValid` on Fabric; on Paper the same view).
   - The parent is on the Q-SA2 whitelist, identified by menu class and size, not by title.
   - The player is not a spectator and not dead.
4. **Source.**
   - It is a Shulker Box (Fabric: `BlockItem` of `ShulkerBoxBlock`; Paper: `Tag.ITEMS_SHULKER_BOXES`) with count 1.
   - It has no `container_loot`.
5. **Item rules.**
   - Nothing for which `canFitInsideContainerItems()` is false enters a box. On Paper, Shulker Boxes are refused by tag, because the API has no direct equivalent.
   - Parent destinations follow `Slot.mayPlace` and `mayPickup`.
   - Stack limit: `min(item max stack size, 99)`.
   - Merging requires identical item and components.
6. **Plan and conservation.**
   - Compute the full after-state first.
   - The multiset of (item + full components, total count) across the box contents, the involved parent slot and the cursor must be equal before and after.
   - The box's components other than `CONTAINER` must be equal.
7. **Event (Paper)** and **revalidation.**
   - Fire the cancellable event: cancelled means `DENIED`.
   - Then re-run steps 1–6 against current state: any change means `STALE`.
8. **Apply.**
   - Fabric prepares all affected physical cells and the cursor, then publishes and verifies their references without callbacks (§18).
   - Abort before external observation restores the original references. After commit a notification exception triggers `FAULT` and best-effort full synchronization. Never compensate or retry an observable transfer.
   - The token is consumed whatever the outcome; `OK` returns a fresh one.
9. **Broadcast.** On Fabric, call `broadcastChanges()`; Paper tracks its own slot changes.

Lifecycle:

- **Close, disconnect, stop or restart:** tokens die with the menu or the session.
- **Nothing pending:** no state outlives one call, so nothing can be written later.
- **The cursor** is the vanilla carried stack and follows vanilla close rules.

## 7. Synchronization and client behaviour [Proposed]

- **Client view.** The client shows only what vanilla sync gives it, and
  issues no writes or predictions (Q-SA7).
- **In flight (SA2, correction 3).** At most **one request per parent
  menu**, with no queue. While it is in flight:
  - the panel shows a pending overlay;
  - every press, release, drag, wheel and key on the screen is consumed, except Escape;
  - this also stops vanilla clicks the client would predict correctly without advancing the state id (protocol draft §4.1).
  - A request starts only when no other mouse button is held and no vanilla drag is in progress.
- **Two independent outcomes**, in either order:
  1. `ACTION_RESULT` (`OK` with a new token, or a failure status);
  2. the vanilla slot and cursor updates.
- **Rules:**
  - **Vanilla updates are the only source of displayed contents.**
  - `OK` only releases the pending state and stores the new token; it never edits the view.
  - **Completion (SA2, correction 4):** `OK` completes when the client's menu state id has reached the result's state id; vanilla sends its updates before the result. Every `OK` advances it, because no-ops are refused.
  - A refusal completes at once and drops the token; the next gesture fetches a fresh one. Contents stay as vanilla last sent them.
  - **No completion within 5 s:** the outcome is unknown, never assumed successful. The client says so, forgets its tokens, shows the box as vanilla shows it and **never retries or replays** (correction 5). A late result is ignored.
  - **`FAULT`:** the client says Shulker Access stopped for this world session; the panel and quick access stay off until the next session.
  - Schema 1 on the integrated host checks the observed state id before dispatching a pending intent. Schema 2 requires a new gesture after obtaining a missing observation.
- **Closing the parent** discards the client state for it.

## 8. Authorization and configuration

**[Approved 2026-12-16, PO, Fabric dedicated requirements only].**
Default off. Require the current policy, an eligible non-spectator and
permission independent of configuration privileges. Explicit denial wins.
Use level 2 only on an undefined permission decision. Revoke outstanding
access on policy or permission loss and revalidate before every replay.
Dedicated Fabric uses schema 2 and the qualified storage subset in §18; Paper (SA4) uses the same schema and subset
on its qualified build (§9).

| Context | Default | Control |
| --- | --- | --- |
| Singleplayer owner (integrated host) | On (Q-SA4) | Client feature toggle `shulker_access` |
| LAN guests | Off; not offered in V1 (Q-SA9) | Future: host-side opt-in in Unified Settings plus a per-guest grant; the token model is already per connection |
| Unified Server Fabric | Policy `providers.shulker_access` **false** | Fabric Permission API node `unified.shulker_access`, with operator fallback (level 2) |
| Unified Server Paper | Policy **false**; permission `unified.shulker_access` default **false** | Explicit grant (LuckPerms or another permissions plugin) |

- The capability is advertised only when the policy is on **and** the player
  holds the permission.
- Revocation applies to the next request, and the next negotiation drops
  the capability.
- Administration status lists the policy and the per-session counters, as for other providers.

## 9. Paper specifics [Approved 2026-12-19, PO, A2]

The [SA4 safety gate](../../qa/sa4.md#safety-gate-2026-12-19) found that the public Paper
API cannot keep the qualified boundary. There is no menu state id and no
cursor digest, and Bukkit setters run `BlockPhysicsEvent` listeners between
writes. The PO approved alternative **A2**:

- **Engine.** A Paper NMS adapter (`:plugins:paper-shulker`, built with
  paperweight-userdev on the Paper 26.3 build 273 dev bundle) runs the same
  `ShulkerEngine` and `VanillaStorage`. There is no second engine, escrow,
  journal or compensation. NMS is allowed only in that adapter; other
  providers stay on the public API.
- **Protocol.** Protocol V1, schema 2, the same capability
  `unified:shulker_access` and the same client. Schema 3 was rejected.
- **Qualification.** The adapter attaches only on Paper (brand
  `papermc:paper`) 26.3 builds **273** and **277** (277 since 2026-12-22, exact
  builds, never a range), and only when the engine's storage
  fields resolve. Everything else, forks included, fails closed with the
  reason in the log and in `/unified validate`. The plugin, Shulker Preview
  and Shulker Summary keep working. Another build is qualified by the
  process in [SA4](../../qa/sa4.md#qualifying-another-paper-build).
- **Storage.** The same subset as dedicated Fabric (§18): the player
  inventory, chest, trapped chest, double chest, barrel and Ender Chest,
  with exact classes and no loot table. Paper's patched classes keep the
  fields the engine needs, checked against the dev bundle and the runtime.
- **Parents.** Only menus the player opened by reach. A menu a plugin opened
  (`/invsee`, remote and virtual viewers, plugin inventories) is refused,
  as is any plugin-owned container class.
- **Event (Q-SA6).** `UnifiedShulkerAccessEvent` is cancellable. Before
  anything is written it carries:
  - the player and the view;
  - the raw source slot and the operation;
  - the slots involved (−1 for the offhand), with copies of the stacks before and after;
  - the cursor before and after.

  Cancelling gives `DENIED`. The engine then checks the menu and every
  observed stack again. A listener that closed the menu or changed any
  slot, even back to an equal copy, gives `STALE` with nothing written.
  Changing the event's copies has no effect.
- **No synthetic events.** Plugins that only watch `InventoryClickEvent` or
  `InventoryDragEvent` do **not** see Shulker Access operations. The server
  logs a warning when the provider turns on. Administrators grant the
  permission deliberately.
- **Notification after the commit.** `setChanged` runs after the commit
  point, as on Fabric. A comparator's `BlockPhysicsEvent` listener sees the
  complete result. A listener that changes a written slot there produces
  `FAULT` with a full resynchronization. The engine never restores.
- **Generation.** A vanilla `ContainerListener` on each observed menu,
  plus Bukkit click, drag, open and close events, invalidate revisions.
  This is the same point the Fabric Mixins count.
- **Permission.** `unified.shulker_access`, default `false`. Operator
  status does not grant it. The policy `providers.shulker_access` is off by
  default.
- **Paper 26.4.** Not qualified, because there is no stable build (§16).

### 9.1 SA4.1 Paper Stabilization [Approved 2026-12-19, PO]

These apply to every platform: the shared client, the shared endpoint and
both servers. Evidence:
[SA4.1](../../qa/sa4.md#sa41-paper-stabilization-2026-12-19).

- **`BUSY` means not applied.** A `BUSY` answer comes only from the tick
  admission (before decoding), the session rate or reentrancy, always
  before the token is taken. It is never remembered.
- **Gesture recovery.** A gesture step answered `BUSY` is queued again
  first. It backs off for 50, 100, 200, then 400 ms, and is rebuilt from
  current state with the same intent checks (Q-SA34-1). The old frame is
  never resent.
  - **Token.** The unused token is kept only while the menu, generation
    and state are unchanged; otherwise the step observes first.
  - **Bounds.** At most 4 `BUSY` answers per step and 16 per gesture, with
    one request in flight. The queue is no longer than the existing 64
    steps.
  - **Stops.** The recovery stops on:
    - a menu close or a tab change;
    - lost access;
    - an outside change;
    - the intended material gone or different.
  - **Not retried:** unknown outcomes, `FAULT`, `STALE`, `DENIED`,
    `INVALID` and `UNAVAILABLE`.
- **Single clicks [Approved 2026-12-20, PO, SA4.1 final qualification].**
  A plain click on a box cell (floating panel or Inventory Tabs view), or a
  Shift + click that moves a player stack into the box, runs as a one-step
  gesture when the client can send it at once, under a held revision. Its
  explicit `BUSY` is recovered through the same contract and bounds, with
  no separate retry engine:
  - **Same click.** A retry keeps the click's own operation and amount. It
    is planned only while the clicked slot and the cursor hold exactly what
    they held (item, count, components).
  - **Same revision.** A retry needs the revision the click was made under.
    It never observes and then acts, because an observation cannot
    authorize the click that asked for it.
  - **Stops.** Closing the floating panel stops it, in addition to the
    gesture stops above.
  - **Other answers.** Any other answer ends the click as before, with no
    new notice.
  - **Unchanged path.** A click that needs an observation first keeps the
    existing path: it observes, and the player clicks again.
  - **Not covered.** Alt quick access over a box in the parent grid, and
    Alt + Shift + click with the panel open, still report a `BUSY` and need
    another click.
- **Budgets [Approved 2026-12-20, PO, SA4.1 final qualification].**
  Shulker Access frames (`SA_STATE_REQUEST`, `SA_ACTION`, `SA_SPREAD`) are
  admitted against, and charged to, their own time budget,
  `limits.shulker_access_tick_micros`:
  - **Default.** 1500 µs, about two measured typical frames. Bounds
    50–5000. It applies live.
  - **Other providers.** `limits.max_tick_micros` keeps its 500 µs default
    and governs Target Info queries, admin requests and every other frame.
    Neither budget can starve the other.
  - **Unchanged.** The per-tick request count (`limits.requests_per_tick`,
    shared by every frame), the per-player rates and quiet windows, and
    Shulker Access's own session rate (20/s, burst 64).
  - **Existing files.** They lack the key and get 1500. An explicit value
    is kept.
  - **Admission, not a time limit.** A budget is checked before a frame
    starts and never interrupts one, so a tick can exceed it by at most one
    frame's cost.
- **Administration.** `/unified player` reports effective current access
  ("Shulker Access now: available | unavailable, <reason>"), separately
  from:
  - the grant negotiated at connection;
  - the provider;
  - the runtime attachment;
  - the live permission;
  - the session state.

  A grant during a session never restores tokens.
- **Profiling** is development only (`-Dunified.dev.saProfile=true`): fixed
  counters, off in production.

## 10. User interface [Proposed]

### 10.1 Common

- The panel and selector use normal 18 px slots and the vanilla container look, drawn in code with no copied texture.
- The only text is the box's own (vanilla-localized) name.
- No permanent large text buttons.
- The source box slot is outlined while it is open.
- Placement is computed with the modular GUI coordinator's snapshot. The panel avoids:
  - its obstacles and placed rows (Inventory Search, Inventory Sort);
  - the container;
  - the recipe book (detected because it moves the container off centre: Verified);
  - recipe viewers and other mod widgets (as obstacles; JEI, REI and EMI exclusion zones in SA5).

### 10.2 Quick access (bundle-like)

Hovering an accessible box and scrolling selects one of its filled slots,
shown in a tooltip-style strip with the selected item's name. Mouse
actions then act on the selection.

**Verified finding:** Unified's own Inventory Mouse Tweaks wheel transfer
listens on the same short-circuiting Fabric event. Registered first, it
moved the hovered box out of the chest. Quick access therefore runs in an
**earlier event phase** and consumes the wheel only when it handles it
(Verified: selection moved and the box stayed).

**Screenshot finding:** the quick strip and the Shulker Preview tooltip
overlap. While quick access is active over a box, the two must be merged
or one suppressed (Q-SA12). Under Q-SA20 the merged grid shows the
selection when Preview is on. Otherwise the tooltip shows one item icon,
count and name. Only a rendered selection can be extracted.

### 10.3 Full 9×3 panel

Placement order for "automatic":

1. right;
2. left (refused when the recipe book or another element takes it);
3. below;
4. above (above the coordinator's rows);
5. an anchored popover beside the box;
6. quick access only, when even the popover cannot fit.

| Screenshot | Shows |
| --- | --- |
| [right](shulker-access-v1/screenshots/sa1-26.3-chest-1920x1080-gui3-right.png), [26.4](shulker-access-v1/screenshots/sa1-26.4-chest-1920x1080-gui3-right.png) | Preferred: parent untouched |
| [left](shulker-access-v1/screenshots/sa1-26.3-chest-1920x1080-gui3-left.png) | Fits at 1080p, scale 3 |
| [below](shulker-access-v1/screenshots/sa1-26.3-chest-1920x1080-gui3-below.png) | Fits only for short parents |
| [above](shulker-access-v1/screenshots/sa1-26.3-chest-1920x1080-gui2-above.png) | Practical only at scale 2: far from the box, above Sort and Search |
| [popover](shulker-access-v1/screenshots/sa1-26.3-chest-1920x1080-gui3-popover.png) | Covers parent slots |
| [small window, automatic](shulker-access-v1/screenshots/sa1-26.3-chest-854x480-guiauto-auto.png) | 854×480: only the popover fits; it covers the top parent rows and part of the search field |
| [double chest, automatic](shulker-access-v1/screenshots/sa1-26.3-double-chest-1920x1080-gui3-auto.png) | Right; above and below refused (tall parent) |
| [recipe book open, automatic](shulker-access-v1/screenshots/sa1-26.3-inventory-recipe-book-auto.png) | Left refused, right too narrow: below |
| [quick access](shulker-access-v1/screenshots/sa1-26.3-chest-1920x1080-gui3-quick.png) | Selection strip; overlaps Shulker Preview |
| [Paper](shulker-access-v1/screenshots/sa1-paper-26.3-chest.png) | Parent after Paper operations (vanilla sync) |

### 10.4 Gestures and bindings [Implemented SA2; Proposed until PO review]

The PO's SA2 brief named candidate gestures and asked for an audit. The
audit kept every candidate except where vanilla or Unified already used
the input (Verified in SA2 unless marked):

| Id | Gesture (SA2) | Audit |
| --- | --- | --- |
| G-1 | **Middle-click** on an accessible box opens the panel; again (or on its source) closes it | In creative with an empty cursor middle-click is vanilla's clone pick: kept for vanilla, **Alt + middle-click** opens there |
| G-2 | **Alt + wheel** over a box selects a filled slot; the selection shows in the merged Shulker Preview (Q-SA12) | Plain wheel stays with Mouse Tweaks and the hotbar (A4); runs in the early event phase and is consumed only when handled |
| G-3 | **Alt + left-click** extracts the selection; Alt + right-click with an empty cursor extracts half; **Alt + right-click** with a cursor stack inserts it (first fitting slots) | Static: vanilla binds nothing to Alt in containers. On KDE, Alt + drag moves windows by default (desktop setting, not Unified's) |
| G-4 | Panel: left = take all, put all or swap; right = take half, put one or swap; **Shift + left** on a panel slot = quick move out; **Alt + Shift + left** on a parent storage slot while the panel is open = quick move in | Drag distribution and double-click collect **deferred** (brief); ordinary parent Shift-click stays vanilla (Q-SA18) |
| G-5 | **Escape** closes the panel before the parent; closing the parent closes the panel | Verified (K2) |
| G-6 | Keyboard focus and keys inside the panel | Deferred to SA5 (Q-SA19) |
| G-7 | Automatic placement only (§10.3 order); no user choice | Unchanged |

Bindings are fixed mouse gestures, not key mappings, so they cannot
silently override a user's binding; the Alt gestures are inactive unless
the cursor is over an accessible box or an eligible insertion source
in the open parent. The early handler claims a parent insertion only
when the coordinator sends the request. Ordinary Shift presses reach
Mouse Tweaks and vanilla. Inventory Sort excludes Alt from its keyboard
shortcuts and its buttons do not own storage slots. Settings: `shulker_access`
(on), `quick_access` and `panel` (both on), in en_us and pt_br.

## 11. Future Inventory Sort integration [Requirements only; IS1 unchanged]

These requirements are for the Inventory Sort redesign specification.
They are not implemented here.

1. **Sorting a box's contents.** A server-side `SORT` operation: one
   permutation and merge of the 27 inner slots under §6, atomic, with no
   click sequence.
2. **Sorting the parent.** The parent is sorted through the same engine.
   A box that moves invalidates any open panel token for it: its token is
   bound to the slot and stack. The panel closes or re-targets the box at
   its new slot from the vanilla update.
3. **Layouts:** default (row-major), rows and columns.
4. **Orderings:** creative-inventory order, alphabetical (localized names) and amount.
5. **Shulker-aware ordering:**
   - Shulker-first: boxes ahead of other items.
   - Content-aware: by predominant item (Shulker Preview's rule and the shared `ShulkerBoxSummary`), then colour and fullness.
6. **Merging** of compatible stacks (same item and components) is
   **mandatory**, without a setting.
7. **Automatic sorting before closing.**
   - On by default, with a compact visual toggle: an icon-sized control placed by the coordinator, not a text button.
   - It runs while the menu is still open, as ordinary operations.
   - **Closing is bounded:** if sorting has not confirmed within a short deadline (proposed 250 ms), the menu closes anyway and the sort is abandoned. It never blocks or delays the close indefinitely.
8. **Coordination.** One client operation queue per menu and one server
   engine. Sort and Shulker Access operations can never interleave
   unsafely: each is a single validated call, and stale tokens fail.

## 12. Autonomous acceptance requirements [Proposed]

SA0 §12 cases SA-AC-01 to SA-AC-14 stand, with these refinements:

- **Identity oracle (SA-AC-03):** semantic, never bytes (`ItemStack.matches` on Fabric, `ItemStack.equals` on Paper).
- **Two real clients (SA-AC-06):** two Unified Client processes on one dedicated server, within the instance limit.
- **SA-AC-15:** Mouse Tweaks wheel, Inventory Sort buttons, Inventory Search and Shulker Preview active together. Quick access and the panel never move an item unintentionally.
- **SA-AC-16:** the reused container id and the reopened view (the T4 checks) on every platform.
- **SA-AC-17:** Paper protection listener cancels, and a mutating listener is revalidated (the E1 and E2 checks).
- **Platforms:** every case runs on the integrated host, Fabric dedicated TCP and Paper 26.3 TCP; 26.4 runs Fabric only.
- **Formal acceptance** goes into the acceptance profile from SA2; the SA1 prototypes stay in the separate `sa1` suite.

## 13. Accessibility and localization [Proposed]

- **Strings.** Every new string has `en_us` and `pt_br` entries: status
  messages, the settings entry, tooltips for the toggle and the pending
  state.
- **Narration.** Panel slots narrate their contents as vanilla slots do.
- **Keyboard and focus.** Keyboard focus order follows G-6.
- **Themes.** Colours follow the modular GUI theme model.

## 14. SA1 runtime evidence

### 14.1 Prototypes (development only, never distributed)

| File | Role |
| --- | --- |
| `tests/server-runtime/src/main/java/unified/server/runtimetest/sa1/ShulkerOpsPrototype.java` | Engine on the integrated server: tokens, validation, conservation, rollback |
| `.../sa1/Sa1FabricScenario.java` | Fabric checks and screenshots |
| `.../sa1/PanelPrototype.java` | Read-only UI overlay |
| `tests/server-runtime/src/main/java/unified/server/runtimetest/Sa1PaperScenario.java` | Paper client side |
| `tests/server-runtime/src/sa1paper/` | Bukkit-API prototype plugin; JAR `unified-sa1-paper-prototype-dev.jar`, built only by `:tests:server-runtime:sa1PaperJar` |

Gradle run tasks: `runGameTestSa1Fabric` and `runGameTestSa1Paper`.

The era adapters (`targets/mc26_*/client/test-java`) gained an
`afterExtract` helper. None of this is in `dist/`.

### 14.2 Runs (acceptance runner, suite `sa1`)

| Case | Command | Run | Verdict | Checks |
| --- | --- | --- | --- | --- |
| SA1-FABRIC 26.3 | `python3 tests/acceptance/runner.py SA1-FABRIC` | `run-2rt8w0un` | PASS | [62](shulker-access-v1/evidence/sa1-fabric-26.3.txt) |
| SA1-FABRIC 26.4 | `... --minecraft 26.4 SA1-FABRIC` | `run-1_e238b9` | PASS | [62](shulker-access-v1/evidence/sa1-fabric-26.4.txt) |
| SA1-PAPER 26.3-273 | `... SA1-PAPER` (PO-authorized `paper-26.3` fixture) | `run-o63flbx4` | PASS | [27](shulker-access-v1/evidence/sa1-paper-26.3.txt) |

Each evidence file records the frozen JAR SHA-256 values.

Fixes made while running the prototypes, all in the prototypes:

- an order-dependent conservation key;
- byte equality as an oracle (it gave false failures; that is finding F1);
- parents out of reach;
- console commands dispatched from a plugin not applying, replaced by the API.

### 14.3 Findings

| # | Finding | Consequence |
| --- | --- | --- |
| F1 | Item encodings are not canonical, on both platforms | Identity and conservation use semantic equality; tokens instead of hashes (Q-SA5 confirmed) |
| F2 | Vanilla reuses `containerId` (id 1 again after 100 opens) | Tokens bind a server-side menu generation |
| F3 | Paper: the view object is stable while open; no state id | Paper identity = view object + open/close generation |
| F4 | Paper cannot tell an identical replacement copy apart | Harmless: equal contents |
| F5 | Mouse Tweaks' wheel moved the hovered box before quick access | Quick access needs an early event phase and a consumption rule; G-2 |
| F6 | Quick strip overlaps Shulker Preview | Q-SA12 |
| F7 | 854×480 and large GUI scales leave room for no side panel | Popover and quick fallbacks are essential; popover covers parent rows and Search |
| F8 | Recipe book: detectable through the container offset | Left side refused; automatic chooses another side (Verified) |
| F9 | Paper listeners can mutate state during the event | Post-event revalidation is mandatory (Verified) |
| F10 | Server writes advance the menu state id and reach the client | Vanilla sync is sufficient; no custom item packet |

## 15. PO decisions

Q-SA11 to Q-SA17 were closed by the SA2 brief **[Approved 2026-12-14, PO]**:
Q-SA11 by the gesture audit in §10.4; Q-SA12 merge (read-only without
authorization); Q-SA13 operators (level 2); Q-SA14 warning only; Q-SA15
popover allowed, with no input reaching covered parent slots; Q-SA16 20/s,
burst 64 as experimental ceilings; Q-SA17 deferred. The table keeps the
SA1 recommendations for history.

| Id | Decision | Recommendation |
| --- | --- | --- |
| Q-SA11 | Gestures and bindings G-1 to G-7 (§10.4) | PO to choose; SA2 implements the choice |
| Q-SA12 | Quick access and Shulker Preview together: merge into one tooltip or suppress the preview while selecting | Merge: the preview gains the selection highlight |
| Q-SA13 | Fabric permission fallback when no permission mod is present: operators only (level 2) or nobody | Operators only |
| Q-SA14 | Paper startup warning wording and whether to require an extra "I understand" policy flag | Warning only |
| Q-SA15 | Panel availability when only the popover fits (it covers parent slots) | Allow, closable with Escape |
| Q-SA16 | Rate limits: 20 operations/s per session, burst 64 | Accept |
| Q-SA17 | The auto-sort close deadline (§11.7), proposed 250 ms | Decide in the Inventory Sort redesign |

**SA3 brief [Approved 2026-12-16, PO]**

| Id | Decision |
| --- | --- |
| Q-SA18 | Preserve ordinary parent Shift-click. Alt + Shift + left inserts from eligible parent storage while the panel is open. Shift + left in the panel extracts. |
| Q-SA19 | Keep Escape. Defer full keyboard navigation and accessibility to SA5. |
| Q-SA20 | Show the selected stack in the merged grid or a compact standalone indicator with Preview disabled. Require visible selection for extraction. |
| Q-SA21 | Tokens expire at age 600 authoritative server ticks, in addition to existing checks. No automatic retry. |
| Q-SA22 | Defer Bukkit observation to SA4. No NMS or Paper mutations. |

**SA3.1 [Approved direction, PO 2026-12-16].** After SA3, use the
[Inventory Tabs presentation](inventory-tabs-v1.md#sa31--shulker-access-tabs-approved-direction-po-2026-12-16)
for direct parent boxes with the same authorization, transaction engine,
source invalidation and search counts. No SA3.1 implementation in SA3.

## 16. Batches SA2–SA5 [Proposed]

| Batch | Scope | Out of scope | Exit |
| --- | --- | --- | --- |
| **SA2** | Shared planner and conservation; the integrated-host engine (Fabric `server/common`); protocol extension frames and client session handling; the 9×3 panel and quick access on the client; settings and localization | Dedicated servers, Paper, Inventory Sort | SA-AC-01–05, 10–16 on the integrated host, 26.3 and 26.4; packaging guard unchanged or updated in the same commit |
| **SA3** | Unified Server Fabric: policy, permission, administration status, frames, rate limits | Paper | SA-AC-01–11, 15–16 on Fabric dedicated TCP (26.3, 26.4), including two real clients |
| **SA3.1** | Current parent and direct box tabs in the modular GUI coordinator | Nearby world containers, separate engine | Separate implementation brief required |
| **SA3.4** | Interaction Parity: negotiated single-item transfers (Q-SA33-1), double-click collection, gesture scheduling (Q-SA33-2), vanilla dedicated and older-peer coverage, recipe-viewer tab placement | New mutation engine, unapproved operations (hotbar or offhand swap, drop, even split), Paper | Implemented 2026-12-18; PO review |
| **SA3.5** | Transactional Interaction Completion: negotiated hotbar and offhand swaps and the atomic even split (Q-SA34-2), item semantics for rebuilt steps (Q-SA34-1), the drop qualification, two-client dedicated TCP regression | Dropping (blocked, SA5), Paper, Inventory Sort | Implemented 2026-12-18; PO review |
| **SA4** | Unified Server Paper through the approved NMS adapter (A2, 2026-12-19): the same engine and schema 2, event, warning, permission, build qualification | NMS outside Shulker Access; drop (SA5); Paper 26.4 while it has no stable build | The same on Paper 26.3 build 273 TCP with two clients plus Paper counterexamples ([SA4](../../qa/sa4.md)). Implemented 2026-12-19; PO review |
| **SA4.1** | Paper Stabilization: measured cause of `BUSY`, bounded client recovery for gesture steps, effective access in `/unified player`, budgets unchanged (§9.1) | Budget changes without PO approval; general benchmarking; drop (SA5) | `SA4-PAPER-TCP` 5 baseline + 5 optimized consecutive passes from identical artifacts; Fabric 26.3 and 26.4 `SA3-TCP` ([SA4.1](../../qa/sa4.md#sa41-paper-stabilization-2026-12-19)). Implemented 2026-12-19; PO review |
| **SA5** | Release hardening: layout matrix (scales 1–4, small windows, JEI, REI and EMI), remaining storage qualification (Lithium storage, the drop transaction boundary), consolidation, docs, website, changelogs, manual QA entries | Inventory Sort redesign | Acceptance profile includes the SA cases |
| Later | Inventory Sort redesign on the shared engine (§11), its own brief | — | — |

## 17. SA2 implementation and acceptance

**Scope implemented (2026-12-14):**

- `libs/protocol`: the planner (`unified.protocol.shulker`), the
  per-session desk (`ShulkerDesk`: tokens, replay, rate limit, fault
  disable), the four frames and the extension grant.
- `server/common`: `ShulkerEngine` (validation, planning, conservation,
  write, read-back, rollback, `FAULT`) and `CursorDigest`.
- Unified Client: the integrated host attaches the engine for its owner
  only; the coordinator (`ShulkerAccessClient`), the 9×3 panel, quick
  access merged with Shulker Preview, the input hooks and settings.
- Not implemented: dedicated Fabric (SA3), Paper (SA4), Inventory Sort,
  drag distribution, double-click collect, other loaders, Legacy.

**Deterministic tests:** `ShulkerPlannerTest` (12, including the seeded
random property test, SA-AC-14), `ShulkerDeskTest` (9), protocol vectors
(8 valid and 8 invalid SA frames, from an independent encoder).

**Autonomous acceptance:** `SA2-FABRIC` (suites `at2` and `sa2`), one
integrated-host client with physical input (mouse buttons, wheel, Alt,
Shift, Escape), server-side oracles and screenshots. PASS on **26.3 and
26.4, 53 checks each**:
[26.3 log](shulker-access-v1/sa2-fabric-26.3.txt),
[26.4 log](shulker-access-v1/sa2-fabric-26.4.txt). Regressions
`AT2-SHULKER`, `AT2-INVENTORY-SEARCH`, `AT2-MOUSE` and `IS1-SORT` PASS on
both.

| Criterion | SA2 checks | Verdict |
| --- | --- | --- |
| SA-AC-01 capability | N1 (granted to the owner); absence covered by unit tests (no grant: frames malformed) | PASS (integrated host) |
| SA-AC-02 operations × parents | E1–E2, I1–I3, S1–S2, Q1–Q2; PA inventory, barrel, trapped chest, ender chest, double chest | PASS |
| SA-AC-03 components | E1b, S1 (semantic identity, §6) | PASS |
| SA-AC-04 no nesting | N2–N5 | PASS |
| SA-AC-05 stale | T1 (vanilla slot change), T2 (cursor) | PASS for vanilla clicks; hopper, throw and death need SA3's multiplayer fixture |
| SA-AC-09 replay | R1, desk unit tests (BUSY) | PASS |
| SA-AC-10 failures | U1–U5, F ×3, F2 | PASS |
| SA-AC-11 limits | E2 (99 stacks), I3 merge, planner tests | PASS |
| SA-AC-12 layout | 1920×1080 scale 3, 854×480 popover (O1, O2), K1 search | Partial: scales 1–4 and recipe viewers are SA5 |
| SA-AC-13 mod removal | Nothing persistent is written (only vanilla `CONTAINER` contents) | Not run in SA2 |
| SA-AC-14 property test | `randomSequencesConserveAndRespectLimits` | PASS |
| SA-AC-15 coexistence | A4, K1, regressions | PASS |
| SA-AC-16 reused container id | R2 (100 reopens) | PASS |
| SA-AC-06–08, 17 | Multiplayer, permissions, Paper | SA3/SA4 |

**SA2 findings:**

- Vanilla's cursor update does not advance the menu state id, and a
  correctly predicted click does not either (Static, 26.3 bytecode):
  hence the cursor digest and input holding.
- Simulated input sets the keyboard state but not the event modifiers;
  the hooks read both.
- A close packet that arrives after the server opened the next menu
  closes that menu on the server only; Shulker Access then answers
  `STALE` and nothing is written (Verified: the scenario closed the
  inventory and opened a barrel in the same tick; it now waits).

| Screenshot | 26.3 | 26.4 |
| --- | --- | --- |
| Chest, panel right | [26.3](shulker-access-v1/sa2-26.3-chest-1920x1080-gui3-right.png) | [26.4](shulker-access-v1/sa2-26.4-chest-1920x1080-gui3-right.png) |
| Quick access selection (merged preview) | [26.3](shulker-access-v1/sa2-26.3-chest-quick-selection.png) | [26.4](shulker-access-v1/sa2-26.4-chest-quick-selection.png) |
| 854×480 popover | [26.3](shulker-access-v1/sa2-26.3-chest-854x480-guiauto-popover.png) | [26.4](shulker-access-v1/sa2-26.4-chest-854x480-guiauto-popover.png) |
| Inventory, barrel, trapped, ender, double chest | [inventory](shulker-access-v1/sa2-26.3-inventory-1920x1080-gui3-right.png), [barrel](shulker-access-v1/sa2-26.3-barrel-1920x1080-gui3-right.png), [trapped](shulker-access-v1/sa2-26.3-trapped-chest-1920x1080-gui3-right.png), [ender](shulker-access-v1/sa2-26.3-ender-chest-1920x1080-gui3-right.png), [double](shulker-access-v1/sa2-26.3-double-chest-1920x1080-gui3-right.png) | [inventory](shulker-access-v1/sa2-26.4-inventory-1920x1080-gui3-right.png), [barrel](shulker-access-v1/sa2-26.4-barrel-1920x1080-gui3-right.png), [trapped](shulker-access-v1/sa2-26.4-trapped-chest-1920x1080-gui3-right.png), [ender](shulker-access-v1/sa2-26.4-ender-chest-1920x1080-gui3-right.png), [double](shulker-access-v1/sa2-26.4-double-chest-1920x1080-gui3-right.png) |

Manual checks are in the [QA backlog](../../qa/pending-manual-tests.md).

## 18. SA3 safety gate [Approved 2026-12-16, PO]

Reject sources whose stored contents exceed the planner’s 27 slots.
Validate source object identity as well as full semantic equality.
Historical SA2 recovery (superseded for controlled storage) attempted each affected restoration independently even
if an earlier setter throws. Verify the whole before-state after
restoration, including setters that threw after changing their target.
The SA2 implementation made a bounded second restoration attempt within
the same server-thread operation when verification fails. Never replay the operation.
An unproven restore is FAULT and blocks dedicated deployment.

### SA3 resumed safety criteria [Approved 2026-12-17, PO]

Exercise every physical location for all five operations, including split
destinations. Check full semantic totals after failures before and after
writes, persistent setter and restoration failures, unexpected read-back
and notification exceptions. Reject aliases and unknown storage before
writing. Validation and protection checks precede mutation. No observer
may see an intermediate state. A notification failure after a verified
commit must never cause compensation or replay. Preserve vanilla saving.
A model test alone cannot qualify a Fabric adapter. See the
[transaction investigation](../../qa/sa3.md#resumed-investigation).

### Controlled publication [Approved 2026-12-17, PO]

Temporarily narrow storage to verified vanilla main inventory, hotbar
and carried cursor first. Independently qualify the player's Ender Chest,
single and trapped chests, barrels and both halves of double chests.
Chest and barrel support remains required. Inspect live storage in baseline
and optimized fixtures. Reject unknown implementations with a localized
read-only explanation and retain Preview. Never bypass Lithium bookkeeping.

On the server thread validate eligibility, live permission, every physical
location, identity, restrictions, complete snapshots, limits and totals.
Prepare all objects before callback-free publication. Separate dirty marking
and notification from item writes. No compensation after observation.
Ordinary persistent setters must not compromise conservation. This is an
in-memory contract, excluding JVM tampering, termination, hardware failure
and persistent corruption. No escrow, journal or cross-mod transaction API.

## SA3.1 presentation [Implemented 2026-12-17, SA3.1 brief]

Inventory Tabs is now the container presentation of this engine
([Inventory Tabs SA3.1](inventory-tabs-v1.md#sa31-implementation-2026-12-17)).
There is no second engine, client prediction or extra menu.

- **Boxes in a parent's storage** are shown in place of the parent's grid
  by their tab. Clicks inside the shown grid follow the §10.3 panel click
  semantics. Shift + left-click on a player stack quick-moves it into the
  shown box. Middle-click on a parent box selects its tab when Inventory
  Tabs shows a row there.
- **Boxes in the player's inventory** keep the bundle-like quick access
  (§10.4) with the approved modifiers. The selection appears in Shulker
  Preview, or the compact indicator (Q-SA20) with Preview off.
- **The floating panel** (§10.3) is no longer the default.
  `shulker_access.panel` now defaults to off. When enabled, middle-click
  opens it for player inventory boxes, and for parent boxes where no tab
  row is shown. Its stored value is kept.
- On dedicated Fabric, a shown box requests its schema 2 observation once
  and never repeats a refused one. Without access (vanilla or Paper
  servers, policy off, revoked permission, older schema, unqualified
  storage such as Lithium's `LithiumStackList`), nothing is sent. The view
  stays a read-only preview with a localized notice.

## SA3.2 interaction safety (2026-12-17)

PO brief "Shulker Access Interaction Safety & UI Refinement". The engine,
protocol, schema 2, authorization, storage qualification and transactional
whitelist are unchanged. Paper stays read-only until SA4, and Lithium-backed
storage stays refused.

- **Hidden-parent input.** While Inventory Tabs shows a box, no container
  input or click packet may reach the hidden parent's slots: client-side
  guards drop it before prediction. Supported gestures still reach this
  engine; anything else is consumed and explained. Root cause, layers and
  evidence: [Inventory Tabs SA3.2](inventory-tabs-v1.md#sa32-interaction-safety-and-ui-refinement-2026-12-17).
- **Read-only presentation.** A refused parent (SaState or SaResult
  `PARENT`) no longer shows a HUD message while the box is shown in a tab.
  The tab's lock explains it instead (server, storage, or Shulker Access
  off), with feedback on each attempt. Elsewhere the HUD message is
  unchanged.
- **Token after a resync.** When the shown stack object changes without
  this player's own write, the client drops its observation token, so the
  next gesture observes again; the view itself stays on the same box.

## SA3.3 feature integration (2026-12-17)

PO brief "Shulker Access Feature Integration & Availability". The protocol,
schema 2, authorization, storage qualification and transactional whitelist
are unchanged. No new operation or semantic is introduced.

- **Availability from the server's answer.** The client keeps a per-menu
  parent state: UNKNOWN, CONFIRMED or REFUSED. It is never inferred from
  the mere presence of Unified Server.
  - The first observation of an eligible box decides it. OK confirms;
    DENIED, UNAVAILABLE or INVALID `PARENT` refuses.
  - INVALID `SOURCE` or `SLOT` refuses only that box.
  - Confirmation is sticky for the menu, so ordinary results, STALE answers
    and resynchronizations do not change it.
  - Inventory Tabs shows tabs only for a confirmed parent
    ([availability matrix](inventory-tabs-v1.md#availability)). The 9×3
    panel, quick access and Shulker Preview are unchanged.
- **Observation generation.** It counts the observations the client holds.
  - It advances on an observation reply, a dropped token, a foreign source
    change, a fault, an expiry, and a menu or session change.
  - It does not advance on this player's own OK result, the token chain of
    that observation.
  - Gestures over a shown box send a step only in the generation in which
    the player made it ([Mouse Tweaks over a shown box](inventory-tabs-v1.md#mouse-tweaks-over-a-shown-box)).
- **Not expressible in V1:** a one-item transfer between a box and the
  player's inventory with an automatic destination (Mouse Tweaks' wheel).
  QUICK_MOVE_OUT and QUICK_MOVE_IN accept amount ALL only. Q-SA33-1 asks
  the PO whether to extend V1; until then the wheel is refused over a
  shown box. *(Superseded by [SA3.4](#sa34-interaction-parity-2026-12-18):
  Q-SA33-1 approved, single-item transfers added.)*

## SA3.4 interaction parity (2026-12-18)

PO brief "Shulker Access Interaction Parity" (2026-12-18). Q-SA33-1
[Approved 2026-12-18, PO] adds one negotiated capability; schema 1, schema 2,
authorization, storage qualification and the transactional whitelist are
otherwise unchanged.

- **Single-item transfers.**
  - `unified:shulker_single_transfer`, offered only with Shulker Access and only by an engine that supports it (`ShulkerEngine`: integrated host and Unified Server Fabric). Used only after the client declares it.
  - QUICK_MOVE_OUT and QUICK_MOVE_IN with amount ONE move exactly one item between a cell and a player storage slot (main inventory or hotbar) named by the client and checked by the server.
  - Every component is preserved; the cursor is untouched.
  - Without the declaration or the engine's support the frame is INVALID OP and its token is consumed.
  - Protocol: [single-item transfers](../../specifications/shulker-access-protocol-v1-draft.md#sa34-single-item-transfers-approved-2026-12-18-po-q-sa33-1).
- **Revisions on the client.**
  - The client now records the state id an answer was issued for, not the menu's state when it arrived.
  - A held revision older than the menu (a server update of a player slot, another source) is never sent. The client asks for a fresh one, which on schema 1 also carries the action and on schema 2 is an observation.
- **Gestures.** Intents are rebuilt after a fresh observation rather than skipped (Q-SA33-2). Interaction matrix, scheduling and cancellation: [Inventory Tabs SA3.4](inventory-tabs-v1.md#sa34-interaction-parity-2026-12-18).
- **Not added.** Hotbar and offhand swaps, dropping and vanilla's even split need operations the PO has not approved (Q-SA34-2). Over a shown box they are refused with the lock notice.
- **Paper** still has no mutations (SA4); Lithium storage stays unqualified.

## SA3.5 transactional interaction completion (2026-12-18)

PO brief SA3.5 (2026-12-18). Q-SA34-1 [Approved with constraints
2026-12-18, PO] and Q-SA34-2 [Approved 2026-12-18, PO]. Two more
negotiated capabilities; schema 1, schema 2, authorization, storage
qualification and the transactional whitelist are otherwise unchanged.
Protocol V1 is not bumped.

- **Hotbar and offhand swaps.** `unified:shulker_player_swap`, op 7
  `SWAP_PLAYER`: a cell ↔ a hotbar slot (0–8) or the offhand (40), whole
  stacks, every component kept, the cursor untouched. Refused instead of
  split or dropped. The storage adapter qualifies one more publication
  cell [Approved 2026-12-18, PO], only OFFHAND in vanilla PlayerEquipment’s exact JDK EnumMap, subject to conservation and rollback tests.
- **Atomic even split.** `unified:shulker_spread`, frame `SA_SPREAD`
  (`0x44`): vanilla's left-drag distribution over cells and player
  storage slots, one plan and one publication, all of it or nothing.
- **Dropping stays blocked.** No safe transaction boundary exists between
  the cell's removal and the item entity: vanilla ignores
  `addFreshEntity`'s result and entity-load listeners run inside it.
  Deferred to SA5 with the counterexample.
  *SA5 (2026-12-23): confirmed on Fabric and Paper; the gate stays
  ([record](../../qa/sa5.md#dropping), Q-SA5-1 [Open]).*
- **SA5 input rules (2026-12-23).** The floating panel owns the number,
  offhand and drop keys over it, so they never reach the parent slot it
  covers: swap keys act on its cell where negotiated, the drop key does
  nothing. While a text field has focus these keys are text. Alt + click,
  Alt + Shift + click and the swap keys recover from `BUSY` under the SA4.1
  contract ([record](../../qa/sa5.md#interactions)).
- **Gestures.** Rebuilt steps keep their intended item (Q-SA34-1).
  Interaction matrix and scheduling: [Inventory Tabs SA3.5](inventory-tabs-v1.md#sa35-transactional-interaction-completion-2026-12-18).
  Protocol, engine, drop investigation and compatibility:
  [SA3.5](../../specifications/shulker-access-protocol-v1-draft.md#sa35-transactional-interaction-completion-approved-2026-12-18-po-q-sa34-1-q-sa34-2).
- **Paper** still has no mutations (SA4); Lithium storage stays
  unqualified; Inventory Sort stays suspended. The full SA3
  qualification matrix is not complete.
