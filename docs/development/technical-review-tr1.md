# TR1 — Technical Review & Quality Hardening

**[Approved]** (PO, 2026-12-22, registered and then authorized the same day).
**Reviewed 2026-12-22**: every item has a disposition with evidence.

The items came from a static review and started as **hypotheses, not
confirmed defects**. Identifiers, priorities and wording are the original
ones and must be kept.

## Findings

| Id | Priority | Finding | Status | Related work |
| --- | --- | --- | --- | --- |
| REV-001 | P1 | Potential race condition in FastQuit's `PendingSaves.java` | [**FIXED**](#rev-001) | **First when TR1 is authorized** (world-save integrity). [Specification](../optimizations/specifications/fastquit-v1.md) |
| REV-002 | P3 | Potentially inaccurate complexity documentation in `BoundedEditDistance.java` | [**DISMISSED**](#rev-002) | [Unified Search](../qol/specifications/unified-search-v1.md) |
| REV-003 | P3 | Investigation of cohesion and responsibilities in large UI and model classes | [**DISMISSED**](#rev-003) | None |
| REV-004 | P2 | Three-state `Optional`/`null` contract in `FastIpPing.java` | [**DISMISSED**](#rev-004) | None |
| REV-005 | P3 | Concentration of responsibilities in the root Gradle build | **DEFERRED** (Q-TR1-3), [evidence](#rev-005) | [Packaging guard](packaging-guard.md) |
| REV-006 | P2 | Line and branch coverage, initially evaluating JaCoCo on pure Java modules | **CONFIRMED**, remedy **DONE** in TR1.1 (Q-TR1-4), [evidence](#rev-006) | [Coverage reports](coverage.md) |
| REV-007 | P3 | Feasibility of targeted PIT mutation testing | **DEFERRED** (Q-TR1-4), [evidence](#rev-007) | After REV-006; a new plugin needs approval |
| REV-008 | P3 | Benchmark sampling, warmup and statistical methodology | **CONFIRMED**, remedy **DEFERRED** (campaigns suspended), [evidence](#rev-008) | Document review only: [campaigns stay suspended](../benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10) |
| REV-009 | P2 | Remaining Fabric/Paper interoperability coverage | **FIXED** (one parity defect); remaining gaps listed, [evidence](#rev-009) | **Partly covered by current work**, see below |
| REV-010 | P2 | Limitations of `ComponentBoundariesTest.java` and potential bytecode-based architectural verification | **FIXED** (test only), [evidence](#rev-010) | [Packaging guard](packaging-guard.md) already checks bytecode references of packaged JARs |
| REV-011 | P3 | Project licensing and dependency provenance. **Mandatory before official publication**, despite its priority | **CONFIRMED**, open: PO decision (Q-REL2), [evidence](#rev-011) | AC-18, Q-REL2 ([release plan](release-plan.md)) |

## Dispositions (2026-12-22)

### REV-001

**FIXED** (P1). *An older save's completion could erase a newer pending save.*

- **Threads, from the 26.3 bytecode.** World storage is reached on the render
  thread, with one exception: `FileDownload.untarGzipArchive` extracts a
  downloaded Realms world on its own `Thread` and calls
  `validateAndCreateAccess`, where FastQuit waits. So `awaitAll`, and through
  it the write `pending = null`, could run beside the render thread's `begin`.
- **Reproduced** on the compiled, unmodified class: a debugger breakpoint held
  the second thread at that write while world B was tracked. Afterwards B was
  still saving and `hasPending()` was `false`: reopening B or closing the game
  would not have waited for it. In play the window is a few instructions and
  needs a Realms download; no report exists.
- **Fix:** only the thread that tracked a shutdown clears it. No lock and no
  `AtomicReference`: with one writer, `volatile` is enough. The same change
  keeps the "World saved" toast on the render thread.
- **Test:** `onlyTheTrackingThreadClearsAFinishedShutdown` fails with the old
  rule and passes with the new one.
- **Also checked, no defect:** repeated exits (the second waits for the
  first); closing the game (`Minecraft.close` waits, the shutdown hook is the
  backstop); overlapping completion; interrupts; a server crash (vanilla
  relays it).
- **Left:** if `stopServer` throws, vanilla only logs it and FastQuit still
  says "World saved" (Q-TR1-1). *TR1.1: it says "World closed" now.*

### REV-002

**DISMISSED** (P3). The documented cost is right. At most
`min(n, m) · (2 · max + 1)` cells are computed (checked for every length up
to 40 and `max` up to 5). The results equal an unbounded reference in
5,978,596 comparisons: all pairs of words up to 6 letters over 3 symbols and
300,000 random pairs, for `max` 0 to 3.

### REV-003

**DISMISSED** (P3). The five largest classes were examined by
structure (state, nested types, method sizes, collaborators, tests), not by
length. `ViewGestures` (1,194 lines, a sixth of them
comments) is one state machine with one queue; its longest method has 82
lines. `KeyboardMapScreen`, `UnifiedSettingsScreen` and `EnhancedStatsScreen`
are screens whose models are already separate classes, with unit tests for the
first and the last. `ServerAdminModel` is a pure model with unit tests. The
long methods (141 lines) are widget layout. Splitting them would move code
without removing a dependency.

### REV-004

**DISMISSED** (P2). `null` means "vanilla resolves it", empty means "the
block list refuses it", a value means "resolved". The method documents it, has
one caller, and that caller tests for `null` first. The two checks and their
order equal vanilla's `ServerNameResolver` in the 26.3 bytecode, and
`FastIpPingTest` covers the three states. A wrapper type would change no
behaviour.

### REV-005

**DEFERRED** (P3, Q-TR1-3). True as an observation: the root build has 860
lines, about 570 for running Minecraft tests safely and about 290 for the
distribution contracts. No defect was found, and moving them is Gradle
restructuring, which needs the PO.

### REV-006

**CONFIRMED** (P2): coverage was unknown and is uneven. Measured once with
JaCoCo 0.8.16 as a Java agent from outside the repository; nothing was added
to the build. These are **unit tests only**: game and TCP scenarios, which
exercise most of the client and the server engine, are not counted.

| Code (26.3) | Lines | Branches |
| --- | --- | --- |
| `libs/release` | 95.7 % | 81.3 % |
| `libs/protocol`: server side and desks | 91.5 % | 80.3 % |
| `libs/protocol`: Shulker planner | 97.3 % | 91.9 % |
| Configuration persistence (`qol.core.config`, client run) | 96.8 % | 89.2 % |
| Paper plugin | 60.6 % | 43.1 % |
| Client, all (with Core) | 36.1 % | 31.9 % |
| FastQuit | 64.4 % | 53.6 % |
| Shulker Access gestures (client) | 0.7 % | 0 % |
| `ShulkerEngine` (server common) | 0 % | 0 % |

- `libs/core` alone shows 42.5 % because most of its tests live in the client
  module. A per-module threshold would mislead.
- **Critical paths without unit tests:** `ShulkerEngine` and `ViewGestures`,
  which move items. Both need Minecraft objects and are covered by
  `SA2-FABRIC`, `SA3-STORAGE`, `SA3-TCP` and `SA4-PAPER-TCP`, with
  conservation checks. Their in-game coverage has never been measured.
- **Closed now:** a repeated observation request whose view is gone is refused
  (`ShulkerDeskTest`, found by the trial in [REV-007](#rev-007)).

### REV-007

**DEFERRED** (P3, Q-TR1-4), and feasible. A trial with PIT 1.31.1 from outside
the repository, on `ShulkerPlanner`, `ShulkerDesk`, `CompanionEndpoint` and
`Admission`: 672 mutations in 18 s, 78 % killed, 85 % of those a test reached.

- Most survivors are counters, equivalent boundaries (`put > 0`) or defensive
  checks. One was a real gap, now tested (above): its six mutations are killed.
- It fits the pure Java modules only. Classes that need Minecraft cannot be
  mutated in a useful time.

### REV-008

**CONFIRMED** (P3); no benchmark was run and no result was changed.

- **Sound:** rotating order, cold and warm runs apart, one value per run (not
  per frame), context fields that block unequal comparisons, append-only
  results.
- **Weak:** `compare` calls a difference real above **2 standard errors** from
  `n = 3`. That is the large-sample rule. Simulated with two equal normal
  samples, it reports a false difference in **11.7 %** of comparisons at
  n = 3, 8.1 % at n = 5 and 6.1 % at n = 10, not 5 %. A report reads dozens of
  metrics at once with no correction, so some false signals are expected.
- **Effect on published results:** small. [B1](../benchmarks/b1-kotlin-free-comparison.md)
  calls a result *confirmed* only when an independent campaign repeats it.
  Its *possible* results deserve the caution they already carry.
- **Before the next campaign [Proposed]:** at least 5 runs per side, Welch's
  t threshold instead of 2, and one primary metric named in advance.

### REV-009

**FIXED** (P2): one parity defect; the coverage itself is good.

| Capability | Fabric 26.3, real TCP | Paper 26.3, real TCP |
| --- | --- | --- |
| Trial spawner, Shulker summary, owner, timers, block progress | `AT3-FABRIC-TCP` | `AT3-PAPER-TCP` (builds 273 and 277), the same shared scenarios |
| Administration and live configuration | `AT3-FABRIC-TCP` | `AT3-PAPER-TCP`, `AT3-PAPER-LUCKPERMS` |
| Shulker Access | `SA3-TCP` (26.3, 26.4) | `SA4-PAPER-TCP` (273, 277), `SA4-PAPER-UNQUALIFIED` |

- **Defect found by comparing the twin readers.** Bukkit calls zombies,
  piglins and zoglins `Ageable`, and their babies report age −1. On Paper a
  baby zombie villager being cured therefore got a "Grows up in" timer beside
  its cure time. Fixed in `EntityTimersReader`; `EntityTimersReaderTest` and a
  new step of the shared TCP scenario cover it.
- **Test defect found on the way.** The test servers are peaceful, so a
  summoned zombie vanished at once and the check "a zombie is never asked"
  had passed without one. It now runs with zombies present.
- **Known differences, by design:** no comparator output, furnace fuel
  percentage or armadillo scute time on Paper (no public API); a furnace
  blocked by a different result item keeps counting. Paper withholds the
  Shulker summary inside spawn protection even on a server without operators,
  where vanilla does not protect; it only hides information.
- **Remaining gaps:** Paper 26.4 (no stable build), Folia and forks (not
  supported), third-party protection plugins (documented), and
  `AT3-FABRIC-TCP` on 26.4, which belongs to release qualification.

### REV-010

**FIXED** (P2, test only). `ComponentBoundariesTest` reads source text. It did
not scan `targets/mc26_3` and `targets/mc26_4` (26 production files) or
`unified.serversettings`, and it missed a qualified name after `(`, `<`, `@`
or `!`. All are covered now.

- **No violation was hidden:** `jdeps` over the shipped 26.3 JAR (10,918
  dependencies) shows none between QoL, Optimizations, Settings and the
  adapter; viewer and Mod Menu types appear only in their adapters.
- **Still outside a source check:** a type reached only by inference. A
  bytecode check with the JDK's own `jdeps` would need no dependency; ArchUnit
  is not needed for these rules (Q-TR1-2).
- **Seen on the way:** two features use another feature's classes directly:
  Target Info uses Shulker Preview's contents and summary (7 references) and
  Enhanced Statistics asks Unified Search's feature (1). They are read-only
  uses inside one JAR, but the rule says shared needs go through the Core.

### REV-011

**CONFIRMED** (P3, still a publication gate). Nothing found blocks a license
choice; the choice is missing. This is an engineering inventory, not legal
advice.

**What Unified distributes**

| Content | Finding |
| --- | --- |
| Client and server JARs | Only Unified's own classes and resources; no third-party class (`verifyDist`) |
| Images | Nine 9 × 9 Food HUD sprites, documented as original. Compared with AppleSkin 3.0.10: no shared pixels at any position. AppleSkin is public domain (Unlicense) in any case |
| Sounds, fonts, models | None |
| Website | Own SVG mark, system fonts. The built page contains Svelte's runtime (MIT), whose notice must be kept. All 73 npm packages are build tools (MIT, MPL-2.0, Apache-2.0, ISC, BSD-3-Clause) |
| Repository | `gradle-wrapper.jar` (Apache-2.0). No other third-party binary, now or in the history |
| Notices | None: no `LICENSE`, `NOTICE` or `license` field in any artifact |

**What it only compiles against or tests with** (not redistributed): Fabric
Loader and API, Gson, JSpecify (Apache-2.0); Mixin, MixinExtras, Mod Menu,
JEI, REI (MIT); NeoForge and paperweight (LGPL-2.1); JUnit (EPL-2.0); Paper
API and server (**GPL-3.0**, parts MIT). Test fixtures downloaded for
acceptance keep their own licenses, among them Sodium (Polyform Shield) and
Inventory Profiles Next (AGPL-3.0); they are never committed or shipped.

**Provenance.** No comment or document says that code was copied, and the
specifications record behaviour taken from public documentation and inspected
JARs. This was a search of the sources, not a similarity analysis against
other projects. About 90 % of the commits are co-authored by an AI assistant,
which can matter for what copyright can be claimed; ask a lawyer if that
matters to you.

**The one real constraint: Paper.** Paper inherits GPL-3.0 from Bukkit and
CraftBukkit. Whether a plugin must follow is debated, but the Shulker Access
adapter links to the server's internals, the stronger case. The license of
the Paper plugin, and of the universal server JAR that contains it, should
therefore be **compatible with GPL-3.0**.

| Option | For | Against |
| --- | --- | --- |
| **Apache-2.0** | Simple reuse, explicit patent grant, compatible with GPL-3.0, same as Fabric API | Anyone may publish closed forks; `NOTICE` rules |
| **MIT** | Shortest; common among mods; compatible with GPL-3.0 | No patent grant; closed forks allowed |
| **MPL-2.0** | Changes to Unified's files stay open; usable in modpacks; compatible with GPL-3.0 | Less familiar to modders |
| **LGPL-3.0** | Changes stay open; common among mods | More obligations; suits a library better than a mod |
| **GPL-3.0** | Closest to Paper's own | Strictest; linking with Minecraft itself needs an explicit exception |
| **All rights reserved** | Full control | Conflicts with the Paper argument; discourages contributions and modpacks |

**Recommendation [Proposed]:** Apache-2.0 for the whole repository, unless
keeping forks open matters more to you; then MPL-2.0. After the decision:
`LICENSE`, the `license` fields, the license inside every JAR, Svelte's
notice on the website, and a line saying that Unified is not affiliated with
Mojang or Microsoft. No license was selected or installed.

## Validation (2026-12-22)

Unit tests on 26.3 and 26.4, `verifyDist` on both and 65 negative packaging
scenarios pass. Plan `tr1`:

| Cases | Result |
| --- | --- |
| `AT2-FASTQUIT`, `AT3-FABRIC-MULTIPLAYER` (26.3) | PASS, `run-hmg83o4u` |
| `AT2-FASTQUIT` (26.4) | PASS, `run-q5g5kxk6` |
| `AT3-FABRIC-TCP`, `AT3-PAPER-TCP`, `AT3-PAPER-TCP-277` | **FAIL** first, `run-cdw6gb8_`: the new test step on peaceful servers (above). PASS after correcting the test, `run-k_b0p7ey` |

## Decisions for the PO

| Id | Question | Recommendation [Proposed] |
| --- | --- | --- |
| **Q-REL2 [Open]** | Project license ([options](#rev-011)) | Apache-2.0 |
| **Q-TR1-1 [Open]** | FastQuit says "World saved" even if the server's shutdown threw an exception | Say "World closed"; it is always true |
| **Q-TR1-2 [Open]** | A bytecode boundary check with `jdeps`, and moving the two cross-feature uses to the Core | Yes to the check; the move only when those features change next |
| **Q-TR1-3 [Open]** | Split the root build into two script files | Not before REL1 |
| **Q-TR1-4 [Open]** | Add JaCoCo reports (no threshold) and on-demand PIT for `libs/protocol` to the build | JaCoCo yes, report only; PIT stays an occasional trial as done here |

**PO decisions, 2026-12-23 (TR1.1 brief):** Q-TR1-1 to Q-TR1-4
**[Approved]** as recommended; mutation testing stays deferred. Q-REL2:
Apache-2.0 is preferred, subject to the
[licensing](licensing.md) (direction approved 2026-12-23).

## TR1.1 closure (2026-12-23)

| Decision | Result |
| --- | --- |
| Q-TR1-1 | FastQuit says "World closed" / "Mundo fechado". The server's own errors are still logged and shown as before |
| Q-TR1-2 | `CompiledBoundariesTest` runs the JDK's `jdeps` on the compiled client in every unit-test run. The recorded cross-feature uses are listed one by one; a new one fails. The Core move waits until those features change |
| Q-TR1-3 | Deferred until after REL1; nothing changed |
| Q-TR1-4 | `./gradlew coverageReport`, no threshold ([coverage](coverage.md)). Looking at uncovered failure paths found **one defect, now fixed**: a failed configuration rollback overwrote its own backup |

`AT2-FASTQUIT` passes on 26.3 (`run-xvataha0`) and 26.4 (`run-dw8stgcm`), plan
`tr11-sa5`.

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
