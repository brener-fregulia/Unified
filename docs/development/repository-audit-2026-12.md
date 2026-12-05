# Repository documentation and architecture audit (2026-12)

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Audit performed on 2026-12-05 from `0f7f7cd` under the PO's brief "Project
Unified — Repository Documentation, Architecture & Backlog Audit".
Documentation only: no production code, behavior, version, tag or release
changed. No decision was made on the PO's behalf; conflicts are listed in
§12 for confirmation.

Evidence labels: **Verified** (read in this repository's source, build
scripts, metadata, CI or `dist/` at the audit commit), **Inferred** (follows
from verified facts, not run), **Not verified** (not checked).

## 1. Scope and method

Read: `settings.gradle.kts`, the root and every module `build.gradle.kts`
and `gradle.properties`, every `fabric.mod.json` and `paper-plugin.yml`,
the six CI workflows, `collectJars`/`verifyDist`, feature descriptors and
registration in QoL and Optimizations, the experimental gate, server
configuration loading, every changelog, the README files, AGENTS.md and all
55 Markdown documents (headers and status sections in full; long
implementation records sampled where relevant).

Checks (scripted, §11): relative Markdown links and `#anchors`; duplicate
backlog and QA ids; QA status counts against the summary table; version
references against `gradle.properties`; status-label vocabulary;
`git diff --check`. No Gradle task, compilation, game test or EULA-gated
task was run: every claim below could be verified from source and metadata.
`dist/` was listed, not rebuilt.

## 2. Actual module inventory (Verified)

| Module | Artifact (current version) | Runtime | Installed by | Language | Main dependencies | Distribution | Configuration |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `:mods:qol` | `unified-qol-26.3.0-alpha.1-SNAPSHOT.jar`, mod `qol_unified`, `environment: client` | Client | Players | Java + Kotlin | `fabric-api`, Fabric Language Kotlin, nested `unified_settings` and protocol | `dist/` | `config/qol_unified/config.json` |
| `:mods:optimizations` | `unified-optimizations-26.3.0-alpha.1-SNAPSHOT.jar`, mod `unified_optimizations`, client | Client | Players | Java + Kotlin | `fabric-lifecycle-events-v1`, Fabric Language Kotlin, nested `unified_settings` | `dist/` | `config/unified_optimizations/config.json` |
| `:libs:settings` | `unified-settings-1.3.0.jar`, mod `unified_settings`, client | Client | Nobody (nested) | Kotlin | Fabric key-mapping, screen and lifecycle APIs, Fabric Language Kotlin | Nested; inspection copy in `dist/` | `config/unified_settings/config.json` (incl. `experimental_features_enabled`, default `false`) |
| `:libs:protocol` | `unified-protocol-0.1.0-SNAPSHOT.jar`, plain JAR | Any JVM | Nobody | Java | JDK only | Nested (QoL, Fabric companion), classes bundled (Paper) | — |
| `:mods:server` | `unified-server-fabric-26.3.0-alpha.1-SNAPSHOT.jar`, mod `unified_server`, `environment: "*"` | Fabric dedicated or integrated server | Administrators, optional | Java | `fabric-networking-api-v1`, `fabric-lifecycle-events-v1`, nested protocol; compiled against the server-only Minecraft JAR | `dist/server/` | `config/unified-server.json` |
| `:plugins:paper` | `unified-server-paper-26.3.0-alpha.1-SNAPSHOT.jar`, plugin `UnifiedServer`, `api-version 26.3`, `load: POSTWORLD` | Paper server | Administrators, optional | Java | `paper-api 26.3.build.273-stable` compile-only; protocol classes bundled | `dist/server/` | `plugins/UnifiedServer/config.json` |
| `:tests:settings-runtime` | none | Dev client | — | Java | client game-test API, QoL and Optimizations JARs | never | — |
| `:tests:server-runtime` | none | Dev client (+ downloaded Paper 26.3 build 273 for Paper scenarios) | — | Java | client game-test API, QoL, Fabric companion and Paper plugin JARs | never | — |

Shared toolchain (root `gradle.properties`): Minecraft 26.3, Fabric Loader
0.20.1, Loom 1.19.4, Fabric API 0.166.2+26.3, Kotlin 2.4.21, Fabric
Language Kotlin 1.14.2+kotlin.2.4.21, JUnit 5.14.4, Java 25. Unified:
Graphics does not exist as a module. `spikes/` holds separate Gradle builds
outside the main project.

`dist/` at the audit (Verified by listing): `unified-qol-…`,
`unified-optimizations-…`, `unified-settings-1.3.0.jar`, and
`server/unified-server-fabric-…`, `server/unified-server-paper-…`, matching
`verifyDist`'s rules.

