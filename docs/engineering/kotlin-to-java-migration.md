# From Kotlin to Java (R2.1–R2.4, B1)

**Decision.** The client's production code moved from Kotlin to Java in
three steps: Optimizations (R2.1), QoL (R2.2) and Settings (R2.3). The
Kotlin runtime dependency, Fabric Language Kotlin (FLK), was then removed
(R2.4). The Gradle Kotlin DSL stays. The direction and its reasons are in
the [MDA-R0 discovery](../discovery/unified-consolidation-java-rust.md); the
implementation records make **no speed claim for the migrated code**.

**What was measured.** Removing the FLK dependency makes Fabric resolve
mods about 30 ms faster (*confirmed*) and probably reach the world about
100 ms sooner (*possible*). The Unified classes are byte-identical across
R2.4, so the gain comes from the absent dependency, not from faster code.

## Evidence

| Item | Value |
| --- | --- |
| Kind | **Measured performance** (startup, memory, 30 FPS efficiency); **functional tests** (game tests at each step); **artifact inspection** (JAR contents) |
| Source commits | Builds R2.2 `ff23128`, R2.3 `c00e930` (re-built at `a8a395b`), R2.4 `4bfa11d` (`ec14f71`, `9a7cf45`); campaign recorded in `a98b3f2` |
| Versions | Minecraft 26.3; Unified `26.3.0-alpha.1-SNAPSHOT` throughout; FLK 1.14.2+kotlin.2.4.21 where present |
| Method | `bench.py` 1.2.0, workload `world-v1`; one value per run; a difference above twice its standard error is a signal ([methodology](../benchmarks/methodology.md)) |
| Hardware | `desktop-reference`: Ryzen 7 5700X, Radeon RX 9070, 32 GB, CachyOS, OpenJDK 25.0.5.1, `-Xms4G -Xmx4G` ([environment](../benchmarks/desktop-reference-baseline.md#1-environment)) |
| Sample | 30 FPS campaign: 1 cold + 3 warm runs for each of 10 configurations; unlimited-FPS stage n = 1–2 (interrupted) |
| Baseline | B2 (Fabric API, no Unified) and B5 (R2.3 with FLK) |
| Original records | [B1 report](../benchmarks/b1-kotlin-free-comparison.md); implementation records [§21–§25](../discovery/unified-consolidation-java-rust.md#21-r21-implementation-record-optimizations-in-java) |

## Results (Measured performance, warm, n = 3)

| Comparison | Metric | Change | Verdict |
| --- | --- | --- | --- |
| R2.3 + FLK → R2.4 without FLK | `mods_resolved` | −30 ms (−35 ms in the separate R2.4 checkpoint) | **confirmed** |
| same | `world.ready` | −98 ms | **possible** (same sign in two campaigns, neither beyond noise) |
| same | `client_ready`, classes, heap, RSS, GC | −85 ms and others | inconclusive |
| R2.2 Kotlin Settings → R2.3 Java Settings (both with FLK) | `client_ready` median | −332 ms | inconclusive (two slow R2.2 runs) |
| same | everything else | small | inconclusive; Java is not slower anywhere |
| FLK installed next to Unified R2.4 | `client_ready` / `world.ready` | +143 / +138 ms | **confirmed**: the same as FLK without Unified |

Unified's own startup cost with default settings is about 100–140 ms to
the world, of which 40–45 ms is component initialisation (*possible*; the
R2.4 checkpoint measured about 30 ms). Both are inside the approved
budgets. Disabling every feature does not remove the cost, because the
Mixins stay ([B1 §4 E](../benchmarks/b1-kotlin-free-comparison.md#e-current-unified-overhead-b2--b2u4--b2u5--b2u6)).

## Artifacts (artifact inspection)

| Build | JAR size | Contents |
| --- | --- | --- |
| R2.2 | 880,926 B | 441 entries; Kotlin metadata in 53 Settings classes; `.kotlin_module` |
| R2.3 | 834,704 B | 430 entries; no class references `kotlin/` or `kotlinx/` |
| R2.4 | 834,677 B | Classes identical to R2.3; only `fabric.mod.json` changed |

B1 rebuilt R2.2 and R2.3 in fresh worktrees without the build cache and got
byte-identical JARs. Since R2.3 the packaging guard rejects any reference
to the Kotlin runtime ([packaging](packaging-and-distribution.md)).

## What did not work or stayed unproven

- **The B1 campaign did not finish.** A power outage stopped the
  unlimited-FPS stage after 7 of 25 runs. The PO closed B1 on the surviving
  data: per-frame cost in the CPU-bound regime is **inconclusive**.
- R2.1 and R2.2 timings were taken on a loaded machine (load average about
  7, then 3.7–5.6). Their records state "no speed claim", and the ranges
  overlap.
- The R2.2 → R2.3 startup direction favours Java but is **not supported**
  at n = 3.
- Some "better" allocation flags in B1 are unexplained and treated as
  inconclusive.
