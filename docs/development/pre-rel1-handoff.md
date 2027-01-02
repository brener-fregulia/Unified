# Handoff: continuous pre-REL1 brief of 2026-12-23

State on 2026-12-26. The PO resumed package 9 on the laptop. Starting HEAD of
the brief: `ecb0159`; of the laptop sessions: `357fdde` and `7fec617`.

| # | Package | State | Commit |
| --- | --- | --- | --- |
| 1 | SA5 and release scope | Done | `e05ec2a` |
| 2 | Licensing | Done | `0cb6310` |
| 3 | Light Overlay | Done | `d42bd89` |
| 4 | Container Access | Done | `4f317af` |
| 5 | UPD2 update notification | Done | `bf5b1be`, `3bb3e73` |
| 6 | Configuration import and export | Done | `84bc81c` |
| 7 | R3 build profiles | Done | `14755e6` |
| 8 | Minecraft 26.x on Fabric | Done ([evidence](../qa/mv2-3-modern-client.md)) | `bc15e7f` (26.4.1) and the commit that adds this file (26.2, 26.1.2, 26.1.1, 26.1) |
| 9 | NeoForge, universal client, Forge, 1.21.x | In progress: NeoForge and Forge, client and server, run on every 26.x version; 1.21.11 in progress on a branch | See below |

## Package 9: state

The desktop's work in progress (`origin/wip/package9-neoforge`, `c15240e`) was
merged with package 8. That branch keeps the original history. Nothing here is
a support claim.