## 3. README findings

| Finding | Correction |
| --- | --- |
| Described the project as "client-side Fabric mods" only; the server companions appeared only inside the `dist/` table | Module table with who installs what, where, and state |
| No installation section: no list of what goes into a client `mods/`, a Fabric server's `mods/` or a Paper `plugins/` folder | Added, per audience |
| Did not say that Unified Server Fabric needs Fabric API on the server and does **not** need Fabric Language Kotlin (Verified: its `depends`) | Added |
| QoL row omitted Inventory Search, Enhanced Statistics and Inventory Tabs; nothing said Inventory Tabs is experimental | Corrected; experimental gate explained |
| No status of Paper interoperability; no list of EULA-blocked validations | Added: Paper real networking stated as unverified; blocked commands listed |
| Testing table covered QoL only | Commands for every module, runtime scenarios and the offline Paper benchmark |
| Documentation list partial (no protocol, server companion, backlogs, benchmarks) | Replaced by the new [documentation index](../README.md) |
| `mods/qol/README.md`: broken sentence ("Both and are recorded"), no mention of the experimental Tabs, the nested protocol library or the optional companion | Fixed |

## 4. Architecture findings

Verified dependency graph: QoL → Settings, Protocol (nested);
Optimizations → Settings (nested); Fabric companion → Protocol (nested);
Paper plugin → Protocol (bundled), `paper-api` (compile-only); Protocol →
JDK only; Settings → Fabric client APIs. No client mod depends on a server
module; no module depends on QoL or Optimizations except the two
development-only test modules (`compileOnly`). This matches the approved
rules; no architectural problem was found.

| Document | Stale statement | Correction |
| --- | --- | --- |
| [monorepo.md](../architecture/monorepo.md) | "Eight features implemented" | Eleven |
| monorepo.md | "The Paper plugin will shade it (SC4)" | Bundled unchanged since SC4 |
| monorepo.md | "Kotlin compiles both modules"; "every Unified mod declares fabric-language-kotlin" | Client modules only; protocol and companions are plain Java |
| monorepo.md | Configuration directories listed only QoL and Optimizations | Added Settings, Fabric and Paper companion files |
| monorepo.md | No module inventory; `docs/` layout without `specifications/`, `qa/`, `benchmarks/`; package roots and CI list incomplete | Added |
| monorepo.md | "`build-logic` not justified for two modules" | Kept as the 2026-11-26 judgment; noted the project now has eight modules (not revisited) |
| [unified-server-companion.md](../architecture/unified-server-companion.md) §6 | CI list without `paper.yml` | Added |
| [unified-settings-integration.md](../architecture/unified-settings-integration.md) | Header: "Nothing here is implemented" | Status note: implemented, library 1.3.0, implementation records §18–§23 win |
| [optimizations/README.md](../optimizations/README.md) | "shares no runtime library" | It shares the nested Settings library (approved exception) |
| `libs/protocol/gradle.properties` comment | "it will be nested" | Already nested and bundled |

## 5. Feature catalog findings (Verified against descriptors)

| Feature id | Default | Maturity | Declared conflicts | Catalog before |
| --- | --- | --- | --- | --- |
| `food_hud` | on | stable | (AppleSkin, per spec) | Correct |
| `chat_heads` | on | stable | Chat Heads | Correct |
| `keyboard_map` | on | stable | (per spec) | Correct |
| `target_info` | on | stable | (per spec) | No TP1–TP3, companion or QA status: **added** |
| `sound_control` | on | stable | Extreme Sound Muffler, Sound Controller, … | Correct |
| `shulker_preview` | on | stable | (per spec) | Correct |
| `zoom` | on | stable | (per spec) | Not marked implemented: **fixed** |
| `mouse_tweaks` | on | stable | (per spec) | Not marked implemented: **fixed** |
| `inventory_search` | on | stable | none | Correct |
| `enhanced_statistics` | on | stable | (per spec) | Correct |
| `inventory_tabs` | on (own switch) | **experimental** | `inventorytabs`, `inventory_tabs` | Correct |
| `fast_ip_ping` (Optimizations) | on | — | (per spec) | Correct |
| `fast_quit` (Optimizations) | on | — | `fastquit` | Correct |

Only `inventory_tabs` overrides `maturity()` (Verified); every other feature
uses the `STABLE` default. Runtime eligibility for it is gate AND choice in
`CoreRuntime` (Verified). "(per spec)" conflicts were not re-read in code.
No backlog idea was added to the catalog.

