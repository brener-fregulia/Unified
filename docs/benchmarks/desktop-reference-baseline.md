# Desktop reference baseline, `desktop-reference` (B1, 2026-12-09)

Status: **partial baseline**. Measurements **Verified 2026-12-09** (raw data
in `benchmarks/results/`). The startup, memory and fixed-30-FPS part is
complete (n = 3 warm runs per configuration); the unlimited-FPS rendering
part was **interrupted by a power outage** after 7 of 25 planned runs, so
its rendering figures have n = 1–2 and are descriptive only. Comparisons
and budgets: [B1 comparative report](b1-kotlin-free-comparison.md).
Method: [methodology.md](methodology.md). This baseline is independent of
the [mobile B0 baseline](b0-mobile-reference-baseline.md); the two machines
are never compared as equivalent.

## 1. Environment

Profile `desktop-reference` ([JSON](../../benchmarks/profiles/desktop-reference.json)),
fingerprint `desktop-reference-c07a980809`
([JSON](../../benchmarks/environments/desktop-reference-c07a980809.json)):

| Item | Value |
| --- | --- |
| CPU | AMD Ryzen 7 5700X, 8 cores / 16 threads, up to 4.87 GHz |
| GPU | AMD Radeon RX 9070 (Navi 48, RDNA 4, 16 GiB); OpenGL 4.6 radeonsi, Vulkan 1.4.363 RADV, Mesa 26.3.1 |
| Memory | 31.3 GiB visible (32 GB); speed and topology unavailable without root |
| Storage | NVMe SSD Corsair Force MP600 (repository, instances); SATA SSD WD Green 2 TB |
| OS | CachyOS, kernel 7.3.8-1-cachyos, KDE Plasma on Wayland |
| Display | Game window 1280×720 on HDMI-A-1 (1600×900 at 60 Hz), the secondary output; DP-2 3440×1440 at 160 Hz holds the desktop session |
| Java | OpenJDK 25.0.5.1 (Arch Linux build), `-Xms4G -Xmx4G`, G1 |
| Game | Minecraft 26.3, **OpenGL** backend, render and simulation distance 12, VSync off |
| Loader stack | Fabric Loader 0.20.1, Fabric API 0.166.2+26.3; Fabric Language Kotlin 1.14.2+kotlin.2.4.21 only in B3, B5, B3U5 |
| Tooling | MangoHud 0.8.4 (installed by the PO on 2026-12-09, 10:51 local, before B1; closes BL-B6), JFR, `jcmd` |
| Power | Mains (no power-supply device), power profile `performance`, governor `performance` for every run; never changed by the harness |
| Harness | `bench.py` 1.2.0 at `6aa9fa2` (pilot: same `bench.py`, uncommitted, see `corrections.csv`), CSV schema 1, workload `world-v1` v1 |
| World | Fixture `6e0e04488567fc01` (seed 20261208, generated on this machine by `bench.py fixture`; the mobile fixture is `33db9b132b37ac85`) |

## 2. Campaigns

| Campaign | FPS | Configurations | Planned | Completed (status `ok`) |
| --- | --- | --- | --- | --- |
| `b1-pilot-desktop` | unlimited | B2U5 (R2.4) | 1 | 1 |
| `b1-desktop-30fps` | 30 | B0, B1, B2, B3, B5@R2.2, B5@R2.3, B2U4, B2U5, B2U6, B3U5 (R2.4) | 1 cold + 3 warm rounds = 40 | **40** (13:57–15:35 UTC) |
| `b1-desktop-unlimited` | unlimited | B0, B2, B2U4, B2U5, B2U6 | 5 warm rounds = 25 | **7**: B0 1, B2 2, B2U4 2, B2U5 1, B2U6 1 (15:37–15:54 UTC) |

The 30 FPS campaign is also the fixed-frame-rate efficiency campaign
(Stage 3, BL-B3). Order rotated by one configuration each round
(`bench.py run`). "Cold" = fresh Mesa shader cache per instance; the OS page
cache was not dropped (needs root), so no figure here is a cold-storage
start. Warm runs follow at least one earlier run of the same instance.

