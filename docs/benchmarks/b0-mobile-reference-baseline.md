# B0: client performance baseline, `mobile-reference` (2026-12-08)

Status: measurements **Verified 2026-12-08** (raw data in
`benchmarks/results/`); budgets and backlog items **[Proposed]**.
Method: [methodology.md](methodology.md). Commit measured: `ff23128`, Unified JAR `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` built from the
working tree of B0 (SHA-256 `dd87fdffd4c9…` in every run row; `git_dirty=yes` because the
harness itself was uncommitted while measuring; production sources were
unchanged).

## 1. Environment

Profile `mobile-reference` ([JSON](../../benchmarks/profiles/mobile-reference.json)),
fingerprint `mobile-reference-2ad55f92db`
([JSON](../../benchmarks/environments/mobile-reference-2ad55f92db.json)):

| Item | Value |
| --- | --- |
| Machine | Acer Aspire A515-47 laptop |
| CPU | AMD Ryzen 5 5625U, 6 cores / 12 threads, up to 4.39 GHz |
| GPU | Integrated Radeon (Renoir), 512 MiB carve-out; OpenGL 4.6 radeonsi, Vulkan 1.4.363 RADV, Mesa 26.3.1 |
| Memory | 22.9 GiB visible (24 GB installed, 16 + 8 GB per the PO); speed and topology unavailable without root |
| Storage | NVMe SSD, WD Green SN350 1 TB |
| OS | CachyOS, kernel 7.3.8-1-cachyos, KDE Plasma on Wayland |
| Display | eDP-1 1920×1080 at 60 Hz; game window 1280×720 |
| Java | Eclipse Adoptium Temurin 25.0.5.1+2-LTS, `-Xms4G -Xmx4G`, G1 |
| Game | Minecraft 26.3, OpenGL backend, render/simulation distance 12, VSync off, FPS unlimited (260 step) |
| Loader stack | Fabric Loader 0.20.1, Fabric API 0.166.2+26.3, Fabric Language Kotlin 1.14.2+kotlin.2.4.21 |
| Power | AC, power profile `performance`, governor `performance` for every counted run (the first pilot ran on battery / `balanced`) |
| Temperatures | CPU 70–77 °C at run start, 88–92 °C at run end (k10temp); see §9 |
| Background load | 1-minute load average 2.8–4.4 at run start (desktop session in use) |

## 2. Resource-limit enforcement

Inspected the Gradle gate (root `build.gradle.kts`) and `tests/packaged/mclaunch.py`.
Demonstrated issues, all fixed in `build: support explicit benchmark FPS overrides`:

| Finding | Evidence | Fix |
| --- | --- | --- |
| Not atomic: count, then launch | 6 synthetic launchers started together reached **6** marked JVMs (limit 3) with the old logic (`test_gate.py`) | Machine-wide slot files locked under a gate lock (POSIX locks, shared by Gradle and Python, released by the kernel when the holder dies); peak 3 with the new gate |
| Non-Java processes counted and killable | The old gate counted 3 "instances" for 1 JVM and sent SIGTERM to the agent's own shell, whose command line mentioned the marker | Only Java processes with a marker count |
| Active tests could be stopped as orphans | Old rule: "parent is not GradleDaemon/mclaunch" → a test launched by any other live process (a shell, an IDE) was an orphan | Orphan only when re-parented to init or the user's service manager |
| Benchmark could overlap other tests | No notion of exclusivity | A benchmark reserves all 3 slots |
| FPS override could become a default | `-Punified.test.uncappedFps` was readable from `gradle.properties` | `-Punified.benchmark.fps` accepted only on the command line; cap written back after the run |
| Same-process double reservation (found by the new tests) | A second reservation in one process re-locked its own slot (POSIX semantics) | Owned slots tracked in-process (Python) and in the build service (Gradle) |

Verified: `test_gate.py` 8/8 (concurrency, exclusivity, unmanaged instances
counted, Java↔Python lock interoperability, orphan rules, FPS restore); a
Gradle game test waited while Python held every slot and started when they
were released. Personal Minecraft and Prism processes are never matched
(marker + Java + not Prism). No orphan remained after any run.

