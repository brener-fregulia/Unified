# Shulker Access V1

Interactive access to vanilla Shulker Boxes while they stay inside another
inventory, which itself stays open. Applies to Unified Client, the
integrated-server host and Unified Server (Fabric and Paper).

- **Status:** SA1 specification and runtime feasibility (2026-12-14).
- **Discovery:** [SA0](../../discovery/shulker-access-sa0.md).
- **Protocol draft:** [Shulker Access protocol extension](../../specifications/shulker-access-protocol-v1-draft.md).
- **Evidence:** [evidence](shulker-access-v1/evidence/) and [screenshots](shulker-access-v1/screenshots/).

The decisions in §1 are **[Approved 2026-12-14, PO]**. Everything else is
**[Proposed]** until the PO reviews SA1, and nothing here is implemented
in a distributed artifact. The SA1 prototypes are development-only code
in `tests/server-runtime` (§14).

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
15. Remaining PO decisions
16. Batches SA2–SA5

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
| Two real clients on one chest | Not run (SA3 acceptance) | Not run | Not run (SA4) |
| Paper 26.4 | — | — | Blocked: no stable Paper build |

## 4. Architecture [Proposed]

One **server-authoritative operation engine** with two client front ends:
quick access (§10.2) and the 9×3 panel (§10.3).

- **Fabric and the integrated host:** the engine lives in `server/common`.
- **Paper:** a Bukkit-API twin lives in `plugins/paper`, with no NMS.
- **Shared code:** a platform-neutral planner (`libs/protocol` or `libs/core`) computes plans and conservation checks.

The parent menu is always the vanilla one. The engine writes exactly two
things: the source box's `CONTAINER` component (copy-on-write) and either
the cursor or one parent slot. Vanilla menu synchronization carries the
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
2. **Token.** It exists and is unexpired, and it is bound to the following, all equal:
   - the connection and the session;
   - the open menu object (Fabric) or view object (Paper);
   - the menu **generation**: a server counter per opened menu, so a reused vanilla `containerId` never revives a token (Verified);
   - the raw source slot;
   - the exact source stack: the same slot stack object on Fabric; on Paper an equal copy (`ItemStack.equals`, every component).

   **Never byte equality:** the encodings are not canonical (§3).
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
   - Write the box, then the cursor or parent slot, in one call.
   - Any exception restores both before-states (Verified with an injected failure) and answers `UNAVAILABLE`.
   - Read back and compare with the plan.
   - The token is consumed; a fresh one is returned.
9. **Broadcast.** On Fabric, call `broadcastChanges()`; Paper tracks its own slot changes.

Lifecycle:

- **Close, disconnect, stop or restart:** tokens die with the menu or the session.
- **Nothing pending:** no state outlives one call, so nothing can be written later.
- **The cursor** is the vanilla carried stack and follows vanilla close rules.

## 7. Synchronization and client behaviour [Proposed]

- **Client view.** The client shows only what vanilla sync gives it, and
  issues no writes or predictions (Q-SA7).
- **In flight.** While a request is in flight:
  - the panel shows the affected slots as pending;
  - further requests for that box wait (one in flight per box; a small per-menu queue).
- **Two independent outcomes**, in either order:
  1. `ACTION_RESULT` (`OK` with a new token, or a failure status);
  2. the vanilla slot and cursor updates.
- **Rules:**
  - **Vanilla updates are the only source of displayed contents.**
  - `OK` only releases the pending state and stores the new token; it never edits the view.
  - `OK` first: keep showing pending until the slot update for the box arrives, or 10 ticks pass.
    - In practice the update comes in the same server tick: Verified sync with no extra request.
  - Slot update first: render it, and keep pending until the result arrives.
  - A failure status drops pending and the token, and requests a fresh token. Contents stay as vanilla last sent them.
  - **No result within 5 s:** treat the operation as unknown, not successful.
    - Drop the token and request a fresh one.
    - Show the box as vanilla shows it.
- **Closing the parent** discards the client state for it.

## 8. Authorization and configuration [Proposed]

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

## 9. Paper specifics [Proposed]

