# SA0: Shulker Access discovery

Discovery and specification preparation for **Shulker Access**: interactive
access to vanilla Shulker Boxes while they stay inside another inventory.
PO brief "R4-S1 Decision Closure + SA0 — Shulker Access Discovery"
(2026-12-14). **No production code** is part of SA0. Every proposal here is
**[Proposed]** until the PO approves it; the decisions still required are
in §13.

Evidence labels (as in R4-S0):

- **Verified:** observed by running code.
- **Static:** read from bytecode, signatures or API listings, not run.
- **Inferred:** a conclusion from static evidence.
- **Assumption:** believed, unchecked.
- **Public description:** a third-party mod's own page; no code read or reused (AGENTS.md: no copied code).

Inputs read: [Shulker Preview V1](../qol/specifications/shulker-preview-v1.md),
the Shulker Summary ([server companion §14](../architecture/unified-server-companion.md#14-sc8-integrated-server-data-and-the-shulker-summary-2026-12-11),
[protocol §15](../specifications/unified-server-protocol-v1.md)),
[Inventory Sort](../qol/specifications/rm3-features.md#inventory-sort) and
[IS1 QA](../qa/is1.md), the [modular inventory GUI discovery](modular-inventory-gui.md)
and [specification](../qol/specifications/modular-inventory-gui-v1.md),
[Protocol V1](../specifications/unified-server-protocol-v1.md), the
[administration specification](../specifications/unified-server-administration-v1.md)
and the [server companion architecture](../architecture/unified-server-companion.md)
including R4-S1 (§22).

**Follow-up:** SA1 (2026-12-14) turned this discovery into
[Shulker Access V1](../qol/specifications/shulker-access-v1.md), with
runtime evidence that supersedes the Inferred cells of §3, and a
[protocol draft](../specifications/shulker-access-protocol-v1-draft.md).
The PO approved Q-SA1–Q-SA10 with refinements on 2026-12-14.

## Contents

1. Product goals and scope
2. Platform findings (26.3, 26.4, Paper 26.3)
3. Verified platform feasibility matrix
4. Existing mods (public descriptions)
5. Architecture alternatives
6. Recommended architecture
7. Protocol and permission boundaries
8. Data ownership and synchronization
9. Inventory safety invariants
10. UI layout alternatives
11. Future Inventory Sort integration
12. Autonomous acceptance requirements
13. PO decisions required
14. Recommended implementation batches

## 1. Product goals and scope

From the brief:

| # | Goal | Where it needs authority |
| --- | --- | --- |
| G1 | Bundle-like quick interaction (scroll selection, mouse actions) | Server (singleplayer: the integrated host) |
| G2 | Optional full 27-slot panel, parent inventory still usable | Server |
| G3 | Native singleplayer | Unified Client's integrated-server host |
| G4 | Server-authoritative multiplayer via Unified Server | Fabric and Paper companions |
| G5 | Future Inventory Sort inside an open Shulker Box | Same operation engine |
| G6 | Preserve vanilla item components and storage compatibility | All |
| G7 | Never a Shulker Box inside a Shulker Box | All |

Parent inventories to cover:

- player inventory and hotbar;
- chest and double chest (trapped chests too);
- barrel;
- Ender Chest;
- the Shulker Box screen itself: a box inside an open placed box is impossible (G7).

Fallback: on servers without the capability, Shulker Preview stays
read-only and unchanged.

Out of scope for SA0: implementation, the IS1 redesign, other loaders,
benchmarks, tags and releases.

## 2. Platform findings

### 2.1 Minecraft 26.3 and 26.4 (Static, `javap` on Loom's `minecraft-merged-deobf` JARs)

- **Signatures are the same on 26.3 and 26.4** for every class SA depends on. Compared (sorted `javap -p`, identical):
  - `BundleItem`, `ItemContainerContents` and `AbstractContainerMenu`;
  - `ServerboundContainerClickPacket` and `ServerboundSelectBundleItemPacket`;
  - `ShulkerBoxSlot`, `ShulkerBoxMenu`, `ShulkerBoxBlockEntity` and `PlayerEnderChestContainer`;
  - `ChestMenu` and `InventoryMenu`.

  `DataComponents` differs only by a new `DISPENSE_BEHAVIOR` component in 26.4.
- **Contents model.** A Shulker Box item stores its contents in
  `DataComponents.CONTAINER`. The value is an immutable
  `ItemContainerContents` (`MAX_SIZE = 256`) holding
  `List<Optional<ItemStackTemplate>>`, so slot positions are exact.

  `ItemStackTemplate` is a record of the item holder, the count and a
  **full `DataComponentPatch`**. Converting between stack and template
  therefore keeps every component (Inferred).

  Mutation is copy-on-write: `copyWithContents(...)`, `asMutable()` and
  `fromItems(...)`, then `stack.set(CONTAINER, ...)`. That leaves the
  box's other components untouched: name, lock, colour, custom data and
  lore.
- **Nesting rule (G7).**
  - `Item.canFitInsideContainerItems()` returns true by default.
  - `BlockItem` returns false when its block is a `ShulkerBoxBlock`.
  - `ShulkerBoxSlot.mayPlace` returns exactly `canFitInsideContainerItems()`.
  - `ShulkerBoxBlockEntity.canPlaceItemThroughFace` applies the same rule to hoppers.

  `BundleItem` does not override it, so vanilla lets **bundles** into
  Shulker Boxes. SA must match vanilla: refuse shulkers and accept
  bundles.
- **Bundle mechanics (G1 reference).**
  - **Insertion and extraction** run in `Item.overrideStackedOnOther` and `overrideOtherStackedOnMe`, which `AbstractContainerMenu.tryItemClickBehaviourOverride` calls from `doClick`. That code runs on the server, and the client predicts the same result.
  - **Scroll selection:**
    1. The client's `BundleMouseActions` (an `ItemSlotMouseAction`, registered by `AbstractContainerScreen.addItemSlotMouseAction`) tracks the scroll.
    2. It sends `ServerboundSelectBundleItemPacket(slotId, index)`.
    3. The server's `handleBundleItemSelectedPacket` calls `containerMenu.setSelectedBundleItemIndex` on the server thread.

  A Shulker item has no click override. A vanilla server therefore
  treats clicking a stack onto a box in a slot as an ordinary swap or
  merge, with no insertion (Inferred). **No bundle-like shulker
  behaviour is possible without server code.**
- **Menu synchronization.**
  - `ServerboundContainerClickPacket` carries `containerId`, `stateId`, slot, button, `ContainerInput` (PICKUP, QUICK_MOVE, SWAP, CLONE, THROW, QUICK_CRAFT, PICKUP_ALL), the client's predicted changes as `HashedStack`s and the carried item.
  - `handleContainerClick` checks the menu id, spectator, death, `stillValid`, slot index and `stateId`. A mismatch makes it suppress remote updates and resync.
  - `AbstractContainerMenu` keeps `remoteSlots`, `remoteCarried` and `stateId`; `broadcastChanges` sends slot and carried differences.

  Consequence: a server-side change to a Shulker item inside **any open
  vanilla menu** reaches the client through the ordinary slot update,
  with the new `CONTAINER` component, at the next `broadcastChanges`. No
  custom item sync is needed (Inferred; to verify in SA1).
- **One menu per player.** `ServerPlayer.containerMenu` is a single
  field. The server cannot open a second real menu (a `ShulkerBoxMenu`)
  without closing the parent.
- **Client data.** Item stacks reach the client with all components, so the
  client already knows every Shulker's contents in an open menu
  (Shulker Preview §4, Verified there).
- **Loot boxes.** A box item with `minecraft:container_loot` has no contents
  until generated; SA must refuse it, never generate loot.

### 2.2 Paper 26.3 build 273 public API (Static, `paper-api-26.3.build.273-stable.jar`)

- `io.papermc.paper.datacomponent.item.ItemContainerContents` provides
  `contents()` → `List<ItemStack>` and a builder. `ItemStack` provides
  `getData` and `setData(DataComponentTypes.CONTAINER, …)`. Neither carries
  `@ApiStatus.Experimental`; only `NonExtendable`.
- `ItemStack.serializeAsBytes()` exists. It serves as a component-preservation oracle in tests.
- `InventoryView` provides `getTopInventory`, `getBottomInventory`, `getItem` and `setItem(rawSlot)`, `getCursor` and `setCursor`, `convertSlot` and `getSlotType`. `Player.getOpenInventory()` and `Player.getEnderChest()` are available too.
- `Tag.ITEMS_SHULKER_BOXES` and `Tag.SHULKER_BOXES` exist.
- **Not exposed:** the menu's `stateId`, `containerId` and remote-slot
  state. Paper adapters therefore need their **own revision fingerprint**
  (§7), and they compare the view object identity rather than a window id.
- **Events.** Direct `setItem` and `setCursor` fire **no**
  `InventoryClickEvent`. Protection or anti-dupe plugins that watch clicks
  would not see SA operations. This needs a PO decision (Q-SA6).
- No NMS access is needed (no new Paper NMS without a separate PO decision).
  Converting each content stack between Bukkit and NMS is Paper's own
  `CraftItemStack` path. Whether every component round-trips byte for byte
  is an **Assumption** to verify in SA1, with `serializeAsBytes` on randomized
  component-heavy stacks.

### 2.3 Unified building blocks (Static, repository)

- **Integrated host (SC8).** Unified Client already runs the companion core
  (`server/common`) on its own integrated server for the owner. That is
  the path for native singleplayer (G3): the same server code, with no
  client-side world mutation.
- **Protocol V1.**
  - One channel, frames without `ItemStack`, NBT or registry types.
  - 256-byte serverbound and 4096-byte clientbound limits.
  - Fixed validation order, revisions, rate limits and request ids with replay protection.
  - SC9.2 already added a typed **write** path (`ADMIN_REQUEST` and `ADMIN_RESULT` with `SET`): authorization on every request, revisions, idempotent request ids and per-session rate limits. SA can follow that pattern.
- **IS1.** `SortOperation` drives guarded vanilla clicks on a whitelist of
  menus (inventory, Shulker Box, chest, double chest, barrel, Ender Chest
  by title key) and stops on `stateId` changes. That design did not pass
  PO acceptance and is not modified here (§11).
- **Modular inventory GUI.** MG1–MG3 shipped a placement coordinator for
  side contributions, Option B in the discovery. It does not assume fixed
  space; panels collapse when they do not fit.

## 3. Verified platform feasibility matrix

| Parent | Vanilla client alone | Singleplayer (integrated host) | Unified Server Fabric | Unified Server Paper 26.3 | Paper 26.4 |
| --- | --- | --- | --- | --- | --- |
| Player inventory | Read-only preview | Feasible (Inferred) | Feasible (Inferred) | Feasible via Bukkit API (Inferred) | Blocked (no stable build) |
| Hotbar, no screen open | Read-only preview | Feasible for the panel when the inventory screen opens; no world-screen interaction proposed (Q-SA3) | Same | Same | Blocked |
| Chest, double chest, trapped chest | Read-only preview | Feasible (Inferred) | Feasible | Feasible | Blocked |
| Barrel | Read-only preview | Feasible | Feasible | Feasible | Blocked |
| Ender Chest | Read-only preview | Feasible: the menu's container is the player's own `PlayerEnderChestContainer` | Feasible | Feasible (`getEnderChest`) | Blocked |
| Open placed Shulker Box | Not applicable: a box inside a box is impossible (G7) | — | — | — | — |
| Other storage menus (hopper, dispenser, dropper, crafter) | Read-only | **[Open]** Q-SA2; first release proposes chests, barrel and Ender Chest only | | | |
| Modded or renamed containers | Read-only | Declined (vanilla menu and title whitelist, as IS1) | | | |
| NeoForge, Forge | Read-only | Not ported (R4-S1 §22.5) | | | |

"Feasible" is Inferred from §2. **Nothing was run in SA0.** SA1 turns each
cell into Verified evidence (§12).

## 4. Existing mods (public descriptions only)

| Mod | Described behaviour | Takeaway |
| --- | --- | --- |
| [Easy Shulker Boxes](https://modrinth.com/mod/easy-shulker-boxes) | Bundle-like insert and extract by clicking items onto a box and the reverse; open from inventory; Ender Chest support; data-pack driven; **required on both client and server** | Confirms G1 needs server code |
| [Quick Shulker](https://modrinth.com/mod/quickshulker) | Opens Shulker Boxes (and Ender Chests, crafting tables) from the inventory with a key | Separate-menu model |
| [OpenShulker](https://modrinth.com/mod/open-shulker) | Hover and press a key to open | Separate-menu model |
| [Builder's Shulkers](https://www.curseforge.com/minecraft/mc-mods/builders-shulkers) | Right-click a box in the inventory to open it; place blocks from a hotbar box | Separate-menu model; hotbar use |
| [Packed Inventory](https://www.curseforge.com/minecraft/mc-mods/packed-inventory) | Press a key over a box to manage its contents in place | Closest to the contextual panel |
| [Smart Shulker Unboxer](https://modrinth.com/mod/smart-shulker-unboxer) | Opens a held box; the page notes server installation for full syncing | Server required |
| [Shulker Box Tooltip](https://curseforge.com/minecraft/mc-mods/shulkerboxtooltip) | Preview only (already the reference for Shulker Preview) | — |

Pattern: every writable design needs the server. Most replace the parent
screen with a separate menu. Only Packed Inventory describes in-place
management. None of these pages states the inventory-safety rules SA needs.

## 5. Architecture alternatives

| | A. Bundle-like direct interactions | B. Contextual panel (parent menu stays open, typed operations) | C. Server-authoritative virtual menu (one combined vanilla menu) | D. Separate menu or screen (box opened as its own menu) | E. Combined A + B |
| --- | --- | --- | --- | --- | --- |
| How | Cursor or scroll actions on the box slot become typed operations | A Unified panel shows the 27 slots next to the parent; clicks become typed operations; the server mutates the box item inside the parent menu | The server replaces the parent with a generic menu holding box + parent + player slots | Server opens a `ShulkerBoxMenu`-like menu backed by the item | One operation engine, two front ends |
| Parent stays usable | Yes | **Yes** | Only if all slots fit: player 36 + box 27 = 63 fits `generic_9x6` + inventory; **chest 27 + box 27 + player 36 does not** (no vanilla menu type exceeds 9×6 + 36) | **No** (closes the parent; G2 fails) | Yes |
| Vanilla client compatibility | n/a (Unified only) | n/a | Vanilla menus, but custom layout semantics | Vanilla menu | n/a |
| Write path | Typed ops | Typed ops | Vanilla clicks on a virtual container | Vanilla clicks | Typed ops |
| Atomicity | One op, one tick | One op, one tick | Write-back on every change (dupe risk if the source item moves, the classic "backpack" bug class) | Same write-back risk | One op, one tick |
| Inventory Sort inside the box | Hard | **Natural** (op = permutation) | Possible via clicks | Possible via clicks | Natural |
| GUI space | None | Needs placement (§10) | Fixed vanilla size | Fixed | Needs placement |
| Risk | Low | Medium | **High** (live write-back of an item-backed container) | High, and fails G2 | Medium |

C and D look simpler, but they make an item-backed container live while
the source item can move. That is the well-known duplication class: the
box is thrown, moved by another viewer, hoppered or taken by a death drop
while its virtual menu still writes back. Both would need write-back
guards on every tick. D also violates G2.

## 6. Recommended architecture [Proposed]

**E: one server-authoritative operation engine with two front ends**,
quick actions (A) and the contextual panel (B). Nothing in it is a generic
inventory API.

1. **Operation engine** in `server/common`, for Fabric and the integrated
   host, with a Bukkit-API twin in `plugins/paper`. Both share a
   platform-neutral planner in `libs/protocol`, as `ShulkerBoxSummary` is
   shared. Each request is one typed operation:

   | Operation | Meaning |
   | --- | --- |
   | `EXTRACT` | Box slot → cursor, or → first parent slot by vanilla quick-move rules |
   | `INSERT` | Cursor or a parent slot → box slot or first fit |
   | `SWAP` | Cursor ↔ box slot |
   | `SELECT` | Quick-access selection index (no mutation) |
   | `SORT` | Box-internal permutation and merge (future, §11) |

   Each request carries exact counts.
2. **The parent menu stays the vanilla one.** The engine changes only:
   - the source box item's `CONTAINER` component;
   - the referenced parent slot or the menu's carried stack.

   It then calls the menu's ordinary change broadcast, so clients see
   vanilla slot updates. No custom item sync and no second menu.
3. **Each operation is validated and applied in one server-thread call.**
   Nothing stays open between ticks. The client holds only a view and is
   always resynced from vanilla updates.
4. **The client never predicts writes in v1.** The panel shows a pending
   state until the vanilla slot update arrives (one round trip). Prediction
   with rollback is deferred.
5. **Singleplayer.** The integrated host registers the capability for the
   owner, as in SC8, and runs the same engine on the integrated server
   thread.
6. **Fallback.** Without the capability the box behaves as today:
   - Shulker Preview stays read-only.
   - Vanilla clicks keep their vanilla meaning.
   - No client-side "simulation" ever writes.

## 7. Protocol and permission boundaries [Proposed]

- **Capability** `unified:shulker_access`, schema 1. It is advertised only
  when the policy enables it and the player holds the permission (§7.3).
  It is a **write capability**: the first under Protocol V1 besides SC9.2
  administration. Adding it needs PO approval (Q-SA1), because R4-S1
  deferred inventory mutation.
- **Frames.** Additive V1 extension frames, `ACTION_REQUEST` and
  `ACTION_RESULT`, following the SC9.2 pattern (typed, not command text).
  Older clients and servers ignore them (protocol §10).

### 7.1 Request fields (serverbound, ≤ 256 bytes)

| Field | Type | Purpose |
| --- | --- | --- |
| request id | varint | Idempotency and replay (SC9.2 rules: repeated id replays the stored result) |
| capability schema | u8 | |
| operation | u8 | One of §6 |
| menu token | varint | Server-issued per open parent menu (Fabric: derived from `containerId`; Paper: per-view token); stale token → `STALE` |
| box slot | varint | Raw slot index of the box in the parent menu |
| box fingerprint | i64 | Fingerprint of the box item **including all components** (§7.2) |
| parent revision | i64 | Fingerprint of the parent slots involved + carried stack |
| inner slot | u8 | 0–26 |
| other slot | varint or "cursor" | Destination or source in the parent |
| count | varint | Exact; ≤ the stack limit |

No `ItemStack`, NBT, component data or item id crosses the wire. The
server reads items only from its own menu.

### 7.2 Fingerprints and revisions

A fingerprint is a 64-bit hash of the stack's full vanilla encoding, as
Shulker Summary revisions are equality-only (SC8 §14.4). Each platform
must compute the same value for the same stack. The cross-platform
encoding is a risk: Fabric hashes its own codec output, and Paper needs a
stable encoding without NMS. Options:

- hash `serializeAsBytes()` (Paper) and the matching vanilla codec (Fabric);
- use per-platform tokens that the server issues in a `STATE` reply and the client echoes.

The second avoids cross-platform equality entirely and is preferred
(Q-SA5).

### 7.3 Results and authorization

`ACTION_RESULT` is `OK` (new parent revision), `STALE`, `DENIED`,
`INVALID`, `UNAVAILABLE` or `BUSY`. Every failure leaves the inventory
unchanged.

- **Policy key** `providers.shulker_access`: **off by default** on remote
  companions, like Shulker Summary. Default on the integrated host is
  Q-SA4.
- **Permissions.**
  - Paper: a new `unified.shulker_access` node (default `false`; grant explicitly).
  - Fabric: Fabric Permission API with an operator fallback.
  - Checked on **every request**, so revocation applies to the next operation, and the next negotiation removes the capability.
- **Rate limits.** A per-session token bucket, plus the existing global
  per-tick budget. Proposed values: 20 operations per second and 64 per
  burst.

Never in scope: arbitrary slot writes, NBT or component writes, item
creation, remote container access (block positions), or access to a
parent menu the player does not have open.

## 8. Data ownership and synchronization

| Data | Owner | Client copy |
| --- | --- | --- |
| Box contents (`CONTAINER` component) | Server menu slot | Vanilla slot sync; the panel renders it read-only |
| Parent slots, carried stack | Server menu | Vanilla sync |
| Menu token, revisions | Server (issued per open menu, dropped on close) | Echoed only |
| Quick-access selection index | Client UI (Q-SA3: optionally mirrored like bundles) | — |
| Panel open or closed, placement | Client settings (`qol_unified` config) | — |
| Policy and permissions | Server config files (unchanged paths, R4-S1 §22.6) | Capability presence only |

Nothing new is stored in the world or in save data. Removing Unified
leaves normal Shulker Box items (vanilla world compatibility contract).

## 9. Inventory safety invariants [Proposed requirements]

Every write operation must satisfy all of the following. The server checks
them in this order, on the server thread, **before any mutation**. The
first failure aborts with no change.

1. **Session and authorization.** The player has a negotiated session; the policy is on and the permission is held now (revocation is immediate); the per-session rate limit is not exceeded.
2. **Current parent menu.**
   - The player's open menu is the one the token names.
   - Fabric: same object and `containerId`, `stillValid(player)`, a whitelisted vanilla menu class and size.
   - Paper: the same `InventoryView` object and a whitelisted `InventoryType` and size.
   - The player is not a spectator and not dead.
3. **Exact source.**
   - The box slot index is valid.
   - The item there is a Shulker Box (`ITEMS_SHULKER_BOXES`, or `BlockItem` of `ShulkerBoxBlock`) of count 1.
   - It has no `container_loot`.
   - Its fingerprint equals the request's. Any change since the client rendered it means `STALE`.
4. **Parent revision.** The involved parent slots and the carried stack match the request's revision; otherwise `STALE`. This covers the source box having moved or been removed and another viewer having changed the chest.
5. **Item rules.**
   - No item that fails `canFitInsideContainerItems()` enters a box (G7: Shulker Boxes refused, bundles allowed, as vanilla).
   - Vanilla slot rules apply to the parent destination (`Slot.mayPlace`, `mayPickup`, armour and offhand restrictions, result slots never).
   - Stack limits are `min(item max stack size, slot or container limit)`.
   - Merging only identical items with identical components (`ItemStack.isSameItemSameComponents`).
6. **Conservation.**
   - Compute the full result first.
   - Assert, for every item-and-components key, that the total count across box, involved parent slots and cursor before equals after, with nothing created, destroyed or altered.
   - Assert that every component of every moved stack, and of the box except `CONTAINER`, is byte-identical.
   - Then apply.
7. **Atomic apply.** All writes happen in one call with no event dispatch or callback between them (Fabric). Paper uses only `setItem` and `setCursor`, which fire no events (§2.2); a failure between writes restores the before-state captured in step 6.
8. **Broadcast.** Call the menu's change broadcast (Fabric) or rely on Paper's slot tracking. Reply `OK` with the new revision.

Lifecycle rules:

- **Concurrency.** Two players with the same chest open share its container. The server thread serializes operations, and steps 3–4 make the second one `STALE`. No locks span ticks.
- **Moving or removing the source box** (click, hopper, another viewer, death, drop): the next request is `STALE` (step 3 or 4). Because nothing is held open, nothing can be written back later.
- **Closing the parent, disconnecting, stopping or restarting the server:**
  - The token dies with the menu or session.
  - In-flight requests become `STALE` or are dropped.
  - Nothing is pending server-side, so nothing is lost.
  - The vanilla carried stack follows vanilla close rules (returned or dropped).
- **Duplicates and replays.** Request ids are unique per session. A repeated id replays the stored result without re-applying (SC9.2 rule). Ids from old sessions are meaningless.
- **Cursor ownership.** The cursor is always the vanilla `carried` stack of the parent menu. SA reads and writes it only inside an operation and never keeps a private cursor. A failed or stale operation leaves it unchanged, and the client recovers through vanilla sync.
- **Mixed input.** Vanilla clicks on the parent stay vanilla. Their `stateId` advance changes the revision, so a racing SA request becomes `STALE`. The reverse case is handled by vanilla's `stateId` resync.
- **Never:** a dupe-prone write-back container, arbitrary mutation, or operations while the parent is not open.

## 10. UI layout alternatives [Proposed]

| Layout | Description | Pros | Cons |
| --- | --- | --- | --- |
| L1 Side panel | 9×3 grid beside the parent screen, placed by the modular GUI coordinator (a new contribution) | Parent fully visible; consistent with Inventory Search and Tabs | Width may be unavailable at large GUI scales or with recipe viewers; must collapse |
| L2 Overlay over the parent's player rows | Grid drawn over the player inventory area while active | Always fits | Hides parent slots (conflicts with G2 for those rows) |
| L3 Anchored popover near the hovered box | Small grid next to the box slot, like a bundle tooltip that accepts clicks | Fast; matches G1 | Can cover other slots; needs focus rules |
| L4 Quick access only | Scroll over the box to select an inner slot; click actions on the selection | No extra space | No full view |

Recommendation:

- Use **L4 for quick access** and **L1 for the full panel**.
- When L1 does not fit, fall back to **L3**, then to L4 only.
- Placement goes through the modular GUI coordinator, never fixed coordinates.
- The panel must avoid:
  - Inventory Search's field;
  - Inventory Sort's buttons (current and future);
  - recipe-book and recipe-viewer exclusion zones (JEI, REI and EMI ranges per RV1–RV4);
  - other mods' widgets detected through the coordinator's bounds.

Accessibility: keyboard focus order, narration of slot contents, the
theme model (MG §6) and both `en_us` and `pt_br` strings.

## 11. Future Inventory Sort integration [Requirements only; IS1 untouched]

1. **Sorting inside the panel.** A `SORT` operation is a server-side
   permutation and merge of the 27 inner slots. It is one atomic operation
   under §9, so it needs no click sequence.
2. **Sorting parents that contain boxes.** The sort engine treats boxes as
   opaque items (identity = full fingerprint). It never opens or alters
   their contents implicitly.
3. **Shulker-first and content-aware ordering.** These are comparator
   options for boxes:
   - colour;
   - predominant item, using Shulker Preview's rule (§15.1) and the shared `ShulkerBoxSummary`;
   - fullness.
4. **Auto-sort before closing.** Run while the menu is still open, as
   ordinary operations, before the close packet. It needs a deadline: a
   pending sort never delays or blocks closing. It aborts on `STALE`.
5. **Compact visual toggle** for automatic sorting. It is a contribution in
   the same coordinator, with state in client settings.
6. **Shared safe operation coordination.**
   - One per-session operation queue on the client: at most one in flight per menu.
   - Shared stale rules.
   - One server engine for SA and the redesigned sort, so they cannot interleave unsafely.

   The Inventory Sort redesign specification should reuse §9 instead of
   driving vanilla clicks (Q-SA8).

## 12. Autonomous acceptance requirements [Proposed]

All AT0 rules apply:

- autonomous input;
- silent audio;
- one instance by default and at most two scenarios on the desktop;
- 30 FPS;
- HDMI-A-1 placement;
- frozen artifacts with SHA-256;
- PO-authorized EULA fixtures.

Cases, each on the integrated host, Fabric dedicated TCP and Paper 26.3
dedicated TCP. 26.4 runs Fabric only until Paper is stable.

| Id | Scenario | Pass condition |
| --- | --- | --- |
| SA-AC-01 | Capability presence and absence (vanilla server, policy off, permission missing) | Read-only Preview; no request sent |
| SA-AC-02 | Each operation in each parent (inventory, hotbar via inventory screen, chest, double chest, barrel, Ender Chest) | Expected slots; conservation oracle |
| SA-AC-03 | Component preservation: names, enchantments, custom data, damage, lore, nested bundles, potions, written books | Byte-identical per stack (`serializeAsBytes` on Paper, codec bytes on Fabric) |
| SA-AC-04 | G7: a shulker into a shulker via every path | Refused; nothing moves |
| SA-AC-05 | Stale: box moved by a vanilla click, by another player, by a hopper, thrown, death | `STALE`; no change |
| SA-AC-06 | Two players on one chest racing on the same box | One `OK`, one `STALE`; totals conserved |
| SA-AC-07 | Close the parent mid-flight, disconnect, server restart | No loss or duplication (item totals before and after) |
| SA-AC-08 | Permission revoked between operations (LuckPerms on Paper) | Next request `DENIED` |
| SA-AC-09 | Replay and duplicate request ids, rate-limit burst | Single application; `BUSY` |
| SA-AC-10 | Cursor recovery after `STALE` and failures | Cursor unchanged and synced |
| SA-AC-11 | Loot-table box, full box, stack limits, 99-stack items | Refused or capped by vanilla rules |
| SA-AC-12 | Panel layout at GUI scales 1–4 and small windows, with Inventory Search, Sort buttons and recipe book | No overlap; collapse fallback; screenshots |
| SA-AC-13 | Mod removal | World loads in vanilla; boxes intact |
| SA-AC-14 | Randomized property test (unit, no game): random boxes, parents and operation sequences | Conservation and component identity on every step |

Every case records item totals before and after as structured evidence.

## 13. PO decisions required

| Id | Decision | Recommendation |
| --- | --- | --- |
| Q-SA1 | Allow the first inventory-mutating capability under Protocol V1 (additive `ACTION_REQUEST` and `ACTION_RESULT`) | Yes, scoped to `unified:shulker_access` only |
| Q-SA2 | Parent menu list for the first release | Inventory, chest, double chest, trapped chest, barrel, Ender Chest; hopper, dispenser and dropper later |
| Q-SA3 | Hotbar: only through the inventory screen, or also a no-screen held-box action? | Inventory screen only (no world-screen writes) |
| Q-SA4 | Defaults: remote policy off and permission false; integrated host on? | Remote off; integrated host on |
| Q-SA5 | Revision model: cross-platform fingerprints or server-issued state tokens | Server-issued tokens |
| Q-SA6 | Paper: fire a cancellable Unified event or a synthetic `InventoryClickEvent` so protection plugins can veto | A cancellable Unified event plus a startup warning like Shulker Summary's; no synthetic vanilla events |
| Q-SA7 | Client prediction | None in v1 |
| Q-SA8 | The Inventory Sort redesign builds on the SA operation engine | Yes, decided in its own specification |
| Q-SA9 | LAN guests on an integrated host | Not in v1 (owner only, as SC8) |
| Q-SA10 | UI: L4 + L1 with L3 fallback; key bindings and mouse gestures | As recommended, details in the SA spec |

## 14. Recommended implementation batches [Proposed]

| Batch | Content | Exit criteria |
| --- | --- | --- |
| **SA1** | Specification. Prototype tests, development only: component round trip on Fabric and Paper; vanilla slot sync of a changed box inside an open chest; stale detection | Spec approved; Q-SA1–Q-SA10 decided; §3 matrix Verified |
| **SA2** | Operation engine and planner (shared, unit and property tests), integrated host only, panel L1 and quick access L4 | SA-AC-01–05, 10–14 on the integrated host |
| **SA3** | Unified Server Fabric: policy, permission, frames, administration status | SA-AC-01–11 on Fabric dedicated TCP |
| **SA4** | Unified Server Paper (Bukkit API only) | Same on Paper 26.3, including LuckPerms; 26.4 Paper stays blocked |
| **SA5** | Release hardening: 26.4 Fabric, layout matrix, docs, website, manual QA entries | Release-profile cases |
| Later | Inventory Sort redesign on the shared engine (separate brief) | — |
