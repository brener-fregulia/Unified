# Reference World

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
The specification below is **[Approved]** by the Product Owner (PO), as
restated in the RM0 brief of 2026-12-10, which also changed its schedule.
It is recorded in the repository for the first time by RM0; no earlier
document held it.

The Reference World is a manually constructed vanilla world for testing and
benchmarking. **The PO builds it independently.** Agents never create,
modify or open it, nor the PO's personal worlds or installations, without a
separate brief.

## 1. Specification [Approved]

- Original snapshot on **Minecraft 26.3**.
- **Vanilla terrain generation**; no mandatory third-party world-generation
  dependency.
- **Circular radius of 150 chunks** (nominal radius **2,400 blocks**).
- Manually constructed farms, storage and other testing zones.
- Appropriate attribution and redistribution permissions for anything
  included.
- The original snapshot is **immutable**; migrated copies are versioned
  (one per Minecraft version); benchmark runs use **disposable copies**.

A separate Reference World repository remains a **[Proposed]** distribution
architecture; it is not created automatically.

## 2. Schedule [Approved 2026-12-10]

The Reference World is **not** a prerequisite of V1 or of the first
official release. Construction continues in parallel with software
development.

| Milestone | Scope | Status |
| --- | --- | --- |
| **RW1** | Manual construction by the PO | In progress (PO, independently) |
| **RW2** | Technical audit and snapshot integration (benchmark workloads, checksums, migration to later versions) | Approved; starts after RW1 with its own brief |
| **RW3** | Incremental **Void Laboratory** (a void test world for isolated feature and performance scenarios) | Approved; starts after RW2 with its own brief |

Full benchmark campaigns resume only after RW2 and explicit PO
authorisation ([benchmark policy](README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10)).

## 3. Relation to existing workloads

Benchmarks today use the generated fixture world of workload `world-v1`
([methodology §4](methodology.md#4-workload-world-v1-version-1)). The
Reference World adds a hand-built workload later (RW2); `world-v1` and its
CSV history stay valid and are not replaced retroactively.

## 4. Open questions

- **Q-RW1 [Open]** Licence and attribution terms for redistributing the
  world (depends on the project licence, Q-V1).
- **Q-RW2 [Open]** Where the snapshot lives (the proposed separate
  repository, a release asset or private storage) and how its checksum is
  published.