## 3. Runs

Campaign `b0-20261208-mobile`, workload `world-v1` v1, fixture
`33db9b132b37ac85` (seed 20261208), FPS unlimited:

- cold round B0, B3, B4, B5, B6 (fresh shader cache), then 3 warm rounds
  with rotating order: **20 runs, all `ok`**;
- B1 and B2: one warm run each (informative, no statistics);
- feature probes: one run each of three game tests (`feature-probes-v1`);
- pilots: one `interrupted` (survival draft: the player died in
  `newchunks`; workload changed to creative) and one later marked `invalid`
  in `corrections.csv` (GC parser bug, below).

Not run (time budget of about one hour agreed with the PO): a 30 FPS
capped campaign, more than one B1/B2 run, the profiled run (cancelled).

Values below are mean ± sample standard deviation over the 3 warm runs
(n=1 where marked).

## 4. Startup and shutdown (warm, ms from process start)

| Metric | B0 | B1 (n=1) | B2 (n=1) | B3 | B4 | B5 | B6 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `startup.mods_resolved` | — | 1635 | 1644 | 1702 ± 2 | 1708 ± 21 | 1705 ± 18 | 1712 ± 8 |
| `startup.window_created` | 6493 ± 53 | 6866 | 8681 | 8884 ± 184 | 8963 ± 89 | 8860 ± 70 | 8960 ± 176 |
| `startup.client_ready` | 10382 ± 126 | 10661 | 12661 | 12832 ± 242 | 12942 ± 144 | 12853 ± 202 | 12929 ± 228 |
| `world.ready` | 12411 ± 190 | 12616 | 14593 | 14761 ± 244 | 14854 ± 84 | 14759 ± 157 | 14864 ± 205 |
| `world.load` | 2029 ± 69 | 1955 | 1932 | 1929 ± 97 | 1912 ± 73 | 1906 ± 62 | 1934 ± 33 |
| `startup.unified_component_init` | — | — | — | — | 72 ± 4 | 77 ± 1 | 85 ± 8 |
| `shutdown.close_to_exit` | 2173 ± 93 | 2168 | 2432 | 2124 ± 26 | 2213 ± 54 | 2151 ± 79 | 2213 ± 137 |

Cold (n=1): `client_ready` B0 10343, B3 12719, B4 13019, B5 12949, B6 12992;
`world.ready` B0 12331, B3 14651, B4 14895, B5 14965, B6 15001. Cold and warm
differ little because the OS page cache is not dropped (§9).

- Unified's incremental startup (B3 → B5) is **+21 ms on `client_ready`
  (+0.16 %), −2 ms on `world.ready`**: inside the noise (sd ≈ 200 ms).
  B4 and B6 are +110 and +98 ms, also within noise. Unified's own component
  start is 72–85 ms; this is the only startup cost that can be attributed
  to it with confidence.
- The loader stack costs far more: Fabric API adds ≈ 2.0 s before the
  window (B1 → B2), Fabric Loader ≈ 0.3 s (B0 → B1, n=1), FLK ≈ 0.2 s.
- `startup.first_log` is not comparable between vanilla (3.06 s) and Fabric
  (1.51 s): Fabric logs before the game bootstrap, vanilla after it.

## 5. Rendering (warm, FPS unlimited)

GPU busy 88–94 % in the existing-terrain phases: **the workload is GPU-bound
on this iGPU at 1280×720**, so CPU-side overhead mostly hides behind GPU
time.

