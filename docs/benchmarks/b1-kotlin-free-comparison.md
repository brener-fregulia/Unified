# B1: Kotlin-free performance validation (`desktop-reference`, 2026-12-09)

Status: measurements **Verified 2026-12-09**; findings classified below;
backlog items **[Proposed]**. B1 was authorised by the PO on 2026-12-09
after R2.4 was approved. Environment, raw tables and reproduction:
[desktop reference baseline](desktop-reference-baseline.md). Method:
[methodology.md](methodology.md).

**The planned campaign did not complete.** A power outage at 15:55 UTC
stopped the unlimited-FPS stage after 7 of 25 runs; the PO decided to close
B1 with the data collected (2026-12-09) and accepts the reduced sample.
Startup, memory and fixed-30-FPS comparisons are complete (n = 3 per
configuration); unlimited-FPS rendering has n = 1–2 and is not used for
verdicts.

## 1. Product Owner decisions recorded (B1 brief, 2026-12-09)

- R2.4 is approved; production implementation and runtime are Kotlin-free;
  the Gradle Kotlin DSL stays allowed; historical Kotlin spikes may stay.
- The performance budgets stay approved; B1 is authorised.
- Minecraft stays 26.3 and the version `26.3.0-alpha.1-SNAPSHOT` throughout
  B1; EULA blockers unchanged; BL-T1 stays open; manual QA is the PO's.
- After the outage: no restart of the campaign and no further benchmark
  instances; B1 closes on the surviving data; the benchmark-duration and
  recovery improvements below are recorded as proposals only.

## 2. Artifacts and sample

| Build | Commit (first / reproduced at) | Size | SHA-256 | Kind |
| --- | --- | --- | --- | --- |
| R2.2 | `ff23128` / `ff23128` | 880,926 B | `dd87fdffd4c93ef4ead05e18a54ebd0c6de90212a3b3bde6ac9d0a7dbacfd9c4` | Kotlin Settings classes; FLK required |
| R2.3 | `c00e930` / `a8a395b` | 834,704 B | `024261ed264d4254e120ee98d6e008e3a2def93689499119d0743e013decfcb1` | Java only; FLK still declared |
| R2.4 | `4bfa11d` / `ec14f71`, `9a7cf45` | 834,677 B | `95f2e22aee083583289c74c8c20aabe2102acd81c6298cfa796c04baccfb566e` | Kotlin-free |

