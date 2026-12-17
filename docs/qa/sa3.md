# SA3 safety review · 2026-12-16

**Release blocker.** No dedicated Shulker Access mutations on either
Fabric target. Neither a standalone Fabric install nor the universal
JAR attaches the transaction backend. The approved administration key
and permission remain requirements. Do not use a dedicated fixture to
qualify writes until the issues below are resolved.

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
