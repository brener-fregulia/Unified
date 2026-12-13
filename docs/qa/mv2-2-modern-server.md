# MV2.2 acceptance: modern server port and client adapter consolidation

Brief "MV2.2 — Modern Server Port and Client Adapter Consolidation",
2026-12-12. Starting commit `62255ab`. Local-first runner on the PO's
desktop (hardware rendering, silent audio, one instance at a time, 30 FPS,
secondary monitor). No benchmarks.

## 1. Artifacts (frozen, read-only per-run copies)

| Target | File | SHA-256 |
| --- | --- | --- |
| 26.4 | `build/26.4/dist/unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `5f499e4aaf5fe74cf5e95e85434be5b6844b63c7746101cb75f82dc7e486a0b8` |
| 26.4 | `build/26.4/dist/server/unified-server-fabric-26.4.0-alpha.1-SNAPSHOT.jar` | `0ddb618d853699a4e718e35eb7589a070a2f8083ac3e1aaf0024fa39d0c695e8` |
| 26.3 | `dist/unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `fd7b0323cf52db8eb76ef5397116b26842d317ad307f5f38ea67e394ac67e88c` |
| 26.3 | `dist/server/unified-server-fabric-26.3.0-alpha.1-SNAPSHOT.jar` | `d85891aadb1f6bfa5323c2c7d0f4c8468aef10922d71f1b10c02265c5210d510` |
| 26.3 | `dist/server/unified-server-paper-26.3.0-alpha.1-SNAPSHOT.jar` | `605a5a82d449cd8d571d4ee494c00cb4a2584f81b5392af15563366bfe813f17` |

These hashes come from commit `d6355eb` (the source of the runs below).
Later MV2.2 commits change documentation and test code only, not
production sources.

## 2. Quick profile

| Check | 26.3 | 26.4 |
| --- | --- | --- |
| Compile client, fixtures, game tests, unit tests, runtime tests | PASS | PASS |
| Client, common, core unit tests | PASS | PASS |
| `verifyDist` / `verifyDistNegative` | PASS / 36 scenarios | PASS / 34 scenarios (`fabric` suite) |
| Unified Server Fabric unit tests (incl. `SuggestionMatchTest`) | PASS | PASS |
| Server game tests (`runGameTestServer`) | 33/33 PASS | 33/33 PASS |
| Runner unit tests | 27 PASS | |

## 3. Runtime acceptance

| Run | Target | Selection | Result |
| --- | --- | --- | --- |
| `run-n4i3nfmy` (worktree, `498ae80`) | 26.3 | `--suite at2` after adapter consolidation | 25 PASS |
| `run-avjvsofe` | 26.4 | `--minecraft 26.4 --suite at2` | 25 PASS |
| `run-v4k2z3vp` | 26.4 | `--minecraft 26.4 --suite at3` | integrated companion, host PASS; LAN PASS; vanilla FAIL (harness, §4); 4 dedicated BLOCKED (no `fabric-26.4` fixture) |
| `run-n_ixpce8` | 26.4 | AT3-INTEGRATED-VANILLA after the fix | PASS |
| `run-j63bu9r6` | 26.3 → 26.4 → 26.3 | MV2-CONFIG | PASS |
| `run-93_cmad_` | 26.3 | `--profile acceptance` | 35 PASS, 1 BLOCKED (LuckPerms offline) |
| `run-j124_sud` | 26.3 | `--online AT3-PAPER-LUCKPERMS` | PASS (outstanding case resolved) |
| `run-nmq9sar7` (`759b4e8`, 2026-12-13) | 26.4 | the four dedicated cases, `fabric-26.4` fixture AUTHORIZED (PO, 2026-12-13) | AT3-FABRIC-MULTIPLAYER PASS; TCP, NO-COMPANION, VANILLA BLOCKED (pinned Fabric server launcher not cached offline) |
| `run-3gwjlfmc` (`759b4e8`, 2026-12-13) | 26.4 | `--online` AT3-FABRIC-TCP, -NO-COMPANION, -VANILLA | 3 PASS |

The 26.3 profile covers dedicated TCP (Fabric process and Paper),
integrated host, LAN, configuration persistence, real server restart and
permissions on the frozen bytes. On 26.4 the four dedicated cases
(AT3-FABRIC-TCP, -NO-COMPANION, -VANILLA, -MULTIPLAYER) were BLOCKED until
the PO created the `fabric-26.4` fixture (2026-12-13); they now **PASS** on
the frozen 26.4 bytes listed in §1 (same SHA-256), source `759b4e8`
clean. The first offline attempt blocked three of them only because the
pinned Fabric server launcher (`26.4-0.20.1`) was not yet cached; the
`--online` rerun fetched it and passed. No regression was found, so no
code changed. The 33 server game tests cover the companion logic,
including configuration, permissions and audit.

## 4. Defects found

- **AT3-INTEGRATED-VANILLA harness (fixed).** The 26.4 evidence check
  required a Unified client archive in a case whose client deliberately
  has none. Such cases are now marked `client_mod: false`; the game still
  checks the Minecraft version, and frozen server JARs must still match.
- **26.4 command API (fixed before runtime).** Raw Brigadier argument
  types, custom suggestion lambdas, `SharedSuggestionProvider` and
  `Commands.getDispatcher()` are gone in 26.4
  ([companion §16](../architecture/unified-server-companion.md#16-mv22-unified-server-fabric-for-minecraft-264-2026-12-12)).

## 5. Blockers

- `fabric-26.4` EULA fixture: **resolved** 2026-12-13 (created by the PO).
- Paper 26.4: ALPHA builds only (build 65, 2026-12-12); no STABLE build.
