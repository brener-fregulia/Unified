# TR1 — Technical Review & Quality Hardening

**[Approved]** as a future milestone (PO, 2026-12-22, "Additional roadmap
registration"). **Registered only: no item has been investigated.** TR1 needs
its own PO implementation brief.

The items come from a static review. They are **findings to check, not
confirmed defects**. Identifiers, priorities and wording are the original
ones and must be kept.

## Findings

| Id | Priority | Finding | Status | Related work |
| --- | --- | --- | --- | --- |
| REV-001 | P1 | Potential race condition in FastQuit's `PendingSaves.java` | Not started | **First when TR1 is authorized** (world-save integrity). [Specification](../optimizations/specifications/fastquit-v1.md) |
| REV-002 | P3 | Potentially inaccurate complexity documentation in `BoundedEditDistance.java` | Not started | [Unified Search](../qol/specifications/unified-search-v1.md) |
| REV-003 | P3 | Investigation of cohesion and responsibilities in large UI and model classes | Not started | None |
| REV-004 | P2 | Three-state `Optional`/`null` contract in `FastIpPing.java` | Not started | None |
| REV-005 | P3 | Concentration of responsibilities in the root Gradle build | Not started | [Packaging guard](packaging-guard.md) |
| REV-006 | P2 | Line and branch coverage, initially evaluating JaCoCo on pure Java modules | Not started | A new Gradle plugin needs approval; `libs/protocol`, `libs/core` and `libs/release` are the pure Java modules |
| REV-007 | P3 | Feasibility of targeted PIT mutation testing | Not started | After REV-006; a new plugin needs approval |
| REV-008 | P3 | Benchmark sampling, warmup and statistical methodology | Not started | Document review only: [campaigns stay suspended](../benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10) |
| REV-009 | P2 | Remaining Fabric/Paper interoperability coverage | Not started | **Partly covered by current work**, see below |
| REV-010 | P2 | Limitations of `ComponentBoundariesTest.java` and potential bytecode-based architectural verification | Not started | [Packaging guard](packaging-guard.md) already checks bytecode references of packaged JARs |
| REV-011 | P3 | Project licensing and dependency provenance. **Mandatory before official publication**, despite its priority | Not started | AC-18, Q-REL2 ([release plan](release-plan.md)) |

### Work that already touches an item

This does not close any item. TR1 starts from it.

- **REV-009:** build 277 of Paper 26.3 was qualified for Shulker Access with
  the SA4 scenarios on real servers ([SA4 QA](../qa/sa4.md)), and the hosted
  `server` workflow runs its game tests again
  ([BL-SC9](technical-backlog.md#a13-enhanced-debug-remaining-items)).
- **REV-011:** the recipe viewer inventory records license and provenance of
  JEI, REI and their libraries
  ([recipe viewers](../discovery/rm3-recipe-viewers.md)).

## Protocol for every item

1. Inspect the implementation, the specifications and the existing tests.
2. Confirm or refute the finding with evidence.
3. Assess severity, impact and trade-offs.
4. Propose the smallest justified correction.
5. Add regression tests where applicable.
6. Run scoped validation.
7. Record **CONFIRMED**, **FIXED**, **DISMISSED** or **DEFERRED**, with the
   evidence.

## Limits

- No refactoring only because a file is long.
- No new dependency without a justification (and approval, as always).
- No benchmark campaign: they stay suspended.
- REV-011 is a publication gate: no official release before it is closed.
