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

**SA4.1 Final Qualification (2026-12-20)**:
- the PO approved a separate Shulker Access budget,
  `limits.shulker_access_tick_micros`, default 1500 µs;
- a deterministic regression shows that the two initial conservation
  failures were a test-cleanup defect, not a product loss;
- single clicks now recover from `BUSY`;
- the focus guard is reliable.

Five consecutive baseline and five consecutive optimized `SA4-PAPER-TCP`
runs passed on the final frozen artifacts, with focus verified in each
([final qualification](#sa41-final-qualification-2026-12-20)).

**Build 277 (2026-12-22).** Paper 26.3 build **277** is qualified beside
273 and is the build recommended for a new installation
([qualification](#build-277-qualification-2026-12-22)).

- [Decision](#decision-a2-approved-2026-12-19)
- [Boundary and design](#boundary-and-design)
- [Acceptance](#acceptance)
- [Qualifying another Paper build](#qualifying-another-paper-build)
- [Installation for the PO](#installation-for-the-po)
- [Limits and open items](#limits-and-open-items)
- [Safety gate (2026-12-19)](#safety-gate-2026-12-19), the original blocked record
- [SA4.1 Paper Stabilization (2026-12-19)](#sa41-paper-stabilization-2026-12-19)
- [SA4.1 Final Qualification (2026-12-20)](#sa41-final-qualification-2026-12-20)
- [Build 277 qualification (2026-12-22)](#build-277-qualification-2026-12-22)
- [Paper builds for the other targets (2026-12-25)](#paper-builds-for-the-other-targets-2026-12-25)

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
`PaperShulkerAccess.QUALIFIED_BUILDS` (today `{273, 277}`, Minecraft `26.3`, brand
`papermc:paper`): exact numbers, never a range. 276 lies between two
qualified builds and is refused. Successful compilation never qualifies a
build. To add one, whether a newer 26.3 build or the first stable build of a
later release:

1. **Pin it.** Take the build number, channel (`STABLE` only) and SHA-256
   from `fill.papermc.io/v3/projects/paper/versions/<mc>/builds`. Add the pair to
   `paperBuilds` in `tests/server-runtime/build.gradle.kts`; the
   `downloadPaper<n>` task then checks the hash. `paper_dev_bundle` in
   `plugins/paper-shulker/gradle.properties` stays on the oldest qualified
   build of a release, so the adapter never compiles against a member an
   older qualified build lacks.
2. **Compile.** Run `./gradlew :plugins:paper-shulker:build`, then the same
   against the candidate with
   `-Ppaper_dev_bundle=<mc>.build.<n>-stable`. The adapter compiles with
   `-Werror` against both dev bundles.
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
   They must be byte-identical. For build 273: 9685 classes, 0 differences;
   for build 277: 9686, 0 differences. The patched JAR can be produced
   without starting a server or accepting the EULA:
   `java -Dpaperclip.patchonly=true -jar paper-<mc>-<n>.jar` in an empty
   directory.
5. **Patch review.** Compare the patched runtime JAR with the one of the
   nearest qualified build, class by class. Read the bytecode
   (`javap -p -c`) of every changed class the engine or the adapter
   touches, items, players and levels included, and always of Paper's
   patched classes:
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
6. **Acceptance.** Add the build's cases to `tests/acceptance/cases.json`
   (`gradle_args`: `-Punified.test.paperBuild=<n>`, as the `-277` cases do).
   Run `SA4-PAPER-TCP-<n>` (two clients, real TCP, every counterexample)
   three times in a row in a PO-authorized fixture, then the Paper
   regressions `AT3-PAPER-TCP-<n>`, `SA32-PAPER-<n>` and
   `AT3-PAPER-LUCKPERMS-<n>`, `SA4-PAPER-UNQUALIFIED`, and `SA4-PAPER-TCP` on
   the previously qualified build with the same artifacts.
7. **Record.** Add the build number to `QUALIFIED_BUILDS` and to the
   compatibility rows below, with the evidence, in one commit. Then update
   the changelog and the installation instructions.

A build that fails any step stays refused. That is the safe outcome: the
plugin reports the reason and every other provider keeps working.

## Installation for the PO

Updated for the build 277 qualification (2026-12-22). The coding agent
never installs, restarts, updates or downgrades the personal server. Install
on a **disposable** server first: the manual cases SA-05 to SA-09 in the
[QA backlog](pending-manual-tests.md). Moving to the personal server is the
PO's decision.

**1. Check the Paper build.** Run `version` in the server console. Shulker
Access is qualified for exactly two builds of **Paper 26.3**:

| Build | SHA-256 of the official download | Use |
| --- | --- | --- |
| **277** (2026-12-12) | `7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425` | **Recommended** for a new installation or an upgrade: the latest stable 26.3 build on 2026-12-22 |
| 273 | `2279e4e07120679c8847eee24565b37494b8189b7fd9f33767a3757f2f041364` | Still qualified |

On any other build or fork the plugin loads and every other provider works,
but Shulker Access stays off with the reason in the log and in
`/unified validate`. **If your server runs another build, do not install
it for Shulker Access.** Either that build first passes
[Qualifying another Paper build](#qualifying-another-paper-build), or you
update the server to build 277, which is your decision and your action.
From build 277 on, Paper renames the world setting
`maps.item-frame-cursor-update-interval` to an item-frame map update
interval and migrates it at the first start: back up `config/` as well, and
compare that setting if you changed it. What changed between older builds
(for example 218) and 273 was not reviewed.

**2. Files.** Built by `./gradlew collectJars` into `dist/`. The SHA-256 of
the artifacts qualified on 273 are in the
[final qualification](#artifacts-final-qualification). Support for 277 needs
a server JAR built from `66dd815` or later: older ones refuse it.

| Where | File |
| --- | --- |
| Server `plugins/` | `unified-server-26.3.0-alpha.1-SNAPSHOT.jar` (universal, the JAR the acceptance ran). Exactly one Unified Server JAR; remove any older one. The `-paper.jar` fallback built alongside was not part of this qualification |
| Each player's `mods/` (Fabric 26.3) | `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` |
| Each player's `mods/` (Fabric 26.4, for other servers) | `unified-client-26.4.0-alpha.1-SNAPSHOT.jar` |

Players need the client from this build for single-click recovery. Older
SA4.1 clients still work and recover gestures only.

**3. Back up first** (server stopped):

- the world folders (`world`, `world_nether`, `world_the_end`);
- `plugins/UnifiedServer/config.json`, if it exists;
- the current Unified Server JAR, if any;
- your permissions data (for example LuckPerms' storage).

**4. Configuration** (`plugins/UnifiedServer/config.json`, written with the
defaults at first start):

| Key | Default | Meaning |
| --- | --- | --- |
| `providers.shulker_access` | `false` | Turns Shulker Access on. Off by default |
| `limits.shulker_access_tick_micros` | `1500` | **New in SA4.1 (PO decision 2026-12-20).** Shulker Access's own time budget per tick, 50–5000 µs |
| `limits.max_tick_micros` | `500` | Time budget per tick for Target Info and administration. It no longer covers Shulker Access |
| `limits.requests_per_tick` | `64` | Requests per tick, every kind counted together (unchanged) |
| `limits.requests_per_second`, `limits.burst` | `4`, `8` | Target Info per player (unchanged). Shulker Access has its own fixed per-player rate, 20/s with a burst of 64 |

How existing files behave:

- **No new key.** A `config.json` from before SA4.1 has no
  `shulker_access_tick_micros`, so it gets **1500**. Nothing to edit.
- **Your values stay.** The `max_tick_micros` and other values in your file
  are kept, and the file is never rewritten.
- **Old behaviour.** To keep the former single-frame behaviour, set
  `limits.shulker_access_tick_micros` to `500` explicitly.
- **Admission, not a limit.** The budget decides whether a request starts.
  It never cuts a running request short, so one tick can go over it by at
  most one request's cost (about 0.6 ms).

Turn it on in the file:

```json
{ "providers": { "shulker_access": true } }
```

Or live, with `/unified config set providers.shulker_access true`, then
`/unified reload`. Both need `unified.admin.config`. A warning confirms the
provider is on and says which events protection plugins see.

**5. Permissions.**

| Permission | Default | Grants |
| --- | --- | --- |
| `unified.shulker_access` | `false` | Using Shulker Access. Operator status does not grant it |
| `unified.admin` | op | `/unified` status commands |
| `unified.admin.config` | `false` | Changing the configuration (`/unified config set`, `/unified reload`), together with `unified.admin` |

Example with LuckPerms: `/lp user <name> permission set unified.shulker_access true`.

**6. Check.**

- `/unified validate` shows `[PASS] Provider shulker_access: attached on a
  qualified Paper build …`.
- `/unified status` shows `Request limits: … 500 µs per tick, Shulker Access
  1500 µs per tick, …`.
- `/unified config get limits.shulker_access_tick_micros` shows
  `Current: 1500`.
- `/unified player <name>` shows `Shulker Access now: available` for a
  connected player who has the permission. Otherwise it gives the first
  reason ([report](#effective-authorization-diagnostics)).

**Protection plugins.** Shulker Access moves fire `UnifiedShulkerAccessEvent`
(cancellable). They never fire `InventoryClickEvent` or
`InventoryDragEvent`. Only containers the player opened by reach qualify.

**7. Rollback.** Either of these disables the feature at once:

- `/unified config set providers.shulker_access false`, live; access ends
  at the next request;
- removing `unified.shulker_access`.

To remove the plugin, stop the server, delete the JAR and start again. To
go back to an earlier Unified Server JAR, stop the server and swap the JAR.
An older JAR reports `limits.shulker_access_tick_micros` as an unknown key
and ignores it, so the file needs no edit. Restore the backed-up
`config.json` only if you want the old file back exactly. Nothing
Unified-specific is stored in the world: boxes and their contents stay
ordinary vanilla items, and the world loads unchanged without Unified.

**8. Manual regression.** The consolidated checklist is
[SA-09](pending-manual-tests.md) in the QA backlog.

## Limits and open items

- **Two qualified builds.** Paper 26.3 builds 273 and 277 only (277 since
  2026-12-22). Forks and every other build are refused, and Paper 26.4 had no
  stable build when last checked (2026-12-12).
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
- **Gestures under the request budget.** Resolved by SA4.1. A step answered
  `BUSY` is recovered with a bounded backoff
  ([recovery](#client-recovery-production-shared-by-fabric-and-paper)).
  The final qualification added single clicks and the PO's
  1500 µs Shulker Access budget, so two players' frames usually share a
  tick ([final qualification](#sa41-final-qualification-2026-12-20)).
  Some limits remain:
  - Alt quick access and Alt+Shift+click with the panel are single
    requests outside the gesture contract. They still report `BUSY` and
    need another click.
  - A click is retried only while the slot, the cursor and the revision
    are unchanged. Otherwise it stops quietly and asks for nothing.
- **Focus guard.** Resolved by the final qualification. The monitor is
  proved before admission and after each case, and an unverifiable
  graphical case is BLOCKED, never PASS. Why KWin script output stopped
  reaching the journal in the previous session is still unknown
  ([focus guard](#focus-guard-reliability)).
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

*Superseded on 2026-12-20: the PO approved a separate Shulker Access
budget, `limits.shulker_access_tick_micros`, default 1500 µs
([final qualification](#sa41-final-qualification-2026-12-20)). This
section is kept as the SA4.1 record.*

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

## SA4.1 Final Qualification (2026-12-20)

**Status: implemented and validated under the PO's SA4.1 final brief
(2026-12-20); awaiting PO review.** Starting HEAD `332f937`. Production
code was frozen at `50c0f62`. Later commits change only tests, test
infrastructure and documentation, and every counted run used the same
frozen, SHA-256-verified artifacts
[listed here](#artifacts-final-qualification). Commits:

| Commit | Kind | Change |
| --- | --- | --- |
| `535de0d` | infrastructure | Focus guard: monitor proved before admission and after each case, stale guards reaped, two-client PIDs |
| `5422652` | production | Separate Shulker Access tick budget, default 1500 µs |
| `f0f18c8` | production | Single clicks recover from `BUSY` through the gesture contract |
| `cfab406`, `ad1831b`, `429979f` | test | Deterministic cleanup-`BUSY` regression and authoritative conservation |
| `50c0f62` | docs | Specifications and changelogs (production frozen here) |
| `9884579`, `e9dd341` | infrastructure | Test windows stop advertising `WM_TAKE_FOCUS`, so KWin never activates them |
| `e0adabe` | test | The regression's setup split retries a correct `BUSY` |
| `8ff06cd`, reverted by `56979e8` | infrastructure | A longer canary wait, based on a wrong explanation; reverted |
| `e6519a5` | infrastructure | KWin scripts run through `Scripting.start`, not a reused script id |
| `a5f23ef` | docs | AT4.2 registered in the roadmap (PO request 2026-12-20, not implemented) |

### Request budget (PO decision 2026-12-20)

The PO chose a **new key for Shulker Access only**, so no other provider's
budget changes:

| Key | Default | Covers |
| --- | --- | --- |
| `limits.shulker_access_tick_micros` | **1500** (50–5000, live) | Admitting and charging `SA_STATE_REQUEST`, `SA_ACTION` and `SA_SPREAD` frames |
| `limits.max_tick_micros` | 500 (unchanged) | Target Info queries and administration frames |
| `limits.requests_per_tick` | 64 (unchanged) | Every frame, counted together |

Per-player Shulker Access limits (20/s, burst 64), quiet windows, the
HELLO throttle, flood protection and client recovery are unchanged.

- **Existing files.** A configuration without the new key gets 1500; an
  explicit value is respected (unit test
  `shulkerAccessBudgetDefaultsTo1500AndKeepsExplicitValues`). The key is
  in `/unified config`, the admin desk and the client's server settings
  (en_us and pt_br).
- **Admission, not a guarantee.** The budget decides whether a frame
  starts. A tick can exceed it by at most one frame's cost. The
  specification and the installation guide say so.
- **Unit evidence.** `twoPlayersTypicalFramesShareATickUnderTheDefaultBudget`:
  with 600 µs frames, three are admitted in one tick and the fourth is
  `BUSY`. After a live change to 500 µs, the second player's frame is
  `BUSY`. Two further tests prove that admin frames keep their own budget
  and that the request count stays shared.
- **Runtime evidence (Verified, with a caveat).** These are the server's
  `busy responses` after the two-client part, which since SA4.1 also
  include the regression's forced `BUSY` (8 decoys and one frame at
  50 µs):
  - Fabric 26.3, 500 µs: 69 (`run-8yi5uwmb`).
  - Paper, 500 µs: 67–94 over eleven earlier runs.
  - Fabric 26.3, 1500 µs: 36 (`run-9je26448`) and 24 (`run-gefiw_9e`).
  - Fabric 26.4, 1500 µs: 28 (`run-48d23yeg`).
  - Paper, 1500 µs: 25–53 over the 20 Paper runs that reached the
    two-client part.

  The Paper totals overlap at both budgets because the forced part
  varies with the 50 µs fixture, so these runs do not isolate the gain.
  Harness `BUSY` retries of non-forced frames stayed at 0–4 per run, and
  every counted run completed. The unit test above is the clean evidence
  that two players' frames now share a tick.

  This is not a benchmark. The narrow profiling authorization was not
  used again, and no timing campaign ran.

### Root cause of the two initial conservation failures

**Original evidence.** `run-xcraka17` and `run-_5gpvrs4` failed
`concurrent spreads conserved every item`. That assertion combined two
checks, the box equals the original and the client totals are unchanged,
but printed only the totals. Those showed 10 bricks, consistent with an
intact total and a changed box. The test's cleanup then
(before `0bccb35`) was `t = act(t, 20).token(); act(t, 21);`, with
neither answer checked.

**Deterministic regression (`SA3-TCP` and `SA4-PAPER-TCP`, host, real
TCP).** It runs after the concurrent race. Its checks are labelled
`[product]` or `[fixture]`, so a fixture failure is never reported as a
product failure.

1. **Concurrent atomic spreads, checked separately.** The authoritative
   server contents are read before the race and after it, before any
   cleanup: the chest's NBT, box contents included, plus each player's
   inventory through `clear <player> <item> 0`. They are equal in every
   run below.
2. **Variant "first frame `BUSY`": excluded.** A `BUSY` answer carries
   token 0, and the client refuses to build a frame with token 0
   (`BAD_VALUE: shulker action`, validation present since SA2,
   `d5b915d`). The old test would have crashed with that exception, not
   failed the conservation assertion. An earlier version of this
   regression forced exactly that and crashed so (`run-9e1mcnlz`).
3. **Variant "second frame `BUSY`": reproduced.** The first cleanup frame
   is answered `OK`, and the second is forced `BUSY` by real admission:
   decoys spend the minimum Shulker Access budget in the same tick. The
   result is the observed signature:
   - token 0, cell 20 emptied, 5 bricks left in cell 21, so the box
     differs;
   - client totals unchanged, because they count the box;
   - the authoritative server contents unchanged.
4. **Corrected cleanup.** With the same token (a `BUSY` leaves it unused),
   checked, it restores the box exactly, with totals and authoritative
   contents unchanged.

A forced `BUSY` that misses (a decoy lands in another tick) is a counted
fixture miss, redone from a fresh split. There were 0 misses in every
final run.

**Conclusion.** The two failures were a **fixture** defect: the unchecked
test cleanup. They were not a product loss or duplication, and the
corrected cleanup has been in place since `0bccb35`.

**Residual uncertainty.** The original runs never printed the expected
totals, so the match rests on the printed totals, the server's `busy`
counters (21 and 2) and the reproduced signature. It is not a byte
replay of those runs. The products' conservation on those runs was never
measured authoritatively; it is now, on every run.

### Single-click `BUSY` recovery

Reused the gesture contract, without a separate retry engine
([specification](../qol/specifications/shulker-access-v1.md)).

- **Covered.** A panel click (take, put in, swap) or a Shift+click into
  the box view becomes a one-step gesture. On `BUSY` it waits the same
  bounded backoff (50, 100, 200, 400 ms, at most 4 per step and 16
  recoveries) and resends the same operation.
- **When it resends.** Only while the slot, the cursor, the menu and the
  revision are unchanged and no request is pending. Otherwise it stops
  without sending.
- **Never resent.** An unknown outcome, `FAULT`, `STALE`, `DENIED` or
  `INVALID`.
- **Evidence (Verified).** With one recovery induced, a click is sent
  twice, recovered once and moves the stack exactly once. Under constant
  `BUSY`, it sends exactly five times, the exhausted counter goes up by
  one and nothing is applied. Conservation is checked (part 11 of
  `SA3-TCP` and `SA4-PAPER-TCP`).
- **Not covered.** Alt quick access and Alt+Shift+click with the panel
  still report `BUSY` and need another click.

### Focus guard reliability

**Finding.** In the previous graphical session, KWin script output stopped
reaching the user journal. The last guard line was at 19:04:48, after 32
guard instances, while KWin's own messages continued. There were no
journald "Suppressed" entries and no logging change. The root cause is
unknown. The new session (booted 2026-12-20 12:32) delivers script
output. The earlier guard read silence as "no focus changes", so blind
runs could PASS. The two-client TCP cases also recorded no PIDs (stats
were thread-local), so they had no focus verdict.

**Correction (commit `535de0d`, infrastructure only).**

- The guard proves its journal output before any graphical case is
  admitted: a "ready" line, then a unique canary at every check.
- Every case outcome is one of:
  - unavailable monitor before a case: BLOCKED, not started;
  - unavailable monitor after a PASS: BLOCKED;
  - activation: FAIL;
  - no window seen, or no test PID: FAIL.
- Guards are registered per runner. A dead runner's guard is unloaded at
  the next start, and every exit path unloads its own guard, including
  SIGTERM and SIGHUP.
- No KWin, Plasma, input or power setting is changed. Background windows
  and hardware rendering are unchanged.

**Second finding: test windows activated by KWin (Verified).** The first
final Paper series ran while the PO used the desktop (Steam, Brave,
Konsole, the panel). Three runs passed every game assertion but failed
focus isolation: `run-_0a9a1ts`, `run-wp14hu72` and `run-9qdzxwp4`. In
each, a test window was activated right after another window appeared
or closed, which is KWin falling back through its focus chain. The PO's
window took focus back after 1 ms to 0.8 s. The guard reported these
correctly as FAIL.

The cause was in the test window, not in Unified. `_NET_WM_USER_TIME=0`
prevents activation only when the window is mapped. SDL still
advertised `WM_TAKE_FOCUS`, so KWin counted the window as wanting input
(`wantsInput=true`).

**Fix (commit `9884579`, test-only mod, never distributed).** The window
also drops `WM_TAKE_FOCUS` before mapping, and the guard records KWin's
`wantsInput` for each test window. In the verification run
`run-jit772w2`, both test windows had `wantsInput=false` and were never
activated, while the PO's windows were activated 13 times. Verdicts are
unchanged: an activation is still a FAIL.

**Third finding: KWin reuses script ids (Verified).** Fast invocations
1–3 BLOCKED 7, 8 and 7 cases with "focus monitor unavailable", while the
guard's own events kept reaching the journal. Some canaries were never
run, because KWin numbers a loaded script by its script list's current
length, and that list shrinks on every unload. Reproduced on this
desktop: load A (1) and B (2), unload A, load C, and C also gets id 2.
`/Scripting/Script2.run` then runs B, and C never runs.

The runner's placement scripts load and unload around every game
launch, so a canary sometimes collided with one of them. The same flaw
could silently skip a window placement or a graceful close in
`mclaunch.py`. `Scripting.start` runs every loaded script not yet
started, and none twice (also verified); it replaced the id path in
commit `e6519a5`. An earlier attempt, a longer wait (`8ff06cd`), rested
on a wrong explanation and was reverted (`56979e8`). The cases it
blocked were never counted. Fast invocation 5 and every later run had
no unavailable monitor.

If script output is lost for a whole session again, every graphical case
is BLOCKED. Then the PO logs out and back in; nothing is restarted for
them.

**Evidence.**
- `test_at4`: 19 tests (a fake desktop for the proof, `Scripting.start`,
  verdict separation, stale reaping, `wantsInput` evidence).
- Live check: the guard starts in 0.27 s and verifies in 0.02 s, and
  nothing is left loaded or registered.
- Every final case recorded `working before and after the case`.

### Acceptance (final, frozen artifacts)

Source `50c0f62` (clean), with one exception noted in the table.
Hardware rendering, 30 FPS, silent audio, HDMI-A-1, background windows,
governor admission.

| Check | Result | Evidence |
| --- | --- | --- |
| Unit tests | 1,214, 0 failures: protocol 403, client 750, Paper 53, Paper Shulker 4, Fabric server 4 (server common has none) | `./gradlew :libs:protocol:test …` |
| Runner and gate tests | `test_at4` 19, `test_runner` 41, `test_gate` / `test_governor` / `test_kwin_place`: OK. Two governor reservation tests fail while a real test run holds JVMs: they count live test JVMs (a known isolation gap); they pass on an idle desktop | |
| `verifyDist` + `verifyDistNegative` | PASS: 26.3, 62 scenarios; 26.4, 55 scenarios | |
| Workflow triggers, `git diff --check` | PASS | |
| `SA3-TCP` Fabric 26.3 (regression, concurrency, single click, recovery) | PASS | `run-gefiw_9e` |
| `SA4-PAPER-UNQUALIFIED` | PASS | `run-gefiw_9e` |
| `AT3-PAPER-TCP` | PASS | `run-gefiw_9e` |
| `SA32-PAPER` | PASS | `run-gefiw_9e` |
| `SA3-TCP` Fabric 26.4 | PASS (source dirty from three uncommitted doc files only) | `run-48d23yeg` |
| **5 consecutive baseline `SA4-PAPER-TCP`**, from `e6519a5` | **5 PASS**, focus verified in each; regression PASS, 0 forced-`BUSY` misses, 0–1 harness retries | `run-7fwdi7h6`, `run-8139wbau`, `run-mjuz3o6l`, `run-dzbg03b1`, `run-ufl9ajly` |
| **5 consecutive optimized `SA4-PAPER-TCP+optimized`** (one per Fast invocation) | **5 PASS**, focus verified in each; regression PASS | `run-mei4rohk`, `run-g4grovwg`, `run-qjghbamm`, `run-27oiw66j`, `run-nb3kcfa5` |
| Fast `shulker_access`, 26.3 | 12 of 12 PASS, focus verified (invocation 5, the first with `e6519a5`) | `run-nb3kcfa5` |
| Fast `shulker_access`, 26.4 | 10 of 10 PASS, focus verified (the Paper cases do not apply to 26.4) | `run-4xhpisdw` |

*Note (AT4.2, 2026-12-21): the two governor reservation tests no longer
depend on running test JVMs; see
[AT4.2](../architecture/autonomous-acceptance.md#at42-acceptance-observability-and-progress-tracking-2026-12-21).
The results above are unchanged.*

The 20 Paper two-client runs that reached it each checked:
- authoritative conservation after the concurrent atomic spreads, before
  any cleanup;
- the cleanup regression;
- the single-click recovery and exhaustion;
- the hidden-parent counterexamples;
- admission and backpressure.

All 20 passed these in-game checks, the three focus failures included. Stale-observation rejection is covered by
the protocol unit tests and by the races in `SA3-TCP` and
`SA4-PAPER-TCP`. Effective permission diagnostics are covered by
`/unified player` in the backpressure part.

**Attempts not counted, kept on record.**
- `run-7ne8mi4n`: a test-counter bug, the regex skipped nested items.
- `run-9e1mcnlz`: the first-frame variant crashed, as explained above.
- `run-ec870uf2` and `run-3pyf1a4f`: stopped by me while waiting for
  admission (the PO's own game held the RAM), never started.
- First final Paper baseline series, from `50c0f62`:
  - `run-6l9fbogp` and `run-dio3enzl`: PASS;
  - `run-_0a9a1ts`, `run-wp14hu72` and `run-9qdzxwp4`: FAIL (focus
    isolation, every game assertion passed).

  That series was abandoned for the fix above.
- `run-jit772w2`: verification of the fix, PASS, not counted in the
  series.
- Second baseline series, from `9884579`/`e9dd341`:
  - `run-_9pou1yu`, `run-h4sprvbm`, `run-4r2cx282` and `run-oz_dki2i`:
    PASS;
  - `run-d45tdssy`: FAIL `[fixture] regression split: BUSY`. A correct
    `BUSY` in the test's own setup was not retried (fixed in `e0adabe`).
    Every product check before it had passed.
- Fast invocations 1–4 (`run-mei4rohk`, `run-g4grovwg`, `run-qjghbamm`,
  `run-27oiw66j`): 0 FAIL, but 7, 8, 7 and 1 cases BLOCKED by the
  script-id collision. Their `SA4-PAPER-TCP+optimized` cases each
  verified focus and passed, and are counted above. Every other case in
  those invocations is superseded by invocation 5.

All of these are fixture or harness results, not product results.

### Artifacts (final qualification)

| File | SHA-256 |
| --- | --- |
| `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `6859fc92f43d436e2e13e600b1dd535f331683e6425dfacdf92a6ed0e2c8d269` |
| `unified-server-26.3.0-alpha.1-SNAPSHOT.jar` (universal, the one tested) | `964dfd106bf5fda648991a01941c32b25565ff46c34c21e90dbedf0eda4edca3` |
| `unified-server-26.3.0-alpha.1-SNAPSHOT-paper.jar` (fallback, built by the same `collectJars`, not exercised) | `a2d003b57ae42e24993a91dfb70122ff503f4e42a0efb812ef8152240af10ab7` |
| `unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `3eaef8023d74bf169cd69777d759f2cff1497313e9b4f8926e11db3d830c0a0e` |
| `unified-server-26.4.0-alpha.1-SNAPSHOT.jar` | `a6833a01aca95236dd7cfa9e4d840738f10af86ead982644f30b2c67d67ee5a6` |

These are development snapshots: rebuilding gives new hashes, and
`collectJars` is reproducible only from the same commit and toolchain.

## Build 277 qualification (2026-12-22)

**Status: qualified; awaiting PO review.** Commit `66dd815`, on top of
`6925132`. The PO's personal server was not accessed. All dedicated runs used
the PO-authorized `paper-26.3` fixture directory.

**Selection (Verified).** The official build list
(`fill.papermc.io/v3/projects/paper/versions/26.3/builds`, 2026-12-22) gives
build 277 (`STABLE`, 2026-12-12) as the latest for 26.3. File
`paper-26.3-277.jar`, 55 327 850 bytes, SHA-256
`7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425`,
checked against the download.

**What changed since 273 (Static).** Of the patched runtime JAR, 95 entries
differ and one class is new, in 15 top-level classes and the manifest:

- **Configuration.** `io/papermc/paper/configuration/*` and
  `EntityCommand`. The new class migrates the item-frame map interval setting.
- **Maps.** `MapDataCache`, `MapItemSavedData`, `CraftMapRenderer`,
  `CraftMapView`, `ServerEntity`, `Player` (one new field, `mapUpdateTick`, and
  `checkInventoryMaps`) and `ServerPlayer` (`sendMapUpdates` replaces a loop
  that read the inventory each tick). The cursor and the inventory are read
  only, never written.
- **`ItemStack.useOn`** now also captures the drops of a block placement.
  Shulker Access never calls it. No component, copy, count or comparison
  method changed.
- **`PathBlock`**: unrelated.

None of the classes in [step 5](#qualifying-another-paper-build)'s list
differs: the storage, menu, slot and CraftBukkit player classes are byte for
byte those of 273. The dev bundle `26.3.build.277-stable` equals the runtime
(9686 classes, 0 differences). `LinkageAuditTest` passed against it.

**Acceptance.** Plan `tech-prep`; clean commit `66dd815`; one set of frozen
artifacts for every run: universal server
`df4a8c24998aae2b63478ba585f3126ef77fcce805028c0b22fb6e74c8885f36`, client
`b8bd8e0d477a554b79a9dd5e0ae2abaf837b57ccf3e0d4439d181a90db921c18`.

| Case | Build | Result | Run |
| --- | --- | --- | --- |
| `SA4-PAPER-TCP-277`, three in a row | 277 | **PASS** 3/3 | `run-haehxsht`, `run-m1sjr04g`, `run-t5vf7dut` |
| `AT3-PAPER-TCP-277` | 277 | **PASS** | `run-9qap_k8q` |
| `SA32-PAPER-277` | 277 | **PASS** | `run-9qap_k8q` |
| `AT3-PAPER-LUCKPERMS-277` | 277 | **PASS** | `run-3gj_gnle` |
| `SA4-PAPER-UNQUALIFIED` | 276 | **PASS** (refused) | `run-9qap_k8q` |
| `SA4-PAPER-TCP` (regression, same artifacts) | 273 | **PASS** | `run-8j8nh3km` |

How the brief's points map to the two-client scenario, whose content is
unchanged ([acceptance](#acceptance)):

| Requirement | Shown by |
| --- | --- |
| Storage identity | every parent (chest, trapped and double chest, barrel, Ender Chest, inventory, hotbar), equal-copy and alias refusals |
| Observation invalidation | replacement, menu close, hopper, death, reconnect, in-flight changes answered `STALE` |
| Authoritative conservation | component-exact totals after every section and at every comparator event |
| Transaction boundaries, comparator notifications | no partial commit seen by a `BlockPhysicsEvent` listener; a written slot changed in the callback gives `FAULT` without restoration |
| Plugin callbacks | `UnifiedShulkerAccessEvent` cancelled, menu closed, slots changed, proposal tampered with |
| Two-client concurrency | exactly one winner of the race |
| Permission revocation | `unified.shulker_access` revoked in flight; the LuckPerms case also grants and revokes the administration permissions through the real plugin |
| Negotiated interaction capabilities | current, older-peer and schema-1 clients |
| Supported and unsupported builds | attached on 273 and 277, refused on 276 with the reason; `QualificationTest` also covers 272, an unknown build, 26.4 and a fork |

**Fail-closed behaviour is unchanged.** The refusal evidence moved from build
277 to build **276**, which lies between the two qualified builds: it shows
that qualification is a list of exact builds and not a range.

**Recommendation for the PO's later installation: Paper 26.3 build 277**,
with a Unified Server JAR built from `66dd815` or later, first on a disposable
server ([installation](#installation-for-the-po), SA-05 to SA-09).

## Build 278 qualification (2026-12-28)

**Status: qualified; awaiting PO review.** Commit `dde17dc`. The PO's personal
server was not accessed. All dedicated runs used the PO-authorized `paper-26.3`
fixture directory. Build 277 stays the recommended build until the PO decides
otherwise.

**Selection (Verified).** `STABLE`, 2026-12-23, from the official build list; file
hash in [the table below](#paper-builds-for-the-other-targets-2026-12-25).

**What changed since 277 (Static).** 39 entries of the patched runtime JAR differ
and none is new. No storage, menu, slot or CraftBukkit player class of
[step 5](#qualifying-another-paper-build)'s list differs. All of them were read:

- **What a client sees.** A slot or cursor packet that is too large is sent again
  without the item's contents. It works on a copy; the stored item does not change.
- **Hoppers.** `HopperBlockEntity.getInventory` became public, and droppers and
  crafters build the event's inventory view through it.
- **Connections.** Packets are ignored once a disconnection is pending, a cookie
  disconnection no longer blocks, and the login and configuration states are
  checked more strictly.
- **Limits.** Movement and vehicle speed checks, bounded ray casts (unloaded chunks
  count as a miss) and shorter log text.

The development bundle equals the runtime (9686 classes, 0 differences), and
`LinkageAuditTest` passed against it before the build was added to the list.

**Acceptance.** Plan `paper278c`; one commit; the same frozen artifacts for every
run (`run-evckczaw`, an earlier attempt, was BLOCKED before the server file was
downloaded): universal server `86ada680b96ae3ba9e2db39596ea25bdb9354f26ed9e150672011dec59f43b44`,
client `d63b724636b700dd3b4f12a21a55bcb3a8753923b90c5db3321accb427773404`.

| Case | Build | Result | Run |
| --- | --- | --- | --- |
| `SA4-PAPER-TCP-278`, three in a row | 278 | **PASS** 3/3 | `run-mjzf6ymt`, `run-he7qgp2z`, `run-7nicjuqp` |
| `AT3-PAPER-TCP-278` | 278 | **PASS** | `run-e_wdvpp5` |
| `SA32-PAPER-278` | 278 | **PASS** | `run-e_wdvpp5` |
| `AT3-PAPER-LUCKPERMS-278` | 278 | **PASS** | `run-e_wdvpp5` |
| `SA4-PAPER-UNQUALIFIED` | 276 | **PASS** (refused) | `run-e_wdvpp5` |
| `SA4-PAPER-TCP-277` | 277 | **PASS** | `run-avpwtr_t` |
| `SA4-PAPER-TCP` | 273 | **PASS** | `run-h9ii4rsd` |

The scenario is the one of [build 277](#build-277-qualification-2026-12-22), with
the same conservation, race, revocation and refusal checks. Build 276 stays
refused: qualification is a list of exact builds, not a range.

## Paper builds for the other targets (2026-12-25)

**Official builds** (`fill.papermc.io/v3/projects/paper`, 2026-12-25):

| Minecraft | Latest `STABLE` build | SHA-256 | Consequence |
| --- | --- | --- | --- |
| 26.4.1 | none (latest 90, `BETA`) | – | Not a target yet |
| 26.4 | none (`ALPHA` only) | – | Not a target |
| 26.3 | 278 (2026-12-23) | `4f241ca112ac83c862ef6ccb06fa9b6f89a2e65a3ca20d0d3e0ab90815683a80` | [Qualified](#build-278-qualification-2026-12-28) beside 273 and 277 |
| 26.2 | 135 (2026-10-25) | `ef3dbc68b013deafdbbee3bebf1ba351671ebcda94a8f136809b7532d5ba2fe1` | Passes `AT3-PAPER-TCP` with the Paper and universal JARs (2026-12-26); Shulker Access stays refused |
| 26.1.2 | 74 (2026-07-06) | `1d70b1dab9cf4a6de615209a536f3a45a2186240253c428213ce2188ab95e5f7` | Passes `AT3-PAPER-TCP` with the Paper and universal JARs (2026-12-28); Shulker Access stays refused |
| 26.1.1 | none (`ALPHA` only) | – | Not a target |
| 26.1 | no Paper release | – | Not applicable |
| 1.21.11 | 133 (2026-12-12, checked 2026-12-27) | `2b1e11c038d4ea44d7932c3bbd00c41b120f7e5b7824dd008fdc4dd18e5e8db1` | [Ported](#paper-12111-2026-12-27); passes `AT3-PAPER-TCP` (2026-12-28); Shulker Access stays refused |

**Ports to 26.2 and 26.1.2.** The plugin compiles against each official build
without a change, and its 20 classes are identical to those of 26.3. Each target
has its own version and `api-version`:

| Minecraft | Paper JAR SHA-256 | Unit tests, `verifyDist`, 101 broken copies | Real server |
| --- | --- | --- | --- |
| 26.2 | `c093ac5eb68e16cb3b229de92b6212f17138c4a87fa3386990dcbbd4a1a29475` | PASS | `AT3-PAPER-TCP` PASS (`run-vqr9uc66`, 2026-12-26) |
| 26.1.2 | `4544e282ca460c7802cb69a65fd468a3fe3f5fa9e982173de8402d3df7f41e6f` | PASS | `AT3-PAPER-TCP` PASS (2026-12-28) |

The hashes are those of 2026-12-25; the real runs used later builds of the same
port. The universal JAR lists both releases since their real runs, and passes
there too. Shulker Access is refused on both: it is qualified on 26.3 builds
273 and 277 only.

**Build 278** is qualified since 2026-12-28 ([record](#build-278-qualification-2026-12-28)).

## Paper 1.21.11 (2026-12-27)

The basic companion is ported to build 133 and passes `AT3-PAPER-TCP` on a real
server (2026-12-28, `run-9ixx9610`, commit `c744d8b`). Shulker Access is a separate
question and stays refused, because the adapter accepts Minecraft 26.3 only.

| Topic | Result |
| --- | --- |
| API | Before 26.1 Paper publishes no API version per build. The pinned snapshot `1.21.11-R0.1-20261212.192922-92` is byte for byte the API inside build 133 (SHA-256 `c577b181c11a8674310e56c92a91e31c010b7f04c9bd10b91c3be18374401070`) |
| Plugin | The shared sources compile for Java 21. The one difference is a deprecated getter, `Ageable.getAgeLock` |
| Shulker Access adapter | Compiled against the development bundle of the same snapshot, with the engine under Mojang's names. Compiling qualifies nothing |
| Artifact | `unified-server-1.21.11.…-paper.jar`. There is no universal JAR on this target |