| Phase | Metric | B0 | B3 | B4 | B5 | B6 |
| --- | --- | --- | --- | --- | --- | --- |
| static | `fps_avg` | 434.8 ± 2.4 | 439.0 ± 1.6 | 435.5 ± 5.3 | 436.1 ± 1.4 | 437.1 ± 0.8 |
| static | `fps_1pct_low` | 228 ± 22 | 268 ± 6 | 242 ± 18 | 246 ± 13 | 247 ± 15 |
| static | `frametime_p99` (ms) | 3.2 ± 0.1 | 3.0 ± 0.0 | 3.1 ± 0.2 | 3.1 ± 0.1 | 3.1 ± 0.1 |
| rotate | `fps_avg` | 377.8 ± 2.5 | 375.0 ± 0.1 | 373.9 ± 3.7 | 375.5 ± 1.9 | 375.7 ± 1.3 |
| rotate | `frametime_p99` (ms) | 4.0 ± 0.1 | 4.3 ± 0.4 | 4.1 ± 0.1 | 4.1 ± 0.1 | 4.1 ± 0.0 |
| path | `fps_avg` | 328.5 ± 2.1 | 326.4 ± 3.9 | 327.7 ± 3.0 | 327.2 ± 2.9 | 329.3 ± 1.5 |
| path | `fps_1pct_low` | 105 ± 2 | 83 ± 13 | 100 ± 5 | 92 ± 7 | 98 ± 3 |
| path | `frametime_p99` (ms) | 7.0 ± 0.2 | 7.3 ± 1.0 | 7.0 ± 0.6 | 7.0 ± 0.3 | 6.8 ± 0.1 |
| entities | `fps_avg` | 411.8 ± 1.6 | 409.5 ± 3.9 | 410.2 ± 1.0 | 408.7 ± 3.0 | 412.3 ± 0.9 |
| entities | `frametime_p99` (ms) | 3.3 ± 0.2 | 3.4 ± 0.3 | 3.3 ± 0.1 | 3.5 ± 0.3 | 3.2 ± 0.2 |
| newchunks | `fps_avg` | 428 ± 51 | 428 ± 42 | 422 ± 26 | 440 ± 20 | 437 ± 7 |
| newchunks | `fps_1pct_low` | 66 ± 9 | 71 ± 8 | 73 ± 5 | 72 ± 6 | 73 ± 4 |
| newchunks | `frametime_p99` (ms) | 8.9 ± 1.1 | 8.4 ± 0.8 | 8.5 ± 0.2 | 8.3 ± 0.5 | 8.4 ± 0.2 |

B1/B2 (n=1) are in `measurements.csv`; B1's `path` run is an outlier
(1 % low 27 FPS, MSPT 13 ms) and is not interpreted.

`bench.py compare` B3 → B5: every rendering difference is "inconclusive"
except `static`: `fps_avg` −0.66 % (−2.9 FPS, ≈ +15 µs per frame),
`frametime_p99` +5.3 % (+0.16 ms), `fps_1pct_low` −8.4 %, flagged "possible
regression" with n=3. B4 and B6 show the same small `static` dip, but no
other phase does, and B3's `static` 1 % low is the tightest group of the
campaign. Classification: **potential, not confirmed** (§10).

`newchunks` FPS is higher than `path` because freshly generated chunks are
not yet meshed; its frame times are dominated by generation spikes.

## 6. CPU, GPU and memory

| Metric (warm) | B0 | B3 | B4 | B5 | B6 |
| --- | --- | --- | --- | --- | --- |
| `cpu.process_cores` static / path / newchunks | 1.2 / 2.1 / 6.2 | 1.2 / 2.1 / 6.1 | 1.2 / 2.1 / 6.2 | 1.2 / 2.1 / 6.1 | 1.2 / 2.1 / 6.2 |
| `gpu.load_avg` static (%) | 88.3 | 88.4 | 88.2 | 88.3 | 88.3 |
| `gpu.vram_used_max` (MiB) | 474 | 474–476 | 473–474 | 468–475 | 473 |
| `jvm.alloc_rate` static / newchunks (MiB/s) | 132 / 488 | 133 / 492 | 132 / 505 | 136 / 498 | 133 / 503 |
| `process.rss` static (MiB) | 4180 ± 24 | 4138 ± 51 | 4188 ± 15 | 4195 ± 10 | 4171 ± 65 |
| `process.rss_peak` (MiB) | 4525 ± 27 | 4551 ± 53 | 4579 ± 15 | 4587 ± 31 | 4526 ± 29 |
| startup `heap.after_gc_max` (MiB) | 216 | 174 | 177 | 175 | 178 |
| startup `gc.count` / pause total (ms) | 18 / 275 | 18 / 292 | 18 / 292 | 18 / 290 | 18 / 286 |

