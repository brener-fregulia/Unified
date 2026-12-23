# SA5: Shulker Access completion (2026-12-23)

**Accepted for progression by the PO on 2026-12-23**, within the qualified
scope below. Its manual checks stay pending.

PO brief of 2026-12-23. Starting HEAD `987c597`; code `04488ba`. The
transaction engine, Protocol V1, schema 2 and every capability are
**unchanged**: SA5 adds no operation on the wire.

| Investigation | Result |
| --- | --- |
| 1–3. Dropping one item or a stack | **Stays at its safety gate.** Conservation cannot be guaranteed; counterexamples now run on Fabric and Paper ([below](#dropping)) |
| 4. Lithium storage | **Stays refused**, now with the reason proved on its real class ([below](#lithium)) |
| 5. Storage and concurrency gaps | Reviewed; none needs a code change ([below](#storage-and-concurrency)) |
| 6. Interaction consistency | **Two defects found and fixed**, one gap closed ([below](#interactions)) |
| 7. `BUSY` on Alt quick access | **Implemented** with SA4.1's bounded recovery; also for the swap keys, which lacked it too |

## Dropping

Pressing the drop key over a shown cell is still refused. **It already takes
only two inputs to drop from a box safely:** click the stack (Unified's atomic
extraction), then click outside the window (vanilla's own drop).

**The question is whether one operation can remove an item from the box and
create the item entity with nothing lost or duplicated. It cannot,** because
other code runs inside the creation and vanilla hides its result.

`DropBoundary` (in `SA3-STORAGE`) runs vanilla's own drop on a real Fabric
server, with a listener on Fabric's public `ENTITY_LOAD` event. Seven items:

| Case | Items left | What the caller sees |
| --- | --- | --- |
| Control: no listener | 7 | entity, not removed |
| A listener discards the entity | **0** | entity, removed, holding 7 |
| A listener moves the stack elsewhere, then discards the entity | 7 | entity, removed, holding 7 |
| Entity created before the removal | — | the listener counts **14** |
| `addFreshEntity` refuses (identifier in use) | — | `false`, which `drop` ignores; the entity looks normal |
| Vanilla's click outside the window, with the discarding listener | **0** | nothing |

Rows two and three are the proof. **The caller sees the same thing when the
stack was lost and when it was moved**, but the correct reaction is opposite:
giving it back repairs the first and duplicates the second. No check
afterwards can separate them, so any repair is a guess.

On Paper 26.3 (builds 273 and 277, `SA4-PAPER-TCP`), with the stack on the
cursor and a real click outside the window:

| Plugin | Diamond swords | Why |
| --- | --- | --- |
| None | 2 → 2 | |
| Cancels `PlayerDropItemEvent`, room in the inventory | 2 → 2 | Paper gives the stack back |
| Cancels `PlayerDropItemEvent`, **inventory full** | 2 → **1** | Paper's `LivingEntity.drop` ignores what `addItem` could not store |
| Cancels `ItemSpawnEvent` | 2 → **1** | Paper ignores the refused spawn |

These two losses are Paper's own behavior and happen without Unified.

Other designs, rejected by reasoning rather than by a run:

- **Create an empty entity, fill it at the commit.** Listeners would see an
  empty stack, so a protection plugin that decides by item is bypassed.
- **Fire Paper's drop event before the commit.** A listener that takes the
  item then duplicates it; fired afterwards, a cancellation needs a give-back.
- **Escrow or a journal.** It would survive a crash, but it does not answer
  "lost or moved", and it needs the PO's approval.

**Q-SA5-1 [Approved 2026-12-23, PO]: keep the gate.** Direct dropping stays
disabled. The options were:

| Option | Effect |
| --- | --- |
| **Keep the gate (chosen)** | Nothing changes; two inputs, as above |
| Drop key = extraction to the cursor, then vanilla's click outside | No loss from Unified, and no worse than the drop key in a placed box, but **not exact conservation**: the losses above can happen. A full stack needs no protocol change. A single item needs a new negotiated capability (extract one) |

## Lithium

`LithiumStackList` replaces a chest's list when a hopper touches it. Its
bytecode is identical in 0.26.6 (26.3) and 0.27.0 (26.4). On the real class, in
`SA3-STORAGE+optimized` on both targets:

- **Through its `set`:** Lithium's change listener runs **between two cells** of
  one publication and sees the first written and the second not. `set` also
  subscribes to each stack, which can throw halfway.
- **Around it** (its inner array): `occupiedSlots` stays wrong, and hoppers and
  comparators use it.

The engine's guarantee is "no foreign code between the first write and the
last", so neither way qualifies. Supporting it needs a batch operation inside
Lithium, or changing its internals, which the brief excludes. The refusal is
clean: no tab, Shulker Preview keeps working, Lithium is untouched. Only
containers a hopper has touched are affected.

## Storage and concurrency

| Gap | Decision |
| --- | --- |
| Hopper, dispenser, crafter, minecart and modded containers | Stay read-only; new parents are new scope (Q-SA2) |
| Two players on parents other than a shared chest | Not a separate risk: one server thread, one token rule, and the per-parent checks are the same code. The race itself stays tested on the chest |
| A frame sent from inside an operation | Was only reasoned; now a test ([TR1.1](../development/coverage.md#paths-found-and-closed)) |
| Permission or view changed between ticks | Same |
| Crash durability | Unchanged: vanilla's own saving, no journal |

## Interactions

| Input | Before | Now |
| --- | --- | --- |
| Number, offhand or drop key over the **floating panel** | **Defect:** vanilla acted on the parent slot *hidden under* the panel. Reproduced: 5 dirt left the chest | The panel owns them. Swap keys act on the panel's cell, as in a tab; the drop key does nothing |
| A digit typed in the **search field**, pointer over a shown cell | **Defect:** the cell was swapped with the hotbar | It is only text |
| Alt + left or right-click on a box | A `BUSY` answer lost the click | Bounded recovery |
| Alt + Shift + click with the panel open | Same | Same |
| Number and offhand keys over a cell | Same (not known before) | Same |
| Clicks, drags, wheel, even split, double-click | Consistent | Unchanged |

Neither defect lost items: both were ordinary, visible, server-approved
moves that the player did not ask for.

**Recovery contract (SA4.1, unchanged).** Only an explicit `BUSY`, which the
server sends before reading the request. At most four more attempts, with
50–400 ms between them, only while the box, the cursor, the swapped stack and
the revision are what the player saw. An unknown outcome is never retried.

## Acceptance

Plan `sa5`, from commit `04488ba`, clean tree. Hidden windows, silent audio.

| Run | Cases | Result |
| --- | --- | --- |
| `run-ax8pf2g1` (plan `sa5-prefix`) | `SA2-FABRIC`, `SA3-STORAGE`, `SA3-TCP` **before the fix** | **FAIL ×3.** `SA2-FABRIC` and `SA3-TCP`: the two defects, as intended. `SA3-STORAGE`: an error in the new test (it counted flint already in the world), corrected |
| `run-xyh99pf2` | Fast 26.3, Shulker Access: 12 scenarios, 8 with Sodium, Lithium and others | PASS |
| `run-iw4rrswj` | `SA3-TCP`, `SA4-PAPER-TCP` (273), `SA4-PAPER-TCP-277`, `SA32-PAPER`, `SA32-PAPER-277`, `SA34-VANILLA` | PASS |
| `run-syfcz509` | Fast 26.4, Shulker Access: 10 scenarios | PASS |
| `run-boz4b1e0` | `SA3-TCP` on 26.4 | PASS |

| Artifact | SHA-256 |
| --- | --- |
| `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `4d5c4669a22c327ab72183983e9faae1a1a106f17a3d61345cb9b4e1d240b7e3` |
| `unified-server-26.3.0-alpha.1-SNAPSHOT.jar` (universal) | `c0905f099f5ac4796155a34b1cf2ac0b2bb5a9ebe5e47191827654a4d8e57135` |
| `unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `b8d177337edad136e07ab2a927a06a0ce68436abe993748038a940b8702ae915` |
| `unified-server-26.4.0-alpha.1-SNAPSHOT.jar` | `f30e86e0534d49b64cf30430c3060410f67a89f565cb06ba3a1d65de46c0fde6` |

The brief's priorities and where each is checked:

| Priority | Scenario |
| --- | --- |
| Conservation, cursor and inventory | Every scenario; faults at each write in `SA3-STORAGE` |
| Spawn failure and cancellation | `SA3-STORAGE` (Fabric), `SA4-PAPER-TCP` (Paper) |
| Two players, closing, disconnecting, revocation | `SA3-TCP`, `SA4-PAPER-TCP` |
| Reentrant callbacks, external changes | `SA4-PAPER-TCP`, `ShulkerDeskTest`, hopper in `SA3-TCP` |
| Older peers | `ShulkerDeskTest` (each capability alone), `SA34-VANILLA`. No older build was run; no frame changed |
| Lithium, unsupported storage | `SA3-STORAGE+optimized`, `AT2-TABS+optimized` |
| Inventory Tabs, hidden parent | `AT2-TABS`, `SA32-PAPER`, `SA2-FABRIC` (O2, O3) |
| Cooperative gestures | `AT2-MOUSE`, `SA3-TCP` |

## Limitations

- Alt + Shift + click with the panel is tested working, but its `BUSY` path
  only through the code it shares with the tested clicks.
- "Typing" means a vanilla text field. JEI's and REI's own search boxes were
  not tested with the pointer over a cell.
- `SA-AC-12`'s layout matrix (scales 1–4 with recipe viewers) was not part of
  this brief's priorities and is still partial.
- Paper 26.4 has no stable build. Paper 26.3 is qualified on 273 and 277 only.
