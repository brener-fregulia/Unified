# AT0 — Autonomous acceptance

**[Approved 2026-12-11, RM3 brief]** Every formal acceptance scenario runs
without manual game control. Automated tests emit no audible sound by
default and use subtitles plus programmatic sound assertions when
applicable. Existing instance, FPS, timeout and personal-profile rules apply.
EULA acceptance remains an explicit PO action.

## Baseline audit

Evidence is source inspection at `5a41471`. Existing reports keep their
original environment and verdict.

| Layer | Current evidence and gaps |
| --- | --- |
| Unit | Client common bootstrap, settings and text; Fabric feature logic, localization, config, search corpus, optimization and compatibility guards; Protocol codec, vectors, fuzz, negotiation, limits and caches; Fabric config, server common and Paper adapter/fake tests. Retain for fast feedback. Fake adapter calls do not prove a live connection |
| Server GameTests | `mods/server/src/gametest` covers Fabric companion, Shulker, administration, security and live config. CI runs `runGameTestServer`. Audit each fixture's exact prerequisites and reuse server-state assertions |
| Graphical clients | Fabric `client/fabric/src/devFixtures` contains gameplay, HUD, Search, Settings/Mod Menu, inventory and Sound Control scenarios. Fabric production-source gametests cover Optimizations. Existing client screenshots are evidence, with device-dependent skips in Sound Control. Benchmark fixtures remain outside acceptance |
| Packaged | `verifyDist`, negative archive checks and the historical universal spike validate archive structure and selected runtime combinations. `tests/settings-runtime` exercises the production Fabric JAR. `tests/settings-neoforge-runtime` and `tests/packaged/settings.sh` exercise the interim adapter and installed settings cases. `mclaunch.py`, `test_gate.py` and `test_kwin_place.py` cover launch, gating and desktop placement. Extend to exact final bytes, full feature scope and all loaders |
| Real network | `tests/server-runtime` has Companion, QolOnly, ServerOnly, Paper and PaperNoQol. It distinguishes integrated and dedicated sessions internally. A missing Fabric EULA can emit SKIPPED for dedicated and then log the larger scenario as passed. Paper can log BLOCKED and return normally. Neither is sufficient for a formal network PASS. Paper PO reported a Shulker result after SC8.1, limited to that case. Forge and NeoForge dedicated paths need adapters |
| CI | Client builds/unit tests, Protocol tests, Fabric server GameTests, Paper builds/unit tests and distribution checks exist. Website workflow checks its own delivery. Full graphical Linux/Windows, packaged cross-version, viewer and real TCP acceptance have no current full CI lane. Since 2026-12-12 hosted graphical acceptance is on demand only ([local-first profiles](#local-first-validation-profiles-po-direction-2026-12-12)) |
| Manual backlog | Preserve case IDs, status and PO observations. Convert formal gates to runnable cases. Personal installations and discretionary exploration remain separate evidence and need their own authorization |

[Monorepo test commands](monorepo.md),
[manual QA register](../qa/pending-manual-tests.md),
[server validation history](unified-server-companion.md).

## Shared scenario contract [Proposed]

A test-only scenario is a version-independent sequence of fixture creation,
player actions, observable predicates and evidence checkpoints. Give each
one a stable case ID linked to its spec and backlog. Its capability
requirements declare world mode, GUI, viewer, audio and separate-server
needs. Version/loader adapters translate game-facing actions. A host runner
starts processes, allocates slots, tracks deadlines and collects evidence.
Use existing test modules first, with no new framework dependency in AT0.

1. Build fresh profiles beneath an owned run root with exact JAR checksums,
   deterministic world seed, fixtures, time/weather, language, resolution,
   GUI scale, resource packs and settings. Use fresh saves and controlled
   inventories. Keep deliberate locale/reload/restart cases explicit.
2. On the server tick thread set blocks, spawn entities, equip players and
   place them. Drive movement and aim with input callbacks and yaw/pitch or
   target geometry. Use teleportation for fixture setup only. Drive
   interactions via real key transitions, Minecraft's input dispatch, and
   actual screen and menu callbacks with in-game widget/slot identity.
   Screen-local coordinates can be derived from widget bounds where the
   event requires them. No OS pointer or desktop screen coordinates.
3. Wait for explicit predicates such as screen class, state sequence,
   server readiness, matching hit result or client chunk visibility. Use
   bounded ticks and wall-clock deadlines. Exercise the same action path
   players use. Read state on its owning client/server/sound thread.
4. Assert both authoritative and client-visible inventories, HUD state,
   options, menu snapshots, permissions, packet effects and persisted
   configuration where applicable. Verify disconnect/reconnect and shutdown.
5. Capture the framebuffer and game logs by checkpoint and failure. Emit
   one JSON result per case and JUnit XML projection. Include case ID,
   tuple, OS/backend, input JAR hashes, fixture revision, phase, attempt,
   prerequisite verdict, assertion messages and evidence paths. Required
   cases get PASS, FAIL or BLOCKED. A version with an approved absent
   vanilla or third-party capability gets a separately reported
   NOT_APPLICABLE with rule and evidence. Timeouts, missing reports and
   mismatched evidence prevent PASS. The aggregate gate fails on FAIL,
   BLOCKED or missing required cases.
6. Gracefully shut down owned children, escalate to terminating only
   their process trees on timeout, release reservations, retain selected
   evidence and delete ephemeral profiles. Cancel and crash handling must
   reap marked descendants across independently running invocations.

## Runtime choices and graphical isolation [Proposed]

| Facility | Role and validation needed |
| --- | --- |
| Vanilla GameTests | Procedural world and server assertions, fixtures and headless runs. Confirm exact suite registration, structure format and exit semantics by era |
| Fabric Client GameTests | Preferred on versions with the API. Reuse keyboard/world helpers and production runtime execution. On older versions with missing client API use a test-only loader mod and tick/screen adapter |
| Forge GameTests | Use Forge registration and `gameTestServer` for server predicates. Use an isolated test-side client mod for UI, input and screenshots. Pin per-era API and MDK |
| NeoForge Test Framework | Use where available for structure, event and side tests. Exercise actual client UI via test adapter where the runner has no end-to-end UI contract. Treat the 1.20.1 fork separately |
| Paper | Test plugin or fixture-side commands for setup and authoritative observations, real Paper process for acceptance. A Fabric/Forge/NeoForge client runs its own scripted scenario |
| Linux and GitHub Actions | Xvfb with a fixed screen mode and Mesa llvmpipe/OpenGL where supported. Test lavapipe only for scenarios requiring Vulkan and verify backend selection. Prefer images with prerequisites, no installation in AT0 |
| Windows | Use isolated GitHub-hosted or owned test session with functioning graphics and a process Job Object or verified equivalent for child cleanup. Probe a supported renderer and use approved GPU-backed workers for backend-specific coverage if hosted graphics fail. Any Windows software rendering candidate needs a dedicated validation spike |
| Local KWin | Retain existing per-PID no-focus placement on HDMI-A-1, marker and desktop behavior for graphical launches. Remote CI display and audio stay scoped to the worker |

Reuse machine-wide reservation semantics. Default one process. A required
client+server scenario reserves two together by explicit test invocation,
with the existing opt-in and hard maximum of three. A packaged test using
more than one client must count the server too. Write `maxFps:30` before
every client launch and preserve the default 30-minute timeout. Maintain
durable ownership markers and test cancellation, timeout, concurrent
launches and orphan recovery on Linux and Windows.

[Fabric automated testing](https://docs.fabricmc.net/develop/automatic-testing),
[Forge GameTests](https://docs.minecraftforge.net/en/latest/misc/gametest/),
[NeoForge Test Framework](https://github.com/neoforged/neoforge/blob/26.2.x/docs/TESTFRAMEWORK.md),
[Mesa software renderer](https://docs.mesa3d.org/drivers/llvmpipe.html),
[Windows Job Objects](https://learn.microsoft.com/en-us/windows/win32/procthread/job-objects).

## Silent audio [Proposed mechanism]

Preflight and confine output before game startup. Trial OpenAL Soft
`ALSOFT_DRIVERS=null` in each child environment, including exact LWJGL
natives on Windows and Linux. Require positive proof of backend and
working context, with fallback to physical devices excluded. If the
bundled library cannot prove output confinement, evaluate a private
PipeWire/PulseAudio server with a null sink on Linux, or a test-only
OpenAL loopback context and discarded samples. On Windows evaluate the
same OpenAL null/loopback paths or a disposable guest with no host audio
passthrough and a virtual endpoint. Per-app muting after launch leaves
startup emissions possible. Global mixer changes and blanket in-game
master mute do not satisfy the contract. Failure to obtain a proven silent
context blocks any launch that could emit sound.

Enable vanilla accessibility subtitles before startup. Trigger known
sound events under controlled distance/category and correlate event ID
with subtitle ID or translated accessibility text. Record subtitle presence
when expected and suppression when applicable. Independently assert
Sound Control rule, mute state, event handling, category/master factors,
calculated gain and actual OpenAL source gain or no source for muted events.
Cover unrelated sounds, loops updated live, restoration, restart and shared
event IDs. For loopback, use deterministic nonzero samples and known gain
tolerance as additional evidence. The current Sound Control test already
has play-result, recent-event and channel-gain assertions to migrate.
Audio prerequisite failure must become BLOCKED. No listening or screenshot
interpretation enters the verdict.
[OpenAL Soft backend configuration](https://github.com/kcat/openal-soft/blob/master/alsoftrc.sample).

## Real TCP and EULA [Proposed]

Use version-matched Fabric, Forge, NeoForge and Paper dedicated runtimes
where upstream exists. Pin server installers/builds and game artifacts,
bind loopback, allocate a unique port, wait for a successful status/login
probe and record handshake plus authoritative and client-visible outcomes.
Use a disposable network namespace or private worker for any offline
test identity. Keep vanilla/no-companion controls and test negotiated
capabilities, denied requests, reconnect and fallback. Paper covers its
plugin when in scope. Forge/NeoForge may be vanilla-authority targets even
where no Unified companion is approved.

The PO reads the [Minecraft EULA](https://www.minecraft.net/en-us/eula)
and manually places accepted `eula.txt` in an explicitly authorized,
persistent isolated fixture for each runner/platform scope used. A
one-time setup can cover multiple documented fixture IDs with the PO's
explicit authorization. Keep this outside source control and never create,
edit, copy into new scopes or synthesize acceptance in the runner.
Launch disposable worlds and logs inside the authorized isolated fixture.
Unapproved hosted runners report BLOCKED. Use an approved private fixture
on a controlled runner for formal real-network acceptance. Track Fabric
integrated, Fabric TCP and Paper TCP as separate case outcomes.

## Migration and execution [Proposed]

| Batch | Acceptance gate |
| --- | --- |
| AT1 runner baseline | Create the shared manifest with initial spec/QA references. Convert Settings production smoke and Sound Control. Demonstrate failure, blocking, evidence and cleanup on the available Linux laptop. Document Windows and CI prerequisites |
| AT2 scenarios | Extend manifest coverage to AC-1 through AC-21 and applicable backlog/spec IDs. Move current graphical, headless and packaged assertions into adapters incrementally. Port existing QA including FQ/FIP, TI/SC, IS/MT/SP, EH/AH/ET, FC/SA, migration/R1–R2.4 and US-01–06. Keep IT Development coverage. Replace subjective layout checks with geometry and stable screenshot predicates |
| AT3 real network | Split integrated and TCP results, add Forge/NeoForge fixture servers and isolated Paper, following EULA authorization. Port SC2–SC9.1 and QA1 cases and prove lack of companion, denied actions, vanilla coexistence and cleanup |
| AT4 expanded acceptance | Add RM3 features and independent/coexistence viewer cases. Track coverage by version/loader/platform/OS/backend/case ID. Require every applicable formal scenario before release |

Fast local lane runs host-independent unit, vector, config, corpus, changed
loader compile and packaging checks. Targeted per-commit CI adds affected
anchors and focused game scenarios. Scheduled compatibility CI covers
every matrix row with packaged installs and rotating feature groups.
Pre-release runs every advertised client tuple, both OSes, formal scenario
groups, independent viewers, upstream-supported coexistence and approved
companion combinations. Run website/documentation and packaging criteria
automatically where measurable. Licensing and release authorization remain
PO decisions. A known failing test stays visible until fixed or the PO
changes applicability.

Freeze visual inputs, capture per-platform/backend golden baselines for
reviewed checkpoints, use bounded pixel/region tolerances plus semantic
layout assertions, and save diffs. Detect flakes with first-attempt failure
reporting and bounded diagnostic reruns. Record every attempt and do not
turn a failure into a clean PASS via retries. Resume from finished shards
only if artifact, fixture, toolchain, runner fingerprint and scenario hashes
match. Tests demonstrate coverage of specified behavior and observed
configurations. Exploratory testing can still find defects outside them.

**[Open]** Approve the runner and isolated audio/render proof, EULA fixture
scope and CI hosts, visual baselines and release-blocking flake policy.
Confirm treatment of the historical personal-server QA checkpoint as
supplementary evidence under RM3.

## AT1 implementation contract [Approved 2026-12-11, AT1 brief]

Retain Fabric's existing Settings production-JAR and Sound Control game
tests behind one manifest-driven runner. Report PASS only after an explicit
in-game completion signal, normal process exit and required screenshots.
Report assertion failures and timeouts as FAIL, prerequisite gaps as
BLOCKED, and reserve NOT_APPLICABLE for a documented applicability rule.
The controlled failure remains a real FAIL. Its expected verdict is
checked independently. Capture screenshots through Minecraft's framebuffer
on test checkpoints and on caught assertions. Early startup failure and
hard timeout may only yield logs.

Use a fresh profile per invocation. The existing Gradle launch gate owns
Minecraft reservations, FPS and monitor placement. The AT1 runner owns
process supervision, the disposable profile and evidence retention.
Require a verified OpenAL Soft null output before launching, then verify
sound event descriptions and mixer assertions inside Sound Control. No
global audio changes. Dedicated EULA preflight reads only a manually
authorized fixture. Dedicated launch and platform-specific network
scenarios are AT3 work.

### Historical AT1 product proposals [Superseded where revised]

Every Minecraft release from 1.20 through 26.4 stays in scope, including
legacy releases. Require every officially available and technically usable
Fabric, Forge and NeoForge combination. Nonexistent combinations are
NOT_APPLICABLE. Beta combinations require validation and explicit
classification. Prefer independent Unified product versions, accept
separate loader/version artifacts and allow universal JARs where proven
safe. JEI, REI and EMI stay mandatory where applicable. Track server
companion coverage separately. All formal scenarios remain autonomous and
silent by default. See the later
[PO compatibility and lifecycle direction](../development/versioning.md#minecraft-support-lifecycle-approved-2026-12-11-po-clarification)
for the operative REL1 range and CI cadence. These proposals do not
authorize multi-version ports.

### AT1 validation on the development laptop

Linux x64, KWin, Java 25, Minecraft 26.3 and Fabric Loader 0.20.1.
The existing gate ran one game at a time with the 30 FPS profile cap.
KWin recorded placement of all three graphical runs on HDMI-A-1.

| Case | Observed verdict | Evidence |
| --- | --- | --- |
| AT1-SETTINGS | PASS | Loaded production JAR SHA-256 recorded, 12 framebuffer captures |
| AT1-SOUND | PASS | 16 checks, zero skipped, 13 captures. Observed Pig oinks accessibility description, plus actual gain and mute assertions with OpenAL No Output |
| AT1-FAILURE | FAIL (expected) | Controlled assertion and one failure screenshot |
| AT1-EULA | BLOCKED (expected) | No PO-accepted fixture found and no dedicated server launched |
| AT1-TIMEOUT | FAIL (expected) | Synthetic launcher and descendant stopped after deadline |

The five-case probe command exited successfully with the expected raw verdicts
in JSON and JUnit. A separate missing-native run blocked Sound Control before
Minecraft launch. No test processes or disposable game profiles remained.
Runner unit tests, packaged-launcher unit tests, targeted Gradle client tests,
distribution verification and all 36 negative archive cases passed.
AT2 extends formal-case migration and validates Windows and CI launch
adapters. AT3 adds dedicated network scenarios after fixture authorization.
No Windows or GitHub Actions runtime was exercised.

The [runner guide](../../tests/acceptance/README.md) gives the commands and
one-time manual EULA fixture setup.

## AT2 migration [Approved by the AT2 brief]

Extend the AT1 manifest and verdict bridge to the existing client fixtures,
including restart sequences in a single disposable profile and the
production-JAR Settings runtime. Keep raw case outcomes, process and
framebuffer evidence, and the historical QA register. A passing scenario
covers only the predicates it asserted. No dedicated server is launched
by AT2. Keep the existing development resource limits and silent preflight.
Windows requires an isolated interactive graphics session, one reserved
runner slot and Job Object ownership of subprocesses. Linux CI runs in
a virtual display with software rendering.

### AT2 validation

The [coverage matrix](../qa/at2-acceptance-coverage.md) maps all 168 QA
register IDs and the applicable specification criteria to evidence or
remaining prerequisites. The manifest runs 25 local gameplay cases on
the current 26.3 Fabric target. Both Settings production-JAR runs verified
the file SHA-256 against the client artifact in `dist/`. Geometry,
state, saved configuration and input assertions supply verdicts.
Screenshots record the observed frame at each checkpoint.

- **Development laptop:** 25 cases passed across the complete run and
  follow-up. The first FastQuit run failed the Fabric title-screen
  postcondition after the gameplay assertions. The rerun passed after
  waiting for the deferred disconnect and checking the title screen.
  The first Inventory Tabs run logged a legacy tick statistic during
  stack conservation checks. The rerun omits that statistic and retains
  the conservation and paging assertions. Historical timing probes are
  bypassed in acceptance mode.
- **Linux CI:** six graphical scenarios passed under Xvfb with Mesa
  llvmpipe and the OpenAL null output. The actual renderer, mixer startup,
  verdicts and screenshots are in the artifact.
  [Linux job](https://github.com/brener-fregulia/Unified/actions/runs/48917202318/job/150447054977).
- **Windows CI:** Job Object timeout cleanup was validated. The retried
  graphical smoke created the native OpenAL null mixer context using the
  Windows device label, then both launches aborted during Minecraft's
  OpenGL framebuffer initialization. This renderer prerequisite is
  classified BLOCKED by the updated runner. The retained CI report records
  the original FAIL verdicts before that classifier update. Windows
  gameplay remains unverified and requires an interactive host with a
  compatible renderer.
  [Windows retry and artifacts](https://github.com/brener-fregulia/Unified/actions/runs/48918748460).
- **Other checks:** the client unit test tasks completed, runner unit tests
  passed and distribution verification rejected all 36 negative archive
  cases. No dedicated server launched. Local LAN status pings used the
  integrated fixture. AT3 owns dedicated network coverage.

The [runner guide](../../tests/acceptance/README.md) lists exact commands
and evidence paths. The rolling support policy and production features
remain governed by their existing specifications.

## AT3 dedicated-server and TCP acceptance [Implemented by the AT3 brief, 2026-12-12]

AT3 extends the same manifest, runner, verdict bridge, silent preflight,
screenshot capture, process-group cleanup and timeouts to network cases on
Minecraft 26.3. Results carry a `network` field and are reported separately
as `integrated`, `lan` and `dedicated-tcp`, in `results.json` (per-network
counts) and as JUnit class names. AT1 and AT2 cases report `client`.

### EULA fixtures and isolation

The runner reuses the persistent PO authorization of AT1: each fixture is a
directory the PO creates by hand beside the original one, under
`~/.local/share/unified/acceptance/eula/`, holding one `eula.txt` with a
single `eula=true` entry. The [runner guide](../../tests/acceptance/README.md#one-time-eula-setup-for-the-po)
gives the exact steps.

| Fixture ID | Platform | Used as |
| --- | --- | --- |
| `fabric-26.3` | Fabric Loader 0.20.1, Fabric API 0.166.2+26.3, dedicated server in its own JVM since AT3.1 | The server working directory (vanilla reads `eula.txt` from there); the client keeps a disposable profile. AT3-FABRIC-MULTIPLAYER still uses it as the client game directory with the in-process endpoint |
| `paper-26.3` | Paper 26.3 build 273, separate process | The Paper working directory; the client keeps a disposable profile |

No other server runtime needs a fixture in AT3. The LuckPerms case runs
inside `paper-26.3`.

- A missing directory, a symlink, an unreadable file or anything other than
  exactly one `eula=true` makes the case BLOCKED before any launch. The
  runner never creates the directory and never writes, copies or synthesizes
  `eula.txt`. Paper's EULA system property is never used.
- One run uses a fixture at a time (a lock outside the fixture). Before the
  launch the runner records the fixture's existing entries and the
  `eula.txt` SHA-256 in runner-owned state under `build/acceptance-fixtures/`.
  Afterwards it removes only the entries the run created, including after
  a failure. It also recovers after an interrupted run from that state. A
  changed `eula.txt` turns the case into FAIL.
- Servers bind `127.0.0.1` on a free port, never 25565; query and RCON are
  off; online mode is off and no external authentication service is
  contacted. Paperclip's Mojang server and libraries live in a runner-owned
  cache (`bundlerRepoDir`) outside the fixture. The PO's personal servers
  and profiles are never touched.

### Server adapters

`cases.json` lists server adapters. Only `implemented` adapters launch;
any other status yields BLOCKED with the adapter name.

| Adapter | Status | Notes |
| --- | --- | --- |
| `fabric-process-26.3` | Implemented (AT3.1) | Fabric installer 1.1.2 server launcher (`fabric-server-launch.jar`, Loader 0.20.1) in a separate JVM, fixture as working directory; the Mojang `server.jar` (SHA-1 checked) and its bundled libraries stay in `tests/server-runtime/build/fabric-server/` (`fabric.gameJarPath`, `bundlerRepoDir`); production `unified-server-fabric` JAR and Fabric API through `fabric.addMods`; a real stop and a second process prove restart persistence |
| `fabric-inprocess-26.3` | Implemented | Fabric's `TestWorldBuilder.createServer(Properties)`; since AT3.1 only the AT3-FABRIC-MULTIPLAYER controlled endpoint, which needs no companion and no restart |
| `paper-process-26.3-273` | Implemented | Pinned Paper JAR (SHA-256 checked), production `unified-server-paper` JAR in `plugins/` |
| `fabric-dedicated-process` | Planned | Separate Fabric server install per Minecraft version, after ports are approved |
| `neoforge-dedicated`, `forge-dedicated` | Planned | Vanilla-authority targets; no companion port is approved |
| `paper-process-other` | Planned | Needs separate PO companion approval and real-network evidence |

Adding a version or loader means a new fixture ID, a new adapter entry and
cases referencing both. No production port is implied.

### Scenarios

All scenarios are test-only code in `tests/server-runtime` and the Fabric
`gametest` source set. Production JARs are loaded from their `build/libs`
archives. Each run records every input's SHA-256 in `production-jars.txt` and in
`results.json`, comparing it with `dist/` when the same file exists.

| Case | Network | Covers |
| --- | --- | --- |
| AT3-INTEGRATED-COMPANION | integrated | Client and Fabric companion JARs together: one protocol and core copy, the companion instead of the local host, exact cooldown, no repeated queries, Shulker summary for the host, `status`, `validate`, `player`, namespaced label |
| AT3-INTEGRATED-HOST | integrated | Unified Client alone: integrated host session, cooldown, Shulker summary |
| AT3-INTEGRATED-VANILLA | integrated | Companion JAR without Unified Client: never negotiates or queries; `player` shows no HELLO |
| AT3-LAN | lan | Two client processes: host session and authoritative lines on the host; the guest is never offered the companion, sees client-only lines and, after opening the box with the real use key, "Contents as last seen" |
| AT3-FABRIC-TCP | dedicated-tcp | Negotiation, exact and replaced cooldowns, query suppression (stone, grass, pig), frozen ticks, console diagnostics, permission levels over the network (command tree, refusals, bold headings, green PASS lines, audit naming the player), live `config set`, refused range, hand edit plus `reload` keeping unknown keys, invalid JSON refusal, provider off live, flood and low-limit recovery, live disable and enable, reconnect with the new grant, locked box, disconnect cleanup; since AT3.1 a real server process restart: a burst limit hand-edited and an `ops.json` level 3 entry written while the server is stopped are read by the new process, the Shulker opt-in and unknown keys survive, and a level 3 player is refused writes |
| AT3-FABRIC-NO-COMPANION | dedicated-tcp | Unified Client without a companion: no session, client-only lines, last-seen fallback |
| AT3-FABRIC-VANILLA | dedicated-tcp | A client without Unified on a companion server: no HELLO, no queries |
| AT3-FABRIC-MULTIPLAYER | dedicated-tcp | Fast IP Ping status pings of a controlled dedicated endpoint (literal and hostname, on and off) and FastQuit leaving and rejoining a remote server without tracking a local save |
| AT3-PAPER-TCP | dedicated-tcp | The SC4 Paper flow (negotiation, cooldown variants, frozen ticks, malformed frames, flood, reconnect, invalid config, stop while connected, provider off, plugin absent), BUG-SC8-01 Shulker summary, query suppression, console diagnostics, disabled start, live enable, provider off, low limits, live disable and audit lines |
| AT3-PAPER-VANILLA | dedicated-tcp | A client without Unified on Paper with the plugin: never contacted |
| AT3-PAPER-LUCKPERMS | dedicated-tcp | LuckPerms 5.5.95: no permission, `unified.admin` alone (read-only, bold chat headings), operator without `unified.admin.config`, granted (applied, audit names the player), revoked online (refused) |

Graphical instances: one per case by default. Paper cases reserve two
slots through the existing gate (client plus Paper). The LAN case runs two
clients as two concurrent builds, each holding one machine-wide slot. Rate
limiting is a functional flood and low-limit check, not a load campaign.

### AT3 validation (desktop, 2026-12-12)

Linux x64, KWin, Java 25, Minecraft 26.3 and Fabric Loader 0.20.1. Every
launch used the 30 FPS cap and the OpenAL null output, and opened on
HDMI-A-1.

| Case | Verdict | Evidence (`build/acceptance/`) |
| --- | --- | --- |
| AT3-INTEGRATED-COMPANION | PASS | `run-y0ajzqm3` |
| AT3-INTEGRATED-HOST | PASS | `run-nvixc0z6` |
| AT3-INTEGRATED-VANILLA | PASS (first attempt FAIL: a test assertion expected a session for a client without Unified; fixed in the test) | `run-scwmin4_` (`run-nvixc0z6` holds the FAIL) |
| AT3-LAN | PASS | `run-rofu1dff` |
| AT3-FABRIC-TCP, -NO-COMPANION, -VANILLA, -MULTIPLAYER | BLOCKED: fixture `fabric-26.3` missing | `run-oo7ghoc9` |
| AT3-PAPER-TCP, -VANILLA, -LUCKPERMS | BLOCKED: fixture `paper-26.3` missing | `run-oo7ghoc9` |

The loaded client and Fabric companion JAR SHA-256 values matched `dist/`.
No dedicated server, Paper process or LuckPerms instance ran, so the
dedicated scenario code is compiled but **unexecuted**: its first run with
the PO fixtures may still find test defects. Regression checks after the
runner changes: AT1 probes matched their expected outcomes, AT2-FAST-PING
passed and the runner unit tests passed. No NOT_APPLICABLE verdicts.
Hosted Linux CI ran AT3-INTEGRATED-COMPANION and AT3-INTEGRATED-HOST
under Xvfb with Mesa llvmpipe, and both passed
([client run 49023046519](https://github.com/brener-fregulia/Unified/actions/runs/49023046519)).
In that run the Windows job failed: three new fixture unit tests assumed
Linux. They now skip off Linux, where fixtures are BLOCKED by design.

### AT3.1 dedicated execution (desktop, 2026-12-12)

The PO created the `fabric-26.3` and `paper-26.3` fixtures; both were
AUTHORIZED, and after every run they again held only `eula.txt` (SHA-256
`ee27072e…` for Fabric, unchanged). Linux x64, KWin, Java 25, hardware
graphics, 30 FPS cap, OpenAL null output, HDMI-A-1, gate slots as above.

**Fabric in its own JVM.** AT3-FABRIC-TCP, -NO-COMPANION and -VANILLA now
start the official Fabric server launcher (installer 1.1.2, Loader
0.20.1) as a separate process with the fixture as working directory;
`server.jar` and its libraries stay in the build directory. The test
drives it through stdin and a console reply delimiter, joins it over
loopback TCP, stops it and starts a second process for the restart.
AT3-FABRIC-MULTIPLAYER keeps the in-process controlled endpoint (no
companion, no restart).

Defects found while executing the seven cases, all fixed:

| Defect | Kind | Fix |
| --- | --- | --- |
| Paper console refused `/unified config set` and `reload`: Bukkit denies a `default: false` permission to the console | **Production** (Paper plugin, against the approved administration spec) | The console is recognized by type; unit test added; [changelog](../../plugins/paper/CHANGELOG.md) |
| 26.3 renamed `randomTickSpeed` to `random_tick_speed`; the old name was silently rejected | Test | Renamed; world-setup commands now fail on a syntax error |
| Vanilla console feedback is logged as `System chat: …`, game time as `The game time is N tick(s)`, and mod log lines (the audit line) interleave with replies | Test | Reply parser keeps only command feedback; both time formats |
| `Minecraft.disconnect` left the TCP connection open until the server timed it out | Test | Leave like the pause menu (`disconnectFromWorld`) in every network scenario |
| Session counts and Target Info lines were read once across a real socket | Test | Polled with a bound |
| After `tick unfreeze` and after replacing a spawner in the same tick, only the client's 10 s revalidation brings the new answer | Test | Waits cover TTL plus grace; the spawner is replaced after the client sees air |
| Paper colours its console with ANSI escapes; 26.3 servers whitelist by default | Test | Escapes stripped; `white-list=false` |
| `finally` blocks replaced the original failure with a session-count failure | Test | Stop on failure, rethrow the original |
| Protocol classes referenced from a test that runs without the protocol (`NoClassDefFoundError` on a vanilla client) | Test | Isolated in `Frames` |
| LuckPerms follows the JVM locale and prints raw translation keys until its downloaded translations load | Test | Server JVMs pinned to `en_US`; wait on an untranslated token and for translations |
| A BLOCKED verdict raised inside the Paper scenario was reported as FAIL | Test | Propagated unchanged |

Final confirmation run, `build/acceptance/run-x7j5wwaj` (source
`3eab85a` plus the AT3.1 working tree, committed right after):

| Case | Network | Verdict |
| --- | --- | --- |
| AT3-INTEGRATED-COMPANION, -HOST, -VANILLA | integrated | PASS |
| AT3-LAN | lan | PASS |
| AT3-FABRIC-TCP, -NO-COMPANION, -VANILLA, -MULTIPLAYER | dedicated-tcp | PASS |
| AT3-PAPER-TCP, -VANILLA, -LUCKPERMS | dedicated-tcp | PASS |
| AT2-TOOLTIP (ET1.1 regression) | client | PASS |

Loaded artifact SHA-256 (`production-jars.txt`); the three production
JARs are byte-identical to `dist/` after `collectJars`:

| Artifact | SHA-256 |
| --- | --- |
| `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `c42f0f9ae72aed2ea9aaf9ec2a30b41d38d07ba739bafb88e722f69c9c234420` |
| `unified-server-fabric-26.3.0-alpha.1-SNAPSHOT.jar` | `a1341bb77de0d11b85840dc720f959284a7259328c03341210ff8f228963ac1a` |
| `unified-server-paper-26.3.0-alpha.1-SNAPSHOT.jar` | `605a5a82d449cd8d571d4ee494c00cb4a2584f81b5392af15563366bfe813f17` |
| `fabric-api-0.166.2+26.3.jar` | `e8acacc7836f39237c83c2a664b039647ee36f93822797acc40cda44666002ea` |
| `fabric-server-launch.jar` (installer 1.1.2, Loader 0.20.1) | `5aea7e06ad45fc0d533dd5411070899837cc900ec77c5897e5ac11dd62861354` |
| Mojang `server.jar` 26.3 | `d052f14d7a173734fba553711e5b570162e2f2a313267ee31a21b975a679be64` |
| `paper-26.3-273.jar` | `2279e4e07120679c8847eee24565b37494b8189b7fd9f33767a3757f2f041364` |
| `LuckPerms-Bukkit-5.5.95.jar` | `f559bad1effa0eaa00f44191d13512dcce962f271186043ed7ee1c10f39f36cf` |

### Remaining limitations

- Windows graphical execution remains BLOCKED (AT2), and AT3 fixtures are
  Linux-only. LAN on Windows is BLOCKED because the Windows runner
  serializes games.
- The Fabric dedicated server shares the client's JVM (the client also
  loads the companion JAR). A restart therefore keeps the companion's
  in-memory configuration. A separate-process Fabric server install remains
  the planned adapter.
- Not automated: a 200 ms latency proxy (SC3-01 step 7), server switching
  between two servers, chunk unload by walking away, `/tick rate`, several
  real clients on a dedicated server (SC3-02, SC4-05; their spark profiling
  part is a suspended benchmark), other common plugins and `/reload` plugin
  disable (SC4-03, SC4-04), label conflicts (SC7-04 (2)), read-only file
  permissions (SC9.1-05 (1)), Tailscale and MagicDNS routes (FIP-01, FIP-02),
  the PO's own Paper server (QA1-03, QA1-05) and release-candidate packages.
- LuckPerms downloads its runtime libraries into the disposable fixture
  state, so that case needs `--online`. Paper needs `--online` once to fill
  its cache.
- Mapping a historical QA ID to an AT3 case does not complete it. Partial
  and unexecuted cases stay listed in the
  [coverage matrix](../qa/at2-acceptance-coverage.md#at3-network-coverage).

### TI-O1 validation (desktop, 2026-12-13)

Linux x64, KWin, Java 25, Fabric Loader 0.20.1, 30 FPS cap, OpenAL null
output, HDMI-A-1, one instance at a time. Source: `b375285` plus the TI-O1
working tree (the commit that records this table). Frozen artifacts
(SHA-256):

| Artifact | SHA-256 |
| --- | --- |
| `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `b24309e45861eed7f511bcdb8aac740a6e4baffa4b44bb6ff3f4645a5f1be93f` |
| `unified-server-fabric-26.3.0-alpha.1-SNAPSHOT.jar` | `309435fd32172aaf4ab6b4eabf1fc5831743ec8362fd2f99b96700e1565d2cba` |
| `unified-server-paper-26.3.0-alpha.1-SNAPSHOT.jar` | `ca936be6496b42992f3e7fbc3ca83b91a85c9b3ab8958b1e1cbceae0f10079dd` |
| `unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `2a40fc1a0fa74e779dcb5c8190de094d163bfd58b9c903453f4ff5db9fdd4a6f` |
| `unified-server-fabric-26.4.0-alpha.1-SNAPSHOT.jar` | `c7ad8fbfb656e1e555526a9614fa79485264366cfbacae4dbacb2615e7a1a914` |

| Case | 26.3 | 26.4 | Evidence (`build/acceptance/`) |
| --- | --- | --- | --- |
| AT2-TARGET (TI-O1 host scene) | PASS | PASS | `run-rmixoz_s`, `run-d37yed6d` |
| AT3-INTEGRATED-COMPANION, -VANILLA | PASS (first run FAIL: the exact `Providers:` status line gained `entity_owner on (names on)`; expectation updated) | PASS | `run-suhxal88`, `run-d105hj49` |
| AT3-INTEGRATED-HOST, AT3-LAN | PASS | PASS | `run-n7xe_dil`, `run-d105hj49` |
| AT3-FABRIC-TCP (with `OwnerScenario`) | PASS | PASS | `run-agdb3cyf`, `run-3ayzhdmy` |
| AT3-FABRIC-NO-COMPANION, -VANILLA | PASS | PASS | `run-n7xe_dil`, `run-3ayzhdmy` |
| AT3-FABRIC-MULTIPLAYER | PASS | PASS | `run-n7xe_dil`, `run-d105hj49` |
| AT3-PAPER-TCP (with `OwnerScenario`) | PASS | BLOCKED (Paper 26.4, MV2.2) | `run-agdb3cyf` |
| AT3-PAPER-VANILLA | PASS | BLOCKED | `run-n7xe_dil` |
| AT3-PAPER-LUCKPERMS | PASS (`--online`; offline run BLOCKED on its library download) | BLOCKED | `run-400ymjmf` |

The 26.4 dedicated cases first reported BLOCKED (Fabric server launcher not
cached) and passed with `--online`. Fabric Server game tests
(`runGameTestServer`): 38/38 on 26.3 and 26.4, including the five
`EntityOwnerGameTest` scenes. Quick profile (`check verifyDist`) passed for
both targets. No NOT_APPLICABLE verdicts.

### TI-B1 validation (desktop, 2026-12-13)

Same machine and limits as TI-O1 (30 FPS, null audio, HDMI-A-1, one
instance at a time). Source: `11320f2` plus the TI-B1 working tree (the
commit that records this table). Frozen artifacts (SHA-256), copied by the
runner into each evidence directory's `artifacts/`:

| Artifact | SHA-256 |
| --- | --- |
| `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `68c46e0f55f2a50d05e1e27ba9fcceb92658587432f5e3426dc2421773e4547c` |
| `unified-server-fabric-26.3.0-alpha.1-SNAPSHOT.jar` | `191cb1bf008b3b14eed3ff1afb4ba952123fcaaf50659018ffe7b118ddcf378e` |
| `unified-server-paper-26.3.0-alpha.1-SNAPSHOT.jar` | `26a5085cea98c6d84a229960ba575bb93e5d88bd98b2a0c817a79e6620806e41` |
| `unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `63dec2c5e23c9ac2125b6dbdd9320715d0b5ed167d6513858dec93f5003b1608` |
| `unified-server-fabric-26.4.0-alpha.1-SNAPSHOT.jar` | `50b7a3ac496f8cd9645befa23bc26f7e64dd320684c5cfacba800de32bee55ae` |

| Case | 26.3 | 26.4 | Evidence (`build/acceptance/`) |
| --- | --- | --- | --- |
| AT2-TARGET (TI-B1 host scene) | PASS (two earlier FAILs were test defects: a wait shorter than the smelt time, and a comparator aim that hit the floor; fixed in the test) | PASS | `run-ubue22wa`, `run-tkwt5pgx` |
| AT3-INTEGRATED-COMPANION, -HOST, -VANILLA, AT3-LAN | PASS | PASS | `run-y2q680i9`, `run-jxbukjco` |
| AT3-FABRIC-TCP (with `ProgressScenario`) and -NO-COMPANION, -VANILLA, -MULTIPLAYER | PASS | PASS | `run-y2q680i9`, `run-jxbukjco` |
| AT3-PAPER-TCP (with `ProgressScenario`), -VANILLA, -LUCKPERMS | PASS | BLOCKED (Paper 26.4, MV2.2) | `run-y2q680i9` |

AT3 ran with `--online` (cached launcher and LuckPerms libraries). Fabric
Server game tests: 43/43 on 26.3 and 26.4, including the five
`BlockProgressGameTest` scenes (one earlier FAIL: the test expected a
stick to burn 100 ticks in a smoker, which burns fuel twice as fast).
Quick profile (`check verifyDist`) passed for both targets. No
NOT_APPLICABLE verdicts.

## Local-first validation profiles [PO direction, 2026-12-12]

Acceptance runs locally first. Hosted runners are on-demand adapters.

| Profile | Scope | Trigger |
| --- | --- | --- |
| Quick | Compilation, unit tests (runner tests included), static checks such as the workflow trigger matrix, `verifyDist` and `verifyDistNegative`, headless Fabric server GameTests | Automatic on relevant pushes and pull requests (path filters unchanged); locally before commits |
| Acceptance | Autonomous gameplay, graphical, packaged-runtime, integrated, LAN and dedicated TCP scenarios (`--profile acceptance`: every AT2 and AT3 case) | Local desktop by default, hardware graphics preferred; hosted Linux (Xvfb) and Windows jobs through `workflow_dispatch` only |
| Release | Full applicable compatibility and acceptance matrix (`--profile release`, clean commit) on every advertised tuple | Before REL1 and release candidates; PO-directed |

- **Enforcement.** `.github/scripts/check_workflow_triggers.py` fails when a
  workflow job launches acceptance scenarios on push or pull request. It
  detects a virtual display, the acceptance runner beyond its unit tests,
  or a client game-test task, and accepts the job only with
  `if: github.event_name == 'workflow_dispatch'`. Headless server GameTests
  need neither a display nor an EULA fixture and stay in Quick.
- **Traceability.** `results.json` records the commit and whether the
  tracked tree was dirty, the profile, every input's SHA-256 (compared with
  `dist/`) and the graphics devices Minecraft reported. Software
  rasterizers are flagged. The release profile refuses a dirty tree.
- **Unchanged restrictions.** Silent audio by default, autonomous input and
  assertions, screenshots, JSON and JUnit reports, the instance gate, the
  30 FPS cap and timeouts, HDMI-A-1 placement, PO-only EULA fixtures, and
  explicit PASS, FAIL, BLOCKED and NOT_APPLICABLE verdicts with BLOCKED never
  passing.
- **Release requirements are not weakened.** The Windows graphical blocker
  and every partial or unmigrated case stay open. A hosted job not running
  on push does not remove a release criterion: AC-10 and AC-11 still need
  their Linux and Windows evidence, whether local, owned or dispatched.

## Immutable acceptance artifacts [Approved 2026-12-12, PO, MV2.2]

Immutable acceptance artifact copies are mandatory for every runtime
test. Before the first game or LAN case, the runner copies each verified
production JAR of the target (client, Unified Server Fabric and, on 26.3,
Unified Server Paper) into the run directory, makes it read-only and
records its SHA-256. Gradle receives the copies
(`-Punified.acceptance.clientJar`, `serverJar`, `paperJar`) and never
rebuilds them for the game. A phase that reports any of those files with
other bytes fails. MV2.1 introduced this for the 26.4 client; MV2.2
extends it to both targets and to the server companions
([runner guide](../../tests/acceptance/README.md#mv22-server-port-and-immutable-artifacts)).

## Parallel acceptance on the desktop [Approved 2026-12-13, PO]

> **Superseded in part by AT4 (2026-12-14).** The fixed two-scenario
> limit is replaced by the resource governor (see the AT4 section below);
> isolation, builds, verdicts and fallback below are unchanged.

The PO authorized up to two independent acceptance scenarios running
concurrently on the desktop (`desktop-brener`). The runner implements it
(`tests/acceptance/runner.py`: `concurrency_limit`, `resources`,
`compatible`, `schedule`, `prepare_builds`, `ScenarioSlot`):

- **Limit.** Two concurrent scenarios on `desktop-brener` (Linux, outside
  CI); one everywhere else (laptop, any host with `CI` or
  `GITHUB_ACTIONS`, Windows). `--jobs N` can only lower it. Machine-wide
  scenario slots (flock files in `$XDG_RUNTIME_DIR/unified-acceptance-slots-<user>/`,
  released by the OS if a runner dies) keep several runner processes
  together within the limit.
- **Instances.** The existing machine-wide instance gate still allows at
  most three Minecraft instances across all tools; a multiplayer scenario
  holds as many instance slots as it launches. FPS cap, silent audio,
  hardware rendering and `HDMI-A-1` placement are unchanged per client.
- **Isolation.** Each scenario has its own temporary profile (world,
  options, configuration, logs) and evidence folder. Two scenarios never
  overlap when they share a fixture, the network server ports (every
  dedicated-TCP and LAN case holds one token, so two game servers never
  listen at once), or a Gradle launch task. Portability, client probes,
  server spikes, LAN, EULA and timeout probes run alone.
- **Builds.** Before concurrent launches, one sequential prepare build per
  argument set runs every launch task's dependencies (`-x <task>`), so the
  launches find their outputs up to date and write nothing. Artifacts are
  the run's frozen, SHA-256-verified copies (MV2.2); rebuilding `dist/`
  during a run never changes what a running game loaded.
- **Verdicts.** Each scenario keeps its own timeout, process-group cleanup
  and PASS, FAIL, BLOCKED or NOT_APPLICABLE verdict; a runner error in one
  scenario is that scenario's FAIL. Reports keep the manifest order.
- **Fallback.** If the prepare build fails, or the host or platform cannot
  guarantee isolation, the run is sequential; the runner prints the reason
  (`Concurrency: N (...)`).

Runner tests (`test_runner.py`, `ParallelAcceptanceTest`) cover the limits
per host and CI, fixture, port and task isolation, the scheduler's peak,
the sequential fallback, a crashed scenario's verdict and slot release.

## AT4: Fast Acceptance, resource governor and background isolation [Implemented 2026-12-14, awaiting PO review]

> **Status update (2026-12-14).** The PO accepted AT4 and decided
> Q-AT4-1 to Q-AT4-3 in the AT4.1 brief. Superseded in part by
> [AT4.1](#at41-direct-launch-six-instance-ceiling-and-bug-ti-01-2026-12-14):
> the instance ceiling on the validated desktop is six (not three),
> direct Gradle game tests go through admission, Fast launches games
> without a Gradle process per launch, and a case never admitted is
> `BLOCKED_RESOURCES` (not `RESOURCE_INTERRUPTED`). The text below is the
> AT4 record as written; the heading keeps its anchor for existing links.

The AT4 brief (PO, 2026-12-14) asked for faster autonomous testing that
does not interfere with the PO's desktop use or gaming. AT4 is test
infrastructure only: no product code, no benchmarks, and no change to the
Quick, Acceptance or Release profiles. Commands are in the
[runner guide](../../tests/acceptance/README.md#fast-acceptance-at4).

### Background execution (focus isolation)

- **Problem, verified 2026-12-14.**
  - On KWin 6.8 under Wayland, every test window was activated when it mapped. A KWin monitor script logged `activated pid=<game>`.
  - The FR1 placement script gave focus back only afterwards, so the game briefly owned the keyboard.
  - SDL3's activation hints alone did not help: neither on Wayland, nor on X11, where SDL still advertises `WM_TAKE_FOCUS`.
- **Solution: least invasive, process-scoped, verified.** The test-only
  mod `tests/background-window` is put on the classpath of every automated
  Fabric client run (root `build.gradle.kts`, `backgroundWindow`), and on
  packaged Fabric launches through `mclaunch.py` with `fabric.addMods`.
  - It creates the window hidden and `SDL_WINDOW_NOT_FOCUSABLE`.
  - It sets the EWMH property `_NET_WM_USER_TIME = 0` ("do not activate when mapped") through the libX11 that SDL already loaded, using Java's FFM API.
  - Then it shows the window.
  - The run forces SDL's X11 driver (Xwayland) with EGL (`SDL_VIDEO_FORCE_EGL=1`). Without EGL, 26.3's OpenGL backend failed to load on X11 and fell back to Vulkan.
- **Result.** Windows are mapped but never activated, while renderers stay
  unchanged on hardware: 26.3 OpenGL on Mesa (as on Wayland before AT4);
  26.4 Vulkan on RADV (as before). Placement on `HDMI-A-1` still works.
  Fabric's client game tests already drop real input (`SDLEventHandlerMixin`),
  and the window never holds the keyboard or grabs the mouse.
- **Nothing global changes.** No KWin, Plasma, shortcut, input, audio or
  power setting is touched. The mixin's injections are required, so a
  target whose window creation changed fails at startup instead of
  silently stealing focus.
- **Verification on every run.** The runner loads a focus-guard KWin
  script that logs window additions and activations to the user journal.
  After each case its own game PIDs must have been mapped and **never**
  activated. A violation turns a PASS into a FAIL, and the evidence is in
  `focus.txt`.
- **Refusal.** On a desktop session without KWin scripting or the
  journal, graphical cases are BLOCKED. NeoForge client probes are also
  BLOCKED, because the mixin is Fabric-only. `--visible` is the explicit
  debugging mode and never the default. CI and display-less hosts have no
  user focus to protect.

### Resource governor

`tests/packaged/governor.py` is shared by the runner and `mclaunch.py`.
The instance gate (at most 3 Minecraft instances, slot files) stays
underneath as the hard ceiling.

- **Telemetry** from Linux only, with no new packages:
  - CPU count and utilization;
  - `MemAvailable`;
  - PSI for CPU, memory and I/O;
  - swap activity (ignored when every swap device is zram: compressed RAM, not disk; Verified on this host);
  - amdgpu `gpu_busy_percent` and VRAM.
  - Missing values are conservative: one graphical instance, or one scenario.
- **Admission.**
  - Costs per instance kind: a client starts at 2 cores, 3 GiB RAM, 15 % GPU and 1 GiB VRAM; a server at 1.5 cores and 2 GiB.
  - Costs are raised from measured peaks of ordinary runs, bounded to 1–2× the floor.
  - The PO's reserve is never offered: 30 % of the cores (at least 4), 25 % of RAM (at least 8 GiB), 40 % of the GPU and 30 % of VRAM.
  - **The PO's laptop (`laptop-brener`, PO brief 2027-01-01)** admits by resources too, on mains power only, up to three
    instances. It keeps 15 % of the cores (at least 2), 20 % of RAM (at least 5 GiB), 20 % of the GPU and 30 % of VRAM:
    two clients and a server need 10 GiB there, and the 8 GiB reserve left 9.7. On battery it is sequential with the full
    reserve. Costs and pressure limits are the same everywhere.
  - **GitHub-hosted runners keep no such reserve (SC9-CI, 2026-12-22):** see [below](#github-hosted-runners-sc9-ci-2026-12-22).
  - Reservations are flock-held files in `$XDG_RUNTIME_DIR/unified-governor-<user>/`, so every runner and launcher sees the others. Reservations still starting count against RAM and VRAM until their process has allocated.
- **Pressure.**
  - NORMAL → HIGH (no admission) → CRITICAL (memory PSI ≥ 40 % or under 2 GiB available).
  - Leaving HIGH needs 10 s of calm (hysteresis).
  - On CRITICAL the runner stops only its owned process groups and reports those cases as `RESOURCE_INTERRUPTED` (neither PASS nor a product FAIL; the run exits non-zero). The queue continues when pressure is NORMAL again.
  - A case not admitted within 30 minutes is also `RESOURCE_INTERRUPTED`.
- **Priority.** Owned launches run under `nice -n 10`, in their own
  session, whose scheduler autogroup is set to nice 10. Running scenarios
  are never suspended or throttled; no other process is touched.
- **Host policy.**
  - The validated desktop (`desktop-brener`) uses adaptive admission up to the existing ceiling of 3 instances.
  - Laptops (a battery), CI, Windows and unknown hosts stay sequential.
  - `--jobs` only lowers the limit.
  - **The ceiling was not raised.** AT4 evidence supports admission at 3; raising it needs the PO.

### Fast Acceptance profile

`--profile fast` selects feature scenarios from `cases.json` `fast`. It
takes the features named with `--feature`, or those the current changes
touch with `--changed`, or every feature; plus the regressions.

- **Two environments.** Each selected case runs in the **optimized**
  environment, with the pinned mods of `tests/acceptance/optimization-mods.json`
  (verified by SHA-256 and SHA-512, cached outside the repository, fetched
  only with `--online`, never substituted). A few cases also run as a
  **baseline** without optimization mods. Dedicated TCP runs baseline only.
- **Options.**
  - Fast writes render distance 2 and simulation distance 5, the minimums 26.3 accepts (`Options` bytecode). A case can override them with `fast_options`.
  - The 30 FPS cap, 20 TPS (no tick sprint or skipped waits), silent audio, screenshots, frozen artifacts and verdicts are unchanged.
  - Worlds stay Fabric's consistent flat test worlds; the PO's dedicated fixtures are unchanged.
- **Not release qualification.** Acceptance and Release remain the formal
  gates, and the advertised compatibility matrix and benchmarks stay
  deferred.

**Optimization mods (Modrinth, verified 2026-12-14):**

| Mod | 26.3 | 26.4 | License |
| --- | --- | --- | --- |
| Sodium | 0.9.4 | 0.9.4 | Polyform Shield 1.0.0 |
| Lithium | 0.26.6 | 0.27.0 | LGPL-3.0-only |
| FerriteCore | 9.0.0 | 9.0.0 | MIT |
| ImmediatelyFast | 1.17.2 | 1.18.0 | LGPL-3.0-or-later |
| Entity Culling | 1.12.3 | 1.12.3 | tr7zw Protective License |

Evaluated and not included:

- **ModernFix:** no 26.3 or 26.4 Fabric build.
- **C2ME:** alpha builds only, plus CPU-contention and determinism risk.
- **Dynamic FPS:** it would break test timing.

The mods are local test dependencies, downloaded from the official CDN
and never redistributed. The PO should still confirm that test-only use
of the two non-OSI-licensed mods is acceptable (open question Q-AT4-2).

### Build and startup

SC9.3.1 is unchanged: one prepare build, then launches that write
nothing, using frozen artifacts. The background mod and the optimization
mods are inputs of that prepare build. Asset and dependency caches are
the shared Gradle and Loom caches. Every scenario keeps its own temporary
profile. Restart and persistence cases keep their phases.

Investigated but not implemented:

- **Grouping compatible scenarios in one JVM:** it needs a verified reset contract between scenarios.
- **Launching the game without a Gradle JVM per launch:** each launch tree's measured RSS includes a Gradle launcher.

Both are proposals for the PO (Q-AT4-3).

### AT4 validation (desktop, 2026-12-14)

These are functional runs, not benchmarks; the timings are test-infrastructure diagnostics only.

| Run | Target | Scenarios | Verdicts | Wall | Peak concurrency |
| --- | --- | --- | --- | --- | --- |
| `run-u31pm2a_` | 26.3, every feature | 11 | 10 PASS, 1 FAIL (`AT2-SETTINGS`, see below) | 369 s | 3 scenarios / 3 instances, 42 admission waits |
| `run-lgwpkpa7` | 26.4, every client feature | 9 | 9 PASS | 382 s | 3 / 3, 58 waits |
| `run-wunj01u1` | 26.4, server feature | 4 | 4 PASS (integrated companion, dedicated TCP with a real server JVM) | 191 s | 2 / 3, 24 waits |

**Focus.** In every case the test window was mapped and never
activated: 24 of 24 cases, including the dedicated-TCP client and
`AT2-SETTINGS`' restart phase.

**Renderers.** 26.3 used OpenGL (Mesa) and 26.4 used Vulkan (RADV), both
on hardware.

**Tick health.** One "Can't keep up" warning in each Inventory Search
run (world start), no sustained overload.

**Peak RSS** per launch tree, Gradle launcher included: 2.3–3.4 GiB for
clients, 3.8 GiB for dedicated TCP (client and server).

**Optimized versus baseline.** On these short scenarios the optimized
variant was not faster: `AT1-SETTINGS` took 29.6 s versus 25.4 s, and
`AT2-SHULKER` 44.8 s versus 46.7 s. Most of the time goes to JVM, Gradle
and game startup, which these mods do not shorten.

**AT2-SETTINGS.**
- Earlier failure, reproduced in visible Wayland mode without
  optimization mods, so not caused by AT4: SA2's extra Inventory row left
  the experimental Inventory Tabs row clipped below the sidebar, and the
  test clicked the footer button drawn there.
- AT4 fixed the test only (`SettingsWorkspaceGameTest.aboveFooter`). It
  passes in plain, optimized 26.3 and optimized 26.4 runs.

**Unit tests:**
- `tests/acceptance/test_at4.py`: instance accounting, focus evidence, mod verification, Fast selection, tick health.
- `tests/packaged/test_governor.py`: admission under CPU, RAM, GPU and VRAM capacities, external load, missing telemetry, hysteresis, cross-process reservations, a killed holder, bounded costs (since AT4.2 independent of test JVMs that happen to be running).
- `test_runner.py`: dynamic queue, a never-admitted case, critical-pressure stop of an owned process group.

### Remaining limitations

- **Focus isolation** is verified on Linux/KWin with Fabric only.
  NeoForge probes and Windows interactive hosts are BLOCKED unless run
  with `--visible`.
- **GPU telemetry** reads amdgpu sysfs. Other drivers fall back to one
  graphical instance.
- **Direct `./gradlew runGameTest…` runs** get background isolation and
  the instance gate, but not admission. Agents use the runner.
- **Not measured:** the effect on the PO's own game while tests run (the
  brief promises no zero impact). A manual check is in the QA backlog
  (AT4-01).
p='docs/architecture/autonomous-acceptance.md'
s=open(p).read()
head='## AT4: Fast Acceptance, resource governor and background isolation [Implemented 2026-12-14, awaiting PO review]\n'
note=head+'''
> **Status update (2026-12-14).** The PO accepted AT4 and decided
> Q-AT4-1 to Q-AT4-3 in the AT4.1 brief. Superseded in part by
> [AT4.1](#at41-direct-launch-six-instance-ceiling-and-bug-ti-01-2026-12-14):
> the instance ceiling on the validated desktop is six (not three),
> direct Gradle game tests go through admission, Fast launches games
> without a Gradle process per launch, and a case never admitted is
> `BLOCKED_RESOURCES` (not `RESOURCE_INTERRUPTED`). The text below is the
> AT4 record as written; the heading keeps its anchor for existing links.
'''
assert head in s
s=s.replace(head,note,1)
s=s.rstrip('\n')+'\n'+open('/dev/stdin').read()
open(p,'w').write(s)

## AT4.1: direct launch, six-instance ceiling and BUG-TI-01 (2026-12-14)

*Reconstructed 2026-12-16 (DOC-AT-01). The AT4.1 commit `b29df07` emptied
this file and `tests/acceptance/README.md` by accident. The text above this
section is the original from `5f756ff`, unchanged except for the status
note under the AT4 heading. This section was rebuilt from the
implementation (`b29df07`: `runner.py`, `governor.py`, root
`build.gradle.kts`, `tests/launch-capture`), the `AGENTS.md` and
`ROADMAP.md` changes in the same commit, and the acceptance evidence in
`build/acceptance/`. No AT4.1 prose from before the loss survives, so the
wording is new.*

**Status:** implemented 2026-12-14, awaiting PO review (see the
[roadmap](../../ROADMAP.md)). BUG-TI-01, delivered with it, is specified in
[Target Info §28](../qol/specifications/target-info-v1.md#28-bug-ti-01-target-info-and-the-player-list-implemented-2026-12-14).

### Decisions [Approved 2026-12-14, PO, AT4.1 brief]

- **Q-AT4-1: six-instance ceiling.** On the validated desktop
  (`desktop-brener`) the hard ceiling is six Minecraft JVMs. It is a
  ceiling, not a target: the resource governor's admission decides how
  many really run. Every other host keeps three.
- **Q-AT4-2: test-only optimization mods.** Sodium and Entity Culling may
  be used in tests only. They come from official downloads, are used under
  their licenses, and are never redistributed or put in production
  artifacts.
- **Q-AT4-3: launch overhead first.** Remove the extra Gradle process per
  game launch first. Grouping scenarios in one JVM is deferred.

### Instance ceiling and admission everywhere

- **Ceiling source.** `governor.py` `VALIDATED_HOSTS` gives
  `desktop-brener` a ceiling of 6; `DEFAULT_CEILING` is 3 for CI, Windows,
  laptops (a battery) and unknown hosts. `python3 tests/packaged/governor.py ceiling`
  prints the value. The root `build.gradle.kts` reads it once when the
  build is configured (bounded to 1–6) and falls back to 3 without
  `python3`. The instance gate (slot files) enforces it underneath.
- **Every Minecraft JVM counts.** Admission counts reserved instances plus
  marked test JVMs that no reservation covers
  (`-Dunified.test.instance=` or `-Dfabric.client.gametest`; for example a
  person's direct game test or a launch from an older checkout). Prism
  Launcher and unmarked games are never counted or touched.
- **Direct Gradle game tests are governed.** Before a Loom or ModDevGradle
  game task starts, `BeforeTestLaunch` runs
  `governor.py hold --owner <task> --client N --server N --root <pid>`.
  It prints `WAITING_RESOURCES (…)` while held back, starts the game after
  `ADMITTED`, and keeps the reservation until the game ends (the holder
  releases it when its input closes). A launch not admitted within
  30 minutes fails with `BLOCKED_RESOURCES` and is not started.
- **No double admission.** The runner reserves per scenario and sets
  `UNIFIED_GOVERNOR_RESERVED`; Gradle and `mclaunch.py` then skip their own
  admission. A benchmark still reserves every slot instead.
- **Build work yields too.** Prepare and capture builds started by the
  runner run under `nice -n 10`, like the games.

### Direct launch (no Gradle process per game)

- **Capture.** With `--launch direct` (the default for `--profile fast` on
  Linux) the runner first runs one capture build per distinct Gradle
  configuration, after the prepare build. `-Punified.acceptance.captureDir`
  makes every Loom game-test launch start with the test-only Java agent
  `tests/launch-capture`. The agent records the exact command, working
  directory and environment Gradle starts the game with (classpath, Loom
  arguments, fixtures, background window, frozen artifacts) and stops the
  JVM before the game starts. No game, slot, admission or window placement
  happens in a capture build.
- **Per-case values.** Variables Gradle reads while configuring a launch
  and that change per case (profile, OpenAL, server directory, case id) are
  captured as placeholders and substituted at launch. Files a task's own
  setup writes into the run directory (for example the settings-runtime
  `options.txt` seed) are captured too and copied in before each launch.
  Loom's per-task argument file is copied, because the next capture of the
  same task rewrites it.
- **Launch.** The runner starts the recorded command itself, with the same
  instance-gate slots (shared with Gradle through `mclaunch.py`), KWin
  placement on `HDMI-A-1`, owned-process supervision, timeout and cleanup
  as a Gradle launch.
- **Fallback.** A launch with no capture (a failed capture build, a task
  that is not a Loom game task, Windows) goes through Gradle; the runner
  prints why. `--launch gradle` forces Gradle launches.
- **Evidence.** Per case, `diagnostics.launchers` records `direct` or
  `gradle` for each phase. The run records `capture_builds` and
  `captured_launch_tasks`.

### Resource verdicts

| State | Meaning |
| --- | --- |
| `WAITING_RESOURCES` | Live state only, printed while a case awaits admission; never a final verdict |
| `BLOCKED_RESOURCES` | The admission deadline (30 minutes) expired; the case never started |
| `RESOURCE_INTERRUPTED` | The case started, then its owned processes were stopped under critical host pressure |

None of these is a PASS or a product FAIL. None is rerun automatically,
and a run that contains one exits non-zero. A case's functional timeout
starts only after admission.

### AT4.1 validation (desktop, 2026-12-14)

Functional runs, not benchmarks. Every run used policy "adaptive
admission up to 6 instances", the focus guard and background windows,
on the AT4.1 working tree before its commit (`5f756ff`, dirty).

| Run | Target | Scenarios | Verdicts | Launchers | Peak concurrency |
| --- | --- | --- | --- | --- | --- |
| `run-jgzu67di` | 26.3, `target_info` | 5 | 3 PASS, 2 FAIL (`TI-PLAYERLIST-TCP` optimized and baseline: "game assertion failed"; it passes in the two later runs) | direct, 5 capture builds | 1 scenario / 2 instances |
| `run-x6dsb65n` | 26.4, `target_info` | 5 | 5 PASS | direct, 5 capture builds | 2 / 2 |
| `run-gdiih_3v` | 26.3, every Fast feature then defined | 13 | 13 PASS (8 client, 2 integrated, 3 dedicated TCP) | direct for all 14 captured tasks, 7 capture builds | 3 / 3, 762 s wall |

The instance peaks stayed at three or fewer: admission, not the
ceiling, limited concurrency on these runs. Direct launches have run every
Fast scenario since then (for example the Target Info Fast runs of
2026-12-16).

### Known limitations (current)

- **Direct launch** covers Loom (Fabric) game tasks on Linux. NeoForge
  probes, Windows and uncaptured tasks launch through Gradle.
- **Focus isolation** is verified on Linux/KWin with Fabric only (as in
  AT4). NeoForge client probes and Windows interactive hosts are BLOCKED
  unless run with `--visible`.
- **GPU telemetry** reads amdgpu sysfs; other drivers fall back to one
  graphical instance.
- **Six instances have not been reached.** The highest peak recorded in
  `build/acceptance/` is five concurrent instances (`run-vd7zc9za`,
  2026-12-16); the ceiling is approved, but no run has needed it yet.
- **Scenario grouping** in one JVM is deferred (Q-AT4-3).
- **The effect on the PO's own game** while tests run is still not
  measured; the manual check AT4-01 stays in the QA backlog.

## GitHub-hosted runners (SC9-CI, 2026-12-22)

**Symptom.** Every `server` workflow run after AT4.1 failed (BL-SC9). The
"Server game tests" step ended at its 30-minute task timeout. The last
green run was 49377814651 (`682a989`, 2026-12-14).

**Cause: test infrastructure, not the product or a test.** The game never
started. AT4.1 (`b29df07`) sent direct Gradle launches through the
resource governor, which subtracts the PO's desktop reserve: 30 % of the
cores, **at least 4**. GitHub's `ubuntu-24.04` runner has 4 cores. Nothing
was left, a server needs 1.5, and waiting could never help. The governor
gives up after 30 minutes, but the task timeout started earlier and fired
first, so the step reported a timeout instead of `BLOCKED_RESOURCES`.

**Evidence.**

- All 17 failed runs were classified from their logs. 16 show only
  `WAITING_RESOURCES (CPU: … cores free after the PO's reserve, 1.5
  needed)`, 403 to 651 times each, then the timeout, with no Minecraft
  start. The first one (49411281085, `5f756ff`) is a different,
  already corrected failure: a configuration-cache error in
  `:tests:background-window:compileJava`.
- Reproduced on the desktop with the runner's environment and
  `python3 -X cpu_count=4`: refused until the deadline. With 16 CPUs:
  admitted.

**Correction.** The timeout, the tests and the workflow's steps are
unchanged.

- A GitHub-**hosted** runner (`GITHUB_ACTIONS=true` and
  `RUNNER_ENVIRONMENT=github-hosted`) is a disposable machine with nobody's
  foreground work to protect, so the reserve is zero there. Costs,
  pressure, one scenario at a time and the instance ceiling still apply.
- Every other host keeps the PO's reserve, including self-hosted runners
  and a desktop shell that sets `CI`.
- A launch that a host can **never** admit, even when idle, is now
  `BLOCKED_RESOURCES` at once, with the reason, in direct Gradle launches
  and `mclaunch.py`. A busy host still waits.
- `server.yml` also runs when `tests/packaged/governor.py` changes.

Validated locally with 52 of 52 server game tests on 26.3 and on 26.4, and
with the governor's unit tests. The hosted
run is recorded in the [backlog](../development/technical-backlog.md#a13-enhanced-debug-remaining-items).

## AT4.2: acceptance observability and progress tracking (2026-12-21)

**Status:** implemented 2026-12-21, awaiting PO review (PO brief AT4.2,
2026-12-21; registered 2026-12-20). Observability only: scheduling,
admission, the instance ceiling, the instance gate, focus isolation,
background windows and placement, direct launch, artifact freshness,
timeouts and verdict classification are unchanged. Usage:
[runner guide](../../tests/acceptance/README.md#progress-live-status-and-validation-plans-at42).

### Components

| File | Role |
| --- | --- |
| `tests/acceptance/progress.py` | Plan, tracker, live status record, history, ETA, terminal and line output (standard library only) |
| `tests/acceptance/runner.py` | Hooks: plan before any build, run and scenario phases, admission waits, `timing` per result, final record |
| `tests/acceptance/status.py` | Read-only inspection from another process; history import and display |
| `tests/acceptance/validation_plan.py` | Milestone validation plans across several invocations |
| `tests/acceptance/test_progress.py` | 48 deterministic tests (fake clocks, temporary directories, synthetic processes; no Minecraft) |

### Plan

Before the distribution build the runner resolves and prints the plan:
profile, suites, Fast features, Minecraft targets, every scenario (case,
environment, network, server, fixture), its Minecraft launches (each
restart phase and each LAN role is a launch; portability is six), its
client and server instances, the repetition count (1 per invocation;
repetitions belong to validation plans), the concurrency ceiling with the
governor's reason, and the preparation steps (distribution build and
`verifyDist`, test mods, focus guard, prepare build, capture builds).
Progress is computed from that list, never from an assumed count.
`--plan [text|json]` prints it with the history estimate and exits; it
builds, launches and records nothing.

### Phases and time

| Kind | Phases |
| --- | --- |
| Run | `distribution`, `test-mods`, `focus-guard`, `prepare-build`, `capture-build`, `scenarios`, `reporting` |
| Scenario (active) | `preparing` (profile, audio preflight, fixture), `startup` (JVM start until the first `Sound engine started`, or a dedicated server's `Done (` line), `gameplay`, `validation` (verdict, evidence, artifact and focus checks), `cleanup` (process-group stop) |
| Scenario (resource waits) | `admission` (governor refusals: `WAITING_RESOURCES`), `slot` (machine-wide scenario slot), `gate` (instance gate) |

Startup and gameplay are told apart from the launch log, read
incrementally every 2 s; a two-client scenario shows the latest phase
reported by either role. Wall-clock time (`time.wall_seconds`) is kept
apart from cumulative scenario time (`scenario_seconds`, the sum of
active times) and cumulative admission wait; `parallelism` is their
ratio over the scenario phase. A resource wait never counts as active
time, and the functional timeout still starts only after admission.
Each `results.json` entry gains `timing` (`active_seconds`, `waits`,
`phases`); `run` gains `invocation_wall_seconds`, `scenario_seconds`,
`admission_wait_seconds`, `phases` and `status`. The AT4 `wall_seconds`
keeps its meaning (the scenario phase).

### Live status record

`build/acceptance/run-*/status.json`, schema `unified.acceptance.status`
version 1. It is written to a temporary file in the same directory,
flushed, synced and renamed over the target (on Windows the rename is
retried briefly while a reader holds the file), on every change and at
least every 5 s (heartbeat). Readers never see a partial record. Main
fields:

| Field | Content |
| --- | --- |
| `run` | id, evidence directory, argv, profile, commit, dirty flag, start time, validation task |
| `process` | pid, host, boot id, start time in clock ticks (`/proc/<pid>/stat` field 22) |
| `updated_at`, `updated_epoch`, `heartbeat_seconds` | last write |
| `state`, `phase`, `phases` | `running`, `finished`, `interrupted` or `failed`; current and completed run phases |
| `plan` | the resolved plan |
| `progress` | total, completed, running, waiting, pending, stopped, percent, verdict counts |
| `scenarios[]` | state, phase and its duration, launch `i/n`, active seconds, waits, phases, waiting reason, verdict, history estimate |
| `resources` | reserved instances, live marked test JVMs, ceiling, peaks, admission refusals, pressure and its reasons |
| `time` | wall, cumulative scenario, cumulative admission wait, parallelism |
| `eta` | `low_seconds`, `high_seconds`, `confidence`, `basis`, `resource_wait`, unknown scenarios |
| `artifacts` | the run's frozen JARs and SHA-256 |
| `verdict` | exit code, counts, scenarios not run, `passed`, summary (final records only) |

`status.py` classifies a record: `finished`, `interrupted` and `failed`
as declared; `running` only when the writer is the same live process
(pid, start time and boot id all match, so a reused PID never passes) and
its heartbeat is under 45 s old; `stale` when that process is alive but
silent; `abandoned` when it is gone. A record from another host has
unknown liveness and is judged by its heartbeat alone. Scenarios still
running or waiting at the end are recorded as `stopped`, with the phase
they were in.

### Duration history

Local JSON lines in `$XDG_STATE_HOME/unified/acceptance/history.jsonl`
(default `~/.local/state/…`; `UNIFIED_ACCEPTANCE_HISTORY` overrides),
appended under a lock file, never in Git, never transmitted. One sample
per scenario that started: case, Minecraft target, environment, instance
counts, profile class (`fast` or `full`), launch mode, a 12-hex hash of
the case's manifest definition, verdict, active seconds, waits and phase
seconds, run id, commit and host. Preparation phases and each run's peak
concurrency are recorded too. Bounds: samples older than 120 days are
ignored, and past 5000 lines the file is compacted to the latest 30
samples per key. A torn line from a crashed writer is skipped.
`status.py history import` seeds it once from earlier `results.json`
files; imported samples have no definition hash and never reach `high`
confidence.

Only PASS samples estimate a duration. FAIL, BLOCKED,
`BLOCKED_RESOURCES` and `RESOURCE_INTERRUPTED` samples are kept with their
verdict and never used; a scenario that was never admitted records
nothing, and an interrupted runner records nothing for unfinished
scenarios. Matching levels: `exact` (same key and definition; `high`
with three or more samples, else `medium`), `comparable` (any profile
class or launch mode; `medium`), `related` (another environment or a
changed definition; `low`). The range is the median with the 20th and
90th percentiles; with five or more samples, values beyond three times or
below a third of the median are dropped; one sample gives
0.8×–1.3×, two to four give 0.9× the shortest to 1.15× the longest.

### Remaining-time estimate

The ETA is a range from a list-scheduling simulation in plan order:
running scenarios contribute their expected duration minus their active
time, pending ones their full range, and exclusive kinds take every
worker. The low bound uses the low durations and the optimistic
concurrency (the observed peak, or before any scenario started the
median peak of earlier runs on this host); the high bound uses the high
durations and the pessimistic concurrency (the observed average, or 1
before start). Remaining preparation phases are added from their
history. Rules:

- More than half the remaining scenarios without comparable successful
  history: **unavailable**, with the reason; nothing is invented.
- Some without history: estimated from the others' range, confidence
  `low`, listed in `unknown_scenarios`.
- A scenario past its longest comparable success: it may end any moment
  or hang until its timeout; remaining 0 to a quarter of its typical
  time, confidence `low`.
- Concurrency not yet observed: confidence at most `medium`; preparation
  partly unknown: `low`.
- No scenario can start now for resource reasons (waiting with nothing
  running, or pressure HIGH or CRITICAL): the range assumes resources
  free up now and `resource_wait` is `unknown`, shown as
  `+ unknown resource wait`.

### Validation plans

`validation_plan.py` keeps a plan in `build/validation/<name>/plan.json`
(local, atomic writes, a lock for concurrent `add`, `retry` and `block`
while `run` is active; `run` itself takes an exclusive lock). A task is a
command, a repetition count and optional `--after` dependencies; `run
--jobs N` runs ready tasks in parallel, repetitions of one task always in
sequence. Children run in their own session with a per-attempt log;
runner children get `UNIFIED_VALIDATION_LINK` and write their evidence
and status paths there, so the plan aggregates their scenario counts and
uses their live ETA. Attempt states: `passed`, `failed`, `blocked`
(BLOCKED, `BLOCKED_RESOURCES` or `RESOURCE_INTERRUPTED` without a FAIL,
or `block` by hand), `interrupted`, `running`, `queued` (an explicit
`retry`). Completed attempts are never rerun silently; an attempt whose
plan runner died becomes `interrupted` and the next `run` resumes it
(the whole command runs again). A signal stops children gracefully
(SIGTERM to their session; SIGKILL only after 180 s). The remaining time
per pending repetition comes from that task's passed attempts, else the
runner's own `--plan json` estimate taken when the task was added; tasks
without either are listed, never guessed. Plans count tasks and
repetitions, runs count scenarios, and neither estimates implementation
work.

### AT4.2 validation (desktop, 2026-12-21)

Functional runs on `desktop-brener` (policy "adaptive admission up to 6
instances", focus guard, background windows on `HDMI-A-1`, direct
launch); not benchmarks. Sources: `run-rmfelogg` ran `be91a13` with the
AT4.2 code not yet committed (committed in `d89d131` and `67a7e5c`);
`run-nghx5fhg` and `run-nbncdppm` ran the clean `d8a13b6`; the
interruption runs ran `d8a13b6` with the fix not yet committed
(committed as `f90467b`).

| Run | Selection | Result | Observed |
| --- | --- | --- | --- |
| `run-rmfelogg` | 26.3 Fast `settings`, live block under a pseudo-terminal (`script`) | 3 PASS | 345 in-place redraws; 2 scenarios at once; wall 2m40s, cumulative 2m53s; first ETA `2m13s-3m06s (low)` |
| `run-nghx5fhg` | 26.3 Fast `zoom`, `effect_hud`, `shulker_preview`, `keyboard_map` (11 scenarios), task `fast-26.3` of plan `at42-demo` | 11 PASS | 4 in gameplay at once while up to 6 waited ("CPU: 0.5 cores free after the PO's reserve, 2.7 needed"), 118 refusals, 7m25s cumulative admission wait; wall 3m06s, cumulative 9m23s |
| `run-nbncdppm` | 26.4 Fast `shulker_preview`, `zoom` (6 scenarios), task `fast-26.4` | 6 PASS | 3 at once; wall 2m01s; first ETA `41s-3m52s (low)` |
| `run-66c3ukrf` | 26.3 `AT2-ZOOM`, SIGTERM during gameplay (before the fix) | `interrupted`, exit 130 | the game kept running after the runner exited (see below) |
| `run-_cauuw3m` | 26.3 `AT2-SETTINGS`, SIGTERM during gameplay (after the fix) | `interrupted`, exit 130, `STOP AT2-SETTINGS` | no test JVM and no reservation left |
| `run-y2g_6xn6` | 26.3 `AT1-SETTINGS`, SIGKILL during `distribution` | classified `abandoned` at once | its Gradle distribution build finished on its own; no game had started |

- **Live inspection** from a separate process (`status.py show --json`
  every 5 s) followed `run-nghx5fhg` through capture builds, startup,
  gameplay, admission waits and completion without affecting it.
- **ETA.** `run-nghx5fhg` started at `4-12 min (low)` (concurrency not
  yet observed; the prior was the earlier run's peak of 2) and finished
  in 3m06s, below the range. After one minute it read `1m46s-2m18s
  (medium)` with 2m06s actually left, and it converged from there. The
  other two first estimates contained the actual time.
- **Focus.** All 20 completed scenarios: windows mapped, never activated;
  monitor working before and after every case.
- **Plan `at42-demo`:** four tasks (acceptance unit tests, packaged unit
  tests, the two Fast runs) passed in sequence; 17 scenario PASS
  aggregated; 5m48s wall.
- **Cleanup:** after every run, no marked test JVM and no governor
  reservation remained.

**Interruption finding (fixed, `fix:` commit).** With scenarios in worker
threads, a SIGTERM or Ctrl+C reached only the main thread; the runner
exited and a game in gameplay kept running, re-parented to the user's
service manager, until it ended by itself (`run-66c3ukrf`) or the gate
reaped it on a later launch. An interrupted run now stops every owned
launch's process group and waits, bounded, until none is left; the
scenario ends as "run interrupted", as it already did on single-scenario
hosts.

**Governor unit tests.** `test_reservations_are_machine_wide_and_released_on_exit`
and `test_hold_admits_holds_and_releases` counted the machine's real
marked test JVMs, so they failed while a real run held games (reproduced
with one synthetic marked process). The `Governor` takes an optional JVM
list; production still scans `/proc`, the tests pass a fixed list, and a
new test shows injected JVMs still count against the ceiling.

### Known limitations (AT4.2)

- **Early estimates are wide or conservative** until the run's own
  concurrency is observed, and `low` until each preparation phase has
  history; a run's peak concurrency varies with the host's free CPU and
  GPU. Estimates for scenarios with no successful history on this machine
  are unavailable.
- **History is per machine.** Samples imported from evidence older than
  AT4.2 carry no definition hash (at most `medium`).
- **Phase detection** depends on two log lines; a game that never prints
  them stays in `startup` until it exits. A two-client scenario shows one
  phase for both roles.
- **`instances_reserved` in a final interrupted record** may still count
  the reservation of a scenario that was stopping; the OS releases it with
  the runner.
- **SIGKILL** cannot be handled: the record becomes `abandoned` and a
  child build or game of that runner keeps running until it ends or the
  gate reaps it, as before AT4.2.
- **Windows:** liveness uses the process exit code (no PID-reuse check),
  output defaults to lines; the Windows lane (`workflow_dispatch` only)
  was not run for AT4.2.
- **The live block** needs an ANSI terminal; `--progress lines` is the
  fallback.

## Laptop and NeoForge additions (2026-12-24)

- **Integrated GPUs.** The governor read only the small memory carve-out of an
  integrated GPU and so refused every client on the PO's laptop. When the
  carve-out is below one client's cost, the governor now counts it together
  with the system memory the GPU can take, and charges that demand as RAM
  too. The desktop's policy and limits are unchanged.
- **Failed games.** A Gradle game launch releases its slot and its reservation
  when its task ends; after a failed game, when the next one of that build starts.
- **Packaged NeoForge.** NeoForge cannot add a mod from the command line, so
  `tests/packaged/mclaunch.py` accepts a NeoForge instance only when a JAR in
  its `mods/` folder declares and contains the background-window Mixin.
  Otherwise it still refuses to open a window.