- RSS is dominated by the 4 GiB heap as it gets touched. B5 is ≈ +60 MiB
  over B3 in every phase (flagged in several phases), B4 ≈ +40, B6 ≈ +30
  (peak −25): **memory overhead around 30–60 MiB RSS, not confirmed**;
  heap after GC shows no Unified difference.
- During phases only 0–3 young collections happen (≤ 80 ms in total); the
  numbers are too few to compare.
- GPU time per frame is not measured (no timer queries); `gpu.load_avg` is
  busy share only.

## 7. Integrated server

TPS 20.0 in every existing-terrain phase and 20.2 in `newchunks` (the
data pack's phase is tick-bound, so a slightly early end marker gives >20),
for every configuration. MSPT (JFR per-second averages), warm:

| Phase | B0 | B3 | B4 | B5 | B6 |
| --- | --- | --- | --- | --- | --- |
| static | 6.8 ± 0.2 | 6.9 ± 0.1 | 7.0 ± 0.3 | 7.2 ± 0.1 | 6.9 ± 0.3 |
| path | 6.6 ± 0.1 | 7.4 ± 0.4 | 7.3 ± 0.4 | 7.5 ± 0.4 | 7.1 ± 0.2 |
| newchunks | 12.3 ± 0.8 | 12.4 ± 0.7 | 12.2 ± 0.5 | 12.0 ± 0.5 | 13.5 ± 0.7 |

No material tick regression from Unified. Save duration is inside
`shutdown.close_to_exit` (≈ 2.1–2.2 s for all; FastQuit, on in B5/B6 and off
in B4, makes no visible difference on game exit, which waits for saves).

## 8. Feature probes (development game tests, 30 FPS, n=1)

| Metric | Value |
| --- | --- |
| Enhanced Statistics: prepare 3,000 rows | 30.8 ms |
| Enhanced Statistics: sort 3,000 rows by value | 0.79 ms |
| Enhanced Statistics: search 3,000 rows | 0.35 ms |
| Enhanced Statistics: read the real counter | 0.95 ms |
| Inventory Search: cold index, 90 slots (median / best) | 228 / 192 µs |
| Inventory Search: unchanged per-tick refresh | 9.4 µs |
| Inventory Search: query fold + match | 11.0 µs |
| Inventory Tabs: click to new screen | 8.4 ticks (integrated server round trip) |

Absolute latencies in a development run; no vanilla equivalent. Settings
open/search/apply, Target Info cache, Food HUD rendering, Fast IP Ping and
FastQuit have no probe yet (§12).

## 9. Limitations

- **GPU-bound workload**: at 1280×720 on the iGPU, CPU-side render
  overhead is masked; a CPU-bound variant (lower resolution or render
  distance) is needed to see small per-frame costs.
- **n = 3** warm runs per configuration: only effects of a few percent are
  detectable; most differences are inconclusive by design.
- **Thermals**: CPU 88–92 °C at the end of each run; throttling was not
  measured (no frequency trace). The rotating order spreads its effect.
- **Background load**: the desktop session was in use (load 2.8–4.4).
- "Cold" does not drop the OS page cache (needs root).
- MSPT percentiles are of per-second averages; allocation rate misses
  short-lived threads; GPU per-frame time not measured.
- Creative mode hides the food bar: Food HUD is not exercised by `world-v1`.
- The fixture's passive mobs and villagers are not frozen (a villager died
  in the pilot); the start state is identical, the frames are not.
- B1/B2 single runs; no 30 FPS campaign; the profiled run was not taken.
- Every run row has `git_dirty=yes`: the harness was uncommitted while
  measuring (production code unchanged).
