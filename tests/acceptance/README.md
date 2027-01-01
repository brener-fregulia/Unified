# Autonomous acceptance (AT1, AT2 and AT3)

Run from the repository root with Python 3.10+ and a Java 25 toolchain.
By default the runner uses the existing local Gradle and Minecraft caches.
Use `--online` to allow Gradle resolution and fetching the pinned Mojang
OpenAL native archive when it is missing. The graphical cases require
Linux x64 with a display or Windows x64 with an interactive graphics
session. The PO's KWin default is HDMI-A-1. Use `--window-output none` on
isolated displays and Windows.

```sh
python3 tests/acceptance/runner.py --suite at2
python3 tests/acceptance/runner.py AT1-SETTINGS AT1-SOUND AT2-SETTINGS
python3 tests/acceptance/runner.py --verify-probes --suite at1
python3 -m unittest discover -s tests/acceptance
```

`--suite at2` includes the positive AT1 cases, current-version feature
fixtures and the production-JAR Mod Menu scenario. `--suite ci` selects
a smaller set. The default with no selector retains the AT1 suite. A
restart case reuses its isolated profile and requires a fresh verdict and
framebuffer from each process. Each launch phase's evidence has its own
directory.

The normal command returns nonzero for FAIL or BLOCKED. `--verify-probes`
checks the five expected infrastructure-proof outcomes and leaves their raw
verdicts intact in `results.json` and `junit.xml`. The controlled assertion
and timeout remain FAIL and appear as JUnit failures. When a PO fixture
exists, the EULA probe reports NOT_APPLICABLE for dedicated execution, and
the original missing-fixture proof should be run on a worker where no fixture
exists. No AT1 scenario starts a dedicated server.

Reports and evidence are written to `build/acceptance/run-*/`. Each game runs
in a unique temporary module build directory, which is removed after copying
logs and screenshots. The runner supervises a private Linux process group,
including the single-use Gradle daemon and Minecraft, and terminates
remaining children on timeout, interruption or completion. On Windows
the bootstrap joins a kill-on-close Job Object before starting Gradle.
A per-user Windows mutex serializes runner-managed games across invocations.
Use the runner for Windows acceptance. The standalone Windows Gradle gate
only schedules launches within its own build. `--timeout`
sets the outer deadline in seconds, default 1800. The Gradle gate still limits
instances and writes the 30 FPS cap. Early startup failures and the synthetic
timeout have logs but can lack a framebuffer.

