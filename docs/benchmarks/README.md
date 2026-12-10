# Benchmarks

Measured performance results, one document per benchmark campaign. Each document states its
environment, its method, what is real and what is simulated, and how to reproduce it. Raw
recordings (JFR, logs, worlds) are never committed; at most a small machine-readable summary
under `data/`.

| Document | Subject | Date |
| --- | --- | --- |
| [methodology.md](methodology.md) | Client benchmark methodology: harness, workload `world-v1`, metrics, FPS override policy, CSV history, comparisons | 2026-12-08 |
| [b0-mobile-reference-baseline.md](b0-mobile-reference-baseline.md) | B0 client baseline on the `mobile-reference` laptop: B0–B6, startup, rendering, memory, server, feature probes, budgets | 2026-12-08 |
| [desktop-reference-baseline.md](desktop-reference-baseline.md) | Desktop baseline on `desktop-reference` (B1): startup, memory and 30 FPS complete; unlimited-FPS rendering partial (power outage) | 2026-12-09 |
| [b1-kotlin-free-comparison.md](b1-kotlin-free-comparison.md) | B1: loader overhead, R2.2 → R2.3 → R2.4, FLK coexistence, current Unified overhead, budgets, V1 reference | 2026-12-09 |
| [reference-world.md](reference-world.md) | Reference World specification and schedule (RW1–RW3); not a first-release prerequisite | 2026-12-10 |
| [unified-server-paper-sc4-1.md](unified-server-paper-sc4-1.md) | Unified Server Paper: offline adapter benchmark, Fabric comparison, blocked in-server and real-network runs | 2026-12-04 |

The R2.3 Settings probe checkpoint on `desktop-reference` (campaigns
`r23-settings-before-desktop` and `r23-settings-after-desktop`, 2026-12-09) is recorded in
[consolidation discovery §24.9](../discovery/unified-consolidation-java-rust.md#249-performance).
The R2.4 Kotlin-free startup checkpoint (campaign `r24-startup-nofps-desktop`,
2026-12-09, `--no-frames`, no FPS data) is in
[§25.6](../discovery/unified-consolidation-java-rust.md#256-performance);
scenario stacks and known Unified artifacts are described in
[methodology §3](methodology.md#3-configurations) and `benchmarks/unified-builds.json`.

Earlier results live in the architecture document they belong to:
[SC3 Fabric companion §9](../architecture/unified-server-companion.md#9-sc3-validation-fabric-2026-12-03),
[SC3.1 overload hardening §10.6](../architecture/unified-server-companion.md#10-sc31-overload-hardening-2026-12-03).

Benchmark scheduling since RM0 (2026-12-10): B1 is closed and not
restarted; BL-B7 and BL-B8 form milestone BI1 before the next full-scale
campaign; B2 (complete 26.4 baseline) is planned but not an automatic
release blocker ([roadmap](../../ROADMAP.md)).

Client benchmark tooling and its append-only CSV history live in [`benchmarks/`](../../benchmarks/README.md).
