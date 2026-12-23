# MV2.3 acceptance: the remaining Minecraft 26.x targets

Package 8 of the continuous brief of 2026-12-23. Local runner on the PO's
desktop: background windows, silent audio, 30 FPS. No benchmarks. Manual QA
waits for the consolidated PO regression.

## 1. Minecraft 26.4.1

Source: the 26.4 adapters, unchanged. No feature code was copied or changed.
Build: `-Punified.mc=26.4.1`, output in `build/26.4.1`, Java 25, Loader 0.20.1,
Fabric API `0.170.1+26.4.1`, Loom 1.20.2, optional Mod Menu `22.0.0-rc.3`,
JEI `32.5.0.18` and REI `26.4.827`.

| Artifact | SHA-256 of the tested bytes |
| --- | --- |
| `unified-client-26.4.1.0-alpha.1-SNAPSHOT.jar` | `41b58b0a394a81837e6bb45b008e56d3cd6124811d5db48973e0b3f5f2d52013` |
| `unified-server-26.4.1.0-alpha.1-SNAPSHOT.jar` | `fda71226b0c69f9300b28c0a549abab5399d351fb06bec1b700e6af20fd3a25b` |

| Run | Selection | Result |
| --- | --- | --- |
| `run-jbjvfp6p` | `--suite at2` | 37 PASS, 2 FAIL (below) |
| `run-xi1wlxap` | `--suite at3` | 4 PASS (integrated companion, host and vanilla; LAN); 8 BLOCKED: no `fabric-26.4.1` EULA fixture |
| `run-arj0lc5t` | AT2-CONFIG, AT2-CONFIG-CORRUPT, corrected tests, same client bytes | 2 PASS |
| `run-2yw8k78j` | MV23-CONFIG: configuration written by 26.4, read and written by 26.4.1, back on 26.4 | PASS |
| `run-85fbw2kp`, `run-v20yui1g` | The corrected configuration cases and AT2-KEYBOARD on 26.4 and 26.3 | 6 PASS |
| Gradle | Client checks, `verifyDist`, preview client; 52 of 52 server game tests | PASS |

**The failures were outdated tests, not product defects.** The
Enhanced Debug metrics (ED2.1) moved the configuration file from schema 1 to 2.
AT2-CONFIG, AT2-CONFIG-CORRUPT and the portability cases still wrote schema 1
and expected no migration, so the correct migration backup failed them. The
tests now expect the migration, and the portability cases start at schema 2.
MV2-CONFIG also did not know `last_feature_by_module`, a documented Settings
key; it does now and passes again for 26.3 and 26.4.

**Not qualified on 26.4.1:** dedicated TCP servers (the PO must create the
fixture) and Paper (every 26.4.1 build is ALPHA, 2026-12-23).