- Harness defect found and fixed during B0: GC times use the JVM locale's
  decimal comma (pt-BR); the pilot's `gc.*` values were wrong and that run
  is `invalid` in `corrections.csv`. All campaign runs used the fix.

## 10. Bottlenecks

| Finding | Class | Component | Reproduction | Impact | Evidence | Next step | Complexity / risk |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Static-scene frame time slightly worse with Unified | Potential | Unified client, per-frame hooks (HUD/render Mixins) | `compare --a scenario=B3 --b scenario=B5 --phase static` | −0.66 % FPS avg, +0.16 ms p99 (n=3) | Not seen in other phases nor consistently in B4/B6 | Profiled run (`run --profile`), then a CPU-bound workload variant (BL-B2) | Low / low (measurement only) |
| RSS +30–60 MiB with Unified | Potential | Unified classes, Mixins, caches | `compare … --metric process.rss` | ≈ 1 % of RSS | Heap after GC unchanged | Native-memory/class-loading breakdown (NMT, JFR class statistics) | Low / low |
| Fabric API ≈ 2.0 s of startup | Confirmed (outside Unified) | Fabric API | B1 → B2 `client_ready` | +2.0 s (n=1) | Consistent with B3 n=3 | Re-measure with n≥3; relevant to R3/R4 dependency decisions, not to Unified code | — |
| `newchunks` frame-time spikes | Measurement noise / vanilla | World generation | `newchunks` phase | p99.9 20–25 ms in all configurations | Same in B0 | None for Unified | — |

No confirmed Unified bottleneck. Nothing was optimized in B0, and no Rust
migration is justified by these data.

## 11. Recommended budgets [Proposed]

| Budget | Proposal | B0 status |
| --- | --- | --- |
| Startup (B3 → B5 `world.ready`) | ≤ 200 ms, and Unified component start ≤ 100 ms | Met (−2 ms ± noise; 77 ms) |
| Average FPS (B3 → B5, any phase) | regression < 3 % | Met (worst −0.66 %) |
| Frame time p99 | regression < 5 % | Borderline in `static` (+5.3 %, n=3, not confirmed); met elsewhere |
| Integrated server | TPS 20, MSPT within B3 ± 1 ms | Met |
| Memory | RSS ≤ +100 MiB, heap after GC ≤ +20 MiB over B3 | Met (+30–60 MiB RSS) |
| Disabled features | B4 ≈ B3 within noise | Met |

These are engineering targets for comparisons, not CI gates.

## 12. Backlog and checkpoints

Backlog items BL-B1 to BL-B5 ([technical backlog §A11](../development/technical-backlog.md#a11-performance-benchmarks)).
Re-run `world-v1` (B3, B4, B5, B6 at least, n≥3) and compare with
`b0-20261208-mobile` at: R2.3 (Settings in Java), R2.4 (Kotlin runtime
removed: B3's FLK disappears, so compare B2 + Unified), R3 (build
profiles), R4 (universal packaging), MDA2 (FFM/Rust), and any Vulkan,
upscaling or LOD work (then also with `preferredGraphicsBackend:"vulkan"`
as a separate context). A desktop profile (`desktop-reference`) gets its own
baseline when measured there; it is never compared with this one as
equivalent.

## 13. Reproduction

```sh
./gradlew collectJars
python3 -I benchmarks/bench.py install && python3 -I benchmarks/bench.py fixture
python3 -I benchmarks/bench.py run --scenarios B0,B3,B4,B5,B6 --cold --repeat 3 --fps unlimited --campaign <name>
python3 -I benchmarks/bench.py run --scenarios B1,B2 --repeat 1 --fps unlimited --campaign <name>
python3 -I benchmarks/bench.py features --repeat 1 --campaign <name>
python3 -I benchmarks/bench.py compare --where campaign=b0-20261208-mobile --where cache_state=warm \
    --a scenario=B3 --b scenario=B5
```
