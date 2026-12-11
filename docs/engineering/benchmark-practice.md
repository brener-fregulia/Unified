# Benchmark practice and what did not work

Unified measures before it optimises, and records inconclusive and failed
measurements next to the successful ones. Since 2026-12-10, benchmark
campaigns are **suspended** until the PO authorises one
([policy](../benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10)).

## Method in brief

| Item | Value |
| --- | --- |
| Harness | `benchmarks/bench.py` (1.2.0 for B1), workload `world-v1`, append-only CSV history in `benchmarks/results/` ([methodology](../benchmarks/methodology.md)) |
| Verdicts | One value per run; a difference larger than twice its standard error is a signal. *Confirmed* = reproduced by an independent comparison; *possible* = one comparison; *inconclusive* = within noise or n < 3 |
| Reference machines | `mobile-reference`: Acer laptop, Ryzen 5 5625U, integrated Radeon, 24 GB ([B0](../benchmarks/b0-mobile-reference-baseline.md#1-environment)). `desktop-reference`: Ryzen 7 5700X, RX 9070, 32 GB ([desktop](../benchmarks/desktop-reference-baseline.md#1-environment)). Both run CachyOS, Java 25, `-Xms4G -Xmx4G` |
| Safety rules | At most 3 test instances; 30 FPS cap unless a benchmark opts in; nothing else runs during a measurement |

## Recorded campaigns

| Campaign | Date | Sample | Main finding | Record |
| --- | --- | --- | --- | --- |
| B0 mobile baseline | 2026-12-08 | see report | Baseline and proposed budgets; thermal limits (CPU 88–92 °C at run end) | [B0](../benchmarks/b0-mobile-reference-baseline.md) |
| Desktop baseline and B1 | 2026-12-09 | 48 runs, 7,472 measurements | Fabric API ≈ 1.0 s before the first window (*confirmed*, outside Unified); FLK cost (*confirmed*); Unified ≈ 100–140 ms to the world (*possible*) | [B1](../benchmarks/b1-kotlin-free-comparison.md) |
| SC3 / SC3.1 companion | 2026-12-03 | 1 run per phase, Windows | Overload cost bounded after admission before decoding | [safeguards](companion-network-safeguards.md) |
| SC4.1 Paper adapter | 2026-12-04 | 1 run per phase, offline | Same endpoint behaviour; per-query costs not comparable | [SC4.1](../benchmarks/unified-server-paper-sc4-1.md) |

## What did not work

- **Interrupted campaign.** A power outage stopped B1's unlimited-FPS stage
  after 7 of 25 runs. The PO closed B1 on the surviving data. Per-frame
  cost in the CPU-bound regime is **inconclusive** (n = 1–2, inconsistent
  sign).
- **Loaded machine.** R2.1 and R2.2 timings were taken while an unrelated
  instance ran. Their records make no speed claim.
- **Unexplained flags.** Some "better" allocation results in B1, and slow
  single startups (+0.4–1 s) in several configurations, are recorded as
  inconclusive, not as wins.
- **Mobile memory (BL-B4).** +30–60 MiB of RSS on the laptop was not
  reproduced on the desktop.
- **Blocked real-network runs.** The dedicated-server and Paper network
  benchmarks need an accepted EULA and were never run.

## Native code: deferred, not measured

The Rust/AOT discovery recommends **no migration** (theoretical analysis).
Nothing in the Optimizations catalog was found CPU-bound in a way native
code would fix, because the implemented features avoid work rather than
compute. Native code becomes an option only after a benchmark shows a JVM
bottleneck and an end-to-end native win, boundary costs included. FFM is
preferred over JNI if it ever happens. A committed FFM spike exists
(`spikes/native-ffm`); no production native code exists
([discovery](../discovery/rust-native-aot-feasibility.md)). Any speed-up
from native code is an **unverified expectation**.