- **Bukkit API only.** Relies on `ItemContainerContents`, `getData` and
  `setData`, `InventoryView` and `ItemFactory`. Verified on 26.3-273.
  New Paper NMS needs a separate PO decision.
- **Event.** `UnifiedShulkerAccessEvent` is cancellable. It carries the
  player, the view, the raw source slot, the operation and read-only
  copies of the involved stacks. The engine revalidates everything after
  the listeners run.
- **Protection-plugin limitation.** Plugins that only watch
  `InventoryClickEvent` or `InventoryDragEvent` do **not** see Shulker
  Access operations: `setItem` and `setCursor` fire no click events.
  - The server logs a startup warning while the provider is on, as Shulker Summary does.
  - Administrators must grant the permission deliberately.
  - Synthetic vanilla click events are never fired (Q-SA6).
- **Identity.** Paper exposes no menu state id. The view object (stable
  while open, Verified) plus a generation counter from open and close
  events stands in for it.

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
or one suppressed (Q-SA12).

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

### 10.4 Unresolved gestures and bindings (for the PO; no defaults invented)

| Id | Question |
| --- | --- |
| G-1 | How to open the panel: a key while hovering a box, a modifier-click, a click on the outlined box, or several? |
| G-2 | Quick access: does the wheel need a modifier, given Mouse Tweaks' wheel transfer and the hotbar wheel? |
| G-3 | Quick access actions: which button extracts the selection (all, half) and which inserts the cursor; does right-click mirror the bundle? |
| G-4 | Panel slots: does shift-click quick-move in and out like vanilla; are drag-distribution and double-click collect supported in V1? |
| G-5 | Closing the panel: Escape first closes the panel and not the parent? Clicking the box again? |
| G-6 | Keyboard: focusable panel slots and keys to move the selection (accessibility) |
| G-7 | Default placement preference (automatic, or a fixed side) and whether users can choose it |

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

## 15. Remaining PO decisions

| Id | Decision | Recommendation |
| --- | --- | --- |
| Q-SA11 | Gestures and bindings G-1 to G-7 (§10.4) | PO to choose; SA2 implements the choice |
| Q-SA12 | Quick access and Shulker Preview together: merge into one tooltip or suppress the preview while selecting | Merge: the preview gains the selection highlight |
| Q-SA13 | Fabric permission fallback when no permission mod is present: operators only (level 2) or nobody | Operators only |
| Q-SA14 | Paper startup warning wording and whether to require an extra "I understand" policy flag | Warning only |
| Q-SA15 | Panel availability when only the popover fits (it covers parent slots) | Allow, closable with Escape |
| Q-SA16 | Rate limits: 20 operations/s per session, burst 64 | Accept |
| Q-SA17 | The auto-sort close deadline (§11.7), proposed 250 ms | Decide in the Inventory Sort redesign |

## 16. Batches SA2–SA5 [Proposed]

| Batch | Scope | Out of scope | Exit |
| --- | --- | --- | --- |
| **SA2** | Shared planner and conservation; the integrated-host engine (Fabric `server/common`); protocol extension frames and client session handling; the 9×3 panel and quick access on the client; settings and localization | Dedicated servers, Paper, Inventory Sort | SA-AC-01–05, 10–16 on the integrated host, 26.3 and 26.4; packaging guard unchanged or updated in the same commit |
| **SA3** | Unified Server Fabric: policy, permission, administration status, frames, rate limits | Paper | SA-AC-01–11, 15–16 on Fabric dedicated TCP (26.3, 26.4), including two real clients |
| **SA4** | Unified Server Paper (Bukkit API only): event, warning, permission | NMS; Paper 26.4 while it has no stable build | The same on Paper 26.3 TCP plus SA-AC-17, LuckPerms |
| **SA5** | Release hardening: layout matrix (scales 1–4, small windows, JEI, REI and EMI), docs, website, changelogs, manual QA entries | Inventory Sort redesign | Acceptance profile includes the SA cases |
| Later | Inventory Sort redesign on the shared engine (§11), its own brief | — | — |
