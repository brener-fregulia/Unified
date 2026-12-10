# Client benchmark methodology (B0)

Status: harness and workload **[Approved 2026-12-08, B0 brief]**; performance
budgets in the [baseline report](b0-mobile-reference-baseline.md) are
**[Proposed]**. Tooling: [`benchmarks/`](../../benchmarks/README.md).

The client benchmarks give every later milestone (R2.3 Settings in Java, R2.4
Kotlin removal, R3 build profiles, R4 universal packaging, MDA2 Rust/FFM,
Vulkan, upscaling, LOD) a fixed reference to compare against. They measure;
they never change production behaviour.

> **Campaigns suspended (2026-12-10):** see the
> [benchmark policy](README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10).
> This methodology stays valid for when campaigns resume.
>
> **RM0 (2026-12-10, superseded on checkpoints by the policy above):** release preparation prefers short, focused
> checkpoints; lengthy graphical campaigns are not required for changes that
> do not affect rendering. BL-B7 (duration profiles) and BL-B8 (resumable
> campaigns) form milestone BI1, implemented before the next full-scale
> campaign (B2); neither is a first-release prerequisite. Own LOD work is
> deferred ([roadmap](../../ROADMAP.md)). The CSV history, artifact hashes,
> environment fingerprints, workload versions, Java runtime identification
> and separate desktop and mobile histories stay as they are.

## 1. Principles

- Production-style installs only: the official Fabric installer, the
  production `dist/` JAR (or a saved earlier one, `run --unified-jar`), Fabric API and, where a
  scenario lists it, Fabric Language Kotlin from their
  publishing repositories with SHA-1 checks, launched by
  `tests/packaged/mclaunch.py` in disposable game directories under
  `benchmarks/local/` (ignored by Git). Personal instances, worlds, Prism
  and launcher settings are never read or written.
- One workload definition for every configuration, vanilla included:
  nothing in the game is instrumented for the benchmark. Frame data comes
  from MangoHud outside the game, JVM data from the JVM, server data from
  Minecraft's own JFR events, phase timing from a data pack in the world.
