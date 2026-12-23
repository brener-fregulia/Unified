# Unit-test coverage

**[Approved 2026-12-23, PO, Q-TR1-4].** Coverage reports exist to find
untested critical code. They are not a target:

- **No threshold.** No build, check, CI job or acceptance case fails because
  of a percentage. Do not add one, and do not write tests or change
  production code only to raise a number.
- **Unit tests only.** Game, packaged and network scenarios are not measured.
  A class they exercise and unit tests cannot reach shows 0 %: read the
  report beside the acceptance records, never instead of them.
- **Not a benchmark.** Coverage has nothing to do with the
  [suspended performance campaigns](../benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10).
- Mutation testing stays deferred ([REV-007](technical-review-tr1.md#rev-007)).

## Running it

```sh
./gradlew coverageReport                       # 26.3
./gradlew --no-configuration-cache -Punified.mc=26.4 coverageReport
./gradlew :libs:protocol:jacocoTestReport      # one module
```

It uses Gradle's own `jacoco` plugin with JaCoCo 0.8.16 (EPL-2.0, a build
tool, in no artifact). Each module writes `coverage.csv`, `coverage.xml` and
`html/` to its `build/reports/coverage/` (`build/26.4/reports/coverage/` for
26.4). CI uploads the reports of the protocol, client and Paper jobs with the
test reports.

`:libs:core` is low on its own because most of its tests live in the client
module, which compiles the same sources: read those packages in the client's
report.

## State on 2026-12-23 (26.3)

| Critical code | Lines | Branches | What else covers it |
| --- | --- | --- | --- |
| `protocol.shulker` (planner) | 97.3 % | 91.9 % | — |
| `protocol.server` (endpoint, desks, live configuration) | 90.4 % | 78.4 % | TCP scenarios |
| `protocol.message`, `protocol.wire` (codec) | 97 % | 84–93 % | Byte vectors, fuzz test |
| `libs/release` (signatures, manifests) | 95.7 % | 81.3 % | — |
| `qol.core.config` (client persistence) | 96.8 % | 89.2 % | Settings scenarios |
| `optimizations.fastquit` | 64.4 % | 53.6 % | `AT2-FASTQUIT`; the rest renders or needs a server |
| `server.common.shulker` (engine, storage) | none | none | `SA3-STORAGE`, `SA3-TCP`, `SA4-PAPER-TCP`: needs a running server |
| `qol.feature.shulkeraccess` (gestures) | 0.7 % | 0 % | `AT2-TABS`, `SA2-FABRIC`, the TCP scenarios |
| `core.companion.IntegratedHost`, both server entry points | 0 % | 0 % | Every companion scenario |

### Paths found and closed

| Path | Why it matters | Test |
| --- | --- | --- |
| A configuration change cannot be applied, and restoring the file then fails | **Defect found and fixed.** The rollback copied the *rejected* file over the backup before failing, so the previous settings were lost while the message named the backup as their place | `LiveConfigTest.aFailedRollbackOfTheFileIsReportedWithItsBackup` |
| A listener sends another frame from inside a Shulker Access operation | Nothing may be applied twice | `ShulkerDeskTest.aFrameSentFromInsideAnOperationIsBusyAndKeepsItsToken` |
| The per-tick check of a dedicated server: changed view, lost permission | A revision must never revive | `ShulkerDeskTest.aTickEndsRevisionsOfAChangedViewAndOfALostPermission` |

### Known gaps, left on purpose

- `ShulkerEngine`, `VanillaStorage` and `ViewGestures` need Minecraft objects.
  Splitting them only to unit-test them would distort the one transaction
  engine; their evidence is the conservation checks of the scenarios above.
- `ConfigFile`'s fallback for a file system without atomic moves.
- Command registration and platform wiring (`FabricAdminCommand`,
  `UnifiedServerPaper`): covered by the TCP administration scenarios.
