# Agent Guide

Instructions for coding agents (and humans) contributing to Project Unified:
**Unified Client** (mod `unified_client`, display name "Unified": the QoL,
Optimizations and Settings components, later Graphics; since R1, 2026-12-08)
and the optional **Unified Server** companions, in this monorepo
([architecture](docs/architecture/monorepo.md)).
Read this file before making any change.

## Roles

- **Product Owner (PO)** and **technical lead** make product and architecture
  decisions.
- **Implementation agents** document those decisions faithfully, identify gaps,
  implement approved specifications and validate the results.

Agents do not make product decisions. When a decision is missing, record it as
an open question and ask; do not fill the gap silently.

## Methodology: Spec-Driven Development

SDD is a working practice here, not a tool. Do not install an SDD framework,
generator or template engine unless the PO explicitly approves it.

1. **Specify.** Behavior is written in the owning mod's
   `docs/<mod>/specifications/` before code.
2. **Approve.** The PO or technical lead approves the spec (or parts of it).
3. **Implement.** Only approved requirements are implemented.
4. **Validate.** Every acceptance criterion is checked and reported.
5. **Update.** If implementation reveals a gap or a needed change, update the
   spec first and flag it for approval.

## Decision status labels

Every decision in the documentation carries one of these labels:

| Label | Meaning | Agent may implement? |
| --- | --- | --- |
| **[Approved]** | Decided by the PO or technical lead. | Yes |
| **[Proposed]** | Technical proposal awaiting approval. | No, unless the task explicitly approves it |
| **[Open]** | Question with no proposal or with alternatives. | No |
| **[Deferred]** | Intentionally postponed to a later milestone. | No |

Never relabel a proposal as approved yourself. Promotion to **[Approved]**
happens only when the PO or technical lead says so; note the date in the
commit message or the document.

## Documentation map