- Results are append-only CSV ([§8](#8-result-storage)); raw files stay local.
- No numbers without their context: machine profile, environment
  fingerprint, FPS cap, backend, resolution, render distance, fixture, cache
  state and power state are part of every result.

## 2. Resource limits and the FPS override

The rules of `AGENTS.md` ("Development resource limits") hold. Benchmark
specifics [Approved 2026-12-08]:

| Rule | How it is enforced |
| --- | --- |
| A benchmark is the only test instance | `mclaunch.py --benchmark-fps` reserves all 3 machine-wide slots: it waits until no other marked test JVM runs, and no other launch can start until it ends. Gradle does the same for `-Punified.benchmark.fps`. |
| The override is opt-in per invocation | `bench.py run --fps`, `mclaunch.py --benchmark-fps`, `-Punified.benchmark.fps` on the command line only (a `gradle.properties` value fails the build). The former `-Punified.test.uncappedFps` fails with a pointer here. |
| It never becomes the default | The override is written to that run's `options.txt` and `maxFps:30` is written back when the game exits; every ordinary launch writes `maxFps:30` before starting anyway. |
| Production is untouched | Only `options.txt` of disposable game directories changes; no mod code reads it. |
| Clean-up | mclaunch stops the game on timeout or interruption; the harness closes the window (KWin) and waits for exit. |

The gate itself (slot files locked under a gate lock, orphan rule, marker
rule) is described in the root `build.gradle.kts` and `mclaunch.py`;
`tests/packaged/test_gate.py` exercises it with synthetic JVMs
([B0 findings](b0-mobile-reference-baseline.md#2-resource-limit-enforcement)).

## 3. Configurations

`benchmarks/scenarios.json` (same Minecraft 26.3, Java, options, fixture and
workload for all):

| Id | Content | Unified configuration |
| --- | --- | --- |
| B0 | Vanilla 26.3 | — |
| B1 | Fabric Loader 0.20.1 | — |
| B2 | B1 + Fabric API 0.166.2+26.3 | — |
| B3 | B2 + Fabric Language Kotlin 1.14.2+kotlin.2.4.21 | — |
| B4 | B3 + Unified | every QoL and Optimizations feature `"enabled": false`, experimental gate off |
| B5 | B3 + Unified | no configuration files (defaults) |
| B6 | B3 + Unified | every feature `"enabled": true` (11 QoL, 2 Optimizations) and `experimental_features_enabled: true` (so Inventory Tabs, the only experimental feature, runs) |
| B2U4, B2U5, B2U6 (R2.4) | B2 + Unified, no Kotlin runtime | as B4, B5, B6 |
| B3U5 (R2.4) | B3 + Unified: Fabric Language Kotlin installed though Unified does not need it (coexistence) | as B5 |

Until R2.4, B3 is the baseline for Unified's incremental cost: B4–B6 differ
from it only by the Unified JAR and its configuration. Since R2.4 Unified
needs no Kotlin runtime, so its reference stack is **B2** and the Unified
scenarios are B2U4–B2U6; B3–B6 keep their B0 meaning, so historical rows are
never redefined. Each scenario has a `stack` id in `scenarios.json`
(written to every new run's `notes` as `stack=…`), every run records its
installed mods (`mod_set`) and artifact (`artifact_sha256`), and
`benchmarks/unified-builds.json` classifies known artifacts: `kotlin-classes`
(R2.2 and earlier: Kotlin classes, Fabric Language Kotlin required),
`java-kotlin-declared` (R2.3: Java only, Fabric Language Kotlin still
declared) and `kotlin-free` (R2.4). Feature-probe runs record in `mod_set`
whether the development client loaded Fabric Language Kotlin (from Fabric's
mod list). No CSV schema change; harness version 1.1.0.

Since harness 1.2.0 (B1) a scenario token may name a registered build:
`--scenarios B5@R2.2,B5@R2.3,B2U5` measures the R2.2 and R2.3 artifacts
(milestone or SHA-256 prefix from `unified-builds.json`) and the current
`dist/` JAR in the same rotating rounds. The JAR comes from
`benchmarks/local/artifacts/<sha256>/` (not committed; rebuild it with
`./gradlew collectJars` at a commit listed in the build's `reproduced_at`),
is checked by hash, and is refused for a scenario that lacks what it needs
(an R2.2 or R2.3 build without Fabric Language Kotlin). The scenario id
stays `B5`; `artifact_sha256` and the `unified=<milestone> <sha> <kind>`
note tell the builds apart. Disabling features does not
remove Unified's Mixins; B4 measures "installed, everything off", not "no
hooks". Sub-settings keep their defaults in B6.

## 4. Workload `world-v1` (version 1)

### 4.1 Fixture

Created by the development game test `:client:fabric:runGameTestBenchfixture`
(`BenchmarkFixtureGameTest`), because Quick Play cannot create a world and a
dedicated server would require accepting the EULA:

- seed `20261208`, default world type, structures on;
- creative and flying (no fall or mob damage, no gravity between the
  workload's teleports), peaceful;
- game rules `advance_time`, `advance_weather`, `spawn_mobs` off; time 6000
  (noon), clear weather;
- every chunk within 17 chunks of the origin generated to full status
  (1,225 chunks: render distance 12 plus the camera path plus a margin).

`bench.py fixture` copies that world into `benchmarks/local/fixtures/world-v1/`,
adds the workload data pack (camera height = origin surface + 20, i.e.
y 108 for this seed) and records `fixture_id` (SHA-256 prefix of the world
files), seed and the Minecraft version in `fixture.properties`. Every run
starts from a fresh copy of that template, so all configurations see the
same chunks, entities and player state. Regenerating the fixture changes
`fixture_id`; results with different fixture ids are flagged as not
directly comparable.

The world is opened with Quick Play (`--quickPlaySingleplayer`); the
creation-time animals and villages of the seed are part of the fixture and
are not frozen (passive mobs wander; a villager may die), so the entity
population is "the same start state", not "identical frames".

### 4.2 Timeline

The data pack (`benchmarks/workloads/world-v1/datapack/`) counts server
ticks from the first tick with a player and announces phases in chat
(`ubench begin <phase>` / `ubench end <phase>`), which the game logs with a
millisecond timestamp (a benchmark-only log4j configuration):

| Ticks | Phase | Scene | Measured |
| --- | --- | --- | --- |
| 1–299 | warm-up | fixed pose, loading and JIT warm-up | no |
| 300–700 | `static` | fixed camera over existing terrain (yaw −45, pitch 25) | yes |
| 701–1100 | `rotate` | same position, 3° of yaw per tick | yes |
| 1101–1500 | `path` | 0.2 blocks per tick east over existing chunks (x −40 → 40) | yes |
| 1501–1900 | `entities` | 144 still pigs in view (measured from tick 1520) | yes |
| 1901–2300 | `newchunks` | x 3000+, 0.8 blocks per tick east: generation and first render | yes |
| 2320 | done | the harness closes the window like a person would | shutdown |

Phases are tick-bound, so a lagging server lengthens them; TPS is computed
as phase ticks / wall time between markers.

### 4.3 Game options

Written fresh for every run: 1280×720 window (`--width/--height`),
`preferredGraphicsBackend:"opengl"`, VSync off, render and simulation
distance 12, master volume 0, `pauseOnLostFocus:false`,
`inactivityFpsLimit:"minimized"` (the "AFK" limiter would cut FPS after a
minute without input), onboarding, tutorial and Realms notifications off;
everything else at the game's defaults. Heap `-Xms4G -Xmx4G`, otherwise
JDK defaults (G1).

On KDE the window is placed on the configured output, kept above other
windows (an occluded Wayland window is throttled by the compositor) and
keyboard focus is handed back, so the Product Owner's typing never reaches
the game.

## 5. Measurements

| Metric | Source | Notes |
| --- | --- | --- |
| `startup.first_log` | process start (`/proc` start time) → first log line | JVM start, logging and (Fabric) loader start |
| `startup.mods_resolved` | → Fabric's `Loading N mods` | Fabric only (discovery and resolution done) |
| `startup.window_created` | → `Backend library:` | render device created |
| `startup.client_ready` | → `Starting integrated minecraft server` | end of the initial resource load: with Quick Play the game opens the world where it would otherwise show the title screen |
| `world.ready` | process start → first tick with the player in the world | "time to playable" (server side) |
| `world.load` | `client_ready` → `world.ready` | world open and spawn chunks |
| `startup.unified_component_init` | Unified's own log line | self-reported component start (B4–B6) |
| `shutdown.close_to_exit` | window close → process exit | includes leaving the world and saving |
| `render.fps_avg` | MangoHud per-frame log | frames / sum of frame times (time-weighted) |
| `render.fps_median` | | 1000 / median frame time |
| `render.fps_1pct_low` | | 1000 / mean of the slowest 1 % of frame times |
| `render.frametime_p50/p95/p99/p999/max/stdev` | | nearest-rank percentiles, ms |
| `gpu.load_avg`, `gpu.vram_used_max`, `gpu.core_clock_avg` | MangoHud (amdgpu sysfs) | GPU busy %, not GPU time per frame |
| `cpu.process_cores` | `/proc/<pid>/stat` utime+stime per phase / wall time | cores used by the game process |
| `cpu.system_load_avg` | MangoHud | whole machine |
| `env.cpu_temp_*`, `env.gpu_temp_*`, `env.loadavg_*` | hwmon, MangoHud, `/proc/loadavg` | start/end of run, per-phase max |
| `server.tps` | phase ticks / phase wall time | |
| `server.mspt_avg/p95/max` | JFR `minecraft.ServerTickTime` (1 s averages) | percentiles of per-second averages, not of single ticks |
| `gc.count`, `gc.pause_total`, `gc.pause_max`, `heap.after_gc_max` | `-Xlog:gc` | per phase and for startup |
| `jvm.alloc_rate` | JFR `jdk.ThreadAllocationStatistics` | threads alive across the phase; short-lived threads are missed |
| `process.rss`, `process.rss_peak` | `/proc/<pid>/status` VmRSS at phase end, VmHWM before closing | with `-Xms4G` the heap is reserved, not resident, until touched |

JFR is started with `jcmd` when the workload is ready, not at JVM start, so
startup timings carry no recorder cost; its settings (`bench.jfc`) contain
four periodic events and no sampling. MangoHud runs with `no_display` (no
overlay drawn) and logs only inside phases, through its control socket.

**CPU vs GPU timing.** MangoHud's frame time is the interval between buffer
swaps: it includes CPU work, driver submission and any wait for the GPU.
`gpu.load_avg` is the share of time the GPU was busy. No per-frame GPU
execution time (timer queries) is measured in B0.

**Not measured in `world-v1`:** HUD toggling, inventory screens and Food
HUD rendering (creative hides the food bar); these are covered, where
meaningful, by the feature probes (§6) or listed as limitations.

## 6. Feature probes

`bench.py features` runs the client game tests that already contain
performance probes (Loom development runs, 30 FPS cap, one at a time) and
records their values as workload `feature-probes-v1`:
Enhanced Statistics (3,000 rows: prepare, sort, search; reading the real
counter), Inventory Search (cold index, unchanged tick, match), Inventory
Tabs (ticks from click to the new screen), and since R2.3 the Settings
system (`runGameTestSettingsbench`, scenario `settingsbench`: medians after
10 warm-ups of preferences load ×200 and write ×50 on a probe file, workspace
open ×30, navigation ×50, search ×50 and apply ×20 on Optimizations' Fast IP
Ping switch; metrics `feature.settings.*` in µs). These are absolute
operation latencies in a development environment, not comparable to vanilla.
`--tasks` runs a subset (e.g. `--tasks runGameTestSettingsbench`). Pass
`--java` with the Java the game runs on (the Gradle toolchain), not the
shell's default, or the environment record is wrong.

Machine profiles: `mobile-reference` (B0 laptop) and, since R2.3,
`desktop-reference` (`benchmarks/profiles/desktop-reference.json`). Values
from different profiles are never compared with each other. `world-v1`
needs MangoHud for its frame metrics; the PO installed it on
`desktop-reference` on 2026-12-09 (BL-B6 done), whose first `world-v1`
results are the [desktop baseline](desktop-reference-baseline.md). There
the workload at unlimited FPS is render-thread (CPU) bound, on
`mobile-reference` it is GPU-bound: the same workload measures different
limits on the two machines. Since R2.4,
`run --no-frames` runs the same workload without the MangoHud wrapper:
startup, memory, GC, JIT and CPU metrics are recorded as usual, no
frame-time or FPS metric is written, and each run's `notes` say so. Such
runs compare with framed runs only on the metrics both have.
Harness 1.1.0 (R2.4) also records `jvm.classes_loaded_ready`: loaded
minus unloaded classes from HotSpot's performance counters
(`jcmd PerfCounter.print`) when the world is ready; earlier runs lack it.
Harness 1.2.0 (B1) adds `env.cpu_mhz_start` / `env.cpu_mhz_end`, the mean
current frequency of all logical CPUs (`/proc/cpuinfo`) before and after
each run (no per-phase trace).

## 7. Procedure

1. Pilot: one run of one configuration; check every phase marker, the
   MangoHud logs, the JFR file and the CSV rows.
2. Campaign: a cold round (fresh Mesa shader cache per instance) then
   at least three warm rounds. The order rotates every round, so no
   configuration is always first. A pause (default 10–20 s) separates runs.
3. Record the power source, power profile and governor of each run; they
   are compared like any other context field. The harness never changes
   them.
4. Keep every run: failed, interrupted and timed-out runs are appended with
   their status; a wrong value is corrected in `corrections.csv`, never by
   editing history.
5. Use a capped run (e.g. `--fps 30`) for CPU efficiency, memory and
   server behaviour at a fixed frame target; never read a capped run as a
   throughput result.

"Cold" means the first launch of a game directory with an empty shader
cache; the operating system's page cache is not dropped (that needs root).

## 8. Result storage

`benchmarks/results/` (UTF-8, comma-separated, `.` decimals, ISO 8601 UTC):

- `runs.csv`, one row per execution. Required fields as in the B0 brief;
  additional reproducibility fields: `campaign`, `cache_state`, `mod_set`
  (artifact versions), `feature_config`, `fixture_id`, `git_dirty`,
  `power_profile` (profile/governor), `world_seed`,
  `fixture_minecraft_version`. Status: `ok`, `failed`, `interrupted`,
  `timeout`, `profiled`, `invalid`.
- `measurements.csv`, long format: `run_id, repetition, phase, metric,
  value, unit, sample_count, notes`. A metric that could not be measured
  has no row; it is never written as zero.
- `corrections.csv`: dated, reasoned corrections applied when reading
  (for example `status` → `invalid`).

JSON: machine profiles in `benchmarks/profiles/`, environment fingerprints
(hardware, drivers, OS, Java; no host names, serial numbers or machine ids)
in `benchmarks/environments/<machine>-<hash>.json`.

Versions are independent: CSV schema `1`, harness `1.0.0` (B0; `1.1.0`
R2.4, `1.2.0` B1), workload
`world-v1` version `1`, feature probes `feature-probes-v1` version `1`,
plus the Unified artifact SHA-256 and the Minecraft version per run. A
material workload change increments its version; old rows stay valid for
their own version.

Raw files per run (game log, `gc.log`, JFR, MangoHud per-frame logs,
mclaunch output) stay in `benchmarks/local/raw/<run_id>/`, never committed.

CI (`.github/workflows/benchmarks.yml`) runs the gate tests and
`bench.py validate --base-ref <previous commit>`: schema, references,
units, and that committed rows were only appended. No game, no
performance gate.

## 9. Comparing

```sh
python3 -I benchmarks/bench.py compare --where campaign=<c> --a scenario=B3 --b scenario=B5
python3 -I benchmarks/bench.py compare --where scenario=B5 --a git_commit=<old> --b git_commit=<new> --metric 'render\.|startup\.'
```

Filters (`--where`, `--a`, `--b`) accept any `runs.csv` field (machine,
Minecraft version, commit, Unified version, workload, scenario, backend,
FPS cap, …); `--metric` is a regular expression, `--phase` one phase. Per
metric it prints both sides' run counts, means, standard deviations, the
absolute and percentage difference and a verdict:

- **not comparable** when a context field differs that the selection did
  not ask for (machine, environment, Minecraft version, workload version,
  backend, resolution, render distance, FPS cap, Java, fixture, cache
  state, power source or profile), listed above the table;
- **inconclusive (n<3)** or **inconclusive (within noise)** when the
  difference is not larger than twice its standard error;
- otherwise **improvement** or **possible regression** by the metric's
  direction.

Machines are never compared with each other as equivalent; a desktop
profile gets its own baseline.