**Power outage.** The previous boot's journal ends at 15:55:01 UTC, 41 s
into the 8th unlimited run (B2U5, raw directory
`20261209T155420Z-desktop-reference-B2U5-world-v1`, kept locally). That run
wrote no CSV row (the harness writes a run's rows when it ends), so nothing
was truncated: after the reboot `bench.py validate` passed (108 runs,
12,164 measurements), with no duplicate run id, no orphan measurement and
no incomplete row. Raw directories survived for every recorded run. The
interrupted instance's benchmark-only `maxFps:260` was put back to
`maxFps:30`. The 18 missing unlimited runs were not repeated (PO decision,
2026-12-09). Not an Unified or Minecraft failure: all 48 recorded runs are
`ok`.

## 3. Startup and shutdown (30 FPS campaign, warm, n = 3, ms from process start)

Mean ± sample standard deviation; medians in the
[comparative report](b1-kotlin-free-comparison.md#3-startup).

| Metric | B0 | B1 | B2 | B3 | B2U4 | B2U5 | B2U6 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `startup.mods_resolved` | — | 1,384 ± 2 | 1,399 ± 2 | 1,438 ± 6 | 1,407 ± 8 | 1,402 ± 2 | 1,397 ± 3 |
| `startup.window_created` | 4,330 ± 33 | 4,399 ± 14 | 5,382 ± 27 | 5,492 ± 22 | 5,504 ± 73 | 5,483 ± 61 | 5,484 ± 37 |
| `startup.client_ready` | 6,622 ± 207 | 6,815 ± 600 | 7,529 ± 24 | 7,693 ± 20 | 7,761 ± 200 | 7,669 ± 72 | 7,842 ± 272 |
| `world.ready` | 8,647 ± 194 | 8,854 ± 599 | 9,535 ± 74 | 9,679 ± 49 | 9,746 ± 209 | 9,656 ± 59 | 9,802 ± 311 |
| `world.load` | 2,025 ± 13 | 2,040 ± 47 | 2,006 ± 93 | 1,987 ± 32 | 1,984 ± 24 | 1,987 ± 47 | 1,961 ± 53 |
| `startup.unified_component_init` | — | — | — | — | 38.0 ± 1.0 | 42.3 ± 7.5 | 45.7 ± 1.5 |
| `shutdown.close_to_exit` | 1,188 ± 53 | 1,115 ± 11 | 1,167 ± 54 | 1,240 ± 234 | 1,187 ± 41 | 1,100 ± 32 | 1,146 ± 0 |

- `client_ready` is the first frame after resource loading (the title
  screen is about to show); it is a loading milestone, not a verified
  "interactive menu". `world.ready` is the player in the world
  (quick-play into the fixture).
- `startup.first_log` is 2,286 ms for vanilla and 1,319–1,326 ms for every
  Fabric stack; not comparable (Fabric logs before the game bootstrap).
- Single runs 400–1,000 ms slower appear between `window_created` and
  `client_ready` (B1 run 2, B2U6 run 2, B2U4 run 3, B5@R2.2 runs 1 and 3);
  `window_created` varies much less (standard deviation ≤ 73 ms; one
  B5@R2.2 run +240 ms). They are kept, and inflate those means and
  deviations.
- Cold round (n = 1): `world.ready` B0 8,685, B1 8,799, B2 9,755, B3 9,815,
  B2U5 9,760 ms: within the warm spread (page cache not dropped).

## 4. Memory and class loading (30 FPS campaign, warm, n = 3)

| Metric | B0 | B1 | B2 | B3 | B2U4 | B2U5 | B2U6 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `jvm.classes_loaded_ready` | 31,450 ± 28 | 32,440 ± 31 | 35,039 ± 84 | 35,011 ± 68 | 35,202 ± 18 | 35,286 ± 24 | 35,293 ± 65 |
| startup `heap.after_gc_max` (MiB) | 219.0 ± 1.0 | 253.3 ± 16.0 | 174.7 ± 1.5 | 178.7 ± 1.5 | 177.7 ± 4.0 | 176.7 ± 3.2 | 177.3 ± 2.1 |
| startup `gc.count` / `gc.pause_total` (ms) | 18 / 155 | 17.3 / 133 | 18 / 163 | 18 / 164 | 17.7 / 157 | 18 / 164 | 18 / 161 |
| `process.rss` static (MiB) | 4,288 ± 11 | — | 4,396 ± 19 | 4,384 ± 10 | 4,414 ± 13 | 4,402 ± 34 | 4,374 ± 16 |
| `process.rss_peak` (MiB) | 4,742 ± 30 | 4,774 ± 36 | 4,726 ± 31 | 4,705 ± 6 | 4,729 ± 42 | 4,734 ± 27 | 4,713 ± 4 |

RSS is dominated by the fixed 4 GiB heap as it is touched; startup
`heap.after_gc_max` is the largest heap after any startup collection and
depends on when collections fall, so vanilla's and Fabric Loader's larger
values are not a cost of those stacks.

## 5. Fixed 30 FPS efficiency (warm, n = 3)

Every configuration holds 30.0 FPS and TPS 20.0 in every phase; frame time
p99 is 34.4–37.3 ms (frame pacing at the cap), GPU busy 4.5–5.8 %.

| Phase | Metric | B0 | B2 | B3 | B2U4 | B2U5 | B2U6 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| static | `cpu.process_cores` | 0.274 | 0.314 | 0.313 | 0.296 | 0.291 | 0.297 |
| path | `cpu.process_cores` | 0.747 | 0.738 | 0.727 | 0.739 | 0.747 | 0.746 |
| newchunks | `cpu.process_cores` | 3.37 | 3.37 | 3.38 | 3.40 | 3.41 | 3.38 |
| static | `jvm.alloc_rate` (MiB/s) | 42.7 | 42.9 | 42.0 | 41.8 | 41.0 | 41.8 |
| path | `jvm.alloc_rate` (MiB/s) | 97.9 | 97.8 | 95.5 | 95.4 | 95.5 | 96.0 |
| newchunks | `jvm.alloc_rate` (MiB/s) | 464 | 454 | 452 | 455 | 453 | 448 |
| static | `server.mspt_avg` (ms) | 2.13 | 2.24 | 2.16 | 2.20 | 2.27 | 2.10 |
| path | `server.mspt_avg` (ms) | 2.37 | 2.33 | 2.32 | 2.33 | 2.38 | 2.25 |
| newchunks | `server.mspt_avg` (ms) | 4.47 | 4.37 | 4.39 | 4.76 | 4.18 | 4.69 |

At 30 FPS the client is idle most of each frame: about 0.3 cores in a
static scene, 0.75 while walking, 3.4 while generating new chunks (the
integrated server's worker threads).

## 6. Rendering at unlimited FPS (interrupted campaign: n = 1–2, descriptive)

`fps_avg` and frame-time percentiles from MangoHud's per-frame log (CPU-side
frame intervals, not GPU execution time):

| Phase | Metric | B0 (n=1) | B2 (n=2) | B2U4 (n=2) | B2U5 (n=1) | B2U6 (n=1) |
| --- | --- | --- | --- | --- | --- | --- |
| static | `fps_avg` | 2,937 | 2,731 | 2,680 | 2,685 | 2,747 |
| static | `frametime_p50` / `p99` (ms) | 0.330 / 0.500 | 0.354 / 0.581 | 0.362 / 0.575 | 0.361 / 0.556 | 0.352 / 0.588 |
| rotate | `fps_avg` | 2,873 | 2,658 | 2,610 | 2,569 | 2,677 |
| path | `fps_avg` | 2,719 | 2,517 | 2,468 | 2,421 | 2,488 |
| path | `fps_1pct_low` | 741 | 690 | 661 | 631 | 605 |
| path | `frametime_p99` / `p999` (ms) | 0.825 / 2.12 | 0.912 / 2.09 | 0.862 / 2.34 | 0.881 / 2.42 | 0.925 / 2.29 |
| entities | `fps_avg` | 1,121 | 1,101 | 1,088 | 1,090 | 1,096 |
| newchunks | `fps_avg` | 2,808 | 2,748 | 2,632 | 2,673 | 2,568 |
| newchunks | `frametime_p99` (ms) | 1.31 | 1.31 | 1.53 | 1.38 | 1.61 |

The pilot (B2U5, same environment, separate campaign) measured `fps_avg`
2,740 (static), 2,646 (rotate), 2,494 (path), 1,102 (entities), 2,716
(newchunks).

**Limiting factor (BL-B2).** At unlimited FPS the GPU is 37–72 % busy at
1.5–2.4 GHz average core clock while the game process uses 1.2–1.8 cores
outside `newchunks`: the client is bound by its render thread (CPU), not
by the GPU, the reverse of the GPU-bound mobile iGPU. Here `world-v1` at
1280×720 is already a CPU-bound workload; no lower-resolution variant was
needed. A frame lasts about 0.35 ms, so 3 % of `fps_avg` is about 11 µs per
frame.

GPU memory: 1,734–2,038 MiB of VRAM in use (all configurations). Integrated
server: TPS 20.0 in every existing-terrain phase, 20.1 in `newchunks`; MSPT
2.2–4.7 ms average.

## 7. Thermal and environment

| Campaign | CPU start → end (°C) | CPU max in phases | GPU start → end | CPU mean MHz (start / end) | Load average (1 min) |
| --- | --- | --- | --- | --- | --- |
| 30 FPS | 34–41 → 56–60 | 41–63 | 42–44 → 44–46 | 2,540–3,812 / 2,735–3,509 | 0.4–4.5 |
| unlimited | 36–46 → 63–65 | 52–67 | 41–46 → 47–48 | 2,608–3,831 / 2,874–3,823 | 0.5–3.5 |

No thermal limit approached (k10temp Tctl, amdgpu edge); no frequency
collapse in the start/end samples (per-phase frequency is not traced). The
PO's desktop session was in use (load average up to 4.5); the game ran on
the secondary output without focus. 20 s pause between runs, 120 s between
the stages.

## 8. Limitations

- Unlimited-FPS rendering n = 1–2 (outage): FPS and frame-time budgets
  cannot be evaluated from it; no B0/B3 FPS reference with n ≥ 3.
- n = 3 for startup, memory and 30 FPS: effects of a few percent are
  detectable, smaller ones are not; single slow startup runs widen means.
- MangoHud frame times are CPU-side present intervals; GPU execution time
  per frame is not measured (no timer queries).
- MSPT figures are JFR per-second averages; allocation rate misses
  short-lived threads; CPU frequency sampled only at run start and end.
- The feature probes (`bench.py features`) were not run in B1 (planned after
  the stages; not run after the outage).
- Creative mode hides the food bar: Food HUD is not exercised.

## 9. Reproduction

```sh
./gradlew collectJars          # dist/ = the R2.4 build 95f2e22a…
# saved builds for SCENARIO@BUILD: benchmarks/local/artifacts/<sha256>/unified-client-*.jar,
# rebuilt with ./gradlew collectJars at a commit listed in unified-builds.json reproduced_at
J=/usr/lib/jvm/java-25-openjdk/bin/java
python3 -I benchmarks/bench.py --machine desktop-reference --java $J install
python3 -I benchmarks/bench.py --machine desktop-reference --java $J fixture
python3 -I benchmarks/bench.py --machine desktop-reference --java $J run --kwin-output HDMI-A-1 \
    --scenarios B0,B1,B2,B3,B5@R2.2,B5@R2.3,B2U4,B2U5,B2U6,B3U5 --cold --repeat 3 --fps 30 --campaign <name>
python3 -I benchmarks/bench.py --machine desktop-reference --java $J run --kwin-output HDMI-A-1 \
    --scenarios B0,B2,B2U4,B2U5,B2U6 --repeat 5 --fps unlimited --campaign <name>
python3 -I benchmarks/bench.py compare --where campaign=b1-desktop-30fps --where cache_state=warm \
    --a scenario=B2 --b scenario=B2U5
```

Each `world-v1` run takes about 2 min 25 s plus the pause: the 30 FPS
campaign took 1 h 38 min, a complete unlimited campaign would take about
1 h.
