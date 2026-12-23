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

## 2. Minecraft 26.2, 26.1.2, 26.1.1 and 26.1

Source: the shared features with layered adapters
([architecture](../architecture/multi-version-client.md#mv23-the-other-26x-targets-approved-2026-12-23-po-brief-package-8)).
Java 25, Loader 0.20.1, output in `build/<target>`.

| Minecraft | Fabric API | Mod Menu (optional) | JEI | REI |
| --- | --- | --- | --- | --- |
| 26.2 | `0.161.2+26.2` | `20.0.5` | `30.48.0.244` | `26.2.820` |
| 26.1.2 | `0.155.5+26.1.2` | `18.1.0-beta.2` | `29.54.0.123` | `26.1.819` |
| 26.1.1 | `0.145.4+26.1.1` | `18.1.0-beta.2` | Not applicable (below) | `26.1.819` |
| 26.1 | `0.145.1+26.1` | `18.1.0-beta.2` | Not applicable (below) | `26.1.819` |

| Artifact | SHA-256 of the tested bytes |
| --- | --- |
| `unified-client-26.2.0-alpha.1-SNAPSHOT.jar` | `2c71edf97596218556a2f2ff1044c97fbce8ffc628d8fe67bf0f5880b758e742` |
| `unified-server-26.2.0-alpha.1-SNAPSHOT.jar` | `12444267fd7f6c9aa7062b8efb64f5b7a3f03855b666fca78df66d63370cdca1` |
| `unified-client-26.1.2.0-alpha.1-SNAPSHOT.jar` | `80c926df4cb7840582a84e9270e956e3e8cf1da0355369c3960d106938511c4d` |
| `unified-server-26.1.2.0-alpha.1-SNAPSHOT.jar` | `6c98641f884f90752495da782426730bc8e2c864770293c4c800397eaba4fb15` |
| `unified-client-26.1.1.0-alpha.1-SNAPSHOT.jar` | `5aa3c57d0c2fc888df25366a3a8392bf3144e6c4222e12e163bba9ca66c689e6` |
| `unified-server-26.1.1.0-alpha.1-SNAPSHOT.jar` | `12a3f982444a6bd7476e8dd1ebc654c346b99f57d3347ee1e4b804578a059f42` |
| `unified-client-26.1.0-alpha.1-SNAPSHOT.jar` | `c13396a198a74c50e6fadf058d4380f14303cef39b03945fd5a442a5ef2722c3` |
| `unified-server-26.1.0-alpha.1-SNAPSHOT.jar` | `fa4f3f93ed476608e81d73afb3755b324845d1173cf554d90f842c715b4e79ec` |

| Minecraft | Run | Selection | Result |
| --- | --- | --- | --- |
| 26.2 | `run-mmfgu118` | `--suite at2` | 39 PASS |
| 26.2 | `run-gofkz32q` | Integrated companion, host and vanilla; LAN | 4 PASS |
| 26.1.2 | `run-9il2m7yy` | `--suite at2` | 36 PASS, 3 FAIL (below) |
| 26.1.2 | `run-87774qkh` | The three corrected cases, same product bytes | Search and Shulker Preview PASS, Keyboard Map FAIL |
| 26.1.2 | `run-gqjalpev` | AT2-KEYBOARD, corrected again, same product bytes | PASS |
| 26.1.2 | `run-fakzgtxw` | Integrated companion, host and vanilla; LAN | 4 PASS |
| 26.1.1 | `run-k4t6chdq` | Version-sensitive subset of 20 cases, integrated host and LAN included | 20 PASS |
| 26.1 | `run-12gugdzj` | The same subset | 20 PASS |
| 26.1 to 26.4 | `run-77ztmkaz` | MV23-CONFIG-EARLIER: one configuration across the versions and back | PASS |
| All seven | Gradle | Client checks, `verifyDist`, preview client; 52 server game tests each | PASS |

**The three 26.1.2 failures were in the tests.** They expected 26.3's
"3 x Stone" container text (earlier versions write "Stone x3"), a loot-table
command with several source entities, and SDL key numbers.

**Limits of these targets:**

- **JEI on 26.1 and 26.1.1: not applicable.** The last JEI that runs there
  (`29.4.0.23`) has no advanced search interface. Unified does not register its
  JEI plugin; JEI itself runs beside it. REI works.
- **Server permissions on 26.1 and 26.1.1:** their Fabric API has no
  permission module, so only the operator level counts.
- The 26.1 and 26.1.1 runs are a subset. RV4 still needs the full matrix.
- **Not qualified:** dedicated TCP servers (each target needs its own fixture
  from the PO) and Paper on any of these versions (not tested).

## 3. Regression of 26.3, 26.4 and 26.4.1

Section 2 moved version differences into shared era classes, so the JARs of the
other three targets changed too. They ran again on the new bytes; the 26.4.1
artifacts of section 1 are the earlier ones.

| Minecraft | Run | Selection | Result | Client SHA-256 |
| --- | --- | --- | --- | --- |
| 26.3 | `run-4hiim_03` | The 20-case subset, with JEI and REI together | 20 PASS | `6853a5af5457940375b4f534b41b6a2d28d10f08a15cb05e432eca031e3964be` |
| 26.4 | `run-b1_zsx5a` | The same subset | 20 PASS | `793e15db4c73a5db4db9f4875f60f31055dc2e5b1b14e48d78aa886ea82ea0db` |
| 26.4.1 | `run-352onz3w` | Settings, configuration, Target Info, Keyboard Map, Enhanced Debug, integrated host | 6 PASS | `79f816c094526a31260121e37f4f0427323153d5e8ab347f6bcea048562288a6` |
