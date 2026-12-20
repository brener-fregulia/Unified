# SA4 Paper Shulker Access · 2026-12-19

**Status: implemented under the PO's A2 decision (2026-12-19); awaiting PO
review.** Unified Server Paper offers Shulker Access on Paper 26.3 build
273 through an NMS adapter limited to Shulker Access. The adapter reuses
the dedicated Fabric engine under Protocol V1 and observation schema 2.
The provider is off by default and uses the independent permission
`unified.shulker_access`. Starting HEAD `25e5173` (the gate record).

Acceptance: the Paper two-client case and every Paper counterexample pass
on real TCP, and so do the unqualified-build refusal and the Paper, Fabric
26.3 and 26.4 regressions.

**SA4.1 Paper Stabilization (2026-12-19)** resolved the two open items SA4
left. Gestures now recover from `BUSY` (bounded, not applied, never
resent), and `/unified player` reports effective current access. The
cause of `BUSY` was measured: one Shulker Access frame (about 0.6 ms)
exceeds the 500 µs tick budget, on Fabric and Paper alike. The budgets
are unchanged, and an increase is proposed. `SA4-PAPER-TCP` passed five
consecutive baseline and five optimized runs from identical artifacts
([SA4.1](#sa41-paper-stabilization-2026-12-19)).

- [Decision](#decision-a2-approved-2026-12-19)
- [Boundary and design](#boundary-and-design)
- [Acceptance](#acceptance)
- [Qualifying another Paper build](#qualifying-another-paper-build)
- [Installation for the PO](#installation-for-the-po)
- [Limits and open items](#limits-and-open-items)
- [Safety gate (2026-12-19)](#safety-gate-2026-12-19), the original blocked record
- [SA4.1 Paper Stabilization (2026-12-19)](#sa41-paper-stabilization-2026-12-19)

Evidence labels follow the [engineering knowledge base](../engineering/README.md):
**Verified** means observed at run time and **Static** means bytecode or
API inspection.

## Decision: A2 approved (2026-12-19)

The PO brief "SA4 — Architecture Decision and Implementation Resumption"
approves A2 from the [gate](#alternatives-for-the-po):

- A Paper-specific NMS adapter. NMS is restricted to Shulker Access and
  appears nowhere in the shared protocol, the planner, the client,
  unrelated Paper providers or the configuration contracts. Existing
  providers stay on the public API.
- The official `paperweight-userdev` (`2.0.0-beta.24`, the latest on the
  Gradle Plugin Portal and the version docs.papermc.io names). Its dev
  bundle is pinned to `26.3.build.273-stable`.
- Protocol V1 and observation schema 2 are preserved. Schema 3 (A1) is
  rejected.
- `ShulkerEngine` and `VanillaStorage` are reused: one transaction engine,
  no duplication, no escrow, no journal, no compensation.
- Fail-closed runtime qualification with administrator diagnostics. It
  never crashes the plugin, and other providers, Preview and Summary keep
  working.
- The provider is off by default, with an independent permission and an
  administrator opt-in. Dropping stays deferred to SA5.

A3 (read-only) remained the fallback had A2 failed to establish the
guarantees. It did not fail.

## Boundary and design

Architecture record: [companion §25](../architecture/unified-server-companion.md#25-sa4-paper-shulker-access-adapter-2026-12-19).
Specification: [Shulker Access §9](../qol/specifications/shulker-access-v1.md#9-paper-specifics-approved-2026-12-19-po-a2).

- **Module.** `:plugins:paper-shulker` (`unified.server.paper.shulker`)
  holds the only code that may touch Minecraft or CraftBukkit on Paper:
  - `PaperShulkerAccess`: qualification, attachment and the desk backend;
  - `PaperMenus`: the engine `Host`;
  - `UnifiedShulkerAccessEvent`.

  `:plugins:paper` calls only its public class. `verifyDist` enforces the
  split in both Paper-capable JARs
  ([packaging guard](../development/packaging-guard.md)).
- **Engine host.** `ShulkerEngine.Host` is a new seam whose Fabric
  implementation is the former behavior. On Paper it supplies:
  - the menu generation: a vanilla `ContainerListener` per observed menu, plus Bukkit click, drag, open and close;
  - the parent rule: plugin-opened menus are refused;
  - the Q-SA6 event before the write, followed by full revalidation.
- **Same storage subset.** Paper's patched `Inventory`, `NonNullList`,
  `EntityEquipment`, `SimpleContainer`, `PlayerEnderChestContainer`,
  `ChestBlockEntity`, `BarrelBlockEntity` and `CompoundContainer` keep every
  field `VanillaStorage` publishes through. Paper only adds fields
  (`transaction`, `maxStack`, `bukkitOwner`). **Static**, and **Verified**
  by `LinkageAuditTest` against the dev bundle.
- **Dev bundle equals runtime.** All 9685 `net/minecraft/`, `com/mojang/`,
  `org/bukkit/craftbukkit/` and `io/papermc/paper/` classes of the dev
  bundle's `mappedServerJar.jar` are byte-identical to the patched runtime
  JAR of build 273. **Verified**, 2026-12-19.
- **Gate blockers resolved.**
  - Blocker 1: the state id and cursor digest are vanilla's own again, because the engine reads the menu.
  - Blocker 2: no Bukkit setter is used. Publication is plain references, and `setChanged` (with `BlockPhysicsEvent`) runs only after the commit point.
  - Blocker 3: exact classes and shared-reference alias rejection are `VanillaStorage`'s.

## Acceptance

Runs used the AT4.1 runner and governor: background windows, focus
guard, 30 FPS and the secondary monitor. The Paper runs used the
PO-authorized `paper-26.3` fixture, never the PO's personal server.
Artifacts were frozen and SHA-256 verified per run. The final runs used
artifacts built from the SA4 tree on top of `25e5173`:

- 26.3: the universal `unified-server-26.3.0-alpha.1-SNAPSHOT.jar` `50b67613…0b835` and the client `1f56f613…0675`;
- 26.4: the server `4255c17b…076c` and the client `e5598044…0777`.

| Case | Target | Result | Evidence |
| --- | --- | --- | --- |
| `SA4-PAPER-TCP` (new) | Paper 26.3 build 273, two clients over TCP | **PASS** in 2 of 3 consecutive final runs; the third stopped at a gesture step answered `BUSY` (see below) | `build/acceptance/run-un0xlq44`, `run-x15nd818` (PASS); `run-ug7tqavc` (FAIL); earlier PASS `run-udoewi19` |
| `SA4-PAPER-UNQUALIFIED` (new) | Paper 26.3 build 277 (not qualified) | **PASS** | `run-5zufh1vw`; also in Fast `run-bx81sy0u` |
| `AT3-PAPER-TCP`, `SA32-PAPER` | Paper 26.3 build 273 regressions | **PASS**, PASS | `run-5zufh1vw` |
| `SA3-TCP` | Fabric 26.3 dedicated, two clients | **PASS** | `run-5zufh1vw` (and twice before it, after the lazy-proposal fix) |
| Fast `--feature shulker_access` | `SA2-FABRIC`, `SA3-STORAGE`, `AT2-SHULKER`, `AT2-MOUSE`, `AT2-TABS`, `AT1-SETTINGS`, optimized and baseline | **PASS** (10 cases); `SA4-PAPER-UNQUALIFIED+optimized` PASS; `SA4-PAPER-TCP+optimized` FAIL, with the race loser answered `BUSY` instead of `STALE` (since accepted, see below) | `run-bx81sy0u` |
| `SA3-TCP` | Fabric 26.4 dedicated, two clients | **PASS** | `run-uj3g5oza`; final artifacts `run-9fyijg5t` |

**`SA4-PAPER-TCP`** runs SA3's whole two-client scenario on Paper:

- the race (exactly one `OK`, one `STALE`);
- invalidation by replacement, revocation, menu close, hopper, death and reconnect;
- every parent: chest, trapped chest, double chest, barrel, Ender Chest, inventory and hotbar;
- Inventory Tabs, Shift, Inventory Mouse Tweaks drags and the wheel;
- double-click, hotbar and offhand swaps, the even split and the drop refusal;
- older-peer and schema-1 declarations, BUSY and recovery, the unknown outcome;
- provider and permission revocation, with full component conservation throughout.

The permission comes from `unified.shulker_access` through a test fixture
plugin; operator status alone grants nothing. Then, on Paper only:

- **Comparator callbacks** (the gate's Blocker 2). A comparator behind the
  chest fires `BlockPhysicsEvent` for each write. A fixture listener
  recorded the world total at every event: `events=3 totals=[292, 292, 292]`.
  No listener saw a partial commit. The round trip conserved every
  component.
- **Callback change to an unrelated slot.** The move stands and the
  listener's emerald stays: `[292, 293, 293, 292]`. Nothing was duplicated
  or lost.
- **Callback change to a written slot.** The listener replaced the source
  box during the post-commit notification. The result was `FAULT` with a
  full resynchronization and no restoration. The sword stayed on the
  cursor exactly once (the count is unchanged), and the listener's empty
  box stayed. The session was then `DENIED` until reconnect (SA3 rule).
- **`UnifiedShulkerAccessEvent`.** Results per listener action:
  - cancel: `DENIED`;
  - another slot changed: `STALE`, nothing written;
  - an equal copy in the source slot: `STALE`;
  - the menu closed: `STALE`;
  - the event's copies tampered with: `OK`, unaffected.

  The report saw 6 events with the player, operation, source slot and
  involved slots.
- **Plugin menus.** A plugin-opened view of the real chest and a
  plugin-owned 27-slot inventory were refused, with nothing written.
- **Revocation.** A permission revocation in flight gave `STALE`. With the
  provider off, there is no adapter line in `/unified validate`.
- `/unified validate` reports
  `[PASS] Provider shulker_access: attached on a qualified Paper build`.

**`SA4-PAPER-UNQUALIFIED`** runs the same plugin on Paper 26.3 build 277,
pinned by SHA-256 `7b1ede07…c425` and used only as refusal evidence, not as
a claim of support, with the provider on:

- `/unified validate` reports `[FAIL] Provider shulker_access: off: Paper 26.3 build 277 is not qualified (qualified: [273])`.
- The log warns once.
- The endpoint and the other providers keep running: the client still gets `unified:trial_spawner_cooldown`.
- Shulker Access is not offered.

**Unit and packaging.**

- `:plugins:paper-shulker:test`:
  - `QualificationTest` covers builds 272 and 277, an unknown build, 26.4 and a fork;
  - `LinkageAuditTest` resolved more than 100 Minecraft, CraftBukkit and Paper members against the qualified classes, and `storageAvailable()` is true.
- The tests of `:server:common`, `:mods:server`, `:plugins:paper` and `:libs:protocol` pass, as do `collectJars`, `verifyDist` and `verifyDistNegative`:
  - 26.3: 62 scenarios, including the new 14d–14h and U14–U17;
  - 26.4: 55 scenarios, built with `--no-configuration-cache` like the runner. With the configuration cache, the 26.4 build stops on an existing serialization problem in `:client:fabric:adaptMain`, a task this change does not touch.

**What the runs found and fixed.**

- **Detaching on plugin disable** sent an offer change after Paper had
  disabled the plugin, which threw `IllegalArgumentException`. Since the fix,
  `stop()` only closes the adapter.
- **Event proposal on every write.** Building the copies for the event's
  proposal on every write, Fabric included, added enough cost to push the
  two-client race over the default 500 µs per-tick request budget (`BUSY`
  on Fabric `SA3-TCP`). The proposal is now built only when a host asks for
  it, and on Paper only when a plugin listens. After the fix Fabric
  `SA3-TCP` passed twice. Paper and Fabric then charged comparable
  processing time to the same sections: 136.7 ms on Paper against 142.0 ms
  on Fabric, cumulative before the last section.
- **Intermittent `BUSY` on Paper.** The request budget is 500 µs per tick
  by default. Across the Paper runs it answered `BUSY`:
  - to the first observation on a cold server;
  - to the losing request of the two-client race;
  - to single test actions;
  - to steps inside Mouse Tweaks and wheel gestures (Shift-drag, right-drag, wheel).

  Nothing was applied, and conservation held every time. The scenario now
  treats `BUSY` like a client would:
  - an observation or a single test action is retried after the hint, at most four times;
  - the race accepts `BUSY` as the loser's answer alongside `STALE`, and still requires exactly one extraction.

  These changes are in the shared helper, so `SA3-TCP` uses them as well.
  Gesture steps are **not** retried, because the client stops a gesture
  after `BUSY`. That is shared client behavior and was not changed. It
  explains the one failing final run.

  On the same scenario, Fabric `SA3-TCP` met `BUSY` only in the run
  before the lazy-proposal fix. Both server processes have the same heap
  (1 GiB) and comparable total processing time. Finding the cause of
  Paper's more frequent per-tick overruns would need profiling, which the
  benchmark suspension excludes. **Resolved by SA4.1**: the profile
  showed the same mechanism on both platforms, and gestures now recover
  ([SA4.1](#measured-cause-of-busy)).
- **Test fixture fixes.** Permission attachments are kept by player name
  across reconnects. `/unified player` is not used as a live permission
  check (see the limits below).

## Qualifying another Paper build

Shulker Access attaches only on the builds in
`PaperShulkerAccess.QUALIFIED_BUILDS` (today `{273}`, Minecraft `26.3`, brand
`papermc:paper`). Successful compilation never qualifies a build. To add one,
whether a newer 26.3 build or the first stable build of a later release:

1. **Pin it.** Set `paper_dev_bundle` in `plugins/paper-shulker/gradle.properties`
   to the build's dev bundle (`<mc>.build.<n>-stable`). Pin the server JAR and
   its SHA-256 from `fill.papermc.io` in `tests/server-runtime/build.gradle.kts`
   (`downloadPaperServer`, `paperCache`).
2. **Compile.** Run `./gradlew :plugins:paper-shulker:build`. The adapter
   compiles with `-Werror` against the new dev bundle.
3. **Linkage audit.** `LinkageAuditTest` resolves every Minecraft,
   CraftBukkit and Paper member that `server/common`'s Shulker engine and the
   adapter reference, with its exact descriptor, against the dev bundle's
   classes. It also checks that `VanillaStorage`'s private-field handles
   resolve (`ShulkerEngine.storageAvailable()`). Either failure blocks the build.
4. **Dev bundle equals runtime.** Compare every `net/minecraft/`,
   `com/mojang/`, `org/bukkit/craftbukkit/` and `io/papermc/paper/` class of
   the dev bundle's `mappedServerJar.jar` (in
   `plugins/paper-shulker/.gradle/caches/paperweight/taskCache/`) with the
   patched runtime JAR Paperclip writes
   (`tests/server-runtime/build/paper-cache/<mc>-<n>/versions/<mc>/paper-<mc>.jar`).
   They must be byte-identical. For build 273: 9685 classes, 0 differences.
5. **Patch review.** Read the bytecode (`javap -p -c`) of Paper's patched
   classes:
   - `Inventory`, `NonNullList`, `EntityEquipment`, `PlayerEquipment`;
   - `SimpleContainer`, `PlayerEnderChestContainer`;
   - `ChestBlockEntity`, `BarrelBlockEntity`, `CompoundContainer`;
   - `AbstractContainerMenu`, `ChestMenu`, `InventoryMenu`, `Slot`;
   - `CraftPlayer`, `CraftHumanEntity`.

   Check that the writes `VanillaStorage` publishes are still plain field or
   array stores with no callback. Check that `setChanged` still runs only
   when the engine calls it, after the commit. Check that
   `checkReachable` still marks plugin-opened menus. Record any new Paper
   field or event in this document.
6. **Acceptance.** Run `SA4-PAPER-TCP` (two clients, real TCP, every
   counterexample) on the new build in a PO-authorized fixture, plus the
   Paper regressions `AT3-PAPER-TCP` and `SA32-PAPER`.
7. **Record.** Add the build number to `QUALIFIED_BUILDS` and to the
   compatibility rows below, with the evidence, in one commit. Then update
   the changelog and the installation instructions.

A build that fails any step stays refused. That is the safe outcome: the
plugin reports the reason and every other provider keeps working.

## Installation for the PO

Never on the personal server until the PO decides; first on a disposable
server (manual cases SA-05 to SA-07 in the
[QA backlog](pending-manual-tests.md)).

- **Server.** Paper **26.3 build 273** exactly (`paper-26.3-273.jar`,
  SHA-256 `2279e4e07120679c8847eee24565b37494b8189b7fd9f33767a3757f2f041364`).
  Any other build or fork keeps Shulker Access off.
- **Plugin.** Copy `unified-server-<version>.jar` (universal) or
  `unified-server-<version>-paper.jar` (fallback) from `dist/server/` into
  `plugins/`. Use one or the other, never both, and remove any older Unified
  Server JAR.
- **Policy.** It is off by default. Enable it in
  `plugins/UnifiedServer/config.json`:
  ```json
  { "providers": { "shulker_access": true } }
  ```
  You can also enable it live with `/unified config set providers.shulker_access true`
  (permission `unified.admin.config`) or `/unified reload`. A warning
  confirms it is on.
- **Permission.** Grant `unified.shulker_access` (default `false`) to the
  players or groups who may use it, for example with LuckPerms:
  `/lp user <name> permission set unified.shulker_access true`. Operator
  status does not grant it.
- **Check.** Run `/unified validate`. Expect
  `[PASS] Provider shulker_access: attached on a qualified Paper build …`.
  `/unified player <name>` shows `Shulker Access now: available` for a
  connected player who has the permission. Otherwise it gives the first
  reason, for example `unavailable, not permitted now` or `unavailable,
  the provider is off (providers.shulker_access)`
  ([report](#effective-authorization-diagnostics)).
- **Players.** Unified Client from this build or later (SA4.1 or later
  for gesture recovery from `BUSY`). The client is the
  same as for dedicated Fabric; Inventory Tabs keeps its own Experimental
  Features setting.
- **Protection plugins.** Shulker Access moves fire `UnifiedShulkerAccessEvent`
  (cancellable). They never fire `InventoryClickEvent` or
  `InventoryDragEvent`. Only containers the player opened by reach qualify.
- **Rollback.** Either step on its own disables the feature:
  - `/unified config set providers.shulker_access false`, live, which ends access at the next request;
  - remove the permission.

  To remove the plugin, stop the server, delete the JAR and start it again.
  Nothing Unified-specific is stored in the world. Boxes and their contents
  stay ordinary vanilla items, and the world loads unchanged without Unified.

## Limits and open items

- **One qualified build.** Paper 26.3 build 273 only. Paper 26.4 has no
  stable build, and forks are refused.
- **Event coverage.** Protection plugins that watch only
  `InventoryClickEvent` or `InventoryDragEvent` do not see Shulker Access
  moves (Q-SA6). The provider's warning says so, and only menus opened by
  reach qualify.
- **Plugin cursor changes.** A plugin that changes and restores a cursor
  within one tick has no hook. The revision's semantic snapshot catches
  every change still visible when the next request arrives, the same
  accepted limit as on Fabric.
- **Post-commit listeners.** A listener that changes a written slot inside
  the notification after the commit gets `FAULT` and a full
  resynchronization, with no restoration (Verified above). Its own change
  stands.
- **Administrative status.** Resolved by SA4.1: `/unified player` reports
  effective current access with its first reason
  ([report](#effective-authorization-diagnostics)).
- **Gestures under the request budget.** Resolved by SA4.1 for gestures:
  a step answered `BUSY` is recovered with a bounded backoff
  ([recovery](#client-recovery-production-shared-by-fabric-and-paper)).
  Some limits remain:
  - A single panel click outside a gesture is not retried: it reports
    `BUSY` and needs another click.
  - Concurrent players' gestures alternate ticks under the default
    budget. **[Proposed]** `limits.max_tick_micros` 1500 awaits the PO
    ([budgets](#request-budgets-unchanged)).
- **Focus guard.** **[Open]** It was blind in the later SA4.1 Fast runs,
  and `AT2-TABS+optimized` reported focus twice
  ([SA4.1 acceptance](#acceptance-1)).
- **Dropping** stays deferred to SA5. The SA3.5 manual PO regression and
  focus incident remain as recorded in [SA3](sa3.md#sa35-transactional-interaction-completion).

## Safety gate (2026-12-19)

**Historical: the blocked record before the A2 decision, unchanged
below.** Starting HEAD `144a70f`.

The PO brief "SA4 — Paper Shulker Access" (2026-12-19) asks for the same
qualified experience as dedicated Fabric on Paper 26.3. It requires the
Paper transaction boundary to be demonstrated first. It does not allow NMS,
reflection on private implementation details, escrow or journaling without
explicit approval. This document records why the supported Paper API cannot
meet the existing contract unchanged. It sets out three alternatives and the
minimum decision needed.

Evidence labels follow the [engineering knowledge base](../engineering/README.md):
**Static** means bytecode or API inspection, not a live run.

### Inputs inspected

| Input | Identity |
| --- | --- |
| Paper API | `io.papermc.paper:paper-api:26.3.build.273-stable` (the module's `paper_api_version`) |
| Paper server (Mojang-mapped, patched) | `tests/server-runtime/build/paper-cache/26.3-273/versions/26.3/paper-26.3.jar`, SHA-256 `8f7a7e5bcf7c0554866b8786aa91255355f4e2f51c7b37dfb04c28a4b6488de8` |
| Fabric engine and storage | `server/common/.../shulker/ShulkerEngine.java`, `VanillaStorage.java` at `144a70f` |
| Client schema 2 handling | `client/fabric/.../shulkeraccess/ShulkerAccessClient.java` at `144a70f` |
| SA1 Paper prototype | `tests/server-runtime/src/sa1paper/.../Sa1PaperPrototype.java` (setters plus rollback) |

All bytecode was read with `javap -p -c`, from the `.class` files extracted
from the server JAR above.

### Blocker 1: the Paper API cannot answer the existing observation contract

**Static.** Schema 2 of `unified:shulker_access` has three parts that need
vanilla menu internals:

1. **The menu state id.** `SA_STATE` and `SA_RESULT` carry the server's
   state id ([protocol draft §2.1](../specifications/shulker-access-protocol-v1-draft.md#21-fields)).
   The client uses it for currency and completion.
   - `ShulkerAccessClient` stores `ownState = state.stateId()`.
   - It treats an observation as current only while `current.getStateId() == ownState`.
   - It completes an `OK` only once `ShulkerAccessLimits.reached(current.getStateId(), awaitState)`.

   Paper API 26.3.build.273 exposes no state id. `InventoryView`,
   `Inventory` and `HumanEntity` have no accessor, and no class in the API
   JAR mentions one.
2. **The cursor digest.** The action carries a fold of vanilla's
   per-component hashes (CRC32C `HashOps`, §4.2). The server must compute
   the same value. The draft already says that Paper "must provide an
   equivalent from the Bukkit API or an approved alternative". The API has
   no such hash. Rebuilding vanilla's hash encoding of every data component
   through Paper's data-component API would be a re-implementation of
   internal codecs, not API use.
3. **Ordering.** `Player.updateInventory()` gives a full synchronization
   (`CraftPlayer.updateInventory` → `AbstractContainerMenu.sendAllDataToRemote`).
   That call increments the state id, but its value is not visible to the
   plugin.

**Consequence.** A Paper engine on the public API can send a correct
full synchronization, but it cannot fill the `stateId` field the existing
client checks. With a guessed value, every `OK` reaches the client's 5 s
unknown-outcome path, or every observation looks stale. A guess based on
the client's own claim (claimed id + 1) would depend on an increment
count that the API does not specify. This is not a loss or duplication
risk, because the server never trusts either value. It does break the
client contract, which only a protocol decision can change.

### Blocker 2: Bukkit container setters run third-party code between writes

**Static**, Paper 26.3 build 273. Every public container write ends in
Minecraft's own setter, followed by block notification:

```
CraftInventory.setItem(i, item)
  → Container.setItem(i, CraftItemStack.asNMSCopy(item))
RandomizableContainerBlockEntity.setItem
  → unpackLootTable(null)                     (loot generation, if a table is pending)
  → BaseContainerBlockEntity.setItem
      → getItems().set(i, stack)              (the write)
      → stack.limitSize(getMaxStackSize(stack))
      → setChanged()
          → Level.blockEntityChanged(pos)
          → Level.updateNeighbourForOutputSignal(pos, block)
              → for a comparator beside the block, or behind a redstone conductor:
                Level.neighborChanged(...) → NeighborUpdater.executeUpdate
                  → new BlockPhysicsEvent(...); PluginManager.callEvent(...)   (plugin listeners)
                  → BlockState.handleNeighborChanged → DiodeBlock.neighborChanged
                      → checkTickOnNeighbor, or dropResources + removeBlock
```

The listener runs synchronously **after** the slot has changed and
**before** the setter returns. Plugin exceptions are caught by the event
manager. A `ReportedException` from block code still propagates after the
write.

**Counterexample (control flow).** Take a chest with a comparator beside
it. Slot 0 holds 8 named stones and slot 1 holds a Shulker Box. A
`QUICK_MOVE_IN` (Alt + Shift + left) moves the stones into the box. Through
Bukkit setters that takes two block-entity writes.

1. `setItem(0, empty)` fires `BlockPhysicsEvent`. A listener, such as a
   sorting, hopper-emulation or protection plugin, sees the chest with the
   stones gone and the box still unchanged. Suppose it puts its own copy
   of the 8 stones back in slot 0, or moves the box to slot 5.
2. `setItem(1, boxWith8)` then publishes. In the first case the stones are
   duplicated (8 in slot 0 and 8 in the box). In the second case an
   unchanged box stays in slot 5 and a credited box appears in slot 1,
   which also duplicates the stones.

Revalidating between the writes does not help. If it fails after write 1,
the engine must restore slot 0 after a listener has observed the change.
That is the compensation the SA3 rules forbid
([SA3 failure model](sa3.md#failure-model-and-executable-counterexamples)).
The SA1 prototype's rollback (`view.setItem(raw, beforeBox)`,
`view.setCursor(beforeCursor)`) is exactly that path.

The same holds for any plan with two block-entity cells. With a single
block-entity cell, a narrower boundary is conceivable (alternative A1):
write the cells that fire no callbacks first, then the one block-entity
cell last, and check comparators beforehand. That rests on the call graph
above, not on an API guarantee.

Writes to the player's own storage fire no plugin events in this build:

- `Inventory.setItem` is `NonNullList.set`, or `EntityEquipment.set` for the offhand.
- `CraftHumanEntity.setItemOnCursor` calls `setCarried` and then sends the cursor packet at once (`broadcastCarriedItem`).

### Blocker 3: identity is weaker than the qualified Fabric adapter

**Static.**

- **Shared stack references.** `CraftInventory.getItem` returns mirrors, so
  the API cannot show when two cells share one stack object. Fabric's
  `VanillaStorage` rejects shared stack references before any write (the
  [SA3 alias counterexample](sa3.md#failure-model-and-executable-counterexamples)).
  On Paper they could not be detected. Writes that replace whole stacks
  would split a shared stack and duplicate it. Vanilla does not produce
  this state; only a faulty plugin or NMS code would.
- **Storage provenance.** Plugin inventories (shop menus, `/invsee`,
  backpacks) can open a 27-slot `CHEST` view whose `getHolder()` is a
  real `Chest`. Through the API a view can be tied to the live block by
  comparing `view.getTopInventory()` with `block.getState(false)`'s
  inventory. `CraftInventory.equals` delegates to the underlying
  `Container.equals`, which is identity for block entities. That is
  implementation behavior, not documented API, but it is workable.
- **Backing type.** The exact backing-class checks that Fabric needs, and
  that rejected Lithium's `LithiumStackList`, are not expressible. Paper
  ships no such alternate list, but forks and NMS plugins can.

### What does work on the public API

**Static**, Paper 26.3 build 273:

- **Generation from events.** Every serverbound click fires
  `InventoryClickEvent` in `handleContainerClick`, including clicks the
  client predicted correctly. `InventoryOpenEvent`, `InventoryCloseEvent`,
  `InventoryDragEvent`, `InventoryCreativeEvent`, `InventoryMoveItemEvent`
  and `InventoryPickupItemEvent` cover the other vanilla paths. Direct
  `setItem` calls by plugins fire nothing. The semantic snapshot comparison
  still catches every visible change, with the same accepted limit as
  Fabric: a change restored before the next comparison is not seen.
- **Full synchronization before an answer** (`Player.updateInventory()`), on
  the same connection as the plugin message.
- **Policy and permission.** Q-SA6 is already decided: a cancellable
  Unified event, no synthetic click events, a startup warning, and
  `unified.shulker_access` with default `false`.

### Alternatives for the PO

#### A1: Bukkit API only, with a new observation schema and a narrower write boundary

- **Protocol.** Add schema 3 of `unified:shulker_access` under Protocol V1,
  with no new frame layout, and declare it explicitly in `SCHEMAS`.
  - The server sends a full vanilla synchronization immediately before every `SA_STATE` and `SA_RESULT`, on the same connection.
  - The `stateId` the server sends is 0 and ignored. On processing the answer, the client adopts its own menu state id as the revision's state.
  - The server does not check the observed state id and cursor digest. Under schema 2 they are already mismatch checks only. The guarantee rests on the single-use revision bound to an event-driven generation and full semantic snapshots.
  - Fabric keeps schema 2. The client gains a schema 3 path.
- **Writes.**
  - Callback-free cells first: the player's main inventory, hotbar and offhand, and the Ender Chest after its listeners are verified.
  - The cursor next, then at most one block-entity cell, last.
  - Refuse every plan that changes two block-entity cells. That is `QUICK_MOVE_IN` from a chest or barrel slot into a box in the same container. It could be allowed only when no comparator is within range.
  - No restoration after the first write. A read-back mismatch is `FAULT`.
- **Relies on** the behavior of Paper 26.3 traced above, which the API
  does not promise. It needs a supported-build guard (refuse on other
  builds or forks) and re-inspection on every Paper update.
- **Limits.** Shared stack references cannot be detected. One documented
  interaction is refused that Fabric allows.
- **Cost.** Protocol and client work as well as the plugin.

#### A2: approved Paper NMS adapter (Mojang-mapped), reusing the Fabric engine

- Paper 26.3 runs with Mojang mappings, the same names `server/common` is
  compiled against.
- A Paper adapter would reuse `ShulkerEngine` and `VanillaStorage`:
  - exact-class and backing-list checks;
  - shared-reference alias rejection;
  - the menu state id and `CursorDigest`;
  - publication by reference without callbacks;
  - `setChanged` only after commit.
- Bukkit events replace the Fabric Mixins for the menu generation
  (`InventoryClickEvent`, open and close).
- Schema 2 and the client stay unchanged, and parity with dedicated Fabric
  is complete, including two-block-entity plans.
- **Needs approval of:**
  - NMS in `:plugins:paper` (the companion architecture's module rules and Shulker Access §9 both reserve this for the PO);
  - build tooling: paperweight-userdev, or reuse of the Loom Mojang-mapped inputs, which the module does not use today;
  - re-qualifying Paper's patched vanilla classes on every supported build.
- The plugin is already released per Minecraft version (`26.3.x`), so a
  per-version lock fits the existing version scheme.

#### A3: keep Paper read-only for REL1

- No change. Shulker Preview, Shulker Summary and the existing
  availability rules continue, and Inventory Tabs stays hidden on Paper.
- The PO's personal server keeps read-only previews.
- SA4 moves after SA5 or after REL1.

### Recommendation and minimum decision

**Recommendation: A2.** It is the only option that keeps the boundary
already qualified on Fabric, with:

- reference publication without callbacks;
- shared-alias rejection;
- the state id and cursor digest;
- schema 2 without a client change.

It confines the new risk to a reviewed dependency instead of an informal
reliance on Paper's call graph. A1 is feasible but weaker. It still
depends on implementation behavior, adds a protocol schema and refuses one
interaction. A3 is the safe default if neither is acceptable.

**Minimum decision needed:** choose A1, A2 or A3.

- **For A2,** also approve:
  - Mojang-mapped NMS in Unified Server Paper, limited to the Shulker Access adapter;
  - the build approach, paperweight-userdev or the Loom Mojang-mapped inputs (a new Gradle plugin or dependency needs approval under AGENTS.md).
- **For A1,** also approve:
  - schema 3 (the semantics above);
  - the supported-build guard;
  - the refusal of plans with two block-entity cells;
  - the shared-reference limitation.

## SA4.1 Paper Stabilization (2026-12-19)

PO brief SA4.1, approved 2026-12-19. These items were approved:

- recover from explicit `BUSY` during legitimate gestures;
- profile request-budget exhaustion, narrowly;
- make `/unified player` report effective current authorization;
- keep every transaction guarantee;
- change budgets only on measured evidence.

The benchmark suspension stays in force. Unchanged:

- Protocol V1 and schema 2;
- the single engine and the NMS adapter boundary;
- build qualification, provider default-off and the separate permission;
- protection integration;
- the Inventory Sort suspension and the SA5 drop deferral.

Code: `478d921` (effective access report, development profile, BUSY
contract tests), `b51dc0d` (client recovery), `c49dae3` (acceptance
scenarios), on top of `95ed41e`.

### The BUSY contract (proved before recovery)

Shulker Access frames can be answered `BUSY` in three places. Each one is
before anything is read or written:

| Source | Where | Token |
| --- | --- | --- |
| The tick's time or request budget | `Admission`, before decoding (`ADMIN_BUSY`); the frame is decoded only to echo its id | untouched |
| The session's Shulker Access rate (20/s, burst 64) | `ShulkerDesk.answer`, before the token is taken | untouched |
| The session's previous frame still being answered | `ShulkerDesk.answer`, first check | untouched |

A `BUSY` is never remembered for replay, and no `BUSY` is sent after the
engine runs. So `BUSY` always means "not applied, token unused". Unit
tests pin this:

- `ShulkerDeskTest.busyOverTheTickBudgetAppliesNothingAndKeepsTheToken`;
- `busyFromTheSessionRateAppliesNothingAndKeepsTheToken`.

In both, the same token authorizes a write after the `BUSY`, and exactly
one write is applied. The semantics did not need correcting.

### Measured cause of BUSY

The measurement is `SaProfile`, development only. It is off unless the
server JVM runs with `-Dunified.dev.saProfile=true` (the test harness sets
it from `UNIFIED_SA_PROFILE=1`). It keeps fixed per-section counters,
appended to `/unified stats`. Two runs of the same two-client scenario
were made one after the other, with nothing else running, from the same
working tree:

- Fabric `SA3-TCP`: `run-8yi5uwmb`;
- Paper `SA4-PAPER-TCP`: `run-y2nv2shq`.

Snapshots taken at the same points in the scenario:

| Section (after the two-client part) | Fabric 26.3: n, mean, max | Paper 26.3 build 273: n, mean, max |
| --- | --- | --- |
| Whole admitted frame | 210, 589 µs, 7.7 ms | 212, 612 µs, 8.2 ms |
| Decode / send | 27 µs / 31 µs | 26 µs / 29 µs |
| Observation (engine) | 91, 161 µs | 93, 208 µs |
| Preflight | 107, 132 µs | 107, 138 µs |
| Plan | 106, 217 µs | 106, 201 µs |
| Permit (Paper: event only with listeners) | 0.5 µs | 3.1 µs |
| Revalidation (prepareSave, resolve, unchanged) | 32 µs | 72 µs |
| Publish | 7 µs | 7 µs |
| Notify (`setChanged`, `broadcastChanges`) | 342 µs | 331 µs |
| Resynchronization | 13 µs | 15 µs |
| Read-back | 27 µs | 45 µs |
| Total processing | 123.7 ms | 129.7 ms |
| BUSY by reason | time budget 69 (all in the deliberate burst test) | time budget 68 (the same test) |

Before the parity section the two snapshots were 112 frames, 88.3 ms on
Fabric and 113 frames, 92.0 ms on Paper. No `BUSY` came from the
per-tick request count, the session rate or reentrancy.

Findings:

1. **The budget is smaller than one frame.** A typical admitted Shulker
   Access frame costs 0.6 ms, mostly vanilla's `broadcastChanges` and
   planning. The first frames, before the JIT has compiled the path, cost
   up to 8 ms. The default `limits.max_tick_micros` is 500 µs. It is
   checked before a frame starts and cannot interrupt one, so the first
   frame of a tick always runs and any later Shulker Access frame in the
   same tick is refused. Two players acting in the same tick, or one
   player's frame landing in a tick another frame already used, give
   `BUSY`. That is the whole mechanism, on both platforms.
2. **Paper is about 5% more expensive**, not a different mechanism:
   +46 µs per observation, +40 µs revalidation, +18 µs read-back (Paper's
   menu identity checks and CraftBukkit wrappers). Slightly longer frames
   make a shared tick a little more likely. The SA4 runs that met `BUSY`
   more often on Paper were timing coincidences of this kind, not
   per-player limits, the request count, reentrancy or excessive
   observation refreshes.
3. **The measurement does not distort the result.** It costs two
   `System.nanoTime()` calls per section, and Paper and Fabric carry it
   alike. The production path runs with it off.

### Request budgets: unchanged

Every default is kept: `limits.max_tick_micros` 500,
`limits.requests_per_tick` 64, and Shulker Access 20/s with burst 64. With
client recovery, a `BUSY` costs a backoff of one tick or more, and nothing
is lost or stopped. The measurements show the budget effectively admits
**one Shulker Access frame per tick server-wide**, so concurrent players'
gestures run alternately.

**[Proposed]** If the PO wants concurrent gestures to share ticks, the
smallest justified change is `limits.max_tick_micros` **1500**: about two
typical frames, 3% of a 50 ms tick. Expected impact and protection:

- At most 1.5 ms of Unified work per tick, plus at most one frame over it,
  as today.
- Two players' frames would usually share a tick.
- Flooding stays bounded: time per tick, request count per tick, and each
  session's rate and quiet windows are unchanged.

This needs a PO decision and is not applied here. It is not a substitute
for the client recovery.

### Client recovery (production, shared by Fabric and Paper)

`ViewGestures`: a gesture step answered `BUSY` is put back first in the
gesture's queue.

- **Backoff.** It waits 50, 100, 200, then 400 ms and is planned again
  from what the client shows at that moment.
- **Intent checks.** It goes through the same checks as every step: the
  same box, the same intended item and components (Q-SA34-1), the
  current revision.
- **Never resent.** The old frame is never resent.
- **Token.** The token the `BUSY` left unused is kept only while nothing
  changed since it was sent: the same menu, generation and state. If
  anything changed, the step asks for a fresh observation first. An
  observation answered `BUSY` is recovered the same way.
- **Bounds.** At most 4 `BUSY` answers per step and 16 per gesture. One
  request is in flight, and nothing is queued beyond the existing
  64-step gesture queue. Then the gesture stops with the refusal notice.
- **Stops.** The recovery stops, and nothing more is sent, when:
  - the menu closes;
  - the selected tab changes;
  - interactive access is lost (revocation, provider off);
  - an outside change reaches the box (another player, a command, a
    replaced box);
  - the material a step meant to move is gone or different.
- **Not retried:** unknown outcomes (no answer within 5 s), `FAULT`,
  `STALE`, `DENIED`, `INVALID` and `UNAVAILABLE`. They stop the gesture
  as before.
- **Scope.** Single panel clicks outside a gesture still report a `BUSY`
  and need another click. This is unchanged and listed in the limits.

### Effective authorization diagnostics

`/unified player <name>` now reports, for a negotiated session:

```text
Shulker Access now: available | unavailable, <first reason>
  Negotiated at connection: granted | not granted | granted, but the client did not declare it (older client)
  Provider: on | off
  Runtime: attached | not attached[, <reason>]
  Permission now: yes | no | not checked
  Session: [stopped after a FAULT; ]OK n, refused n, faults n, replays n
```

Reasons, in order:

1. the provider is off;
2. the runtime is not attached (on Paper with the unqualified build named);
3. not permitted now;
4. not negotiated on this connection;
5. stopped after a `FAULT` until reconnect.

The permission is the platform's live check: `unified.shulker_access` on
Paper, and on Fabric `unified:shulker_access` or operator level 2. A
grant during a session never restores old tokens: access returns only
through a new negotiation and observation. With the provider off and
nothing negotiated, the report is one line.

### Acceptance

All runs are on real TCP with the PO-authorized fixtures, from frozen
artifacts the runner built and verified (`verifyDist`) itself. Every
attempt is listed, including the failures and interruptions.

**Artifacts.** The SA4.1 evidence series used these, identical in every
run (the corrective change below touched only the test harness, so the
distributed JARs did not change):

| Artifact | SHA-256 |
| --- | --- |
| `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `12426271320c801296bc7e5a477901d9cb9d6f04b0bccc76c0e062431016ad82` |
| `unified-server-26.3.0-alpha.1-SNAPSHOT.jar` (universal) | `8b594a653bf139a0b76fa911c500b468e2943af1d1f0c4a6fc242eb0068cb13d` |
| `unified-server-26.3.0-alpha.1-SNAPSHOT-paper.jar` | `e5b2764e12d8f6e5b67f4f279b85bdcb40282f0abd9f9b3fcd814688783d326f` |
| `unified-server-26.3.0-alpha.1-SNAPSHOT-fabric.jar` | `289942651641c1ca01f80869d1f5729054b527b1161e3e5d0cab1b02b2f6f73c` |
| `unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `a66cda5b32eaf1616439203e8e64d66ee8d73b7814501501f9f40c8384bb258f` |
| `unified-server-26.4.0-alpha.1-SNAPSHOT.jar` | `639fbcee094a0ce3b0ed50a3c306ce7f69386ae41abb589a762e0633ebec6fc4` |

**What the backpressure part asserts** (`Sa3TcpScenario.backpressure`,
host, on Fabric `SA3-TCP` and Paper `SA4-PAPER-TCP`). The tick budget is
set to its minimum (50 µs) before the box is opened, and each gesture
step is preceded by frames that use the tick, so the server really
answers `BUSY`:

1. Shift-drag out over every cell: at least two recoveries, none
   exhausted, every stack moved exactly once.
2. Shift-drag back in: every stack back.
3. Right-drag distribution: exactly one dirt per cell, the rest on the
   cursor, and a left-drag collects it back.
4. The wheel, five steps: exactly five items moved.
5. Budget exhaustion: one step tried exactly 1 + 4 times, then the gesture
   stops.
6. Revocation during the backoff: nothing more is sent, and the report
   says "not permitted now". A regrant reports "available" and needs a
   new observation.
7. A tab change during the backoff: the recovery stops.
8. The menu closing during the backoff: nothing more is sent.
9. The source material replaced during the backoff: the step is not
   rebuilt, and nothing moves.
10. An unknown outcome (the answer withheld past 5 s): exactly one frame,
    no recovery.

After every part, the hidden parent holds only the box, and the totals of
box, player inventory and cursor equal those before the part. The
provider off and on report checks follow. The client counters line
(`sent, skipped, stops, observations, recovered, exhausted, recovery
stops`) was `[46, 45, 5, 1, 14, 1, 3]` or `[59|69, 45, 5, 1, 27|37, 1, 3]`.
The number of real `BUSY` answers recovered varies with timing, and every
other count is constant.

**Attempts, in order** (all on 2026-12-19):

| # | From | Command | Result |
| --- | --- | --- | --- |
| 0 | `c49dae3` | five `--profile fast SA4-PAPER-TCP` | Not run: the runner refuses case IDs with a profile (usage error). No game started |
| 1 | `c49dae3` | `--profile fast --feature shulker_access` ×5 | `SA4-PAPER-TCP+optimized` PASS 5/5 (`run-n7axk6yd`, `run-rlxmcq3u`, `run-i5p_200n`, `run-uqkbxuv8`, `run-ioh6t9l7`). See the Fast note for the other cases |
| 2 | `c49dae3` | `SA4-PAPER-TCP` (baseline) ×5 | PASS `run-qv3prz6k`, PASS `run-lvgxnzas`, **FAIL** `run-xcraka17`, PASS `run-3mwi9iu2`, **FAIL** `run-_5gpvrs4` |
| 3 | `c49dae3` | `SA3-TCP SA4-PAPER-UNQUALIFIED AT3-PAPER-TCP SA32-PAPER`; `--minecraft 26.4 SA3-TCP` | `SA3-TCP` PASS (`run-ffkn2vrv`); 26.4 `SA3-TCP` PASS (`run-hzf2orii`); the three Paper cases are in-game PASS, focus guard FAIL (note below) |
| 4 | working tree, diagnostic only | `SA4-PAPER-TCP` ×4 with the cleanup answers logged | PASS 4/4 (`run-j9zsb5jb`, `run-pqxkskry`, `run-aywe7_hb`, `run-lp1rh0_6`); every cleanup answered `OK` |
| 5 | `0bccb35` | `SA4-PAPER-TCP` (baseline) ×5 | **PASS 5/5**: `run-n8548ywu`, `run-eki24z3d`, `run-4t17y274`, `run-1zbir89o`, `run-c3hn_6my` |
| 6 | `0bccb35` | `--profile fast --feature shulker_access` ×5 | **`SA4-PAPER-TCP+optimized` PASS 5/5**: `run-c1ggbbvb`, `run-0bhx45vu`, `run-igs9tin7`, `run-g7aevi6f`, `run-naemggqh` |
| 7 | `0bccb35` | `SA3-TCP SA4-PAPER-UNQUALIFIED AT3-PAPER-TCP SA32-PAPER` | `SA3-TCP` PASS (`run-76t7tlod`); the three Paper cases are in-game PASS, focus guard FAIL |
| 8 | `0bccb35` | `--minecraft 26.4 SA3-TCP` | PASS (`run-mj9by_ka`) |

**The two failures in attempt 2.**

- **Symptom.** Both runs failed at "concurrent spreads conserved every
  item", the SA3.5 race check that runs after the even-split race. The
  race itself had passed: exactly one `OK` and a genuine `STALE`.
- **Inferred cause** (not directly observed). The winner's two raw
  cleanup frames, which move its split back out, were sent without
  checking their answers. Under the 500 µs budget, one of them was
  probably answered `BUSY` and left part of the split in the box. A
  `BUSY` applies nothing, so no item was lost.
- **Why the cause is unconfirmed.** The failing check combined the box
  comparison with the player totals, which hid which side differed.
- **Corrective change, `0bccb35`, harness only:**
  - the cleanup frames (`actRetrying`) and the swap-back check their
    answers;
  - a `BUSY` there is a logged, counted harness retry with the same
    unused token;
  - the box and the totals are asserted separately.
- **Restarted count.** The five-run count was restarted from that commit
  (attempts 5 and 6) and passed 10/10. The instrumented attempt 4 did not
  reproduce the failure.

**Harness retries in the passing runs.** These are infrastructure retries
counted on the host, never production recovery: 0, 1, 1, 1, 1 (baseline)
and 3, 1, 0, 3, 1 (optimized). Fabric `SA3-TCP` had 0, and 1 on 26.4.

**The Fast suite (attempts 1 and 6) is not a clean PASS.**

- **In-game verdicts.** Every case's in-game verdict passed in all ten
  invocations: `AT1-SETTINGS`, `AT2-MOUSE`, `AT2-SHULKER`, `AT2-TABS`,
  `SA2-FABRIC`, `SA3-STORAGE`, `SA4-PAPER-UNQUALIFIED` and
  `SA4-PAPER-TCP`, in their baseline and optimized variants as Fast
  selects them.
- **Runner verdicts.** The runner nevertheless reported FAIL for the
  graphical cases, for two reasons:
  - **A genuine focus report.** In Fast runs 1 and 2 of attempt 1, the
    guard saw `AT2-TABS+optimized`'s window activated ("a test window took
    focus"). SA4.1 changes no window or focus code. **[Open]** It is
    recorded for the PO and was not reproduced in attempt 1's run 3.
  - **A blind guard.** From about 19:05 on, the guard never saw any game
    window ("focus isolation not verified"), so focus isolation could not
    be checked, and the cases fail. Two observations locate the cause:
    - KWin still places every window on `HDMI-A-1`, and still writes its
      own messages to the user journal.
    - KWin scripts' `print` output no longer reaches the journal. A
      one-line probe script confirmed this. KWin and the session ran
      unchanged, and the session was not locked.

    This is a desktop logging problem outside the repository. The PO's
    KWin settings were not touched.

  These runner verdicts stay FAIL as reported. The Fast suite should be
  rerun once the focus guard sees windows again (for example after the
  next login).
- **The two-client cases.** `SA3-TCP` and `SA4-PAPER-TCP` (both
  variants) record no game PIDs for the guard, so the runner gives them no
  focus verdict in any run, before or after the guard went blind. Their
  PASS is the in-game verdict of both host and guest, unaffected by the
  guard.

**Earlier SA4.1 runs** made while developing, from the working tree:

- Fabric `SA3-TCP` (`run-8yi5uwmb`) and Paper `SA4-PAPER-TCP`
  (`run-y2nv2shq`), both PASS, are the profiled runs above.
- Before them, `run-ppvrfoij`, `run-j32b7n4l` and one more attempt failed
  in the new backpressure part, for test faults:
  - the budget was set after the box was opened, and a live configuration
    change invalidates tokens (by design), so `STALE` came where `BUSY`
    was expected;
  - the test's own box replacement removed five dirt before the
    conservation check.

**Other validation from `0bccb35`'s tree.** These passed:

- unit tests: `:libs:protocol`, `:server:common`, `:mods:server`,
  `:plugins:paper`, `:plugins:paper-shulker`, `:client:fabric`;
- 26.3 `collectJars verifyDist verifyDistNegative` (62 scenarios) and 26.4
  (55 scenarios, with `--no-configuration-cache`);
- `git diff --check` and the workflow trigger check.

### Test integrity

- **Production recovery** is exercised only through real input: drags,
  the wheel, presses. Recoveries are counted by the client's own
  counters, and each one is a real server `BUSY`.
- **Infrastructure retries.** The scenario's raw-frame helpers
  (`observe()` for revisions, `act()` for Paper counterexample setup) may
  retry a `BUSY` up to four times. Each is logged as
  `SA4.1 harness retry` and counted in the final line, and they never
  carry a gesture.
- **The race** no longer accepts `BUSY` as the losing answer. A side
  answered `BUSY` resends the same token, observed state id and cursor
  after the other side settled. That resend must be refused `STALE`, so
  every race still proves one success and one genuine stale rejection.
  The dedicated stale cases (equal replacement, revocation and regrant,
  menu generation, hopper, death, reconnect) are unchanged.
- **Deliberate `BUSY`** in the backpressure section is real server
  admission: the minimum tick budget plus frames sent ahead of the
  gesture's own frame. It is never a client-side fake.