## 6. Spec and discovery inconsistencies

Corrected with dated status notes; the original text is kept as history:

- [target-info-v1 §1](../qol/specifications/target-info-v1.md#1-feature-identity-approved-2026-11-23):
  "100% client-side; no packets, no server component" predates SC2.
  No document claims full Jade parity (Verified: the spec says "not
  claimed" in §19.7 and §20.8; the camel correction is intact in the
  audit's status note).
- [vision](../qol/product/vision.md): the non-goal "server-side features"
  narrowed by Q-SC1.
- [modular-inventory-gui discovery](../discovery/modular-inventory-gui.md):
  described the pre-MG code (`rowEnd`, three-slot tab row; Verified gone).
- [unified-gui-themes discovery](../discovery/unified-gui-themes.md): status
  line that nothing is implemented and that the approved scope is complete
  vanilla screens. The [V1 spec](../qol/specifications/unified-gui-themes-v1.md)
  already said "Nothing in this spec is implemented" and kept the full
  scope (families F1–F8); unchanged.
- [modular-inventory-gui-v1](../qol/specifications/modular-inventory-gui-v1.md)
  labels its contracts [Proposed] while MG1–MG3 are implemented. Not a
  contradiction: §16 records that each milestone brief approved the parts it
  implemented. Left unchanged.
- Changelogs: QoL's companion entry now names the Paper plugin as
  unverified; Fabric and Paper companion changelogs gained "Known issues"
  saying real-network validation is pending (the changelog policy forbids
  implying full validation).

Checked and correct: [protocol V1](../specifications/unified-server-protocol-v1.md)
header (SC1–SC4), [versioning](versioning.md) (all six modules, tags,
schemes), [server companion architecture](../architecture/unified-server-companion.md)
§11.8, §12 (Blocked statuses, offline benchmark not presented as TPS),
[SC4.1 benchmark](../benchmarks/unified-server-paper-sc4-1.md),
[Jade parity audit](../discovery/target-info-jade-parity-audit.md) status
note.

## 7. Backlog findings

[technical-backlog.md](technical-backlog.md):

- **BL-TI7 status stale:** summary said "SC3–SC6 pending, State Pending"
  while SC3, SC3.1, SC4 and SC4.1 are done or partly done. Corrected.
- **SC5 listed the trial spawner cooldown,** already delivered in SC2.
  Corrected (history noted).
- **The blocked real-network validation and the in-server Paper benchmark
  had no backlog id** (only sub-bullets of BL-TI7). Extracted as
  **BL-SC1** and **BL-SC2**, both Blocked, with no new work.
- **Q-EX2 has two meanings** (see §12). Documented as a conflict in §A4.
- **TH0–TH8:** the summary showed "Specified" only; a roadmap status line
  now says TH0 has not happened and TH1–TH8 are not started.
- No duplicate `BL-` ids (33 rows after the audit). KI-IS1/BL-IS2 status
  consistent with the QA backlog and the QoL changelog.

## 8. QA findings

[pending-manual-tests.md](../qa/pending-manual-tests.md):

- **18 Pending cases (TI-01 to TI-18) sat inside the "Completed" section**,
  under the 2026-11-30 Windows session, although none was run. Moved
  unchanged to the Unified: QoL section with a note. No status changed.
- **The summary table omitted the SC3 section** (SC3-01 to SC3-03, 3
  Pending). Row added; the Paper row now names the EULA-dependent cases.
- Counts now match the cases (Verified by script): FastQuit 1 Blocked + 10
  Passed; Fast IP Ping 7 Passed; Shulker 1 Blocked + 3 Passed; TI 18
  Pending; Enhanced Statistics 7 Passed; Search 1 Pending + 8 Passed; Tabs
  14 Pending; SC2 8; SC3 3; SC4 6 Pending. No duplicate ids; no case marked
  Passed without a PO report.
- **Proposed consolidation (not done):** TI-01 to TI-05 check behavior
  from before TP1/TP2 and the companion (TI-02 expects "no owner line",
  TI-03 "no cooldown in either"). TI-06 to TI-18 cover the implemented
  behavior. The PO may drop or rewrite TI-01 to TI-05; they stay until then.
- **Status wording:** SC3-01, SC3-03, SC4-01, SC4-02 and SC4-06 read
  "Pending (blocked until the EULA is accepted by the user)". The
  convention allows only Pending/Passed/Failed/Blocked. Kept as is (the
  brief asked to preserve these statuses); see §12.
- Experimental gate behavior is covered by IT-13; Tabs and Search
  coexistence by IT-06 and IT-14; real Paper testing requirements by
  SC4-01 to SC4-06.

## 9. Distribution findings (Verified)

`collectJars` syncs the three client-side JARs into `dist/` and the two
companions into `dist/server/`; `verifyDist` enforces exactly one JAR per
prefix, no development classes, the protocol nested in the Fabric
companion and bundled in the Paper plugin, no Paper classes in the Fabric
JAR, no Fabric/Minecraft/Paper API classes in the Paper JAR and no server
classes in client JARs. The protocol library is never in `dist/`. The
README previously described this correctly but without installation
guidance; now both are documented. The Paper plugin needs no other plugin
or library (Verified: no `depends` in `paper-plugin.yml`).

## 10. Versioning findings (Verified)

- Module versions: QoL, Optimizations, Fabric and Paper companions
  `26.3.0-alpha.1-SNAPSHOT`; Settings `1.3.0` (SemVer, contract 1.2);
  Protocol `0.1.0-SNAPSHOT`. Client mods depend on `unified_settings`
  `>=1.3.0 <2.0.0` (computed). Fabric mods require `minecraft ~26.3`,
  `fabricloader >=0.20.1`, `java >=25`; client mods require Fabric
  Language Kotlin `>=1.14.2+kotlin.2.4.21`. Paper: `api-version 26.3`,
  compiled against `paper-api 26.3.build.273-stable`.
- Protocol compatibility is negotiated at run time by protocol range and
  capability schema, never by artifact versions (architecture §6).
- Every pinned version quoted in current-state documents matches
  `gradle.properties`. Other versions found (Fabric API `0.160.5+26.3`,
  Loader `≥ 0.19.5`, `paper-api …build.258`, "Minecraft 26.2") are
  third-party or dated research references and correct as written.
- Terminology: "alpha" is the only pre-release used; "experimental" is a
  feature maturity, unrelated to the version suffix.

## 11. Corrections made

| Commit | Files |
| --- | --- |
| `docs: refresh README and installation guidance` | `README.md`, `mods/qol/README.md`, `docs/README.md` (new index) |
| `docs: reconcile architecture and feature specifications` | `monorepo.md`, `unified-server-companion.md`, `unified-settings-integration.md`, `optimizations/README.md`, `feature-catalog.md`, `vision.md`, `target-info-v1.md`, two discovery notes, three changelogs, protocol `gradle.properties` comment |
| `docs: audit backlog, QA and documentation navigation` | `pending-manual-tests.md`, `technical-backlog.md`, `AGENTS.md`, `docs/README.md`, this report |

Validation (2026-12-05): link and anchor check over all tracked Markdown
files, 0 broken (also 0 before the audit); duplicate `BL-` and QA ids:
none; QA counts match the summary; `git diff --check` clean.

## 12. Remaining gaps

These need the PO.

1. **Q-EX2 conflict:** backlog §A4 records Q-EX2 [Approved 2026-12-01] as
   "promotion never overwrites a stored choice"; integration §23.9 lists
   Q-EX2 [Open] as "does Inventory Tabs keep default ON when promoted?".
   Which is approved, and should the second get a new id?
2. **Q-EX1 vs Q-IT11:** "new experimental features default OFF" is
   recorded as approved, Inventory Tabs keeps default ON (Q-IT11) and
   Q-EX1 (apply it to Inventory Tabs) is open. The code follows Q-IT11.
3. **QA status vocabulary:** should the five EULA-dependent cases be
   `Blocked` (blocker: EULA) or stay `Pending` with the precondition?
4. **TI-01 to TI-05:** drop, rewrite or keep (see §8).
5. Still **Blocked**, unchanged: SC4 real-network validation
   (`runGameTestPaper`, `runGameTestPaperNoQol`), the in-server Paper
   benchmark (`runPaperBenchmark`) and the Fabric dedicated-server part of
   `runGameTestCompanion`/`QolOnly`/`ServerOnly`. No `eula.txt` was created
   or modified.

Not verified in this audit: per-feature conflict lists against code for
every feature, behavior in game, and documents not touched above in full
(long implementation records of each spec).

## 13. Recommended next documentation tasks

- After the PO accepts the EULA and the blocked runs pass: update the
  README status column, the companion changelogs' Known issues, BL-SC1/2
  and architecture §11.8/§12.4 together.
- Resolve §12 items 1–4 and relabel accordingly.
- Consider a short per-feature "status" column in the feature catalog
  (implemented / experimental / manual QA state) so the README need not
  repeat it.
- Re-read the per-feature conflict lists of each spec against the
  descriptors (left "(per spec)" in §5).
