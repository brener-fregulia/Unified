# SA3 safety review · 2026-12-16

**Status 2026-12-17.** The release-blocker findings below are historical.
The [controlled publication](#controlled-publication) section records the
qualified storage subset and dedicated Fabric evidence that supersede them.
Original full SA3 criteria that remain open are listed there.

## Transaction boundary

The shared engine plans and checks semantic conservation before writing.
It now rejects stored box contents larger than 27 slots before copying
them into the fixed-size planner. Previously, entries outside that
projection could escape the conservation check. A token binds the menu,
slot, source stack reference and semantic copies of the slots and cursor.
Read-back uses full item components and counts. A thrown setter may have
changed its target.

A failure restoring one slot used to skip every remaining restoration.
The engine now attempts the other locations independently and verifies
the combined before-state. It makes at most two restoration passes.
F RESTORE_BEFORE and F RESTORE_AFTER exercise a transient exception
before and after a source restoration with the cursor already changed.
Both check the actual box, cursor, totals and vanilla synchronization.
F ROLLBACK forces an inconclusive result after restoration and checks
resynchronization and session isolation.

**Why dedicated exposure remains blocked.** A permanent inability to
restore one location breaks the proof. For example, during extraction
the box can already be debited when the cursor write fails. If the
box then rejects every restore, restoring the cursor to empty leaves a
deficit. During insertion, restoring only the cursor can instead leave
two copies. This is a control-flow counterexample, not a report of
observed loss in a vanilla world. Resynchronization distributes whatever
state survived. FAULT stops the session but cannot repair the discrepancy.

The server now checks the actual player inventory, the backing type of
three-row chests and barrels, the player's Ender Chest and the size and
class of compound storage. A six-row `CompoundContainer` does not expose
both underlying containers for inspection. The outer type alone cannot
establish their provenance or guarantee reversible setters. A dedicated
adapter must establish the approved vanilla parent whitelist and a
recoverable commit boundary for every affected location, including
persistent write failures and side effects. A release decision cannot
rely on a transient exception test or assume all listeners are benign.

## Observation and session boundary

The [approved additive observation direction](../specifications/shulker-access-protocol-v1-draft.md#sa3-dedicated-observation-approved-direction-po-2026-12-16)
is pending implementation. Schema 1 carries two mismatch checks. A full
counter cycle, correctly predicted click or cursor-only update can reuse
the state id. A collision in the cursor fold can conceal a difference.
The new server copies detect semantic differences after token issuance.
They cannot prove which state preceded issuance, detect every intervening
change that was undone, or establish that a delayed gesture belongs to
a fresh menu generation. In particular the player inventory menu object
may outlive its screen. Do not grant schema 1 on dedicated servers.

Current shared checks include authorization before replay, an eight-token
limit, 16 remembered request/response pairs, rejection of changed payloads
and evicted ids, a single-use token, and a 600-tick expiry. The session
bucket charges authorized replays at 20 frames/s, burst 64. Global
admission remains unchanged. Denial clears the token and replay maps.
A permission transition entirely between requests still needs dedicated
invalidation. No dedicated configuration, counters or permission fallback
were exercised by these checks.

## Acceptance boundary

- SA-AC-01–05, 10–11, 15–16 have integrated evidence only where covered
  by SA2-FABRIC. No dedicated verdict is inferred.
- Dedicated SA-AC-01–11, 15–16 remain blocked on both targets. The
  required three-process scenario has not been registered or run.
  Simultaneous operations, source replacement by another player, hoppers,
  death, invalidation, disconnect, regrant and reconnect over TCP remain
  unqualified. No Paper mutation or SA3.1 implementation is included.
- A real digest collision and a full counter cycle on a live menu remain
  untested. Counter ordering tests are arithmetic checks. No malicious
  traffic was sent to a live service.
- The PO's [consolidated regression](pending-manual-tests.md#consolidated-regression-before-sa3)
  is separate from these automated runs. AT4-01 and the original SA
  manual checks remain open.

## Local validation and evidence

The evidence paths below are relative to `build/acceptance/`. Each
completed run has `results.json`, `junit.xml`, per-case logs and
framebuffers. All gameplay was launched by the runner under its governor.
These are development builds on dirty worktrees. Compare the artifact
hashes, not the base commit alone.

### Earlier scoped regressions

| Fabric | Baseline SA2, IS1-SORT, integrated administration | Fast Settings, Keyboard Map, Inventory Search, Mouse Tweaks, Preview and SA2 |
| --- | --- | --- |
| 26.3 | `run-6xyzsd_3` (3 PASS) | `run-edrx4vr8` (10 PASS) |
| 26.4 | `run-oq8j5bq6` (3 PASS) | `run-ate8kaha` (10 PASS) |

These runs preceded final frame combination, parent type, destination
limit and selection validity checks. The original 26.3 development run
`run-qyzearfl` had 9 PASS and 1 FAIL. TestInput supplied a Shift key
state but no Shift bit on vanilla's mouse event. That put dirt on the
cursor and invalidated later steps. The corrected fixture drives the
mouse handler with the modifier bit and checks both directions and the
empty cursor. The earlier sandbox setup error in `run-gjwy4zti` produced
no verdict. The first 26.4 Gradle invocation failed saving the
configuration cache for adaptMain. Both final builds ran with
`--no-configuration-cache`.

### Reproduction

Run sequentially for each MC target (26.3 and 26.4) with Java 25 and
the PO-authorized Fabric fixture. The server feature includes existing
administration TCP regression, which cannot qualify dedicated Shulker
Access.

```sh
./gradlew --offline --no-configuration-cache -Punified.mc="$MC" \
  :libs:protocol:test :client:fabric:test :tests:server-runtime:classes collectJars verifyDist
python3 tests/acceptance/runner.py --profile fast --feature shulker_access --feature server --minecraft "$MC"
```

Unit reports show 345 shared protocol tests including invalid frame
vectors, replay, token limits, session isolation and the planner's
400 deterministic runs (seed `0x5A2`). Each client target passed 735
tests. The AT4 selection and tooling suite passed 13 tests.

### Final Fast runs

Both runs used the working tree based on `e04fd535ada1fb108e78791ff264b5e7c7617e21`.
Both targets passed verifyDist. The runner's frozen client and universal
server copies matched their respective distributions byte for byte.
The JSON and JUnit reports agree on all 18 verdicts.

| Fabric | Evidence folder | Cases | Client SHA-256 | Server SHA-256 |
| --- | --- | --- | --- | --- |
| 26.3 | `run-vd7zc9za` | 9 PASS | `2898b962b2b3967baaa66332dbee27185cb8f9ce1974e850a7f15a6e4f4846c5` | `6cf48e4f1c02abf034d64b1ec2eb8d2bad4f0cf3f37cfc74056a13f64f1c1e72` |
| 26.4 | `run-1ofq3bzq` | 9 PASS | `d7222513d210a398e0177f4c37c3078320e5991aac7393990096d1112fc18b2e` | `d0bb510fd4bca7d9f06dd29d104c383798ae5b7c9df32fb1e37ba06d7c2da0ac` |

Per target, SA2-FABRIC passed 63 checks in each environment, including
T3 equal source replacement and T4 a cursor change with a matching
current digest. The other cases cover Preview and Settings in both
environments, optimized Mouse Tweaks and integrated administration, and
baseline AT3-FABRIC-TCP administration with the authorized fixture.
Peak instance counts were five on 26.3 and four on 26.4.

| Selection framebuffer | Preview enabled | Preview disabled |
| --- | --- | --- |
| 26.3 | [Merged](../qol/specifications/shulker-access-v1/sa3-26.3-quick-selection.png) | [Standalone](../qol/specifications/shulker-access-v1/sa3-26.3-standalone-selection.png) |
| 26.4 | [Merged](../qol/specifications/shulker-access-v1/sa3-26.4-quick-selection.png) | [Standalone](../qol/specifications/shulker-access-v1/sa3-26.4-standalone-selection.png) |

## Resumed investigation

2026-12-17 · **BLOCKED** on both Fabric targets. No production change.
The previous review and runs above are historical evidence. The integrated
host still uses the sequential engine and shares its failure exposure.
The dedicated backend remains detached. No remote write, authorization,
administration, observation schema or multiplayer acceptance is claimed.

### Failure model and executable counterexamples

Run `./gradlew --offline --no-configuration-cache :libs:protocol:test --tests '*ShulkerBoundaryTest'`.
The [test](../../libs/protocol/src/test/java/unified/protocol/ShulkerBoundaryTest.java)
uses the real shared planner and simulated authoritative reference cells.
The box cell groups its contents. Component strings distinguish otherwise
identical stones. This does not exercise Fabric setters or the outer box's
components. A passing counterexample test means the unsafe outcome was
reproduced.

- Reject invalid permissions, slots, limits, snapshots and storage before
  mutation. A recoverable abort requires the entire before-state back.
  The model checks before-write throws, after-write throws, permanent
  setter rejection and actual unexpected cell values across extract,
  insert, swap, quick insertion and two-destination quick extraction.
- Permanent refusal from the outset leaves that cell intact. Permanent
  refusal **after** accepting a write can strand its new value. The model
  throws on every restore at the selected cell and permits all other
  restores. Extracting eight named stones then restoring only the cursor
  loses eight. Inserting four then restoring only the cursor duplicates
  four. Every changed cell in all five plans has a counterexample.
  Retrying the same setter, changing write order, disabling the session
  or synchronizing a partial state cannot supply the missing inverse.
- Two destinations each reporting 62 named stones may share a single
  physical stack. The plan moves four from eight and both logical
  read-backs report 64. The physical total falls from 70 to 68.
- A notification that transfers the committed cursor elsewhere and throws
  preserves the total until compensation duplicates the transfer.
  A verified commit must survive notification failure. Suppress replay,
  invalidate observations and attempt fresh sync. Never run observers
  during publication or restore after exposing the committed state.
- Incompatible or changed backing must fail closed. Arbitrary injected code
  changing storage inside a supposedly callback-free boundary, JVM or
  process failure and corrupt persistent storage are outside a possible
  in-memory guarantee. Ordinary persistent setter rejection remains in
  scope. No crash durability is claimed.

### Fabric adapter options [Proposed]

Inspected local Loom `minecraft-merged-deobf` inputs with `javap -p -c`
on both targets. SHA-256 for 26.3 was
`7ec528032ed48b73c7d92a751189753843cc550687bb37c42c13c546392ae230`
and for 26.4
`e93bd2f259ef9155d8fdf8b195d5818318912f26d225765e06a618ca3034fd46`.
These describe vanilla before runtime transformation.

1. Retaining public setters preserves callbacks but exposes intermediate
   states. `BaseContainerBlockEntity.setItem` updates the list before
   limiting the stack and calling `setChanged`. Block entity notification
   marks the block entity changed and can notify neighbours. A thrown
   callback does not imply the slot stayed unchanged.
2. A narrow adapter could preallocate and validate references, then
   publish by plain reference stores on the server thread. The vanilla
   cursor is `AbstractContainerMenu.carried`. Inspect the owner's exact
   `Inventory.items` (main and hotbar only), the owner's exact
   `PlayerEnderChestContainer` via `SimpleContainer.items`, or the
   `items` lists on exact chest, trapped chest and barrel entities.
   Resolve both private `CompoundContainer.container1` and `container2`
   to distinct live partner chests of the matching kind, 27 slots each.
   Check world identity, pairing, slot mapping, list delegate identity
   and index, including duplicate views and shared mutable stacks.
   Unrecognized storage must stay read-only.
3. A plain reference store avoids setter failures only if the actual
   backing and mutation path are controlled. Exact container classes
   alone cannot certify this. For example the Fast Lithium JARs include
   `LithiumStackList` and hopper inventory mixins on both targets.
   This is evidence of an alternate implementation path, not evidence
   that a particular live chest used it. Calling an unknown list setter
   reintroduces the fault model. Writing through its delegate can skip
   accounting or protection. Vanilla slot checks and live authorization
   must still precede publication. Normal dirty marking must be assured
   independently of fallible neighbour and menu notifications. Otherwise
   a clean chunk could retain the old box while player saving records
   the new cursor. No adapter meeting all these conditions was verified.
4. Replacing whole lists can strand existing references and still needs
   separate cursor and inventory publication. Escrow or a journal would
   need recovery ownership, persistence and save compatibility decisions.
   Neither that redesign nor a reduced parent whitelist was adopted.

### Observation counterexample

In both inspected versions `HopperBlockEntity.tryTakeInItemFromSlot`
can take one from a stack of two in a chest and fail to insert it into
a hopper with only incompatible partial stacks. It restores the old
count on the same object via `ItemStack.setCount`. For a count above one
the failed path does not even call the source setter to restore it.
A separate box, its identity, the cursor and the chest snapshot can
all compare equal at the next broadcast. A revision assigned after
full synchronization and checked only by polling cannot witness this
intervening mutation. This is a bytecode trace, not a live TCP result.

[Proposed] Track mutations at the backing and in-place stack operations,
invalidate every affected viewer, and track menu lifecycle independently
of object identity. Scope revisions to connection and session, expire on
permission loss or disconnect, and require a new gesture after invalidation.
A wrapping counter cannot serve as that generation. Full coverage of
in-place changes and protection-preserving publication remains unproven.
No change to Q-SA18–Q-SA22. A narrower whitelist or persistent recovery
would require a separate PO decision.

### Resumed regression evidence · 2026-12-17

Java 25, offline, configuration cache disabled. Both target builds completed
`collectJars`, `verifyDist`, client tests (743 per target) and runtime test
compilation at 315d3ea. The subsequent changes were documentation and
protocol tests only. The final shared protocol suite passed 348 tests
including the three model tests. No change to production bytes was needed.

Fast with `--feature shulker_access --feature server` used the AT4.1
governor, background focus guard and authorized fixtures. Each folder
under `build/acceptance/` contains matching `results.json` and `junit.xml`.
SA2-FABRIC logged 63 passing checks in each baseline and optimized run.
AT3-FABRIC-TCP covers existing administration only. Dedicated SA3
SA-AC-01–11 and 15–16 remain BLOCKED on both targets. No two-client
Shulker transaction was launched.

| Fabric | Runner HEAD | Folder | Verdicts | Client SHA-256 | Universal server SHA-256 |
| --- | --- | --- | --- | --- | --- |
| 26.3 | 315d3ea | run-f57hb2yi | 9 PASS | `4ff3cf752d9b428b69ba735ec295a466fb217c54e4232f2a5ba087a0cb6e3a45` | `f8b38f398ede849d8bfaa6d99afe119d01f0e37016d6b71044874595abf69b01` |
| 26.4 | b1474ca | run-ntalhqbc | 9 PASS | `b76239a2b10b7852b6a69833869df2bab043229173cd637775641b74dcf941f3` | `d0bb510fd4bca7d9f06dd29d104c383798ae5b7c9df32fb1e37ba06d7c2da0ac` |

**Artifact gate [Proposed].** The runner freezes existing files before
preparation. A failed preceding build can leave old distributions that
still pass a copy hash check. For these runs an external guard required
successful target build logs and compared both frozen hashes against
the distributions before releasing the runner to launch. After completion
both frozen pairs were checked byte for byte again. For repeatable SA3
runs, put a checked target-specific Gradle invocation in the runner before
freezing, require both outputs, hash them on success and abort before
preparation on any failure or difference. The temporary guard did not
change the runner.


## Controlled publication

Scope [Approved 2026-12-17, PO]: [Shulker Access V1 §18](../qol/specifications/shulker-access-v1.md#controlled-publication-approved-2026-12-17-po)
and [protocol schema 2](../specifications/shulker-access-protocol-v1-draft.md#schema-2-approved-2026-12-17-po).

### Qualified storage

`VanillaStorage` (server/common) resolves every affected menu slot to a
physical cell: owner container, backing list and index. It accepts only
exact vanilla classes whose backing `NonNullList` wraps the JDK fixed-size
array list of the expected size. Exact classes are a precondition, not the
proof. Each cell must also match the slot's current stack reference. A
stack reference used twice, a cell reached twice, or a missing inventory
cell rejects the whole menu before any write.

| Storage | Fabric 26.3 | Fabric 26.4 | Checks |
| --- | --- | --- | --- |
| Player main inventory and hotbar (`Inventory`, `InventoryMenu`) | Qualified | Qualified | 36 cells exactly once |
| Carried cursor | Qualified | Qualified | The menu's `carried` field |
| Player Ender Chest | Qualified | Qualified | The player's own container, live block entity in reach |
| Single chest, trapped chest | Qualified | Qualified | Live block entity, no pending loot table, `canOpen`, `stillValid`, `SINGLE` type |
| Barrel | Qualified | Qualified | Same block-entity checks |
| Double chest (both halves) | Qualified | Qualified | Two distinct same-class halves, mutually connected, same facing, opposite types |
| Lithium `LithiumStackList` (hopper-fed chests in the optimized fixture) | Refused | Refused | Read-only |
| Any other menu, class or backing list | Refused | Refused | Read-only |

### Transaction boundary

On the server thread the engine validates eligibility, live permission,
the token, menu generation, source identity, vanilla slot restrictions,
complete semantic snapshots and totals. It then prepares every new stack
before publication. Publication writes only the prepared references into
the resolved fixed-size arrays and the carried field. These are plain stores
without setters or callbacks. It then verifies them by reference. An abort
before the result is observable restores the original references.

Before publication, `blockEntityChanged` marks each block-entity owner for
saving, and the storage and state are revalidated afterwards. After
publication, `setChanged`, `broadcastChanges()` and schema 2 full
synchronization follow.
Normal vanilla saving therefore applies. A notification failure after
commit answers `FAULT`, resynchronizes on a best-effort basis and disables
the session. It never compensates or replays an observable transfer.

The guarantee covers in-memory conservation within this boundary. It
excludes crash durability, JVM tampering, process termination, hardware
failure and persistent storage corruption. A commit becomes durable only
when Minecraft saves normally. There is no escrow or journal.

Lithium installs `LithiumStackList` in container block entities that
hoppers interact with. Its inventory-change tracking relies on mutations
going through that list. Unified does not write around it or replace the
delegate. Such storage gets `INVALID` and the client shows
`qol_unified.shulker_access.read_only` (en_us and pt_br). Shulker Preview
keeps working. Lithium itself stays enabled and unchanged. This is a
safe refusal, not qualification of Lithium storage.

### Observation semantics (schema 2)

A revision is issued only after a complete vanilla synchronization. It is
bound to the connection, the session, the menu generation (the Fabric
Mixins advance it on menu open, close, reuse and predicted clicks), the
source slot, the source stack reference and the full semantic snapshots.
Revisions are single use, expire after 600 ticks and are discarded on
permission or policy loss. Each tick the server checks live authorization
on participating connections. The wrapping state id and the cursor digest
remain mismatch checks only.

A relevant observable change invalidates the revision through the
generation, source identity or snapshot comparison. A hopper attempt that
leaves the exact relevant state and identities unchanged does not.
Conservation does not depend on this: every action revalidates current
state before publication. Older peers and schema 1 remain read-only on
dedicated servers.

### Evidence

Deterministic adapter tests (`SA3-STORAGE`, integrated server, baseline and
optimized) run all five operations on every qualified parent. Each run
injects faults before writes, between writes, at the cursor, at read-back,
in notification, and at the second and third quick-move destinations.
They also cover a slot alias, a persistently rejecting setter and a real
menu listener. The listener checks conservation, attempts a recursive move
(refused) and then throws. The tests check full component totals after
every case.

`SA3-TCP` runs a disposable dedicated Fabric server and two independent
clients over loopback TCP. It covers the policy off by default, a
two-client race on one box (one `OK`, one `STALE`), full authoritative
component equality, the `/unified player` grant, equal source replacement,
revocation surviving regrant, menu generation, hopper and death
invalidation, and reconnect isolation. It then runs extract, swap,
reverse swap, insert, quick-move out and quick-move in, with full
component conservation against server data. Parents are chest, trapped
chest, barrel, Ender Chest, double chest, main inventory and hotbar.

| Fabric | Case | Folder | Verdict |
| --- | --- | --- | --- |
| 26.3 | SA3-TCP (all parents) | run-g49fz3ad | PASS |
| 26.3 | Fast `shulker_access` + `server` (11 cases) | run-penqt7az | 11 PASS |
| 26.4 | SA3-TCP (all parents) | run-mh5bmlpk | PASS |
| 26.4 | Fast `shulker_access` + `server` (11 cases) | run-rxacpgms | 11 PASS |

The runs used the dirty worktree on top of 366b805. The uncommitted changes touched only
tests and docs, and were committed afterwards. Compare the hashes below. Each run passed the target build
and `verifyDist` artifact gate before launch.

| Fabric | Client SHA-256 | Universal server SHA-256 |
| --- | --- | --- |
| 26.3 | `5104d0e1a0a16727faf304c39e4c25d19a070053f9246619eec2cc8abd0d7c91` | `022c45442c4ac6edab18c0748fbe3517e8a059934f52adef1c1bc92fa5de1857` |
| 26.4 | `41e7e13b049be4f6538b2f17166015dce37e3883837774ce8e6be2d7d8440ce9` | `068dd707f425c8a9413a828bc907090d6c5f424528c14e69040a8ed5493bffc5` |

In both targets, the baseline hopper-fed chest was a vanilla `NonNullList` (`OK`). The
optimized one was `LithiumStackList` (`INVALID`, read-only).

### Not covered

- The two-client race is a shared-chest scenario only. Other parents run
  with a single client.
- Lithium-backed storage stays read-only. Hopper-fed chests are therefore
  refused in optimized environments until a separate qualification.
- Other vanilla containers (hopper, dispenser, crafter, minecart chests,
  shulker-in-shulker) and modded storage remain read-only.
- No Paper backend (SA4). No crash-durability claim. The PO's manual
  regression and AT4-01 remain open.
- This is reduced-scope qualification. It does not complete the original
  full SA3 criteria.

## SA3.1 Inventory Tabs

Brief: SA3.1 (PO, 2026-12-17). Implementation and behavior:
[Inventory Tabs SA3.1](../qol/specifications/inventory-tabs-v1.md#sa31-implementation-2026-12-17).
SA3.1 changes presentation only: the transaction whitelist, schema 2, the
authorization and the storage qualification above are unchanged, and
Lithium storage stays refused.

### Evidence

Source: commit `d902ed9`, clean tree, Fabric, desktop-brener, background
windows with the focus guard, 30 FPS cap. Every verdict PASS, none
BLOCKED, NOT_APPLICABLE or resource-interrupted.

| Minecraft | Fast run | Direct run | Client JAR | SHA-256 |
| --- | --- | --- | --- | --- |
| 26.3 | `run-yuiyv6hq` (Fast: 13 cases, baseline and optimized) | `run-ol60jwnn` (AT2-TABS baseline, SA3-TCP) | `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `9e464ff23f3b948ad2976e59b74454a0613a1859452302d84f2488f99e4a272a` |
| 26.4 | `run-mciirya9` (Fast: 13 cases, baseline and optimized) | `run-5l1dr_i5` (AT2-TABS baseline, SA3-TCP) | `unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `b238d1c6e9cca10a338a834a1c2214f289c6fc5c7bd6f39fe9690ec7640be398` |

- **Fast** (`--feature inventory_tabs --feature shulker_access --feature
  server`): AT2-TABS, AT2-INVENTORY-SEARCH, AT2-MOUSE,
  AT3-INTEGRATED-COMPANION (optimized); AT2-SHULKER, SA2-FABRIC,
  SA3-STORAGE, AT1-SETTINGS (both); AT3-FABRIC-TCP (baseline). The prepare
  step ran `verifyDist` for the target.
- **AT2-TABS** (integrated host; IT-SA31-01 to 08): tab order, hidden slots,
  extract, insert, swap and both quick moves with exact item conservation,
  quick-access button, Escape, removal, identical replacement refused
  `STALE`, search totals, 54 boxes with paging, barrel and Ender Chest, GUI
  scales, Portuguese; framebuffer screenshots of each view. Optimized:
  hopper-fed chest backed by `LithiumStackList`, refused `INVALID`, view
  read-only. Baseline: vanilla backing, the operation succeeds.
- **SA3-TCP** (dedicated Fabric over TCP; IT-SA31-09): all five operations on
  every qualified parent, then the tab view with real clicks (extract and
  insert with data equality), an external change returning to the parent,
  and policy disabled while shown (nothing sent, nothing written, view kept
  read-only).
- **Found by SA3-TCP and fixed before the commit:** a schema 2
  observation resynchronizes the whole menu, which at first closed every
  dedicated-server view. The view now stays bound across this player's own
  request (spec §SA3.1).
- Unit tests: `:client:fabric:test` and `:client:common:test` pass on 26.3
  and 26.4. Runner unit tests: 54 OK.

### Not covered

- Manual cases IT-15 to IT-21 ([backlog](pending-manual-tests.md#inventory-tabs-inventory_tabs-sa31-to-sa34--medium-priority)).
- Paper and vanilla servers with the tab view (covered by the unchanged
  read-only client path, not by a live run of this view).
- The original full SA3 acceptance matrix is not claimed by SA3.1.

## SA3.2 interaction safety and UI refinement

Brief: "Shulker Access Interaction Safety & UI Refinement" (PO, 2026-12-17).
Design, root causes and guarantees:
[Inventory Tabs SA3.2](../qol/specifications/inventory-tabs-v1.md#sa32-interaction-safety-and-ui-refinement-2026-12-17).
The PO's manual review of SA3.1 is recorded as **partial**; its two defects
are fixed here and need the PO's re-test (IT-22 to IT-27). The transaction
whitelist, schema 2, authorization and storage qualification are unchanged;
Paper stays read-only and Lithium storage stays refused.

### Evidence

Source: commit `b0e5148`, clean tree, Fabric, desktop-brener, background
windows with the focus guard, 30 FPS cap. The runner rebuilt and froze the
artifacts (SHA-256 below) and its prepare step ran `verifyDist` for each
target. Every verdict PASS; none BLOCKED, NOT_APPLICABLE or
resource-interrupted.

| Minecraft | Fast run | Direct run | Client JAR SHA-256 | Server JAR SHA-256 |
| --- | --- | --- | --- | --- |
| 26.3 | `run-o2j9ebuu` (14 cases) | `run-s0hbj86o` (AT2-TABS, SA3-TCP, SA32-PAPER) | `a6592871d2c881dcf924157a5634c219f54b10d61010114229109b1011b2aa1c` | `022c45442c4ac6edab18c0748fbe3517e8a059934f52adef1c1bc92fa5de1857` |
| 26.4 | `run-0ltifp_t` (13 cases) | `run-40nagf_f` (AT2-TABS, SA3-TCP) | `4442b4bcf7bd8b8e5e5b2396192426f5292abba1ba0d98035c2589b2f8bc84ca` | `ec3db94944a7be22f1b6c3a3501f6ddcb1979fd735ba00ab44c12f0f6b6dfc37` |

- **Fast** (`--feature inventory_tabs --feature shulker_access --feature
  mouse_tweaks --feature server`): AT2-TABS, AT2-INVENTORY-SEARCH,
  AT2-MOUSE, AT3-INTEGRATED-COMPANION and SA32-PAPER (26.3) optimized;
  AT2-SHULKER, SA2-FABRIC, SA3-STORAGE and AT1-SETTINGS in both
  environments; AT3-FABRIC-TCP baseline. SA32-PAPER is outside the 26.4
  port (no stable Paper 26.4 build).
- **Leakage (AT2-TABS, both targets, baseline and optimized):** read-only
  (Shulker Access off) and writable. Real Shift + left drag across all 27
  cells and from a player slot, right drag with a stack, double-click and
  Shift + double-click, a geometric swipe over `menu.slots`, 42 container
  inputs aimed at hidden slots and a raw click packet. Result on every run:
  43 (read-only) and 44 (writable) inputs dropped before prediction; the
  only click packets sent were pickups on player slot 27, plus the raw
  packet marked BLOCKED; every hidden parent slot exactly unchanged on the
  server (item, count and components); every item conserved.
- **Real Paper 26.3 (SA32-PAPER, Unified Server Paper, read-only):** the
  same gestures plus number keys, drop, offhand and the wheel. 30 inputs
  dropped; only player-slot pickups sent (slots 27 and 28); `data get block`
  on the Paper console identical before and after every step; no Shulker
  Access request; the lock shows "Read-only: this server does not allow
  changing Shulker Boxes here."; two-stage Escape.
- **Selection consistency (framebuffer frames, both targets):** Shift +
  click insertion from the hotbar and the main inventory, extraction,
  consecutive clicks, a full menu resynchronization and tab switches: 113
  to 114 frames, 0 showing anything but the selected box or a wrongly
  selected tab. Partial (4 of 16 fit) and refused (full) insertion: 24
  frames, 0 wrong; items conserved.
- **Dedicated Fabric over TCP (SA3-TCP, both targets):** Shift + click
  extraction and insertion keep the box shown after the server's
  synchronization; writable and read-only Shift + drag send no click packet
  for the hidden parent; the parent's data is unchanged.
- **Layout:** double chest 222 → 168 px with 3 drawn rows, centred where
  vanilla draws it, the player's slots moved up 54 px, hit testing correct
  for every visible slot after each switch, a real click on a moved player
  slot, exact restore on the parent tab. GUI scale 2 in 1280 × 720: row
  above (7 slots); scale 3: column on the left (9 slots). A magenta
  `generic_54` resource pack: the pack's texture fills the compact image
  and nothing is drawn below it.
- Screenshots, in the direct runs' `AT2-TABS/screenshots`:
  `double-parent-54` (before) and `double-compact-27` (after),
  `selection-frame-1` to `3`, `read-only-lock`, `escape-parent`,
  `scale-3`, `resource-pack-compact`, `sort-controls-view`; and
  `SA32-PAPER/screenshots/sa32-paper-read-only-*`.
- Unit tests: `:client:fabric:test` 742 and `:client:common:test` 76 pass on
  26.3 and 26.4. Runner unit tests: 54 OK.
- **Found while validating and fixed:**
  - Fabric's test mouse input reports no modifiers, so vanilla never saw
    Shift + click from it. The scenarios now send button events with the
    held modifiers, as real input does.
  - Keeping the image's top fixed drew vanilla's background 27 px below
    the moved slots (vanilla centres by `imageHeight`). The compact view is
    now relaid out like a window resize.
  - A runner that ended early left its KWin focus guard loaded, which
    silenced every later guard. The runner now always unloads it.

### Not covered

- InventoryProfilesNext itself is not loaded in automated tests (a
  test-only third-party mod needs approval, Q-SA32-2). Its mechanism is
  reproduced instead; the PO's own reproduction is IT-22.
- Recolourful Containers is not loaded (third-party resource pack); a
  synthetic container texture pack is (IT-25 covers the real pack).
- Paper 26.4, and Paper mutations (SA4).
- Unsupported gestures over shown cells, consumed and explained, not
  performed: drags and the wheel (Mouse Tweaks' wheel transfer and Shift +
  drag), double-click collection, number-key swaps, drop and offhand on a
  cell, Inventory Sort's storage sort.

## SA3.3 feature integration and availability

Brief: "Shulker Access Feature Integration & Availability" (PO, 2026-12-17).
Design and decisions:
[Inventory Tabs SA3.3](../qol/specifications/inventory-tabs-v1.md#sa33-feature-integration-and-availability-2026-12-17).
The PO's manual review of SA3.2 is recorded as **partial**. The
transaction whitelist, schema 2, authorization and storage qualification
are unchanged, and no protocol semantic was added.

### Evidence

- **Source:** commit `342ab96`, clean tree, Fabric, desktop-brener.
- **Environment:** background windows with the focus guard, 30 FPS cap.
- **Artifacts:** the runner rebuilt and froze them (SHA-256 below), and its
  prepare step ran `verifyDist` for each target.
- **26.4 Fast run:** reported "dirty" only because this evidence section
  was not yet committed. The code was `342ab96`, and its client JAR has the
  same SHA-256 as the clean 26.4 direct runs.
- **Verdicts:** every one PASS; none BLOCKED, NOT_APPLICABLE or
  resource-interrupted.

| Minecraft | Fast run | Direct runs | Client JAR SHA-256 | Server JAR SHA-256 |
| --- | --- | --- | --- | --- |
| 26.3 | `run-q42qcte3` (16 cases) | `run-a9uptb05` (AT2-TABS, SA33-IPN, SA32-PAPER), `run-2crvo93b` (SA3-TCP), `run-rovm98pq` (AT3-FABRIC-TCP) | `ab31ab4df76adfc8e6e36fcae6c36217a30029941f48f7f5d09eb444782f6b83` | `022c45442c4ac6edab18c0748fbe3517e8a059934f52adef1c1bc92fa5de1857` |
| 26.4 | `run-t8j8cz__` (15 cases) | `run-ub83fuzw` (AT2-TABS, SA33-IPN), `run-6dj83puf` (SA3-TCP) | `23b73f4e59e2aa420831c8dfebeb11dd0181ba64889404870d3d0811925dea70` | `ec3db94944a7be22f1b6c3a3501f6ddcb1979fd735ba00ab44c12f0f6b6dfc37` |

- **Fast** (`--feature inventory_tabs --feature shulker_access --feature
  mouse_tweaks --feature shulker_preview --feature target_info`):
  - optimized (Lithium) runs: AT2-TABS, SA33-IPN, AT2-INVENTORY-SEARCH,
    AT2-MOUSE, AT2-TARGET, plus SA32-PAPER on 26.3;
  - both environments: AT2-SHULKER, SA2-FABRIC, SA3-STORAGE, AT1-SETTINGS
    and TI-PLAYERLIST-TCP.

  SA32-PAPER is outside the 26.4 port (no stable Paper 26.4 build).
- **Names (AT2-TABS, both targets).** The parent tab reads:
  - "Chest", "Large Chest", "Barrel", "Ender Chest" and "Trapped Chest";
  - "My Storage" in gold for an anvil-style custom name;
  - never "(container)".

  While a box is shown the screen title is its name ("Tools") or vanilla's
  "Shulker Box", and the parent tab brings back the parent's own title.
  pt_br names come from the game's language, and English returns after
  switching back. A blank-title pack keeps its blank screen title and a
  readable tab; its reload restores the plain titles. Screenshots:
  `title-named-box`, `title-named-container`, `title-pt_br`,
  `blank-titles`.
- **Availability (AT2-TABS).**
  - Shulker Access off: no tab, no quick button, Shulker Preview active
    (`sa-off-no-tabs`).
  - Inventory Tabs off: no tab.
  - Chest without boxes: no tab at all.
  - Access lost while a box is shown: back to the parent's slots and title
    (`access-lost`).
  - Lithium's `LithiumStackList` behind the hopper-fed chest (optimized
    runs): parent REFUSED (INVALID), no tab. With vanilla's `NonNullList`
    the tab works.
- **Dedicated Fabric over TCP (SA3-TCP, both targets).**
  - Gestures over schema 2: 26 operations sent, 19 skipped (empty cells),
    0 stops, 0 sampled ticks without the box and its tab.
  - Shift-drag out and back in, right-drag (one dirt per cell) and left
    collection all worked. The hidden parent was never changed
    (`data get block` before and after).
  - Provider disabled while shown: back to the parent with no tab, nothing
    sent or written (`sa33-revoked-host`).
  - New parent with the provider off: no tab. Deopped player: no tab.
- **Real Paper 26.3 without SA4 (SA32-PAPER).** No tab and no quick button;
  Shulker Preview's tooltip works (`sa33-paper-no-tabs-preview`). Under
  the development switch the SA3.2 read-only path still holds: 30 inputs
  dropped, only player-slot pickups sent, the parent identical on the
  console.
- **Mouse Tweaks over a box (AT2-TABS, both targets).**
  - Right-drag placed one andesite in each of five cells; left collection
    gathered them back.
  - Shift-drag moved three player stacks in and every stack back out.
  - The wheel was refused with the notice and moved nothing.
  - A mixed drag starting with a vanilla player-slot click sent only cells
    visited after the next observation.
  - Totals: 19 operations sent, 25 skipped (empty or already handled
    targets), 0 stops. No click packet addressed the hidden parent; every
    other parent slot was exactly unchanged; items conserved.
- **Partial, refused, rapid (AT2-TABS).** A Shift-drag into the nearly full
  box moved the four cobblestone that fit. The server refused the next
  stack (box full) and the gesture stopped, discarding its last step
  (sent 2, skipped 1, stopped 1). Rapid Shift-clicks followed by a tab
  change reached no other box. Items conserved.
- **InventoryProfilesNext 2.3.9 (SA33-IPN, real mod, both targets, baseline
  and optimized).**
  - The PO's Shift-swipe: from a cell, from an empty player slot across the
    cells, and a mixed path.
  - IPN's own actions with a box shown: `doSort` (container and player),
    `doMoveMatch` (both ways).
  - Result: 4 swipe steps sent as Shulker Access operations; IPN's 4 slot
    inputs dropped before prediction; no click packet while the box was
    shown. Every hidden parent slot exactly unchanged, the box still
    shown, items conserved.
- **Inventory Sort absent.**
  - Packaged client: 0 entries under `unified/qol/feature/inventorysort/`
    and 0 `inventory_sort` keys in the language files.
  - `verifyDist` forbids them, and `verifyDistNegative` 24a–24d reject
    each kind of reintroduction (53 scenarios on 26.3, 51 on 26.4, all
    rejected as expected).
  - AT3-FABRIC-TCP against the frozen packaged JAR: no settings choice, no
    registry entry, unresolved key, no key mapping, class not loadable, no
    control on a barrel.
  - AT2-TABS (development build): no sort control or shortcut effect.
- **Unit tests:** client tests on both targets (including
  `DescriptorTranslationsTest` with 16 production features and the
  suspended texts), runner tests (56).

### Not covered automatically

- The PO's manual cases IT-28 to IT-32 and the updated IT-18 and IT-19
  ([backlog](pending-manual-tests.md)).
- Server-provided custom container titles beyond a renamed block entity.
- Recipe-viewer panel avoidance (Q-SA32-3 direction, not implemented).

## SA3.4 interaction parity

Brief: "Shulker Access Interaction Parity" (PO, 2026-12-18). Design and
decisions:
[Inventory Tabs SA3.4](../qol/specifications/inventory-tabs-v1.md#sa34-interaction-parity-2026-12-18)
and the
[single-item transfer extension](../specifications/shulker-access-protocol-v1-draft.md#sa34-single-item-transfers-approved-2026-12-18-po-q-sa33-1).

### Evidence

- **Source:** commit `7368ebb`, clean tree, Fabric, desktop-brener.
- **Environment:** background windows with the focus guard, 30 FPS cap.
- **Artifacts:** the runner rebuilt and froze them, and its prepare step ran `verifyDist` for each target. The Fast runs, made just before the commit with the same code (documentation still uncommitted), froze JARs with identical SHA-256.
- **Verdicts:** every one PASS; none BLOCKED, NOT_APPLICABLE or resource-interrupted.

| Minecraft | Fast run | Direct runs (clean) | Client JAR SHA-256 | Server JAR SHA-256 |
| --- | --- | --- | --- | --- |
| 26.3 | `run-31onrbl3` (15 cases) | `run-amuqjnz1`: AT2-TABS, SA33-IPN, SA32-PAPER, SA3-TCP, SA34-VANILLA, AT3-FABRIC-NO-COMPANION | `5627b776b329c7cb9d2ba783bc78beb1503a539228aa2d264e6b48ce52617ef6` | `acabbd2dec0cf572d4d616c528516b8c6869929776082217703d2703bb435211` |
| 26.4 | `run-z5fwtv7i` (14 cases) | `run-c6rpxu7x`: AT2-TABS, SA33-IPN, SA3-TCP, SA34-VANILLA, AT3-FABRIC-NO-COMPANION | `08f80f0eb67b5fffc4ca223042d5fa81962261f4639c3ec7214d9789b1b35238` | `d6ef0f0bd32fed29b343055d821f6663cceb2247533fc3d936b100353b3f1c6b` |

- **Fast** (`--changed`: inventory_tabs, shulker_access, mouse_tweaks and the affected features).
  - Optimized runs: AT2-TABS, SA33-IPN, AT2-INVENTORY-SEARCH, AT2-MOUSE, AT3-INTEGRATED-COMPANION, plus SA32-PAPER on 26.3.
  - Both environments: AT2-SHULKER, SA2-FABRIC, SA3-STORAGE and AT1-SETTINGS.
  - AT3-FABRIC-TCP, which also checks that the packaged client has no Inventory Sort.
- **Wheel on the integrated host (AT2-TABS, both targets).**
  - Three steps pushed exactly three andesite; one step up pulled one back.
  - 12 rapid events moved 12, and 5 reversed moved 5 back.
  - The inverted direction pushed on scrolling up.
  - "Last to first" put gravel into cell 26; "first to last" pulled it into an earlier player slot.
  - Named stone stayed apart from plain stone, and a pull took only the named kind.
  - A damaged sword moved whole with its damage. A pull into its full cell moved nothing.
  - A full box sent nothing.
  - Totals were equal after every case.
- **Double-click (AT2-TABS).**
  - From a cell: the cursor gathered every andesite of the box and the inventory (28).
  - From a player slot: the cells' andesite was gathered too.
  - Shift + double-click moved every andesite out of the box.
  - Conserved.
- **Refused inputs (AT2-TABS).**
  - A left drag over three cells (even split): lock notice, nothing placed, the cursor kept. A plain left click then placed the stack on release.
  - Number key, offhand and drop over a cell: lock notice, nothing moved.
- **Scheduling (AT2-TABS, both targets).**
  - While answers were held, a tab press waited. A selection made anyway showed box 3, and the four queued steps still completed into box 1 (box 3 unchanged).
  - A player-slot update during a gesture: 3 sent, 1 fresh observation, 0 stops.
  - Another source added a feather to the box while a step was pending: the gesture re-observed twice and completed its four steps (cell 0 reached 5); the feather was kept and every item conserved.
  - Closing the menu with a step pending ended the gesture; the player's and chest's items were conserved.
  - The SA3.3 right-drag after a vanilla click now served every cell: 23 sent, 0 stops.
  - No click packet addressed the hidden parent; every other parent slot was exactly unchanged.
- **Dedicated Fabric over TCP (SA3-TCP, both targets).**
  - Wheel over schema 2 and the extension: 3 pushed, 2 pulled, the last pushed out (6 sent, 1 fresh observation, 0 stops).
  - The parent and box were exactly as before on the console.
  - A raw single transfer naming a hidden parent slot: INVALID, nothing written.
- **Older peers (SA3-TCP).**
  - SA3.3 peer:
    - Shulker Access without the extension;
    - tabs, extraction and insertion work;
    - the wheel shows the lock and sends nothing;
    - an undeclared raw single transfer is answered INVALID OP, and its token is then STALE.
  - Schema-1 peer:
    - connected without Shulker Access;
    - no tab, Shulker Preview active;
    - no frame sendable;
    - vanilla clicks on the parent unchanged.
- **Mojang's own dedicated server (SA34-VANILLA, both targets).**
  - Startup shows no loader.
  - No session, no tab, no quick button, Preview active, no frame sendable.
  - A vanilla click, Shift + click both ways, a hotbar swap and Mouse Tweaks' wheel behaved as vanilla, checked on the console.
- **Fabric dedicated server without Unified Server** (AT3-FABRIC-NO-COMPANION) and **real Paper 26.3 without SA4** (SA32-PAPER): unchanged, PASS.
- **InventoryProfilesNext (SA33-IPN, both targets):** 4 IPN slot inputs dropped, no click packet while shown, the parent unchanged, conserved.
- **Unit tests:**
  - protocol: planner `transferOne` conservation under random states, desk negotiation, strict fields and vectors;
  - client and server tests on both targets;
  - runner tests (56).

### Not covered automatically

- The PO's manual cases IT-33 to IT-35 and the updated IT-30
  ([backlog](pending-manual-tests.md)).
- Recipe-viewer placement with a real JEI, REI or EMI. The placement rule
  is in place, but no viewer was loaded in these runs.
- A second real player changing the box between two steps of a gesture
  over TCP. The integrated case uses a server-side change instead.
- Request budget exhaustion during a gesture. It is covered by
  `ShulkerDeskTest`, and the stop path is the same as for STALE.
- Hotbar and offhand swaps, dropping and even split are blocked, not
  implemented (Q-SA34-2).

## SA3.5 transactional interaction completion

**2026-12-18 · Awaiting PO review.** Started at `0af0aa3` with 35 modified
files inherited from Claude, including the implementation, tests and draft
specifications. The last inherited TCP run failed before the two-client
gesture. The PO approved only the OFFHAND entry in vanilla PlayerEquipment’s
exact EnumMap as an additional publication location. The engine checks the
actual inventory menu offhand slot on both targets, including while a chest
is open. No other storage was qualified.

### Evidence

Both targets passed fresh `collectJars verifyDist`, protocol tests (390
shared), Fabric client tests (750 on 26.3, 744 on 26.4), Fabric server
tests (4 each) and server runtime fixture compilation. The initial 26.4
compile failed on a synthetic Slot constructor and passed after switching
to the real slot. Local evidence lives under
`build/acceptance/<run>/` in `results.json`, `junit.xml` and case folders.
Fast ran at `03e6413` with the implementation uncommitted. Direct runs
used clean `8c1e85e`. Recomputed frozen JAR hashes matched across runs
for each target.

| Target | Fast | Direct | Client SHA-256 | Server SHA-256 |
| --- | --- | --- | --- | --- |
| 26.3 | `run-5e1myk0d` 13 PASS | `run-6bj685t1` 6 PASS, 1 FAIL. `run-_i379svh` 1 PASS | `9c6ea9d39df8bf31cb422a203af9f3cd065ed39b6ce96ad98e4d6c2e8cadd2ed` | `63547b3862e646e55ea6bbd5bc38631b4f6f0f67096a226fd16bae73d94e64d8` |
| 26.4 | `run-qu9lczep` 12 PASS | `run-97up7lzk` 6 PASS | `a3879ed8d8d3765381e719c975ea817d1bbd6bb0012ca9fa9a812026246f688d` | `9de94b887bd2b8e085bdc3f8b0baccc13f878e94d02b6f6b72c9c7620875b2ae` |

The 26.3 SA34-VANILLA gameplay assertions passed but KWin recorded
activation of PID 101034, so the grouped verdict remains FAIL. The
isolated run with `--jobs 1` recorded one mapped window and zero
activations. The cause of the activation remains unknown. The guard
stayed enabled throughout.

### Acceptance by criterion

See the [interaction matrix](../qol/specifications/inventory-tabs-v1.md#sa35-transactional-interaction-completion-2026-12-18).
All ten criteria have passing evidence on both applicable targets.

- **IT-SA35-01–04** · AT2-TABS passed integrated input, rounding, mixed
  and player-only drags, component-bearing swaps, nested box refusal,
  hidden-slot isolation and drop refusal.
- **IT-SA35-05** · SA3-STORAGE exercised seven source positions,
  applying the relevant abort points for two-location swaps and
  three-location spreads, cursor, read-back and notification faults.
  Totals included the offhand. Lithium-backed storage stayed unavailable.
- **IT-SA35-06–07** · SA3-TCP checked both ends of offhand synchronization,
  hotbar input, a mixed split in one request, drop refusal and conservation.
  Earlier attempts exposed missing guest experimental settings, BUSY
  replies and stale observations. Both clients now observe before either
  writes. The raw requests are ordered outside the tab to avoid prefetch
  and same-tick admission interference. Each race produced OK and STALE.
  In a separate live gesture the guest removed a sword while the host’s
  replies were held. On both targets the host sent four steps, refreshed
  once and retained four gravel with four in the box. Returning the items
  restored the original box and player totals.
- **IT-SA35-08–09** · SA3-TCP checked one action across a five-second
  timeout, a late reply, revocation, BUSY and recovery, closure, and
  simulated older declarations including undeclared swap rejection.
  The timeout assertion observes UNKNOWN before another prefetch can
  replace it. No rejected action was retried.
- **IT-SA35-10** · Fast and direct runs covered actual InventoryProfilesNext,
  optimized and baseline environments, Inventory Search, Mouse Tweaks,
  Preview, Item Tooltip, vanilla, Fabric without a companion and Paper
  26.3. Paper mutations remain disabled.

### Handoff

PO review and [manual QA](pending-manual-tests.md) remain, including
IT-36 and IT-37. The full SA3 qualification matrix and release profile
remain outside this evidence. Single and full-stack drops stay blocked.
Both game versions discard the entity insertion result, and callbacks
can observe or change the entity before the caller regains control.
See the [drop investigation](../specifications/shulker-access-protocol-v1-draft.md#dropping-blocked-confirmed-by-sa5-2026-12-23).
No SA4 or SA5 implementation started.

To reproduce on each target, replace VERSION with 26.3 or 26.4. Add
SA32-PAPER before the flags on 26.3 only.

```sh
python3 tests/acceptance/runner.py --profile fast --feature inventory_tabs --feature shulker_access --minecraft VERSION
python3 tests/acceptance/runner.py SA3-TCP SA34-VANILLA AT3-FABRIC-NO-COMPANION AT2-TOOLTIP AT2-TABS SA33-IPN --launch direct --minecraft VERSION
python3 tests/acceptance/runner.py SA34-VANILLA --jobs 1 --launch direct --minecraft 26.3
```