Audio preflight takes the exact platform x64 OpenAL 3.4.3 native from the local
Gradle cache and verifies its archive SHA-1 against the
[Mojang 26.3 launcher metadata](https://piston-meta.mojang.com/v1/packages/a49f7d618fe9028d0a983d6dc24c8194b0e5dfb7/26.3.json). The preflight creates an OpenAL null context and verifies the platform
name, either `No Output` or `OpenAL Soft on No Output`. The test profiles
leave spoken narration off while retaining accessibility subtitles.
Minecraft is pinned to the same extracted library, with
`ALSOFT_DRIVERS=null` and a profile-local config. The runner requires the
game's own confirmation of the null device for PASS. Sound Control enables
accessibility subtitles, observes the accessibility description of a played
event, and independently asserts actual OpenAL gain, looping behavior,
mute and restoration. Output is discarded after mixing. The existing automated Gradle and packaged
launchers also select null audio by default. AT1 performs the native and
in-game device checks for its formal graphical cases.
[OpenAL Soft backend configuration](https://github.com/kcat/openal-soft/blob/master/alsoftrc.sample).

The [AT2 coverage matrix](../../docs/qa/at2-acceptance-coverage.md) records
the per-case results and the fixtures still needed. A passing integrated
case provides evidence for that fixture. Dedicated-server cases remain AT3.

## Validation profiles (local-first) [PO direction, 2026-12-12]

| Profile | Contents | Where |
| --- | --- | --- |
| Quick | Compilation, unit tests, static checks, packaging verification, headless server GameTests | Every relevant push and pull request in GitHub Actions; locally before committing |
| Acceptance | Autonomous gameplay, graphical, packaged-runtime, LAN and TCP scenarios | Locally on the PO's desktop with hardware graphics; hosted adapters on demand |
| Release | The full applicable compatibility and acceptance matrix from a clean commit | Before REL1 and any release candidate, on every advertised tuple |

Quick, locally (narrow the Gradle tasks to the affected modules while
working):

```sh
./gradlew build collectJars verifyDistNegative      # compile, unit tests, packaging guard
python3 -m unittest discover -s tests/acceptance    # runner result handling
python3 -I tests/packaged/test_gate.py              # instance gate
python3 .github/scripts/check_workflow_triggers.py  # workflow trigger matrix
git diff --check
```

Acceptance, locally:

```sh
python3 tests/acceptance/runner.py --profile acceptance             # every AT2 and AT3 case
python3 tests/acceptance/runner.py --online --profile acceptance    # also fetch Paper, LuckPerms, natives
python3 tests/acceptance/runner.py --verify-probes AT1-FAILURE AT1-EULA AT1-TIMEOUT   # after runner changes
```

`--profile release` selects the same cases and refuses to start unless
the tracked working tree is clean, so every verdict names one commit.
Release acceptance also needs every advertised Minecraft, loader and
platform tuple. Only 26.3 Fabric and Paper exist today, so the current
profile is necessary but not sufficient for REL1. Any FAIL, BLOCKED or
unexecuted case keeps a profile from passing, and the exit code is
nonzero.

`results.json` records `source` (commit and whether the tracked tree was
dirty), `profile`, the SHA-256 of every input and, per case, the graphics
`renderers` Minecraft reported. Mesa llvmpipe and other software
rasterizers are flagged and the console prints a note. A software-rendered
run is valid evidence for a functional case, but local hardware graphics
are preferred. Every restriction still applies: silent audio, the instance
gate, 30 FPS, timeouts, HDMI-A-1 placement and the EULA fixtures.

## Hosted adapters (on demand)

The client workflow's acceptance jobs run only from `workflow_dispatch`:
Actions, *client*, *Run workflow*, or `gh workflow run client.yml --ref main`.
Pushes and pull requests run only its Quick build job, including the runner
unit tests. The Linux job runs the CI suite and `--suite at3-ci` (the
integrated-server network cases with the production client and Fabric
companion JARs) under Xvfb with Mesa software rendering, and uploads the
JSON, JUnit, log and screenshot evidence. The Windows job checks the runner
unit tests, the Job Object timeout probe and the graphical smoke, which
remains BLOCKED on hosted Windows. An inaccessible desktop or unavailable
renderer returns BLOCKED. Native preflight prevents a graphical launch when
only audible audio devices are available.

## AT3 network cases

```sh
python3 tests/acceptance/runner.py --suite at3-ci          # integrated cases, no EULA needed
python3 tests/acceptance/runner.py AT3-LAN                 # two clients: LAN host and guest
python3 tests/acceptance/runner.py --online AT3-FABRIC-TCP AT3-FABRIC-NO-COMPANION AT3-FABRIC-VANILLA AT3-FABRIC-MULTIPLAYER
python3 tests/acceptance/runner.py --online AT3-PAPER-TCP AT3-PAPER-VANILLA AT3-PAPER-LUCKPERMS
python3 tests/acceptance/runner.py --online --suite at3     # everything
```

Each result has a `network` (`integrated`, `lan`, `dedicated-tcp`; AT1
and AT2 report `client`). The runner prints the fixture status and
per-network counts. `results.json` (schema 2) adds `fixtures`, `networks`
and per-case `inputs` (SHA-256 of every production JAR, the pinned Paper
build and LuckPerms). Dedicated cases need a PO fixture, below. A missing
fixture, an unimplemented server adapter or an input that offline mode
cannot fetch is BLOCKED and never launches a game. The Paper JAR and
Paperclip cache (`tests/server-runtime/build/paper*`) and the Fabric
server install (`tests/server-runtime/build/fabric-server/`, from the
pinned Fabric installer 1.1.2, SHA-256 checked; the Mojang `server.jar`
SHA-1 checked) need `--online` once. LuckPerms needs `--online` on every run because it downloads its
libraries into the disposable fixture state.

The runner locks a fixture for one run and records its prior contents and
`eula.txt` SHA-256 under `build/acceptance-fixtures/`. It removes only what
the run created, and a changed `eula.txt` is a FAIL. Paper server logs are
copied into `server-logs/`. Since AT3.1 the AT3-FABRIC-TCP,
-NO-COMPANION and -VANILLA servers run in their own JVM with the fixture
as working directory (the client has a disposable profile); their logs
are copied the same way and also echoed into the client log. AT3-FABRIC-MULTIPLAYER
keeps the in-process endpoint, whose log is part of the client log.
Server JVMs run with `-Duser.language=en -Duser.country=US`, so console
replies do not depend on the desktop locale. The LAN case writes `host/` and `guest/` evidence. The
[architecture](../../docs/architecture/autonomous-acceptance.md#at3-dedicated-server-and-tcp-acceptance-implemented-by-the-at3-brief-2026-12-12)
lists every scenario and limitation.

## SA1 Shulker Access prototypes (development only)

```sh
python3 tests/acceptance/runner.py SA1-FABRIC                    # 26.3, integrated
python3 tests/acceptance/runner.py --minecraft 26.4 SA1-FABRIC   # 26.4, integrated
python3 tests/acceptance/runner.py SA1-PAPER                     # Paper 26.3 fixture (PO EULA)
```

Suite `sa1`, in no profile: evidence for the
[Shulker Access V1 specification](../../docs/qol/specifications/shulker-access-v1.md#14-sa1-runtime-evidence),
not formal acceptance. The prototypes live only in `tests/server-runtime`
(`sa1/`, `Sa1PaperScenario`, the `src/sa1paper` plugin built by
`:tests:server-runtime:sa1PaperJar`) and are never distributed.

## R4-S0 universal server spike (development only)

```sh
./gradlew -p spikes/multiloader :universal:server:universalJar
python3 tests/acceptance/runner.py --suite r4-s0   # R4S0-FABRIC, R4S0-NEOFORGE, R4S0-PAPER
```

Each case runs the R0.1 spike server JAR, byte for byte, alone on a
dedicated server in the platform's fixture through
`spikes/multiloader/universal/dedicated.py` (no client, network
`server-only`), and checks the spike report: own adapter only, clean
shutdown, Mixin verification on Fabric and NeoForge, PluginLoader
extraction and classloader isolation on Paper. The suite is evidence for
the [universal JAR discovery](../../docs/discovery/universal-jar-feasibility.md),
not acceptance, and no profile includes it. The NeoForge server install
(`spikes/multiloader/packaged/run/server-neoforge-install`) comes from
`java -jar neoforge-26.3.0.119-installer.jar --install-server <dir>`.

## R4-S1 universal Unified Server JAR

Since R4-S1 every companion case (AT3 Fabric and Paper dedicated, LuckPerms,
integrated companion) freezes **one** read-only copy of the verified
`dist/server/unified-server-<mc>.*.jar` and loads it for both the Fabric and
the Paper role, so the same bytes run on both platforms.
`--server-artifact fallback` selects the loader-specific fallbacks
(`unified-server-<mc>.*-fabric.jar`, `…-paper.jar`) instead. Since
Q-R4S1-3 the release profile includes `r4-s1`.

```sh
./gradlew collectJars
./gradlew --no-configuration-cache -Punified.mc=26.4 collectJars   # for R4S1-FABRIC-26.4 and the unvalidated-artifact step
python3 tests/acceptance/runner.py --suite r4-s1   # R4S1-FABRIC, R4S1-FABRIC-26.4, R4S1-PAPER
```

`tests/acceptance/universal_server.py` (no client, network `server-only`)
runs the universal production JAR alone on a dedicated server in the PO's
fixture, with a class-load log. Fabric: own adapter only, no Paper class
loaded, companion enabled, clean exit. Paper, in one fixture: cold start
(one verified extraction), warm start (reuse, file untouched), truncated
and same-size corrupt cache repaired, a tampered nested library refused
before the cache changes, the 26.4 artifact refused as not validated on
Paper 26.3, a final reuse; on every start no Fabric, NeoForge, Forge,
Mixin or companion-core class loaded, the protocol loaded from the
verified cache, clean exit. The suite is part of the release profile only
([server companion §22](../../docs/architecture/unified-server-companion.md#22-r4-s1-universal-unified-server-jar-2026-12-14)).

## One-time EULA setup for the PO

1. Read the [Minecraft EULA](https://www.minecraft.net/en-us/eula). Proceed
   only if you agree and authorize the isolated test fixtures below. The
   same authorization covers the Paper fixture, which runs Paper 26.3
   build 273 and, for one case, LuckPerms 5.5.95.
2. In your test runner account, manually create each directory you
   authorize, with one file `eula.txt` containing the single line
   `eula=true`. Use real paths (no symlinks) and put nothing else there.
   Leave any personal server or game profile alone.

   | Fixture ID | Directory | Cases |
   | --- | --- | --- |
   | `fabric-26.3` | `~/.local/share/unified/acceptance/eula/fabric-26.3/` | AT1-EULA, AT3-FABRIC-*, R4S0-FABRIC |
   | `paper-26.3` | `~/.local/share/unified/acceptance/eula/paper-26.3/` | AT3-PAPER-*, R4S0-PAPER |
   | `paper-26.2`, `paper-26.1.2` | the same folder, by that name | AT3-PAPER-TCP with `--minecraft 26.2` or `26.1.2` |
   | `paper-1.21.11`, and the other Paper versions listed below | the same folder, by that name | AT3-PAPER-TCP with `--minecraft` and that version |
   | `fabric-26.4` | `~/.local/share/unified/acceptance/eula/fabric-26.4/` | AT3-FABRIC-* with `--minecraft 26.4` (MV2.2: Minecraft 26.4, Fabric Loader 0.20.1, Fabric API 0.169.3+26.4) |
   | `fabric-1.21.11` | `~/.local/share/unified/acceptance/eula/fabric-1.21.11/` | The dedicated Fabric cases with `--minecraft 1.21.11` (AT3-FABRIC-*, TI-PLAYERLIST-TCP, CA-TCP, SA3-TCP, SA34-VANILLA) |
   | `neoforge-26.3` | `~/.local/share/unified/acceptance/eula/neoforge-26.3/` | AT3-NEOFORGE-TCP, R4S0-NEOFORGE |
   | `forge-26.3` | `~/.local/share/unified/acceptance/eula/forge-26.3/` | AT3-FORGE-TCP |

   Minecraft 1.21.x needs a Java 21 JDK: set `UNIFIED_JDK_21` to its folder
   (Gradle also finds `JAVA_HOME_21_X64`). Its cases run the `-fabric` client JAR.

   For example, after reading the EULA, run
   `mkdir -p ~/.local/share/unified/acceptance/eula/fabric-26.3 && printf 'eula=true\n' > ~/.local/share/unified/acceptance/eula/fabric-26.3/eula.txt`
   yourself, and the same for `paper-26.3`. For the 26.4 dedicated cases
   (MV2.2), the same with `fabric-26.4`:
   `mkdir -p ~/.local/share/unified/acceptance/eula/fabric-26.4 && printf 'eula=true\n' > ~/.local/share/unified/acceptance/eula/fabric-26.4/eula.txt`.
   Fixtures belong to one computer. To authorize several at once, after reading
   the EULA (the PO did this on the laptop on 2026-12-25):

   ```sh
   for id in neoforge-26.3 forge-26.3 paper-26.3; do
     mkdir -p ~/.local/share/unified/acceptance/eula/$id
     printf 'eula=true\n' > ~/.local/share/unified/acceptance/eula/$id/eula.txt
   done
   ```

   **State on the desktop, 2026-12-30.** The PO has created every Fabric and
   Paper fixture. Each `fabric-<version>` runs the dedicated Fabric cases of its
   version (the list in the `fabric-1.21.11` row), each `paper-<version>` runs
   AT3-PAPER-TCP on the pinned stable Paper build, all with
   `python3 tests/acceptance/runner.py --minecraft <version> --online --suite at3`.

   **Missing fixtures.** Only NeoForge and Forge servers outside 26.3:

   | Fixtures | What they allow |
   | --- | --- |
   | `neoforge-<version>` for 1.21, 1.21.1, 1.21.2, 1.21.3, 1.21.4, 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.4, 26.4.1 | AT3-NEOFORGE-TCP: a Fabric client on a real NeoForge server with the companion |
   | `forge-<version>` for the same versions without 1.21.2 (Forge has no release for it) | AT3-FORGE-TCP, the same on a real Forge server |

   Only the PO may run this, after reading the
   [Minecraft EULA](https://www.minecraft.net/en-us/eula) and agreeing to it. It
   leaves existing fixtures alone:

   ```sh
   cd ~/.local/share/unified/acceptance/eula && for id in \
     neoforge-{1.21,1.21.1,1.21.2,1.21.3,1.21.4,1.21.5,1.21.6,1.21.7,1.21.8,1.21.9,1.21.10,1.21.11,26.1,26.1.1,26.1.2,26.2,26.4,26.4.1} \
     forge-{1.21,1.21.1,1.21.3,1.21.4,1.21.5,1.21.6,1.21.7,1.21.8,1.21.9,1.21.10,1.21.11,26.1,26.1.1,26.1.2,26.2,26.4,26.4.1}; do
     [ -e "$id" ] || { mkdir "$id" && printf 'eula=true\n' > "$id/eula.txt"; }
   done
   ```

   The block is for bash or zsh. The runner has these cases since 2026-12-30;
   without fixtures they are BLOCKED, so outside 26.3 they have never run.

   AT3-NEOFORGE-TCP and AT3-FORGE-TCP also need the official server install,
   made once by `tests/packaged/settings.sh server neoforge` (or `forge`), with
   `MC=<version>` in front for a version other than 26.3.
3. Run `python3 tests/acceptance/runner.py AT1-EULA` to check discovery.
   A valid Fabric fixture gives NOT_APPLICABLE because AT1 only checks the
   prerequisite. Any AT3 command prints `Fixture <id>: AUTHORIZED` or
   `BLOCKED` with the reason.

The runner never creates a fixture and never writes, copies or synthesizes
`eula.txt`. It only creates and removes disposable worlds, logs and
configuration inside an authorized fixture. Hosted adapters have no fixture
and run only the integrated AT3 cases.

## MV1 anchor proofs

Development-only, outside the 26.3 profiles and CI. From the repository
root with Java 25 as JAVA_HOME and the verified Temurin 21 cache installed:

```sh
./gradlew -p targets -Porg.gradle.java.installations.paths="$HOME/.cache/unified/jdks/extract/jdk-21.0.13.1+2" build
python3 tests/acceptance/runner.py --suite mv1 --online
./gradlew -p targets/forge compileJava
```

The first run provisions official installers and isolated profiles under
`targets/run`. Omit `--online` once provisioned. The packaged launcher may
still fetch missing vanilla assets. Run one suite at a time. The four
title-screen cases check exact loader, Minecraft and Java major, configuration
round trip, volume Mixin, silent output and framebuffer capture. No world
or server is needed. Inspect `results.json`, `junit.xml` and each case's
`artifact.json`, `title.png`, config snapshots, report and logs under the
printed evidence directory. Forge is a separate compile check only.

## MV2.1 Fabric client

Use JDK 25 and Git. Prepare both distributions before starting the runner.
Build commands (`collectJars`, `verifyDist`) run before the runner, never
beside a running scenario's build; each run loads its own frozen copies.
Scenario concurrency is the runner's job (see below).

```sh
./gradlew collectJars
./gradlew --no-configuration-cache -Punified.mc=26.4 :client:common:check :client:fabric:check :tests:settings-runtime:classes :tests:server-runtime:classes collectJars verifyDistNegative
python3 tests/acceptance/runner.py --minecraft 26.4 --suite at2 --online
python3 tests/acceptance/runner.py --minecraft 26.4 AT3-INTEGRATED-HOST AT3-LAN --online
python3 tests/acceptance/runner.py MV2-CONFIG
```

Use `--online` for a cold Gradle cache. Default acceptance and release
profiles remain on 26.3. Before MV2.2 the explicit 26.4 selector covered
AT2 and the two client-host cases only (see the MV2.2 section below). Each 26.4 phase must record the Fabric origin
and match the guarded JAR under `build/26.4/dist/`. MV2-CONFIG selects
both targets itself. Its six fresh instances exchange only synthetic
configuration bytes. See [MV2.1 evidence](../../docs/qa/mv2-1-fabric.md).

## MV2.2 server port and immutable artifacts

Since MV2.2 every run with a game or LAN case freezes all production JARs
of its target first: the client and Unified Server Fabric, and on 26.3
Unified Server Paper. Each copy is read-only under
`build/acceptance/<run>/artifacts/<minecraft>/`, its SHA-256 is in
`results.json` (`source.artifacts`), and every phase must report having
loaded exactly those bytes. The 26.3 games load the frozen client JAR as
well. Build and verify both distributions before starting the runner
(`collectJars`, as above); the runner refuses to start without them.

```sh
python3 tests/acceptance/runner.py --minecraft 26.4 --suite at3
python3 tests/acceptance/runner.py --profile acceptance
python3 tests/acceptance/runner.py --online AT3-PAPER-LUCKPERMS
```

`--minecraft 26.4` accepts the `at1`, `at2` and `at3` suites. Its AT3
selection runs the integrated, LAN and Fabric dedicated cases against
the `fabric-26.4` fixture and the `fabric-process-26.4` adapter. The
dedicated cases are BLOCKED until the PO creates that fixture
([setup](#one-time-eula-setup-for-the-po)). Paper cases are never selected
for 26.4: Paper 26.4 has no STABLE build. See
[MV2.2 evidence](../../docs/qa/mv2-2-modern-server.md).

## Parallel acceptance on the desktop [Approved 2026-12-13]

> **AT4.1 (2026-12-14):** the ceiling on `desktop-brener` is now six
> Minecraft instances (Q-AT4-1), still subject to admission; three
> elsewhere. See [direct launch and resource verdicts](#direct-launch-and-resource-verdicts-at41).

Since AT4 (2026-12-14) the resource governor decides how many scenarios
run at once (see [Fast Acceptance](#fast-acceptance-at4)). On
`desktop-brener` it admits scenarios while CPU, RAM, GPU and VRAM stay
above the PO's reserve, up to three Minecraft instances. Everywhere else
(laptop, CI, Windows) the runner stays sequential.

```sh
python3 tests/acceptance/runner.py --suite at2            # governed concurrency on the desktop
python3 tests/acceptance/runner.py --suite at2 --jobs 1   # force sequential
```

- Scenarios sharing a fixture, the dedicated/LAN server ports or a Gradle
  launch task never overlap; LAN, portability, probes and spikes run alone.
- A prepare build first runs every launch task's dependencies; if it
  fails, the run falls back to sequential and says why.
- Machine-wide slots (`$XDG_RUNTIME_DIR/unified-acceptance-slots-$USER/`)
  cap scenarios across runner processes; the instance gate still caps
  Minecraft instances at three across all tools.
- Each scenario keeps its own profile, evidence folder, timeout, cleanup
  and verdict; reports keep the manifest order.
- Policy: [autonomous acceptance](../../docs/architecture/autonomous-acceptance.md#parallel-acceptance-on-the-desktop-approved-2026-12-13-po).

**Build isolation (SC9.3.1).** Before concurrent scenarios start, the runner
runs `:prepareAcceptanceLaunch -Punified.acceptance.prepareTasks=<launch tasks>`
once per Gradle argument set, which builds every dependency of those launch
tasks. Every launch then passes `-Punified.acceptance.buildLock=build/acceptance/gradle-build.lock`:
it holds that exclusive lock from the start of task execution until its game
task starts, so no two launches compile, copy or adapt shared outputs at once,
while games still run concurrently. A failed prepare build stops the run
(no sequential fallback). A launch that still rebuilt something writes
`rebuilt-tasks.txt` in its evidence folder and the runner prints it.

## Fast Acceptance (AT4)

Use Fast for scoped feature work. It runs the feature's real Minecraft
scenarios and the regressions, in an optimized environment (test-only
optimization mods) plus selected baseline runs without them. It is
**not** release qualification: `--profile acceptance` and
`--profile release` stay the formal gates.

```sh
python3 tests/acceptance/runner.py --profile fast --changed                  # features the current changes touch
python3 tests/acceptance/runner.py --profile fast --feature shulker_access   # one feature (repeatable)
python3 tests/acceptance/runner.py --profile fast --minecraft 26.4           # every feature on 26.4
python3 tests/acceptance/runner.py --profile fast --online                   # first run: fetch the pinned mods
python3 tests/acceptance/runner.py AT2-SHULKER --visible                     # debugging only: windows may take focus
```

The features and their cases and paths are in `cases.json` (`fast`). The
pinned mods (versions, SHA-256, SHA-512, licenses, the evaluated
exclusions) are in `optimization-mods.json`; the files are cached in
`~/.cache/unified/test-mods/` (override with `UNIFIED_TEST_MOD_CACHE`),
never in the repository.

**Compatibility mods (SA3.3).** A case may name groups in `compat_mods`.
The runner then loads that group's pinned mods from
`compatibility-mods.json` for that case only, in baseline and optimized
runs alike.

- **Group `ipn`:** InventoryProfilesNext 2.3.9 with libIPN 6.10.0 and
  Fabric Language Kotlin 1.14.4, used by `SA33-IPN`.
- **Groups `jei` and `rei`:** the viewers and their libraries, used by the
  `rv3` suite ([record](../../docs/discovery/rm3-recipe-viewers.md)).
- **Approval:** test-only use of InventoryProfilesNext (Q-SA32-2, PO
  2026-12-17).
- **Verification:** the files are fetched only with `--online`, from the
  official Modrinth CDN into the same cache. They are verified by SHA-256
  and SHA-512 before every run, never redistributed, and never placed in a
  personal installation.
- **Missing or mismatched files** make the case BLOCKED.

**The runner does the orchestration; do not start Minecraft processes by
hand.** It handles:

- **Resources.** Admission by `tests/packaged/governor.py`, with
  machine-wide reservations; `python3 tests/packaged/governor.py` shows
  this host's telemetry and decision. It prints `waiting for resources
  (…)` while it holds a case back.
- **Background windows.** The test-only `tests/background-window` mod and
  a focus guard; each case's `focus.txt` records that its window was
  mapped and never activated. See [Focus guard](#focus-guard-sa41-2026-12-20).
- **Fixtures and options.** Fast writes render distance 2 and simulation
  distance 5, at 30 FPS and 20 TPS.
- **Verdicts.** `RESOURCE_INTERRUPTED` means host pressure stopped or held
  back the case. Rerun it later; it is neither a PASS nor a product FAIL.
  Since AT4.1 a case never admitted is `BLOCKED_RESOURCES` instead (see
  below).
- **Diagnostics.** In `results.json`, each case has `diagnostics` (launch
  time, peak RSS, CPU time, client windows and servers started, graphics
  backend, tick-overload warnings) and `focus`. The run has `run`
  (governor policy, peak concurrent scenarios and instances, admission
  waits, wall time). These are infrastructure diagnostics, not benchmarks.

#### Focus guard (SA4.1, 2026-12-20)

The guard is a KWin script that prints window events to the user journal.
A blind guard is not evidence, so the guard proves that it works:

- **At start.** The guard prints a `ready` line. If that line does not
  reach the journal within 10 s, the guard is unloaded and every graphical
  case is BLOCKED (not admitted).
- **Before each graphical case.** The runner checks that the guard is
  still loaded and that a one-line canary script's output reaches the
  journal. If not, the case is BLOCKED and never started.
- **After each graphical case.** The runner reads the case's events and
  runs another canary. The verdict follows `at4.focus_outcome`:

  | Evidence | Verdict |
  | --- | --- |
  | A test window was activated | FAIL (a verified violation), even if the monitor failed afterwards |
  | The canary after the case failed, or the journal is unreadable | BLOCKED if the case passed in game (focus not verified); an in-game FAIL stays FAIL |
  | Monitor working, window never seen, or no game process recorded | FAIL (unverified) |
  | Window seen, never activated, monitor working | the in-game verdict |

- **Two-client cases.** Each role thread records its own game PIDs, which
  are merged into the case's, so `SA3-TCP` and `SA4-PAPER-TCP` now get a
  focus verdict. Before SA4.1 they had none.
- **Stale guards.** Each runner records its guard in
  `$XDG_RUNTIME_DIR/unified-focus-guards-<uid>/`. The next runner unloads
  guards whose runner no longer exists (for example, killed). A live
  runner's guard is never touched. `SIGTERM`, `SIGINT` and `SIGHUP` unload
  the guard, and so does every exit path.
- **Test windows want no input.** The `tests/background-window` mod sets
  `_NET_WM_USER_TIME=0`, which prevents activation when the window is
  mapped. Since 2026-12-20 it also removes `WM_TAKE_FOCUS`, so KWin never
  activates the window later through its focus chain (for example when
  one of the PO's windows closes). The guard logs KWin's `wantsInput` for
  each test window, and `focus.txt` lists any test window that wanted
  input under `wants_input`.

The guard changes no KWin, Plasma, input or power setting. If script output
stops reaching the journal for the whole session (seen once in SA4.1), only
a new login restores it. The runner reports BLOCKED; it never passes the
cases.

**Fallbacks:**

- Without cached mods and without `--online`, optimized cases are BLOCKED.
- Without KWin scripting or the journal on a desktop, graphical cases are
  BLOCKED (`--visible` to debug).
- NeoForge client probes are BLOCKED in background mode.
- Hosts other than the validated desktop, and the PO's laptop on mains power (up to
  three instances, 2027-01-01), run sequentially.

Design and evidence: [AT4](../../docs/architecture/autonomous-acceptance.md#at4-fast-acceptance-resource-governor-and-background-isolation-implemented-2026-12-14-awaiting-po-review).
Progress, live status and validation plans: [AT4.2](#progress-live-status-and-validation-plans-at42).

#### Locked desktop session (2026-12-28)

A locked session never shows a new window, so the runner reports graphical cases
as BLOCKED there. Never unlock the PO's session. A private KWin without a screen
runs them instead. Start it as a separate process and keep it running:

```sh
dbus-run-session -- kwin_wayland --virtual --width 1600 --height 900 --xwayland \
  --socket unified-test-0 --no-lockscreen --no-global-shortcuts <script>
```

`<script>` is any program that stays alive; have it save the `DISPLAY`,
`XAUTHORITY`, `WAYLAND_DISPLAY` and `DBUS_SESSION_BUS_ADDRESS` it receives. Then
start the runner with those four values, `XDG_SESSION_TYPE=x11` and
`--window-output Virtual-0`. Focus, audio and resource checks work as usual, and
the PO's desktop is not touched.

## Direct launch and resource verdicts (AT4.1)

*Reconstructed 2026-12-16 (DOC-AT-01) from the AT4.1 implementation
(`b29df07`), which accidentally emptied this file; the sections above are
the original text.*

```sh
python3 tests/acceptance/runner.py --profile fast --feature target_info                  # direct launch (Fast default on Linux)
python3 tests/acceptance/runner.py --profile fast --feature target_info --minecraft 26.4
python3 tests/acceptance/runner.py --profile fast --launch gradle --feature target_info  # one Gradle process per launch
python3 tests/acceptance/runner.py --profile acceptance --launch direct                  # direct launch outside Fast
python3 tests/packaged/governor.py           # telemetry, policy and decision for one client
python3 tests/packaged/governor.py ceiling   # this host's instance ceiling (6 on desktop-brener, 3 elsewhere)
```

- **Direct launch.** `--launch auto` (default) launches directly for
  `--profile fast` on Linux and through Gradle otherwise. A capture build
  per Gradle configuration records each game task's exact command with
  the test-only agent `tests/launch-capture`; the runner then starts that
  command itself, with the same instance gate, HDMI-A-1 placement,
  supervision, timeout and cleanup. A launch without a capture falls back
  to Gradle and the runner prints `Launch capture: …`. The console
  starts with `Launch: direct for N captured launch task(s)` or `Launch:
  through Gradle`; `results.json` records `diagnostics.launchers` per case
  and `capture_builds` and `captured_launch_tasks` per run.
- **Ceiling.** Six Minecraft JVMs on `desktop-brener` (Q-AT4-1), three
  elsewhere; marked test JVMs no reservation covers count too. Six is a
  ceiling, not a target: admission decides.
- **Direct `./gradlew runGameTest…` runs** are governed too: Gradle
  prints `WAITING_RESOURCES (…)` while held back and fails with
  `BLOCKED_RESOURCES` after 30 minutes without starting the game. Under
  the runner (`UNIFIED_GOVERNOR_RESERVED`) they are not admitted twice.
  Agents still use the runner.
- **Verdicts.** `WAITING_RESOURCES` is only the live state while a case
  waits. `BLOCKED_RESOURCES`: never admitted, never started.
  `RESOURCE_INTERRUPTED`: started, then stopped by critical host pressure.
  Neither is a PASS or a product FAIL, neither is rerun automatically, and
  the run exits non-zero. The functional timeout starts after admission.

Known limitations: direct launch covers Loom (Fabric) game tasks on
Linux; NeoForge probes and Windows launch through Gradle. Design and
evidence: [AT4.1](../../docs/architecture/autonomous-acceptance.md#at41-direct-launch-six-instance-ceiling-and-bug-ti-01-2026-12-14).

### Distribution freshness [Approved 2026-12-17, PO, SA3]

Before freezing game, LAN or portability inputs, the runner must successfully
run target-specific collectJars and verifyDist. Require the selected artifacts,
compare frozen SHA-256 with the verified distribution and stop the run before
launch on failure. Keep build commands, logs and hashes with the report.

### SA3 controlled storage and TCP

Run `python3 tests/acceptance/runner.py SA3-TCP --launch direct --minecraft 26.3`
and repeat for 26.4. The dedicated variant of the two-role launcher
holds one authorized Fabric fixture and reserves three Minecraft JVMs.
The host client starts the disposable dedicated server. A separately
named guest joins it over loopback TCP. Each client has its own profile,
log, screenshot and input evidence. Both roles must pass.
Use `--profile fast --feature shulker_access --feature server` for
SA3-STORAGE, integrated SA2 and the existing administration regressions.
See the [audit](../../docs/qa/sa3.md#controlled-publication).

### SA4 Paper Shulker Access

Run `python3 tests/acceptance/runner.py SA4-PAPER-TCP SA4-PAPER-UNQUALIFIED`
(26.3 only; add `--online` once to fetch the pinned Paper 26.3 build 277).
Both use the PO-authorized `paper-26.3` fixture.

- `SA4-PAPER-TCP` runs the SA3 two-client scenario on Paper 26.3 build 273.
  The host is `runGameTestPaperSa4` and the guest is `runGameTestSa3Guest`.
  It also loads the test-only `UnifiedSa4Fixture` plugin
  (`tests/server-runtime/src/sa4paper/`), which grants the permission and
  provides the comparator, event and plugin-menu probes.
- `SA4-PAPER-UNQUALIFIED` checks the refusal on build 277. Paperclip's cache
  for that build stays separate from build 273's.

Never point either case at the PO's personal server. Evidence:
[SA4](../../docs/qa/sa4.md#acceptance).

SA4.1 adds a backpressure part to the shared scenario, run by the host on
both `SA3-TCP` and `SA4-PAPER-TCP`. It sets the tick budget to its minimum
and induces real `BUSY` answers. It then checks gesture recovery, budget
exhaustion, and the stops on revocation, tab change, menu close, a changed
source and an unknown outcome, with conservation after each step. Set
`UNIFIED_SA_PROFILE=1` to start the dedicated server with the
development-only Shulker Access profile (`/unified stats`), for
investigation only. Harness retries of raw frames are logged as
`SA4.1 harness retry`. Evidence:
[SA4.1](../../docs/qa/sa4.md#sa41-paper-stabilization-2026-12-19).

## Progress, live status and validation plans (AT4.2)

Implemented 2026-12-21, awaiting PO review. Design, formats and the ETA
method: [AT4.2](../../docs/architecture/autonomous-acceptance.md#at42-acceptance-observability-and-progress-tracking-2026-12-21).
Nothing here changes scheduling, admission, the instance gate, focus
isolation, timeouts, verdicts or cleanup.

```sh
python3 tests/acceptance/runner.py --profile fast --feature settings --plan        # resolved plan and estimate; builds and launches nothing
python3 tests/acceptance/runner.py --profile fast --feature settings --plan json   # the same, for agents
python3 tests/acceptance/runner.py --profile fast --changed                        # live block on a terminal, progress lines otherwise
python3 tests/acceptance/runner.py --profile fast --changed --progress lines --progress-interval 30
python3 tests/acceptance/status.py                     # running, stale or abandoned runs, and the latest one
python3 tests/acceptance/status.py show [run-xxxx]      # one run (default: the most recent); --json for agents
python3 tests/acceptance/status.py watch [run-xxxx] --interval 60
python3 tests/acceptance/status.py history show [CASE]  # what the local duration history knows
python3 tests/acceptance/status.py history import       # seed it once from earlier build/acceptance/run-*/results.json
```

**Before anything runs** the runner prints its plan: the scenarios with
their baseline and optimized variants, the Minecraft targets, the number
of Minecraft launches (a restart or each LAN role is a launch), client and
server instances, the concurrency ceiling, the preparation steps, and each
scenario's expected duration from history. A scenario is one case in one
environment; a runner invocation runs many scenarios; a scenario may
launch Minecraft more than once.

**While it runs**, on an interactive terminal (`--progress auto`, the
default, or `live`), a block at the bottom is redrawn in place and
ordinary output scrolls above it:

```text
Acceptance 2/3 (67%) | elapsed 1m33s | ETA 1m08s-1m14s (medium)
  PASS 2 FAIL 0 BLOCKED 0 INTERRUPTED 0 | running 1 waiting 0 pending 0 | phase scenarios | JVMs 1/6
  RUN  AT2-SETTINGS+optimized gameplay 55s (launch 1/2) | 1m05s total of ~2m14s
  WAIT AT2-ZOOM               resources 40s: GPU 62% busy: the PO's 40% headroom would be used
```

`RUN` rows show the phase (`Minecraft startup`, `gameplay`, `evidence
validation`, `cleanup`, or a wait for the scenario slot or instance gate);
`WAIT` rows are scenarios the governor has not admitted, with its reason.
Redirected output, hosted CI and `--progress lines` print one line every
`--progress-interval` seconds (default 60) instead of redrawing:

```text
[progress] 2/3 done (67%) | PASS 2 FAIL 0 BLOCKED 0 INTERRUPTED 0 | running 1 | waiting 0 | pending 0 | elapsed 1m10s | scenario time 1m23s | ETA 1m32s-1m38s (medium) | phase scenarios | JVMs 2 live/1 reserved (ceiling 6)
```

The run ends with a `[final]` line and `Run time: … wall, … cumulative
scenario time, … waiting for resources`. `results.json` and `junit.xml`
are unchanged apart from additions: each result has `timing` (active
seconds, resource waits, seconds per phase) and `run` has
`invocation_wall_seconds`, `scenario_seconds`, `admission_wait_seconds`,
`phases` and the `status` path.

**Live status for agents.** `build/acceptance/run-*/status.json` is
rewritten atomically on every change and every 5 s. Read it with
`status.py`, which classifies it: `running` (writer alive, heartbeat
recent), `stale` (writer alive but silent for over 45 s), `abandoned`
(writer gone without a final record), `interrupted`, `failed` or
`finished`. A stale or abandoned record is never a healthy run. A
scenario still running when the run ends is recorded as `stopped`. An
interrupted run (Ctrl+C, SIGTERM, a closed terminal) stops its own games
before it exits; a SIGKILL cannot be handled and leaves an `abandoned`
record. `status.py
show` exits 0 for a passing finished run, 1 for another finished verdict, 2
when there is no record, 3 running, 4 stale, 5 abandoned or interrupted.
Reading never touches the run.

**History and ETA.** Durations are kept in
`~/.local/state/unified/acceptance/history.jsonl` (`$XDG_STATE_HOME`;
override with `UNIFIED_ACCEPTANCE_HISTORY`), never in Git and never sent
anywhere. Only PASS samples estimate durations; resource waits are not part
of them. The ETA is a range with a confidence (`high`, `medium`, `low`), or
`unavailable` when more than half the remaining scenarios have no
comparable history. `+ unknown resource wait` means no scenario can start
now and the wait cannot be predicted.

**Milestone validation plans.** Several invocations, repeated or not, can
be tracked as one plan in `build/validation/<name>/`:

```sh
P=tests/acceptance/validation_plan.py
python3 $P create at42 --title "AT4.2 validation"           # --jobs 2 runs independent tasks together
python3 $P add at42 unit -- python3 -m unittest discover -s tests/acceptance
python3 $P add at42 paper-baseline --repeat 5 -- python3 tests/acceptance/runner.py SA4-PAPER-TCP
python3 $P add at42 fast-26.4 --after unit -- python3 tests/acceptance/runner.py --profile fast --minecraft 26.4
python3 $P run at42                  # resumable; prints a summary every --interval seconds (default 300)
python3 $P status at42 [--json]      # from any process, during or after the run
python3 $P retry at42 paper-baseline # explicit: one more attempt of a failed or blocked repetition
python3 $P block at42 fast-26.4 --reason "fixture missing"
```

A passed, failed or blocked repetition is never rerun silently. An attempt
left running by a plan runner that died is `interrupted` and the next `run`
resumes it (the whole runner invocation runs again). Tasks added during a
run are picked up. Runner tasks are linked to their `status.json`, so the
plan aggregates their scenario verdicts and uses their live ETA; other
commands pass or fail by exit code. The plan's remaining time lists the
tasks it cannot estimate instead of guessing, and never estimates
implementation work.