| Part | State | Evidence |
| --- | --- | --- |
| NeoForge client 26.3 and universal client JAR | Done in development tests | [Record](../qa/r4-neoforge-client.md) |
| NeoForge client on 26.4.1, 26.4, 26.2, 26.1.2, 26.1.1, 26.1 | Packaged start and focused game scenarios pass; not the full set | [Record](../qa/r4-neoforge-client.md#2-other-minecraft-26x-targets) |
| NeoForge server, universal server with NeoForge | All seven 26.x versions pass the server game tests; a real 26.3 server passes over TCP | [Record](../architecture/unified-server-companion.md#26-sc94-unified-server-neoforge-adapter-2026-12-24) |
| Forge client | All seven 26.x versions pass a packaged start from `dist/forge/` | [Record](../qa/r4-neoforge-client.md#3-forge-client-first-evidence) |
| Shared game scenarios on Forge 26.3 | Every applicable scenario passes on the production JAR | [Record](../qa/r4-neoforge-client.md#game-scenarios-on-forge-263) |
| Forge server | All seven 26.x versions pass the server game tests; a real 26.3 server passes over TCP | [Record](../architecture/unified-server-companion.md#27-unified-server-forge-adapter-2026-12-25) |
| Paper | 26.3 builds 273 and 277 qualified. 26.2 build 135 passes on a real server, without Shulker Access. 26.1.2 (build 74) is ported and waits for a real run. 278 (26.3) is not qualified | [Survey](../qa/sa4.md#paper-builds-for-the-other-targets-2026-12-25) |
| 1.21.x | 1.21.11 in progress on `wip/legacy-1.21.11`; the others not started | [Session](#laptop-session-of-2026-12-26) |

Package 9 commits on `main`: `9d30ccb` (universal client), `789f6d3` (NeoForge
ports), `3323bad` and `0ad93c0` (Forge), `d741633` and `118c6d2`
(NeoForge server), `e3c7cd5` (Forge scenarios).

### Laptop session of 2026-12-24

- The session allowed two Minecraft JVMs. `SA3-TCP` needs three and is
  **deferred** with its criteria unchanged.
- The PO's locked session does not show new windows, so graphical runs used a
  private headless KWin ([record](../qa/r4-neoforge-client.md)).
- `BUSY` failures in server tests were load, not regressions: the per-tick time
  budget uses real time. Repeat them with nothing else running.
- Enhanced Debug passes on Fabric 26.4 after its Mixin change (`ED-DEBUG`).
- Do not build two Minecraft targets, or the default one beside a `-Punified.mc`
  one, in one checkout at the same time. Gradle then deletes the other target's
  classes and still reports success.

### Laptop session of 2026-12-25

- The PO authorized the `neoforge-26.3`, `forge-26.3` and `paper-26.3` fixtures on
  the laptop. The limit stays two Minecraft JVMs: set
  `UNIFIED_TEST_MAX_INSTANCES=2`, because the repository's own ceiling is three.
- The first real Forge server showed a defect that the server game tests cannot:
  Forge announces channels to Forge clients only (`a9eb95b`).
- NeoForge and Forge clients negotiate with real Fabric, NeoForge, Forge and Paper
  277 servers (`tests/packaged/dedicated.py`). The Forge client needed a fix: it
  now announces its channel again during play.
- A LAN guest is never offered the companion, on any loader. This is the approved
  design, not a defect.
- Run `./gradlew --stop` before a game launch: idle daemons hold the memory that
  admission needs. Never edit `tests/packaged/settings.sh` in place while it runs.
- The laptop needs a private headless KWin for graphical runs, as before.

### Laptop session of 2026-12-26

Branch `wip/legacy-1.21.11`, from `67f313d`; **not merged to `main`**. The PO
stopped the session with checks still open. Nothing here is a support claim.

**Minecraft 1.21.11** (name table, adapters and one JAR per loader:
[architecture](../architecture/multi-version-client.md),
[packaging](packaging-guard.md)):

| Part | State |
| --- | --- |
| JARs | Client and server for Fabric, NeoForge and Forge; `verifyDist` and its 68 negative scenarios pass (at `2a387d9`) |
| Packaged start | Passes on Fabric, NeoForge 21.11.48 and Forge 61.2.6 |
| Fabric acceptance | 35 of 43 cases have a PASS, on commits up to `78fad94`; there is no run of the whole set on one commit |
| NeoForge, Forge | No game scenario, server game test or real server run |
| Paper | Not started; build 133 is stable. 1.21.5 and 1.21.9 have ALPHA builds only |

The eight Fabric cases without a PASS (`9f8b639` and `295af71` compile and pass
the unit tests, but no game run has confirmed them):

| Case | Cause | State |
| --- | --- | --- |
| `RV3-REI`, `RV3-JEI-REI` | Product defect: REI creates its plugins before Unified Client starts, and the game stopped at startup | Fixed in `9f8b639` |
| `AT2-TARGET`, `AT2-INVENTORY-SEARCH`, `IS1-SORT` | Fabric's old network synchronizer can lose a wake-up and stops the game after 10 seconds | Switched off in `295af71`. `AT2-TARGET` also failed once with no overlay drawn; that cause is not confirmed |
| `AT2-CHAT` | The test took a system line for a player line | Test changed in `295af71` |
| `CH2-COEXIST` | The other mod's popup face differs by up to 3 of 255; the screenshot is right | Tolerance of 4 in `295af71` |
| `AT3-LAN` | Not started: not enough memory | Run it |

**Paper 26.2 build 135** passes `AT3-PAPER-TCP` on a real server with the Paper JAR
(`0e47250`, `run-vqr9uc66`) and with the universal JAR (`7771abc`,
`run-zso_h_zw`), which now accepts 26.2. **Paper 26.1.2** has not run: its first
attempt found no memory and the second was stopped. Both fixtures exist.

Practical notes:

- `/tmp` is memory on the laptop. A worktree with builds there took 3.5 GB and
  kept Paper from being admitted.
- Idle Gradle daemons do the same, those the runner starts included.
- Never build while a game waits or runs. Use one checkout per run.

### Next steps

1. On 1.21.11 run `RV3-REI RV3-JEI-REI AT2-TARGET AT2-INVENTORY-SEARCH AT2-CHAT
   CH2-COEXIST IS1-SORT AT3-LAN`; then the whole set on one commit.
2. Run `AT3-PAPER-TCP` on 26.1.2 with `--server-artifact fallback`. After a PASS,
   add it to `validatedPaper` in `server/universal` and run the universal JAR.
3. Before merging to `main`: build and verify every 26.x target with this code,
   Forge included, and start Forge on one of them. The Forge adapters, the
   packaging guard and the search integration changed for them too.
4. 1.21.11 on NeoForge and Forge: Mixin audit, server game tests, game scenarios.
   Then Unified Server Paper for 1.21.11.
5. The other 1.21.x versions, 1.21.10 first. The local branch
   `wip/legacy-1.21.10` holds an experiment, not pushed.
6. On the desktop, three JVMs: `SA3-TCP`, then Paper 278 with `SA4-PAPER-TCP`.
7. The recipe viewers (RV4).

## Waiting for the PO

- EULA fixtures for NeoForge and Forge dedicated servers outside 26.3, and for
  1.21.11.
- BL-LIC1 and BL-LIC2 before any publication ([licensing](licensing.md)).
- At release preparation: production signing keys and immutable GitHub releases.
- Q-UPD6 [Open].
- The consolidated manual regression ([backlog](../qa/pending-manual-tests.md)).

Paper 26.4 and 26.4.1 stay blocked without a stable build (checked 2026-12-25:
BETA on 26.4.1, ALPHA on 26.4).

## Legacy work-in-progress checkpoint — 2026-12-26

The 1.21.11 port is preserved on `origin/wip/legacy-1.21.11` (`a1609a8`).
See the [branch handoff at that checkpoint](https://github.com/brener-fregulia/Unified/blob/a1609a8/docs/development/pre-rel1-handoff.md#laptop-session-of-2026-12-26) for the latest evidence and continuation steps.
Packaged client startup passed on Fabric, NeoForge and Forge; Fabric has 35 of
43 cases passing across multiple commits. The remaining cases and modern 26.x
regressions must pass before integration. This is not a release support claim.

## Desktop session of 2026-12-27

The PO ended the session early. **Nothing of 1.21.x is in `main`**: the gates are
open. Every branch is on `origin`.

| Branch | Content | State |
| --- | --- | --- |
| `wip/legacy-1.21.11` | The 1.21.11 reference with `main` merged in | All JARs build and pass `verifyDist` at `051fb63` |
| `wip/paper-1.21.11` | On top of it: Paper 1.21.11 build 133, and the gamerule fix below | Compiled with plain `javac` only. Gradle build, `verifyDist` and a real server are missing |
| `wip/paper-278` | On `051fb63`: Paper 26.3 build 278 as a candidate | Class review and bundle comparison (9686 classes, 0 differences) done. Linkage audit and server runs are missing. Keep it off `main` until they pass |
| `wip/mv-legacy-1.21.10` | On top of `wip/paper-1.21.11`: 1.21.10 pins and a first name table | Never compiled |

**The eight open Fabric 1.21.11 cases** (`run-zpsut7_n`, commit `051fb63`):

| Case | Result | Cause and next step |
| --- | --- | --- |
| `RV3-REI`, `RV3-JEI-REI`, `AT2-INVENTORY-SEARCH`, `CH2-COEXIST`, `IS1-SORT` | PASS | `IS1-SORT` tests the suspended feature's development fixture; it says nothing about the product |
| `AT2-TARGET` | FAIL | The test expects "Age locked", but `AgeLock` always answers no before 26.1. Skip that check on 1.21.x |
| `AT2-CHAT` | FAIL | "disguised chat has no head": probably `TestEra.fromPlayer` from `295af71`, which rejects every line tagged as system. Not confirmed |
| `AT3-LAN` | No result | Stopped with the session while it ran; the report says FAIL, "run interrupted" |

- **Test defect on every target:** five game tests sent `gamerule randomTickSpeed`,
  which the game rejects, so random ticks stayed on. Fixed in `cd90491`
  (`wip/paper-1.21.11`), not run yet. The affected cases need a new run.
- **Fixtures on the desktop:** the PO added `paper-26.2`, `paper-26.1.2`,
  `paper-1.21.11`, `neoforge-26.3` and `forge-26.3`. Both loader servers are
  installed in `tests/packaged/run/`.
- **1.21.10:** 25 imported Minecraft types are missing, mostly moved. Permissions,
  gizmos, button and chat drawing, debug entries and game rules need adapters.
- The laptop's `wip/legacy-1.21.10` is still only there:
  `git push origin wip/legacy-1.21.10`.
- To stop a validation plan, end `validation_plan.py` before the runner;
  otherwise it starts the case again.

**Next:** fix the two tests; build `wip/paper-1.21.11` and merge it into
`wip/legacy-1.21.11`; run the full Fabric set on that commit; run
`AT3-PAPER-TCP` on 26.1.2 and 1.21.11; then the seven 26.x builds and the
packaged Forge start before merging to `main`. `SA3-TCP` and Paper 278 need
three JVMs, so not while the PO plays.

## Desktop session of 2026-12-28

The 1.21.11 reference is merged into `main`. It is a tested development target,
not a support claim. The gates that allowed the merge:

| Gate | Result |
| --- | --- |
| All seven 26.x targets: build, unit tests, `verifyDist` and its negative scenarios | PASS |
| Name table on 26.x | Never applied; only its own test runs |
| 26.3 server game tests on Fabric, NeoForge and Forge | 52 of 52 on each |
| 26.3 `AT1-SETTINGS`, `AT2-CHAT`, `AT2-TARGET`, `MV2-CONFIG`, `SA2-FABRIC`, `AT3-LAN` | 6 of 6 PASS |
| Packaged Forge client start | PASS on 26.1.2 |
| 26.3 `assemblePreview` | PASS |

**Minecraft 1.21.11:**

| Part | Result |
| --- | --- |
| Server game tests on Fabric, NeoForge and Forge | 52 of 52 on each |
| Integrated server and LAN cases on Fabric (`run-9ixx9610`, `c744d8b`) | PASS |
| Unified Server Paper, build 133, real server (`AT3-PAPER-TCP`, same run) | PASS. Shulker Access stays refused |
| Dedicated Fabric server cases | BLOCKED: the `fabric-1.21.11` fixture does not exist |
| Client suite on Fabric (`c744d8b`) | 39 of 39 PASS (`run-6fm5uyqc`) |

`AT2-TARGET` and `AT2-CHAT` were test defects: the age lock check does not apply
before 26.1, and the chat test read the wrong line. The product was right.

**Paper 26.1.2 build 74** passes `AT3-PAPER-TCP` with the Paper JAR and with the
universal JAR (`run-4ie3r787`). Shulker Access stays refused.

Practical notes:

- A locked desktop session shows no new window, so the runner now reports such
  graphical cases as BLOCKED. A private headless KWin runs them instead
  (`--window-output Virtual-0`).
- A case with three JVMs waits for about nine free cores. Ordinary cases beside it
  can keep it waiting for as long as they run.

**Paper 26.3 build 278** is qualified for Shulker Access beside 273 and 277, and
`SA3-TCP`, deferred since 2026-12-24, passes ([record](../qa/sa4.md#build-278-qualification-2026-12-28);
`SA3-TCP` is `run-usamj378`).

**Minecraft 1.21.10 and 1.21.9** ([what they needed](../architecture/multi-version-client.md#12110-and-1219-2026-12-28)):

| Part | 1.21.10 | 1.21.9 |
| --- | --- | --- |
| JARs, `verifyDist` and negative scenarios | Fabric, NeoForge, Forge, Paper (75) | Fabric, NeoForge (54) |
| Server game tests | 52 of 52 on Fabric, NeoForge and Forge | 52 of 52 on Fabric and NeoForge |
| Packaged client start | PASS on NeoForge and Forge | PASS on NeoForge |
| Client suite on Fabric | 36 of 36 applicable cases PASS, plus the three integrated-server cases and `AT3-LAN` | 36 of 36 applicable cases PASS (`run-1nqj8iap`, `run-46em3kle`), plus the three integrated-server cases and `AT3-LAN` |

The first packaged start found a defect that no build could show: the loaders' own
Mixin on `Screen` had no target before 1.21.11 (`38596f5`). Run
`:client:neoforge:check` for every target; it checks those Mixins too.

The 1.21.10 suite is `run-tfhqx2y1` with these reruns: `AT2-TOOLTIP`
(`run-_vsjj0yy`), `RV3-REI` (`run-my9hua48`), `AT2-CONFIG` and the
integrated-server cases (`run-kbupd4n6`), `ED-DEBUG` (`run-c13wroex`), and `CH2-CONTROL`, `CH2-COEXIST` and
`SA33-IPN` (`run-fuerqzf2`). The scenarios needed four corrections, all in test code:
Lunge, the nautilus and today's game rule names do not exist before 1.21.11, and on
1.21.x NeoForge and Forge report one half of a click on an entity. `RV3-JEI`,
`RV3-JEI-REI` and `RV3-JEI-REPLACED` do not apply: there is no JEI adapter there.

To unblock the dedicated Fabric cases on 1.21.11, the PO reads the
[Minecraft EULA](https://www.minecraft.net/en-us/eula) and, if they agree, runs:

```sh
mkdir -p ~/.local/share/unified/acceptance/eula/fabric-1.21.11
printf 'eula=true\n' > ~/.local/share/unified/acceptance/eula/fabric-1.21.11/eula.txt
```

The same step works for the other missing fixtures. The runner names each one it
needs: `python3 tests/acceptance/runner.py --minecraft <version> --suite at3`.

**NeoForge and Forge clients on 1.21.11:** NeoForge passes 28 of 28 client
scenarios. Forge passes 22 of 22 applicable ones; Inventory Tabs needed the fix
for FORGE-003, a Shulker Access click refused although nothing was wrong, with no item lost
([record](../qa/r4-neoforge-client.md#5-minecraft-12111-2026-12-28-desktop)).

**GitHub.** The `client` workflow failed on `main` from `8d19669` to `fdaade1`:
the preview check looked for the 1.21.11 client under the wrong name. `fdb1855`
fixes it, and the job now also builds 1.21.9 and 1.21.10 and checks the NeoForge
Mixins. Before a merge, run `assemblePreview` too:

```sh
./gradlew --no-configuration-cache -Punified.mc=<version> :client:common:check \
  :client:fabric:check :client:neoforge:check :server:common:build :mods:server:build \
  collectJars verifyDist verifyDistNegative assemblePreview
```

**Answered by the PO on 2026-12-28:** Enhanced Debug and Chat Heads stay before
1.21.9, with their own drawing; MixinExtras may be bundled for Forge where Forge
lacks it; JSpecify stays compile-only.

## Legacy targets, 2026-12-28 (afternoon)

Development targets, not support claims. "Start" is the packaged JAR's own start;
"scenarios" are client scenarios.

| Minecraft | In `main` | Server game tests (Fabric, NeoForge, Forge) | Start | Scenarios |
| --- | --- | --- | --- | --- |
| 1.21.8 | Yes | 53 of 53 on each | PASS on NeoForge and Forge | Fabric: every applicable case, five BLOCKED (no JEI or REI pinned). Forge: 20. NeoForge: 13 |
| 1.21.7 | Yes | 53 of 53 on each | PASS on both | Forge: Food HUD, Chat Heads, Enhanced Debug, Enhanced Statistics. NeoForge: Chat Heads |
| 1.21.6 | Yes | 53 of 53 on Fabric and NeoForge; Forge: no result, the last run started a plain server and no test | PASS on both | Forge: Food HUD, Chat Heads, Enhanced Debug, Enhanced Statistics, Inventory Tabs, Target Info. NeoForge: Chat Heads |
| 1.21.5 | Yes | 53 of 53 on each | PASS on both | Fabric: `AT1-SETTINGS`, `AT2-CHAT` PASS, **`AT2-TABS` FAIL**. NeoForge: 9 PASS. Forge: 9 PASS, Target Info not (see below) |
| 1.21.4 | Yes | 52 of 52 on each (the 53rd elsewhere is Minecraft's own) | PASS on both | None yet. Fabric's test module 4.1 does not load on NeoForge: its `onRunServer` Mixin names an intermediary method |
| 1.21.3 | No (`wip/legacy-1.21.3`) | Fabric: 49 of 52 | Not run | Not run |
| 1.21.2, 1.21.1, 1.21 | Not started | | | |

- **1.21.9 on Forge** builds with MixinExtras inside and passes the packaging
  checks. Its first packaged start failed: a Mixin named the block outline method by a signature that Forge changes. Fixed; start, server game tests (53 of 53) and Light Overlay PASS.
- **Fixed 2026-12-29 (was open): Fabric 1.21.5, `AT2-TABS`** (two runs of two): "right-drag placed one in cell 1: 0
  minecraft:air". The same scenario passes on NeoForge and Forge 1.21.5, so look at
  Fabric's drag path (`ScreenDragMixin`, `ScreenInput`) and at the test's mouse first.
  The cause is not known, so Shulker Access and Inventory Tabs are not accepted on
  this target until it passes.
- Forge 1.21.5 Target Info stopped after 42 screenshots while the server was 42 ticks
  behind: the crosshair met the block, the new horse was not there yet. Repeat it on
  a quiet machine. It passes on NeoForge.
- MixinExtras beside another mod's copy: tested on 2026-12-29 (below).
- **NeoForge JARs of 1.21.x before `c870677b` were broken** where the client or
  server first used the companion. Starts recorded before that commit for
  1.21.9 to 1.21.11 passed without showing it; with the corrected JARs the three start again, and 1.21.8 to 1.21.4 as noted above.
- Two NeoForge results recorded earlier as scenarios for 1.21.6 and 1.21.7 only
  started the game. The scenarios are the Gradle runs named below.
- Paper: 1.21.8 build 60, 1.21.7 build 32 and 1.21.6 build 48 compile and pass
  their tests; none ran on a real server. 1.21.4 build 232 (STABLE) is not wired
  yet; 1.21.5 and 1.21.9 have ALPHA builds only.

**Dedicated servers.** No fixture exists for a 1.21.x Fabric, NeoForge or Forge
server, nor for Paper before 1.21.11: those cases are BLOCKED. After reading the
[Minecraft EULA](https://www.minecraft.net/en-us/eula), and only if they agree, the
PO creates a fixture like this, and then runs its cases:

```sh
id=fabric-1.21.11   # also: neoforge-1.21.11 forge-1.21.11 and the same three for 1.21.10, 1.21.9
mkdir -p ~/.local/share/unified/acceptance/eula/$id
printf 'eula=true\n' > ~/.local/share/unified/acceptance/eula/$id/eula.txt
python3 tests/acceptance/runner.py --minecraft 1.21.11 --suite at3 --online
```

**Next:** see the [session of 2026-12-29](#desktop-session-of-2026-12-29), which closed the points listed here.

**Earlier next actions** (morning of 2026-12-28):

1. FORGE-003 is fixed. Shulker Access on Forge still needs a real server.
2. The PO creates the `fabric-1.21.11` fixture; then
   `python3 tests/acceptance/runner.py --minecraft 1.21.11 --suite at3 --online`.
3. NeoForge scenarios on 1.21.10 and 1.21.9:
   `./gradlew --no-configuration-cache -Punified.mc=1.21.10 :tests:neoforge-gametest:runGameTestMain`,
   one scenario at a time. The Forge launcher accepts 26.3 and 1.21.11 only.
4. Recipe viewers on NeoForge and Forge.
5. 1.21.8, after question 1.

## Desktop session of 2026-12-29

Every Minecraft version from 1.21 to 1.21.11 now builds. These are development targets, not support claims. "Server" is
the server game tests on Fabric, NeoForge and Forge. "Start" is the packaged JAR's own start on NeoForge and Forge.
"Gate" is unit tests, `verifyDist` with its negative scenarios, and the runner's own tests.

| Minecraft | Branch | Gate | Server | Start | Fabric scenarios of this session |
| --- | --- | --- | --- | --- | --- |
| 1.21.8 | `main` | PASS | [earlier](#legacy-targets-2026-12-28-afternoon) | earlier | `RV3-REI`, `RV3-NONE` PASS |
| 1.21.7 | `main` | earlier | earlier | earlier | Focused set PASS; `RV3-NONE`, `RV3-REI` PASS |
| 1.21.6 | `main` | earlier | Forge 53 of 53, the first result there; the others earlier | earlier | Focused set PASS; `RV3-REI` PASS |
| 1.21.5 | `main` | PASS | earlier | earlier | `AT2-TABS`, `AT2-TARGET`, `AT2-INVENTORY-SEARCH`, `AT2-UNIFIED-SEARCH`, `AT2-TOOLTIP`, `ED-DEBUG`, `RV3-REI` PASS |
| 1.21.4 | `main` | PASS, Paper included | earlier | earlier | Focused set PASS; `RV3-REI` PASS |
| 1.21.3 | `main` | PASS | 52 of 52 on the three | PASS on both | Focused set PASS; `RV3-REI` PASS |
| 1.21.2 | `main` | PASS | 52 of 52 on Fabric and NeoForge; no Forge release | PASS on NeoForge | Focused set PASS; `RV3-REI` PASS |
| 1.21.1 | `main` | PASS | 52 of 52 on the three | PASS on both | Focused set PASS; `RV3-NONE`, `RV3-JEI`, `RV3-REI`, `RV3-JEI-REI`, `RV3-JEI-REPLACED` PASS |
| 1.21 | `main` | PASS | 52 of 52 on the three | PASS on both | Focused set PASS; `RV3-NONE`, `RV3-REI` PASS |

The focused set is `AT1-SETTINGS AT2-TABS AT2-TARGET AT2-INVENTORY-SEARCH AT2-UNIFIED-SEARCH AT2-CHAT AT2-TOOLTIP
ED-DEBUG`. The record of the other targets is [above](#legacy-targets-2026-12-28-afternoon).

**Product defects found and fixed**

| Defect | Versions |
| --- | --- |
| Shulker Access and Inventory Tabs did not see a mouse drag on Fabric (`AT2-TABS`, open since 2026-12-28) | 1.21.6 and older on Fabric |
| The game did not start: a Mixin asked for a local variable that Fabric's older game JARs do not name | 1.21.4 on Fabric |
| Target Info showed 2 % too much speed and up to 9 % too much jump height for a horse | 1.21.4 and older |
| A click in a Unified list with rows of different heights chose another row | 1.21.3 and older |
| The next Shulker Access action was refused as stale after an item went to the cursor. Nothing was lost; the check is as strict as before | 1.21.1 and 1.21 |

**Limits set by others**

- 1.21.2: no Forge and no Paper release; NeoForge has beta releases only. Entity Culling and FerriteCore have no
  release for it, so the Fast profile runs without them there.
- Paper: 1.21.4 (build 232) builds and passes the packaging guard. That morning there was no JAR for 1.21.3 and older
  (there is since the afternoon): the public
  API gives the end of a trial spawner's cooldown only since 1.21.4. A JAR without that provider is possible, but
  which providers a target may lack is the PO's decision. The builds to use are STABLE 83 (1.21.3), 133 (1.21.1) and 130 (1.21).
  Shulker Access stays off on every build that is not on the allowlist (26.3 builds 273, 277 and 278).
- Recipe viewers on Fabric: REI has a release for every version. JEI has one for 1.21.11, 1.21.10, 1.21.1 and 1.21
  only; EMI for 1.21.1 and 1.21 only.
- No 1.21.x server fixture exists, so every dedicated-server case is BLOCKED until the PO creates one
  ([how](#legacy-targets-2026-12-28-afternoon)).

**NeoForge and Forge client scenarios of this session**

The driver works on every version since this session (before, not on 1.21.4 and earlier).

| Minecraft | NeoForge | Forge |
| --- | --- | --- |
| 1.21.10 | Inventory Tabs, Settings, Unified Search, Inventory Search, Light Overlay, Container Access, Food HUD, Chat Heads, Enhanced Debug, Target Info PASS | Chat Heads, Inventory Tabs, Enhanced Debug PASS |
| 1.21.4 | Chat Heads, Inventory Tabs, Target Info, Settings PASS | Chat Heads, Inventory Tabs, Target Info PASS |
| 1.21.3 | Chat Heads, Inventory Tabs, Target Info PASS | Chat Heads, Inventory Tabs PASS |
| 1.21.2 | Chat Heads, Inventory Tabs PASS (NeoForge beta) | No Forge release |
| 1.21.1 | Chat Heads, Inventory Tabs, Target Info PASS | Chat Heads, Inventory Tabs, Target Info PASS |
| 1.21 | Chat Heads, Inventory Tabs, Target Info, Settings PASS | Chat Heads, Inventory Tabs, Target Info PASS |

Target Info takes longer than nine minutes when the machine is busy; do not set a shorter limit than the default.
The Settings scenario failed on packaged Forge that morning (`Unknown feature: dev_live_toggle`): it needed the sample
features of a development run. The scenario now checks the real features there and passes
([afternoon](#desktop-session-of-2026-12-29-afternoon-qualification)).

**Defect found and fixed: Forge with both products**

Forge did not start with Unified Client and Unified Server in the same `mods` folder, on any version: both JARs held
the shared libraries unpacked, and Forge refuses two mods with the same packages. The libraries are nested now, as on
Fabric and NeoForge. Checks: `MC=<version> bash tests/packaged/settings.sh start forge|neoforge with-server` PASS on
Forge 26.3, 1.21.7 and 1.21 and on NeoForge 26.3 and 1.21.7; the unchanged Forge server game tests PASS on 26.3 (53),
1.21.7 (53) and 1.21 (52); two new negative packaging cases (F15, F16).
Real servers, 26.3, one Fabric client over loopback TCP, with the new JARs: `AT3-FORGE-TCP`,
`AT3-NEOFORGE-TCP`, `SA34-VANILLA`, `SA3-TCP` and `SA4-PAPER-TCP-278` PASS (the last two with two players). With the JARs
before it: `AT3-FABRIC-TCP`, `SA4-PAPER-UNQUALIFIED` and the integrated `SA3-STORAGE` PASS.

**Also checked**

- 26.3: gate and 53 server game tests PASS. 26.4: gate PASS. 1.21.11 and 1.21.10: gate PASS.
- MixinExtras: Forge 1.21.1 started with Unified (which nests 0.5.5) beside a mod that nests 0.4.1. Forge took 0.5.5
  and the runtime test passed: `MC=1.21.1 bash tests/packaged/settings.sh start forge with-mixinextras`.
- Licences: every built client, server, Paper and Forge JAR, and every JAR nested in them, carries the texts that
  [licensing](licensing.md) lists. BL-LIC1 and BL-LIC2 stay open.
- JEI on 1.21.1 has the search API that Unified Search uses, so its plugin is built there. It is not on 1.21: the
  MezzConfig that JEI requires accepts 1.21.1 only.

**Hosted CI.** `9725885f` failed the 26.3 jobs `build` and `forge`: a test task could not be stored in Gradle's
configuration cache, which every local gate turns off. Fixed in `44048d4c`, whose `client` workflow passed on every
version. After changing a Gradle script, run the 26.3 commands of `client.yml` locally with the cache on.

**Continue here**, in order:

1. The NeoForge and Forge client scenarios missing in the table above, and 1.21.5 to 1.21.9 (Fabric has the focused set):
   `./gradlew --no-configuration-cache -Punified.mc=<version> :tests:neoforge-gametest:runGameTestTargetinfo`;
   Forge: `MC=<version> bash tests/packaged/settings.sh start forge game-targetinfo`.
2. Fixtures (PO), then the dedicated TCP cases of every 1.21.x target.
3. The questions of the [completion audit](development-completion-audit-2026-12-29.md#4-decisions-of-the-po-approved-2026-12-29).

## Desktop session of 2026-12-29, afternoon: qualification

Starting HEAD `2518c764`, with the REL1 feature freeze in effect. Every verdict of this session, with its commit and
artifact, is in the [qualification ledger](qualification-ledger.md); this section says only what the ledger cannot.

**Approved by the PO at the start** ([audit](development-completion-audit-2026-12-29.md#4-decisions-of-the-po-approved-2026-12-29)): the
freeze, EMI on 1.21 and 1.21.1, a reduced Paper companion for 1.21.3 and older, and NeoForge 1.21.2 as a beta target.

**Built**

- EMI on 1.21 and 1.21.1 on Fabric and NeoForge; JEI and REI on NeoForge; JEI on Forge 1.21.1
  ([specification §18](../qol/specifications/unified-search-v1.md#18-emi-and-the-other-loaders-rv4-2026-12-29)).
- Paper 1.21.3, 1.21.1 and 1.21. They do not offer the trial spawner's cooldown, whose end that API does not tell, and
  say so at start; 1.21 also reports no total brewing time. No real server has run them: the fixtures are missing.

**Product defects found and fixed:** on NeoForge 1.21 to 1.21.4, Unified Search and Inventory Search kept the names and
aliases of the former language after a change of language or resource packs. NeoForge collects reload listeners there
before Unified starts, so Unified's was added too late (fixed in `21e1339d`; NeoForge from 1.21.5, Forge and Fabric were not
affected). On Minecraft 1.21 to 1.21.5, on every loader, Sound Control did not list a muted sound under Recent
(`b53cfe21`), and muting a playing loop, music or record ended it, so unmuting could not bring it back (`087f7a15`):
those versions check the volume before they tell the listeners, and stop a sound at zero volume. On Minecraft 1.21 and
1.21.1, on every loader, the wheel over a bundle took one item out of it, put that in another slot and left the bundle on
the cursor; nothing was lost. Unified leaves bundles alone there now. `a0857f8c` had changed the test and the
specification to call that behaviour right; that was a mistake and is reverted.

The message of `d85bdcd0` claims a leak and a possible
crash with REI on NeoForge. That was a misreading of REI: it creates two plugin objects while mods load and none later,
and the second one was idle. That commit also hid Unified from REI on NeoForge until the next change; no build of it was
given to anyone.

**Test and tool defects found and fixed**

- A game started by `mclaunch.py` or by Gradle counted its memory twice in the resource governor until it ended.
- The runner did not start on Windows: `os.getuid` in the governor, and paths with backslashes in the validation plan.
- A NeoForge game whose test failed stayed open until the time limit.
- `verifyDist` did not run on Windows: it used a pattern with `*` as a path.
- The packaged Settings scenario needed features that only a development run has.
- Automated clients asked SDL for `x11` on Windows too, so none started there.
- The statistics scenario needed distances that games before 1.21.11 do not have.
- A recipe viewer run on NeoForge started with REI's settings of the run before it.
- The recipe viewer scenario read REI's list before REI had finished its search on a busy computer.
- The scenarios on an installed Forge or NeoForge 1.21.x game ran with the test module's network synchronizer, which can
  stop such a game after ten seconds; the Gradle runs already switched it off.
- Shulker Preview and Container Access gave Minecraft 1.21 to 1.21.4 item names and a command sign in the newer format.
- A failed game on NeoForge 1.21.9 to 1.21.11 opened an error window on the desktop and waited for a click.
- Fast IP Ping's lookup counter was missing when nothing had built it, and on NeoForge the JDK did not always take it:
  the first thread that looks a name up decides, with its class loader. A Java agent brings it in now, before the game.
- REI cannot start in the development game of NeoForge 1.21.11. NeoForge scenarios now run on an installed game too
  (all targets but 1.21): `MC=<version> bash tests/packaged/settings.sh start neoforge game-<scenario>`, after
  `install neoforge` and `./gradlew -Punified.mc=<version> collectJars :tests:neoforge-gametest:jar`.
- `verifyDist` compares a JAR with the build folder, not with the sources: an old build folder can hide a removed class.
  Release builds need a new checkout ([release metadata](release-metadata.md)).

**MixinExtras on Forge:** beside a mod that nests 0.4.1, Unified also starts on 1.21, 1.21.3 to 1.21.9 (packaged runtime
test `with-mixinextras`, `46169683` and `b9b64eb8`), as on 1.21.1 before: every Forge target on which Unified brings its own.

**Unexplained:** Mouse Tweaks on NeoForge 1.21.5 (development launch) ended once with exit code 1 in the middle of a
step, without an exception, a crash report or a kernel message; the same scenario passed when repeated. No cause was found.

**Limits set by others**

- GitHub's hosted Windows machines offer no OpenGL context that Minecraft accepts: there the client builds, `verifyDist`
  passes and the game starts up to its window, and the graphical cases are BLOCKED. They need a Windows machine with a GPU.
- REI 26.3.825 makes NeoForge 26.3 show a warning screen at every start (`@OnlyIn`).
- REI 26.2.820, 26.3.825 and 26.4.827 end the game on NeoForge when a submenu of REI's filter button opens; that is where
  a player chooses Unified's search (Q-REI in the [audit](development-completion-audit-2026-12-29.md)).
- EMI 1.1.24 can fail its own search (`EmiTagKey`, two threads on one cache); typing again works.
- Architectury 14.0.4 on Fabric 1.21.2 and 1.21.3 announces a key release as a key press: REI's Ctrl+O undoes itself.
- FORGE-003 is closed as a client matter ([record](../qa/r4-neoforge-client.md)).

**State at the end (17:15).** All client scenarios have passed on Forge 1.21.1 and 1.21.4 to 1.21.10 (21 each) and on
NeoForge 1.21.1 and 1.21.5 to 1.21.9 (22 each). These are latest results from several commits, not one run of one
candidate: the release still needs the whole matrix on a frozen commit. The Inventory Tabs scenario includes Shulker
Access in single player; between a Forge or NeoForge client and a dedicated server it is not tested, and its restrictions
stay. JEI and REI passed on Fabric 26.1.2, 26.2, 26.3 and 26.4.1. Two runs were stopped at the deadline without a verdict:
Target Info on NeoForge 1.21.4 and Shulker Preview on Forge 1.21; the first start on NeoForge 1.21.10 was still being built.

**Remaining commands**, one checkout per version, with `UNIFIED_JDK_21` set for 1.21.x and
`UNIFIED_TEST_OUTPUT=HDMI-A-1`. The scenarios are `targetinfo inventorytabs mousetweaks inventorysearch unifiedsearch
soundcontrol chatheads shulkerpreview lightoverlay containeraccess enhanceddebug keyboardmap foodhud effecthud armorhud
itemtooltip zoom enhancedstats fastquit fastipping settings`, and on NeoForge `settingsrestart` straight after `settings`.

NeoForge: all of them on 1.21.2, 1.21.3, 1.21.4, 1.21.10, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3 and 26.4; on 26.4.1
`chatheads shulkerpreview enhanceddebug keyboardmap foodhud effecthud armorhud itemtooltip zoom enhancedstats`.

```
export MC=<version>
./gradlew --no-daemon --no-configuration-cache -Punified.mc=$MC collectJars :tests:neoforge-gametest:jar :client:fabric:dnsprobeJar
bash tests/packaged/settings.sh install neoforge
bash tests/packaged/settings.sh start neoforge game-<scenario>
```

NeoForge 1.21 runs from the development launch only: all scenarios, with
`./gradlew --no-configuration-cache -Punified.mc=1.21 -Punified.test.windowOutput=HDMI-A-1 :tests:neoforge-gametest:runGameTest<Scenario>`
(first letter in upper case, `runGameTestTargetinfo`).

Forge: on 1.21 `shulkerpreview` and those after it in the list except `chatheads` and `enhanceddebug`; on 1.21.3 all but
`inventorytabs chatheads settings`; on 1.21.11 and 26.3 all but `inventorytabs`; on 26.1, 26.1.1, 26.1.2, 26.2, 26.4 and
26.4.1 all.

```
export MC=<version>
./gradlew --no-daemon --no-configuration-cache -Punified.mc=$MC collectJars :tests:neoforge-gametest:contents :client:fabric:dnsprobeJar :tests:background-window-glfw:jar
./gradlew --no-daemon --no-configuration-cache -p client/forge -Pmc=$MC jar runtimeTestJar gameTestJar
bash tests/packaged/settings.sh install forge
bash tests/packaged/settings.sh start forge game-<scenario>
```

Fabric recipe viewers on 26.1, 26.1.1 and 26.4:
`python3 tests/acceptance/runner.py --minecraft <version> RV3-JEI RV3-REI`.

Dedicated servers: the PO creates the missing fixtures first ([commands](../../tests/acceptance/README.md)).

Nothing of this session is left unpushed or running. Its evidence folders are in the checkouts under
`~/.cache/unified/worktrees/` on the desktop; `x` (rebuild comparison) and `y` (checks of single corrections) were added
today and may be removed once their evidence is no longer wanted.

## Desktop session of 2026-12-30: qualification, continued

Starting HEAD `c84c39fb`. The [ledger](qualification-ledger.md) has every verdict; this section says what it cannot. A
power cut at about 14:40 ended two runs; the runs were repeated, and nothing committed was lost.

**Product defects found and fixed**

- The Unified Server settings reported an error when a busy server refused a change. The client now asks once more, as
  specified (`6996ce77`; it passed on a real 1.21.11 server).
- Unified Server Paper before 1.21.4 named the trial spawner timer in its start-up line although it does not offer it
  there (`5d6df2ab`; seen corrected on a real 1.21.1 server).
- Q-REI: choosing Unified's search in REI's menu ended the game on NeoForge 26.2, 26.3, 26.4 and 26.4.1. Unified offers
  nothing there now (`e3d5e3a3`; the scenario passes on all four).

**Product defect found, open:** Shulker Access refuses every storage on installed Fabric games of 1.21 to 1.21.11 (BL-SA1 in
the [backlog](technical-backlog.md#a15-shulker-access-on-installed-fabric-games-before-261)). Nothing is moved or lost. It was
not fixed in the last half hour: the change touches the transaction code and needs its own qualification.

**Test defects found and fixed**

- Locks on containers were written in the format of 1.21.2. On 1.21.1 the game ignored it, so an unlocked Shulker Box
  showed its contents, which looked like a leak. With a real lock nothing is shown (`b62a5168`).
- The Paper scenario required the trial spawner timer everywhere (`5d6df2ab`), and expected older games to drop a mob's name
  with its data (`2f0da4ee`).
- `AT3-FABRIC-MULTIPLAYER` did not build the DNS probe it starts with (`fbe13f7c`). On 1.21 and 1.21.1 it is BLOCKED: Fabric's
  module starts no server inside the game there (BL-MP1 in the [backlog](technical-backlog.md)).
- The scenarios read console replies of older servers wrongly (`d736c84b`, `0903c3eb`), and the vanilla client case used a
  class of Unified (`0aee6397`).

**Hosted CI.** The Linux Settings case passes again (run 52801748939). The Windows graphical cases stay BLOCKED there: no
OpenGL.

**How to run it.** A client and one server case at a time use the desktop best. Two clients leave the server cases waiting
for processor time. `SA3-TCP` needs about 9.5 free cores, so nothing else may run beside it. With the desktop locked, use the
private KWin session ([guide](../../tests/acceptance/README.md)).

**State at the end (16:15).** Results are the latest pass of each scenario, from several commits, not one candidate.

- Client scenarios on NeoForge and Forge: 20 of 37 suites complete, 439 of 796 scenarios. NeoForge 10 of 19 targets (1.21.1,
  1.21.4 to 1.21.11, 26.4.1), Forge 10 of 18 (1.21, 1.21.1, 1.21.3 to 1.21.10). Forge 1.21.11 has 8 of 21, Forge 26.3 has 1.
- Dedicated servers and network, 15 cases on each target below: 13 pass on 26.2, 12 on 1.21.4, 1.21.8, 1.21.10 and 1.21.11, and 11 on
  1.21.1. What is left there is `SA3-TCP` before 26.1, NeoForge and Forge (fixtures of the PO), and on 1.21.1 the case of BL-MP1.
- `SA3-TCP` passes on 26.1.2, 26.2, 26.3 and 26.4.1. It fails on 1.21.10 and 1.21.11 (BL-SA1).
- Recipe viewers: REI on Fabric 26.1, 26.1.1 and 26.4 and JEI on 26.4 have not run. (Corrected 2026-12-31: JEI is not applicable
  on 26.1 and 26.1.1.)

**Next, in this order**

1. BL-SA1, with its own approval if the PO wants one, then `SA3-TCP` on every Fabric target.
2. Servers, from a checkout of `main` (all cases of a target; a missing fixture answers BLOCKED):

```
. ~/.cache/unified/headless-kwin/env   # only with the desktop locked; then --window-output Virtual-0
python3 tests/acceptance/runner.py --minecraft <version> --online --window-output HDMI-A-1 \
  AT3-FABRIC-TCP AT3-FABRIC-MULTIPLAYER AT3-FABRIC-NO-COMPANION AT3-FABRIC-VANILLA CA-TCP SA34-VANILLA \
  TI-PLAYERLIST-TCP AT3-INTEGRATED-COMPANION AT3-INTEGRATED-HOST AT3-INTEGRATED-VANILLA AT3-LAN \
  AT3-NEOFORGE-TCP AT3-FORGE-TCP AT3-PAPER-TCP
```

   Left: 26.4.1, 1.21.7, 1.21.6, 1.21.3, 1.21, 26.1.2, 1.21.9, 1.21.5, 1.21.2, 26.4, 26.1.1, 26.1. Leave out `AT3-FORGE-TCP` on 1.21.2,
   and `AT3-PAPER-TCP` on 1.21.2, 1.21.5, 1.21.9, 26.1, 26.1.1, 26.4 and 26.4.1.
3. Clients, with the commands of the section above. Forge 1.21.11: `targetinfo mousetweaks inventorysearch unifiedsearch
   soundcontrol chatheads shulkerpreview lightoverlay containeraccess enhanceddebug keyboardmap foodhud settings`. Forge 26.3:
   all but `inventorytabs`. Forge 26.1, 26.1.1, 26.1.2, 26.2, 26.4 and 26.4.1: all. NeoForge 1.21.2, 1.21.3, 26.1, 26.1.1, 26.1.2, 26.2,
   26.3 and 26.4: all; 1.21 from the development launch.
4. `python3 tests/acceptance/runner.py --minecraft <version> RV3-REI` on 26.1, 26.1.1 and 26.4, and `RV3-JEI` on 26.4.

**Waiting for the PO:** the NeoForge and Forge server fixtures ([list and command](../../tests/acceptance/README.md)); the
[candidate plan](development-completion-audit-2026-12-29.md#6-qualification-of-one-candidate-approved-2026-12-31) (approved on 2026-12-31); a Windows
machine with a GPU; the consolidated manual QA; BL-LIC1 and BL-LIC2.

## Desktop session of 2026-12-31: maintenance

A short session on documentation and the website, from `4392c23b`. No game was started and no product code changed. REL1 is not
qualified, and its candidate qualification has not started.

- **Approved by the PO:** the [candidate plan](development-completion-audit-2026-12-29.md#6-qualification-of-one-candidate-approved-2026-12-31),
  with its operating rules. The repository holds no separate list of the "operational clarifications" the PO mentioned; the rules
  recorded there come from the brief of 2026-12-30. The PO may add what is missing.
- **Ledger:** JEI is recorded as not applicable on 26.1 and 26.1.1, as decided in MV2.3; `RV3-JEI` answers NOT_APPLICABLE there. The
  introduction explains the old BLOCKED entries, BL-SA1 and BL-MP1.
- **Website:** a table of Minecraft versions and loaders that a test compares with the ledger, known limitations, Unified Client
  and Unified Server told apart, and a false statement about third-party code corrected.
- **BL-SA1:** the [plan](technical-backlog.md#bl-sa1-plan) has the twelve fields with their names, what to repeat and the measured times. The
  validation plan `bl-sa1` (39 tasks, none run) exists in the desktop's main checkout.

**Next:** BL-SA1. Its approach is [Proposed] and needs the PO's approval, because it touches the class that moves items. Start with
the build check of the names and the installed Fabric case, then the change, then `validation_plan.py run bl-sa1`. The order of the
other work is unchanged ([above](#desktop-session-of-2026-12-30-qualification-continued)).

## Desktop session of 2027-01-01: BL-SA1 corrected, its plan not run

From `45d2cd47`. The PO approved the BL-SA1 approach, confirmed that the operational clarifications are exactly those of the brief of
2026-12-30, and put BL-TR1 after BL-SA1. The freeze and every publication gate stay. **BL-SA1 is not resolved and REL1 is not
qualified:** the PO requires the plan `bl-sa1` to pass first, and none of its 39 tasks has run.

- **Correction** (`83640e71`): each of the twelve field lookups tries Fabric's name when the first name does not exist. Nothing else
  of the engine changed; a missing field or another type still refuses everything.
- **Build check:** `verifyRuntimeNames` runs with `verifyDist` on every 1.21.x target and agrees with the mappings on all 12: eleven
  fields from 1.21.5 to 1.21.11, ten from 1.21 to 1.21.4.
- **New case on an installed Fabric game** (`tests/packaged/settings.sh start fabric game-Sa3Storage|game-Sa2Fabric`, one JVM). The JAR
  from before the correction fails on 1.21.11; the corrected JARs pass both scenarios on all 12 versions
  ([results](qualification-ledger.md), [commands](technical-backlog.md#bl-sa1-plan)).
- **Test corrections:** the box of the scenarios used the text syntax of 1.21.5 on older games; the mod that keeps test windows from
  taking focus did not start on an installed Fabric game before 26.1; the copy of Fabric's game-test module for 1.21 to 1.21.3
  carried a stale signature; and on 1.21 and 1.21.1 the duplicate-request check began with the client out of step, a vanilla
  behavior recorded as BL-SA2. One reproduction run at the start (1.21.11, 17 s) had no focus protection; the later ones had it.
- **Also run:** the 26.3 build with `verifyDist` and the unit tests of Unified Server Fabric, Paper and the Paper Shulker Access
  adapter (its linkage test included). **Not run:** any dedicated server, Paper server, NeoForge, Forge or Fabric 26.x game.

**Next, in this order**

1. The PO says whether `SA3-TCP` may run: it starts three Minecraft JVMs, and this session was limited to one.
2. `UNIFIED_JDK_21=<Java 21> python3 tests/acceptance/validation_plan.py run bl-sa1`, from a clean commit, with nothing building in that
   checkout. It starts with `SA3-TCP` on 1.21.11 and resumes when run again.
3. The server game tests and `inventorytabs` on installed NeoForge and Forge, whose JARs contain the same engine.
4. Then BL-SA1 is closed in the backlog, the audit, the changelogs and the website, and BL-TR1 follows.

## Laptop session of 2027-01-01: the BL-SA1 plan and what follows

Unattended session on `laptop-brener`, from `a8a24ef0`. This section is
updated at checkpoints; results per target are in the
[ledger](qualification-ledger.md).

### Done

| Item | Commit |
| --- | --- |
| The governor admits by resources on the laptop, on mains power only, up to three instances | `ed6d8465` |
| BL-TR1: Portuguese block names, with `VanillaNamesTest` | `7c7ee943` |
| BL-MP1: `AT3-FABRIC-QUIT-PING` passes on 1.21 and 1.21.1 | `4cbc37a1`, `1a22827f` |
| `SA3-TCP` reads the off hand where versions before 1.21.5 keep it | `7c8b5603` |
| A timeout waiting for the tabs says what the server answered | `f271b7b6` |

### The `bl-sa1` plan

- `SA3-TCP` passes on Fabric 1.21 to 1.21.11, the versions BL-SA1 affected,
  and on 26.1 to 26.2, 26.4 and 26.4.1.
- **26.3 failed once** (commit `7c8b5603`): after the provider was disabled
  and enabled again, the tabs did not return on the open chest within 100
  ticks. A `BUSY` answer to the client's first question causes exactly this,
  shown by a test that forces it; that it was the cause in the failed run is
  inferred. Recorded as BL-SA3. The correction waits for the PO on
  `wip/tabs-first-observation-busy`.
- The repeat of 26.3 passes, so `SA3-TCP` has passed on all 19 Fabric versions.
- Paper 26.3 passes (builds 273, 277 and 278, and the refusal of an
  unqualified build). Its first run failed in the test tooling, which dropped
  the replies of Paper plugins (`6a4138a0`).
- On an installed Fabric 1.21.11, `Sa3Storage` and `Sa2Fabric` pass on the
  laptop too.
- **The plan is complete: 39 of 39 tasks pass** (19:19). Four passed only
  on a repeat: 1.21.4 and Paper 26.3 after corrections to the tests, 26.3 as
  described above, and 1.21.2, which had failed under load (BL-T2).
- The server game tests pass on NeoForge (19 targets) and Forge (18).
- Inventory Tabs passes with the new JARs on all 19 NeoForge and 18 Forge
  targets (22:42). Forge 26.2 failed first: the test JAR lacked a test-only
  class on 26.1 to 26.2 (`5fa0a9e3`). NeoForge 1.21 is a development launch,
  the others are installed games.
- **BL-SA1 is resolved.** BL-SA3 is open and waits for the PO.

### State when the PO stopped the session (23:00)

Nothing is running: both queues, the test games, the builds and the private
KWin were stopped. No product failure came from the last runs.

| Queue | State | Left |
| --- | --- | --- |
| `bl-sa1` | 39 of 39 | Nothing |
| `server-gametests` | 37 of 37 | Nothing |
| `servers` | 39 of 66, none failed | Full set on 26.4, 26.4.1 and 1.21.1; only the NeoForge and Forge servers on 1.21.4, 1.21.8, 1.21.10, 1.21.11 and 26.2 |
| `clients` | 102 of 416 passed, 1 failed | 5 scenarios and the failed one on NeoForge 1.21.3; the other scenarios of NeoForge 1.21, 1.21.2 and 26.1 to 26.4, and of Forge 26.1 to 26.4.1 |

- Real NeoForge and Forge servers pass on 10 versions in this session: 1.21,
  1.21.2, 1.21.3, 1.21.5, 1.21.6, 1.21.7, 1.21.9, 26.1, 26.1.1 and 26.1.2
  (1.21.2 has no Forge). The Fabric network cases, and Paper where a stable
  build exists, pass on the same versions.
- Complete client suites: NeoForge 10 of 19, Forge 11 of 18.
- **Open test failure:** `itemtooltip` on NeoForge 1.21.3. Unified keeps
  NeoForge's F3+H text, as it should, but the check expects `[1 + 7]` and
  NeoForge 1.21.2 and 1.21.3 write `[Entity: 1 | Item: 7]`; the 1.21 build
  has no such text. The corrected check is on `wip/itemtooltip-loader-detail`
  (`0a3f1169`) and **has not been compiled or run**.

### Waiting for the PO

- **BL-SA3:** may the client ask again, at most four times for each opened
  container, when the server answers `BUSY`, and may
  `wip/tabs-first-observation-busy` be merged? It changes the specification's
  approved "one per menu". After the merge, build again and repeat `SA3-TCP`,
  `AT2-TABS` and `inventorytabs`. The final matrix waits for this decision.

### Next steps

1. Start the private KWin and resume `servers` (commands below). Nothing
   blocks it.
2. Run `bash ~/.cache/unified/tooltip.sh` after `git switch
   wip/itemtooltip-loader-detail` in `worktrees/dev`: NeoForge 1.21.3, 1.21.2,
   1.21.4 (control) and 1.21. Run `itemtooltip` on one Fabric version too.
   When they pass, merge it into `main`.
3. Move `worktrees/clients` to that commit. `retry` refuses a build that
   passed, so empty the `attempts` of `nf-build-1.21.3` and `nf-build-1.21.2`
   in `build/validation/clients/plan.json` (both hold the old check; the 1.21
   task builds its own), then
   `validation_plan.py retry clients nf-1.21.3-itemtooltip`, and run the queue.
4. `ledger-queue.py` names a commit by date. After moving the worktree, add the
   new moment to its `commit` function.
5. When `servers` ends, correct the website's "NeoForge and Forge servers"
   limitation (`website/src/compat.ts`, both languages): it still says 26.3
   only.
6. Then RV4 (REI on Fabric 26.1, 26.1.1 and 26.4; JEI on Fabric 26.4), the 26.4
   reproducibility comparison, and the release candidate
   ([audit §6](development-completion-audit-2026-12-29.md)).

### How the laptop runs it

- Everything is in `~/.cache/unified/`. Each queue has a worktree that is never
  edited while it runs: `clients` (at `5fa0a9e3`), `servers` (at `195e56be`),
  and `qual`, whose plan is finished. `dev` is for changes. Plans and logs
  are in each worktree's `build/validation/<plan>/` and exist only there.
- Windows open on a private headless KWin, not on the PO's session. It was
  stopped; start it first, and leave it running:

```bash
cd ~/.cache/unified/headless-kwin && setsid nohup systemd-inhibit --what=idle \
  --who="Unified tests" --why="Unattended qualification" \
  env XDG_CONFIG_HOME="$PWD/config" dbus-run-session -- kwin_wayland --virtual \
  --width 1600 --height 900 --xwayland --socket unified-test-0 --no-lockscreen \
  --no-global-shortcuts "$PWD/hold.sh" > kwin.log 2>&1 < /dev/null &
```

- Resume a queue (`servers`, and `clients` after step 3); finished tasks are
  kept and the two interrupted ones run again:

```bash
q=servers; cd ~/.cache/unified/worktrees/$q && . ~/.cache/unified/qual-env
setsid nohup python3 tests/acceptance/validation_plan.py run $q --interval 900 \
  >> build/validation/$q/plan-run.log 2>&1 < /dev/null &
```

- Results reach the ledger from a checkout of `main`: `ledger-queue.py` adds
  client targets whose suite is complete, and `ledger.py import` adds each run
  of `worktrees/servers/build/acceptance/`.
- Run two queues at most. Three slowed the machine enough to fail `AT2-TABS` on
  Fabric 1.21.2: 97 frames where the check needs more than 100, none wrong
  (BL-T2).
