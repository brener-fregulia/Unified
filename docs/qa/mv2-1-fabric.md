# MV2.1: Minecraft 26.4 Fabric client, validation evidence

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Scope and design: [multi-version architecture, MV2.1](../architecture/multi-version-client.md#mv21-fabric-client-approved-2026-12-12).
Local-first acceptance on the PO's desktop (2026-12-12): RX 9070 hardware
rendering (RADV), HDMI-A-1 placement, silent audio through the verified
null OpenAL device, autonomous input and assertions, automatic screenshots,
structured verdicts, the machine-wide instance gate, the 30 FPS cap and
the runner's timeouts. No benchmark was run. No world, server or PO profile
was touched.

## 1. Tested artifacts

Production source: commit `09e4532c5cb62eea455422ae845dc7b87d9062fb`. Runs
marked "dirty" differed from it only in two Markdown files
(`docs/architecture/multi-version-client.md` and
`docs/qol/specifications/modular-inventory-gui-v1.md`), committed
afterwards.

| Target | Artifact | SHA-256 |
| --- | --- | --- |
| 26.4 | `build/26.4/dist/unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `ea2862eae6e0f213e7df426bcf266657afe2c6fa8b3afad08468dcab67ffa5fe` |
| 26.3 | `dist/unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `122dc1e4cb9e9415f5920762367b46346b4ca60344d2e5ff0380f3e90c5c6f13` |
| 26.3 | `dist/server/unified-server-fabric-26.3.0-alpha.1-SNAPSHOT.jar` (unchanged) | `a1341bb77de0d11b85840dc720f959284a7259328c03341210ff8f228963ac1a` |
| 26.3 | `dist/server/unified-server-paper-26.3.0-alpha.1-SNAPSHOT.jar` (unchanged) | `605a5a82d449cd8d571d4ee494c00cb4a2584f81b5392af15563366bfe813f17` |

**Integrity.** The runner copied each client JAR once per run into
`build/acceptance/<run>/artifacts/<minecraft>/`, made the copy read-only
and recorded its SHA-256 in `results.json` (`source.artifacts`). Every
phase loaded that copy (`-Punified.acceptance.clientJar`). Every 26.4 phase
reported the SHA-256 of the JAR Fabric actually loaded, and the runner
required it to equal the frozen copy (28 of 28 in the AT2 run). Earlier
runs against superseded JARs, including Codex's interrupted runs, are not
part of this evidence. One of them failed reading a JAR that was rebuilt
while the game used it, the failure this rule prevents.

## 2. Results

| Run | Target | Cases | Result |
| --- | --- | --- | --- |
| `run-mwtactni` (clean) | 26.4 | `--minecraft 26.4 --suite at2`: AT1-SETTINGS, AT1-SOUND and the 23 AT2 client cases | 25 PASS |
| `run-1g00l8pv` | 26.4 | AT3-INTEGRATED-HOST, AT3-LAN | 2 PASS |
| `run-9yp1u3go` | 26.3 → 26.4 → 26.3 | MV2-CONFIG | PASS |
| `run-qe5kle31` | 26.3 | `--profile acceptance` (regression) | 35 PASS, 1 BLOCKED (§4) |

ET1.1 (enchanting offers) passed on 26.4 inside AT2-TOOLTIP, in Roman,
Arabic, vanilla and pt_br forms (`Sharpness II/V . . . ?`,
`Lunge 3/3 . . . ?`).

## 3. Configuration round trip (MV2-CONFIG)

Six fresh, disposable profiles, each started from the packaged production
JAR of its target. Only the three Unified-owned files are carried from one
profile to the next: `config/qol_unified/config.json`,
`config/unified_optimizations/config.json` and
`config/unified_settings/config.json`. No world, `options.txt` or other
file is carried.

| Step | Build | Expectation | Result |
| --- | --- | --- | --- |
| 1 | 26.3 writes | Only the requested overrides change (Zoom off → on, Fast IP Ping, last feature); unknown top-level fields, an unregistered feature, an unknown setting and a sound id absent from the release survive; Settings adds `opening_behavior` (documented first-write behaviour) | PASS |
| 2 | 26.4 reads | Choices applied; every file byte-identical and its modification time unchanged; no backup or temporary file | PASS |
| 3 | 26.4 writes | Only the requested overrides change back | PASS |
| 4 | 26.3 reads | Byte-identical, modification time unchanged | PASS |
| 5 | 26.4, schemaVersion 99 | Newer schema read, never written, backed up or renamed | PASS |
| 6 | 26.3, schemaVersion 99 | Same | PASS |

Covered contract rules
([C1–C12](../architecture/unified-config-portability.md#31-rules-approved-2026-12-12-mv1-addendum)):

- C1 (the schema is independent of the Minecraft target) and C2 (one
  shared implementation for both targets).
- C3, C4 and C5: stable paths and ids, preserved overrides, preserved
  unknown and unavailable data.
- C6 (downgrade safety), C9 (atomic write without stray files) and C10
  (the same files and rules on both targets).
- C12 (fresh instance-local profiles).

C7 and C8 are unchanged by MV2.1: no schema changed and there is no
migration. C11 holds by construction: no server file is involved.

## 4. 26.3 regression

`python3 tests/acceptance/runner.py --profile acceptance` on the same
source, with the 26.3 artifacts above:

- client: 25 PASS
- integrated: 3 PASS (companion, host, vanilla)
- LAN: 1 PASS
- dedicated TCP: 6 PASS and 1 BLOCKED

The blocked case is AT3-PAPER-LUCKPERMS. LuckPerms downloads its runtime
libraries into the disposable fixture, so the case needs `--online`. That
prerequisite predates MV2.1 and is not a failure. No case failed.

## 5. Defects found and fixed in MV2.1

| Defect (26.4) | Cause | Fix | Guard |
| --- | --- | --- | --- |
| Inventory Tabs dropped the carried stack after a tab click | 26.4 kept processing a handled click as a click outside the container | `hasClickedOutside` is false over visible Unified-owned controls (tabs, page buttons, search field and icon) | AT2-TABS: stack kept on refusal and put back in its original slot, now on 26.3 and 26.4 |
| Inventory Search did not expand in a 400×180 window | 26.4 slot groups are widgets; their bounds (player model) became layout obstacles | Slot groups are not obstacles ([GUI spec §10](../qol/specifications/modular-inventory-gui-v1.md#10-compatibility-strategy-proposed), [Proposed]) | AT2-INVENTORY-SEARCH tiny-window step, with a diagnostic message |
| Search highlights misplaced | 26.4 restores the screen pose before extracting slots | Highlights drawn at the container origin | AT2-INVENTORY-SEARCH screenshots |
| Unified Search test typed into an unfocused box (test only) | 26.4 focuses the creative search box on a click, no longer on tab selection | The test clicks the box as a player does | AT2-UNIFIED-SEARCH |
| MV2-CONFIG expected no `opening_behavior` (test only) | Settings stores the current opening behaviour on its first write (documented) | Expectation corrected for that key only; every other comparison unchanged | MV2-CONFIG |

## 6. Remaining limitations

- The 26.4 target compiles reviewed patches at build time
  ([Q-MV21-1](../architecture/multi-version-client.md#mv21-fabric-client-approved-2026-12-12),
  open).
- 26.4 covers the Fabric client only. Unified Server and the dedicated AT3
  cases stay on 26.3 (MV2.2). NeoForge and Forge production ports and
  universal packaging are not started.
- The `--profile` and release runs stay on 26.3. 26.4 is selected
  explicitly with `--minecraft 26.4`.
- Real random enchanting offers and other manual checks remain in the
  [manual QA backlog](pending-manual-tests.md).