| Path | Content |
| --- | --- |
| RM3 / MV0 / AT0 | [Release scope](docs/development/release-plan.md#2-first-release-scope), [compatibility census](docs/discovery/mv0-compatibility.md), [client architecture](docs/architecture/multi-version-client.md), [autonomous acceptance](docs/architecture/autonomous-acceptance.md) |
| `docs/README.md` | Documentation index: start here to find any document |
| `ROADMAP.md` | Official roadmap: first release path, parallel, post-release and deferred work (RM0, 2026-12-10) |
| `docs/development/release-plan.md` | First release scope, acceptance criteria, R3 maturity and the 2026-12-23 scope revision, Server Companion validation, website, i18n, public changelog and feature history |
| `CHANGELOG.md` | Public changelog: English only, Keep a Changelog 1.1.0, starts with the first official release |
| `docs/architecture/monorepo.md` | Modules, independence rules, commands, CI |
| `docs/architecture/unified-settings-integration.md` | Shared settings across Unified mods (discovery, [Proposed]) |
| `docs/architecture/unified-config-portability.md` | Configuration persistence audit and compatibility contract; import and export are [bundle V1](docs/specifications/unified-config-bundle-v1.md) (2026-12-23) |
| `docs/architecture/unified-server-companion.md` | Optional server companion: modules, lifecycles, policy configuration (direction [Approved 2026-12-03]; SC2 Fabric companion implemented, SC3 validation in §9 (real network blocked on EULA), SC3.1 overload hardening in §10, SC4 Paper plugin in §11 (real network blocked on EULA), SC4.1 Paper benchmark in §12 (in-server and network runs blocked on EULA), SC7 administration commands in §13, SC8 integrated-server host, shared core and Shulker summary in §14, SC9.1 live configuration in §15, SC9.2 in §20, SC9.3 Settings module in §21, R4-S1 universal server JAR in §22, SA4 Paper Shulker Access adapter in §25, SC9.4 NeoForge adapter in §26, Forge adapter in §27, later details [Proposed]; [discovery](docs/discovery/unified-server-companion.md)) |
| `docs/specifications/` | Project-wide specifications: [Unified server protocol V1](docs/specifications/unified-server-protocol-v1.md) ([Approved 2026-12-03]; SC1 implemented in `libs/protocol`); [server administration, protocol evolution and update discovery](docs/specifications/unified-server-administration-v1.md) (SC9.1 live configuration [Approved 2026-12-11] and implemented; SC9.2 V1 extensions implemented 2026-12-13, details [Approved 2026-12-14]; SC9.3 Settings module implemented 2026-12-14; Protocol V1 until REL1; rest [Proposed]) |
| `docs/architecture/multiloader-native-architecture.md` | Fabric + NeoForge layout and native bridge contract (direction, Loom common, ModDevGradle and KFF [Approved 2026-12-08], other details [Proposed]; [MDA0 discovery](docs/discovery/multiloader-rust-first.md), MDA1a spike results in its §19, MDA1b packaged-install results in §20, MDA1c Settings migration in §21; per-mod layout and Kotlin revised by MDA-R0) |
| `docs/architecture/vanilla-world-compatibility.md` | Vanilla world compatibility contract (principle [Approved], rules and tests [Proposed]) |
| `docs/discovery/` | Project-wide discoveries: [Rust/native/AOT feasibility](docs/discovery/rust-native-aot-feasibility.md), [Unified: Graphics, Vulkan and Rust](docs/discovery/unified-graphics-rust-vulkan.md) (revised 2026-12-10 in §15: own LOD deferred), [search architecture](docs/discovery/unified-search-architecture.md), [Unified Search item discovery (US0)](docs/discovery/unified-search-item-discovery.md), [modular inventory GUI](docs/discovery/modular-inventory-gui.md), [GUI themes](docs/discovery/unified-gui-themes.md), [rendering temporal data](docs/discovery/minecraft-rendering-temporal-data.md), [optional server companion](docs/discovery/unified-server-companion.md) ([Proposed]), [multi-loader and Rust-First (MDA0)](docs/discovery/multiloader-rust-first.md), [consolidated client/server, Java 25 and Rust (MDA-R0)](docs/discovery/unified-consolidation-java-rust.md; R2.1–R2.3 Java migration records in §21–§24, R2.4 Kotlin runtime removal in §25, B1 record in §26), [universal client and server JARs (R0.1)](docs/discovery/universal-jar-feasibility.md), [server administration, protocol evolution and updates (SC9-D)](docs/discovery/unified-server-administration-and-updates.md), [Target Info / Jade parity audit](docs/discovery/target-info-jade-parity-audit.md), [Target Info providers and animal ownership (TI-D2)](docs/discovery/target-info-provider-discovery-ti-d2.md), [Shulker Access (SA0)](docs/discovery/shulker-access-sa0.md) (SA1 specification: [Shulker Access V1](docs/qol/specifications/shulker-access-v1.md), [protocol draft](docs/specifications/shulker-access-protocol-v1-draft.md)) |
| `docs/engineering/` | [Engineering knowledge base](docs/engineering/README.md): short technical articles that link to the original evidence and label each claim by its kind of evidence (LA1, 2026-12-11) |
| `docs/benchmarks/` | **Campaigns suspended** ([policy](docs/benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10), 2026-12-10); [Reference World](docs/benchmarks/reference-world.md) (RW1–RW3, not a release prerequisite); measured benchmark campaigns ([index](docs/benchmarks/README.md)): [client methodology](docs/benchmarks/methodology.md), [B0 mobile baseline](docs/benchmarks/b0-mobile-reference-baseline.md), [desktop baseline](docs/benchmarks/desktop-reference-baseline.md) and [B1 Kotlin-free comparison](docs/benchmarks/b1-kotlin-free-comparison.md) (B1), [Unified Server Paper SC4.1](docs/benchmarks/unified-server-paper-sc4-1.md); tooling and CSV history in `benchmarks/` |
| `docs/qa/pending-manual-tests.md` | Pending manual QA backlog for every module |
| `docs/development/technical-backlog.md` | Pending work that is not yet specified or implemented (bugs, UX, architecture, research) |
| `docs/development/versioning.md` | Per-module versioning, tags and changelog policy |
| `docs/development/release-metadata.md` | Release descriptors, signed update manifests, key rotation and revocation, offline procedure (UPD1, `libs/release`, approved 2026-12-23); the opt-in update check (UPD2) is `libs/updates`, [specification §8.2](docs/specifications/unified-server-administration-v1.md#82-the-check-upd2) |
| `docs/development/technical-review-tr1.md` | TR1 findings REV-001 to REV-011 with evidence, dispositions and PO decisions (reviewed 2026-12-22) |
| `docs/development/licensing.md` | Licensing per module and artifact (Q-REL2, [Approved 2026-12-23]) and the publication blockers BL-LIC1 and BL-LIC2 |
| `docs/development/coverage.md` | Unit-test coverage reports, no thresholds (Q-TR1-4) |
| `docs/development/build-profiles.md` | Feature maturity, Development, Preview and Production builds, `assemblePreview` (R3, 2026-12-23) |
| `docs/development/packaging-guard.md` | `verifyDist` contracts, universal-artifact checks, negative tests (R1a) |
| `docs/development/repository-audit-2026-12.md` | Documentation and architecture consistency audit (2026-12-05) |
| `docs/development/release-readiness-audit-2026-12-22.md` | Website and REL1 readiness audit (2026-12-22, record only): scope contradictions, stale records, decisions Q-RR1–Q-RR5 |
| `docs/development/development-completion-audit-2026-12-29.md` | What REL1 still needs after every version in range builds; proposed freeze and PO decisions (2026-12-29, [Proposed]) |
| `docs/development/qualification-ledger.md` | What was shown per target, with commit and artifact hashes; generated by `tests/acceptance/ledger.py` from its JSON (2026-12-29) |
| `docs/development/linux-setup.md` | Linux / WSL development setup |
| `docs/development/cachyos-environment-audit.md` | CachyOS environment audit (2026-11-28) |
| `docs/qol/product/vision.md` | Unified: QoL goals, principles, milestones |
| `docs/qol/product/feature-catalog.md` | Unified: QoL features and identifiers |
| `docs/qol/product/unified-search.md` | Unified Search product brief; US0 [discovery](docs/discovery/unified-search-item-discovery.md) and [V1 specification](docs/qol/specifications/unified-search-v1.md) (approved 2026-12-10; US1 approved, US2 implemented 2026-12-10, manual QA pending; JEI and REI implemented by RV3, 2026-12-22) |
| `docs/qol/architecture/` | Unified: QoL overview, configuration, diagnostics |
| `docs/qol/design/`, `docs/qol/discovery/` | UX designs and closed investigations |
| `docs/qol/specifications/` | One Unified: QoL spec per milestone or feature ([Enhanced Debug V1](docs/qol/specifications/enhanced-debug-v1.md): ED0–ED2, 2026-12-21, accepted 2026-12-22; ED2.1 centralized debug metrics, 2026-12-22); [Light Overlay V1](docs/qol/specifications/light-overlay-v1.md) (Light1–3, 2026-12-23); [Container Access V1](docs/qol/specifications/container-access-v1.md) (CA1–3, 2026-12-23) |
| `docs/optimizations/README.md` | Unified: Optimizations principles and catalog |
| `docs/optimizations/specifications/` | Unified: Optimizations specs |
| `client/CHANGELOG.md` | Unified Client's user-relevant changes (earlier QoL, Optimizations and Settings histories in `client/history/`); Unified Server Fabric in `mods/server/CHANGELOG.md`; Unified Server Paper in `plugins/paper/CHANGELOG.md` |

## Engineering rules

- **Client-side only.** Unified: QoL and every client mod stay client-side:
  no custom packets that require a server-side mod, respect vanilla
  synchronization and server authority. **[Approved 2026-12-03, Q-SC1]**
  Optional server components (Unified Server Fabric and Paper) may exist as
  separate modules; a client never needs one, and without one it behaves
  exactly as today ([server companion](docs/architecture/unified-server-companion.md)).
- **Player data safety first.** Never risk inventory, world or navigation data.
  Prefer doing nothing over doing something unsafe.
- **Vanilla world compatibility [Approved 2026-11-28].** Removing any Unified
  mod must leave every world loadable and intact in vanilla. No
  Unified-specific persistent world data, registry entries or save-format
  changes without explicit PO approval; native code never runs in save paths
  ([contract](docs/architecture/vanilla-world-compatibility.md)).
- **Keep it simple.** No dependency injection framework, event bus,
  reflection-based discovery or plugin loader without demonstrated need and
  approval. No speculative abstractions.
- **Feature isolation.** A feature never reaches into another feature's
  private implementation. Shared needs go through the Core.
- **Dependencies.** Do not add a library, Gradle plugin or mod dependency
  without approval.
- **Versions.** Never assume a Minecraft, Fabric, Loom, mapping or library
  version. Verify it from an official source and cite it in the change.
- **No copied code or assets.** Features inspired by other mods are
  reimplemented from behavior, not from their code, textures or translations.
- **Localization.** All user-facing text uses translation keys, with entries in
  both `en_us` and `pt_br`.
- **No license decisions.** The PO set the licensing on 2026-12-23
  ([licensing](docs/development/licensing.md)); do not change it or a license
  text. Never copy Paper, Spigot or CraftBukkit code into any module.
- **Horizon.** Do not write speculative Horizon (Rust) code before M5.
- **Native code.** No Rust, C or C++ in any production module and no native
  library loaded at run time without an approved specification and benchmark
  ([Rust feasibility](docs/discovery/rust-native-aot-feasibility.md), Q-RN1).
  QoL and Unified Settings never require a native toolchain.
- **Packaging.** Every distributed JAR must pass `verifyDist`, whose
  explicit contracts live in the root `build.gradle.kts`
  ([packaging guard](docs/development/packaging-guard.md)). A change that
  adds an artifact, a nested library, an entry point or a Mixin
  configuration updates the contract in the same commit.
- **Startup performance.** Keep startup cost minimal: no work in initializers
  beyond what is needed, no eager loading of feature classes or data, no
  Mixins unless the feature requires them. Do not add startup optimizations
  without production-install benchmarks.
- **Diagnostics.** Log feature failures with the feature id. No remote
  telemetry, embedded write tokens or automatic public issue creation (see
  [diagnostics](docs/qol/architecture/diagnostics.md)).

## Benchmark campaigns suspended [Approved 2026-12-10]

Do not run performance, startup, FPS, profiling or memory benchmark
campaigns (short or long, B2 included) or performance comparisons disguised
as functional tests, unless the PO explicitly authorises one. Unit,
integration, game, packaging, smoke and functional regression tests continue.
Never modify or fabricate historical results. Full policy and the conditions
for resuming: [benchmark policy](docs/benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10).

## Development resource limits [Approved 2026-12-08]

Permanent rules for every milestone (graphical, native, LOD and upscaling work
included). The Product Owner's desktop responsiveness takes priority over test
speed.

- **One Minecraft test instance by default, never more than 3 at once** on
  the development machine, across Fabric, NeoForge, Paper, game tests,
  packaged tests and background runs; dedicated and Paper servers count.
  Prefer sequential runs; with three running, wait for one to end. Background
  runs are not exempt. **Exception [Approved 2026-12-14, PO, Q-AT4-1]:** on
  the validated desktop (`desktop-brener`) the hard ceiling is **six**
  Minecraft JVMs, always subject to the resource governor's admission. Six
  is a ceiling, not a target; every other host keeps three.
- **Parallel acceptance on the desktop [Approved 2026-12-13, PO; limit
  replaced by AT4 resource admission, PO brief 2026-12-14].** On the PO's
  desktop (`desktop-brener`) the runner's resource governor
  (`tests/packaged/governor.py`) admits scenarios while CPU, RAM, GPU and
  VRAM stay above the PO's reserve and pressure is normal, up to the
  instance ceiling (six there, Q-AT4-1); laptops, CI, Windows and unknown
  hosts stay sequential. The instance ceiling applies to every tool, and
  every repository-owned launch path, direct Gradle game tests included,
  goes through admission (a multiplayer scenario may hold several slots), as
  do the
  30 FPS cap, silent audio, hardware rendering and `HDMI-A-1` placement.
  Concurrent scenarios never share a dedicated-server fixture, network
  server ports, a Gradle launch task, a profile, world, configuration, log or
  evidence folder; one prepare build runs first so concurrent launches
  write no build outputs; artifacts stay frozen and SHA-256 verified; each
  scenario keeps its own timeout, cleanup and verdict. The runner falls back
  to sequential execution whenever isolation cannot be guaranteed. Details:
  [runner guide](tests/acceptance/README.md#parallel-acceptance-on-the-desktop-approved-2026-12-13).
- **Background execution [AT4 brief, 2026-12-14].** Test windows must
  never take the PO's focus, keyboard or mouse. Automated Fabric runs load
  the test-only `tests/background-window` mod (not-focusable window, "do not
  activate" hint) and the runner's focus guard checks every case; a test
  window that takes focus fails the case. Without verifiable isolation the
  runner refuses graphical cases (BLOCKED); `--visible` is for explicit
  debugging only. Owned test launches run at lowered priority; on critical
  host pressure the runner stops only its own processes and reports
  `RESOURCE_INTERRUPTED`. Never touch the PO's own processes or settings.
- **30 FPS cap** on every graphical test instance, configured before launch
  (`maxFps:30` in the test game directory's `options.txt`, not VSync). Never
  apply it to the Product Owner's personal instances or to production mod
  behaviour.
- **Benchmark exception [Approved 2026-12-08, B0].** Only an explicit
  benchmark run may use another cap or unlimited FPS, and only by opting in on
  that invocation (`-Punified.benchmark.fps=N|unlimited` on the Gradle command
  line, `--benchmark-fps` for `mclaunch.py`, `--fps` for `benchmarks/bench.py`).
  A benchmark reserves every test slot: nothing else may run during a
  measurement, and graphical benchmark clients never run concurrently. The
  override never affects production mod behaviour, is written for that run
  only and is put back to `maxFps:30` afterwards; ordinary runs always write
  `maxFps:30` first. Desktop responsiveness and safe thermal operation still
  come first ([methodology](docs/benchmarks/methodology.md)).
- **Process management.** Track every test process you launch; completed,
  failed, interrupted or timed-out tests must not leave a game running. Check
  for orphans before launching more; prefer graceful shutdown. Never stop or
  modify the Product Owner's personal Minecraft, Prism Launcher or unrelated
  processes.
- **Secondary monitor [Approved 2026-12-10, FR1].** On the Product Owner's
  Linux/KWin desktop every graphical test (game tests, development clients,
  packaged runs) opens on the secondary Dell monitor, output `HDMI-A-1`,
  without taking focus: pass `-Punified.test.windowOutput=HDMI-A-1` to Gradle
  run tasks (or set `UNIFIED_TEST_OUTPUT=HDMI-A-1`); `tests/packaged/settings.sh`
  uses the same variable (default `HDMI-A-1`). Placement is a temporary per-PID
  KWin script (`tests/packaged/kwin_place.py`, shared with `mclaunch.py`); it
  never changes display, power, KWin or Plasma settings, keeps the 30 FPS cap
  and the gate, and is a no-op elsewhere (no KWin, another output name, CI).
  It is not a requirement for other contributors.
- **Enforcement** is central, not only documented:
  - Gradle (root `build.gradle.kts`, every Loom and ModDevGradle run task and
    the Paper benchmark): game tasks run one at a time inside a build
    (`-Punified.test.maxInstances=2|3` allows more). Before each launch the
    gate reserves machine-wide slots: under a gate lock it locks slot files in
    `$XDG_RUNTIME_DIR/unified-test-gate-<user>/` and holds them until the game
    ends, so independent builds and launchers cannot overshoot together;
    marked instances nobody reserved for still count. It waits while the limit
    would be exceeded and stops orphans (marked Java processes re-parented to
    init or the user's service manager; a test whose launcher is alive is
    never one). Clients get `maxFps:30`; automated runs time out (default
    30 minutes, `-Punified.test.timeoutMinutes=N`).
  - `tests/packaged/mclaunch.py` applies the same gate (the same lock files),
    cap and benchmark rules, and stops the game on timeout or interruption.
    `tests/packaged/test_gate.py` checks the gate with synthetic processes.
  - Test JVMs carry `-Dunified.test.instance=<task>`; only Java processes with
    that marker (or Fabric's `-Dfabric.client.gametest`) are counted or
    touched, and Prism Launcher processes never are.

## Git workflow

- Conventional Commits (`feat:`, `fix:`, `docs:`, `test:`, `refactor:`,
  `build:`, `chore:`).
- Small, focused commits. Run `git diff --check` before committing.
- Do not create GitHub Issues, milestones or releases unless the task asks.
- Push only when the task says so and validation passed.
- One `main` branch holds every module; no permanent per-mod branches.
- Validate with targeted checks while working (the affected module's
  compilation, unit tests and focused game test, `git diff --check`), and run
  the complete game-test suite only for milestone closure or large
  integration changes.

## First release scope [Approved 2026-12-11, RM3]

- The mandatory client scope covers Minecraft Java 1.21 through 26.4 on
  Fabric, NeoForge and Forge wherever officially available and technically
  applicable, with JEI, REI and EMI where applicable. Java 21 and 25 cover
  the required client targets. Minecraft 1.20.x is optional future work. Numeric Light Overlay and Container Access
  are release requirements. Minecraft 26.4.1 is an additional target, subject
  to qualification [Approved 2026-12-23]. Screenshot Manager is minimum-priority roadmap
  work. See the [release plan](docs/development/release-plan.md#2-first-release-scope)
  and [matrix](docs/discovery/mv0-compatibility.md).
- Every formal acceptance case must be autonomous. Automated tests must be
  silent by default, preserve sound processing under test and enable
  accessibility subtitles in test profiles. Respect the existing resource
  limits, isolate profiles and report missing prerequisites as BLOCKED.
  Only the PO may accept the EULA in an isolated fixture.
  See [AT0](docs/architecture/autonomous-acceptance.md).
- Preserve the website, bilingual documentation and optional server
  companion architecture. Supported companion platforms and Minecraft
  versions need separate PO approval and real-network evidence.

- **Modern-first sequencing [Approved 2026-12-12]:** Minecraft 26.x is
  the active development and continuous acceptance scope; 1.21.11 is the
  Legacy architectural reference (shared code, configuration, loader
  adapters and packaging proven on both API eras). Do not port the whole
  historical acceptance matrix or every feature to older versions now:
  the remaining 1.21.x ports and their acceptance belong to the late
  pre-release milestone MV-Legacy. Write reusable, target-parameterized
  scenarios and platform adapters, without implementing the complete
  Legacy runtime matrix early. Every advertised REL1 target still passes
  applicable acceptance before publication.
- Follow the [roadmap](ROADMAP.md) and the
  [release plan](docs/development/release-plan.md); each milestone still
  needs its own PO brief.
- **REL1 feature freeze [Approved 2026-12-29], in effect from `2518c764`:**
  only defect fixes, approved compatibility work, completing existing
  requirements, RV4, Paper adapters, qualification, packaging, localization,
  documentation and release infrastructure. New features, unrelated
  dependencies, protocol or configuration schema changes and post-REL1 work
  need separate PO approval
  ([release plan](docs/development/release-plan.md#2-first-release-scope)).
  It narrows the policy below until REL1.
- **Pre-release development policy [Approved 2026-12-11]** (supersedes the
  feature freeze of 2026-12-10): Unified stays in pre-release development
  and follows the release roadmap, and the PO may approve additional
  features, integration improvements, UX refinements and small
  enhancements before REL1.
  - **Explicit PO approval** still defines every implementation scope; no
    milestone starts without its own brief, and nothing progresses into the
    next implementation milestone automatically.
  - **Regression fixes and the quality of existing functionality come
    first.**
  - **Small improvements** (integration, UX refinements, small enhancements)
    with clear requirements need no separate discovery milestone; the PO's
    brief and the owning specification are enough.
  - **Substantial architectural changes and large features** still need a
    discovery first.
  - A useful feature is **not deferred only because it was proposed after
    the former freeze**; previously deferred milestones are re-evaluated
    when the PO asks.
  - Unchanged: all pre-release protocol work stays under **Protocol V1**;
    the **benchmark suspension** stays. Keep historical QA and migrate formal
    gates to automated scenarios; no public release or tag without the PO.
- **First-release boundary [AT4 brief, 2026-12-14]:** Unified's own
  graphics and upscaling work (G0+) begins only after REL1.
- **Inventory Sort is deferred** and stays physically absent from every
  distributed artifact; do not reintroduce it. **Shulker Access** (qualified
  scope only) and **Inventory Tabs** (experimental) are REL1 candidates, not
  release-qualified features [Approved 2026-12-23, PO].
- Never claim a loader, server platform or integration as supported unless
  it was actually validated.

## Minecraft support lifecycle [Approved 2026-12-11, PO clarification]

- Classify game releases as Current, Supported, Legacy or EOL. Track this
  independently of Unified product versions and build maturity.
- Each modern line stays maintained until Unified is available on the
  corresponding next-year line. Provide its final planned maintenance
  update at the EOL transition. Current receives new features. Supported
  lines receive fixes and compatible improvements. Legacy and EOL updates
  are discretionary. The PO reviews changes in Mojang's cadence or naming.
- All advertised REL1 tuples must pass autonomous acceptance. Legacy
  targets receive full applicable acceptance before their initial
  publication and discretionary maintenance afterwards. After REL1,
  keep continuous CI for Current and Supported. Retain reproducible build
  inputs, adapters and archived downloads for Legacy and EOL.
  See the [lifecycle policy](docs/development/versioning.md#minecraft-support-lifecycle-approved-2026-12-11-po-clarification).

## Validation profiles: local-first [PO direction, 2026-12-12]

- **Quick:** compilation, unit tests, static checks and packaging
  verification. GitHub Actions runs it automatically on relevant pushes and
  pull requests. Run the affected part locally before committing.
- **Plan and progress [AT4.2, 2026-12-21].** Every runner invocation
  prints its resolved plan before building, shows live progress (a
  terminal block, or periodic lines in logs and CI) and writes
  `build/acceptance/run-*/status.json`; `--plan` previews a selection
  without running it. Track several invocations of one milestone with
  `tests/acceptance/validation_plan.py`. See
  [progress reporting](#progress-reporting-for-long-running-work-po-brief-at42-2026-12-21).
- **Fast [AT4, 2026-12-14]: the default for scoped functional work.**
  After changing a feature, run
  `python3 tests/acceptance/runner.py --profile fast --changed` (or
  `--feature <name>`; add `--minecraft 26.4` for the other target). It
  runs the feature's real scenarios and the regressions in an optimized
  environment, with pinned test-only optimization mods, plus baseline
  runs. The runner schedules, prepares fixtures and dependencies, reserves
  resources and keeps windows in the background; **do not orchestrate
  Minecraft processes by hand**. Fast is not release qualification. Details:
  [Fast Acceptance](tests/acceptance/README.md#fast-acceptance-at4).
- **Acceptance:** autonomous gameplay, graphical, packaged-runtime, LAN and
  TCP scenarios. Run it locally on the PO's desktop, preferring hardware
  graphics:
  `python3 tests/acceptance/runner.py --profile acceptance`. The hosted
  Linux and Windows acceptance jobs stay available only through
  `workflow_dispatch`. Do not make a graphical or runtime acceptance job run
  on push; `check_workflow_triggers.py` rejects it.
- **Release:** the full applicable compatibility and acceptance matrix
  (`--profile release` from a clean commit, on every advertised tuple).
  Local-first never weakens release acceptance: all REL1 criteria apply.
- Every profile keeps silent audio, autonomous input and assertions,
  screenshots, structured reports, the instance, FPS and timeout limits,
  secondary-monitor placement, EULA authorization, commit and artifact
  SHA-256 traceability, and explicit PASS, FAIL, BLOCKED, NOT_APPLICABLE
  BLOCKED_RESOURCES (never admitted, never started) and RESOURCE_INTERRUPTED
  (started, then stopped by host pressure) verdicts; none is a PASS or rerun
  automatically. WAITING_RESOURCES is only the live state while a case
  awaits admission. Commands are in the
  [runner guide](tests/acceptance/README.md#validation-profiles-local-first-po-direction-2026-12-12).
- **AT4 decisions [Approved 2026-12-14, PO, AT4.1 brief]:** Q-AT4-1
  ceiling of six JVMs on the validated desktop (above); Q-AT4-2 test-only
  use of Sodium and Entity Culling, from official downloads, under their
  licenses, never redistributed or in production artifacts; Q-AT4-3 remove
  the extra Gradle process per game launch first (Fast starts captured
  launches directly since AT4.1), scenario grouping deferred.

## Autonomous acceptance (AT1)

Run the initial formal checks through
`python3 tests/acceptance/runner.py AT1-SETTINGS AT1-SOUND`.
Use the [case manifest](tests/acceptance/cases.json) for traceability and the
[runner guide](tests/acceptance/README.md) for the diagnostic probes and PO
EULA setup. AT3 network cases run with `--suite at3` (fixtures
`fabric-26.3` and `paper-26.3`, created only by the PO; `--suite at3-ci`
needs none). Include JSON/JUnit verdicts and evidence in test reports. A
blocked or unexecuted scenario never passes. The runner must verify silent
output before a graphical launch and preserve the development limits above.

## Progress reporting for long-running work [PO brief AT4.2, 2026-12-21]

Applies to every coding agent and person running long tasks; no agent
product is assumed.

- **Cadence.** During extended work, report about every 10–15 minutes
  where the environment lets you send messages, and at every major phase
  transition (implementation done, validation started, a run finished or
  failed, a blocker found).
- **Content.** Each report states: the current implementation phase;
  completed and remaining implementation work; the active validation
  plan; completed, running and pending tests; current failures and
  blockers; elapsed time; estimated remaining validation time; whether
  more implementation is expected; current resource restrictions
  (admission waits, pressure, the instance ceiling).
- **Use real state, never invent.** Take counts, elapsed times and ETAs
  from the runner's live status
  (`python3 tests/acceptance/status.py show --json`) and the validation
  plan (`python3 tests/acceptance/validation_plan.py status <plan>
  --json`). When the ETA is `unavailable` or `low` confidence, say so;
  never make up a percentage or a remaining time, and never estimate the
  remaining implementation effort as if it were measured.
- **Do not block on a long command.** Start long acceptance work in the
  background (your environment's background execution, or `nohup … &`),
  preferably as a validation plan (`validation_plan.py run <plan>`), then
  inspect it periodically with the commands above. Reading the status
  never disturbs the run. A `stale` or `abandoned` record is not a
  running run: check for the runner's processes before starting another.
- **Separate the levels.** Milestone progress (validation plan tasks and
  repetitions) is not acceptance-run progress (scenarios); report both
  when both exist.
- Details and formats:
  [AT4.2](docs/architecture/autonomous-acceptance.md#at42-acceptance-observability-and-progress-tracking-2026-12-21),
  [runner guide](tests/acceptance/README.md#progress-live-status-and-validation-plans-at42).

## Versioning and changelog [Approved]

Full policy: [docs/development/versioning.md](docs/development/versioning.md).

- Versions are `<minecraft_version>.<unified_revision>[-prerelease]`
  ([Approved 2026-12-12]; e.g. `26.4.0`, `26.4.0-alpha.1`, `1.21.11.0`):
  the exact Minecraft release, then a revision kept independently per
  Minecraft target. They are not SemVer: parse and compare them only by the
  [versioning rules](docs/development/versioning.md#product-version-scheme-approved-2026-12-12).
  Preferred files are `unified-client-<version>.jar` and
  `unified-server-<version>.jar`, with a loader suffix only where universal
  packaging is not technically safe. Configuration schemas and Protocol V1
  keep their own versions. One version per product (Q-R4): the client in
  `client/gradle.properties`, the server companions in their own
  `gradle.properties`; changing one never touches another.
  Published versions are immutable and never reused. Tags are namespaced:
  `client/v…`, `server/v…`.
- Never create tags or releases unless the task explicitly asks.
- The root [CHANGELOG.md](CHANGELOG.md) is the public changelog: English
  only, starting with the first official release; never invent a version,
  date or commit there.
- Record meaningful changes under `[Unreleased]` in the affected product's
  changelog ([Unified Client](client/CHANGELOG.md),
  [Unified Server Fabric](mods/server/CHANGELOG.md), [Unified Server Paper](plugins/paper/CHANGELOG.md)), including breaking changes, configuration
  migrations and removals. Never invent versions or dates.

## Task completion

Stop at the boundary of the assigned task; do not start the next milestone.
When a feature needs checks only a person can run, add them to the
[manual QA backlog](docs/qa/pending-manual-tests.md) and follow its
conventions; never mark a manual case passed without the PO's report.
Finish with a report containing: starting and final commit hashes, files
changed, decisions documented or implemented, open questions, validation
results, and commit/push status.