All three hashes match the brief. B1 rebuilt `ff23128` and `a8a395b` in fresh
worktrees without the build cache and got byte-identical JARs; the measured
copies are kept in `benchmarks/local/artifacts/<sha256>/` and selected with
`--scenarios B5@R2.2` ([methodology §3](methodology.md#3-configurations)).
Every run row records `artifact_sha256`, its `stack` and
`unified=<milestone> <sha> <kind>` in `notes`.

| Campaign | Runs | Measurements | Per configuration |
| --- | --- | --- | --- |
| `b1-pilot-desktop` | 1 | 152 | B2U5 1 (unlimited) |
| `b1-desktop-30fps` | 40 | 6,252 | 1 cold + 3 warm each of 10 |
| `b1-desktop-unlimited` | 7 | 1,068 | B0 1, B2 2, B2U4 2, B2U5 1, B2U6 1 (planned 5 each) |
| **B1 total** | **48** | **7,472** | all `ok`; 1 further run cut off by the outage, no row |

Verdicts follow `bench.py compare`: one value per run; a difference larger
than twice its standard error is a signal. In this report:
**confirmed** = signal with n = 3 that is reproduced by an independent
comparison (another pair of configurations or campaign);
**possible** = signal in one n = 3 comparison only; **inconclusive** =
within noise or n < 3; **not comparable** = different context.

## 3. Startup

Warm, n = 3, 30 FPS campaign; mean (median) in ms from process start.

| Metric | B0 | B1 | B2 | B3 | B5@R2.2 | B5@R2.3 | B2U4 | B2U5 | B2U6 | B3U5 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `mods_resolved` | — | 1,384 (1,385) | 1,399 (1,398) | 1,438 (1,439) | 1,440 (1,442) | 1,432 (1,431) | 1,407 (1,406) | 1,402 (1,402) | 1,397 (1,397) | 1,439 (1,439) |
| `window_created` | 4,330 (4,336) | 4,399 (4,403) | 5,382 (5,388) | 5,492 (5,480) | 5,631 (5,552) | 5,551 (5,534) | 5,504 (5,493) | 5,483 (5,459) | 5,484 (5,501) | 5,558 (5,541) |
| `client_ready` | 6,622 (6,522) | 6,815 (6,469) | 7,529 (7,525) | 7,693 (7,684) | 8,112 (8,111) | 7,754 (7,779) | 7,761 (7,678) | 7,669 (7,664) | 7,842 (7,742) | 7,811 (7,820) |
| `world.ready` | 8,647 (8,557) | 8,854 (8,557) | 9,535 (9,501) | 9,679 (9,670) | 10,051 (10,025) | 9,754 (9,787) | 9,746 (9,635) | 9,656 (9,636) | 9,802 (9,648) | 9,793 (9,820) |

## 4. Comparisons

### A. Loader overhead (B0 → B1 → B2 → B3)

| Step | `window_created` | `client_ready` (median) | `world.ready` (median) | Loaded classes | Verdict |
| --- | --- | --- | --- | --- | --- |
| Vanilla → Fabric Loader | +68 ms | −53 ms | 0 ms | +991 | window: possible; rest inconclusive (B1 has one slow run) |
| Fabric Loader → Fabric API | **+983 ms** | **+1,056 ms** | **+944 ms** | +2,599 | **confirmed** (window ±14/±27 ms; also n=1 on mobile) |
| Fabric API → FLK | +110 ms | +159 ms | +169 ms | −28 | **confirmed** (+39 ms `mods_resolved`, +145 ms `world.ready`; reproduced by B2U5 → B3U5) |

B0's mobile finding "Fabric API ≈ 2 s" (n = 1) is **confirmed in kind with
n = 3**: on this faster CPU Fabric API costs about **1.0 s**, all of it
before the first window (its mod initialisation and resource/registry
work), and it is the largest single startup cost of any stack measured.
Fabric Loader alone costs about 70 ms before the window. Fabric Language
Kotlin costs about 40 ms of mod resolution and about 150 ms to the world
when installed, without loading its classes (class count unchanged).

### B. Settings language migration (B5@R2.2 → B5@R2.3, both with FLK)

| Metric | R2.2 | R2.3 | Diff | Verdict |
| --- | --- | --- | --- | --- |
| `mods_resolved` | 1,440 | 1,432 | −8 ms | possible improvement (tiny) |
| `client_ready` (median) | 8,111 | 7,779 | −332 ms | inconclusive (R2.2 has two slow runs: 8,445, 8,111) |
| `world.ready` (median) | 10,025 | 9,787 | −238 ms | inconclusive |
| `unified_component_init` | 47.3 | 44.3 | −3 ms | inconclusive |
| `jvm.classes_loaded_ready` | 35,325 | 35,287 | −38 | inconclusive |
| `process.rss_peak` | 4,760 | 4,731 | −29 MiB | inconclusive |
| 30 FPS CPU, allocation, MSPT, RSS (all phases) | | | | inconclusive, except `newchunks` MSPT −0.50 ms (possible improvement) |

Java Settings is not slower than Kotlin Settings anywhere; the direction of
startup favours R2.3 but is not supported by n = 3.

### C. Kotlin runtime removal (B5@R2.3 → B2U5@R2.4)

| Metric | R2.3 + FLK | R2.4, no FLK | Diff | Verdict |
| --- | --- | --- | --- | --- |
| `mods_resolved` | 1,432 | 1,402 | −30 ms | **confirmed improvement** (−35 ms in the R2.4 checkpoint) |
| `window_created` | 5,551 | 5,483 | −68 ms | inconclusive |
| `client_ready` | 7,754 | 7,669 | −85 ms | inconclusive (R2.4 checkpoint −107 ms, also inconclusive) |
| `world.ready` | 9,754 | 9,656 | −98 ms | **possible improvement** (same sign, similar size in two campaigns, neither beyond noise) |
| Classes, heap, RSS, GC | | | | inconclusive |
| 30 FPS efficiency | | | | inconclusive; `static`/`path` p99 frame pacing +0.26/+0.44 ms flagged, not meaningful at a 33 ms cap |

The classes are byte-identical (R2.4 changed only `fabric.mod.json`), so
the gain is the dependency Fabric no longer resolves and loads: about
30 ms for certain and about 100 ms to the world, which is the size of the
FLK cost in comparison A.

### D. Kotlin coexistence (B2U5 → B3U5, both R2.4)

`mods_resolved` +37 ms (**confirmed**), `client_ready` +143 ms and
`world.ready` +138 ms (**confirmed**, the same size as B2 → B3), classes
+56, component init 42 → 45 ms (inconclusive), RSS, heap, 30 FPS
efficiency inconclusive. Installing FLK next to Unified costs what FLK
costs without Unified; it does not change Unified's behaviour or
initialisation.

### E. Current Unified overhead (B2 → B2U4 / B2U5 / B2U6)

| Metric | B2U4 (all off) | B2U5 (default) | B2U6 (all on) | Verdict |
| --- | --- | --- | --- | --- |
| `window_created` | +122 ms | +101 ms | +102 ms | possible regression (beyond noise for all three; the R2.4 checkpoint measured +51 ms within noise) |
| `client_ready` mean / median | +232 / +153 ms | +140 / +139 ms | +313 / +217 ms | B2U5 possible; B2U4, B2U6 inconclusive (one slow run each) |
| `world.ready` mean / median | +211 / +134 ms | +121 / +135 ms | +267 / +147 ms | B2U5 possible; B2U4, B2U6 inconclusive |
| `unified_component_init` | 38.0 ms | 42.3 ms | 45.7 ms | — |
| Loaded classes | +163 | +247 | +254 | different (Unified's own classes) |
| Startup heap after GC | +3.0 MiB | +2.0 MiB | +2.7 MiB | inconclusive |
| `process.rss_peak` | +3 MiB | +8 MiB | −13 MiB | inconclusive |
| 30 FPS CPU cores (static / path / newchunks) | 0.296 / 0.739 / 3.40 vs 0.314 / 0.738 / 3.37 | 0.291 / 0.747 / 3.41 | 0.297 / 0.746 / 3.38 | inconclusive (B2U4 static −6 % flagged better) |
| 30 FPS allocation | −2.5 % path | −4.4 % static, −2.4 % path | −1.4 % newchunks | flagged "better", not explained; treat as inconclusive |
| 30 FPS MSPT | +0.30 ms entities, +0.39 ms newchunks | +0.14 ms entities | inconclusive | B2U4 possible (MSPT, but ≤ 0.4 ms) |
| Unlimited `fps_avg` (n = 1–2) | −1.9 / −1.8 / −2.0 / −1.2 / −4.2 % | −1.7 / −3.3 / −3.8 / −1.0 / −2.7 % | +0.6 / +0.7 / −1.2 / −0.4 / −6.5 % | inconclusive (static, rotate, path, entities, newchunks) |

Unified's startup cost is about **100–140 ms** with the default
configuration (the R2.4 checkpoint: about 30 ms; both inside the budget),
of which about 40–45 ms is its own component initialisation and the rest
Mixin application and loading ~250 classes before the window. Disabling
every feature (B2U4) does not remove it, because the Mixins stay
(methodology §3).

## 5. Rendering, CPU-bound regime and fixed FPS

- **Fixed 30 FPS (BL-B3, n = 3):** every configuration holds 30.0 FPS and
  TPS 20; process CPU 0.27–0.31 cores static, 0.73–0.76 walking,
  3.37–3.43 generating chunks; allocation 41–43 MiB/s static. Unified and
  FLK cause no measurable change in CPU, allocation, MSPT or memory at a
  fixed frame rate.
- **Unlimited FPS (n = 1–2):** the desktop renders `world-v1` at about
  2,400–2,950 FPS (1,100 FPS in `entities`), render-thread bound (GPU
  37–72 % busy). Fabric API costs about 7 % of frames in static, rotate and
  path (B0 → B2; one B0 run). Unified's per-frame cost appears as 0–4 %
  (≤ about 10 µs per frame) with an inconsistent sign across runs: the
  pilot and B2U6 runs match B2. Not interpretable without n ≥ 3.
- **Integrated server:** TPS 20.0 (20.1 in `newchunks`, tick-bound data pack
  phase) in every run; MSPT averages 1.7–4.8 ms; no configuration differs
  by more than 0.4 ms.
- **GPU memory:** 1,734–2,038 MiB of VRAM, no configuration-dependent pattern.

## 6. Budgets (Unified vs B2, the equivalent stack since R2.4)

| Budget | Target | B1 result | Status |
| --- | --- | --- | --- |
| Incremental startup | ≤ 200 ms | B2U5 `world.ready` +121 ms (median +135); `client_ready` +140 ms | **Met** (default configuration); B2U4/B2U6 means exceed 200 ms only through one slow run each (medians +134/+147) |
| Component initialisation | ≤ 100 ms | 38–46 ms | **Met** |
| Average FPS regression | < 3 % | 30 FPS: 0 %; unlimited: n = 1–2 | **Not evaluated** (30 FPS cannot show it; unlimited sample too small) |
| Frame time p99 regression | < 5 % | unlimited n = 1–2 | **Not evaluated** |
| Integrated-server TPS | 20 | 20.0 in every phase and configuration | **Met** |
| MSPT overhead | ≤ 1 ms | ≤ +0.4 ms in any phase | **Met** |
| Additional RSS | ≤ 100 MiB | peak +8 MiB, phases −22 to +18 MiB (noise ±10–40) | **Met** |
| Additional heap after GC | ≤ 20 MiB | +2 to +3 MiB | **Met** |
| Disabled features ≈ no Unified | within noise | B2U4: startup like B2U5 (Mixins stay), 30 FPS efficiency within noise, MSPT +0.3–0.4 ms flagged | **Partly**: efficiency yes; startup cost remains |

## 7. Findings

| Finding | Class | Evidence | Next step |
| --- | --- | --- | --- |
| Fabric API ≈ 1.0 s before the first window on desktop (≈ 2 s on mobile) | Confirmed, outside Unified | Comparison A | S0 input; dependency decisions (R3/R4) |
| FLK ≈ 40 ms resolution and ≈ 150 ms to the world when installed | Confirmed | A, C, D | None: Unified no longer requires it (R2.4) |
| Unified ≈ 100–140 ms before the world (≈ 100 ms before the window) | Possible (one campaign beyond noise, one within) | E; R2.4 checkpoint | S0: attribute Mixin application vs class loading; within budget |
| Unified per-frame cost in the CPU-bound regime | Inconclusive | Unlimited n = 1–2, inconsistent sign | Complete the unlimited stage (n ≥ 5) and profile (BL-B1) |
| Slow single startups (+0.4–1 s between window and `client_ready`) | Inconclusive, not configuration-specific (B1, B2U4, B2U6, B5@R2.2) | §3 | Watch in later campaigns; likely environment (desktop in use) |
| Mobile RSS +30–60 MiB (BL-B4) | Not reproduced on desktop | §4 E | Keep BL-B4 for NMT attribution if it reappears |

No confirmed Unified bottleneck. Nothing was optimised in B1 and no
production code changed.

## 8. Observations for S0 (startup discovery; nothing implemented)

- Critical path: Fabric API's ≈ 1 s before the window dominates; Unified
  adds about 100 ms there and ≈ 40 ms of it is its own initialisation.
- Class loading at readiness: vanilla 31,450; Fabric Loader +990; Fabric
  API +2,600; Unified +160 to +250 depending on enabled features; FLK
  installed +0 (its classes stay unloaded). AppCDS/AOT-cache experiments
  would target the ≈ 35,000 classes common to every Fabric stack, not
  Unified's 250.
- Resource and window phases: `window_created` → `client_ready` ≈ 2.1–2.3 s
  in every stack, with occasional +0.4–1 s outliers; a persistent-cache or
  parallel-initialisation study should first find what varies there.
- Shutdown `close_to_exit` ≈ 1.1–1.2 s including the integrated-server
  save, in every configuration (FastQuit default-on in B2U5 vs off in
  B2U4: −87 ms, inconclusive).

## 9. Reference for Minecraft 26.4 (V1)

Context to keep fixed or re-identify after V1: Minecraft 26.3, OpenGL,
Fabric Loader 0.20.1, Fabric API 0.166.2+26.3, Java 25.0.5.1, 1280×720,
render/simulation distance 12, VSync off, `world-v1` v1 with fixture
`6e0e04488567fc01` (seed 20261208), environment
`desktop-reference-c07a980809`, harness 1.2.0. Repeat after V1: the 30 FPS
campaign (startup, memory, efficiency) for B0, B2, B2U4–B2U6, and a
complete unlimited campaign (n ≥ 5) for B0, B2, B2U5. Expected
adjustments: a new fixture and possibly a new workload version (the world
format, data pack commands and phase markers may change), new Fabric
versions in `scenarios.json`, and the graphics backend: if 26.4 defaults to
Vulkan, OpenGL and Vulkan runs are separate contexts
(`preferredGraphicsBackend`), never compared with 26.3 OpenGL as
equivalent. B1 did not change the backend.

## 10. Backlog after B1

BL-B6 done (MangoHud installed by the PO); BL-B3 done on `desktop-reference`;
BL-B2 partly (CPU-bound regime established, Unified's per-frame cost not
yet measured); BL-B1, BL-B4, BL-B5 pending; BL-T1 open (no functional test
was run in B1); new BL-B7 (campaign duration profiles) and BL-B8
(resumable campaigns) **[Proposed]**
([technical backlog §A11](../development/technical-backlog.md#a11-performance-benchmarks)).
